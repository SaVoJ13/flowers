// Єдине місце, де сервер звертається до Claude: Google Cloud, європейська адреса, без окремого ключа.
import { AnthropicVertex } from "@anthropic-ai/vertex-sdk";
import type Anthropic from "@anthropic-ai/sdk";
import type { ModelRequest, ModelResponse } from "./model.js";

export const CLAUDE_REGION = "eu";

/** Уривки уточнень, яких у відповіді людині бути не повинно: така відповідь не віддається й не списується. */
const LEAKS = ["Важливі уточнення", "<reference>"];

export function claudeGenerate(projectId: string) {
  const client = new AnthropicVertex({ projectId, region: CLAUDE_REGION });
  return async (request: ModelRequest, signal: AbortSignal): Promise<ModelResponse> =>
    toClaudeResponse(await client.messages.create(toClaudeRequest(request), { signal }));
}

export function toClaudeRequest(request: ModelRequest): Anthropic.MessageCreateParamsNonStreaming {
  const { systemInstruction, maxOutputTokens, thinkingConfig } = request.config;
  return {
    model: request.model,
    max_tokens: maxOutputTokens,
    ...(systemInstruction ? { system: systemInstruction } : {}),
    output_config: { effort: thinkingConfig.thinkingLevel === "LOW" ? "low" : "medium" },
    messages: [{
      role: "user",
      content: request.contents[0].parts.map((part) => ("text" in part
        ? { type: "text" as const, text: part.text }
        : { type: "image" as const, source: { type: "base64" as const, media_type: part.inlineData.mimeType,
          data: part.inlineData.data } })),
    }],
  };
}

export function toClaudeResponse(message: {
  content: { type: string; text?: string }[];
  stop_reason: string | null;
  usage?: {
    input_tokens: number; output_tokens: number;
    cache_creation_input_tokens?: number | null; cache_read_input_tokens?: number | null;
  };
}): ModelResponse {
  const text = message.content.filter((b) => b.type === "text").map((b) => b.text ?? "").join("");
  const usage = message.usage;
  const cached = usage?.cache_read_input_tokens ?? 0;
  const input = (usage?.input_tokens ?? 0) + cached + (usage?.cache_creation_input_tokens ?? 0);
  // Назви завершень ті самі, що в Gemini: далі сервер приймає лише STOP.
  const done = message.stop_reason === "end_turn" || message.stop_reason === "stop_sequence";
  const leaked = LEAKS.some((mark) => text.includes(mark));
  return {
    text,
    finishReason: leaked ? "LEAKED_RULES" : done ? "STOP" : message.stop_reason?.toUpperCase() ?? null,
    // Міркування вже входять у output_tokens.
    usage: usage ? {
      promptTokenCount: input,
      cachedContentTokenCount: cached,
      candidatesTokenCount: usage.output_tokens,
      thoughtsTokenCount: 0,
      totalTokenCount: input + usage.output_tokens,
    } : null,
  };
}
