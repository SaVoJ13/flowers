// Порядок однієї відповіді: перевірка → резерв → модель → перевірка відповіді → списання.
import type { Firestore } from "firebase-admin/firestore";
import { actualMicroUsd, buildModelRequest, parseModelConfig, worstCaseMicroUsd,
  type ModelRequest, type ModelResponse, type ModelUsage } from "./model.js";
import { BadRequest, parseRequest, requestHash } from "./request.js";
import { usableReply } from "./reply.js";
import { QuotaStore, type Balance } from "./quota.js";

export type ErrorCode =
  | "unauthenticated" | "failed-precondition" | "invalid-argument" | "resource-exhausted" | "unavailable"
  | "deadline-exceeded";

/** У повідомленні й details лише коди: тексти людини не потрапляють ні в помилки, ні в журнали. */
export class LiaError extends Error {
  constructor(
    readonly code: ErrorCode,
    readonly reason: string,
    readonly resetsAt: number | null = null,
  ) {
    super(reason);
  }
}

export interface Caller {
  uid: string | undefined;
  /** App Check пройдено. */
  attested: boolean;
  /** Одноразовий токен уже використовували: Firebase сам таке не відхиляє. */
  tokenAlreadyConsumed: boolean;
}

export interface LiaReply {
  text: string;
  balance: Balance;
  tokens: ModelUsage | null;
}

export interface Dependencies {
  db: Firestore;
  generate: (request: ModelRequest, signal: AbortSignal) => Promise<ModelResponse>;
  clock?: () => number;
  /** Менше за тайм-аут функції, щоб встигнути записати результат. */
  modelTimeoutMs?: number;
  log?: (reason: string) => void;
}

/** Застосунок чекає чат 90 с: пізнішу відповідь людина не побачить, тож і монету не списуємо. */
const CHAT_TIMEOUT_MS = 80_000;

export async function handleLiaRequest(deps: Dependencies, caller: Caller, data: unknown): Promise<LiaReply> {
  if (!caller.uid) throw new LiaError("unauthenticated", "NO_USER");
  if (!caller.attested || caller.tokenAlreadyConsumed) throw new LiaError("failed-precondition", "APP_CHECK");
  const log = deps.log ?? (() => {});

  let request;
  try {
    request = parseRequest(data);
  } catch (error) {
    if (error instanceof BadRequest) throw new LiaError("invalid-argument", "BAD_REQUEST");
    throw error;
  }

  const store = new QuotaStore(deps.db, deps.clock);
  // Будь-яка власна несправність (конфіг, черга в базі) для людини — «тимчасово недоступно».
  const guard = async <T>(reason: string, work: () => Promise<T>): Promise<T> => {
    try {
      return await work();
    } catch {
      log(reason);
      throw new LiaError("unavailable", reason);
    }
  };

  const config = await guard("CONFIG_READ", async () =>
    parseModelConfig((await deps.db.doc("config/quota").get()).data()));
  if (!config) throw new LiaError("unavailable", "DISABLED");

  const reservation = await guard("RESERVE", () => store.reserve({
    uid: caller.uid!,
    actionId: request.actionId,
    kind: request.kind,
    requestHash: requestHash(request),
    worstCaseMicroUsd: worstCaseMicroUsd(request, config),
  }));
  if (!reservation.ok) {
    const temporary = reservation.reason === "DISABLED" || reservation.reason === "IN_PROGRESS" ||
      reservation.reason.startsWith("BUDGET");
    throw new LiaError(temporary ? "unavailable" : "resource-exhausted", reservation.reason, reservation.resetsAt);
  }

  const abort = new AbortController();
  let timer: NodeJS.Timeout | undefined;
  let response: ModelResponse;
  try {
    const timeout = new Promise<never>((_, reject) => {
      timer = setTimeout(() => {
        abort.abort();
        reject(new LiaError("deadline-exceeded", "MODEL_TIMEOUT"));
      }, deps.modelTimeoutMs ?? (request.kind === "chat" ? CHAT_TIMEOUT_MS : 100_000));
    });
    response = await Promise.race([deps.generate(buildModelRequest(request, config), abort.signal), timeout]);
  } catch (error) {
    const failure = error instanceof LiaError ? error : new LiaError("unavailable", "MODEL_ERROR");
    log(failure.reason);
    await guard("SETTLE", () => store.settle(reservation.ticket, { success: false, actualMicroUsd: null }));
    throw failure;
  } finally {
    clearTimeout(timer);
  }

  const text = usableReply(request.kind, response);
  const success = text !== null;
  const settlement = await guard("SETTLE", () =>
    store.settle(reservation.ticket, { success, actualMicroUsd: actualMicroUsd(response.usage, config) }));
  if (text === null) {
    log("BAD_REPLY");
    throw new LiaError("unavailable", "BAD_REPLY");
  }
  // Резерв прострочений або чужий: відповідь не списана, тож і не віддається.
  if (!settlement.applied) throw new LiaError("unavailable", "STALE");
  return { text, balance: settlement.balance, tokens: response.usage };
}
