// Єдине місце, де сервер звертається до Gemini Developer API.
import { GoogleGenAI, ThinkingLevel } from "@google/genai";
import type { ModelRequest, ModelResponse } from "./model.js";

export function geminiGenerate(apiKey: string) {
  const ai = new GoogleGenAI({ apiKey });
  return async (request: ModelRequest, signal: AbortSignal): Promise<ModelResponse> => {
    const response = await ai.models.generateContent({
      model: request.model,
      contents: request.contents,
      config: {
        ...request.config,
        thinkingConfig: { thinkingLevel: ThinkingLevel[request.config.thinkingConfig.thinkingLevel] },
        abortSignal: signal,
      },
    });
    return toModelResponse(response);
  };
}

export function toModelResponse(response: {
  candidates?: { finishReason?: string; content?: { parts?: { text?: string; thought?: boolean }[] } }[];
  usageMetadata?: {
    promptTokenCount?: number; cachedContentTokenCount?: number; candidatesTokenCount?: number;
    thoughtsTokenCount?: number; totalTokenCount?: number;
  };
}): ModelResponse {
  const candidate = response.candidates?.[0];
  const usage = response.usageMetadata;
  return {
    text: (candidate?.content?.parts ?? []).filter((p) => !p.thought).map((p) => p.text ?? "").join(""),
    finishReason: candidate?.finishReason ?? null,
    usage: usage ? {
      promptTokenCount: usage.promptTokenCount ?? 0,
      cachedContentTokenCount: usage.cachedContentTokenCount ?? 0,
      candidatesTokenCount: usage.candidatesTokenCount ?? 0,
      thoughtsTokenCount: usage.thoughtsTokenCount ?? 0,
      totalTokenCount: usage.totalTokenCount ?? 0,
    } : null,
  };
}
