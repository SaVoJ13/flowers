# TASK-058 — Захист від небезпечних порад п’ятьма мовами

- **Статус:** READY, чекає погодження плану Власником. План: L01 (`docs/release/INTERNATIONAL_LAUNCH_PLAN.md`, B2).
- **Гілка:** `fix/safety-guard-languages` від `main` після злиття TASK-061 (обидва змінюють `strings.xml`); звірити, чи злитий PR #144.

## Проблема
- `PlantSafetyGuardrail.SAFE_DEFAULT_FIRST_AID_STEPS` і `SAFETY_NOTICE_MODIFIED` — лише українською. У фото-діагностиці їх показують і зберігають будь-якою мовою (`GeminiPlantService.kt:757`). У чатах `LiaViewModel.kt:619` і `LiaSpaceViewModel.kt:119` замінюють текст мовою людини.
- Українською також запасний `preliminary_notice` (`GeminiPlantService.kt:752`).
- У `UNSAFE_KEYWORDS` і `PURE_PROHIBITION` немає німецьких та іспанських слів.

## Зробити
1. Тексти перенести в `res/values*/strings.xml` (uk, en, de, es, ru); брати мову застосунку, як інші тексти сервісу.
2. Додати `de` і `es`: пестициди, інсектициди, фунгіциди, гербіциди, відбілювач, ацетон, бензин, гас, кислоти, окріп, концентрат; чисту заборону («не використовуй…») не блокувати.
3. Не послаблювати наявні правила `uk`/`ru`/`en`.
4. `PlantSafetyGuardrail` — `object` без `Context`: локалізовані тексти передавати параметрами з місця виклику.
5. Звичайні поради не блокувати; обов’язкові тести на пропуск: «saure Erde», «suelo ácido», «Konzentration», «concentración de luz», «Gieß-Intervall». Слова для кислот і концентратів брати лише повними сполуками.
6. Оновити тести, що чекають українські константи: `PlantSafetyGuardrailTest`, `MultimodalPlantChatIntegrationTest`.

## Межі
UI, база, запит до моделі — без змін. Нових залежностей немає.

## Готово, коли
- Для кожної з 5 мов є тести: небезпечна порада блокується; чиста заборона проходить; ботанічні слова (хлороз, chlorophytum, Chlorophyll) проходять.
- Тест: при `en` запасні кроки й повідомлення не містять кирилиці.
- `testDebugUnitTest`, `lintDebug`, `bundleRelease` PASS; QA іншою моделлю; CI зелений; перевірка Власника на телефоні перед злиттям.

## Журнал

> Польську (`pl`) додає L16 з плану запуску; тут п’ять наявних мов.

- 2026-12-25 (Claude Sonnet 5.6): тексти — у коді `PlantSafetyGuardrail` за мовою (як `localizedSafeCareFallback`), не в `strings.xml`: об’єкт без `Context`, тести JVM. Додано слова `de`/`es` і вузький виняток для чистої заборони. `testDebugUnitTest`, `lintDebug`, `bundleRelease` PASS. Переклади не перевірені носієм. Телефон не перевірявся.
