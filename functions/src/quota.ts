// Лічильник норми Лії (TASK-062, етап 1; план: docs/tasks/TASK-062-technical-plan.md §3.2–3.4).
// Два кроки навколо виклику моделі: reserve() до, settle() після. Усі числа беруться з config/quota.
import { createHash, randomUUID } from "node:crypto";
import { FieldValue, Firestore, Timestamp, type Transaction } from "firebase-admin/firestore";

export type Kind = "card" | "identify" | "diagnose" | "chat";

export interface QuotaConfig {
  enabled: boolean;
  monthlyLimit: number;
  dayAttemptLimit: number;
  monthAttemptLimit: number;
  dayCardLimit: number;
  monthCardLimit: number;
  dayBudgetMicroUsd: number;
  monthBudgetMicroUsd: number;
  maxAttemptsPerAction: number;
}

export type DenyReason =
  | "DISABLED"
  | "IN_PROGRESS"
  | "ACTION_LIMIT"
  | "REPLY_QUOTA"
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
}

export interface Usage {
  used: number;
  limit: number;
  resetsAt: number;
}

export type ReserveResult =
  | { ok: true; ticket: Ticket; usage: Usage }
  | { ok: false; reason: DenyReason; resetsAt: number | null };

export interface Settlement {
  /** false: квиток уже чужий або прострочений. Тоді текст відповіді людині не віддавати. */
  applied: boolean;
  usage: Usage;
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

interface UserDoc {
  month: string;
  monthCharged: number;
  monthAttempts: number;
  monthCards: number;
  day: string;
  dayAttempts: number;
  dayCards: number;
  /** actionKey -> коли резерв відповіді спливає. */
  holds: Record<string, number>;
  expireAt: Timestamp;
}

interface ActionDoc {
  firstAtMs: number;
  attempts: number;
  charged: boolean;
  token: string | null;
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

export function hashRequest(parts: readonly string[]): string {
  // JSON, а не склеювання: інакше ["ab","c"] і ["a","bc"] дали б один хеш.
  return createHash("sha256").update(JSON.stringify(parts)).digest("hex");
}

const NUMBER_FIELDS = [
  "monthlyLimit",
  "dayAttemptLimit",
  "monthAttemptLimit",
  "dayCardLimit",
  "monthCardLimit",
  "dayBudgetMicroUsd",
  "monthBudgetMicroUsd",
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

function validate(request: ReserveRequest): void {
  if (!request.uid || request.uid.includes("/")) throw new Error("invalid uid");
  if (!/^[A-Za-z0-9_-]{8,64}$/.test(request.actionId)) throw new Error("invalid actionId");
  if (!/^[0-9a-f]{64}$/.test(request.requestHash)) throw new Error("invalid requestHash");
  if (!Number.isSafeInteger(request.worstCaseMicroUsd) || request.worstCaseMicroUsd <= 0) {
    throw new Error("invalid worstCaseMicroUsd");
  }
}

/** Годинник екземпляра може відставати: назад у вже записаний день чи місяць не повертаємось. */
const notBefore = (stored: UserDoc | undefined, now: number) => (stored ? Math.max(now, Date.parse(stored.day)) : now);

/** Стан людини на момент now: лічильники минулих місяця й дня обнулені, прострочені резерви прибрані. */
function currentUser(stored: UserDoc | undefined, now: number): UserDoc {
  const sameMonth = stored?.month === monthKey(now);
  const sameDay = stored?.day === dayKey(now);
  return {
    month: monthKey(now),
    monthCharged: sameMonth ? stored!.monthCharged : 0,
    monthAttempts: sameMonth ? stored!.monthAttempts : 0,
    monthCards: sameMonth ? stored!.monthCards : 0,
    day: dayKey(now),
    dayAttempts: sameDay ? stored!.dayAttempts : 0,
    dayCards: sameDay ? stored!.dayCards : 0,
    holds: { ...stored?.holds },
    expireAt: Timestamp.fromMillis(now + 62 * DAY_MS),
  };
}

const liveHolds = (holds: Record<string, number>, now: number) =>
  Object.fromEntries(Object.entries(holds).filter(([, until]) => until > now));

export class QuotaStore {
  constructor(
    private readonly db: Firestore,
    private readonly clock: () => number = Date.now,
  ) {}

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
      const user = currentUser(stored, at);
      user.holds = liveHolds(user.holds, now);
      const { day, month } = user;
      const granted = (ticketDay: string, ticketMonth: string): ReserveResult => ({
        ok: true,
        ticket: { uid, actionKey, token, kind, day: ticketDay, month: ticketMonth, worstCaseMicroUsd },
        usage: { used: user.monthCharged, limit: config.monthlyLimit, resetsAt: nextMonth(at) },
      });
      const previous = actionSnap.data() as ActionDoc | undefined;
      // Повтор після півночі: квиток мусить вказувати на день, куди вже записано бюджет.
      if (previous?.token === token) return granted(previous.day, previous.month);
      if (previous && previous.token !== null && previous.inFlightUntilMs > now) {
        return { ok: false, reason: "IN_PROGRESS", resetsAt: previous.inFlightUntilMs };
      }
      const repeat = previous && now - previous.firstAtMs < REPEAT_WINDOW_MS ? previous : undefined;
      if (repeat && repeat.attempts >= config.maxAttemptsPerAction) {
        return { ok: false, reason: "ACTION_LIMIT", resetsAt: repeat.firstAtMs + REPEAT_WINDOW_MS };
      }

      const deny = (reason: DenyReason, resetsAt: number): ReserveResult => ({ ok: false, reason, resetsAt });
      const needsReply = kind !== "card" && !repeat?.charged;
      if (kind === "card") {
        if (user.monthCards >= config.monthCardLimit) return deny("CARD_MONTH", nextMonth(at));
        if (user.dayCards >= config.dayCardLimit) return deny("CARD_DAY", nextDay(at));
      } else {
        if (needsReply && user.monthCharged + Object.keys(user.holds).length >= config.monthlyLimit) {
          return deny("REPLY_QUOTA", nextMonth(at));
        }
        if (user.monthAttempts >= config.monthAttemptLimit) return deny("ATTEMPT_MONTH", nextMonth(at));
        if (user.dayAttempts >= config.dayAttemptLimit) return deny("ATTEMPT_DAY", nextDay(at));
      }
      // Спільні документи читаємо лише після особистих перевірок: відмови не створюють на них черги.
      const dayRef = this.db.doc(`stats/${day}`);
      const monthRef = this.db.doc(`stats/${month}`);
      const [daySnap, monthSnap] = await tx.getAll(dayRef, monthRef);
      const spent = (data: FirebaseFirestore.DocumentData | undefined) => (data?.spentMicroUsd as number) ?? 0;
      if (spent(monthSnap.data()) + worstCaseMicroUsd > config.monthBudgetMicroUsd) {
        return deny("BUDGET_MONTH", nextMonth(at));
      }
      if (spent(daySnap.data()) + worstCaseMicroUsd > config.dayBudgetMicroUsd) {
        return deny("BUDGET_DAY", nextDay(at));
      }

      const firstToday = user.dayAttempts + user.dayCards === 0;
      if (kind === "card") {
        user.dayCards += 1;
        user.monthCards += 1;
      } else {
        user.dayAttempts += 1;
        user.monthAttempts += 1;
        if (needsReply) user.holds[actionKey] = now + HOLD_MS;
      }
      const action: ActionDoc = {
        firstAtMs: repeat?.firstAtMs ?? now,
        attempts: (repeat?.attempts ?? 0) + 1,
        charged: repeat?.charged ?? false,
        token,
        day,
        month,
        settledToken: previous?.settledToken ?? null,
        inFlightUntilMs: now + HOLD_MS,
        expireAt: Timestamp.fromMillis(now + DAY_MS),
      };
      tx.set(userRef, user);
      tx.set(actionRef, action);
      const totals = { spent: worstCaseMicroUsd, attempts: 1, cards: kind === "card" ? 1 : 0 };
      this.addStats(tx, dayRef, now, { ...totals, users: firstToday ? 1 : 0 });
      this.addStats(tx, monthRef, now, totals);

      return granted(day, month);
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
      const user = currentUser(stored, at);
      const action = actionSnap.data() as ActionDoc | undefined;
      const limit = (configSnap.data()?.monthlyLimit as number) ?? 0;

      const result = (applied: boolean): Settlement => ({
        applied,
        usage: { used: user.monthCharged, limit, resetsAt: nextMonth(at) },
      });
      if (action?.settledToken === ticket.token) return result(true);
      // Прострочений резерв уже міг зайняти хтось інший: не списуємо, у бюджеті лишається найбільша вартість.
      const applied = action?.token === ticket.token && action.inFlightUntilMs > now;
      if (action && applied) {
        const charge = outcome.success && ticket.kind !== "card" && !action.charged;
        delete user.holds[ticket.actionKey];
        // Дію, зарезервовану минулого місяця, до нового місяця не дописуємо.
        if (charge && user.month === ticket.month) user.monthCharged += 1;
        tx.set(userRef, user);
        tx.update(actionRef, {
          token: null,
          settledToken: ticket.token,
          inFlightUntilMs: 0,
          charged: action.charged || charge,
        });
        const totals = {
          spent: actual === null ? 0 : actual - ticket.worstCaseMicroUsd,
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
    add: { spent: number; attempts?: number; cards?: number; users?: number; answers?: number; failures?: number },
  ): void {
    tx.set(
      ref,
      {
        spentMicroUsd: FieldValue.increment(add.spent),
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
