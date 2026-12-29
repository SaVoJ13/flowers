// Перевірка того, що прислав клієнт. Клієнтові не довіряємо: зайве або завелике відхиляється.
import { createHash } from "node:crypto";
import type { Language } from "./prompts.js";
import { hashRequest, type Kind } from "./quota.js";

/** PlantChatContextBuilder.MAX_TOTAL_PROMPT_CHARS */
export const MAX_TEXT_CHARS = 60_000;
export const MAX_IMAGE_BYTES = 4 * 1024 * 1024;
export const MAX_PLANT_QUERY_CHARS = 100;
export const MAX_MEASURES = 5;

const KINDS: readonly string[] = ["card", "identify", "diagnose", "chat"];
const LANGUAGES: readonly string[] = ["uk", "en", "de", "es", "ru"];
/** Лише «число або діапазон + одиниця», як знаходить UngroundedFacts. */
const MEASURE = /^(?:\d{1,8}(?:[.,]\d{1,4})?\s*[-–—]\s*)?\d{1,8}(?:[.,]\d{1,4})?\s*(?:см|мм|cm|mm)$/i;

export interface LiaRequest {
  kind: Kind;
  actionId: string;
  language: Language;
  plantQuery: string;
  systemInstruction: string;
  userPrompt: string;
  /** JPEG у base64 або порожній рядок. */
  image: string;
  unverifiedMeasures: string[];
  /** Фільтр застосунку відхилив відповідь: сервер сам додає поправку, монета та сама. */
  safetyRetry: boolean;
}

export class BadRequest extends Error {}

export function parseRequest(data: unknown): LiaRequest {
  if (typeof data !== "object" || data === null || Array.isArray(data)) throw new BadRequest("body");
  const body = data as Record<string, unknown>;
  const text = (field: string): string => {
    const value = body[field] ?? "";
    if (typeof value !== "string") throw new BadRequest(field);
    return value;
  };

  const kind = text("kind");
  if (!KINDS.includes(kind)) throw new BadRequest("kind");
  const language = text("language");
  if (!LANGUAGES.includes(language)) throw new BadRequest("language");
  const actionId = text("actionId");
  if (!/^[A-Za-z0-9_-]{8,64}$/.test(actionId)) throw new BadRequest("actionId");

  // Назва стоїть у запиті в «лапках» одним рядком: лапки й керівні знаки прибираємо, щоб не вийти за них.
  const plantQuery = text("plantQuery").replace(/[\p{Cc}\p{Cf}\u2028\u2029«»]+/gu, " ").trim();
  const systemInstruction = text("systemInstruction");
  const userPrompt = text("userPrompt");
  const image = text("image");
  const measures = body.unverifiedMeasures ?? [];
  if (!Array.isArray(measures) || measures.length > MAX_MEASURES ||
      !measures.every((m) => typeof m === "string" && MEASURE.test(m))) {
    throw new BadRequest("unverifiedMeasures");
  }

  if (systemInstruction.length + userPrompt.length > MAX_TEXT_CHARS) throw new BadRequest("too long");
  if (image) {
    // Спершу довжина рядка, щоб не декодувати завелике.
    if (image.length > Math.ceil(MAX_IMAGE_BYTES / 3) * 4) throw new BadRequest("image too large");
    if (!/^[A-Za-z0-9+/]+={0,2}$/.test(image)) throw new BadRequest("image");
    const bytes = Buffer.from(image, "base64");
    if (bytes.length > MAX_IMAGE_BYTES) throw new BadRequest("image too large");
    if (bytes[0] !== 0xff || bytes[1] !== 0xd8 || bytes[2] !== 0xff) throw new BadRequest("image is not JPEG");
  }

  if (kind === "card") {
    if (!plantQuery || plantQuery.length > MAX_PLANT_QUERY_CHARS) throw new BadRequest("plantQuery");
    if (systemInstruction || userPrompt || image) throw new BadRequest("card takes only a name");
  } else {
    if (plantQuery) throw new BadRequest("plantQuery");
    if (!userPrompt.trim()) throw new BadRequest("userPrompt");
    if ((kind === "identify" || kind === "diagnose") && (!image || systemInstruction)) throw new BadRequest("photo");
  }
  if (measures.length > 0 && kind !== "chat") throw new BadRequest("unverifiedMeasures");
  const safetyRetry = body.safetyRetry ?? false;
  if (typeof safetyRetry !== "boolean" || (safetyRetry && kind !== "chat")) throw new BadRequest("safetyRetry");

  return {
    kind: kind as Kind, actionId, language: language as Language, plantQuery,
    systemInstruction, userPrompt, image, unverifiedMeasures: measures as string[], safetyRetry,
  };
}

/** Поправки сюди не входять: автоповтор чату має той самий хеш, що й початковий запит. */
export function requestHash(request: LiaRequest): string {
  return hashRequest([
    request.kind, request.language, request.plantQuery, request.systemInstruction, request.userPrompt,
    createHash("sha256").update(request.image).digest("hex"),
  ]);
}
