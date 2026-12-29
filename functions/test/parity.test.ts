// Серверні копії текстів і меж звіряються з Kotlin-кодом застосунку: розійтися непомітно вони не можуть.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { correctionNote, plantCareCardPrompt, SAFETY_RETRY_NOTE, type Language } from "../src/prompts.js";
import { MAX_OUTPUT_TOKENS } from "../src/model.js";
import { MAX_TEXT_CHARS } from "../src/request.js";

// Скомпільований файл лежить у functions/lib/test.
const app = (path: string) => readFileSync(
  fileURLToPath(new URL(`../../../app/src/main/java/com/flowers/app/${path}`, import.meta.url)), "utf8",
).replace(/\r\n/g, "\n");

function trimIndent(raw: string): string {
  const lines = raw.split("\n");
  if (!lines[0].trim()) lines.shift();
  if (!lines[lines.length - 1].trim()) lines.pop();
  const indent = Math.min(...lines.filter((l) => l.trim()).map((l) => l.length - l.trimStart().length));
  return lines.map((l) => l.slice(indent)).join("\n");
}

test("запит картки дослівно такий, як AiPrompt.plantCareCard, усіма мовами", () => {
  const source = app("data/remote/AiPrompt.kt");
  const template = source.match(/fun plantCareCard\([^)]*\): String = """([\s\S]*?)""".trimIndent\(\)/)![1];
  const directive = source.match(/return "(\\nIMPORTANT LANGUAGE REQUIREMENT.*)"\n/)![1]
    .replace(/\\n/g, "\n").replace(/\\"/g, '"');
  const names: Record<string, string> = Object.fromEntries(
    [...source.matchAll(/"(\w\w)" -> "([^"]+)"/g)].map((m) => [m[1], m[2]]),
  );
  for (const language of ["uk", "en", "de", "es", "ru"] as Language[]) {
    const tail = names[language] ? directive.replace("$langName", () => names[language]) : "";
    // trimIndent у Kotlin діє після підстановки, але вставлений рядок без відступу стоїть лише в кінці.
    const expected = trimIndent(template.replace("${nonUkLanguageDirective(language)}", ""))
      .replace("$plantQuery", () => "Фікус") + tail;
    assert.equal(plantCareCardPrompt("Фікус", language), expected, language);
  }
});

test("поправка про вигадані розміри дослівно така, як UngroundedFacts.correctionNote", () => {
  const source = app("domain/lia/UngroundedFacts.kt");
  // Лапки всередині підстановки зламали б пошук рядків, тому спершу замінюємо її міткою.
  const body = source.slice(source.indexOf("fun correctionNote")).replace('${found.joinToString(", ")}', "<FOUND>");
  const expected = [...body.matchAll(/"([^"]*)"/g)].map((m) => m[1]).filter((s) => s.length > 2).join("")
    .replace(/\\n/g, "\n").replace("<FOUND>", "2 см, 3–4 мм");
  assert.equal(correctionNote(["2 см", "3–4 мм"]), expected);
});

test("поправка перевірки безпеки дослівно така, як PlantSafetyGuardrail.retryNote", () => {
  const source = app("data/remote/PlantSafetyGuardrail.kt");
  const body = source.slice(source.indexOf("fun retryNote"), source.indexOf("fun safeFirstAidSteps"));
  const expected = [...body.matchAll(/"([^"]*)"/g)].map((m) => m[1]).join("").replace(/\\n/g, "\n");
  assert.equal(SAFETY_RETRY_NOTE, expected);
});

test("межі тексту й відповіді ті самі, що в застосунку", () => {
  const service = app("data/remote/GeminiPlantService.kt");
  for (const name of ["DEFAULT_MAX_OUTPUT_TOKENS", "CHAT_MAX_OUTPUT_TOKENS"]) {
    assert.equal(Number(service.match(new RegExp(`const val ${name} = (\\d+)`))![1]), MAX_OUTPUT_TOKENS);
  }
  const cap = app("domain/PlantChatContextBuilder.kt").match(/MAX_TOTAL_PROMPT_CHARS = ([\d_]+)/)![1];
  assert.equal(Number(cap.replace(/_/g, "")), MAX_TEXT_CHARS);
});
