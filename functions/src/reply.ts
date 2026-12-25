// Відповідь моделі → те, що отримає застосунок. Для JSON сервер віддає лише поля, які читає
// GeminiPlantService, потрібних типів і обмеженої довжини: під карткою не проходить довільний текст,
// а списаною не стає відповідь, на якій застосунок спіткнеться.
import type { Kind } from "./quota.js";

const CARD_TEXT_CHARS = 600;
const TEXT_CHARS = 2000;
const LIST_ITEMS = 10;

type Json = Record<string, unknown>;

function parseObject(text: string): Json | null {
  const cleaned = text.trim().replace(/^```(?:json)?/, "").replace(/```$/, "").trim();
  try {
    const json: unknown = JSON.parse(cleaned);
    return typeof json === "object" && json !== null && !Array.isArray(json) ? (json as Json) : null;
  } catch {
    return null;
  }
}

const text = (value: unknown, max = TEXT_CHARS) => (typeof value === "string" ? value.slice(0, max) : undefined);
const list = (value: unknown) => (Array.isArray(value)
  ? value.filter((v) => typeof v === "string" && v.trim()).slice(0, LIST_ITEMS).map((v: string) => v.slice(0, TEXT_CHARS))
  : []);
/** Gson читає в Int і число, і рядок із числом; дробу не читає. */
function integer(value: unknown): number | undefined {
  const number = typeof value === "number" ? value : typeof value === "string" && value.trim() ? Number(value) : NaN;
  return Number.isFinite(number) && Math.abs(number) < 100_000 ? Math.round(number) : undefined;
}
const named = (json: Json) => Boolean(text(json.name_uk)?.trim() || text(json.name_latin)?.trim());

/** undefined-поля JSON.stringify пропускає: тоді в застосунку діє його типове значення. */
function normalize(kind: Exclude<Kind, "chat">, json: Json): Json | null {
  if (kind === "card") {
    if (!named(json)) return null;
    const fields = ["name_uk", "name_latin", "popular_name", "difficulty", "light", "soil_type", "care_tip"];
    // У GeneratedPlantResponse немає типових значень: кожен рядок мусить бути присутній.
    return {
      ...Object.fromEntries(fields.map((f) => [f, text(json[f], CARD_TEXT_CHARS) ?? ""])),
      default_check_interval_days: integer(json.default_check_interval_days) ?? 0,
    };
  }
  if (kind === "identify") {
    // Gson читає рядок "false" як false.
    if (String(json.is_plant).toLowerCase() === "false") return { is_plant: false };
    if (!named(json)) return null;
    return {
      is_plant: true,
      name_uk: text(json.name_uk),
      name_latin: text(json.name_latin),
      confidence: text(json.confidence),
      description: text(json.description),
      light_level: text(json.light_level),
      light: text(json.light),
      default_check_interval_days: integer(json.default_check_interval_days),
      watering_advice: text(json.watering_advice),
      soil_type: text(json.soil_type),
      alternative_species: list(json.alternative_species),
    };
  }
  // diagnose: ті самі вимоги, що в parseHealthDiagnosisResponse.
  if (typeof json.is_plant !== "boolean") return null;
  if (!json.is_plant) return { is_plant: false, probable_cause: text(json.probable_cause) };
  const reply = {
    is_plant: true,
    probable_cause: text(json.probable_cause),
    confidence: text(json.confidence),
    visible_symptoms: list(json.visible_symptoms),
    alternative_causes: list(json.alternative_causes),
    first_aid_steps: list(json.first_aid_steps),
    follow_up_advice: text(json.follow_up_advice),
    preliminary_notice: text(json.preliminary_notice),
  };
  const complete = reply.probable_cause?.trim() && reply.follow_up_advice?.trim() && reply.first_aid_steps.length > 0 &&
    Array.isArray(json.visible_symptoms) && Array.isArray(json.alternative_causes);
  return complete ? reply : null;
}

/** null: відповідь непридатна, її не списуємо й не віддаємо. */
export function usableReply(kind: Kind, response: { text: string; finishReason: string | null }): string | null {
  // Firebase AI Logic SDK відхиляє будь-яке завершення, крім STOP.
  if (response.finishReason !== "STOP" || !response.text.trim()) return null;
  if (kind === "chat") return response.text;
  const json = parseObject(response.text);
  const reply = json && normalize(kind, json);
  return reply ? JSON.stringify(reply) : null;
}
