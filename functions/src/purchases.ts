// Перевірка покупок Google Play (TASK-062). Стан завжди беремо з Play Developer API, а не з телефона
// чи сповіщення. Токен покупки не зберігається й не пишеться в журнали: лише його хеш.
import { hashRequest, type Purchase, type QuotaStore, type StoredPeriod } from "./quota.js";

export const PACKAGE_NAME = "com.savoj.flowers";
export const PRODUCT_ID = "premium";
/** Скільки може запізнитися звістка про поновлення, щоб новий період ще рахувався з кінця попереднього. */
const LATE_RENEWAL_MS = 3 * 86_400_000;

/** Поля SubscriptionPurchaseV2, які ми читаємо. */
export interface PlaySubscription {
  subscriptionState?: string;
  startTime?: string;
  acknowledgementState?: string;
  linkedPurchaseToken?: string;
  lineItems?: PlayLineItem[];
}

export interface PlayLineItem {
  productId?: string;
  expiryTime?: string;
  latestSuccessfulOrderId?: string;
}

export interface PlayApi {
  /** null, якщо Google такої покупки не знає. Інші збої — виняток (повторити пізніше). */
  getSubscription(token: string): Promise<PlaySubscription | null>;
  acknowledge(token: string): Promise<void>;
}

export type PurchaseStatus = "active" | "inactive" | "pending" | "replaced" | "invalid";

export interface PurchaseDependencies {
  play: PlayApi;
  store: QuotaStore;
  clock?: () => number;
}

export const subscriptionKey = (token: string) => hashRequest([token]);

/**
 * Позиція нашого товару. Під час відкладеної зміни плану їх дві, одна без дати: беремо найпізнішу дату.
 */
function premiumItem(sub: PlaySubscription): PlayLineItem | undefined {
  const time = (line: PlayLineItem) => Date.parse(line.expiryTime ?? "") || 0;
  return sub.lineItems?.filter((line) => line.productId === PRODUCT_ID).sort((a, b) => time(b) - time(a))[0];
}

/**
 * Що означає стан Play для нашого обліку. Під час пільгового періоду Google подовжує expiryTime,
 * тому це лише доступ, а не оплата; під час призупинення й після відкликання доступу немає.
 */
export function purchaseFrom(sub: PlaySubscription, previous: StoredPeriod | null, now: number): Purchase | null {
  const item = premiumItem(sub);
  if (!item) return null;
  const expiry = Date.parse(item.expiryTime ?? "");
  const order = item.latestSuccessfulOrderId ? hashRequest([item.latestSuccessfulOrderId]) : null;
  switch (sub.subscriptionState) {
    case "SUBSCRIPTION_STATE_ACTIVE":
    case "SUBSCRIPTION_STATE_CANCELED": {
      if (!Number.isFinite(expiry)) return null;
      if (!previous) {
        const start = Date.parse(sub.startTime ?? "");
        return Number.isFinite(start) && expiry > now
          ? { periodStartMs: start, paidUntilMs: expiry, order, orderPaidUntilMs: expiry }
          : null;
      }
      // Пізніша дата без нового замовлення — лише доступ: запізніле списання, перенесення оплати
      // чи скасування в пільговий період нових монет не дають. Оплачене цим замовленням повертається,
      // якщо його обрізав застарілий стан (наприклад, ON_HOLD, записаний після відновлення).
      if (expiry > previous.paidUntilMs && (order === null || order === previous.order)) {
        const paidUntilMs = Math.max(previous.paidUntilMs, Math.min(previous.orderPaidUntilMs, expiry));
        return { periodStartMs: previous.periodStartMs, paidUntilMs, accessUntilMs: expiry, order: previous.order };
      }
      const renewed = expiry > previous.paidUntilMs;
      const onTime = now <= previous.accessUntilMs + LATE_RENEWAL_MS;
      const periodStartMs = renewed ? (onTime ? previous.paidUntilMs : now) : previous.periodStartMs;
      return {
        periodStartMs, paidUntilMs: expiry, order, ...(order !== previous.order ? { orderPaidUntilMs: expiry } : {}),
      };
    }
    case "SUBSCRIPTION_STATE_IN_GRACE_PERIOD":
      return previous && Number.isFinite(expiry)
        ? { periodStartMs: previous.periodStartMs, paidUntilMs: previous.paidUntilMs, accessUntilMs: expiry }
        : null;
    case "SUBSCRIPTION_STATE_ON_HOLD":
    case "SUBSCRIPTION_STATE_PAUSED":
    case "SUBSCRIPTION_STATE_EXPIRED": {
      if (!previous) return null;
      const paidUntilMs = Math.min(previous.paidUntilMs, now);
      // EXPIRED (зокрема відкликання) остаточний для цього токена: старе читання оплату не поверне.
      const final = sub.subscriptionState === "SUBSCRIPTION_STATE_EXPIRED" ? { orderPaidUntilMs: paidUntilMs } : {};
      return { periodStartMs: previous.periodStartMs, paidUntilMs, ...final };
    }
    default:
      return null;
  }
}

async function apply(deps: PurchaseDependencies, token: string, sub: PlaySubscription) {
  const now = (deps.clock ?? Date.now)();
  const replaces = sub.linkedPurchaseToken ? subscriptionKey(sub.linkedPurchaseToken) : undefined;
  return deps.store.applyPurchase(
    subscriptionKey(token), (previous) => purchaseFrom(sub, previous, now), replaces);
}

/** Виклик із застосунку після купівлі або відновлення: перевіряє, прив'язує до людини, підтверджує. */
export async function verifyPurchase(
  deps: PurchaseDependencies, uid: string, token: string,
): Promise<PurchaseStatus> {
  const sub = await deps.play.getSubscription(token);
  if (!sub) return "invalid";
  if (sub.subscriptionState === "SUBSCRIPTION_STATE_PENDING") return "pending";
  if (!premiumItem(sub)) return "invalid";
  const state = await apply(deps, token, sub);
  if (!state) return "inactive";
  if (state.replaced) return "replaced";
  // Неактивну покупку не прив'язуємо: вона витіснила б чинну.
  if (state.accessUntilMs <= (deps.clock ?? Date.now)()) return "inactive";
  await deps.store.linkPurchase(uid, subscriptionKey(token));
  // Без підтвердження за три дні Google повертає гроші; робимо це лише після прив'язки.
  if (sub.acknowledgementState === "ACKNOWLEDGEMENT_STATE_PENDING") await deps.play.acknowledge(token);
  return "active";
}

/**
 * Сповіщення Google в реальному часі: лише привід перепитати стан. Нікого не прив'язує; підтверджує
 * лише вже прив'язану покупку — якщо застосунок так і не зміг її перевірити, Google поверне гроші.
 */
export async function handleNotification(deps: PurchaseDependencies, data: unknown): Promise<void> {
  if (typeof data !== "object" || data === null) return;
  const message = data as {
    packageName?: unknown;
    subscriptionNotification?: { purchaseToken?: unknown };
    voidedPurchaseNotification?: { purchaseToken?: unknown; productType?: unknown };
  };
  if (message.packageName !== PACKAGE_NAME) return;
  const voided = message.voidedPurchaseNotification;
  const token = message.subscriptionNotification?.purchaseToken ??
    (voided?.productType === 1 ? voided.purchaseToken : undefined);
  if (typeof token !== "string" || !token) return;
  const sub = await deps.play.getSubscription(token);
  if (!sub || sub.subscriptionState === "SUBSCRIPTION_STATE_PENDING") return;
  const state = await apply(deps, token, sub);
  if (state?.linked && !state.replaced && state.accessUntilMs > (deps.clock ?? Date.now)() &&
      sub.acknowledgementState === "ACKNOWLEDGEMENT_STATE_PENDING") {
    await deps.play.acknowledge(token);
  }
}
