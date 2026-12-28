// Тести лічильника в емуляторі Firestore. Запуск: npm test (платних викликів немає).
import { test, before, beforeEach, after } from "node:test";
import assert from "node:assert/strict";
import { initializeApp, deleteApp, type App } from "firebase-admin/app";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import {
  HOLD_MS, QuotaStore, REPEAT_WINDOW_MS, hashRequest, premiumWindow,
  type Kind, type QuotaConfig, type ReserveRequest, type ReserveResult, type Ticket,
} from "../src/quota.js";

const PROJECT = "demo-flowers";
// Числа лише для тестів (робочі значення задає config/quota).
const CONFIG: QuotaConfig = {
  enabled: true, freeCoins: 30, premiumMonthlyCoins: 400, adCoinsPerDay: 5,
  dayAttemptLimit: 1000, monthAttemptLimit: 1000, premiumDayAttemptLimit: 1000, premiumMonthAttemptLimit: 1000,
  freeDayBudgetMicroUsd: 1_000_000_000, freeMonthBudgetMicroUsd: 1_000_000_000,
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

test("30-та монета проходить, 31-ша — відмова", async () => {
  for (let i = 1; i <= 30; i += 1) assert.equal((await answer()).balance.free, 30 - i);
  const result = await store.reserve(request());
  assert.deepEqual(result, { ok: false, reason: "NO_COINS", resetsAt: null });
});

test("50 одночасних запитів не перевищують норму", async () => {
  await setConfig({ freeCoins: 5 });
  await assertExactly(5, 50, () => ({}));
});

test("збій не списує відповідь, але спроба й ліміт спроб лишаються", async () => {
  await setConfig({ dayAttemptLimit: 3 });
  for (let i = 0; i < 3; i += 1) assert.equal((await answer({}, false)).balance.free, 30);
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
  await setConfig({ freeCoins: 1 });
  const same = request();
  for (let i = 0; i < 3; i += 1) {
    const usage = await store.settle(granted(await store.reserve(same)), { success: true, actualMicroUsd: 10 });
    assert.equal(usage.balance.free, 0);
  }
  refused(await store.reserve(same), "ACTION_LIMIT");
  refused(await store.reserve(request()), "NO_COINS");
});

test("повтор після збою списує один раз", async () => {
  const same = request();
  await store.settle(granted(await store.reserve(same)), { success: false, actualMicroUsd: null });
  const usage = await store.settle(granted(await store.reserve(same)), { success: true, actualMicroUsd: 10 });
  assert.equal(usage.balance.free, 29);
});

test("інший зміст під тим самим actionId — нова платна відповідь", async () => {
  const actionId = "shared-action";
  await answer({ actionId });
  assert.equal((await answer({ actionId })).balance.free, 28);
});

test("після 10 хвилин той самий запит списується знову", async () => {
  const same = request();
  await store.settle(granted(await store.reserve(same)), { success: true, actualMicroUsd: 10 });
  now += REPEAT_WINDOW_MS;
  const usage = await store.settle(granted(await store.reserve(same)), { success: true, actualMicroUsd: 10 });
  assert.equal(usage.balance.free, 28);
});

test("той самий запит не виконується двічі одночасно", async () => {
  const same = request();
  const results = await Promise.all([store.reserve(same), store.reserve(same)]);
  assert.deepEqual(results.map((r) => (r.ok ? "OK" : r.reason)).sort(), ["IN_PROGRESS", "OK"]);
});

test("повторний settle нічого не змінює", async () => {
  const ticket = granted(await store.reserve(request()));
  await store.settle(ticket, { success: true, actualMicroUsd: 10 });
  assert.equal((await store.settle(ticket, { success: true, actualMicroUsd: 10 })).balance.free, 29);
  assert.equal((await stats("2026-12")).spentMicroUsd, 10);
});

test("завислий резерв відповіді спливає, а бюджет лишається найбільшим", async () => {
  await setConfig({ freeCoins: 1 });
  granted(await store.reserve(request()));
  refused(await store.reserve(request()), "IN_PROGRESS");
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
  await setConfig({ freeCoins: 1, dayAttemptLimit: 1, dayCardLimit: 2, monthCardLimit: 3 });
  assert.equal((await answer({ kind: "card" })).balance.free, 1);
  await answer({ kind: "card" });
  refused(await store.reserve(request({ kind: "card" })), "CARD_DAY");
  assert.equal((await answer()).balance.free, 0);
  now += 86_400_000;
  await answer({ kind: "card" });
  refused(await store.reserve(request({ kind: "card" })), "CARD_MONTH");
});

test("безкоштовні монети не поновлюються ні наступного дня, ні через рік", async () => {
  await setConfig({ freeCoins: 1 });
  await answer();
  now += 400 * 86_400_000;
  refused(await store.reserve(request()), "NO_COINS");
});

test("гаманець не має строку зберігання, інакше монети видалися б знову", async () => {
  await answer();
  assert.equal((await db.doc("quota/alice").get()).data()!.expireAt, undefined);
});

test("зміна config/quota діє одразу; вимкнено, відсутній чи зіпсований — відмова", async () => {
  await setConfig({ freeCoins: 0 });
  refused(await store.reserve(request()), "NO_COINS");
  await setConfig({ freeCoins: 2 });
  granted(await store.reserve(request()));
  await setConfig({ enabled: false });
  refused(await store.reserve(request()), "DISABLED");
  await db.doc("config/quota").set({ ...CONFIG, freeCoins: "30" });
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
  assert.deepEqual([done.applied, done.balance.free], [true, 29]);
  const month = await stats("2026-12");
  assert.deepEqual([month.attempts, month.answers, month.spentMicroUsd], [1, 1, 10]);
});

test("прострочений або чужий квиток не зараховується", async () => {
  await setConfig({ freeCoins: 1 });
  const late = granted(await store.reserve(request()));
  now += HOLD_MS;
  await answer();
  const result = await store.settle(late, { success: true, actualMicroUsd: 10 });
  assert.deepEqual([result.applied, result.balance.free], [false, 0]);
});

test("годинник, що відстає, не повертає норму минулого місяця", async () => {
  await setConfig({ freeCoins: 1 });
  now = Date.UTC(2027, 0, 1);
  await answer();
  now -= 20;
  refused(await store.reserve(request()), "NO_COINS");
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

const SUB = hashRequest(["purchase-token"]);
const START = Date.UTC(2026, 11, 10);
const YEAR = Date.UTC(2027, 11, 10);
const subscribe = async (uid = "alice", until = YEAR, key = SUB) => {
  await store.applyPurchase(key, { periodStartMs: START, paidUntilMs: until });
  await store.linkPurchase(uid, key);
};

test("Premium: норма на оплачений місяць, потім разові, далі відмова з датою поновлення", async () => {
  await setConfig({ premiumMonthlyCoins: 2, freeCoins: 1 });
  await subscribe();
  assert.deepEqual((await answer()).balance, { premium: 1, ad: 0, free: 1, resetsAt: Date.UTC(2027, 0, 10) });
  await answer();
  assert.equal((await answer()).balance.free, 0);
  assert.deepEqual(await store.reserve(request()), { ok: false, reason: "NO_COINS", resetsAt: Date.UTC(2027, 0, 10) });
});

test("річна підписка дає норму щомісяця, невикористане згорає", async () => {
  await setConfig({ premiumMonthlyCoins: 2, freeCoins: 0 });
  await subscribe();
  await answer();
  now = Date.UTC(2027, 0, 10);
  assert.equal((await answer()).balance.premium, 1);
  now = Date.UTC(2027, 11, 10);
  refused(await store.reserve(request()), "NO_COINS");
});

test("31-го числа: коротший місяць закінчується в його останній день", () => {
  const start = Date.UTC(2027, 0, 31);
  const window = premiumWindow(start, Date.UTC(2028, 0, 31), Date.UTC(2027, 2, 1))!;
  assert.deepEqual([window.startMs, window.endMs], [Date.UTC(2027, 1, 28), Date.UTC(2027, 2, 31)]);
});

test("місячне поновлення дає нову норму лише з нового оплаченого місяця", async () => {
  await setConfig({ premiumMonthlyCoins: 2, freeCoins: 0 });
  const first = Date.UTC(2027, 0, 10);
  await subscribe("alice", first);
  await answer();
  // Google поновив трохи раніше кінця періоду: норма та сама до самої дати.
  now = first - 3_600_000;
  await store.applyPurchase(SUB, { periodStartMs: first, paidUntilMs: Date.UTC(2027, 1, 10) });
  assert.equal((await answer()).balance.premium, 0);
  now = first;
  assert.equal((await answer()).balance.premium, 1);
});

test("пільговий період не дає нових монет", async () => {
  await setConfig({ premiumMonthlyCoins: 2, freeCoins: 0 });
  const paid = Date.UTC(2027, 0, 10);
  await store.applyPurchase(SUB, { periodStartMs: START, paidUntilMs: paid, accessUntilMs: paid + 7 * 86_400_000 });
  await store.linkPurchase("alice", SUB);
  await answer();
  now = paid + 86_400_000;
  assert.equal((await answer()).balance.premium, 0);
  refused(await store.reserve(request()), "NO_COINS");
  now = paid + 8 * 86_400_000;
  refused(await store.reserve(request()), "NO_COINS");
});

test("відновлення після перерви в оплаті дає одну норму на оплачений місяць, не дві", async () => {
  await setConfig({ premiumMonthlyCoins: 1, freeCoins: 0 });
  await subscribe("alice", Date.UTC(2027, 0, 10));
  await answer();
  now = Date.UTC(2027, 0, 29);
  await store.applyPurchase(SUB, { periodStartMs: now, paidUntilMs: Date.UTC(2027, 1, 28) });
  await answer();
  now = Date.UTC(2027, 1, 11);
  refused(await store.reserve(request()), "NO_COINS");
});

test("повернення за стару покупку не відв'язує людину від нової", async () => {
  const next = hashRequest(["annual-token"]);
  await subscribe("alice", Date.UTC(2027, 0, 10));
  await subscribe("alice", YEAR, next);
  await store.applyPurchase(SUB, { periodStartMs: START, paidUntilMs: now });
  assert.equal((await answer()).balance.premium, 399);
});

test("зміна плану переносить залишок, а стара покупка вже не відкривається", async () => {
  await setConfig({ premiumMonthlyCoins: 2, freeCoins: 0 });
  const next = hashRequest(["annual-token"]);
  await subscribe("alice", Date.UTC(2027, 0, 10));
  await subscribe("bob", Date.UTC(2027, 0, 10));
  await answer();
  await answer();
  await store.applyPurchase(next, { periodStartMs: now, paidUntilMs: YEAR, replaces: SUB });
  await store.linkPurchase("alice", next);
  refused(await store.reserve(request()), "NO_COINS");
  await store.applyPurchase(SUB, { periodStartMs: START, paidUntilMs: YEAR });
  refused(await store.reserve(request({ uid: "bob" })), "NO_COINS");
  now = Date.UTC(2027, 0, 10, 12);
  assert.equal((await answer()).balance.premium, 1);
});

test("відстаючий годинник на межі місяця не повертає норму", async () => {
  await setConfig({ premiumMonthlyCoins: 1, freeCoins: 0 });
  await subscribe();
  now = Date.UTC(2027, 0, 10);
  await answer();
  now -= 50;
  refused(await store.reserve(request()), "NO_COINS");
  now += 100;
  refused(await store.reserve(request()), "NO_COINS");
});

test("прив'язати можна лише перевірену покупку", async () => {
  await assert.rejects(store.linkPurchase("alice", SUB));
});

test("кілька входів з однією покупкою не множать ліміт спроб Premium", async () => {
  await setConfig({ premiumDayAttemptLimit: 2 });
  await subscribe("alice");
  await subscribe("bob");
  await answer({}, false);
  await answer({ uid: "bob" }, false);
  refused(await store.reserve(request()), "ATTEMPT_DAY");
  refused(await store.reserve(request({ uid: "bob" })), "ATTEMPT_DAY");
});

test("разові монети передплатника йдуть з бюджету безкоштовних", async () => {
  await setConfig({ premiumMonthlyCoins: 0, freeDayBudgetMicroUsd: 0 });
  await subscribe();
  refused(await store.reserve(request()), "BUDGET_DAY");
});

test("спроби за Premium не блокують людину після закінчення підписки", async () => {
  await setConfig({ monthAttemptLimit: 1 });
  await subscribe("alice", START + 86_400_000 * 2);
  await answer();
  await answer();
  now = START + 86_400_000 * 3;
  await answer();
});

test("монета в роботі — це не «монет немає»", async () => {
  await setConfig({ freeCoins: 1 });
  granted(await store.reserve(request()));
  refused(await store.reserve(request()), "IN_PROGRESS");
});

test("два телефони з однією покупкою ділять одну норму, перевстановлення її не поповнює", async () => {
  await setConfig({ premiumMonthlyCoins: 2, freeCoins: 0 });
  await subscribe("alice");
  await answer();
  await subscribe("alice-reinstalled");
  assert.equal((await answer({ uid: "alice-reinstalled" })).balance.premium, 0);
  refused(await store.reserve(request()), "NO_COINS");
});

test("50 одночасних запитів з двох телефонів не перевищують норму Premium", async () => {
  await setConfig({ premiumMonthlyCoins: 5, freeCoins: 0 });
  await subscribe("alice");
  await subscribe("bob");
  await assertExactly(5, 50, (i) => ({ uid: i % 2 ? "alice" : "bob" }));
});

test("повернення коштів забирає монети Premium", async () => {
  await setConfig({ freeCoins: 0 });
  await subscribe();
  await answer();
  await store.applyPurchase(SUB, { periodStartMs: START, paidUntilMs: now });
  refused(await store.reserve(request()), "NO_COINS");
});

test("відповідь, почата минулого оплаченого місяця, нову норму не зменшує", async () => {
  await setConfig({ premiumMonthlyCoins: 2 });
  await subscribe();
  now = Date.UTC(2027, 0, 10) - 60_000;
  const ticket = granted(await store.reserve(request()));
  now += 120_000;
  assert.equal((await store.settle(ticket, { success: true, actualMicroUsd: 10 })).balance.premium, 2);
});

test("монета за рекламу: не більше денної межі, повтор того самого перегляду не рахується", async () => {
  await setConfig({ adCoinsPerDay: 2 });
  assert.equal(await store.grantAdCoin("alice", "view-1"), "granted");
  assert.equal(await store.grantAdCoin("alice", "view-1"), "duplicate");
  assert.equal(await store.grantAdCoin("bob", "view-1"), "duplicate");
  assert.equal(await store.grantAdCoin("alice", "view-2"), "granted");
  assert.equal(await store.grantAdCoin("alice", "view-3"), "limit");
  now += 86_400_000;
  assert.equal(await store.grantAdCoin("alice", "view-3"), "granted");
  assert.equal((await db.doc("quota/alice").get()).data()!.adCoins, 3);
});

test("рекламні монети витрачаються раніше за разові й тільки за вдалу відповідь", async () => {
  await store.grantAdCoin("alice", "view-1");
  assert.equal((await answer({}, false)).balance.ad, 1);
  assert.deepEqual((await answer()).balance, { premium: 0, ad: 0, free: 30, resetsAt: null });
});

test("безкоштовні не витрачають запас бюджету платників", async () => {
  await setConfig({ freeDayBudgetMicroUsd: 100 });
  await answer({ uid: "bob" }, true, null);
  refused(await store.reserve(request({ uid: "carol" })), "BUDGET_DAY");
  await subscribe();
  await answer({}, true, null);
  assert.equal((await stats("2026-12-10")).freeSpentMicroUsd, 100);
});

test("Premium має власний ліміт спроб", async () => {
  await setConfig({ dayAttemptLimit: 1, premiumDayAttemptLimit: 2 });
  await subscribe();
  await answer();
  await answer();
  refused(await store.reserve(request()), "ATTEMPT_DAY");
});

test("доплата наприкінці місяця: нова норма з кінця виданого місяця, одна на оплату", async () => {
  await setConfig({ premiumMonthlyCoins: 1, freeCoins: 0 });
  await subscribe("alice", Date.UTC(2027, 0, 10));
  await answer();
  // Повторна покупка 6 січня: Google додає залишок, оплачено до 10 лютого.
  now = Date.UTC(2027, 0, 6);
  await store.applyPurchase(SUB, { periodStartMs: now, paidUntilMs: Date.UTC(2027, 1, 10) });
  refused(await store.reserve(request()), "NO_COINS");
  now = Date.UTC(2027, 0, 10);
  await answer();
  now = Date.UTC(2027, 1, 7);
  refused(await store.reserve(request()), "NO_COINS");
});

test("перехід на річний наприкінці місяця: 12 норм, перша — з кінця виданого місяця", async () => {
  await setConfig({ premiumMonthlyCoins: 1, freeCoins: 0 });
  const next = hashRequest(["annual-token"]);
  await subscribe("alice", Date.UTC(2027, 0, 10));
  await answer();
  now = Date.UTC(2027, 0, 6);
  await store.applyPurchase(next, { periodStartMs: now, paidUntilMs: Date.UTC(2028, 0, 10), replaces: SUB });
  await store.linkPurchase("alice", next);
  await assert.rejects(store.linkPurchase("bob", SUB));
  let granted_ = 0;
  for (; now < Date.UTC(2028, 0, 12); now += 86_400_000) {
    const result = await store.reserve(request());
    if (!result.ok) continue;
    await store.settle(result.ticket, { success: true, actualMicroUsd: 10 });
    granted_ += 1;
  }
  assert.equal(granted_, 12);
});

test("кілька зайвих днів після місяця не дають другої норми", async () => {
  await setConfig({ premiumMonthlyCoins: 1, freeCoins: 0 });
  await subscribe("alice", Date.UTC(2027, 0, 13));
  await answer();
  now = Date.UTC(2027, 0, 11);
  refused(await store.reserve(request()), "NO_COINS");
});

test("у пільговий період дати поновлення немає", async () => {
  await setConfig({ premiumMonthlyCoins: 0, freeCoins: 0 });
  const paid = Date.UTC(2027, 0, 10);
  await store.applyPurchase(SUB, { periodStartMs: START, paidUntilMs: paid, accessUntilMs: paid + 7 * 86_400_000 });
  await store.linkPurchase("alice", SUB);
  now = paid + 86_400_000;
  assert.deepEqual(await store.reserve(request()), { ok: false, reason: "NO_COINS", resetsAt: null });
});

test("картка передплатника не залежить від бюджету безкоштовних", async () => {
  await setConfig({ freeDayBudgetMicroUsd: 0 });
  await subscribe();
  await answer({ kind: "card" });
});

test("перехід на річний будь-якого дня місяця дає 12 норм", async () => {
  await setConfig({ premiumMonthlyCoins: 1, freeCoins: 0 });
  for (const day of [2, 12, 20, 23, 29]) {
    const uid = `user-${day}`;
    const first = hashRequest([`monthly-${day}`]);
    const annual = hashRequest([`annual-${day}`]);
    now = Date.UTC(2027, 0, 1);
    await store.applyPurchase(first, { periodStartMs: now, paidUntilMs: Date.UTC(2027, 1, 1) });
    await store.linkPurchase(uid, first);
    await answer({ uid });
    now = Date.UTC(2027, 0, day);
    const purchase = { periodStartMs: now, paidUntilMs: Date.UTC(2028, 1, 1), replaces: first };
    await store.applyPurchase(annual, purchase);
    await store.linkPurchase(uid, annual);
    // Той самий стан з Google ще раз: відлік місяців не зсувається.
    await store.applyPurchase(annual, purchase);
    let months = 0;
    for (; now < Date.UTC(2028, 1, 10); now += 5 * 86_400_000) {
      const result = await store.reserve(request({ uid }));
      if (!result.ok) continue;
      await store.settle(result.ticket, { success: true, actualMicroUsd: 10 });
      months += 1;
    }
    assert.equal(months, 12, `день ${day}`);
  }
});
