// Копії двох текстів застосунку. test/parity.test.ts звіряє їх із Kotlin-кодом слово в слово.

export type Language = "uk" | "en" | "de" | "es" | "ru";

const LANGUAGE_NAMES: Partial<Record<Language, string>> = {
  en: "English",
  de: "German (Deutsch)",
  es: "Spanish (Español)",
  ru: "Russian (Русский)",
};

/** AiPrompt.plantCareCard: для картки запит складає сервер, щоб під нею не можна було надіслати довільний текст. */
export function plantCareCardPrompt(plantQuery: string, language: Language): string {
  const name = LANGUAGE_NAMES[language];
  const directive = name
    ? `\nIMPORTANT LANGUAGE REQUIREMENT: Write all human-readable text values inside the JSON (plant common name in "name_uk", "popular_name", "difficulty", "light", "soil_type", "care_tip", "description", "watering_advice", "alternative_species", "probable_cause", "visible_symptoms", "alternative_causes", "first_aid_steps", "follow_up_advice", "preliminary_notice") strictly in ${name}. Keep JSON keys, "name_latin", and enum tokens (HIGH, MEDIUM, LOW, SHADE, INDIRECT, DIRECT, UNKNOWN) unchanged.`
    : "";
  return `Ти досвідчений ботанік та експерт із догляду за кімнатними рослинами.
Склади точну, структуровану картку догляду для кімнатної рослини: «${plantQuery}».
Поверни виключно валідний JSON-об'єкт із такими полями (без жодного markdown-обрамлення):
{
  "name_uk": "офіційна українська назва виду",
  "name_latin": "ботанічна латинська назва (напр. Monstera deliciosa)",
  "popular_name": "народна/популярна українська назва",
  "difficulty": "Дуже легко / Легко / Помірно / Складно",
  "light": "рекомендації щодо світла українською мовою",
  "default_check_interval_days": ціле число днів від 3 до 21 для перевірки вологості ґрунту (сукуленти 12-14, помірні 6-8, вологолюбні 4-5),
  "soil_type": "склад субстрату та дренажу українською мовою",
  "care_tip": "головна практична порада новачку для уникнення типових помилок (1-2 речення українською)"
}
Не згадуй безпеку рослини для тварин чи дітей ні в яких полях.${directive}`;
}

/** UngroundedFacts.correctionNote */
export function correctionNote(found: readonly string[]): string {
  return (
    `\n\n[Перевірка] У попередній відповіді є розміри, яких немає в даних про рослину: ${found.join(", ")}. ` +
    "Перепиши відповідь: не називай розмірів рослини, яких людина не казала й яких немає в картці чи журналі; " +
    "загальні норми для виду познач словами «загалом для цього виду»."
  );
}

/** PlantSafetyGuardrail.retryNote */
export const SAFETY_RETRY_NOTE =
  "\n\n[Перевірка безпеки] Попередню відповідь відхилено: у ній згадано отрутохімікат, агресивну речовину чи концентрат. " +
  "Відповідай на те саме запитання повністю й докладно, але без них: не згадуй слів «пестицид», «інсектицид», «фунгіцид», " +
  "«хімікат», «концентрат», хлор, відбілювач, кислоти, окріп чи марганцівку, навіть щоб заборонити. " +
  "Порадь щадні способи й не називай жодних препаратів, торгових марок чи доз. Про цю перевірку людині не кажи.";
