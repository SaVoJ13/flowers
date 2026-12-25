// Тести лічильника в емуляторі Firestore. Запуск: npm test (платних викликів немає).
import { test, before, beforeEach, after } from "node:test";
import assert from "node:assert/strict";
import { initializeApp, deleteApp, type App } from "firebase-admin/app";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import {
  HOLD_MS, QuotaStore, REPEAT_WINDOW_MS, hashRequest,
  type Kind, type QuotaConfig, type ReserveRequest, type ReserveResult, type Ticket,
} from "../src/quota.js";

const PROJECT = "demo-flowers";
// Числа лише для тестів; 30 — рішення Власника для тестування, решта — пропозиції плану §3.4.
const CONFIG: QuotaConfig = {
  enabled: true, monthlyLimit: 30, dayAttemptLimit: 1000, monthAttemptLimit: 1000,
  dayCardLimit: 1000, monthCardLimit: 1000, dayBudgetMicroUsd: 1_000_000_000,
  monthBudgetMicroUsd: 1_000_000_000, maxAttemptsPerAction: 3,
};

let app: App;
let db: Firestore;
let now: number;
let store: QuotaStore;
let serial = 0;

before(() => {
  assert.ok(process.env.FIRESTORE_EMULATOR_HOST, "тести запускаються лише з емулятором");
  app = initializeApp({ projectId: PROJECT });
  db = getFirestore(app);
});
after(async () => { await deleteApp(app); });
beforeEach(async () => {
  const url = `http://${process.env.FIRESTORE_EMULATOR_HOST}/emulator/v1/projects/${PROJECT}/databases/(default)/documents`;
  assert.ok((await fetch(url, { method: "DELETE" })).ok);
  now = Date.UTC(2026, 11, 10, 12);
  store = new QuotaStore(db, () => now);
  await setConfig({});
});

const setConfig = (change: Partial<QuotaConfig>) => db.doc("config/quota").set({ ...CONFIG, ...change });

function request(over: Partial<ReserveRequest> = {}): ReserveRequest {
  serial += 1;
  return {
    uid: "alice", actionId: `action-${serial}-xx`, kind: "chat" as Kind,
    requestHash: hashRequest([`question ${serial}`]), worstCaseMicroUsd: 100, ...over,
  };
}

function granted(result: ReserveResult): Ticket {
  assert.ok(result.ok, `відмова: ${result.ok ? "" : result.reason}`);
  return result.ticket;
}

function refused(result: ReserveResult, reason: string): void {
  assert.equal(result.ok ? "OK" : result.reason, reason);
}

async function answer(over: Partial<ReserveRequest> = {}, success = true, actual: number | null = 10) {
  return store.settle(granted(await store.reserve(request(over))), { success, actualMicroUsd: actual });
}

/**
 * count одночасних запитів не дають понад limit; далі по одному добирається рівно limit.
 * Під такою чергою транзакція може здатися (ABORTED): це відмова, а не перевищення.
 */
async function assertExactly(limit: number, count: number, over: (i: number) => Partial<ReserveRequest>) {
  const results = await Promise.allSettled(
    Array.from({ length: count }, (_, i) => store.reserve(request(over(i)))),
  );
  let granted_ = 0;
  for (const result of results) {
    if (result.status === "rejected") {
      if ((result.reason as { code?: number }).code !== 10) throw result.reason;
    } else if (result.value.ok) granted_ += 1;
  }
  assert.ok(granted_ > 0 && granted_ <= limit, `одночасно видано ${granted_}, ліміт ${limit}`);
  for (let i = count; granted_ <= limit && (await store.reserve(request(over(i)))).ok; i += 1) granted_ += 1;
  assert.equal(granted_, limit);
}

const stats = async (key: string) => (await db.doc(`stats/${key}`).get()).data()!;

test("30-та відповідь проходить, 31-ша — відмова з датою оновлення", async () => {
  for (let i = 1; i <= 30; i += 1) assert.equal((await answer()).usage.used, i);
  const result = await store.reserve(request());
  assert.deepEqual(result, { ok: false, reason: "REPLY_QUOTA", resetsAt: Date.UTC(2027, 0, 1) });
});

test("50 одночасних запитів не перевищують норму", async () => {
  await setConfig({ monthlyLimit: 5 });
  await assertExactly(5, 50, () => ({}));
});

test("збій не списує відповідь, але спроба й ліміт спроб лишаються", async () => {
  await setConfig({ dayAttemptLimit: 3 });
  for (let i = 0; i < 3; i += 1) assert.equal((await answer({}, false)).usage.used, 0);
  refused(await store.reserve(request()), "ATTEMPT_DAY");
  now += 86_400_000;
  granted(await store.reserve(request()));
});

test("місячний ліміт спроб не обходиться зміною дня", async () => {
  await setConfig({ monthAttemptLimit: 2 });
  await answer({}, false);
  now += 86_400_000;
  await answer({}, false);
  now += 86_400_000;
  refused(await store.reserve(request()), "ATTEMPT_MONTH");
});

test("ідентичний повтор списується один раз і працює при вичерпаній нормі", async () => {
  await setConfig({ monthlyLimit: 1 });
  const same = request();
  for (let i = 0; i < 3; i += 1) {
    const usage = await store.settle(granted(await store.reserve(same)), { success: true, actualMicroUsd: 10 });
    assert.equal(usage.usage.used, 1);
  }
  refused(await store.reserve(same), "ACTION_LIMIT");
  refused(await store.reserve(request()), "REPLY_QUOTA");
});

test("повтор після збою списує один раз", async () => {
  const same = request();
  await store.settle(granted(await store.reserve(same)), { success: false, actualMicroUsd: null });
  const usage = await store.settle(granted(await store.reserve(same)), { success: true, actualMicroUsd: 10 });
  assert.equal(usage.usage.used, 1);
});

test("інший зміст під тим самим actionId — нова платна відповідь", async () => {
  const actionId = "shared-action";
  await answer({ actionId });
  assert.equal((await answer({ actionId })).usage.used, 2);
});

test("після 10 хвилин той самий запит списується знову", async () => {
  const same = request();
  await store.settle(granted(await store.reserve(same)), { success: true, actualMicroUsd: 10 });
  now += REPEAT_WINDOW_MS;
  const usage = await store.settle(granted(await store.reserve(same)), { success: true, actualMicroUsd: 10 });
  assert.equal(usage.usage.used, 2);
});

test("той самий запит не виконується двічі одночасно", async () => {
  const same = request();
  const results = await Promise.all([store.reserve(same), store.reserve(same)]);
  assert.deepEqual(results.map((r) => (r.ok ? "OK" : r.reason)).sort(), ["IN_PROGRESS", "OK"]);
});

test("повторний settle нічого не змінює", async () => {
  const ticket = granted(await store.reserve(request()));
  await store.settle(ticket, { success: true, actualMicroUsd: 10 });
  assert.equal((await store.settle(ticket, { success: true, actualMicroUsd: 10 })).usage.used, 1);
  assert.equal((await stats("2026-12")).spentMicroUsd, 10);
});

test("завислий резерв відповіді спливає, а бюджет лишається найбільшим", async () => {
  await setConfig({ monthlyLimit: 1 });
  granted(await store.reserve(request()));
  refused(await store.reserve(request()), "REPLY_QUOTA");
  now += HOLD_MS;
  granted(await store.reserve(request()));
  assert.equal((await stats("2026-12")).spentMicroUsd, 200);
});

test("бюджет: резерв найбільшої вартості, заміна на фактичну, спільний для всіх", async () => {
  await setConfig({ dayBudgetMicroUsd: 250 });
  const first = granted(await store.reserve(request({ uid: "alice" })));
  granted(await store.reserve(request({ uid: "bob" })));
  refused(await store.reserve(request({ uid: "carol" })), "BUDGET_DAY");
  await store.settle(first, { success: true, actualMicroUsd: 20 });
  granted(await store.reserve(request({ uid: "carol" })));
  assert.equal((await stats("2026-12-10")).spentMicroUsd, 220);
});

test("без лічильників токенів у бюджеті лишається найбільша вартість", async () => {
  await answer({}, false, null);
  assert.equal((await stats("2026-12")).spentMicroUsd, 100);
});

test("місячний бюджет зупиняє всіх, картки теж", async () => {
  await setConfig({ monthBudgetMicroUsd: 100 });
  await answer({}, true, null);
  now += 86_400_000;
  refused(await store.reserve(request({ uid: "bob", kind: "card" })), "BUDGET_MONTH");
});

test("картки не витрачають норму й особисті спроби, але мають свої ліміти", async () => {
  await setConfig({ monthlyLimit: 1, dayAttemptLimit: 1, dayCardLimit: 2, monthCardLimit: 3 });
  assert.equal((await answer({ kind: "card" })).usage.used, 0);
  await answer({ kind: "card" });
  refused(await store.reserve(request({ kind: "card" })), "CARD_DAY");
  assert.equal((await answer()).usage.used, 1);
  now += 86_400_000;
  await answer({ kind: "card" });
  refused(await store.reserve(request({ kind: "card" })), "CARD_MONTH");
});

test("новий місяць (UTC) оновлює норму", async () => {
  await setConfig({ monthlyLimit: 1 });
  now = Date.UTC(2026, 11, 31, 23, 59);
  await answer();
  refused(await store.reserve(request()), "REPLY_QUOTA");
  now = Date.UTC(2027, 0, 1);
  assert.equal((await answer()).usage.used, 1);
});

test("відповідь, почата минулого місяця, не з'їдає нову норму", async () => {
  now = Date.UTC(2026, 11, 31, 23, 59);
  const ticket = granted(await store.reserve(request()));
  now = Date.UTC(2027, 0, 1, 0, 1);
  assert.equal((await store.settle(ticket, { success: true, actualMicroUsd: 10 })).usage.used, 0);
});

test("зміна config/quota діє одразу; вимкнено, відсутній чи зіпсований — відмова", async () => {
  await setConfig({ monthlyLimit: 0 });
  refused(await store.reserve(request()), "REPLY_QUOTA");
  await setConfig({ monthlyLimit: 2 });
  granted(await store.reserve(request()));
  await setConfig({ enabled: false });
  refused(await store.reserve(request()), "DISABLED");
  await db.doc("config/quota").set({ ...CONFIG, monthlyLimit: "30" });
  refused(await store.reserve(request()), "DISABLED");
  await db.doc("config/quota").delete();
  refused(await store.reserve(request()), "DISABLED");
});

test("статистика без ідентифікаторів: відповіді, спроби, картки, збої, люди за день", async () => {
  await answer();
  await answer({ uid: "alice" }, false);
  await answer({ uid: "bob", kind: "card" });
  const day = await stats("2026-12-10");
  assert.deepEqual(
    { answers: day.answers, attempts: day.attempts, cards: day.cards, failures: day.failures, users: day.users },
    { answers: 1, attempts: 3, cards: 1, failures: 1, users: 2 },
  );
  assert.ok(!JSON.stringify(day).includes("alice"));
});

test("некоректні вхідні значення відхиляються", async () => {
  await assert.rejects(store.reserve(request({ uid: "a/b" })));
  await assert.rejects(store.reserve(request({ actionId: "../x" })));
  await assert.rejects(store.reserve(request({ requestHash: "abc" })));
  await assert.rejects(store.reserve(request({ worstCaseMicroUsd: 0 })));
});

test("хеш розрізняє межі частин", () => {
  assert.notEqual(hashRequest(["ab", "c"]), hashRequest(["a", "bc"]));
});

// Імітує повтор SDK після загубленого підтвердження: уже записана транзакція виконується вдруге.
const replaying = () => new QuotaStore({
  doc: (path: string) => db.doc(path),
  runTransaction: async (fn: never, options: never) => {
    await db.runTransaction(fn, options);
    return db.runTransaction(fn, options);
  },
} as unknown as Firestore, () => now);

test("повтор уже записаної транзакції не блокує людину й не списує двічі", async () => {
  const ticket = granted(await replaying().reserve(request()));
  const done = await replaying().settle(ticket, { success: true, actualMicroUsd: 10 });
  assert.deepEqual([done.applied, done.usage.used], [true, 1]);
  const month = await stats("2026-12");
  assert.deepEqual([month.attempts, month.answers, month.spentMicroUsd], [1, 1, 10]);
});

test("прострочений або чужий квиток не зараховується", async () => {
  await setConfig({ monthlyLimit: 1 });
  const late = granted(await store.reserve(request()));
  now += HOLD_MS;
  await answer();
  const result = await store.settle(late, { success: true, actualMicroUsd: 10 });
  assert.deepEqual([result.applied, result.usage.used], [false, 1]);
});

test("годинник, що відстає, не повертає норму минулого місяця", async () => {
  await setConfig({ monthlyLimit: 1 });
  now = Date.UTC(2027, 0, 1);
  await answer();
  now -= 20;
  refused(await store.reserve(request()), "REPLY_QUOTA");
});

test("людина рахується за день, навіть якщо відповідь завершилась після півночі", async () => {
  now = Date.UTC(2026, 11, 10, 23, 59);
  const ticket = granted(await store.reserve(request()));
  now = Date.UTC(2026, 11, 11, 0, 1);
  await store.settle(ticket, { success: true, actualMicroUsd: 10 });
  await answer();
  assert.equal((await stats("2026-12-11")).users, 1);
});

test("одночасні запити не перевищують ліміт спроб і карток", async () => {
  await setConfig({ dayAttemptLimit: 4, dayCardLimit: 3 });
  await assertExactly(4, 20, () => ({}));
  await assertExactly(3, 20, () => ({ kind: "card" }));
});

test("одночасні запити різних людей не перевищують спільний бюджет", async () => {
  await setConfig({ dayBudgetMicroUsd: 500 });
  await assertExactly(5, 20, (i) => ({ uid: `user-${i}` }));
});

test("одночасні settle одного квитка списують один раз", async () => {
  const ticket = granted(await store.reserve(request()));
  await Promise.all(Array.from({ length: 4 }, () => store.settle(ticket, { success: true, actualMicroUsd: 10 })));
  const month = await stats("2026-12");
  assert.deepEqual([month.answers, month.spentMicroUsd], [1, 10]);
});

test("повтор резерву після півночі виправляє бюджет того дня, куди його записано", async () => {
  now = Date.UTC(2026, 11, 31, 23, 59, 59);
  const crossing = new QuotaStore({
    doc: (path: string) => db.doc(path),
    runTransaction: async (fn: never, options: never) => {
      await db.runTransaction(fn, options);
      now = Date.UTC(2027, 0, 1, 0, 0, 1);
      return db.runTransaction(fn, options);
    },
  } as unknown as Firestore, () => now);
  const ticket = granted(await crossing.reserve(request()));
  assert.deepEqual([ticket.day, ticket.month], ["2026-12-31", "2026-12"]);
  await store.settle(ticket, { success: true, actualMicroUsd: 10 });
  assert.equal((await stats("2026-12")).spentMicroUsd, 10);
});
