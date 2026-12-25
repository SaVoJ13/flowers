// Запит до Gemini (параметри ті самі, що в GeminiPlantService), його вартість і перевірка відповіді.
import { correctionNote, plantCareCardPrompt } from "./prompts.js";
import { MAX_TEXT_CHARS, type LiaRequest } from "./request.js";
import type { Kind } from "./quota.js";

export const MAX_OUTPUT_TOKENS = 8192;
/** З великим запасом: у документації зображення — близько 1120 токенів. */
const IMAGE_TOKEN_BOUND = 4000;
/** Поправка про розміри й службові токени. */
const EXTRA_TOKEN_BOUND = 1000;

export interface ModelConfig {
  model: string;
  inputMicroUsdPerMTok: number;
  outputMicroUsdPerMTok: number;
  /** Податки поверх ціни: 123 означає +23 %. */
  costMarkupPercent: number;
}

export interface ModelRequest {
  model: string;
  contents: { role: "user"; parts: ({ text: string } | { inlineData: { mimeType: "image/jpeg"; data: string } })[] }[];
  config: {
    systemInstruction?: string;
    responseMimeType: "application/json" | "text/plain";
    maxOutputTokens: number;
    thinkingConfig: { thinkingLevel: "LOW" | "MEDIUM" };
  };
}

export interface ModelUsage {
  promptTokenCount: number;
  cachedContentTokenCount: number;
  candidatesTokenCount: number;
  thoughtsTokenCount: number;
  totalTokenCount: number;
}

export interface ModelResponse {
  text: string;
  finishReason: string | null;
  usage: ModelUsage | null;
}

export function parseModelConfig(data: Record<string, unknown> | undefined): ModelConfig | null {
  const positive = (value: unknown) => typeof value === "number" && Number.isSafeInteger(value) && value > 0;
  if (!data || typeof data.model !== "string" || !/^[a-z0-9.-]{1,64}$/.test(data.model)) return null;
  if (!positive(data.inputMicroUsdPerMTok) || !positive(data.outputMicroUsdPerMTok)) return null;
  if (!positive(data.costMarkupPercent) || (data.costMarkupPercent as number) < 100) return null;
  return data as unknown as ModelConfig;
}

export function buildModelRequest(request: LiaRequest, config: ModelConfig): ModelRequest {
  const chat = request.kind === "chat";
  let prompt = request.kind === "card"
    ? plantCareCardPrompt(request.plantQuery, request.language)
    : request.userPrompt;
  if (request.unverifiedMeasures.length > 0) prompt += correctionNote(request.unverifiedMeasures);
  const image = request.image ? [{ inlineData: { mimeType: "image/jpeg" as const, data: request.image } }] : [];
  return {
    model: config.model,
    contents: [{ role: "user", parts: [...image, { text: prompt }] }],
    config: {
      ...(request.systemInstruction.trim() ? { systemInstruction: request.systemInstruction } : {}),
      responseMimeType: chat ? "text/plain" : "application/json",
      maxOutputTokens: MAX_OUTPUT_TOKENS,
      thinkingConfig: { thinkingLevel: chat ? "MEDIUM" : "LOW" },
    },
  };
}

function cost(inputTokens: number, outputTokens: number, config: ModelConfig): number {
  const base = inputTokens * config.inputMicroUsdPerMTok + outputTokens * config.outputMicroUsdPerMTok;
  return Math.max(1, Math.ceil((base * config.costMarkupPercent) / 100 / 1_000_000));
}

/** Найбільша можлива вартість: один знак вважаємо одним токеном, вихід — повний. */
export function worstCaseMicroUsd(request: LiaRequest, config: ModelConfig): number {
  const sent = buildModelRequest(request, config);
  const chars = request.kind === "card"
    ? sent.contents[0].parts.reduce((n, p) => n + ("text" in p ? p.text.length : 0), 0)
    : Math.min(MAX_TEXT_CHARS, request.systemInstruction.length + request.userPrompt.length);
  const input = chars + EXTRA_TOKEN_BOUND + (request.image ? IMAGE_TOKEN_BOUND : 0);
  return cost(input, MAX_OUTPUT_TOKENS, config);
}

/** null, якщо лічильників немає: тоді в бюджеті лишається найбільша вартість. Кеш рахуємо як звичайний вхід. */
export function actualMicroUsd(usage: ModelUsage | null, config: ModelConfig): number | null {
  if (!usage || usage.promptTokenCount <= 0) return null;
  return cost(usage.promptTokenCount, usage.candidatesTokenCount + usage.thoughtsTokenCount, config);
}

const filled = (value: unknown) => typeof value === "string" && value.trim().length > 0;
const strings = (value: unknown) => Array.isArray(value) && value.every((v) => typeof v === "string");

/** Чи прийме цю відповідь застосунок. Лише тоді вона списується з норми й віддається людині. */
export function isUsableReply(kind: Kind, response: ModelResponse): boolean {
  // Firebase AI Logic SDK відхиляє будь-яке завершення, крім STOP.
  if (response.finishReason !== "STOP" || !response.text.trim()) return false;
  if (kind === "chat") return true;
  const cleaned = response.text.trim().replace(/^```(?:json)?/, "").replace(/```$/, "").trim();
  let json: unknown;
  try {
    json = JSON.parse(cleaned);
  } catch {
    return false;
  }
  if (typeof json !== "object" || json === null || Array.isArray(json)) return false;
  const reply = json as Record<string, unknown>;
  if (kind === "card") {
    const fields = ["name_uk", "name_latin", "popular_name", "difficulty", "light", "soil_type", "care_tip"];
    return fields.every((f) => filled(reply[f])) && Number.isInteger(reply.default_check_interval_days);
  }
  if (kind === "identify") {
    return reply.is_plant === false || filled(reply.name_uk) || filled(reply.name_latin);
  }
  // diagnose: як parseHealthDiagnosisResponse.
  if (typeof reply.is_plant !== "boolean") return false;
  if (!reply.is_plant) return true;
  return filled(reply.probable_cause) && filled(reply.follow_up_advice) &&
    strings(reply.first_aid_steps) && (reply.first_aid_steps as string[]).some(filled) &&
    strings(reply.visible_symptoms) && strings(reply.alternative_causes);
}
