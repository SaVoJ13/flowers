// Перевірка покупок із підставним Google Play в емуляторі Firestore: жодних запитів до Google.
import { test, before, beforeEach, after } from "node:test";
import assert from "node:assert/strict";
import { initializeApp, deleteApp, type App } from "firebase-admin/app";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import {
  handleNotification, PACKAGE_NAME, subscriptionKey, verifyPurchase,
  type PlaySubscription, type PurchaseDependencies,
} from "../src/purchases.js";
import { QuotaStore, hashRequest } from "../src/quota.js";

const PROJECT = "demo-flowers";
const DAY = 86_400_000;
const CONFIG = {
  enabled: true, freeCoins: 0, premiumMonthlyCoins: 2, adCoinsPerDay: 5,
  dayAttemptLimit: 1000, monthAttemptLimit: 1000, premiumDayAttemptLimit: 1000, premiumMonthAttemptLimit: 1000,
  freeDayBudgetMicroUsd: 1_000_000, freeMonthBudgetMicroUsd: 1_000_000, dayCardLimit: 10, monthCardLimit: 30,
  dayBudgetMicroUsd: 1_000_000, monthBudgetMicroUsd: 1_000_000, maxAttemptsPerAction: 3,
};

let app: App;
let db: Firestore;
let now: number;
let store: QuotaStore;
let play: Map<string, PlaySubscription>;
let acknowledged: string[];
let deps: PurchaseDependencies;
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
  now = Date.UTC(2027, 0, 1);
  store = new QuotaStore(db, () => now);
  play = new Map();
  acknowledged = [];
  deps = {
    store, clock: () => now,
    play: {
      getSubscription: async (token) => play.get(token) ?? null,
      acknowledge: async (token) => { acknowledged.push(token); },
    },
  };
  await db.doc("config/quota").set(CONFIG);
});

const iso = (ms: number) => new Date(ms).toISOString();
const FEB = Date.UTC(2027, 1, 1);
const MAR = Date.UTC(2027, 2, 1);

function setPlay(token: string, state: string, expiry: number, more: Partial<PlaySubscription> = {}) {
  play.set(token, {
    subscriptionState: `SUBSCRIPTION_STATE_${state}`,
    startTime: iso(Date.UTC(2027, 0, 1)),
    acknowledgementState: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
    // Нове замовлення з кожною новою датою, якщо тест не каже іншого.
    lineItems: [{ productId: "premium", expiryTime: iso(expiry), latestSuccessfulOrderId: `${token}-${expiry}` }],
    ...more,
  });
}

const notify = (token: string) => handleNotification(deps, {
  packageName: PACKAGE_NAME, subscriptionNotification: { notificationType: 2, purchaseToken: token },
});

/** Витрачає монети Premium, доки дають; повертає, скільки вдалося. */
async function spend(uid = "alice"): Promise<number> {
  let spent = 0;
  for (;;) {
    serial += 1;
    const result = await store.reserve({
      uid, actionId: `action-${serial}-xx`, kind: "chat",
      requestHash: hashRequest([`q${serial}`]), worstCaseMicroUsd: 10,
    });
    if (!result.ok) return spent;
    await store.settle(result.ticket, { success: true, actualMicroUsd: 10 });
    spent += 1;
  }
}

test("нова покупка: прив'язка, монети й підтвердження", async () => {
  setPlay("t1", "ACTIVE", FEB, { acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING" });
  assert.equal(await verifyPurchase(deps, "alice", "t1"), "active");
  assert.deepEqual(acknowledged, ["t1"]);
  assert.equal(await spend(), 2);
});

test("невідома, чужий товар і незавершена оплата не дають монет і не підтверджуються", async () => {
  assert.equal(await verifyPurchase(deps, "alice", "nothing"), "invalid");
  setPlay("other", "ACTIVE", FEB, { lineItems: [{ productId: "coins", expiryTime: iso(FEB) }] });
  assert.equal(await verifyPurchase(deps, "alice", "other"), "invalid");
  setPlay("wait", "PENDING", FEB, { acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING" });
  assert.equal(await verifyPurchase(deps, "alice", "wait"), "pending");
  assert.deepEqual(acknowledged, []);
  assert.equal(await spend(), 0);
});

test("токен покупки не зберігається", async () => {
  setPlay("secret-token", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "secret-token");
  const stored = await db.doc(`subscriptions/${subscriptionKey("secret-token")}`).get();
  const user = await db.doc("quota/alice").get();
  assert.ok(stored.exists);
  assert.ok(!JSON.stringify([stored.data(), user.data()]).includes("secret-token"));
});

test("поновлення зі сповіщення: нова норма з кінця оплаченого, повторне сповіщення нічого не додає", async () => {
  setPlay("t1", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "t1");
  await spend();
  now = FEB - 3_600_000;
  setPlay("t1", "ACTIVE", MAR);
  await notify("t1");
  assert.equal(await spend(), 0);
  now = FEB;
  assert.equal(await spend(), 2);
  await notify("t1");
  assert.equal(await spend(), 0);
});

test("пільговий період тримає доступ без нових монет; відновлення після нього дає одну норму", async () => {
  setPlay("t1", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "t1");
  await spend();
  now = FEB;
  setPlay("t1", "IN_GRACE_PERIOD", FEB + 7 * DAY);
  await notify("t1");
  assert.equal(await spend(), 0);
  now = FEB + 2 * DAY;
  setPlay("t1", "ACTIVE", MAR);
  await notify("t1");
  assert.equal(await spend(), 2);
});

test("призупинення через оплату й відновлення через місяць: одна норма з дня відновлення", async () => {
  setPlay("t1", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "t1");
  await spend();
  now = FEB + 7 * DAY;
  setPlay("t1", "ON_HOLD", now - 1000);
  await notify("t1");
  assert.equal(await spend(), 0);
  now = FEB + 30 * DAY;
  setPlay("t1", "ACTIVE", now + 30 * DAY);
  await notify("t1");
  assert.equal(await spend(), 2);
});

test("скасована діє до кінця строку, відкликана — одразу ні", async () => {
  setPlay("t1", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "t1");
  setPlay("t1", "CANCELED", FEB);
  await notify("t1");
  assert.equal(await spend(), 2);
  setPlay("t2", "ACTIVE", FEB);
  await verifyPurchase(deps, "bob", "t2");
  setPlay("t2", "EXPIRED", now);
  await handleNotification(deps, {
    packageName: PACKAGE_NAME, voidedPurchaseNotification: { purchaseToken: "t2", productType: 1 },
  });
  assert.equal(await spend("bob"), 0);
});

test("зміна плану переносить витрачене, а стару покупку вже не прив'язати", async () => {
  setPlay("t1", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "t1");
  await spend();
  now = Date.UTC(2027, 0, 20);
  setPlay("t2", "ACTIVE", Date.UTC(2028, 1, 1), { startTime: iso(now), linkedPurchaseToken: "t1" });
  assert.equal(await verifyPurchase(deps, "alice", "t2"), "active");
  assert.equal(await spend(), 0);
  assert.equal(await verifyPurchase(deps, "bob", "t1"), "replaced");
  now = FEB;
  assert.equal(await spend(), 2);
});

test("закінчена покупка не витісняє чинну", async () => {
  setPlay("old", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "old");
  setPlay("new", "ACTIVE", MAR);
  await verifyPurchase(deps, "alice", "new");
  setPlay("old", "EXPIRED", now - 1000);
  assert.equal(await verifyPurchase(deps, "alice", "old"), "inactive");
  assert.equal(await spend(), 2);
});

test("сповіщення чужого пакета, тестове й зіпсоване нічого не роблять і не прив'язують", async () => {
  setPlay("t1", "ACTIVE", FEB, { acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING" });
  await handleNotification(deps, { packageName: "other.app", subscriptionNotification: { purchaseToken: "t1" } });
  await handleNotification(deps, { packageName: PACKAGE_NAME, testNotification: { version: "1.0" } });
  await handleNotification(deps, null);
  await notify("t1");
  assert.deepEqual(acknowledged, []);
  assert.equal(await spend(), 0);
});

const unpaid = (expiry: number, order: string) => ({
  lineItems: [{ productId: "premium", expiryTime: iso(expiry), latestSuccessfulOrderId: order }],
});

test("запізніле списання: монети лише після нового замовлення, і тільки раз", async () => {
  setPlay("t1", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "t1");
  await spend();
  now = FEB;
  setPlay("t1", "ACTIVE", FEB + DAY, unpaid(FEB + DAY, `t1-${FEB}`));
  await notify("t1");
  assert.equal(await spend(), 0);
  now = FEB + DAY / 2;
  setPlay("t1", "ACTIVE", MAR);
  await notify("t1");
  assert.equal(await spend(), 2);
});

test("скасування в пільговий період не дає неоплачених монет", async () => {
  setPlay("t1", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "t1");
  await spend();
  now = FEB;
  setPlay("t1", "IN_GRACE_PERIOD", FEB + 7 * DAY, unpaid(FEB + 7 * DAY, `t1-${FEB}`));
  await notify("t1");
  setPlay("t1", "CANCELED", FEB + 7 * DAY, unpaid(FEB + 7 * DAY, `t1-${FEB}`));
  await notify("t1");
  assert.equal(await spend(), 0);
});

test("перенесення оплати не дає норму за безкоштовні дні", async () => {
  setPlay("t1", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "t1");
  await spend();
  setPlay("t1", "ACTIVE", FEB + 7 * DAY, unpaid(FEB + 7 * DAY, `t1-${FEB}`));
  await notify("t1");
  now = FEB + DAY;
  assert.equal(await spend(), 0);
  now = FEB + 7 * DAY;
  setPlay("t1", "ACTIVE", MAR + 7 * DAY);
  await notify("t1");
  assert.equal(await spend(), 2);
});

test("відкладена зміна плану: дві позиції, одна без дати", async () => {
  setPlay("t1", "ACTIVE", FEB, {
    lineItems: [
      { productId: "premium" },
      { productId: "premium", expiryTime: iso(FEB), latestSuccessfulOrderId: "o1" },
    ],
  });
  assert.equal(await verifyPurchase(deps, "alice", "t1"), "active");
  assert.equal(await spend(), 2);
});

test("сповіщення підтверджує лише вже прив'язану покупку", async () => {
  const pending = { acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING" };
  setPlay("t1", "ACTIVE", FEB, pending);
  const broken = { ...deps, play: { ...deps.play, acknowledge: async () => { throw new Error("network"); } } };
  await assert.rejects(verifyPurchase(broken, "alice", "t1"));
  await notify("t1");
  assert.deepEqual(acknowledged, ["t1"]);
});

test("застарілий ON_HOLD після відновлення не забирає в річного передплатника решту місяців", async () => {
  setPlay("t1", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "t1");
  await spend();
  now = FEB + 7 * DAY;
  const year = Date.UTC(2028, 1, 8);
  setPlay("t1", "ACTIVE", year);
  await notify("t1");
  assert.equal(await spend(), 2);
  // Старіше читання записалося останнім.
  setPlay("t1", "ON_HOLD", now - 1000, unpaid(now - 1000, `t1-${FEB}`));
  await notify("t1");
  assert.equal(await spend(), 0);
  setPlay("t1", "ACTIVE", year);
  await notify("t1");
  assert.equal(await spend(), 0);
  now = Date.UTC(2027, 2, 8);
  assert.equal(await spend(), 2);
  now = Date.UTC(2027, 3, 8);
  assert.equal(await spend(), 2);
});

test("пізніша дата без номера замовлення — лише доступ", async () => {
  setPlay("t1", "ACTIVE", FEB);
  await verifyPurchase(deps, "alice", "t1");
  await spend();
  now = FEB;
  setPlay("t1", "ACTIVE", MAR, { lineItems: [{ productId: "premium", expiryTime: iso(MAR) }] });
  await notify("t1");
  assert.equal(await spend(), 0);
});

test("застаріле ACTIVE після відкликання не повертає монети", async () => {
  const year = Date.UTC(2028, 0, 1);
  setPlay("t1", "ACTIVE", year);
  await verifyPurchase(deps, "alice", "t1");
  await spend();
  setPlay("t1", "EXPIRED", now, unpaid(now, `t1-${year}`));
  await notify("t1");
  setPlay("t1", "ACTIVE", year);
  await notify("t1");
  now = FEB;
  assert.equal(await spend(), 0);
});

test("без жодного номера замовлення пізніша дата монет не дає", async () => {
  const noOrder = (expiry: number) => ({ lineItems: [{ productId: "premium", expiryTime: iso(expiry) }] });
  setPlay("t1", "ACTIVE", FEB, noOrder(FEB));
  await verifyPurchase(deps, "alice", "t1");
  await spend();
  now = FEB;
  setPlay("t1", "ACTIVE", MAR, noOrder(MAR));
  await notify("t1");
  assert.equal(await spend(), 0);
});
