// Гаманець монет Лії (TASK-062; 1 монета = 1 відповідь). Три джерела: безкоштовні разові, за рекламу,
// Premium на кожен оплачений місяць (рішення Власника 2026-12-28, DECISIONS.md).
// Два кроки навколо виклику моделі: reserve() до, settle() після. Усі числа беруться з config/quota.
import { createHash, randomUUID } from "node:crypto";
import { FieldValue, Firestore, Timestamp, type Transaction } from "firebase-admin/firestore";

export type Kind = "card" | "identify" | "diagnose" | "chat";

export interface QuotaConfig {
  enabled: boolean;
  /** Разові монети на людину; не поновлюються. */
  freeCoins: number;
  /** Монети за кожен оплачений місяць; невикористані згорають. */
  premiumMonthlyCoins: number;
  /** Скільки монет за рекламу можна отримати за день (UTC). */
  adCoinsPerDay: number;
  dayAttemptLimit: number;
  monthAttemptLimit: number;
  premiumDayAttemptLimit: number;
  premiumMonthAttemptLimit: number;
  dayCardLimit: number;
  monthCardLimit: number;
  dayBudgetMicroUsd: number;
  monthBudgetMicroUsd: number;
  /** Частка спільного бюджету, доступна тим, хто без Premium: решта лишається платникам. */
  freeDayBudgetMicroUsd: number;
  freeMonthBudgetMicroUsd: number;
  maxAttemptsPerAction: number;
}

export type DenyReason =
  | "DISABLED"
  | "IN_PROGRESS"
  | "ACTION_LIMIT"
  | "NO_COINS"
  | "ATTEMPT_DAY"
  | "ATTEMPT_MONTH"
  | "CARD_DAY"
  | "CARD_MONTH"
  | "BUDGET_DAY"
  | "BUDGET_MONTH";

export interface ReserveRequest {
  uid: string;
  /** Один на дію людини; повтор того самого запиту надсилається з тим самим значенням. */
  actionId: string;
  kind: Kind;
  /** Хеш повного початкового запиту (kind, тексти, фото, мова); див. hashRequest. */
  requestHash: string;
  /** Найбільша можлива вартість виклику; рахує той, хто знає модель і її ціни. */
  worstCaseMicroUsd: number;
}

export interface Ticket {
  uid: string;
  actionKey: string;
  token: string;
  kind: Kind;
  day: string;
  month: string;
  worstCaseMicroUsd: number;
  /** Звідки буде списано монету; null, якщо ця дія монети не потребує. */
  source: Source | null;
  /** Оплачено монетою Premium: не входить у бюджет безкоштовних. */
  premium: boolean;
}

export type Source = "premium" | "ad" | "free";

export interface Balance {
  premium: number;
  ad: number;
  free: number;
  /** Коли поновляться монети Premium; null без Premium. */
  resetsAt: number | null;
}

export type ReserveResult =
  | { ok: true; ticket: Ticket; balance: Balance }
  | { ok: false; reason: DenyReason; resetsAt: number | null };

export interface Settlement {
  /** false: квиток уже чужий або прострочений. Тоді текст відповіді людині не віддавати. */
  applied: boolean;
  balance: Balance;
}

export interface Outcome {
  success: boolean;
  /** null, якщо лічильників токенів немає: тоді в бюджеті лишається найбільша вартість. */
  actualMicroUsd: number | null;
}

/** Довший за тайм-аут функції (120 с), щоб живий виклик не втратив свій резерв. */
export const HOLD_MS = 5 * 60_000;
export const REPEAT_WINDOW_MS = 10 * 60_000;
const DAY_MS = 86_400_000;
/** Разом із паузами SDK між спробами має вкладатися в тайм-аут функції. */
const TX_OPTIONS = { maxAttempts: 8 };

/** Без строку зберігання: інакше безкоштовні монети видалися б удруге. */
interface UserDoc {
  freeUsed: number;
  adCoins: number;
  /** Ключ підписки (хеш purchaseToken) або null. */
  subscription: string | null;
  month: string;
  monthAttempts: number;
  monthCards: number;
  day: string;
  dayAttempts: number;
  dayCards: number;
  dayAdRewards: number;
  /** actionKey -> резерв монети з безкоштовних або рекламних. */
  holds: Record<string, Hold>;
}

interface Hold {
  until: number;
  source: Source;
}

/**
 * Спільна для всіх пристроїв, що відновили ту саму покупку. Тут і ліміти спроб Premium:
 * інакше кілька анонімних входів з однією покупкою множили б їх.
 */
interface SubscriptionDoc {
  /** Початок оплаченого періоду (місяця або року). */
  periodStartMs: number;
  /**
   * Звідки рахувати місяці: початок періоду, а коли він почався всередині вже виданого місяця —
   * кінець того місяця. Фіксується один раз на період.
   */
  anchorMs: number;
  paidUntilMs: number;
  /** До коли є доступ: довше за paidUntilMs у пільговий період, нових монет він не дає. */
  accessUntilMs: number;
  /** Місяць, за який видано монети, і витрачене з них. */
  windowStartMs: number;
  windowEndMs: number;
  used: number;
  holds: Record<string, number>;
  /** Ключ покупки, що замінила цю (зміна плану): її більше не відкрити. */
  replacedBy: string | null;
  order: string | null;
  orderPaidUntilMs: number;
  /** Хоч одна людина прив'язала покупку: тоді її можна підтверджувати й зі сповіщення. */
  linked: boolean;
  day: string;
  dayAttempts: number;
  month: string;
  monthAttempts: number;
}

/** Що вже відомо про покупку: з цього рахують початок нового періоду. */
export interface StoredPeriod {
  periodStartMs: number;
  paidUntilMs: number;
  accessUntilMs: number;
  /** Хеш номера останнього оплаченого замовлення. */
  order: string | null;
  /** До коли це замовлення оплатило: щоб відновити дату після застарілого стану з Google. */
  orderPaidUntilMs: number;
}

export interface Purchase {
  /** Хеш номера останнього оплаченого замовлення; без нього лишається попередній. */
  order?: string | null;
  /** Кінець оплаченого цим замовленням; передається лише з новим замовленням. */
  orderPaidUntilMs?: number;
  /**
   * Початок оплаченого періоду: перша покупка — її час; поновлення — попередній paidUntilMs;
   * відновлення після перерви в оплаті — дата відновлення.
   */
  periodStartMs: number;
  /** Кінець оплаченого. Повернення коштів або відкликання: теперішній або минулий час. */
  paidUntilMs: number;
  /** Пільговий період; без нього доступ закінчується разом з оплатою. */
  accessUntilMs?: number;
}

interface ActionDoc {
  firstAtMs: number;
  attempts: number;
  charged: boolean;
  token: string | null;
  /** Параметри поточного квитка: повтор транзакції має повернути той самий. */
  source: Source | null;
  premium: boolean;
  /** Підписка й оплачений місяць, з яких зарезервовано монету Premium. */
  subscription: string | null;
  windowStartMs: number;
  /** День і місяць, на які записано бюджет поточного квитка. */
  day: string;
  month: string;
  /** Квиток останнього зарахованого settle: повтор транзакції не повинен виглядати як чужий. */
  settledToken: string | null;
  inFlightUntilMs: number;
  expireAt: Timestamp;
}

const dayKey = (now: number) => new Date(now).toISOString().slice(0, 10);
const monthKey = (now: number) => new Date(now).toISOString().slice(0, 7);
const nextDay = (now: number) => (Math.floor(now / DAY_MS) + 1) * DAY_MS;
const nextMonth = (now: number) => {
  const d = new Date(now);
  return Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + 1, 1);
};

/** Той самий день наступних місяців; у коротшому місяці — його останній день. */
function addMonths(ms: number, count: number): number {
  const d = new Date(ms);
  const lastDay = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + count + 1, 0)).getUTCDate();
  return Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + count, Math.min(d.getUTCDate(), lastDay),
    d.getUTCHours(), d.getUTCMinutes(), d.getUTCSeconds(), d.getUTCMilliseconds());
}

/** Поточний оплачений місяць (і для річної підписки теж) або null, якщо підписка не діє. */
export function premiumWindow(startMs: number, paidUntilMs: number, now: number) {
  if (now < startMs || now >= paidUntilMs) return null;
  let index = 0;
  while (addMonths(startMs, index + 1) <= now) index += 1;
  return { startMs: addMonths(startMs, index), endMs: Math.min(addMonths(startMs, index + 1), paidUntilMs) };
}

export function hashRequest(parts: readonly string[]): string {
  // JSON, а не склеювання: інакше ["ab","c"] і ["a","bc"] дали б один хеш.
  return createHash("sha256").update(JSON.stringify(parts)).digest("hex");
}

const NUMBER_FIELDS = [
  "freeCoins",
  "premiumMonthlyCoins",
  "adCoinsPerDay",
  "dayAttemptLimit",
  "monthAttemptLimit",
  "premiumDayAttemptLimit",
  "premiumMonthAttemptLimit",
  "dayCardLimit",
  "monthCardLimit",
  "dayBudgetMicroUsd",
  "monthBudgetMicroUsd",
  "freeDayBudgetMicroUsd",
  "freeMonthBudgetMicroUsd",
  "maxAttemptsPerAction",
] as const;

/** Без повного й правильного config/quota сервер відмовляє: вбудованих чисел немає. */
export function parseConfig(data: Record<string, unknown> | undefined): QuotaConfig | null {
  if (!data || data.enabled !== true) return null;
  for (const field of NUMBER_FIELDS) {
    const value = data[field];
    if (typeof value !== "number" || !Number.isSafeInteger(value) || value < 0) return null;
  }
  return data as unknown as QuotaConfig;
}

function checkedUid(uid: string): string {
  if (!uid || uid.includes("/")) throw new Error("invalid uid");
  return uid;
}

function checkedSubscription(key: string): void {
  if (!/^[0-9a-f]{64}$/.test(key)) throw new Error("invalid subscription");
}

function validate(request: ReserveRequest): void {
  checkedUid(request.uid);
  if (!/^[A-Za-z0-9_-]{8,64}$/.test(request.actionId)) throw new Error("invalid actionId");
  if (!/^[0-9a-f]{64}$/.test(request.requestHash)) throw new Error("invalid requestHash");
  if (!Number.isSafeInteger(request.worstCaseMicroUsd) || request.worstCaseMicroUsd <= 0) {
    throw new Error("invalid worstCaseMicroUsd");
  }
}

/** Годинник екземпляра може відставати: назад у вже записаний день чи місяць не повертаємось. */
const notBefore = (stored: UserDoc | undefined, now: number) => (stored ? Math.max(now, Date.parse(stored.day)) : now);

/** Стан людини на момент now: лічильники минулих місяця й дня обнулені, прострочені резерви прибрані. */
function currentUser(stored: UserDoc | undefined, at: number, now: number): UserDoc {
  const sameMonth = stored?.month === monthKey(at);
  const sameDay = stored?.day === dayKey(at);
  return {
    freeUsed: stored?.freeUsed ?? 0,
    adCoins: stored?.adCoins ?? 0,
    subscription: stored?.subscription ?? null,
    month: monthKey(at),
    monthAttempts: sameMonth ? stored!.monthAttempts : 0,
    monthCards: sameMonth ? stored!.monthCards : 0,
    day: dayKey(at),
    dayAttempts: sameDay ? stored!.dayAttempts : 0,
    dayCards: sameDay ? stored!.dayCards : 0,
    dayAdRewards: sameDay ? stored!.dayAdRewards : 0,
    holds: Object.fromEntries(Object.entries(stored?.holds ?? {}).filter(([, hold]) => hold.until > now)),
  };
}

/** Коротший залишок оплати не дає ще однієї норми, а приєднується до попереднього місяця. */
const MIN_WINDOW_MS = 20 * DAY_MS;

/**
 * Підписка на момент now або null без доступу. Нові монети:
 * - нова оплата, що почалася після кінця виданого місяця;
 * - інакше (річна підписка або доплата посеред місяця) — коли виданий місяць скінчився й
 *   оплачено ще щонайменше MIN_WINDOW_MS; виданий місяць не подовжується.
 * Тож пільгові дні, зсув дат чи годинник монет не повторюють.
 */
function currentSubscription(stored: SubscriptionDoc | undefined, now: number) {
  if (!stored || now >= stored.accessUntilMs) return null;
  const { periodStartMs, paidUntilMs } = stored;
  const ref = Math.min(now, paidUntilMs - 1);
  let { windowStartMs: start, windowEndMs: end, used } = stored;
  if (periodStartMs >= end) {
    const window = premiumWindow(periodStartMs, paidUntilMs, ref);
    if (window) [start, end, used] = [window.startMs, window.endMs, 0];
  } else {
    while (ref >= end && paidUntilMs - end >= MIN_WINDOW_MS) {
      let months = 1;
      while (addMonths(stored.anchorMs, months) < end + MIN_WINDOW_MS) months += 1;
      [start, end, used] = [end, Math.min(addMonths(stored.anchorMs, months), paidUntilMs), 0];
    }
    if (ref >= end) end = Math.max(end, paidUntilMs);
  }
  if (end === 0) return null;
  const sameDay = stored.day === dayKey(now);
  const sameMonth = stored.month === monthKey(now);
  const doc: SubscriptionDoc = {
    ...stored,
    windowStartMs: start,
    windowEndMs: end,
    used,
    holds: Object.fromEntries(Object.entries(stored.holds).filter(([, until]) => until > now)),
    day: dayKey(now),
    dayAttempts: sameDay ? stored.dayAttempts : 0,
    month: monthKey(now),
    monthAttempts: sameMonth ? stored.monthAttempts : 0,
  };
  // У пільговий період дати поновлення ще немає.
  return { doc, endMs: end > now ? end : null };
}

type Subscription = ReturnType<typeof currentSubscription>;

function balanceOf(config: Partial<QuotaConfig>, user: UserDoc, sub: Subscription): Balance {
  return {
    premium: sub ? Math.max(0, (config.premiumMonthlyCoins ?? 0) - sub.doc.used) : 0,
    ad: user.adCoins,
    free: Math.max(0, (config.freeCoins ?? 0) - user.freeUsed),
    resetsAt: sub?.endMs ?? null,
  };
}

/** Спершу те, що згорає (Premium), потім зароблене рекламою, потім разові. */
function pickSource(config: QuotaConfig, user: UserDoc, sub: Subscription): Source | null {
  const balance = balanceOf(config, user, sub);
  const held = (source: Source) => Object.values(user.holds).filter((hold) => hold.source === source).length;
  if (sub && balance.premium > Object.keys(sub.doc.holds).length) return "premium";
  if (balance.ad > held("ad")) return "ad";
  if (balance.free > held("free")) return "free";
  return null;
}

export class QuotaStore {
  constructor(
    private readonly db: Firestore,
    private readonly clock: () => number = Date.now,
  ) {}

  /**
   * Стан покупки з Google Play. Викликати лише після перевірки покупки на сервері (subscription — хеш
   * purchaseToken), з актуальним станом: старіший виклик перепише новіший. Людей не прив'язує.
   */
  async applyPurchase(
    subscription: string,
    purchase: Purchase | ((previous: StoredPeriod | null) => Purchase | null),
    replaces?: string,
  ): Promise<{ accessUntilMs: number; replaced: boolean; linked: boolean } | null> {
    checkedSubscription(subscription);
    if (replaces !== undefined) checkedSubscription(replaces);
    const ref = this.db.doc(`subscriptions/${subscription}`);
    const oldRef = replaces && replaces !== subscription ? this.db.doc(`subscriptions/${replaces}`) : null;
    return this.db.runTransaction(async (tx) => {
      const now = this.clock();
      const previous = (await tx.get(ref)).data() as SubscriptionDoc | undefined;
      const old = oldRef ? ((await tx.get(oldRef)).data() as SubscriptionDoc | undefined) : undefined;
      if (previous?.replacedBy) return { accessUntilMs: previous.accessUntilMs, replaced: true, linked: previous.linked };
      const state = typeof purchase === "function" ? purchase(previous ?? null) : purchase;
      if (!state) return null;
      const { periodStartMs, paidUntilMs } = state;
      const accessUntilMs = Math.max(state.accessUntilMs ?? paidUntilMs, paidUntilMs);
      if (![periodStartMs, paidUntilMs, accessUntilMs].every(Number.isSafeInteger)) throw new Error("invalid period");
      // Нова покупка замість старої успадковує місяць і витрачене.
      const base: SubscriptionDoc = previous ?? {
        periodStartMs, anchorMs: periodStartMs, paidUntilMs, accessUntilMs,
        windowStartMs: old?.windowStartMs ?? 0,
        windowEndMs: old?.windowEndMs ?? 0,
        used: old?.used ?? 0,
        holds: {},
        replacedBy: null,
        order: null,
        orderPaidUntilMs: 0,
        linked: false,
        day: old?.day ?? "",
        dayAttempts: old?.dayAttempts ?? 0,
        month: old?.month ?? "",
        monthAttempts: old?.monthAttempts ?? 0,
      };
      const samePeriod = previous?.periodStartMs === periodStartMs;
      const anchorMs = samePeriod ? previous.anchorMs : Math.max(periodStartMs, base.windowEndMs);
      const order = state.order ?? base.order;
      const orderPaidUntilMs = state.orderPaidUntilMs ?? base.orderPaidUntilMs;
      const doc: SubscriptionDoc = {
        ...base, periodStartMs, anchorMs, paidUntilMs, accessUntilMs, order, orderPaidUntilMs,
      };
      // Місяць фіксується одразу, щоб наступна зміна дат не видала його вдруге.
      tx.set(ref, currentSubscription(doc, now)?.doc ?? doc);
      if (oldRef && old) tx.update(oldRef, { paidUntilMs: now, accessUntilMs: now, replacedBy: subscription });
      return { accessUntilMs, replaced: false, linked: doc.linked };
    }, TX_OPTIONS);
  }

  /** Прив'язує людину до вже перевіреної покупки: після купівлі або відновлення на іншому пристрої. */
  async linkPurchase(uid: string, subscription: string): Promise<void> {
    checkedSubscription(subscription);
    const userRef = this.db.doc(`quota/${checkedUid(uid)}`);
    const subRef = this.db.doc(`subscriptions/${subscription}`);
    await this.db.runTransaction(async (tx) => {
      const now = this.clock();
      const [userSnap, subSnap] = await tx.getAll(userRef, subRef);
      if (!subSnap.exists) throw new Error("unknown subscription");
      if ((subSnap.data() as SubscriptionDoc).replacedBy) throw new Error("replaced subscription");
      const stored = userSnap.data() as UserDoc | undefined;
      tx.set(userRef, { ...currentUser(stored, notBefore(stored, now), now), subscription });
      tx.update(subRef, { linked: true });
    }, TX_OPTIONS);
  }

  /**
   * Одна монета за переглянуту рекламу. Викликати лише з перевіреного зворотного виклику рекламної
   * мережі (AdMob SSV), не з телефона. rewardId робить повтор безпечним; позначки перегляду живуть
   * 62 дні, тож той виклик мусить відхиляти старіші за часом. Кидає помилку, якщо сервер вимкнено:
   * тоді мережа має повторити.
   */
  async grantAdCoin(uid: string, rewardId: string): Promise<"granted" | "duplicate" | "limit"> {
    if (!rewardId || rewardId.length > 256) throw new Error("invalid rewardId");
    const userRef = this.db.doc(`quota/${checkedUid(uid)}`);
    // Спільний для всіх людей: той самий перегляд не зарахувати двом.
    const rewardRef = this.db.doc(`adRewards/${hashRequest([rewardId])}`);
    return this.db.runTransaction(async (tx) => {
      const now = this.clock();
      const [configSnap, userSnap, rewardSnap] = await tx.getAll(this.db.doc("config/quota"), userRef, rewardRef);
      const config = parseConfig(configSnap.data());
      if (!config) throw new Error("disabled");
      if (rewardSnap.exists) return "duplicate";
      const stored = userSnap.data() as UserDoc | undefined;
      const user = currentUser(stored, notBefore(stored, now), now);
      if (user.dayAdRewards >= config.adCoinsPerDay) return "limit";
      user.adCoins += 1;
      user.dayAdRewards += 1;
      tx.set(userRef, user);
      tx.set(rewardRef, { expireAt: Timestamp.fromMillis(now + 62 * DAY_MS) });
      return "granted";
    }, TX_OPTIONS);
  }

  async reserve(request: ReserveRequest): Promise<ReserveResult> {
    validate(request);
    const { uid, kind, worstCaseMicroUsd } = request;
    // Інший зміст під тим самим actionId дає інший ключ, тобто нову платну дію.
    const actionKey = hashRequest([request.actionId, kind, request.requestHash]);
    const userRef = this.db.doc(`quota/${uid}`);
    const actionRef = userRef.collection("actions").doc(actionKey);
    // Поза транзакцією: якщо SDK повторить уже записану транзакцію, вона впізнає свій резерв.
    const token = randomUUID();

    return this.db.runTransaction(async (tx): Promise<ReserveResult> => {
      const now = this.clock();
      const [configSnap, userSnap, actionSnap] = await tx.getAll(this.db.doc("config/quota"), userRef, actionRef);

      const config = parseConfig(configSnap.data());
      if (!config) return { ok: false, reason: "DISABLED", resetsAt: null };

      const stored = userSnap.data() as UserDoc | undefined;
      const at = notBefore(stored, now);
      const user = currentUser(stored, at, now);
      const { day, month } = user;
      const subRef = user.subscription ? this.db.doc(`subscriptions/${user.subscription}`) : null;
      const sub = currentSubscription(
        subRef ? ((await tx.get(subRef)).data() as SubscriptionDoc | undefined) : undefined, now);
      const premium = sub !== null;
      const granted = (
        ticketDay: string, ticketMonth: string, source: Source | null, paid: boolean,
      ): ReserveResult => ({
        ok: true,
        ticket: {
          uid, actionKey, token, kind, day: ticketDay, month: ticketMonth, worstCaseMicroUsd,
          source, premium: paid,
        },
        balance: balanceOf(config, user, sub),
      });
      const previous = actionSnap.data() as ActionDoc | undefined;
      // Повтор після півночі: квиток мусить вказувати на день, куди вже записано бюджет.
      if (previous?.token === token) return granted(previous.day, previous.month, previous.source, previous.premium);
      if (previous && previous.token !== null && previous.inFlightUntilMs > now) {
        return { ok: false, reason: "IN_PROGRESS", resetsAt: previous.inFlightUntilMs };
      }
      const repeat = previous && now - previous.firstAtMs < REPEAT_WINDOW_MS ? previous : undefined;
      if (repeat && repeat.attempts >= config.maxAttemptsPerAction) {
        return { ok: false, reason: "ACTION_LIMIT", resetsAt: repeat.firstAtMs + REPEAT_WINDOW_MS };
      }

      const deny = (reason: DenyReason, resetsAt: number | null): ReserveResult => ({ ok: false, reason, resetsAt });
      const needsCoin = kind !== "card" && !repeat?.charged;
      const source = needsCoin ? pickSource(config, user, sub) : null;
      // З бюджету безкоштовних: разові й рекламні монети та все без Premium. Картки передплатника — ні.
      const paid = source ? source === "premium" : premium;
      if (kind === "card") {
        if (user.monthCards >= config.monthCardLimit) return deny("CARD_MONTH", nextMonth(at));
        if (user.dayCards >= config.dayCardLimit) return deny("CARD_DAY", nextDay(at));
      } else {
        if (needsCoin && !source) {
          // Монета є, але її тримає запит, що ще виконується: це не «монет немає».
          const balance = balanceOf(config, user, sub);
          if (balance.premium + balance.ad + balance.free > 0) {
            const holds = [...Object.values(sub?.doc.holds ?? {}), ...Object.values(user.holds).map((h) => h.until)];
            return deny("IN_PROGRESS", Math.min(...holds));
          }
          return deny("NO_COINS", sub?.endMs ?? null);
        }
        const counters = sub ? sub.doc : user;
        const monthLimit = sub ? config.premiumMonthAttemptLimit : config.monthAttemptLimit;
        const dayLimit = sub ? config.premiumDayAttemptLimit : config.dayAttemptLimit;
        if (counters.monthAttempts >= monthLimit) return deny("ATTEMPT_MONTH", nextMonth(at));
        if (counters.dayAttempts >= dayLimit) return deny("ATTEMPT_DAY", nextDay(at));
      }
      // Спільні документи читаємо лише після особистих перевірок: відмови не створюють на них черги.
      const dayRef = this.db.doc(`stats/${day}`);
      const monthRef = this.db.doc(`stats/${month}`);
      const [daySnap, monthSnap] = await tx.getAll(dayRef, monthRef);
      const spent = (data: FirebaseFirestore.DocumentData | undefined, field = "spentMicroUsd") =>
        (data?.[field] as number) ?? 0;
      if (!paid) {
        if (spent(monthSnap.data(), "freeSpentMicroUsd") + worstCaseMicroUsd > config.freeMonthBudgetMicroUsd) {
          return deny("BUDGET_MONTH", nextMonth(at));
        }
        if (spent(daySnap.data(), "freeSpentMicroUsd") + worstCaseMicroUsd > config.freeDayBudgetMicroUsd) {
          return deny("BUDGET_DAY", nextDay(at));
        }
      }
      if (spent(monthSnap.data()) + worstCaseMicroUsd > config.monthBudgetMicroUsd) {
        return deny("BUDGET_MONTH", nextMonth(at));
      }
      if (spent(daySnap.data()) + worstCaseMicroUsd > config.dayBudgetMicroUsd) {
        return deny("BUDGET_DAY", nextDay(at));
      }

      const firstToday = user.dayAttempts + user.dayCards === 0 && (sub?.doc.dayAttempts ?? 0) === 0;
      if (kind === "card") {
        user.dayCards += 1;
        user.monthCards += 1;
      } else {
        const counters = sub ? sub.doc : user;
        counters.dayAttempts += 1;
        counters.monthAttempts += 1;
        if (source === "premium") sub!.doc.holds[actionKey] = now + HOLD_MS;
        else if (source) user.holds[actionKey] = { until: now + HOLD_MS, source };
      }
      const action: ActionDoc = {
        firstAtMs: repeat?.firstAtMs ?? now,
        attempts: (repeat?.attempts ?? 0) + 1,
        charged: repeat?.charged ?? false,
        token,
        source,
        premium: paid,
        subscription: source === "premium" ? user.subscription : null,
        windowStartMs: source === "premium" ? sub!.doc.windowStartMs : 0,
        day,
        month,
        settledToken: previous?.settledToken ?? null,
        inFlightUntilMs: now + HOLD_MS,
        expireAt: Timestamp.fromMillis(now + DAY_MS),
      };
      tx.set(userRef, user);
      tx.set(actionRef, action);
      if (sub && subRef) tx.set(subRef, sub.doc);
      const totals = { spent: worstCaseMicroUsd, freeSpent: paid ? 0 : worstCaseMicroUsd, attempts: 1, cards: kind === "card" ? 1 : 0 };
      this.addStats(tx, dayRef, now, { ...totals, users: firstToday ? 1 : 0 });
      this.addStats(tx, monthRef, now, totals);

      return granted(day, month, source, paid);
    }, TX_OPTIONS);
  }

  /** Повторний виклик з тим самим квитком нічого не змінює. */
  async settle(ticket: Ticket, outcome: Outcome): Promise<Settlement> {
    const userRef = this.db.doc(`quota/${ticket.uid}`);
    const actionRef = userRef.collection("actions").doc(ticket.actionKey);
    const actual = outcome.actualMicroUsd;
    if (actual !== null && (!Number.isSafeInteger(actual) || actual < 0)) throw new Error("invalid actualMicroUsd");

    return this.db.runTransaction(async (tx) => {
      const now = this.clock();
      const [configSnap, userSnap, actionSnap] = await tx.getAll(this.db.doc("config/quota"), userRef, actionRef);
      const stored = userSnap.data() as UserDoc | undefined;
      const at = notBefore(stored, now);
      const user = currentUser(stored, at, now);
      const action = actionSnap.data() as ActionDoc | undefined;
      // Підписка, з якої резервували; інакше — нинішня, щоб показати баланс.
      const key = action?.subscription ?? user.subscription;
      const subRef = key ? this.db.doc(`subscriptions/${key}`) : null;
      const sub = currentSubscription(
        subRef ? ((await tx.get(subRef)).data() as SubscriptionDoc | undefined) : undefined, now);
      const config = (configSnap.data() ?? {}) as Partial<QuotaConfig>;

      const result = (applied: boolean): Settlement => ({ applied, balance: balanceOf(config, user, sub) });
      if (action?.settledToken === ticket.token) return result(true);
      // Прострочений резерв уже міг зайняти хтось інший: не списуємо, у бюджеті лишається найбільша вартість.
      const applied = action?.token === ticket.token && action.inFlightUntilMs > now;
      if (action && applied) {
        const charge = outcome.success && ticket.source !== null && !action.charged;
        delete user.holds[ticket.actionKey];
        if (ticket.source === "premium") {
          if (sub && subRef) {
            delete sub.doc.holds[ticket.actionKey];
            // Почате минулого оплаченого місяця нову норму не зменшує.
            if (charge && sub.doc.windowStartMs === action.windowStartMs) sub.doc.used += 1;
            tx.set(subRef, sub.doc);
          }
        } else if (charge) {
          if (ticket.source === "ad") user.adCoins = Math.max(0, user.adCoins - 1);
          else user.freeUsed += 1;
        }
        tx.set(userRef, user);
        tx.update(actionRef, {
          token: null,
          settledToken: ticket.token,
          inFlightUntilMs: 0,
          charged: action.charged || charge,
        });
        const spent = actual === null ? 0 : actual - ticket.worstCaseMicroUsd;
        const totals = {
          spent,
          freeSpent: ticket.premium ? 0 : spent,
          answers: charge ? 1 : 0,
          failures: outcome.success ? 0 : 1,
        };
        this.addStats(tx, this.db.doc(`stats/${ticket.day}`), now, totals);
        this.addStats(tx, this.db.doc(`stats/${ticket.month}`), now, totals);
      }
      return result(applied);
    }, TX_OPTIONS);
  }

  private addStats(
    tx: Transaction,
    ref: FirebaseFirestore.DocumentReference,
    now: number,
    add: { spent: number; freeSpent: number; attempts?: number; cards?: number; users?: number; answers?: number; failures?: number },
  ): void {
    tx.set(
      ref,
      {
        spentMicroUsd: FieldValue.increment(add.spent),
        freeSpentMicroUsd: FieldValue.increment(add.freeSpent),
        attempts: FieldValue.increment(add.attempts ?? 0),
        cards: FieldValue.increment(add.cards ?? 0),
        users: FieldValue.increment(add.users ?? 0),
        answers: FieldValue.increment(add.answers ?? 0),
        failures: FieldValue.increment(add.failures ?? 0),
        expireAt: Timestamp.fromMillis(now + 396 * DAY_MS),
      },
      { merge: true },
    );
  }
}
