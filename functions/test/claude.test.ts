// Claude без мережі: вибір моделі, форма запиту й відповіді, вартість.
import { test } from "node:test";
import assert from "node:assert/strict";
import { toClaudeRequest, toClaudeResponse } from "../src/claude.js";
import { CLAUDE_RULES } from "../src/claudeRules.js";
import { actualMicroUsd, buildModelRequest, selectModel, worstCaseMicroUsd, type ModelConfig } from "../src/model.js";
import { usableReply } from "../src/reply.js";
import { parseRequest } from "../src/request.js";

const GEMINI: ModelConfig = {
  model: "gemini-3.5-flash-lite", inputMicroUsdPerMTok: 300_000, outputMicroUsdPerMTok: 2_500_000,
  costMarkupPercent: 123,
};
// +10 % за адресу eu та +23 % податку.
const CLAUDE: ModelConfig = {
  model: "claude-haiku-5-5", inputMicroUsdPerMTok: 100_000, outputMicroUsdPerMTok: 500_000, costMarkupPercent: 136,
};
const JPEG = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3]).toString("base64");
const chat = (over: Record<string, unknown> = {}) => parseRequest({
  kind: "chat", actionId: "claude-action-1", language: "uk", systemInstruction: "Ти Лія.",
  userPrompt: "Коли поливати?", ...over,
});
const message = (over: Record<string, unknown> = {}) => ({
  content: [{ type: "thinking", text: "приховане" }, { type: "text", text: "Коли ґрунт просохне." }],
  stop_reason: "end_turn", usage: { input_tokens: 1000, output_tokens: 300 }, ...over,
});

test("Claude лише для текстового чату; без chatModel усе на основній моделі", () => {
  const data = { ...GEMINI, chatModel: CLAUDE };
  assert.equal(selectModel(chat(), data)!.model, CLAUDE.model);
  assert.equal(selectModel(chat({ image: JPEG }), data)!.model, GEMINI.model);
  const card = parseRequest({ kind: "card", actionId: "claude-action-2", language: "uk", plantQuery: "Фікус" });
  assert.equal(selectModel(card, data)!.model, GEMINI.model);
  assert.equal(selectModel(chat(), GEMINI as unknown as Record<string, unknown>)!.model, GEMINI.model);
  for (const chatModel of [null, "claude-haiku-5-5", { model: CLAUDE.model }]) {
    assert.equal(selectModel(chat(), { ...GEMINI, chatModel })!.model, GEMINI.model);
  }
  // Основна модель неправильна — сервер вимкнений, навіть якщо chatModel справна.
  assert.equal(selectModel(chat(), { chatModel: CLAUDE }), null);
});

test("уточнення й мова відповіді дописуються лише для Claude", () => {
  const claude = buildModelRequest(chat({ language: "de" }), CLAUDE).config.systemInstruction!;
  assert.ok(claude.startsWith("Ти Лія.\n" + CLAUDE_RULES) && claude.includes("Antworte nur auf Deutsch"));
  assert.equal(buildModelRequest(chat(), GEMINI).config.systemInstruction, "Ти Лія.");
  assert.ok(buildModelRequest(chat({ systemInstruction: "" }), CLAUDE).config.systemInstruction!.includes(CLAUDE_RULES));
});

test("запит до Claude: система, зусилля, ліміт виходу, без параметрів вибірки", () => {
  const sent = toClaudeRequest(buildModelRequest(chat(), CLAUDE));
  assert.deepEqual(Object.keys(sent).sort(), ["max_tokens", "messages", "model", "output_config", "system"]);
  assert.equal(sent.max_tokens, 8192);
  assert.deepEqual(sent.output_config, { effort: "medium" });
  assert.deepEqual(sent.messages, [{ role: "user", content: [{ type: "text", text: "Коли поливати?" }] }]);
});

test("відповідь Claude: лише текст, лічильники разом із кешем", () => {
  const response = toClaudeResponse(message({ usage: {
    input_tokens: 1000, output_tokens: 300, cache_read_input_tokens: 50, cache_creation_input_tokens: 25,
  } }));
  assert.equal(response.text, "Коли ґрунт просохне.");
  assert.equal(usableReply("chat", response), "Коли ґрунт просохне.");
  assert.deepEqual(response.usage, {
    promptTokenCount: 1075, cachedContentTokenCount: 50, candidatesTokenCount: 300, thoughtsTokenCount: 0,
    totalTokenCount: 1375,
  });
});

test("обрізана, відхилена чи з уточненнями відповідь непридатна", () => {
  for (const over of [{ stop_reason: "max_tokens" }, { stop_reason: "refusal", content: [] }, { stop_reason: null },
    { content: [{ type: "text", text: "Важливі уточнення кажуть: …" }] }]) {
    assert.equal(usableReply("chat", toClaudeResponse(message(over))), null);
  }
});

test("вартість Claude: звичайна, понад 100 000 токенів і найбільша", () => {
  const usage = (promptTokenCount: number) => ({
    promptTokenCount, cachedContentTokenCount: 0, candidatesTokenCount: 1000, thoughtsTokenCount: 0,
    totalTokenCount: promptTokenCount + 1000,
  });
  // (100 000 × 0,10 + 1000 × 0,50) за мільйон, +36 %.
  assert.equal(actualMicroUsd(usage(100_000), CLAUDE), 14_280);
  assert.equal(actualMicroUsd(usage(100_001), CLAUDE), 71_401);
  const request = chat();
  const worst = worstCaseMicroUsd(request, CLAUDE);
  assert.ok(worst > actualMicroUsd(usage(5000), CLAUDE)! && worst < worstCaseMicroUsd(request, GEMINI));
});
