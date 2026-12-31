// Запит до моделі (параметри ті самі, що в GeminiPlantService) і його вартість.
import { claudeSystem } from "./claudeRules.js";
import { correctionNote, plantCareCardPrompt, SAFETY_RETRY_NOTE } from "./prompts.js";
import type { LiaRequest } from "./request.js";

export const MAX_OUTPUT_TOKENS = 8192;
/** Ліміт виходу охоплює й міркування, але є повідомлення про перевищення на інших моделях: беремо вдвічі. */
const OUTPUT_TOKEN_BOUND = 2 * MAX_OUTPUT_TOKENS;
/** З великим запасом: у документації зображення — близько 1120 токенів. */
const IMAGE_TOKEN_BOUND = 4000;
/** Поправка про розміри й службові токени. */
const EXTRA_TOKEN_BOUND = 1000;
/** Claude Haiku: понад стільки вхідних токенів увесь запит коштує в 5 разів дорожче. */
const CLAUDE_LONG_PROMPT_TOKENS = 100_000;
const CLAUDE_LONG_PROMPT_FACTOR = 5;

export const isClaude = (model: string) => model.startsWith("claude-");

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

/**
 * config/quota.chatModel — окрема модель для текстового чату. Немає поля (або воно неправильне) —
 * чат іде на основну модель: це й є перемикач назад без оновлення застосунку.
 * Фото, визначення, діагноз і картка завжди на основній.
 */
export function selectModel(request: LiaRequest, data: Record<string, unknown> | undefined): ModelConfig | null {
  const main = parseModelConfig(data);
  if (!main || request.kind !== "chat" || request.image) return main;
  const chat = data!.chatModel;
  return (typeof chat === "object" && chat !== null && parseModelConfig(chat as Record<string, unknown>)) || main;
}

export function buildModelRequest(request: LiaRequest, config: ModelConfig): ModelRequest {
  const chat = request.kind === "chat";
  let prompt = request.kind === "card"
    ? plantCareCardPrompt(request.plantQuery, request.language)
    : request.userPrompt;
  if (request.unverifiedMeasures.length > 0) prompt += correctionNote(request.unverifiedMeasures);
  if (request.safetyRetry) prompt += SAFETY_RETRY_NOTE;
  const system = chat && isClaude(config.model)
    ? claudeSystem(request.systemInstruction, request.language)
    : request.systemInstruction;
  const image = request.image ? [{ inlineData: { mimeType: "image/jpeg" as const, data: request.image } }] : [];
  return {
    model: config.model,
    contents: [{ role: "user", parts: [...image, { text: prompt }] }],
    config: {
      ...(system.trim() ? { systemInstruction: system } : {}),
      responseMimeType: chat ? "text/plain" : "application/json",
      maxOutputTokens: MAX_OUTPUT_TOKENS,
      thinkingConfig: { thinkingLevel: chat ? "MEDIUM" : "LOW" },
    },
  };
}

function cost(inputTokens: number, outputTokens: number, config: ModelConfig): number {
  const factor = isClaude(config.model) && inputTokens > CLAUDE_LONG_PROMPT_TOKENS ? CLAUDE_LONG_PROMPT_FACTOR : 1;
  const base = (inputTokens * config.inputMicroUsdPerMTok + outputTokens * config.outputMicroUsdPerMTok) * factor;
  return Math.max(1, Math.ceil((base * config.costMarkupPercent) / 100 / 1_000_000));
}

/** Найбільша можлива вартість: токенів не більше, ніж байтів UTF-8; вихід Gemini — подвійний ліміт. */
export function worstCaseMicroUsd(request: LiaRequest, config: ModelConfig): number {
  const sent = buildModelRequest(request, config);
  const texts = [sent.config.systemInstruction ?? "", ...sent.contents[0].parts.map((p) => ("text" in p ? p.text : ""))];
  const bytes = texts.reduce((n, t) => n + Buffer.byteLength(t, "utf8"), 0);
  const input = bytes + EXTRA_TOKEN_BOUND + (request.image ? IMAGE_TOKEN_BOUND : 0);
  // max_tokens у Claude — жорстка межа разом із міркуваннями.
  return cost(input, isClaude(config.model) ? MAX_OUTPUT_TOKENS : OUTPUT_TOKEN_BOUND, config);
}

/** null, якщо лічильників немає: тоді в бюджеті лишається найбільша вартість. Кеш рахуємо як звичайний вхід. */
export function actualMicroUsd(usage: ModelUsage | null, config: ModelConfig): number | null {
  if (!usage || usage.promptTokenCount <= 0) return null;
  return cost(usage.promptTokenCount, usage.candidatesTokenCount + usage.thoughtsTokenCount, config);
}
