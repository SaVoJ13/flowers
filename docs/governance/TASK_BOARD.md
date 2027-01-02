# TASK BOARD (Дошка завдань)

> Статуси завдань проєкту за етапами. Оновлюється Агентом 0.

---

## Беклог / Заплановано
**Реліз 1.0 (безкоштовний, Spark; ADR-013), у порядку виконання. План і критерії: `docs/release/RELEASE_1_0_PLAN.md`.**
- [x] `TASK-020` (злито PR #8, 2026-11-20) [А] Юніт-тести для мапінгу помилок ШІ на українські тексти (`mapExceptionToHumanReadableMessage`; тех. борг із зауваження QA PR #5).
- [x] `TASK-025` (злито PR #10, 2026-11-20) [А] (залежить від O-Q5) Токсичність не з генерації ШІ: прибрати з картки, нейтральний текст + посилання; каталог зберігає перевірені прапорці; міграція Room v2. (Рекомендація: не копіювати ASPCA: «All rights reserved».)
- [x] `TASK-026` (злито PR #9, 2026-11-20) [А] Дисклеймер «Порада ШІ, не гарантія», підказка про особисті дані, новий текст при вичерпанні ліміту (429).
- [ ] `TASK-027` (код злито PR #13, 2026-11-20, QA Verified Opus, перевірено Власником; ЧЕКАЄ кроків Власника в консолі Firebase за `docs/tasks/TASK-027-owner-firestore-guide.md`, потім наскрізна перевірка і App Check enforcement; сесія 018: код і правила; Власнику інструкція консолі; сигнал попиту НЕ входить, рішення Власника 2026-11-20) [А+В] Кнопка «Поскаржитися на відповідь ШІ» → Firestore на Spark (лише create, правила, App Check enforcement). Потребує схвалення Власника (нова залежність і збір даних). Схвалено (ADR-014). **+ пропозиція `TASK-027-B` (сигнал попиту, ADR-015, S): за замовчуванням належить до 1.1 (`TASK-044`); у 1.0 лише за відповіді Власника (Q-1.1-2) і QA до початку 021-B; див. план 1.1 §3, §7.**
- [x] `TASK-046` (злито PR #12, 2026-11-20; QA Verified Opus, перевірено Власником на телефоні) [А] S Дрібні зауваження QA до виправлення мережі: (1) обернути `AndroidNetworkChecker.isOnline()` у `runCatching` (SecurityException на частині Android 11; при збої повертати `true`, щоб спробувати запит; рішення Власника, див. INBOX), (2) тест на хибне спрацювання підрядків «500/403/429» у вкладених повідомленнях; (3) оновити PERMISSIONS.md (INTERNET, ACCESS_NETWORK_STATE) разом з 021-B (погоджено); (4) ADR-018: підпис «ASPCA (сайт англійською)» + підказка, порада для UNKNOWN/TOXIC українською. Потребує QA.
- [x] `TASK-021-B` (злито PR #17, QA Verified; чернетки, публікує Власник) входить у `TASK-021` нижче
- [x] `TASK-047` (злито PR #21, 2026-11-21, QA Verified, перевірено Власником) [А] S Прибрати з Налаштувань картку Premium «АКТИВОВАНО» і жорстко прописану версію 1.1.0
- [x] `TASK-048` (стара пропозиція про PRD) перенумеровано в `TASK-050` (ID `TASK-048` Власник призначив завданню про скаргу)
- [ ] `REMINDER-2027-11-20` [В] Щорічне видалення ВСІХ скарг, створених до дати чистки, з Firestore `reports` (INBOX-011); при переході на Blaze замість цього увімкнути TTL
- [x] `TASK-048` (злито PR #24, 2026-11-23; QA Verified, перевірено Власником на телефоні) [А] Скарга: офлайн-черга без помилки і без дублів, один ID на діалог
- [ ] `TASK-049` [А+В] Формат безпеки schema 2 (ADR-020) і міграція 50 карток (PR #26, QA Verified Opus; НЕ злито до затвердження Власником, INBOX-012; партії B2+ заблоковано)
- [ ] `TASK-050` (колишня пропозиція TASK-048) Оновити PRD.md під фактичний стан 1.0
- [ ] `TASK-021` [А+В] Підготовка до Google Play (SHA-1 ключа підпису Google Play в обмеження Android-ключа, Firebase і App Check; інакше ШІ не працюватиме в опублікованій версії; включає колишнє 019-E): 021-A (Власник) Play Console, App Signing, SHA-1/SHA-256 у обмеження ключа, Firebase, App Check/Play Integrity, 18+; 021-B (Агент) політика, Data safety, PERMISSIONS, магазин, гайд (12 тестувальників); 021-C (Агент) релізний AAB.
- [ ] `TASK-028` [В+А] Закрите тестування (12 тестувальників, 14 днів безперервно, за вимогами Google для нових особистих акаунтів) і заявка на продакшен.
- [ ] `TASK-029` [В] Публікація v1.0 (поетапно).
- [ ] `TASK-030` [А+В] Перегляд попиту на день 60 після публікації (критерій у плані §5, пропозиція Власнику).
- **Крок O-1 [В]:** переглянути фактичні безкоштовні ліміти Gemini в консолі й надіслати числа.

**ВІДКЛАДЕНО до підтвердження попиту (ADR-012/013):**
- [ ] `TASK-022` ШІ-шлюз (Cloud Functions), квоти, анонімний вхід. Картка: `docs/tasks/TASK-022-ai-gateway-quotas.md`.
- [ ] `TASK-023` Play Billing + серверна перевірка підписки + RTDN.
- [ ] `TASK-024` «Лікар рослин».
- Дорожня карта платних функцій: `docs/product/AI_ROADMAP.md`.

---

## Реліз 1.1 (ADR-015..017; паралельно з закритим тестуванням 1.0; Spark, без витрат). План, критерії, порядок: `docs/release/RELEASE_1_1_PLAN.md`
Рамка: безкоштовні перевірені картки (каталог 150–200 × 4 мови), безкоштовна локальна ШІ-генерація, сигнал попиту. Коду 1.1 до заморозки 1.0 (релізний AAB) не чіпаємо; хвиля 0 лише документи/дані. Публікація 1.1 лише Власник.
- [x] `TASK-038` (злито PR #14, 2026-11-20, QA Verified Opus) [А] M Формат каталогу: схема, валідатор, `sources.json`, правила партій (хвиля 0)
- [x] `TASK-038-B` (злито PR #16, QA Verified) [А] S Посилення валідатора за зауваженнями QA PR #14, перед партією B0
- [x] `TASK-045` (злито PR #15, QA Verified; список погоджено Власником, ADR-019) [А+В] S Список 200 рослин і порядок партій (хвиля 0)
- [ ] `TASK-040-B0` (B0 повна: 20 наявних PR #19 + 5 нових PR #22, QA Verified; вибірка Власника uk/ru і носій pl ще не зроблені) і `TASK-040-B1` (злито PR #22, QA Verified) … `TASK-040-B7` [А+В] M×8 Партії каталогу по 25 рослин (B0 = 20 наявних + 5 нових); кожна: валідатор, QA іншою моделлю (вибірка ≥30 %, 100 % безпеки), вибірка Власника. Мінімум до релізу B0–B5 (150)
- [ ] `TASK-033` [А] M Локалізація: каркас (AppCompatActivity, locale config, вибір мови) (хвиля 1)
- [ ] `TASK-037` [А] L Каталог v3: Room v3, міграція 2→3, імпортер, єдиний пошук (хвиля 1)
- [ ] `TASK-034` [А] L Локалізація: рядки, plurals, сповіщення, дати (хвиля 1–2)
- [ ] `TASK-036` [А] S ШІ мовою інтерфейсу (хвиля 2)
- [ ] `TASK-035` [А+В] M Переклади ru/pl/en, поди, дерево симптомів; носії (хвиля 2)
- [ ] `TASK-031` [А] M Віджет «Сьогодні полити» (Jetpack Glance 1.2.0) (хвиля 2)
- [ ] `TASK-032` [А] S+M Люксметр: A датчик і рівень, B підбір рослин (хвиля 2–3)
- [ ] `TASK-041` [А+В] M Тексти Google Play і політика 4 мовами (документи для Власника) (хвиля 3)
- [x] `TASK-042` (закрито рішенням Власника 2026-11-20, ADR-018) Crashlytics: НІ, лише Android vitals
- [ ] `TASK-044` [А+В] S Сигнал попиту в 1.1 (рішення Власника 2026-11-20: у 1.1, не в 1.0; перемикач «Допомагати розширювати каталог» увімкнений за замовчуванням, 12 міс.)
- [ ] `TASK-043` [А+В] S Приймання 1.1 (versionCode 2, QA, публікація Власником)
- **Питання Власнику:** INBOX-008 вирішено 2026-11-20 (ADR-018). `TASK-034/035` доповнено рядками безпеки 4 мовами.

---

## В роботі
- *(Немає активних завдань; усі пропоновані завдання в Беклозі чекають рішення Власника.)*

---

## На перевірці (QA / Review)
- *(Усі поточні завдання перевірено, PR #5 злито в main)*
- `TASK-020` (сесія 015): PR `feat/task-020-ai-error-mapping-tests`, 34/34 тести зелені; очікує перевірки на телефоні й незалежної QA. Картка: `docs/tasks/TASK-020-ai-error-mapping-tests.md`.
- `TASK-026` (сесія 015): PR `feat/task-026-ai-disclaimer` (стек поверх TASK-020), 38/38 тести зелені; очікує телефону й QA. Картка: `docs/tasks/TASK-026-ai-disclaimer-privacy-limit-text.md`.
- `TASK-025` (сесія 015): PR `feat/task-025-no-ai-toxicity` (стек поверх TASK-026), Room v2 з явною міграцією, 49/49 тести зелені; очікує перевірки на телефоні з даними й QA. Картка: `docs/tasks/TASK-025-no-ai-toxicity-room-v2.md`.

---

## Завершено (Done)
- [x] `TASK-019` [Платна версія] Перехід на Firebase AI Logic + App Check: 019-A..D виконано; 2026-11-19 Власник виконав крок 6 (ключ Android key обмежено до `com.savoj.flowers` + debug SHA-1; Generative Language API немає у списку), генерація на телефоні працює. Крок 7 (бюджет) відкладено до переходу на Blaze. 019-E перенесено в TASK-021.
- [x] `TASK-019-B` [Платна версія] Реалізація міграції на Firebase AI Logic + App Check (QA Verified, PR #5 злито, Live Tested Власником на Samsung S24 Ultra 2026-11-19)
- [x] `TASK-018` [Hotfix] Заміна вимкненої моделі Gemini на gemini-3.5-flash-lite, константа GEMINI_MODEL (QA Verified; перевірено Власником на пристрої 2026-11-19, PR #1 злито)
- [x] `TASK-017` [Етап 8] Інтеграція ШІ-генератора догляду (Gemini Flash), Freemium-архітектури та розширення каталогу (QA Verified)
- [x] `TASK-016` [Hotfix] Виправлення вибору ботанічного виду та завантаження каталогу (Gson `@SerializedName`, pre-population) (QA Verified)
- [x] `TASK-015` [Hotfix] Виправлення пошуку рослин у вкладці Довідник (кирилиця, case-insensitivity, UI-фільтрація) (QA Verified)
- [x] `TASK-000` [Етап 0] Аудит репозиторію, середовища та розгортання Governance-контуру v2.0 (Агент 0, Owner Approved)
- [x] `TASK-001` [Етап 1] Дослідження ринку, аналіз відгуків Google Play, формування PRD (QA Verified, Owner Approved)
- [x] `TASK-003` [Етап 2] Проєктування User Flows, навігації та макетів екранів MVP (QA Verified, Owner Approved)
- [x] `TASK-004` [Етап 2] Складання базового каталогу рослин та структури подів-підказок (QA Verified, Owner Approved)
- [x] `TASK-005` [Етап 2] Розробка детермінованого дерева симптомів та причин для офлайн-аналізу стану (QA Verified, Owner Approved)
- [x] `TASK-006` [Етап 3] Проєктування архітектури Android-додатку, схеми Room та сповіщень WorkManager (QA Verified, Owner Approved)
- [x] `TASK-007` [Етап 3] Розробка стратегії реклами та чернеток політики приватності (QA Verified, Owner Approved)
- [x] `TASK-008` [Етап 4] Ініціалізація Android-проєкту та базової дизайн-системи Compose (QA Verified, ADR-006)
- [x] `TASK-009` [Етап 4] Реалізація бази даних Room, репозиторіїв та локальних ассетів (QA Verified, ADR-006)
- [x] `TASK-010` [Етап 4] Реалізація екранів MVP на Jetpack Compose (Сьогодні, Рослини, Деталі, Діагностика, Каталог, Налаштування) (QA Verified, ADR-006)
- [x] `TASK-011` [Етап 4] Реалізація WorkManager сповіщень та кореляції симптомів (QA Verified, ADR-006)
- [x] `TASK-012` [Етап 5] Комплексне незалежне тестування функціоналу MVP, 100% автотести (QA Verified)
- [x] `TASK-013` [Етап 6] Підготовка матеріалів для Google Play та вимог закритого тестування (QA Verified)
- [x] `TASK-014` [Етап 7] Збірка debug APK, успішне встановлення та запуск на фізичному телефоні Samsung Galaxy S24 Ultra (QA Verified, Live Tested)
- [x] `TASK-020/026/025` [Реліз 1.0] Мапінг помилок ШІ, дисклеймер, токсичність не від ШІ + Room v2; PR #8-#10 злито 2026-11-20 після QA Verified (Opus) і перевірки на телефоні; включає виправлення дефекту «ШІ без мережі» (перевірка мережі, обхід ланцюжка винятків, 66/66 тестів)

---

## Оновлення сесії 023 — 2026-11-22 (append-only)
- [x] `TASK-049`: schema 2 затверджено Власником (ADR-020), PR #26 пройшов QA і злито в `main`; партії B2+ розблоковано.
- [ ] `TASK-021-C`: PR #29, конфігурація та інструкція мають повторний `QA Verified`; 154/154 тести й технічний `bundleRelease` зелені. Чекає локального upload-ключа Власника, перевірки `jar verified` і збірки для Play.
- [ ] `TASK-048`: PR #24 без змін, чекає перевірки Власником на телефоні перед злиттям.
- [x] `TASK-021-C` (технічна частина): підписаний release AAB зібрано 2026-11-22, `jar verified`; PR #29 має `QA Verified`. Злиття чекає рішення щодо незакомічених автоматичних оновлень Android Studio і фінальної звірки PR.
- [x] `TASK-021-C` (фінал): ненавмисне оновлення Android Studio прибрано за відповіддю Власника; AGP/Gradle/settings повернуто до HEAD, підписаний AAB повторно зібрано на AGP 8.7.3 / Gradle 8.12.1, `jar verified`. PR #29 готовий до злиття після повторної QA-звірки.
- [ ] `TASK-021-C` (злиття): фінальна QA = `QA Verified`, PR #29 `CLEAN`, але CI-checks не налаштовані; середовище виконання не дозволило merge без підтвердженого зеленого CI. Чекає явного рішення Власника після повідомлення про ризик або окремого CI-завдання.
## Оновлення сесії 024 — 2026-11-22 (append-only)
- [ ] `TASK-051` [А] Мінімальний GitHub Actions CI: JDK 21, `testDebugUnitTest`, `bundleRelease`, release-запобіжники, без реальних секретів. Окрема гілка/PR; після зеленого CI розблоковує злиття PR #29.
- [x] `TASK-051`: PR #30, GitHub run `45050316454` зелений, незалежна QA = `QA Verified`; готово до злиття після зеленого check фінального closeout-коміту.

## Закриття сесії 024 — 2026-11-22 (append-only)
- [x] `TASK-051`: PR #30 злито в `main` (`3683054`); мінімальний GitHub Actions CI працює без реальних секретів.
- [x] `TASK-021-C`: PR #29 пройшов CI run `45051612575` і незалежну QA (`QA Verified`), потім злитий у `main` (`9c5575b`). Локальний підписаний AAB перевірений раніше (`jar verified`) і не публікувався.

## Оновлення та закриття сесії 025 — 2026-11-23 (append-only)
- [x] `TASK-048`: офлайн-скарга перевірена Власником на Samsung S24 Ultra («все працює»). Гілку PR #24 оновлено від `origin/main`, CI run `45201195934` зелений, незалежна QA = `QA Verified`, PR #24 злито в `main` (`1aa54ab`). TASK-048 успішно завершено.

---

## Реліз Flowers 2.0 MVP (ШІ-помічник, ADR-021)
*Послідовність реалізації персонального ШІ-помічника (план: `docs/product/FLOWERS_2_0_MVP_PLAN.md`).*
- [x] `TASK-052` (злито PR #34, 2026-11-23; QA Verified, CI зелений) [А] S Локальний безпечний фотопроцесор (ImageProcessor: субсемплювання проти OOM, поворот EXIF, видалення GPS, захист від перезапису, профілі виду й діагностики, 5 інструментальних тестів на емуляторі)
- [x] `TASK-053` (злито PR #35, 2026-11-24; QA Verified, CI зелений) [А] M Мультимодальне розпізнавання виду за фото та додавання рослини з обов'язковим підтвердженням користувачем
- [x] `TASK-054` (злито PR #36, 2026-11-26; QA Verified, CI зелений) [А] S Нагадування перевірити ґрунт (адаптовані до виду рослини), реорганізація меню без вкладки Довідника, захист наявних даних
- [x] `TASK-055` (злито PR #37, 2026-11-26; QA Verified, CI зелений) [А] M Фото-діагностика захворювань за фото листка з відображенням ступеня невизначеності та планом дій
- [x] `TASK-056` (злито PR #38, #40, #41, #42, #43, #44, #45, #46, #47, 2026-11-29; QA Verified, CI зелений; merge-коміт `6e8728a`) [А] M Персональний ШІ-чат для кожної рослини з мультимодальною підтримкою фото (Кроки 1–4 завершено, PR №43–47 MERGED; TASK-056 реалізація COMPLETED; тестування на фізичному пристрої та реальних відповідях Gemini — PENDING)
- [ ] `TASK-057` [А+В] S Наскрізне сімейне тестування на Samsung S24 Ultra та валідація MVP

### Завдання безпеки даних (Safety Backlog)
- [x] `TASK-056-SAFETY-01` (злито PR #39, 2026-11-27; QA Verified, CI зелений) [А] S Безпека каскаду: заміна OnConflictStrategy.REPLACE на ABORT у PlantDao.insertPlant() з тестами збереження care_events та chat_messages.

### Некритичні завдання перед релізом (Polish / Backlog)
- [ ] `TASK-054-POLISH` [А] S Оновлення заголовка дати та сезонних порад у TodayScreen при зміні календарного дня на льоту без перезапуску застосунку.

### Передрелізний QA-беклог (Фізична валідація та верифікація)
- [ ] `QA-PRE-RELEASE-01` [В+А] Перевірка системної камери й вибору з галереї на фізичному пристрої.
- [ ] `QA-PRE-RELEASE-02` [В+А] Наскрізна перевірка реальної фото-діагностики з Gemini на фізичному пристрої.
- [ ] `QA-PRE-RELEASE-03` [В+А] Збереження події HEALTH_CHECK та повторне відкриття фото-діагностики в деталях рослини.
- [ ] `QA-PRE-RELEASE-04` [В+А] Перевірка обробки помилок мережі (офлайн/таймаут) у фото-діагностиці.
- [ ] `QA-PRE-RELEASE-05` [В+А] Перевірка поведінки системної камери при скасуванні та швидкому повторному запуску на фізичному пристрої.

---

## Оновлення сесії 025 (TASK-052 та TASK-053) — 2026-11-23 (append-only)
- `TASK-052`: успішно завершено та злито в `main` (`381768c`). Виправлено перезапис файлів через вилучення `ATOMIC_MOVE`, додано `Mutex` блокування шляхів, 178/178 юніт-тестів, 5/5 інструментальних тестів на емуляторі `small_phone` (Android 16.0 API 36) зелені.
- `TASK-053`: розпочато реалізацію мультимодального розпізнавання, Room v3 та екрана підтвердження в окремій гілці `feat/task-053-plant-photo-identification`.
- `TASK-053`: реалізацію завершено (PR #35, коміт `9d144c9`). Room v3 + MIGRATION_2_3, GeminiPlantService (gemini-3.5-flash-lite), PlantsViewModel, AddEditPlantScreen, FileProvider, юніт-тести; GitHub Actions CI PASS, незалежний аудит `QA Verified`. Готово до перевірки Власником.
- `TASK-053`: успішно завершено та злито в `main` (`6bc6f50`). Усунуто всі зауваження архітектурного аудиту: безпечне поводження з фотографіями в тестах без торкання `filesDir/plants`, побайтова перевірка контрольних файлів, збереження рослин без фото (`photoUri = null`), скасування аналізу з очищенням тимчасових фото, автоматичні Compose UI тести (`AddEditPlantComposeUiTest`), міграція Room v2 → v3 (`RoomMigrationV2ToV3Test`). 197/197 JVM unit-тестів, 15/15 Android-тестів на емуляторі, GitHub Actions CI PASS (`45410256120`), незалежний аудит `QA Verified`.
- `TASK-054`: реалізовано адаптивні нагадування перевірки ґрунту (SoilCheckAdvisor, календарні розрахунки ReminderCalculator без DST-дрейфу), 3 розділи головної навігації (без Довідника, таблиця збережена), дії «Ґрунт перевірено — Полито» (підтвердження, оновлення lastWateredDate, подія WATER) та «Ще вологий — Відкласти на 2 дні» (збереження lastWateredDate = null, подія DELAY), синхронний дебаунс у TodayViewModel, тексти сповіщень із назвою рослини. 221/221 модульних тестів успішні, 19/19 інструментальних Android-тестів на емуляторі small_phone (API 36) успішні, bundleRelease збирається на Adoptium JDK 21. Готово до PR та незалежної QA.

## Оновлення сесії 026 (TASK-054 коригування та злиття) — 2026-11-26 (append-only)
- `TASK-054`: усунуто всі зауваження огляду PR #36:
  1. Атомарність операцій WATER, DELAY, SKIP через `@Transaction` в `PlantDao` з читанням актуального стану з БД та збереженням схеми Room v3.
  2. Дія SKIP переносить `nextCheckDate` за інтервалом рослини без зміни `lastWateredDate` і знімає статус простроченої перевірки.
  3. Оновлення списку Today при зміні дня (один `delay` до півночі) та поверненні на передній план (`ON_RESUME`).
  4. Покращення `SoilCheckAdvisor`: `Ficus` виділено окремо (3–5 см), для невідомого виду застосовано обережний ручний фолбек.
  5. 226/226 JVM тестів, 27/27 Android-тестів на емуляторі `small_phone` (API 36) включно з `PlantDaoTransactionTest` успішні, `bundleRelease` зібрано успішно на Adoptium JDK 21.
  6. PR #36 успішно злито в `main` комітом `76882d1`. Завдання закрито. Додано `TASK-054-POLISH` до некритичного беклогу.

## Оновлення сесії 026 (TASK-055 реалізація, захист камери та злиття) — 2026-11-26 (append-only)
- `TASK-055`: успішно реалізовано та злито в `main` (`c7a0ace`).
  1. Мультимодальна ШІ-діагностика за фото листка (`GeminiPlantService.diagnosePlantHealth` на моделі `gemini-3.5-flash-lite`) зі структурованим JSON та оцінкою впевненості (HIGH/MEDIUM/LOW/UNCERTAIN).
  2. Безпека рекомендацій: `PlantSafetyGuardrail` замінює отрутохімікати на безпечні базові агротехнічні заходи.
  3. UI/UX: вибір способу діагностики (ШІ за фото чи ручне дерево симптомів), попередній перегляд перед надсиланням, картка результату з видимими симптомами, альтернативними причинами та планом першої допомоги.
  4. Історія догляду: збереження події `HEALTH_CHECK` з `photoUri` та детальними нотатками без зміни схеми Room v3.
  5. Захист файлів та володіння: модель `OwnedPhoto` у `DiagnosisViewModel` гарантує видалення лише тимчасових файлів поточної операції, не видаляє збережені фото та фото з галереї; право власності на видалення зберігається до підтвердженого запису в Room.
  6. Життєвий цикл камери: `CameraCaptureManager` та `CameraCaptureSession` унеможливлюють видалення або зміну стану нової сесії B запізнілим callback попередньої операції A; скасування камери та `onDispose` очищають активну сесію.
  7. Ізоляція тестів: `PhotoDiagnosisComposeTest` працює в окремій директорії `testCameraDir` без звернень до `cacheDir/camera`; перевірено побайтове збереження сторонніх файлів.
  8. Тести: 254/254 JVM unit-тести, 33/33 Android інструментальні тести на емуляторі `small_phone` (Android 16 API 36) зелені; `bundleRelease` на JDK 21 успішний (17.6 МБ).
  9. Злиття: PR #37 злито в `main` комітом `c7a0ace` після схвалення Власника, зеленого CI (run `45867032233`) та вердикту `QA Verified`. До передрелізного QA-беклогу додано пункти фізичної валідації (`QA-PRE-RELEASE-01..05`).

## Оновлення сесії 026 (TASK-056 Крок 1: Room v4 та злиття PR #38) — 2026-11-26 (append-only)
- `TASK-056 / Крок 1`: реалізовано схему Room v4 для персонального ШІ-чату рослини:
  1. `ChatMessageEntity` (ролі USER/MODEL, статуси SENDING/SENT/ERROR, FK `plantId -> plants.id ON DELETE CASCADE`, індекс `(plantId, timestamp)`).
  2. `ChatConverters` зі стійкою серіалізацією рядками `name`.
  3. `ChatMessageDao` (спостереження, отримання останніх N повідомлень для контексту, безпечна вставка ABORT, оновлення статусів, атомарний ретрай `beginRetry`, відновлення перерваних відправок `markInterruptedSendingAsError`, очищення).
  4. Міграція Room `MIGRATION_3_4`: виключно адитивні запити `CREATE TABLE` та `CREATE INDEX`, експортовано `schemas/.../4.json`.
  5. 254/254 JVM unit-тестів, 46/46 Android-тестів на емуляторі `small_phone` (Android 16 API 36) включно з `RoomMigrationV3ToV4Test` (перевірка повного збереження рослин, фото та подій WATER/DELAY/HEALTH_CHECK) та `ChatMessageDaoTest`. `bundleRelease` на Adoptium JDK 21 збирається успішно (17.6 МБ).
  6. PR #38 злито в `main` звичайним merge комітом `d931f26` після схвалення Власника, зеленого CI (run `45884401959`) та вердикту `QA Verified`.
  7. Завдання `TASK-056` залишається відкритим для наступних кроків (Gemini сервіс, контекст, ViewModel, UI).
  8. Зареєстровано окреме завдання безпеки `TASK-056-SAFETY-01`: заміна `OnConflictStrategy.REPLACE` на `ABORT` у `PlantDao.insertPlant()` з тестами збереження дочірніх таблиць.

## Оновлення сесії 026 (TASK-056-SAFETY-01 злиття PR #39) — 2026-11-27 (append-only)
- `TASK-056-SAFETY-01`: захист історії рослин від каскадного видалення успішно реалізовано та злито в `main` (`7d585f6`):
  1. Замінено `OnConflictStrategy.REPLACE` на `ABORT` у `PlantDao.insertPlant()`.
  2. Перевірено всі виклики `insertPlant()`: у production-коді (`PlantsViewModel`) метод викликається лише для нових рослин (`id == 0L`), редагування йде виключно через `updatePlant()`.
  3. Оновлено тест `abortOnDuplicateInsertPlant_preservesCascadeData_andUpdatePlantIsSafe` у `ChatMessageDaoTest.kt` (перевірка захисту від каскадного видалення подій догляду та повідомлень чату).
  4. Тести: 254/254 JVM unit-тестів успішні, 46/46 Android інструментальних тестів на емуляторі `small_phone` (API 36) успішні, `bundleRelease` на JDK 21 успішний (17.6 МБ).
  5. PR #39 пройшов GitHub Actions CI (run `45937586351`) та незалежний аудит `QA Verified`, після чого злитий у `main` комітом `7d585f6` за погодженням Власника.
  6. Завдання `TASK-056-SAFETY-01` закрито. Завдання `TASK-056` загалом залишається відкритим (Крок 2 в очікуванні).

## Оновлення сесії 026 (TASK-056 Крок 2: ШІ-сервіс, ContextBuilder та злиття PR #40) — 2026-11-27 (append-only)
- `TASK-056 / Крок 2`: успішно реалізовано, верифіковано та злито в `main` (`6f35c8f`):
  1. `PlantChatContextBuilder`: складання строго лімітованого контексту (паспорт рослини, до 10 останніх подій догляду, до 6 надісланих повідомлень чату, санітизація ін'єкцій, захист від витоку локальних шляхів `[локальний_шлях]`, збереження автентичних повторів запитань, ліміт 3500 символів, 5 мов).
  2. `GeminiPlantService.sendPlantChatMessage`: модель `gemini-3.5-flash-lite`, динамічне розділення системних інструкцій через `systemInstruction = content { text(...) }` і тексту запиту окремо через `generateContent(userPrompt)`, таймаут 20с, пер-рослинний `Mutex`, типізований результат `PlantChatResult`.
  3. `PlantSafetyGuardrail`: точні межі слів для ботанічних термінів (`SAFE_BOTANICAL_PATTERNS`), усунення кореня `chlorot`, гарантоване блокування фунгіциду `chlorothalonil` окремо та в сумішах.
  4. `FlowersRepository.sendPlantChatMessage`: контракт та реалізація з делегацією до сервісу.
  5. Тести: 291/291 JVM unit-тестів (100% pass), 46/46 Android інструментальних тестів на емуляторі `small_phone` (Android 16 API 36) пройшли успішно; `bundleRelease` на Adoptium JDK 21 збирається успішно (17.6 МБ).
  6. PR #40 пройшов GitHub Actions CI (run `46033756931`, PASS) та незалежний аудит `QA Verified`, після чого злитий у `main` стандартним merge комітом `6f35c8f` за погодженням Власника.
  7. Статус: `TASK-056 / STEP 2` — ЗАВЕРШЕНО. `TASK-056 / STEP 3` (ChatViewModel, UI екрана та навігація) — ОЧІКУЄ ДОЗВОЛУ Власника. `TASK-056` загалом залишається відкритим.

## Оновлення сесії 026 (TASK-056 Крок 3: ChatViewModel, координація withChatSending та злиття PR #41) — 2026-11-27 (append-only)
- `TASK-056 / Крок 3`: успішно реалізовано, верифіковано та злито в `main` (`cfedf3a`):
  1. `ChatMessageDao`: додано `@Transaction open suspend fun saveAssistantResponse` (перевірка ролі USER і статусу SENDING, атомарне переведення в SENT і вставка MODEL), `beginRetryForPlant(id, plantId)` з перевіркою `role == 'USER'` та `markSendingAsErrorForPlant(plantId, errorMessage)`.
  2. `FlowersRepository` та `FlowersRepositoryImpl`: реалізовано 9 методів життєвого циклу чату; впроваджено `withChatSending(plantId)` та ізольовані по рослинах м'ютекси `plantMutexes: ConcurrentHashMap<Long, Mutex>()`. Стан відправки реєструється в `activeSendingCounters` ще ДО запису або переведення повідомлення у `SENDING` у SQLite і звільняється в `finally` під `withContext(NonCancellable)` лише тоді, коли репліка вже досягла фінального статусу (`SENT` або `ERROR`).
  3. Усунено TOCTOU-гонку: `recoverStaleSendingMessages(plantId)` під тим самим м'ютексом рослини перевіряє `isPlantChatSending(plantId)`. Активні репліки ніколи не переводяться в `ERROR` іншими екземплярами ViewModel. Відновлення після реального збою процесу (`process death`) збережено у повному обсязі.
  4. `ChatViewModel`: реактивне спостереження через Flow, синхронний дебаунс `_uiState.value.isSending`, повна серіалізація `clearJob` та `recoveryJob`, захист від гонок через монотонний `activeRequestToken`, перевірка null-рослини, перехоплення винятків Room/Gemini.
  5. Тести: 321/321 JVM unit-тестів (100% pass) включно з `ChatViewModelTest` (25 тестів з детермінованою симуляцією конкурентного recovery) та `FlowersRepositoryChatTest` (8 тестів); 13/13 Android інструментальних тестів у `ChatMessageDaoTest` на емуляторі `small_phone` (Android 16 API 36). `bundleRelease` на Adoptium JDK 21 зібрано успішно (17.6 МБ).
  6. PR #41 пройшов GitHub Actions CI (run `46057259383`, PASS, 2m05s) та незалежний аудит `QA Verified`, після чого злитий у `main` стандартним merge комітом `cfedf3a` за погодженням Власника.
  7. Статус завдань:
     - `TASK-056 / STEP 3` — ЗАВЕРШЕНО.
     - `TASK-056 / PHOTO ARCHITECTURE` (персональний мультимодальний чат: погодження архітектури вкладень перед STEP 4) — ОЧІКУЄ ПОГОДЖЕННЯ Власника.
     - `TASK-056` загалом залишається відкритим.

## Оновлення сесії 027 (TASK-056: Проєктування PHOTO ARCHITECTURE) — 2026-11-28 (append-only)
- `TASK-056 / PHOTO ARCHITECTURE`: завершено етап архітектурного проєктування мультимодального чату рослини.
  1. Підготовлено комплексний архітектурний документ `docs/architecture/PHOTO_ARCHITECTURE_PROPOSAL.md`.
  2. Проведено порівняльний аналіз Варіанту A (поля в `ChatMessageEntity`) та Варіанту B (окрема таблиця `chat_attachments` із FK 1-до-багатьох). Рекомендовано Варіант B як найбільш чистий та підготовлений до майбутнього порівняння фотографій («до і після») без необхідності нової міграції Room у майбутньому.
  3. Спроєктовано суто адитивну міграцію Room v4 → v5 (`MIGRATION_4_5`) без жодних змін наявних таблиць.
  4. Визначено життєвий цикл фотографій: джерела (камера через `CameraCaptureManager`, системний Photo Picker `PickVisualMedia`), обробка через `ImageProcessor` (до 1536 px, 85% JPEG, нативне видалення EXIF/GPS, захист від OOM), безпечне зберігання у `filesDir/chat_photos/plant_<id>/`, двохфазний протокол запису файлу та бази, очищення сиріт (Orphan Cleanup Service), видалення фотографій при очищенні чату чи видаленні рослини.
  5. Спроєктовано мультимодальний контракт з Gemini (`gemini-3.5-flash-lite` через Firebase AI Logic): відокремлення `systemInstruction`, відправка 1 фото разом із текстовим контекстом, нульовий оверхед для чисто текстових реплік, заборона автоматичної відправки старих фото з історії, розрахунок витрати токенів за офіційною документацією (1 фото 1536 px = 4 тайли = ~1032–1120 токенів; загальний обсяг запиту ~2000–2120 токенів), ліміти за дією O-1.
  6. Розроблено матрицю відмовостійкості на 10 сценаріїв із збереженням усіх гарантій STEP 3 (`withChatSending`, м'ютекси, атомарні транзакції, Retry з перевіркою наявності файлу, без тихих фолбеків).
  7. Сформовано план реалізації у вигляді 5 невеликих PR після поточного PR #42: PR №43 (Room v5), PR №44 (ChatPhotoManager), PR №45 (Gemini), PR №46 (ChatViewModel), PR №47 (STEP 4: UI/Навігація).
  8. Рішення Власника ([INBOX-015]): погоджено Варіант B, 1536 px / 85% JPEG та 5 PR №43–№47. Внесено 4 обов'язкові уточнення (Backup виключає `chat_photos` + плейсхолдер; атомарний запис через `.tmp` + захист canonical path; м'ютекс `withChatSending` не блокує мережевий виклик Gemini + перелік регресійних тестів; емпіричне вимірювання токенів через `countTokens` у тестах Free Tier без платного тарифу).
  9. Статус: Проєкт архітектури оновлено (v1.2), PR #42 очікує дозволу Власника на злиття. Жодного продуктового коду не реалізовано.

## Оновлення сесії 028 (TASK-056: Реалізація PR №43 — Room v5 Schema & Migration) — 2026-11-28 (append-only)
- `TASK-056 / PHOTO ARCHITECTURE (PR №43 — Room v5 Schema & Migration)`:
  1. Злито PR #42 (документ `PHOTO_ARCHITECTURE_PROPOSAL.md` v1.2) у `main` стандартним merge комітом `595601d` за дозволом Власника.
  2. Створено гілку `feat/task-056-photo-room-v5` від оновленого `main`.
  3. `ChatAttachmentEntity`: сутність таблиці `chat_attachments` (id, messageId, filePath, mimeType, fileSizeBytes, width, height, createdAt) із зовнішнім ключем на `chat_messages(id)` ON DELETE CASCADE та індексом `index_chat_attachments_messageId`.
  4. `ChatMessageWithAttachments`: агрегована модель із `@Embedded message: ChatMessageEntity` та `@Relation attachments: List<ChatAttachmentEntity>`, геттер `primaryPhoto`.
  5. `ChatAttachmentDao`: методи вставки (ABORT), вибірки по одному та групі повідомлень, вибірки першого вкладення (`ORDER BY id ASC LIMIT 1`), вибірки для конкретної рослини, запити шляхів файлів для очищення дисків (`getAllFilePathsForPlant`, `getAllStoredAttachmentPaths`), видалення, спостереження.
  6. `ChatMessageDao`: додано `@Transaction observeMessagesWithAttachments(plantId)` та `getMessagesWithAttachments(plantId)` із збереженням хронологічного сортування.
  7. `MIGRATION_4_5`: суто адитивна міграція (CREATE TABLE / CREATE INDEX), зареєстрована у `FlowersDatabase` v5. Експортовано Room schema `app/schemas/com.flowers.app.data.local.FlowersDatabase/5.json`.
  8. Тестування: 325/325 JVM unit-тестів (100% pass) включно з розширеними тестами `MigrationTest` (міграція 4->5, відповідність схемі `5.json`, foreign keys, індекси, збереження даних та каскадне видалення); 62/62 Android інструментальних тестів на емуляторі `small_phone` (Android 16 API 36, 100% pass) включно з `RoomMigrationV4ToV5Test` (збереження plants, care_events, catalog_plants, care_pods, chat_messages; каскад при прямому видаленні повідомлення та при видаленні рослини) та `ChatAttachmentDaoTest` (відхилення некоректних FK, batch-вставка, plant isolation, живий Flow collector).
  9. `bundleRelease` на Adoptium JDK 21 — BUILD SUCCESSFUL (AAB 17.7 МБ).
  10. **Злиття PR #43 та інтеграція Room v5 (2026-11-28):**
      - Затверджено Власником та злито в `main` стандартним merge комітом `dd9ac58`.
      - **PR №43 — ЗАВЕРШЕНО.**
      - **Room v5 — ІНТЕГРОВАНО** (`FlowersDatabase` v5, `MIGRATION_4_5`, схема `5.json`, `ChatAttachmentEntity`, `ChatMessageWithAttachments`, `ChatAttachmentDao`).
      - **PR №44 (`ChatPhotoManager`) — ОЧІКУЄ ДОЗВОЛУ ВЛАСНИКА.**
      - Завдання `TASK-056` загалом залишається відкритим.

## Оновлення сесії 029 (TASK-056: Реалізація PR №44 — Chat Photo Storage & Lifecycle Service) — 2026-11-28 (append-only)
- `TASK-056 / PHOTO ARCHITECTURE (PR №44 — ChatPhotoManager)`:
  1. Створено гілку `feat/task-056-chat-photo-manager` від `main` (`5da5def`).
  2. Додано профіль `ImageProfile.ChatConsultation` (1536 px, JPEG 85%) без зміни існуючих профілів `SpeciesIdentification` та `DiseaseDiagnosis`.
  3. Реалізовано `ChatPhotoManager`: ізольований каталог `filesDir/chat_photos/plant_<plantId>/`, атомарний запис через тимчасовий файл у тій самій файловій системі (`StandardCopyOption.ATOMIC_MOVE`) з перевіркою цілісності та забороною перезапису, канонічна валідація шляхів (`canonicalFile.toPath().startsWith(...)`), блокування Path Traversal (`..`), нульових байтів та символічних посилань (`Files.isSymbolicLink`), перевірка доступності файлів після бекапу (`ChatPhotoAvailability`), захист активних файлів (`withPhotoInUse`), черга повторного видалення (`pendingDeletionPaths`) та служба `cleanupOrphanFiles` (видалення сиріт, старших за 24 години, із повторною перевіркою Room перед видаленням).
  4. Інтегровано двофазне збереження `saveUserMessageWithPhoto` (з обов'язковою транзакцією Room через `transactionRunner`, без масового видалення `deleteAllForPlant` при відкаті та зі збереженням усієї попередньої історії й старих JPEG у разі збою транзакції чи скасування корутини), точкове очищення фото при `clearChatHistory` (видаляються лише файли очищених записів із повторною перевіркою Room без безумовного `deleteAllPhotosForPlant`, щоб не зачепити паралельно створені нові повідомлення та їхні JPEG) і повне очищення при `deletePlant` у `FlowersRepository` / `FlowersRepositoryImpl` під короткими критичними секціями `plantMutex`, а також фоновий запуск `cleanupOrphanChatPhotos()` у `FlowersApplication` на `Dispatchers.IO`.
  5. Тестування: 346/346 JVM unit-тестів (100% pass, включно з 21 тестом у `ChatPhotoManagerTest`: детермінована конкурентність `clearChatHistory` + нове фото через `CompletableDeferred`, збереження старої історії при збої вставки вкладення та скасуванні корутини, перевірка Retry), 65/65 Android інструментальних тестів на емуляторі `small_phone` (API 36, 100% pass, включно з `AndroidChatPhotoManagerTest`), `bundleRelease` на Adoptium JDK 21 — BUILD SUCCESSFUL.
  6. **Злиття PR #44 та інтеграція ChatPhotoManager (2026-11-28):**
     - PR #44 (HEAD `d1f088e`) пройшов GitHub Actions CI (run `46167667476`, SUCCESS) та повторний незалежний аудит `QA Verified` (модель Flash).
     - Затверджено Власником та злито в `main` стандартним merge комітом `c0f4c9b`.
     - **PR №44 (`ChatPhotoManager`) — ЗАВЕРШЕНО, ІНТЕГРОВАНО В MAIN.**
     - **PR №45 (`Gemini Multimodal Service`) — ОЧІКУЄ ДОЗВОЛУ ВЛАСНИКА.**
     - Завдання `TASK-056` загалом залишається відкритим.

## Оновлення сесії 030 (TASK-056: Реалізація PR №45 — Gemini Multimodal Service & Repository Integration) — 2026-11-28 (append-only)
- `TASK-056 / PHOTO ARCHITECTURE (PR №45 — Gemini Multimodal Service)`:
  1. Створено гілку `feat/task-056-gemini-multimodal` від `main` (`2dbde6b`).
  2. Розширено `PlantChatContextBuilder`: три режими чату (Тільки текст, Текст + фото, Тільки фото з локалізованим питанням для 5 мов `uk`/`en`/`de`/`ru`/`es`), текстові маркери попередніх фото в `<dialogue_history>` без повторного надсилання старих зображень і без файлових шляхів, посилена системна інструкція (захист від візуальних ін'єкцій, подання висновку як попередньої ймовірної оцінки).
  3. Додано `PlantChatTokenUsage` та `PlantChatTokenEstimator` у `PlantChatResult.kt`: чітко розмежовано фактичні серверні значення `usageMetadata` (`isEstimatedFallback = false`), фактичний попередній підрахунок `countTokens` (`precountedPromptTokens`) та приблизну локальну оцінку `PlantChatTokenEstimator` (`isEstimatedFallback = true`, коли серверні значення відсутні; приблизна оцінка не представляється як гарантовано фактична), без логування приватних даних.
  4. Оновлено `GeminiPlantService`: мультимодальний `sendPlantChatMessage` та `countPlantChatTokens` на моделі `gemini-3.5-flash-lite`, вилучено застарілий `temperature` із `chatGenerationConfig` за офіційною документацією Gemini 3.5 Flash-Lite (інші AI-функції збережені без змін), контрольовані помилки для відсутнього/пошкодженого JPEG без тихого текстового фолбеку, гарантований `Bitmap.recycle()`, збереження `PlantSafetyGuardrail`.
  5. Інтегровано `FlowersRepositoryImpl.sendPlantChatMessage` із повною валідацією `currentMessageId` (перевірка існування в Room, належності `plantId`, ролі `MessageRole.USER` та дозволеного статусу `MessageStatus.SENDING` із забороною повтору `SENT`/`ERROR` без процедури Retry та збереженням сумісності для `currentMessageId == null`), `ChatAttachmentDao` та `ChatPhotoManager.withPhotoInUse`.
  6. Тестування: 370/370 JVM unit-тестів (100% pass, включно з 21 тестом у `MultimodalPlantChatIntegrationTest` із 8 детермінованими перевірками `currentMessageId`), 66/66 Android інструментальних тестів на емуляторі `small_phone` (API 36, 100% pass), `bundleRelease` на Adoptium JDK 21 — BUILD SUCCESSFUL (~17.7 МБ).
  7. **Злиття PR #45 та інтеграція Gemini Multimodal Service (2026-11-28):**
     - PR #45 (HEAD `cdb4162`) пройшов GitHub Actions CI (run `46180810544`, SUCCESS) та повторний незалежний аудит `QA Verified` (модель Flash).
     - Затверджено Власником та злито в `main` стандартним merge комітом `ed4b2fd`.
     - **PR №45 — ЗАВЕРШЕНО.**
     - **Gemini Multimodal Service — ІНТЕГРОВАНО** в `main`.
     - **PR №46 (`Multimodal ChatViewModel`) — ОЧІКУЄ ДОЗВОЛУ ВЛАСНИКА.**
     - **PR №47 (`PlantChatScreen`) — НЕ РОЗПОЧАТО.**
     - Завдання `TASK-056` загалом залишається відкритим.
     - Дія **O-1** (фактичні квоти Gemini Free Tier) залишається відкритою дією Власника.

## Оновлення сесії 031 (TASK-056: Реалізація PR №46 — Multimodal ChatViewModel (Pending Photo & Retry)) — 2026-11-28 (append-only)
- `TASK-056 / PHOTO ARCHITECTURE (PR №46 — Multimodal ChatViewModel)`:
  1. Створено гілку `feat/task-056-multimodal-chat-viewmodel` від `main` (`9a6bdef`).
  2. Розширено `ChatUiState`: додано `PendingChatPhoto`, `PendingChatPhotoOrigin` та `ChatMessageUiItem` для керування тимчасово вибраним фото до збереження в Room (`pendingPhoto`, `selectedPhotoFile`, `selectedPhotoUri`, `hasPendingPhoto`, `isPreparingPhoto`, `photoErrorMessage`), відображення повідомлень із вкладеннями (`messagesWithAttachments`, `messageItems`) та стану фізичної доступності збережених JPEG (`photoAvailabilityByMessageId`: `Available` / `Missing` для майбутнього плейсхолдера після відновлення з Google Auto Backup) без зберігання `Bitmap` або повнорозмірних байтів JPEG у `StateFlow` і без декодування зображень при оновленні `Flow`.
  3. Реалізовано методи `attachPhoto` (для `File`, `Uri` та `ImageSource` з камери й галереї; максимум одне вибране фото на поточне повідомлення; без запуску Gemini чи повторного стиснення під час вибору) та `removeAttachedPhoto()`.
  4. Реалізовано три режими `sendMessage(questionText)`: A («Тільки текст»), B («Текст + фото» через `saveUserMessageWithPhoto` -> очищення `PendingChatPhoto` -> `sendPlantChatMessage` -> `saveAssistantResponse` / `ERROR`) та C («Тільки фото» з порожнім `content = ""` у Room і автоматичним локалізованим питанням із `PlantChatContextBuilder` для `uk`/`en`/`de`/`ru`/`es`).
  5. Реалізовано мультимодальний `retryMessage(messageId)`: перевірка належності рослині, ролі `USER` і статусу `ERROR`, виклик `beginChatMessageRetry`, перевірка фізичної доступності існуючого вкладення (`checkChatPhotoAvailability`) з повторним використанням збереженого JPEG без створення нового запису `USER` чи нової копії файла (або контрольована помилка `MSG_CHAT_PHOTO_MISSING` без виклику Gemini, якщо файл відсутній).
  6. Тестування: 382/382 JVM unit-тестів (100% pass, включно з 37 детермінованими тестами в `ChatViewModelTest` для всіх 30 обов'язкових сценаріїв), 67/67 Android інструментальних тестів на ізольованому емуляторі `small_phone` (`emulator-5554`, API 36), `bundleRelease` на Adoptium JDK 21 — BUILD SUCCESSFUL (~17.7 МБ).
  7. **Злиття PR #46 та інтеграція Multimodal ChatViewModel (2026-11-28):**
     - PR #46 (HEAD `2806153`) пройшов GitHub Actions CI (run `46188110128`, SUCCESS) та незалежний аудит `QA Verified` (модель Flash).
     - Затверджено Власником та злито в `main` стандартним merge комітом `344c5ea`.
     - **PR №46 — ЗАВЕРШЕНО.**
     - **Multimodal ChatViewModel — ІНТЕГРОВАНО** в `main`.
     - **PR №47 (`PlantChatScreen`) — ОЧІКУЄ ДОЗВОЛУ ВЛАСНИКА.**
     - Завдання `TASK-056` загалом залишається відкритим.
     - Дія **O-1** щодо фактичних квот Gemini Free Tier залишається відкритою дією Власника.

## Оновлення сесії 032 (TASK-056: Реалізація PR №47 — PlantChatScreen & Navigation) — 2026-11-28 (append-only)
- `TASK-056 / PHOTO IMPLEMENTATION (PR №47 — PlantChatScreen & Navigation)`:
  1. Створено гілку `feat/task-056-plant-chat-screen` від `main` (`0b0fd6b`).
  2. Відкрито PR #47 (`https://github.com/SaVoJ13/flowers/pull/47`), статус `OPEN`, `MERGEABLE`.
  3. Реалізовано навігацію: `Screen.PlantChat.route = "plant_chat/{plantId}"` з `createRoute(plantId: Long)`, підключено у `FlowersNavHost.kt` з аргументом `NavType.LongType` та передачею локалі пристрою `language = Locale.getDefault().language`.
  4. Додано кнопку «Запитати AI-помічника» у `PlantDetailScreen.kt` з переходом до чату та чистим поверненням по кнопці «Назад».
  5. Створено `PlantChatScreen.kt`: Jetpack Compose Material 3 (палітра ForestGreen `#2D5A27`, `#FBFDF7`), TopAppBar, виділений діалог `ClearChatConfirmationDialog`, нижній компоновщик `ChatBottomComposer` (обмеження 500 символів, «+» для вибору джерела з камери чи галереї через `ModalBottomSheet`, плашка попереднього перегляду фото з кнопкою «×», індикатор підготовки фото `chat_preparing_photo`, кнопка надсилання), стрічка `LazyColumn` з автопрокручуванням до останнього елемента (`uiState.messageItems.size`), бульбашки реплік, мітки часу, індикатори статусу, кнопка Retry, мініатюри Coil `AsyncImage`, плейсхолдери для `Missing`/`InvalidPath`, повноекранний перегляд `FullscreenPhotoViewer` з зумом та системним Back.
  6. Забезпечено збереження тимчасового знімка камери при повороті екрана чи зміні теми (`pendingCameraFilePath` через `rememberSaveable`, перевірка `isChangingConfigurations == true` у `onDispose`, збереження у `cacheDir/camera/` згідно з `file_paths.xml`, очищення невикористаного файла при виборі з галереї).
  7. Багатомовна локалізація: 39 ключів синхронізовано для 5 мов (`uk`, `en`, `de`, `ru`, `es`).
  8. Тестування: 387/387 JVM unit-тестів (100% pass), 92/92 Android інструментальних тестів на емуляторі `small_phone` (`emulator-5554`, Android 16 API 36, 0 failed, 0 skipped), `bundleRelease` зібрано успішно (17.77 МБ).
  9. GitHub Actions CI run `46198834255` — **SUCCESS** (1m42s).
  10. Незалежний QA-аудит: **`QA Verified`** (коміт `dd5907f5fbd73f69480e9c8bf50050c92739851a`).
  11. Статус завдань:
      - **PR №47 (`PlantChatScreen`) — ОНОВЛЕНО ЗА 4 ЗАУВАЖЕННЯМИ ВЛАСНИКА (ОЧІКУЄ ЗЛИТТЯ).**
      - **TASK-056 — ГОТОВИЙ ДО ЗЛИТТЯ.**
      - Дія **O-1** щодо квот Gemini Free Tier залишається відкритою дією Власника.

## Оновлення сесії 033 (TASK-056: Виправлення 4 зауважень Власника для PR №47) — 2026-11-29 (append-only)
- `TASK-056 / PR №47 (Виправлення 4 зауважень Власника та фінальна верифікація)`:
  1. Реалізовано збереження тексту поля вводу: `inputText` не очищається до отримання підтвердження локального збереження в Room (callback `onMessageSavedLocally` у `ChatViewModel.sendMessage`).
  2. Реалізовано умовне автопрокручування списку: історія не прокручується вниз при появі нових повідомлень, якщо користувач читає старі повідомлення угорі (`isAtBottom` guard).
  3. Підключено навігацію «До списку рослин»: у стані видаленої рослини кнопка відкриває `Screen.Plants`.
  4. Забезпечено безпечний життєвий цикл тимчасових фото камери: розділено `attachedCameraFilePath` та `inFlightCameraFilePath`, скасування другого знімка не видаляє вже прикріплене фото.
  5. Додано детерміновані тести для всіх 4 виправлень (`PlantChatScreenUnitTest`, `ChatViewModelTest`, `PlantChatComposeTest` test26, test27, test28).
  6. 4 PNG-скріншоти оновлено валідним рендерингом фото в `docs/reports/pr47/` гілки PR №47.
  7. Тестування: 390/390 JVM unit-тестів (100% pass), 95/95 Android інструментальних тестів на емуляторі `small_phone` (`emulator-5554`, 0 failed, 0 skipped), `bundleRelease` на JDK 21 — BUILD SUCCESSFUL.
  8. Статус: PR №47 оновлено, очікує пушу, CI, повторного QA та схвалення Власником. Злиття без дозволу заборонено.
- `TASK-056 / PR №47 (Два залишкові виправлення: захист нової чернетки та життєвий цикл тимчасових фото камери)`:
  1. Реалізовано захист нової чернетки: `inputText` очищається тільки тоді, коли поле досі містить саме ту чернетку, яку відправив користувач (`inputText == submittedDraft`), що зберігає новий введений текст B при фоновому збереженні повідомлення A. Додано детермінований тест у `PlantChatComposeTest` (test29).
  2. Розділено життєвий цикл фото камери: додано захист `activeSavingCameraFilePath` під час збереження, автоматичне очищення тимчасового файлу камери після успішного Room commit зі збереженням постійного JPEG у `filesDir/chat_photos`, очищення невикористаних фото при виході з чату без відправлення, збереження фото при повороті екрана та при збоях Room для можливості повторної спроби, використання постійного JPEG при Retry. Додано детерміновані тести у `PlantChatScreenUnitTest` (4 нові тести) та `PlantChatComposeTest` (test30, test31, test32).
  3. Тестування: 394/394 JVM unit-тестів (100% pass), 99/99 Android інструментальних тестів на емуляторі `small_phone` (`emulator-5554`, Android 16 API 36, 0 failed, 0 skipped), `bundleRelease` на Adoptium JDK 21 — BUILD SUCCESSFUL (17.77 МБ).
  4. Статус: PR №47 оновлено, очікує пушу, CI, фінального аудиту QA та дозволу Власника на злиття. Злиття без дозволу суворо заборонено.

## Злиття PR №47 та завершення TASK-056 (2026-11-29, append-only)
- `TASK-056 / ЗЛИТТЯ PR №47 ТА ЗАВЕРШЕННЯ РЕАЛІЗАЦІЇ`:
  1. Власник надав резолюцію `OWNER APPROVED: MERGE PR №47`.
  2. Перевірено всі обов'язкові передзливні умови: PR #47 у стані `OPEN`, HEAD точно `7752cca0c30e27bac319ec1c4387115384c27e35`, GitHub Actions run `46251520355` — `success`, відсутність конфліктів (`MERGEABLE`), незалежний аудит `QA Verified` (модель `gemini-2.5-flash`), робоча директорія чиста.
  3. Виконано злиття PR №47 у `main` стандартним merge без переписування історії:
     - **SHA merge-коміту:** `6e8728a29f745904ddf06a3554c482817cb5778b`.
     - **Фінальний HEAD main:** `6e8728a29f745904ddf06a3554c482817cb5778b`.
  4. Підтверджено наявність `PlantChatScreen.kt`, маршруту `Screen.PlantChat`, цілісність і незмінність контрактів `ChatViewModel`, `GeminiPlantService`, Room v5 та `ChatPhotoManager`.
  5. Підтверджено наявність 4 валідних скріншотів у `docs/reports/pr47/`: `01_chat_empty_light.png`, `02_chat_with_photos_light.png`, `03_chat_missing_photo_light.png`, `04_chat_dark_theme.png`.
  6. **Фіксація статусів:**
     - **PR №43–47 — MERGED.**
     - **TASK-056 / реалізація персонального фоточату — COMPLETED.**
     - **Фінальне наскрізне тестування на фізичному телефоні — PENDING (TASK-057).**
     - **Перевірка реальних відповідей Gemini — PENDING.**
     - **Дія O-1 (фактичні квоти Gemini Free Tier) — OPEN.**

## Оновлення сесії 036 (TASK-057 PR #49 та AUDIT FIX 01 PR #50) — 2026-12-01 (append-only)
- [x] `TASK-057` (`PR №49`, злито `6386e6a`, 2026-12-01): виправлено перекриття поля вводу клавіатурою (`adjustResize`), автоприховування клавіатури та позиціонування відповіді асистента, а також `role = "system"` у `GeminiPlantService`. CI PASS (`46442619637`), `QA Verified`, підтверджено Власником на Samsung S24 Ultra (`RZCX326349A`).
- [x] `AUDIT-FIX-01` (`PR №50`, злито `3d7788b`, 2026-12-01): виправлено систему щоденних нагадувань (`UserPreferences.notificationsEnabled`, `ReminderScheduler`, `DailyReminderWorker`, `FlowersApplication`, `BootReceiver`, запит `POST_NOTIFICATIONS` для Android 13+ у `SettingsScreen` і чесний текст «Щодня вранці (орієнтовно о 09:00)»). 404/404 JVM unit-тестів PASSED, CI PASS (`46648989115`), `QA Verified` (Flash), фізично підтверджено Власником на Samsung Galaxy S24 Ultra (`RZCX326349A`).
- [x] `AUDIT-FIX-02 / STEP 1` (`PR №51`, злито `175e49a`, 2026-12-01): реалізовано `AppPhotoPathResolver` (відносні, старі абсолютні та cross-profile шляхи із захистом від Path Traversal/symlinks), інтеграцію в `ChatPhotoManager`, `TodayScreen`, `PlantDetailScreen` та правила `data_extraction_rules.xml` (`device-transfer` з `plants/` і `chat_photos/`). 414/414 JVM unit-тестів PASSED, CI PASS (`46662699592`), `QA Verified` (Flash), фізично підтверджено Власником на Samsung Galaxy S24 Ultra (`RZCX326349A`).
- [ ] `AUDIT-FIX-02 / DEVICE-TRANSFER-TEST` [В]: перевірка реального перенесення даних між Android-пристроями (`device-transfer`) — **PENDING**.
- [x] `AUDIT-FIX-02 / STEP 2 / PR-A` (`PR №52`, злито `482144c`, 2026-12-01): реалізовано ізольоване ядро створення, читання, шифрування та перевірки резервних архівів за Architecture v1.2 (`BackupManifest`, `BackupChecksum`, `BackupCrypto`, `BackupArchiveManager`, `BackupCryptoTest`, `BackupArchiveManagerTest`) із захистом `stagingDir`, лімітом розшифрованого потоку та координацією активних тимчасових файлів. 442/442 JVM unit-тестів PASSED, `assembleDebugAndroidTest` та `bundleRelease` BUILD SUCCESSFUL, CI PASS (`46729349265`), `QA Verified` (Flash, коміт `2e79dcd61d86d62f525ec74306d588afcd7d89fe`).
- [x] `AUDIT-FIX-02 / STEP 2 / PR-B` (`PR №53`, злито `a8347f0`, 2026-12-02): реалізовано та верифіковано інтеграцію Backup & Restore із Room v5 (`BackupRestoreLock` з `withWriteLock` та safe mode, `SqliteSnapshotManager` 6 таблиць + `MIN_SUPPORTED_DB_VERSION = 5` + очищення `content://`, `PhotoSnapshotManager`, `RecoveryJournal` з валідацією пошкодженого журналу та `stagingDir`, `BackupRestoreCoordinator` з двофазним експортом і захистом від конкурентних імпортів), інтеграцію у `FlowersApplication`, `FlowersDatabase`, `FlowersRepositoryImpl`, `GeminiPlantService`, `DailyReminderWorker`. 448/448 JVM unit-тестів PASSED, 63/63 data Android instrumented tests (`small_phone` API 36, включно з 15/15 `RoomBackupRestoreInstrumentedTest`) PASSED, `bundleRelease` BUILD SUCCESSFUL, CI PASS (`46879176377`), `QA Verified` (Flash, коміт `5f3760c`).
- [ ] `AUDIT-FIX-02 / STEP 2 / PR-C` [А+В]: UI резервного копіювання/відновлення, користувацький Safe Mode UI, усунення ризику ANR при startup recovery та фізична перевірка (включно з API 28 за наявності пристрою) — **не розпочинати без окремого дозволу Власника**.

## Оновлення сесії 039 (AUDIT FIX 02 / PR-C PR #54 злито) — 2026-12-03 (append-only)
- [x] `AUDIT-FIX-02 / STEP 2 / PR-C` (`PR №54`, злито `cfc6cbbf`, 2026-12-03): реалізовано та верифіковано Backup & Restore UI, неблокуюче стартове відновлення, `SafeModeScreen`, `ReadOnlyPlantsPreview`, 5-мовну локалізацію (UK/EN/DE/RU/ES), fail-closed `RecoveryJournal`, SAF на `Dispatchers.IO`, `InvalidationTracker.refreshVersionsAsync()`. Перевірено на Android 9 / API 28 (`api28_flowers`: 64/64 data, 14/14 UI, 20-plant E2E 1/1, чистий запуск), Android 16 / API 36 (`small_phone`: 32/32 backup data+UI, 19/19 UI-регресія, 24/32 `PlantChatComposeTest`), JVM 455/455, `bundleRelease` BUILD SUCCESSFUL, CI PASS (`47123566188`), `QA Verified` (HEAD `fe21a34`). Звіти й скриншоти: `docs/release/PR54_FINAL_RELEASE_GATE.md`, `docs/qa/pr54-design-gate/`.
- [x] **`AUDIT-FIX-02` (PR-A №52, PR-B №53, PR-C №54) — COMPLETED.** Залишкові ризики: 8 базових падінь `PlantChatComposeTest` з PR #49; 1 падіння `SoilCheckAndNavigationComposeTest` у спільному процесі (19/19 окремо); фізичне міжпристрійне перенесення (`device-transfer`) — **PENDING**.
- [x] **`AUDIT-FIX-03` (PR №55, злито `c2d97dfdd3a7520e73687c0615f15bc8b191b094`, 2026-12-04) — COMPLETED.** Виконано передачу `missingPhotosSkipped` та `invalidPhotosSkipped` у UI, локалізацію 5 мовами, фінальні QA-коригування (контраст іконки `Warning` >= 3:1, тест UI-лічильників і повного ізольованого Restore неповного `.flwbak`), Device UI Gate на S24 Ultra (`GO`). Пройдено `456/456` JVM, `33/33` instrumented (API 36), `bundleRelease`, зелений CI (`47341508838`), S24 Ultra dark+light скриншоти у `docs/qa/audit-fix-03/`. Звіт: `docs/qa/AUDIT_FIX_03_QA_REPORT.md`.
- [ ] **`AUDIT-FIX-04` (Public Release Blocker з PR №55) — OPEN / PUBLIC RELEASE BLOCKER.** Безпечна обробка історичних `content://` URI у `chat_attachments` під час Restore (`SqliteSnapshotManager.kt` наразі викидає `SecurityViolation`, на відміну від `plants`/`care_events`). Окремий блокер публічного релізу.











## 2026-12-04 — DESIGN-ROADMAP-HYBRID-AC (append-only)
- [x] **DESIGN-PLAN-00 / DOCUMENT ONLY:** підготовлено `docs/design/FLOWERS_HYBRID_AC_UI_UX_MASTER_PLAN.md` (Hybrid A+C, D0–D8, D6.1–D6.7, Owner Gates, Session Protocol START/END, QA, бюджет 0 PLN), окрема гілка `docs/flowers-hybrid-ac-uiux-roadmap-v1-20261204`.
- [ ] **DESIGN-PLAN-01:** незалежна QA + OWNER APPROVED → merge документаційного PR; без самостійного злиття.
- [ ] **DESIGN-D0:** Baseline audit, **НЕ РОЗПОЧИНАТИ** без дозволу Власника після merge плану.
- [ ] **DESIGN-D1–D5:** UX, wireframes, tokens, high-fi і Design Freeze, кожен крок лише після Owner Approved.
- [ ] **DESIGN-D6.1–D6.7:** реалізація невеликими UI-PR лише після D5, без платних API, втрати даних та конфліктів з Backup Integrity PR #55.
- [ ] **DESIGN-D7–D8:** фінальна QA й звіт, без самостійної публікації.


### 2026-12-04 — Owner Authorized Constitution Addendum (append-only)
- [x] Перевірено відсутність вимоги читати Hybrid A+C master plan у `CONSTITUTION.uk.md` на `main` та на початковому PR №56.
- [x] За прямою вказівкою Власника доповнено `CONSTITUTION.uk.md` §5.2.1 та англійський `CONSTITUTION.en.md` §5.2.1 у PR №56: обов'язкове читання кожним агентом, журнал SESSION START/END та OWNER gate.
- [ ] Незалежна QA і злиття документаційного PR №56 після рішення Власника; D0 не починати раніше.
- [x] **PR №56 SYNC (2026-12-04):** гілку `docs/flowers-hybrid-ac-uiux-roadmap-v1-20261204` синхронізовано з `origin/main` (`db5d30c41d376a0cfd5e7bef03a7894b9afcfd13`) звичайним merge без втрати записів, узгоджено `docs/governance/CONSTITUTION.{uk,en}.md` (§5.2.1). Очікує незалежної QA та дозволу Власника на злиття.
### 2026-12-04 — DESIGN SCREEN FREEZE CANDIDATE v1.0 (append-only)
- [x] Підготовлено 20 окремих відтворюваних SVG S01–S20, [галерею](../design/hybrid_ac/screens/README.md) та [контракт екранних переходів/UX/стилю](../design/hybrid_ac/HYBRID_AC_SCREEN_CONTRACT_V1.md).
- [x] У Master Plan закріплено `NO DESIGN DRIFT`, окремий D5 Design Freeze та Change Control тільки через Owner.
- [ ] **SCREEN-REVIEW-01** — Власник окремо переглядає екрани S01–S20 і дає `OWNER APPROVED — HYBRID AC SCREENS v1.0 — VISUAL FREEZE` або список ID відхилених екранів. **Поки що NOT APPROVED.**
- [ ] **DESIGN-D0** — не починати без окремого дозволу після merge PR №56.
- [ ] **AUDIT-FIX-04** — релізний блокер, не вирішений дизайном, чинний.


### 2026-12-04 — PREMIUM-VISUAL-V2 / Owner Directive (append-only)
- [x] Схвалено артнапрямок premium Hybrid A+C: фотореалістичні рослини, дорогий Material 3 UI, інтуїтивний догляд, жодних дешевих flat SVG visuals.
- [x] Додано `PREMIUM_VISUAL_DIRECTION_V2.md`, виправлено Master Plan, Screen Contract і Gallery: старі SVG **VISUAL REJECTED / STRUCTURE ONLY**.
- [x] **PREMIUM-ASSET-01 (RESOLVED у PR №56, 2026-12-04 15:20):** завантажено в PR №56 `docs/design/hybrid_ac/reference/Flowers_Hybrid_AC_Premium_Visual_Reference.png` і перевірено SHA-256 `f01d3d1fa772485d5fea5caaef8a689e089581ef63be32ad76289841d7ba292c` (art direction only).
- [ ] **DESIGN-D0** — тільки після окремого Owner Approved і merge плану.
- [ ] **DESIGN-D2-CORE** — high-fi S02 → Owner Quality Gate → high-fi S01 → Owner Gate → high-fi S06 → Owner Gate; 20 SVG не затверджувати.
- [ ] **DESIGN-D3/D4/D5** — система токенів з accepted core, 17 решти high-fi PNG, 20/20 Owner approval, freeze точних SHA, лише тоді дозвіл на D6 code.
- [ ] **AUDIT-FIX-04** — релізний блокер, залишається чинним.


### 2026-12-04 — Premium asset status consistency / independent audit (append-only)
- [x] **PREMIUM-ASSET-01 — independently verified:** файл у гілці PR №56, exact SHA-256 та Git blob збігаються з оригіналом.
- [x] Усунено застарілий live-status у `PREMIUM_VISUAL_DIRECTION_V2.md` і `reference/README.md`.
- [x] **PR-56 FINAL — MERGED (2026-12-04):** HEAD `cef493d02230ac1f896ceda0224d11e6a3c9a4c8` (`QA Verified`, CI `47353986492` PASS, `Owner Approved`) злито в `main` стандартним merge (`6c6a21d04de1c57a0bd99821134cee167c1cdbcb`). Усі дизайн-документи, Конституції §5.2.1 та PNG-референс (`SHA-256: f01d3d1fa772485d5fea5caaef8a689e089581ef63be32ad76289841d7ba292c`) у `main`. `D0` та `AUDIT-FIX-04` не розпочато.
- [ ] **OPEN RISKS REGISTRY (`RISK-01`..`RISK-14` — усі 14 OPEN):** `RISK-01` (P0 `AUDIT-FIX-04`), `RISK-02` (P0 Gemini Free Tier photo privacy), `RISK-03` (P1 `PRIVACY_POLICY.md`/`en`), `RISK-04` (P1 `DATA_SAFETY.md` vs `data_extraction_rules.xml`), `RISK-05` (P1 `ADR-021` `ПРОПОНОВАНО`), `RISK-06` (P2 `PROJECT_PROFILE.md`), `RISK-07` (P2 8 `PlantChatComposeTest` + 1 `SoilCheckAndNavigationComposeTest`), `RISK-08` (P2 PR №48 `CONFLICTING`), `RISK-09` (P2 Sandbox Gradle/test run), `RISK-10` (P2 дії Власника `O-1`/`device-transfer`/`TASK-027`/`021`/`028`), `RISK-11` (P3 2 редакційні недоліки `DECISIONS.md` & `PREMIUM_VISUAL_DIRECTION_V2.md` §6), `RISK-12` (P2 instrumented тести відсутні в `android-ci.yml`), `RISK-13` (P1 суперечність `device-transfer` у `PRIVACY_POLICY.md`/`DATA_SAFETY.md`), `RISK-14` (P2 >70 `.md` файлів на `main` не прочитано). Повний перелік — у `CURRENT_STATE.md`.
- [ ] **RISK-02 RESEARCH DOCS (PR №57, `docs/risk-02-gemini-privacy-research`):** зафіксовано `[INBOX-016]` у `OWNER_INBOX.md` (усі 14 ризиків `RISK-01`..`RISK-14` залишаються `OPEN`). Очікує незалежної QA, зеленого CI та рішення щодо злиття (`https://github.com/SaVoJ13/flowers/pull/57`).
- [ ] **`AUDIT-FIX-04` (`fix/audit-04-chat-attachment-content-uri`) — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА ЗЛИТТЯ PR.** Виправлено безпечну фільтрацію історичних `content://` URI у `chat_attachments` під час Restore (`SqliteSnapshotManager.kt`), розширено `RoomBackupRestoreInstrumentedTest.kt`, пройдено `456/456` JVM, `18/18` `com.flowers.app.data.backup` (API 36 `emulator-5554`), `bundleRelease` PASS. `RISK-02`..`RISK-14` залишаються `OPEN`.
- [x] **`RISK-01` (`AUDIT-FIX-04`, PR №58) — CLOSED (2026-12-04).** PR №58 злито в `main` (`4aa6e66f0551fb99cd4833c5ac59d89591e616e4`). **`RISK-02`..`RISK-14` залишаються `OPEN`.**
- [ ] **`RISK-07` (`fix/risk-07-compose-test-failures`) — IN PROGRESS.** Діагностика та виправлення 8 базових падінь `PlantChatComposeTest` на `main` + 1 збою ізоляції `SoilCheckAndNavigationComposeTest`.
- [ ] **`RISK-07` (`fix/risk-07-compose-test-failures`) — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА ЗЛИТТЯ PR.** Усунуто `mergeDescendants` у `PlantChatScreen.kt` (`pointerInput` + `detectTapGestures`) та витік `viewModelScope` перед `db.close()` у `PhotoDiagnosisComposeTest.kt` і `SoilCheckAndNavigationComposeTest.kt`. Пройдено `67/67` `com.flowers.app.ui` (API 36 `emulator-5554`), `456/456` JVM, `bundleRelease` PASS. `RISK-02`..`RISK-06`, `RISK-08`..`RISK-14` залишаються `OPEN`.
- [x] **`RISK-07` (PR №59) — CLOSED (2026-12-04).** PR №59 злито в `main` (`bad97c6a580714d8938fa5ff9e7a7d42b3fbbb12`), `QA Verified`, CI `47395652600` PASS.
- [ ] **`RISK-03` / `RISK-04` / `RISK-06` / `RISK-11` / `RISK-13` (`docs/privacy-and-governance-sync`) — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА ЗЛИТТЯ PR.** Актуалізовано `PRIVACY_POLICY.md`, `PRIVACY_POLICY.en.md`, `DATA_SAFETY.md`, `PROJECT_PROFILE.md`, `PREMIUM_VISUAL_DIRECTION_V2.md` §6, додано `ADR-022` у `DECISIONS.md`. `RISK-02`, `RISK-05`, `RISK-08`, `RISK-09`, `RISK-10`, `RISK-12`, `RISK-14` залишаються `OPEN`.
- [x] **`RISK-03` / `RISK-04` / `RISK-06` / `RISK-11` / `RISK-13` (PR №60) — CLOSED (2026-12-04).** PR №60 злито в `main` (`a0d7f64a5cb3553873fda1c216509b6ba08ab164`), `QA Verified`, CI `47397983138` PASS.
- [ ] **`DESIGN-D0` (`docs/d0-baseline-audit`) — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА ЗЛИТТЯ PR.** Підготовлено `docs/design/D0_BASELINE_AUDIT.md` (інвентаризація UI, залежності PR №55/№58, матриця крайових станів, `Code: NO`, `0 PLN`). `RISK-02`, `RISK-05`, `RISK-08`, `RISK-09`, `RISK-10`, `RISK-12`, `RISK-14` залишаються `OPEN`.
- [x] **`DESIGN-D0` (PR №61) — COMPLETED (2026-12-04).** PR №61 злито в `main` (`4a239678bf3a5a5a518194d79b4ab5701fe7e608`), `QA Verified`, CI `47402298781` PASS.
- [ ] **`DESIGN-D1` (`docs/d1-user-flows`) — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА ЗЛИТТЯ PR.** Підготовлено `docs/design/D1_USER_FLOWS.md` (5 сценаріїв A–E, фото без AI, `S07 → S08`, 0/1/5/20+, out-of-scope, `Code: NO`, `0 PLN`).
- [x] **`DESIGN-D1` (PR №62) — COMPLETED (2026-12-04).** PR №62 злито в `main` (`ec91d84b0e1909a59c2d1b0fb4334ee7d951da9c`), `QA Verified`, CI `47403386428` PASS.
- [ ] **`DESIGN-D2-CORE` (`docs/d2-premium-core-screens`) — `WAIT OWNER` (після QA/CI PR №63).** Підготовлено 3 high-fi `1179×2556` PNG (`S02`, `S01` v2 з лічильником і `+ Додати`, `S06`) та `docs/design/D2_PREMIUM_CORE/README.md` (`Code: NO`, `0 PLN`). Перехід до `D3` заборонений без письмового `OWNER VISUAL APPROVAL — PREMIUM CORE S02/S01/S06`.
- [x] **`DESIGN-D2-CORE` (PR №63) — COMPLETED & OWNER APPROVED (2026-12-04).** PR №63 злито в `main` (`020efc2c0f8129ee29dd2f1a07ca1f943f500454`, CI `47407454103` PASS); Власник погодив `S02/S01/S06` (`ADR-023`).
- [ ] **`DESIGN-D3` (`docs/d3-design-system`) — `WAIT OWNER` (після QA/CI PR №64).** Створено та оновлено `docs/design/D3_DESIGN_SYSTEM.md` (повні Light/Dark токени з `outline` `≥3:1`, `errorContainer`, `S01` скрім/minHeight, компоненти `S06`/`S15`/`S16`, `320dp`/`fontScale 2.0×`, 5 мов; `Code: NO`, `0 PLN`). Перехід до `D4` потребує `OWNER APPROVED`.
- [x] **`DESIGN-D3` (PR №64) — COMPLETED & OWNER APPROVED (2026-12-04).** PR №64 злито в `main` (`1822bde0d6650dce45b741bc60050342323a91f6`, CI `47413015643` PASS); Власник погодив старт `D4` («погоджую»).
- [ ] **`DESIGN-D4` (`docs/d4-premium-screens`) — IN PROGRESS / PARTIAL (9/20).** Готові `S03`, `S04`, `S05`, `S07`, `S08`, `S15` (`1179×2556` PNG) + `D2` (`S01`, `S02`, `S06`); решта 11 екранів (`S09`–`S14`, `S16`–`S20`) + 5 Dark Theme PNG очікують скидання 4-год квоти `image-generator` (`HTTP 429`). `Code: NO`, `0 PLN`.
- [x] **`DESIGN-D4 / BATCH 1` (PR №65) — MERGED (2026-12-04).** PR №65 злито в `main` (`f82f1041eee822fa60a29acb2e1d2ca448ad6bfa`, `QA Verified`, CI `47416035537` PASS).
- [ ] **`DESIGN-D4 / BATCH 2` (`docs/d4-premium-screens-batch2`) — `20/20` LIGHT THEME READY · `WAIT OWNER`.** Додано решту 11 світлих `1179×2556` PNG (`S09`–`S14`, `S16`–`S20`) та повний `D4_PREMIUM_SCREENS/README.md`; 5 Dark Theme PNG очікують скидання квоти (`HTTP 429`, ~05:07 CET). `Code: NO`, `0 PLN`.
- [x] **`DESIGN-D4 / BATCH 2` (PR №66) — MERGED (2026-12-05).** PR №66 злито в `main` (`3aa7514`, `QA Verified`, CI `47456519240` PASS). Усі 20/20 Light Theme PNG у `main`.
- [ ] **`DESIGN-D4 / DARK THEME` (`docs/d4-dark-theme-validation`) — `20/20` LIGHT + `5/5` DARK READY · `WAIT OWNER`.** Згенеровано та верифіковано 5 Dark Theme `1179×2556` PNG (`S01`, `S02`, `S06`, `S13`, `S19`) + оновлено `D4_PREMIUM_SCREENS/README.md`. `Code: NO`, `0 PLN`. Очікує QA, CI, злиття й візуального схвалення Власником перед `D5 Design Freeze`.
- [x] **`DESIGN-D4 / DARK THEME` (PR №67) — COMPLETED & OWNER APPROVED (2026-12-05).** PR №67 злито в `main` (`a5807d2`, `QA Verified`, CI `47509941193` PASS); Власник погодив увесь дизайн D4 («погоджую», `ADR-024`).
- [ ] **`DESIGN-D5` (`docs/d5-design-freeze`) — `WAIT OWNER CODE APPROVED`.** Зафіксовано `docs/design/D5_DESIGN_FREEZE.md` (20 Light + 5 Dark SHA-256, `D3`, мапінг `D6.1–D6.7`, `ADR-024`, `Code: NO`, `0 PLN`). Очікує QA, CI, злиття PR та `CODE APPROVED` на старт `D6.1`.
- [x] **`DESIGN-D5` (PR №68) — COMPLETED & CODE APPROVED (2026-12-05).** PR №68 злито в `main` (`2937f84`, `QA Verified`, CI `47510916522` PASS); Власник надав `CODE APPROVED` («погоджую»).
- [ ] **`D6.1 / UI-01` (`feat/d6-1-theme-and-shared-ui`) — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА CI.** Оновлено `Color.kt`, `Theme.kt`, `Type.kt`, `BottomNavBar.kt` (5 мов), створено `FlowersSharedComponents.kt`, `FlowersThemeTokensTest.kt`, `D61ThemeAndSharedComponentsComposeTest.kt`. `460/460` JVM PASS, `bundleRelease` PASS, `6/6` `D6.1`+`SoilCheck` Compose-тестів PASS (`api28_flowers`), `0 PLN`.
- [x] **`D6.1 / UI-01` (PR №69) — MERGED (2026-12-05).** PR №69 злито в `main` (`4258c83`, `QA Verified`, CI `47516685786` PASS, перевірено на S24 Ultra).
- [ ] **`D6.2 / UI-02` (`feat/d6-2-today-soilcheck`) — ОЧІКУЄ ПОВТОРНОЇ QA ТА CI.** Оновлено `TodayScreen.kt` (`S01`, `S07`, `S08`, адаптивні кнопки `1.22f:1f` без обрізання, плюралізація, `isLoading`, 0 емодзі) + `D62TodayScreenComposeTest.kt`. `460/460` JVM PASS, `bundleRelease` PASS, `10/10` Compose-тестів PASS (`api28_flowers`), `0 PLN`.
- [x] **`D6.2 / UI-02` (PR №70) — MERGED (2026-12-05).** PR №70 злито в `main` (`0f499af`, `QA Verified`, CI `47524204804` PASS).
- [ ] **`D6.3 / UI-03` (`feat/d6-3-my-plants`) — ОЧІКУЄ ПОВТОРНОЇ QA ТА CI.** Оновлено `PlantsListScreen.kt` (`S02` фотосітка + пошук/порожній пошук + `ChronoUnit.DAYS` + чіпи + заглушка, скролабельний `S03`) + `D63MyPlantsScreenComposeTest.kt`. `460/460` JVM PASS, `bundleRelease` PASS, `3/3` Compose-тестів PASS (`api28_flowers`), `0 PLN`.
- [x] **`D6.3 / UI-03` (PR №71) — MERGED (2026-12-05).** PR №71 злито в `main` (`c0bd4cc`, `QA Verified`, CI `47530270113` PASS).
- [ ] **`D6.4 / UI-04` (`feat/d6-4-add-edit-plant`) — ОЧІКУЄ ПОВТОРНОЇ QA ТА CI.** `PlantsViewModel.kt` + `AddEditPlantScreen.kt`: локальне фото без авто-AI (`onPhotoSelectedWithoutAi`), оновлений текст `S04`, `AddPlantDraft` + `rememberSaveable` (поворот + `S05 → S15`), добровільна кнопка AI (онлайн + офлайн), `S15` `AiUnavailableBanner`, `D64AddEditPlantScreenComposeTest.kt`. `460/460` JVM PASS, `bundleRelease` PASS, `13/13` Compose-тестів PASS (`api28_flowers`), `0 PLN`.
- [x] **`D6.4 / UI-04` (PR №72) — MERGED (2026-12-05).** PR №72 злито в `main` (`d631408`, `QA Verified`, CI `47533502487` PASS).
- [ ] **`D6.5 / UI-05` (`feat/d6-5-plant-detail`) — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА CI.** Оновлено `PlantDetailScreen.kt` (`S06`, `S16` `MissingPhotoPlaceholder`, `CareHistoryRow`, 0 емодзі) + `D65PlantDetailScreenComposeTest.kt`. `460/460` JVM PASS, `bundleRelease` PASS, `1/1` Compose-тест PASS (`api28_flowers`), `0 PLN`.
- [ ] **`D6.5 / UI-05` QA-виправлення (`feat/d6-5-plant-detail`, PR №73) — ОЧІКУЄ ПОВТОРНОЇ QA ТА CI.** Додано `snoozeSoilCheck`, `onNavigateToEdit`, «Перевірити ґрунт» (`S07`→`S08`), мапінг `lightLevel`, «Запитати AI», «До списку рослин». `460/460` JVM PASS + `bundleRelease` PASS, `2/2` `D65PlantDetailScreenComposeTest` PASS (`api28_flowers`), `0 PLN`.
- [ ] **`D6.5 / UI-05` QA Round 2 (`feat/d6-5-plant-detail`, PR №73) — ОЧІКУЄ ПОВТОРНОЇ QA ТА CI.** Додано `updatePlantPhotoLocally`, `S16` локальний chooser фото, `_processingActionPlantIds` дубльтап-захист, `statusText` ключ `today`. `460/460` JVM PASS, `bundleRelease` PASS, `5/5` `D65PlantDetailScreenComposeTest` PASS (`api28_flowers`), `0 PLN`.
- [x] **`D6.5 / UI-05` (PR №73) — MERGED (2026-12-05).** PR №73 злито в `main` (`77c7ea2`, `QA Verified`, CI `47538103945` PASS).
- [ ] **`D6.6 / UI-06` (`feat/d6-6-diagnosis-chat`) — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА CI.** Оновлено `AiDisclaimer.kt`, `PlantDiagnosisScreen.kt` (`D3`/`D5` форми, 0 емодзі, `S15` `AiUnavailableBanner`), `PlantChatScreen.kt` (збережено `[L-008]` `.pointerInput`) + `D66DiagnosisAndChatComposeTest.kt`. `460/460` JVM PASS, `bundleRelease` PASS, `3/3` `D66` + `6/6` `PhotoDiagnosis` + `32/32` `PlantChat` PASS (`api28_flowers`), `0 PLN`.
- [ ] **`D6.6 / UI-06` QA-виправлення (`feat/d6-6-diagnosis-chat`, PR №74) — ОЧІКУЄ ПОВТОРНОЇ QA ТА CI.** Прибрано `🛡️`, оновлено всі картки (`20.dp`) і кнопки (`999.dp`/`48.dp+`), додано `AiDisclaimerText` та `S15` `AiUnavailableBanner` у `PlantChatScreen.kt`, `5/5` `D66DiagnosisAndChatComposeTest` (`[L-009]`, `320dp`/`1.6f` Dark, `S10`, `S15`), `460/460` JVM PASS, `bundleRelease` PASS (`api28_flowers`), `0 PLN`.
- [ ] **`D6.6 / UI-06` QA Round 2 (`feat/d6-6-diagnosis-chat`, PR №74) — ОЧІКУЄ ФІНАЛЬНОЇ QA ТА CI.** Прибрано `Snackbar`-дубль у `PlantChatScreen.kt`, `ChatViewModel` `Offline`/`RateLimited` активує `S15`, `weight(1f)` у `S10`, `6/6` `D66` + `6/6` `PhotoDiagnosis` + `32/32` `PlantChat` (`44/44` Compose PASS) + `460/460` JVM PASS + `bundleRelease` PASS (`api28_flowers`), `0 PLN`.
- [x] **`D6.6 / UI-06` (PR №74) — MERGED (2026-12-05).** PR №74 злито в `main` (`d259aa4`, `QA Verified`, CI `47543547930` PASS).
- [ ] **`D6.7 / UI-07` (`feat/d6-7-settings-backup-safemode`) — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА CI.** Оновлено `SettingsScreen.kt`, `BackupDialogs.kt`, `StartupRecoveryAndSafeModeScreens.kt` (`D3`/`D5` форми/пілюлі `48.dp+`, 0 емодзі, збережено `PR #55`/`#58`) + `D67SettingsAndBackupComposeTest.kt`. `460/460` JVM PASS, `bundleRelease` PASS, `20/20` Compose PASS (`api28_flowers`), `0 PLN`.
- [ ] **`D6.7 / UI-07` QA-виправлення (`feat/d6-7-settings-backup-safemode`, PR №75) — ОЧІКУЄ ФІНАЛЬНОЇ QA ТА CI.** Оновлено всі кнопки `BackupDialogs.kt` (`999.dp`/`48.dp+`), темні рамки `outlineVariant` у `SettingsScreen.kt`/`StartupRecoveryAndSafeModeScreens.kt`, `weight(1f)` у сповіщеннях, `6/6` `D67SettingsAndBackupComposeTest` + `16/16` `BackupAndSafeMode`/`SettingsScreen` (`22/22` Compose PASS), `460/460` JVM PASS, `bundleRelease` PASS (`api28_flowers`), `0 PLN`.
- [x] **`D6.7 / UI-07` (PR №75) — MERGED (2026-12-05).** PR №75 злито в `main` (`27a77c9`, `QA Verified`, CI `47546019328` PASS).
- [ ] **`ADR-025 / fix/force-light-theme` — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА CI.** Зафіксовано завжди світлу тему (`MainActivity.kt`, `Theme.kt` `darkTheme = false`), додано `flowersThemeDefaultsToLightTheme` (`3/3` `D61` Compose PASS), `460/460` JVM PASS, `bundleRelease` PASS, `assembleDebug` PASS (`0 PLN`).
- [ ] **`ADR-025 / PR №76` QA-виправлення (`fix/force-light-theme`) — ОЧІКУЄ ПОВТОРНОЇ QA ТА CI.** Прибрано `isSystemInDarkTheme()` із `FlowersSurfaceCard` та `UpcomingPlantCard`, додано `SystemBarStyle.light(...)`, тест під `UI_MODE_NIGHT_YES` (`7/7` `D61`+`D62` PASS), `460/460` JVM PASS, `bundleRelease` PASS, `assembleDebug` PASS (`0 PLN`).
- [x] **`ADR-025` (PR №76) — MERGED (2026-12-05).** PR №76 злито в `main` (`14d1f99`, `QA Verified`, CI `47573774361` PASS).
- [ ] **`D7` (`feat/d7-l10n-strings`, PR #77) — ОЧІКУЄ ПОВТОРНОЇ QA ТА CI.** Винесено 16 нових UI-рядків `D6` у 5 мов (`uk`/`en`/`de`/`es`/`ru`, включно з `plant_detail_ask_ai`) та `photo_missing_placeholder`, оновлено `D62`/`D63`/`D64`/`D65`/`D67` і `D7LocaleSmokeComposeTest`, уточнено `D7_RELEASE_READINESS.md`. `460/460` JVM PASS, `bundleRelease` PASS, `assembleDebug` PASS, `36/36` Compose PASS (`api28_flowers`), `0 PLN`.
- [x] **`D7` (PR #77) — MERGED (2026-12-05).** PR #77 злито в `main` (`e46d89a`, `QA Verified`, CI `47576971834` PASS).
- [ ] **`feat/settings-language-picker` — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА CI.** Додано вибір мови застосунку в `SettingsScreen.kt` (`Системна`, `uk`, `en`, `de`, `es`, `ru`), `locales_config.xml`, `AppLanguageManager.kt`, `MainActivity.attachBaseContext`, 5-мовні `settings_language_*`, `AppLanguageManagerTest` і `D67` Compose-тест (`462/462` JVM, `bundleRelease`, `assembleDebug`, `12/12` Compose PASS; встановлено на `RZCX326349A`), `0 PLN`.
- [x] **`feat/settings-language-picker` (PR #78) — MERGED (2026-12-06).** PR #78 злито в `main` (`b45872d`, `QA Verified`, CI `47580860511` PASS).
- [x] **`P0.1` Інвентаризація (`docs/p0-1-l10n-inventory`) — ГОТОВО (2026-12-06).** Повний скан 86 `.kt` файлів (43 файли, 788 літералів), класифікація A/B/C/D/E та план 5 PR у `docs/design/P0_1_L10N_INVENTORY.md`.
- [ ] **`P0.1-PR1..PR5` (Повна 5-мовна локалізація `uk/en/de/es/ru`) — У РОБОТІ.** Послідовне закриття категорій A/B/C/D, тест паритету `strings.xml`, `plurals`, `AiPrompt`, `320dp`/`fontScale 2.0` та скріншоти на S24 Ultra.
  - [ ] **`P0.1-PR1` (`feat/p0-1-pr1-l10n-infra`) — ОЧІКУЄ QA ТА CI.** `LocaleResourcesParityTest`, `<plurals>`, `AppLanguageManager`, `FlowersApplication`, `DailyReminderWorker`, `NotificationHelper` (`463/463` JVM, `bundleRelease`, `assembleDebug` PASS, `0 PLN`).
  - [x] **`P0.1-PR1` (PR #80) — MERGED (2026-12-06).** PR #80 злито в `main` (`9b4233e`, `QA Verified`, CI `47624505620` PASS).
  - [ ] **`P0.1-PR2` (`feat/p0-1-pr2-settings-today-plants`) — ОЧІКУЄ QA ТА CI.** Локалізовано `SettingsScreen`, `TodayScreen`, `PlantsListScreen` у 5 мовах + `<plurals>`, видалено `Locale("uk")`, оновлено `settings_privacy_body`, `463/463` JVM PASS, `bundleRelease`/`assembleDebug` PASS, `21/21` Compose PASS (`0 PLN`).
  - [x] **`P0.1-PR2` (PR #81) — MERGED (2026-12-06).** PR #81 злито в `main` (`29e85d9`, `QA Verified`, CI `47625492280` PASS).
  - [ ] **`P0.1-PR3` (`feat/p0-1-pr3-plant-detail-add-edit`) — ОЧІКУЄ QA ТА CI.** `RoomLocationLocalizer`, `PlantsViewModel` (`ROOM_ALL`), `PlantDetailScreen` у 5 мовах, усунуто `Locale("uk")`, `463/463` JVM PASS, `bundleRelease`/`assembleDebug` PASS, `17/17` Compose PASS (`0 PLN`).
  - [x] **`P0.1-PR3` (PR #82) — MERGED (2026-12-06).** PR #82 злито в `main` (`3987044`, `QA Verified`, CI `47626633951` PASS).
  - [ ] **`P0.1-PR4` (`feat/p0-1-pr4-add-edit-catalog`) — ОЧІКУЄ QA ТА CI.** Локалізовано `AddEditPlantScreen` (78 літералів, `FlowRow` для `320dp`/`fontScale 2.0`, `RoomLocationLocalizer`) і `CatalogScreen` (23 літерали) у 5 мовах, `463/463` JVM PASS, `bundleRelease`/`assembleDebug` PASS, `13/13` Compose PASS (`0 PLN`).
  - [x] **`P0.1-PR4` (PR #83) — MERGED (2026-12-06).** PR #83 злито в `main` (`52989fe`, `QA Verified`, CI `47628016146` PASS).
  - [ ] **`P0.1-PR5` (`feat/p0-1-pr5-diagnosis-components`) — ОЧІКУЄ QA ТА CI.** Локалізовано `PlantDiagnosisScreen` (49 літералів), `AiDisclaimer` + `AiReportButton` (`48.dp` touch targets, `ReportReason`) у 5 мовах, `463/463` JVM PASS, `bundleRelease`/`assembleDebug` PASS, `17/17` Compose PASS (`0 PLN`).
  - [x] **`P0.1-PR5` (PR #84) — MERGED (2026-12-06).** PR #84 злито в `main` (`4636339`, `QA Verified`, CI `47628941705` PASS).
  - [ ] **`P0.1-PR6` (`feat/p0-1-pr6-viewmodel-ai-domain`) — ОЧІКУЄ QA ТА CI.** Локалізовано `AiPrompt`/`GeminiPlantService`/`FlowersNavHost` під активну мову, `SoilCheckAdvisor`, `AiErrorMapper`, `BackupSessionManager`, `BackupViewModel`, `StartupRecoveryCoordinator`, `TodayScreen` (`RoomLocationLocalizer`) і `PlantDiagnosisScreen` (`diagnosis_disclaimer_fallback`), додано 35 ключів у 5 мовах, перевірено `320dp` + `fontScale 2.0`, `force-stop` рестарт, скріншоти 5 мов на `api28_flowers`, `install -r` на `RZCX326349A`, `463/463` JVM PASS, `bundleRelease`/`assembleDebug` PASS (`0 PLN`).
  - [x] **`P0.1-PR6` (PR #85) — MERGED (2026-12-06).** PR #85 злито в `main` (`82cbc5a`, `QA Verified`, CI `47633240475` PASS). Блокувальник `P0.1` ЗАКРИТО.
- [ ] **`P0-2` (`fix/p0-2-toxicity-safety-notice`) — ОЧІКУЄ QA ТА CI.** Прибрано `toxicity_info` з `AiPrompt.identifyPlantFromPhotoPrompt()`, зафіксовано `"UNKNOWN"` у `GeminiPlantService`, додано обов'язковий `SafetyNotice` у `PlantDetailScreen` (навіть при `species == null`/`pods.isEmpty()`) та `AddEditPlantScreen`, оновлено `AiPromptTest`/`GeminiPlantServiceTest`, `463/463` JVM PASS, `bundleRelease`/`assembleDebug` PASS, `19/19` Compose PASS (`api28_flowers`, `0 PLN`).
- [ ] **`P0-3`..`P0-4` (`AiReportButton`+`firestore.rules`, R8/ProGuard) — ЧЕКАЄ ПІСЛЯ `P0-2`.**
  - [x] **`P0-2` (PR #86) — MERGED (2026-12-06).** PR #86 злито в `main` (`68ed349`, `QA Verified`, CI `47635043107` PASS). Блокувальник `P0-2` ЗАКРИТО.
  - [ ] **`P0-3` (`feat/p0-3-ai-report-firestore-rules`) — ОЧІКУЄ QA ТА CI.** Додано `AiReportButton` у `PlantChatScreen` (`plant_chat`) і `PlantDiagnosisScreen` (`photo_diagnosis`), оновлено `AiReport`, `firestore.rules` (через `firestore-rules-author`), `AiReportTest`, `rules.test.mjs`; `464/464` JVM PASS, `bundleRelease`/`assembleDebug` PASS, `44/44` Compose PASS (`api28_flowers`), `install -r` на `RZCX326349A` (`0 PLN`). Деплой `firestore.rules` — дія Власника.
  - [x] **`P0-3` (PR #87) — MERGED (2026-12-06).** PR #87 злито в `main` (`e55fc08`, `QA Verified`, CI `47636263931` PASS). Блокувальник `P0-3` ЗАКРИТО (деплой `firestore.rules` — крок Власника).
  - [ ] **`P0-4` (`feat/p0-4-r8-proguard`) — ОЧІКУЄ QA ТА CI.** Увімкнено `isMinifyEnabled = true` і `isShrinkResources = true` у `app/build.gradle.kts`, додано keep-правила в `app/proguard-rules.pro` (Gson, Room, Backup, Firebase, AI DTO, WorkManager); `464/464` JVM PASS, `bundleRelease` (8 012 036 Б), `assembleRelease` (4 104 852 Б), `lintVitalRelease` PASS, smoke-запуск `app-release.apk` на `api28_flowers` PASS (`0 PLN`).
    - Додано `-keep class com.flowers.app.data.model.** { *; }` та `-keep class com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory { *; }`; `bundleRelease` (8 027 431 Б), `assembleRelease` (4 121 236 Б), `mapping.txt` і smoke на `api28_flowers` PASS (`0 PLN`).
  - [x] **`P0-4` (PR #88) — MERGED (2026-12-06).** PR #88 злито в `main` (`d082724`, `QA Verified`, CI `47638054838` PASS). Блокувальник `P0-4` ЗАКРИТО.
- [x] **`OWNER ACCEPTED — D8 RELEASE CANDIDATE` (2026-12-06).** Live `firestore.rules` (`flowers-e7b27`) `8/8` PASS, 3 тестові документи видалено, зафіксовано `SHA-256` AAB (`939CC2DEC179F1147F0A9762F513F36A1BB1F9F5E3A03D8A17A81D6E82C31A2E`), `versionCode=1`/`versionName=1.0.0`, створено `docs/release/D8_CLOSED_PILOT_PLAN.md` (`GO` Internal smoke → Closed Testing; `NO-GO` Production; `0 PLN`).
- [ ] **`P1 Release Readiness` — НАСТУПНИЙ ЕТАП.** (1) Локалізація `CARE_PODS`/`CATALOG`/`SYMPTOM_DECISION_TREE`; (2) Синхронізація `PRIVACY_POLICY` і `DATA_SAFETY`; (3) App Check у monitoring/metrics режимі → enforcement для Cloud Firestore; (4) Повна перевірка API 35/36; (5) TalkBack та accessibility audit.
- [ ] **`API36-INTERNAL-RC` (`build/api-36-internal-pilot`) — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА CI.** Після блокування Play Console оновлено `compileSdk/targetSdk 36`, AGP `8.9.3`, `versionCode 2`, `versionName 1.0.1`; `464/464` JVM PASS, `lintVitalRelease`/`bundleRelease` PASS, `jar verified`, AAB `7 993 138` Б, SHA-256 `BF4AEB01FA38C9D1F08EC248E2DB5C71A03C4300DD8A53CF2070441E98C3FEED`. Наступний крок після QA/CI — замінити AAB у чернетці Internal testing; Production `NO-GO` (`0 PLN`).
  - **CI:** PR #90, run `47643610586` — PASS (`5m14s`, release bundle safeguards PASS). Статус: очікує лише незалежної QA перед злиттям.
  - [x] **`API36-INTERNAL-RC` (PR #90) — MERGED (2026-12-06).** PR #90 злито в `main` (`c170428`, `QA Verified`, CI `47644130048` PASS).
- [ ] **`1.0.2 / Chat Diagnostics & UX Fix` (`fix/chat-errors-and-diagnostics`) — ОЧІКУЄ QA, CI ТА ДОЗВОЛУ ВЛАСНИКА НА ЗЛИТТЯ.** Зафіксовано на S24 Ultra (`RZCX326349A`, `1.0.1`) `Error obtaining AppCheck token -> code: 403 Permission denied on the service.`, виправлено `ChatViewModel.executeChatRequest()`, додано `AppCheckPreflight` + `AiErrorMapper.sanitizeDiagnostics`, `values-es/strings.xml` `formatted="false"`, `versionCode=3`/`versionName="1.0.2"`, `469/469` JVM PASS, `lintDebug`/`lintVitalRelease` PASS, `assembleDebug`/`bundleRelease` PASS (`7 997 784` Б, `0 PLN`).

- [x] **`Calm Coach UI + LIA Persona` (`feat/lia-persona`, `1.0.4 (8)`) — `QA Verified` & MERGED TO LOCAL `main` (2026-12-08).** Реалізовано `docs/LIA_PERSONA.md`, 7 емоцій (`LiaEmotionResolver`, `LiaResponseValidator`, `LiaPersonaEngine`, `RecoveryPlanStore`, `LiaProactiveObserver`, `LiaNotificationPolicy`, `LiaAnalytics`, `LiaViewModel`, `LiaScreen`), 5-мовні `strings.xml`, `LiaPersonaTestSuite`, QA-фікси (`f045b8c`). `testDebugUnitTest compileDebugAndroidTestKotlin` — `BUILD SUCCESSFUL` (`490/490` JVM), `bundleRelease` (`jar verified.`), незалежна QA — `QA Verified` (`0 PLN`).
- [ ] **`ADR-027 / Paid Gemini Billing Compliance` (`feat/paid-gemini-billing-compliance`) — ОЧІКУЄ НЕЗАЛЕЖНОЇ QA ТА CI.** Закрито `RISK-02` (`ADR-027`, `flowers-e7b27` Paid Tier 1 `PREPAY 45 PLN` + Blaze), додано обробку `HTTP 402` / `spend cap` у `AiErrorMapper` (5 мов без згадок про оплату/free), `DEFAULT_MAX_OUTPUT_TOKENS = 1024` у `GeminiPlantService`, оновлено `PRIVACY_POLICY` (uk/en) та `DATA_SAFETY` (`Shared = Ні` за DPA); `493/493` JVM PASS, `lintDebug` PASS (`0 PLN` додаткових витрат).
- [ ] **Голос Лії в чаті** (`feat/lia-chat-voice`) — перевірити діалоги на Gemini та відповідність емоції тексту на Android.
- [ ] **Фонова пам’ять Лії** (`feat/lia-care-history`) — відбір давньої події; далі незалежний огляд і перевірка запиту про полив на телефоні.

- [ ] **Простір Лії — «Нефритове скло».** Наступний крок після огляду коду — перевірити підписану збірку на S24 Ultra.

- [ ] **Flowers 1.0.9 (13).** Завантажити підписаний AAB до Internal testing для перевірки вкладки Лія на S24 Ultra.

- [ ] **Flowers 1.0.10 (14).** Завантажити AAB у Internal testing і перевірити обидва чати на S24 Ultra.

- [ ] **Напівпрозорі картки Лії.** Переглянути два знімки перед формуванням нового AAB.

- [ ] **Flowers 1.0.11 (15).** Погоджені картки включено. Наступний крок — завантажити AAB у Internal testing.

- [ ] **Світле скло.** Погоджений варіант реалізовано й перевірено на емуляторі. Наступний крок після перегляду — включити в тестовий AAB.

- [ ] **Наступна тестова збірка Flowers — межі порівняння фото Лією.** Включити вже внесене виправлення інструкції. На S24 Ultra повторити запит із новим фото того самого листка: Лія має сказати, що має лише попередній текстовий опис і за ним не може визначити зміну плями. У CSV очікується один новий запис PHOTO_ANALYSIS. [Результат попереднього тесту](../LIA_PERSONA.md#повторне-фото-того-самого-листка-монстери).

- [ ] **Наступний крок — структура картки рослини.** Підготувати макет для погодження.
  - Фото — близько 45% висоти першого екрана. Під фото — назва рослини й один компактний горизонтальний рядок із двома діями. Для першого макета використати «Запитай Лію» і «Діагностика за фото» з короткими підписами.
  - «Історія догляду» та «Історія росту» — окремі згорнуті рядки. Відкривати кожну за натисканням. Перевірити на S24 Ultra, чому історія догляду порожня в наявних картках. Перевірити, що нова підтверджена подія з’являється в картці тієї самої рослини. Для порожньої історії пояснити, як з’явиться перший запис.
  - Нижче — поради Лії щодо догляду за цією рослиною. Цікаві факти про вид розглянути як додатковий блок із даними, отриманими під час розпізнавання за фото або пошуку за назвою. У самому низу — інформація про безпеку.
  - Перед реалізацією узгодити, де на картці буде доступна перевірка ґрунту у день нагадування.

- [ ] **CR-001 — новий образ Лії (листок з обличчям).** Власник переглядає макети в `docs/design/proposals/CR-001_lia_leaf/`. Якщо погоджено: оновити `LIA_PERSONA.md` §1/§4, замовити растрові шари листка, перевірити 5 мов і шрифт 2.0×, лише після цього — реалізація окремими PR.
  - *Уточнення 2026-12-12 (після ADR-028):* растрові шари не є умовою реалізації — Власник погодив векторний скляний листок. Перевірка 5 мов і шрифту 2.0× виконується в кожному PR CR-001 перед злиттям.

- [ ] **CR-001 крок 2 — «Сьогодні» (PR #100).** Репліка Лії, картки перевірки ґрунту, «План Лії». Після QA: правильний номер кроку при довільному порядку, кнопки в стовпчик при великому шрифті. Далі — перевірка Власником на телефоні.
- [ ] **Борг тестів:** Compose-тести на `lia_today_note` і `DueSoilCard` (CI не запускає androidTest; додати разом із перевіркою на емуляторі).
- [ ] **CR-001 — анімації та реакції Лії в чатах (`feat/lia-chat-motion`).** Після QA — перевірка Власником на телефоні. Залишок кроку 3 («Мої рослини»): позначка плану на фото, поріг кнопок «Сьогодні» для 360–380 dp, перенос довгих слів (ru) у репліці.

### 2026-12-13 — Лія: прибрати неправдиві записи від кнопок (append-only)
- [ ] `fix/lia-honest-actions`: незалежна QA → зелений CI → перевірка на телефоні → злиття. Узгодити з PR #101 (спільні файли `ui/lia`).

### 2026-12-13 — Flowers 1.0.22 (26): Лія в чатах ×2 + чесні кнопки
- [ ] Власник: завантажити `Flowers-1.0.22-26.aab` у Internal testing і перевірити на телефоні.
- [ ] Незалежна QA зміни розміру іншою моделлю, зелений CI, потім злиття PR #103.

### 2026-12-13 — PR #103: перевірено
- [x] Власник перевірив 1.0.22 (26); незалежна QA `QA Verified`. Злиття в `release/flowers-1.0.20` після зеленого CI.
- [ ] Перевірити Лію на 320 dp зі шрифтом 1.6–2.0 і клавіатурою (неблокувальне зауваження QA).

### 2026-12-13 — Character Bible 2.0
- [x] Етап 1: аудит. [x] Етап 2: портрет і 15 ситуацій, погоджено.
- [ ] Етап 3: п’ять еталонних діалогів на погодження Власника.
- [ ] Етапи 4–6: пам’ять і проактивність, повна біблія, технічний план.

### 2026-12-13 — Character Bible 2.0, етап 3
- [x] Еталонні діалоги та щоденник моментів погоджені.
- [ ] Етап 4: пам’ять і проактивність.

### 2026-12-13 — Character Bible 2.0, етап 4
- [x] Пам’ять, проактивність і персоналізація погоджені (`ADR-031`).
- [ ] Етап 5: повна біблія (щонайменше 25 сценаріїв, матриці, критерії тестів, оновлення `LIA_PERSONA.md`).
- [ ] Етап 6: технічний план реалізації.

### 2026-12-13 — Character Bible 2.0, етап 5
- [x] Повна біблія погоджена (`ADR-032`), `LIA_PERSONA.md` доповнено.
- [ ] Звірити ботанічні твердження сценаріїв із джерелами перед тим, як робити їх тестовими еталонами.
- [ ] Етап 6: технічний план реалізації.

### 2026-12-13 — Лія 2.0, реалізація
- [x] Етап 6 погоджено (`ADR-033`).
- [ ] Перенести `release/flowers-1.0.20` у `main`.
- [ ] R1: голос і пам’ять розмови (PR, QA, перевірка на телефоні).
- [ ] R2–R6 за `LIA_2_0_STAGE6_PLAN.md`.

### 2026-12-13 — Лія 2.0, R1 «голос і пам’ять розмови»
- [ ] `feat/lia-r1-voice`: QA → CI → тестова збірка → перевірка Власником на телефоні → злиття.
- [ ] Живий прогін (бюджет 5 PLN): потрібна збірка, яку приймає App Check.

### 2026-12-13 — ніч: R1 і тестова збірка
- [x] `release/flowers-1.0.20` перенесено в `main` (PR #109).
- [x] R1: незалежна QA (Opus) `QA Verified` на `71d0394`; тестова збірка 1.0.23 (27).
- [ ] Власник: завантажити `Flowers-1.0.23-27.aab` в Internal testing і перевірити Лію на телефоні; лише потім злиття PR #110.
- [ ] Живий прогін 25 сценаріїв не виконано: App Check відхиляє debug-збірку. Потрібен зареєстрований Власником debug-токен або телефон.

- [x] Живий прогін R1 на телефоні (2026-12-14): FAIL.
- [ ] R1: вигадані дії, ризикована порада, вигадані деталі, повторне вітання, переказ, рід, шаблон про хлорку.

- [x] R1: виправлення після прогону, QA Verified, AAB 1.0.24 (28).
- [ ] Власник: завантажити AAB 1.0.24 (28) в Internal testing; потім повторний прогін на телефоні.

- [ ] Власник: завантажити AAB 1.0.25 (29), перевірити Лію; після цього злиття PR #110.

- [ ] Власник: рішення про злиття PR #110 і перевірка AAB 1.0.26 (30).

- [x] PR #110 (R1) злито за рішенням Власника (2026-12-14).
- [ ] Власник: перевірити 1.0.26 (30) на телефоні.

- [x] Звірити ботанічні твердження сценаріїв біблії з джерелами (PR #112).
- [ ] Власник: перевірити 1.0.27 (31) на телефоні (резервна копія та відновлення з планом Лії), тоді злиття.
- [ ] Власник: рішення щодо макетів CR-002 (PR #113); після погодження — R2.
- [ ] Власник: прийняти чи відхилити правки реплік S10 і S12 (`LIA_2_0_BOTANY_CHECK.md`).
- [ ] R3, частина 2: підсумок завершеного плану в пам'яті Лії (після R2).

- [x] Власник перевірив 1.0.27 (31) на телефоні; PR #115 (разом із #111, #114) злито (2026-12-14).

- [x] R2, дані й логіка без інтерфейсу (PR #117, QA Verified, не злито).
- [ ] R2, інтерфейс: кнопки, запис в історії, прохання `memoryProposal` у промті, відмова, загальний чат, тексти приватності — після рішення щодо CR-002.

- [x] Власник погодив CR-002 (ADR-034, 2026-12-15).
- [x] R2, інтерфейс у чаті рослини та в історії (PR #119 у складі 1.0.28, перевірено Власником).
- [ ] R2, залишки: пропозиції в загальному чаті, пам'ять про відмову, повідомлення про помилку збереження, примітка при очищенні чату.
- [ ] До публічного випуску: звірити політику приватності й Data Safety щодо моментів.

- [x] Лія 1.0.43 (47): пам'ять, поле «Вид», виправлення картки з чату, згортання плану, досьє рослини, перемикач моделі; PR #131 злито (2026-12-20).
- [ ] До релізу в Play: політика приватності й Data Safety (досьє, чати), сховати перемикач моделі.
- [ ] Досьє: старе значення маскується лише за числом і одиницею (без назви виміру); досьє не входить в автокопію Android.

- [x] R3, частина 2: підсумок завершеного плану в журналі рослини й у пам'яті Лії; PR #134 злито, перевірено Власником (2026-12-20).
- [ ] R4: повернення до тем (банер і сповіщення з деталлю). Наступний за `ADR-033`; не почато.

- [x] R4: повернення до тем (банер, згода на нагадування, назва рослини в сповіщенні кроку); PR #136 злито, перевірено Власником (2026-12-21).
- [ ] R4, залишки: тестів для worker сповіщення немає; відмови зберігаються лише на телефоні й не входять у копію.
- [ ] R5: персоналізація («коротше», «без жартів», «не нагадуй»). Наступний за `ADR-033`.

- [x] R5: персоналізація за проханням (коротше, без жартів, не нагадуй); PR #138 злито, перевірено Власником (2026-12-23).
- [ ] R5, залишки: розпізнавання лише за ключовими фразами (вільні формулювання пропускає); «не нагадуй» діє на рослину, а не на одну тему.
- [ ] R6: факти для емоцій і кроки плану. Наступний за `ADR-033`; не почато.

- [x] R6, частина 2: пояснення кроку плану; PR #141 злито, перевірено Власником (2026-12-23).
- [ ] R6, частина 1: емоція й упевненість з повідомленням, міграція бази 6 → 7. Чекає рішення Власника.
- [ ] Безпека: фільтр не ловить дозування в описах і поясненнях кроків плану. Чекає рішення Власника.

- [x] Лія без доз у планах: PR #142 злито (1.0.50 (54), ADR-040).
- [ ] Чат без доз і часток доз: правило та перевірка тексту чату (чекає рішення Власника).
- [ ] Зимове підживлення в кроках плану: лише якщо рослина росте.

- [ ] Комерція, етап 1 (собівартість): `docs/monetization/STAGE1_UNIT_COST.md`; QA версії без CSV PASS; CSV отримано, версія з вимірами — див. SESSION_LOG. Етапи 2–5 не почато.
- [ ] Комерція, для розробника: у CSV писати визначення виду та ШІ-картку, розрізняти фото в чаті й діагностику, два чати й другу генерацію; оновити ціну 3.8 Flash (лише з погодженням Власника).
- [x] Комерція: CSV витрат від Власника отримано й внесено (2026-12-25).
- [x] Комерція, етап 1 (собівартість) закрито 2026-12-25; етап 2 (ринок) чекає рішення Власника.
- [ ] Комерція, етап 2 (ринок): `docs/monetization/STAGE2_MARKET.md`; чекає перегляду Власником.
- [ ] Комерція, етап 3 (модель): `docs/monetization/STAGE3_BUSINESS_MODEL.md`; чекає рішень Власника (OWNER_INBOX COMMERCE-4).
- [ ] Комерція, етап 4 (економіка): `docs/monetization/STAGE4_ECONOMICS.md`; чекає рішення Власника.
- [ ] Комерція, етап 4Б (токени й реклама): пораховано, чекає рішення Власника.
- [ ] Комерція, етап 5 (вихід на ринок): `docs/monetization/STAGE5_LAUNCH.md`; чекає рішень Власника. Терміново: статус продавця до 2027-02-01.


### 2026-12-25 — Міжнародний запуск: аудит і чернетка плану (append-only)
- **Гілка:** `docs/international-launch-plan` від `main` `2f20c69`. Лише документи; код, консолі й витрати не змінювались.
- **Зроблено:** `docs/release/INTERNATIONAL_LAUNCH_PLAN.md`; `TASK-058`, `TASK-059`, `TASK-060` (чекають погодження); `OWNER_INBOX` LAUNCH-1…8.
- **Головні блокери хвилі 1:** український вміст в інших мовах; захисні тексти лише українською; якість Лії не доведена; спільний ліміт 40 zł; 🔴 статус торговця в Play до 2027-02-01.
- **Перевірки:** читання коду й документів, офіційні сторінки станом на 2026-12-25 (частина не відкрилася — позначено `UNKNOWN`). Тести не запускались: код не змінювався. `AI_ROADMAP.md` і плани релізів 1.0/1.1 переглянуті лише за розділами, не повністю.
- **Стан:** WAIT OWNER; незалежна QA плану — див. PR.
- **Наступний крок:** Власник погоджує план і хвилю 1 (LAUNCH-1).

### 2026-12-25 — Міжнародний запуск: незалежна QA (append-only)
- QA іншою моделлю (opus): **FAIL** — пропущений блокер мови за замовчуванням, неповні B1 і TASK-059, завищений B2. Виправлено; додано TASK-061. Повторна QA ще не проведена.

### 2026-12-25 — Міжнародний запуск: повторна QA (append-only)
- Повторна QA (opus) на `020eadf`: **PASS**, без блокерів; чотири неблокувальні зауваження виправлено наступним комітом (без третьої перевірки). Тести не запускались: код не змінювався.
- **Наступний крок:** Власник погоджує план і хвилю 1 (LAUNCH-1). PR #149 не злитий.

### 2026-12-25 — Статус торговця (append-only)
- За знімком Власника статус у Play Console вже «Продавець»; LAUNCH-2 тепер лише про публічність адреси. План і OWNER_INBOX оновлено.

### 2026-12-25 — Публічна адреса в Play: перевірка довідки (append-only)
- Результат записано в OWNER_INBOX (LAUNCH-2). Консолі не змінювались.

### 2026-12-25 — Лист бухгалтерові пропущено (append-only)
- Рішення Власника: крок пропустити. LAUNCH-2 відкритий; план і PR #149 чекають погодження.

### 2026-12-25 — План переписано під шість мов (append-only)
- За рішенням Власника: `uk`, `en`, `de`, `es`, `ru`, `pl` у першій хвилі. Лише документи. Наступний крок: погодження плану й країн.

### 2026-12-25 — QA плану під шість мов (append-only)
- QA іншою моделлю на `e22d287`: **FAIL** (рядки таблиці лишились від плану з двома мовами, циклічна залежність). Виправлено; повторна перевірка замовлена.

### 2026-12-25 — QA плану, третій прохід (append-only)
- На `8b4f09a` **FAIL**: цикл L07↔L16 і країни не відкривались по одній. Виправлено двома правками; перевірка замовлена.

### 2026-12-25 — QA плану під шість мов: PASS (append-only)
- QA іншою моделлю на `cae5558`: **PASS**. Необовʼязкову пораду (L22 окремо для кожної країни) внесено після PASS без повторної перевірки. Тести не запускались: лише документи. PR #149 не злитий; чекає погодження Власника.

### 2026-12-25 — План погоджено, старт TASK-061 (append-only)
- Власник погодив план і хвилю 1. TASK-061: IN PROGRESS (`fix/default-language-english`).

### 2026-12-25 — TASK-061 реалізовано (append-only)
- `testDebugUnitTest` 601/0, lint і release bundle PASS, тест мови на API 28 PASS. Далі: QA, CI, перевірка Власника на телефоні. Не зливати раніше.

### 2026-12-25 — TASK-061: QA FAIL і виправлення (append-only)
- QA іншою моделлю: **FAIL** — для списку мов (польська, українська) інтерфейс був англійським, а Лія відповідала українською. Виправлено `localeFilters` (лише 5 мов застосунку); додано тест, PASS на API 28. PR #149 злитий; повторна QA замовлена.

### 2026-12-25 — TASK-061: повторна QA PASS (append-only)
- QA іншою моделлю на `f13dbc9`: **PASS**; CI зелений. Лишається перевірка Власника на телефоні (зокрема зміна мови в налаштуваннях; Android 13+ ще не перевірено). PR #152 не злитий.

### 2026-12-25 — TASK-061 перевірено Власником (append-only)
- Власник на S24 Ultra, тестова збірка 1.0.53 (57) з внутрішнього тестування (гілка PR #146 + TASK-061, локальна, не в Git): польська+англійська — інтерфейс і Лія англійською; вибір мови в застосунку — «працює як треба». Версії коду 57 уже використано в Play: наступна збірка — від 58.
- PR #152 зливається. PR #146 після цього має перенести свої рядки: `values` → `values-uk`, `values-en` → `values`. Наступне: TASK-058.

### 2026-12-25 — TASK-058 реалізовано (append-only)
- Гілка `fix/safety-guard-languages`; тести, lint, bundle PASS. Далі: QA, CI, перевірка Власника.

### 2026-12-25 — TASK-058: QA FAIL і виправлення (append-only)
- QA іншою моделлю: **FAIL** (небезпечні поради de/es проходили, деякі звичайні блокувались). Виправлено, приклади додано в тести; тести, lint, bundle PASS. Повторна QA замовлена.

### 2026-12-25 — TASK-058: QA PASS (append-only)
- QA іншою моделлю на `10fd71d`: **PASS** (третій прохід). Неблокувальне: «Verwende keine Bleiche.» блокується. Носій de/es не перевіряв. PR #153 чекає рішення Власника; запасні тексти на телефоні навмисно викликати не можна.

### 2026-12-25 — TASK-058 зливається за рішенням Власника (append-only)
- Без перевірки на телефоні (див. DECISIONS). Далі: TASK-059.

### 2026-12-25 — Комерція: Власник обрав модель «А» (append-only)
- Безкоштовна норма + підписка, без реклами. Код, ціни й консолі не змінювались. Далі: порядок запуску (`STAGE3_BUSINESS_MODEL.md` §5) — рішення Власника.

### 2026-12-25 — Комерція: QA запису рішення FAIL, виправлено (append-only)
- Додано примітки в `STAGE5_LAUNCH.md`: рекламна частина не чинна; COMMERCE-7 більше не терміновий. Повторна перевірка замовлена.

### 2026-12-25 — Комерція: повторна QA PASS (append-only)
- Інша модель (opus) на `92284fe`: PASS. Далі: злиття PR #151 після зеленого CI.

### 2026-12-25 — Комерція: лічильник відповідей до випуску (append-only)
- Власник: «Так, до випуску». Описано `TASK-062` (не розпочато; код і консолі не змінювались).

### 2026-12-25 — TASK-062: QA FAIL, виправлено (append-only)
- Уточнено «порятунок» і закриття прямого доступу до моделі. Повторна перевірка замовлена.

### 2026-12-25 — TASK-062: повторна QA PASS (append-only)
- PASS на `3fdd40b`; додано обмеження повторів на стороні сервера (після перевірки). PR #151 зливається після зеленого CI.

### 2026-12-25 — TASK-059 реалізовано (append-only)
- Гілка `feat/localized-bundled-content`; тести, lint, bundle PASS. Далі: QA, CI, тестова збірка для телефона (versionCode від 58).

### 2026-12-25 — TASK-059: QA FAIL і виправлення (append-only)
- QA іншою моделлю: **FAIL** (частина помилок лишалась українською; англійська народна назва крассули плутала з нетоксичною рослиною). Виправлено; тести, lint, bundle PASS. Попередній запис «помилки копій уже локалізуються» був хибним — виправлено в коді тепер. Повторна QA замовлена.

### 2026-12-25 — TASK-059: QA PASS (append-only)
- QA іншою моделлю на `0c18be5`: **PASS** (читанням коду). Чекає тестової збірки 1.0.54 (58) і перевірки Власника. Не зливати раніше.

### 2026-12-25 — TASK-059 перевірено Власником (append-only)
- Тестова збірка 1.0.54 (58) з внутрішнього тестування: «усе добре». PR #154 зливається. versionCode 58 використано: наступна збірка — від 59.
- Три перші завдання плану виконані (061, 058, 059). Наступне за планом: TASK-060 (чекає PR #146 і LAUNCH-7).

### 2026-12-25 — Комерція: 30 відповідей на час тестування (append-only)
- Рішення Власника; `TASK-062` оновлено. Норму для випуску визначити після тестування (пропозиція агента: сказати тестерам, що число тимчасове).

### 2026-12-25 — TASK-062 (append-only)
- TASK-062: PLAN READY (`docs/tasks/TASK-062-technical-plan.md`); реалізація не починалась.

### 2026-12-25 — TASK-062, етап 1 (append-only)
- TASK-062: IN PROGRESS. Етап 1 — PR на перевірці CI; етапи 2–8 не починались.

### 2026-12-25 — TASK-062, етап 2 (append-only)
- TASK-062: IN PROGRESS. Етапи 1–2 — PR; етапи 3–8 не починались.

### 2026-12-25 — Лія: відповіді про отруєння (append-only)
- Причина: на «дитина пожувала листок дифенбахії» фільтр замінив відповідь моделі на пораду про ґрунт. Додано `LiaPoisoning` (текст про лікаря чи ветеринара, коли відповідь замінено або в ній їх немає), заготовки згадують лікаря, про безпеку Лія відповідає докладно. PR #156, 1.0.55 (59).
- QA іншою моделлю: PASS на `b5ffdd88` (після трьох FAIL і виправлень).
- Власник перевірив на телефоні запитання 3–5 і дозволив злиття. Відповіді написала модель: запасний текст про отруєння на телефоні не спрацьовував, перевірений лише тестами. Оцінки — `docs/product/LIA_BOTANY_TEST_20.md`.
- Відомі обмеження: розпізнавання за словами неповне; «Я хочу отруїти слимаків» дає зайву тривогу; при помилці мережі тексту про лікаря немає.
- Тестова збірка для телефона містила також PR #144 (ще не в `main`). versionCode 59 використано: наступна збірка — від 60.
- Далі: запитання 6–20, потім картки рослин для Лії.

### 2026-12-25 — Плани відновлення видаляються з рослиною (append-only)

### 2026-12-25 — Тексти приватності в застосунку (append-only)
- IN REVIEW: чекає QA і перевірки Власника на телефоні.

### 2026-12-25 — Політика приватності за чинним кодом (append-only)
- IN REVIEW: PR з гілки `docs/privacy-current-code`; далі QA іншою моделлю, потім рішення Власника про публікацію.
### 2026-12-26 — Вікно скарги (append-only)
- IN REVIEW: чекає QA і перевірки Власника на телефоні.

### 2026-12-26 — Вікно скарги (append-only)
- DONE: QA PASS, перевірено Власником, PR #168.

### 2026-12-25 — Лія: відповіді про шкідників (append-only)
- PR #164 злитий: коли фільтр хімії відхиляє відповідь, Лія один раз перепитує модель; «інсектицидне мило» дозволене; розмітка прибирається. versionCode 61 / 1.0.57; наступна збірка — від 62.
- Власник перевірив на телефоні три запитання про шкідників і дозволив злиття. Ботанічний тест: 31 із 40, небезпечних порад немає (`docs/product/LIA_BOTANY_TEST_20.md`).
- QA іншою моделлю: PASS на `15c12fd5`. Спробу прибрати зайву тривогу на боротьбу зі шкідниками відкинуто (ховала справжні отруєння).
- Відомі вади: зайве нагадування про отруєння в кінці відповідей про шкідників; неповні відповіді (саговник, заміокулькас, кліщ); категоричність про пілею; уточнення після повтору може не отримати тексту про лікаря; очікування до 45 с довше.
- Тестова збірка для телефона містить також PR #144 (ще не в `main`).
- Далі: картки рослин для Лії та правка її інструкції, потім ті самі 20 запитань.

### 2026-12-26 — Лія спирається на картки рослин (append-only)
- PR #166 злитий: Лія отримує картки названих рослин із `assets/catalog` (не більше двох); про отруєння нагадує лише в темі. versionCode 62 / 1.0.58; PR #144 має 63 — наступна збірка від 64.
- QA іншою моделлю: PASS після одного FAIL (звичайні слова сприймалися як назви). Власник перевірив чотири запитання на телефоні й дозволив злиття. Бал 31 із 40, небезпечних порад немає; 16 запитань із картками не повторювали.
- Відомі вади: пілея «абсолютно безпечна» (додати в довідку застереження для нетоксичних); «м’яте листя» дає картку м’яти; після згадки однієї рослини запитання про рослину без картки підставить попередню; німецькі та іспанські назви збігаються гірше. Картки Власник вибірково не переглядав.
- Тестова збірка для телефона містить також PR #144 (ще не в `main`).

### 2026-12-26 — пілея: без обіцянок повної безпеки (append-only)
- PR #167 злитий: картка нетоксичної рослини забороняє казати «абсолютно безпечна» й радить не давати тваринам її гризти. versionCode 64 / 1.0.60; наступна збірка — від 65.
- QA іншою моделлю: PASS; обидві перевірки GitHub зелені; Власник перевірив відповідь на телефоні й дозволив злиття. Ботанічний тест: 32 із 40, небезпечних порад немає.

### 2026-12-26 — повніші відповіді Лії (append-only)
- PR #169 злитий: на запитання про проблему рослини Лія називає всі ймовірні причини, перевірку й дії; незнайому назву не вгадує. versionCode 67 / 1.0.63 у `main`; тестова збірка на телефоні 68 / 1.0.64 (містить також PR #144, ще не злитий) — наступна збірка від 69.
- QA іншою моделлю: PASS; перевірки GitHub зелені; Власник перевірив на телефоні й дозволив злиття. Ботанічний тест: 38 із 40, небезпечних порад немає.
- Під час перевірки знайдено й виправлено регресію (декабрист вважався невідомим, бо його немає в рослинах людини).
- Відомі вади: саговника немає в картках (Власник відклав); гниль коренів — без субстрату й дренажу, обрізання лише після фото, а в загальному чаті фото немає; інколи звертання на «ви».

### 2026-12-26 — фото в загальному чаті Лії (append-only)
- PR #170 злитий: кнопка камери в загальному чаті; фото без EXIF/GPS надсилається лише з цим запитанням і не зберігається, в історії позначка «📷». versionCode 70 / 1.0.66; наступна збірка — від 71.
- PR #171 злитий за згодою Власника: політика приватності (uk, en) згадує фото в загальному чаті.
- QA іншою моделлю: FAIL → виправлено → PASS; Власник перевірив на телефоні. Мініатюру фото в історії Власник не захотів.
- Правило «корені різати лише після фото» не змінювалось. Вихідний файл камери може лишитися в кеші, якщо Android закриє застосунок під час вибору.
- Тестова збірка для телефона містить також PR #144 (ще не злитий).
### 2026-12-26 — Перевірка відкритих PR приватності (append-only)
- Незалежна QA (claude-opus): тексти PR #160 — PASS; доповнено перелік умов злиття й рядок Data Safety. PR #160 не зливається до випуску з сервером.
- PR #124: бракувало лише згадки про список відхилених пропозицій Лії; гілку оновлено. Злиття публікує політику — чекає згоди Власника.

## Після аудиту 2026-12-26
- [ ] Власник перевіряє `Lianta-1.0.68-72.aab` на телефоні → злити #144, #173, #174.
- [ ] Згода Власника → злити #172.
- [ ] Перебудувати #146 (Lianta) після #144; оновити #159.
- [ ] CI: додати lint і тести на емуляторі; androidTest для міграції 6→7 та відновлення копії v6.
- [ ] Дрібні зауваження QA: нагадування при зміні поясу (пропуск або повтор), Android ≤11 не переносить пам'ять Лії, «because of your overwatering» валідатор більше не ловить, поодинокі хибні спрацювання валідатора («помруть старі листки»).
- [ ] Переписати `STORE_LISTING.md` під поточний застосунок.

## Виконано 2026-12-26
- [x] Власник перевірив 1.0.68 (72); злито #144, #173, #174.

## Виконано 2026-12-26
- [x] #172: внутрішні звіти прибрано з сайту, політику уточнено (згода Власника).

## Виконано 2026-12-26
- [x] AUDIT п.4: захист гілки main.

## Виконано 2026-12-26
- [x] AUDIT п.2: пароль резервної копії за замовчуванням (#179).
- [ ] Прибирати порожній файл копії, якщо вибір пароля втрачено; тести 7/8 символів і зняття галочки.

## Виконано 2026-12-26
- [x] CI: lint і тести на емуляторі, тести міграції 6→7, копії v6 і пароля (#181).
- [ ] Зробити «Device tests (emulator)» обов'язковою після кількох стабільних прогонів.

## 2026-12-28
- [ ] CR-005: налаштування Лії на її вкладці (PR відкрито; QA, CI, перевірка Власника).

### 2026-12-25 — бренд Lianta, тестова збірка 1.0.52 (56) (append-only)
- **Рішення Власника:** назва **Lianta**; іконка — фіолетовий «Завиток» із квіткою та зірочками ШІ (B), підпис про Лію поруч із назвою (A); «став на телефон».
- **Зроблено (`feat/lianta-brand`, поверх `feat/lia-r6-emotion` / PR #144):** `app_name` і видимі згадки Flowers → Lianta (5 мов і 3 повідомлення копії), adaptive icon з монохромом. `applicationId` і формат копій без змін. Підпис (A) в інтерфейс ще не додано.
- **Перевірки:** 606/606 JVM, `lintDebug`, `bundleRelease` (`jar verified`); release APK на емуляторі API 28: іконка й назва в списку застосунків. На телефоні не перевірено; інструментальні тести не запускались; незалежної QA ще не було.
- **AAB:** `gradle/Lianta-1.0.52-56.aab`, SHA-256 `cade47541946c9b59036b77ac164e790131d72828354e003bef8cf269ceb4578`, не опубліковано.
- **Відкрито:** реєстри торгових марок; тексти приватності, Data Safety й картка магазину ще з назвою Flowers.
- **Наступний крок:** Власник завантажує AAB у Internal testing і перевіряє на телефоні.

## 2026-12-25 — Lianta: злиття з базою (PR #146)
- У гілку влито `feat/lia-r6-emotion` (1.0.56 (60), разом з main): англійська тепер мова за замовчуванням, `values-en` видалено, українська у `values-uk`. Назву Lianta перенесено в нові файли.
- Версія збірки Lianta: **1.0.57 (61)**. Попередній файл `Lianta-1.0.52-56.aab` застарів — не завантажувати.

## 2026-12-28
- [ ] PR #186: назва й значок Lianta в main, 1.0.75 (79). Перевірка Власника, потім злиття й закриття #146.

## 2026-12-28 — 1.0.76: QA та перевірка на телефоні
- [ ] Незалежна QA й зелений CI.
- [ ] Власник: назва та значок Lianta, немає кнопки експорту, застосунок відкривається.
- [ ] Пропозицію оновлення перевірити на наступній версії після 1.0.76.

## 2026-12-28 — TASK-062: гаманець монет
- [ ] QA і злиття PR лічильника монет.
- [ ] Далі: перевірка покупок Google Play, AdMob SSV, безкоштовні відповіді про отруєння, шлюз у застосунку.

## 2026-12-28 — TASK-062: перед розгортанням
- [ ] Журнал операцій з монетами (списання, нарахування, повернення) без тексту розмов.
- [ ] Видалення гаманця й підписки на прохання людини та тексти приватності (зберігаються без строку).
- [ ] TTL-політики для actions, adRewards, stats.
- [ ] При зміні плану переносити й резерви запитів, що виконуються (зараз такі відповіді безкоштовні).

## 2026-12-28 — TASK-062: відкриті пункти
- [ ] Ліміт карток Premium рахувати на підписці.
- [ ] Пробний період (якщо буде) зараз дав би повні 400 монет; premiumMonthAttemptLimit ставити вище ≈800.
- [ ] Обмеження частоти перевірок покупки.
- [ ] Нестабільні тести емулятора: PlantChatComposeTest.test29, BackupAndSafeModeComposeTest.restoreBackup_refreshes….

## 2026-12-29 — TASK-062: перед увімкненням LIA_SERVER
- [ ] Текст «монети закінчилися» з датою (зараз загальне «ШІ тимчасово недоступний») — разом з екраном монет після Design Gate.
- [ ] actionId новий на кожне надсилання: якщо відповідь загубилась у мережі, повтор коштує другу монету.
- [ ] Політика приватності та Data Safety: анонімний вхід (ADR, етап 4).

## 2026-12-29 — TASK-062: з перевірки PR 192, перед увімкненням LIA_SERVER
- [ ] Приватність: анонімний вхід, токен instance ID, скарги з токеном входу (`FIREBASE_DISCLOSURE_CHECK.md`).
- [ ] Перевірити анонімний вхід наживо (firebase-auth 24.0.1 з firebase-common 23.0.0 ще не запускався).
- [ ] Обмежити довжину назви для картки (сервер приймає ≤ 100 знаків); код сервера в діагностичних журналах.
- [ ] Нестабільний тест `D66DiagnosisAndChatComposeTest.diagnosisOfflineErrorShowsS15Banner…`.

## 2026-12-28 — нестабільні тести на емуляторі (PR #191, claude-sonnet-5-6)
- Причина: тести перевіряли результат раніше, ніж Room і ViewModel його віддавали (`waitForIdle()` їх не чекає); у тесті відновлення копії стан ще й записувався з потоку Room, і список інколи не перемальовувався (`state=1`, порожній LazyColumn).
- Змінено лише `PlantChatComposeTest` (test29–32, без виклику справжнього ШІ) та `BackupAndSafeModeComposeTest`; код застосунку той самий.
- Перевірки: 40 із 40 прогонів двох класів (48 тестів) на емуляторі API 28; CI PR #191 зелений (API 34).
- Не з'ясовано: один проміжний діагностичний прогін (до останнього виправлення) не дав підсумку.
- Далі: незалежна QA іншою моделлю, потім дозвіл Власника на злиття.

## 2026-12-29 — нестабільний тест офлайн-діагностики
- [ ] Виправлення гонки в `D66DiagnosisAndChatComposeTest`: QA, CI, дозвіл Власника на злиття.

## 2026-12-29 — CR-006 «Гібрид»
- [x] План навігації, CR-006 і сценарії (PROPOSED, без QA).
- [ ] Незалежна перевірка CR-006 і сценаріїв.
- [ ] Рішення Власника щодо CR-006; потім скелет і тест із людьми.
- [ ] До продажу пакета: перевірити збереження куплених монет після перевстановлення.
- [ ] Сервер (після окремого дозволу): пакет 30 запитів, повернення, запит залишку, реклама, безкоштовне отруєння, бюджет для куплених монет.

## 2026-12-29 — CR-006
- [x] Погоджено Власником.
- [ ] Клікабельний скелет 20 екранів і тест із людьми.

- [ ] CR-006 дизайн: темна тема, 320 dp і великий шрифт, інші мови → Design Freeze → CODE APPROVED.
- [ ] Перед використанням згенерованих зображень у застосунку перевірити права (умови SONA й постачальника моделі).
- [ ] Оновити README/SCENARIOS CR-006 під нове знайомство.

- [x] CR-006 прототип: три зауваження щодо отруєння виправлено.
- [ ] Перед кодом: надійне розпізнавання повідомлень про отруєння в чаті (5 мов), перевірка фахівцем.

- [x] CR-006 прототип: 320 px і великий шрифт (браузер).
- [-] Темна тема CR-006: не потрібна (OWNER-2026-12-29-LIGHT-ONLY).
- [ ] Інші мови в прототипі/застосунку → Design Freeze → CODE APPROVED.

- [ ] CR-006 прототип: з великим шрифтом підказка знайомства може закривати те, на що показує (320 px, ×2, крок 4).

- [x] CR-006 Design Freeze (2026-12-29).
- [x] SCENARIOS доповнено новим знайомством.
- [ ] CODE APPROVED → план малими PR (монети й сервер останніми).

- [ ] CR-006: намалювати відсутні в прототипі стани (DESIGN_FREEZE.md, «Межі») і погодити з Власником.

- [x] CR-006: відсутні стани намальовано.
- [ ] Власник погоджує нові стани та зміни на затверджених екранах → новий Design Freeze.

- [x] CR-006: нові стани погоджено, Фіксація 2.

- [x] Закрито: пункт «Власник погоджує нові стани…» вище (Фіксація 2).
- [ ] CR-006: намалювати версію з вимкненими монетами й погодити; потрібна до першої збірки нової навігації.

- [x] CR-006: версію без монет намальовано.
- [ ] Власник погоджує версію без монет (і приховування входу Google в ній).

- [x] CR-006: версію без монет погоджено (Фіксація 3).
- [ ] Нова навігація має зберегти AppUpdatePrompt (перевірка оновлень).

- [x] CR-006 код, частина 1: Сад, профіль, отруєння (за прапорцем).
- [ ] Частина 2: знайомство, кнопка «назад» у розмовах, перевірка на телефоні.
- [ ] Пошук і кімнати в Саду (понад 6 рослин); повернення до теми в картці Лії.
- [ ] Медичний текст отруєння п’ятьма мовами — фахівець і носії до випуску.

- [x] CR-006 код, частина 2: знайомство, «назад», отруєння з рослини й чатів (за прапорцем).
- [ ] N10: кнопка «Сфотографувати для лікаря» та перевірені дані про безпеку рослин.
- [ ] N02: рядок «немає мережі», стан помилки читання, крок плану «2 з 5» і кількість рослин у картці Лії.
- [ ] Підтвердити з Власником запис CODE APPROVED (DECISIONS).

- [!] versionCode 83 (1.0.79) зайнятий тестовою збіркою з новою навігацією (-PnewNav=true): тільки внутрішнє тестування; наступні збірки — 84 або вище.

- 2026-12-30: образ Лії №16 (1.0.80 / 84, лише `-PnewNav=true`) — чекає перевірки Власника на телефоні. Окремо: вигляд макета CR-006; коротка дата на картці рослини; права на згенеровані зображення.

- 2026-12-30: 1.0.80 (84) перевірено Власником. 1.0.81 (85) з виглядом макета чекає перевірки на телефоні.

## 2026-12-30 — Запобіжник отруєння Лії: лікар або ветеринар за контекстом

- Гілка `fix/lia-poison-guard-audience`. Коли ясно, що постраждала людина — текст радить лише лікаря/токсикологію; тварина — лише ветеринара; неясно — обох (`LiaPoisoning.audience`, 5 мов).
- Локально: `testDebugUnitTest` (JDK 21) пройшов. Незалежна QA й перевірка Власником на телефоні ще не виконані; не зливати до них.
- Наступний крок: незалежна QA, потім встановлення на телефон.

## 2026-12-30 — PR 210: QA Verified

- Після двох повернень правило переписане на суворе (звужує лише прості фрази з відомими словами). Незалежна QA (Opus): `QA Verified` на `083d43ab`, 684 тести, 0 помилок.
- Залишок: дівчинка з ім’ям Лілія/Lily, яку вкусила тварина, читається як рослина. Рослини поза списком дають обидва варіанти.
- Наступний крок: перевірка Власником на телефоні; не зливати до неї.

- **2026-12-31, отруєння без порад першої допомоги:** за рішенням Власника «Медичні поради не надаємо» фіксований текст `LiaPoisoning.emergency` (5 мов) лише направляє до лікаря, місцевої екстреної служби чи ветеринара; без номерів. Екран «Отруєння» і промти моделі не змінювались. `testDebugUnitTest` PASS. Чекає незалежну QA та перевірку на телефоні.

- **2026-12-31, рішення Власника: застосунок про догляд за рослинами, а не рятівний.** Порад першої допомоги немає ні у відповідях Лії (правило в `LiaVoice` + прибирання таких речень у `LiaPoisoning.guard`), ні на екрані «Отруєння» (прибрано пункт про блювання). QA `8e011f81` — Verified. `testDebugUnitTest` PASS; нова зміна чекає незалежну QA та перевірку на телефоні.

- **2026-12-31, PR 210 `40d57cb0`: QA Verified** (без порад першої допомоги; 696 тестів, 0 помилок). У збірці 1.0.83 (87) цієї зміни ще немає. Наступний крок: нова тестова збірка й перевірка Власником; не зливати до неї.

- **2026-12-31:** зібрано тестову 1.0.84 (88), `gradle/Lianta-1.0.84-88-newnav.aab` = `4c3d80ef` + `feat/cr-006-look` (`91f6c0c2`), `-PnewNav=true`, підпис як у 1.0.83; `testDebugUnitTest` на поєднанні PASS. Наступний крок: Власник завантажує у внутрішнє тестування й перевіряє.

## 2026-12-31 — нова навігація основна (1.0.85 / 89)

- `NEW_NAV` типово увімкнено; `-PnewNav=false` повертає стару. Перед злиттям: CI, незалежна QA, перевірка Власника на телефоні.

- 2026-12-31: за результатом QA PR 212 у Саду додано пошук і фільтр кімнат (понад 6 рослин, N02); підказка про налаштування Лії більше не згадує вкладку LIA.

## 2026-12-31 — PR 209 злито

- Власник перевірив тестову 1.0.84 (88): «усе працює». Вигляд макета CR-006 у новій навігації (PR 209) злито в main (`87e0db64`), CI зелений. Нова навігація досі вмикається лише з `-PnewNav=true`.
- Наступний крок: вирішити, чи вмикати нову навігацію у типовій збірці.

- **2026-12-31, картки небезпечних рослин (гілка `feat/catalog-toxic-plants`):** партія `b08` (5 карток: `lilium`, `hemerocallis`, `cycas_revoluta`, `solanum_pseudocapsicum`, `nerium_oleander`), `contentVersion` 5, джерела NC State, RHS, Clemson, FDA та ін. (ASPCA не використано). Щоб конвалія, латаття чи «лілія миру» не отримували картку лілії, доповнено `LiaPlantCards`. `testDebugUnitTest`: 699 тестів, 0 помилок. Партії B2–B7 лишаються замороженими (ADR-021): це окремий набір заради безпеки. Наступний крок: незалежна QA іншою моделлю, потім перевірка Власником на телефоні; не зливати до цього.

- **2026-12-31, QA PR 213 (`ee4a2185`, модель перевірки Claude Sonnet 5.6): ЗАУВАЖЕННЯ, не `QA Verified`.** УВАГА: автор PR теж Claude Sonnet 5.6 (рядок Co-Authored-By), тому це не незалежна QA за ADR-017; `QA Verified` має дати інша модель (для безпеки тварин і дітей краще Opus, ADR-017 п. 5). Прапорці безпеки 25/25 (5 карток: 15 рівнів, 5 `toxicParts`, 5 `sourcesDisagree`) підтверджено за URL; 20 пояснень 4 мовами відповідають джерелам; `testDebugUnitTest` (JDK 21): 699 тестів, 0 помилок; CI зелений. Виправити в `LiaPlantCards`: (1) картку Lilium (собаки `LOW`) отримують flame/spider/impala/arum/rain lily, «кала лілія», «калла лилия», «лілія кала», lily turf/pad та ін.; (2) картку Solanum pseudocapsicum отримує будь-який паслін («паслін чорний», «жасминовидний», «солодко-гіркий»). Бажано: «day lilies» веде на Lilium замість Hemerocallis; не знаходяться «Jerusalem cherries», «cycad»; у `safety.evidence.json` для паслону RHS «Pets (dogs)» наведено також для котів і дітей. Наступний крок: автор виправляє, повторна QA пошуку, потім перевірка Власником на телефоні; не зливати.

- **2026-12-31, PR 213, виправлення за QA:** картку лілії більше не отримують flame/spider/impala/arum/rain lily, lily turf/pad, кала й павукова лілія; картка декоративного паслону не чіпляється до інших паслонів; «day lilies», «Jerusalem cherries», «cycad» знаходяться; виправлено свідчення RHS. `testDebugUnitTest` PASS. Наступний крок: повторна QA іншою моделлю (Opus), потім перевірка Власником на телефоні; не зливати.

- **2026-12-31, повторна QA PR 213 (`c56bc839`, модель перевірки Claude Opus 5.6, інша за авторську Sonnet 5.6): ЗАУВАЖЕННЯ, ще не `QA Verified`.** Дані карток прийнято: прапорці безпеки 25/25 і 20 пояснень звірено з текстом сторінок джерел, відкритих у першій перевірці; свідчення RHS виправлено. `testDebugUnitTest` (JDK 21): 699 тестів, 0 помилок; CI зелений. Попередні приклади виправлено. Лишилось у `LiaPlantCards` (картка Lilium каже «собаки `LOW`»): (1) її отримує «лілія глоріоза» / «глоріоза лілія» / «лилия глориоза», хоча FDA називає глоріозу дуже небезпечною для собак; (2) її отримує «leopard lilies» (дифенбахія, `SEVERE`), також «flamingo lilies»: множина -y → -ies не зіставляється; (3) кала у відмінках: «лілію калу», «лилию каллу», «лілії кали». Бажано: «How often should I water lilies?» та «лілії, кала і кіт» лишаються без картки. Наступний крок: автор виправляє ці три місця з тестами, коротка повторна QA пошуку, потім перевірка Власником на телефоні; не зливати.

- **2026-12-31, PR 213, виправлення пошуку за повторною QA (автор Claude Opus 5.6, за дорученням Власника):** картку Lilium більше не отримують глоріоза, «лілія імпала» і кала у відмінках; англійська множина -y → -ies зіставляється («leopard lilies» → дифенбахія, «flamingo lilies» → антуріум, «peace lilies» → спатифілум); кома розділяє рослини («лілії, кала і кіт»); «How often should I water lilies?» знаходить лілію. Дані карток не змінено. `testDebugUnitTest` (JDK 21): 699 тестів, 0 помилок. Наступний крок: коротка QA цього коміту іншою моделлю, ніж Opus 5.6, потім перевірка Власником на телефоні; не зливати.

- **2026-12-31, QA коміту `9a4e6ef4` PR 213 (модель перевірки Claude Sonnet 5.6, інша за авторську Opus 5.6): ЗАУВАЖЕННЯ, ще не `QA Verified`.** Три пункти попередньої QA виправлено («лілія глоріоза», «лілія імпала», «leopard/flamingo lilies», відмінки кали). `testDebugUnitTest` (JDK 21): 699 тестів, 0 помилок. Обов'язково: (1) регресія: «кал» і «калу» в списку форм кали збігаються зі словом «кал», тож «У кота після лілії кал зелений», «После лилии кал жидкий», «Кіт з'їв лілію. Калу в нього не було два дні» лишаються без картки лілії (прибрати «кал» і вважати крапку, «!», «?», новий рядок межею, як кому); (2) існувало й раніше: «лілія слави» / «лилия славы» (глоріоза) досі отримує картку Lilium із «собаки `LOW`». Бажано: «Should water lilies be in full sun?» тепер отримує картку Lilium (прибрати «should» зі списку поливу); «У мене кала. Лілії небезпечні для кота?» без картки; «Gloriosa superba lily» отримує картку Lilium. CI для `9a4e6ef4` не запускався: PR конфліктує з `main` (після PR 214) у трьох журналах governance. Наступний крок: автор виправляє (1) і (2) з тестами та об'єднує з `main`, коротка повторна QA, потім перевірка Власником на телефоні; не зливати.

### Claude для чату Лії, етап 2 (31.12) — чекає на незалежну QA
- Перед увімкненням: `config/quota.chatModel` = `{model: "claude-haiku-5-5", inputMicroUsdPerMTok: 100000, outputMicroUsdPerMTok: 500000, costMarkupPercent: 136}` (ціни звірити на сторінці Google); увімкнути модель у Model Garden і роль `roles/aiplatform.user` службовому акаунту функції (лише з дозволу Власника).
- У застосунку перевести `LiaVoice.RULES` і готові тексти на «ви», прибрати з `LiaPlantCards.HEADER` «зі своїх знань» щодо небезпеки, додавати картку за видом рослини із саду.
- Не зроблено: автоматичне повернення на Gemini при збої Claude (є лише ручний перемикач).

- **2026-12-31, «ви» в застосунку:** код і тести готові (`feat/lia-formal-address`). Далі: незалежна QA → перевірка Власником тестової збірки 1.0.87 → злиття.
- 2026-12-31, PR 213 (Claude Sonnet 5.6): злито main; виправлено знахідки QA щодо 9a4e6ef4 (лілія + «кал», «лілія слави», «superba lily», water lilies зі «should»). Тестів 699, помилок 0. Потрібна повторна QA іншою моделлю; на телефоні не перевірено.

- **2026-12-31, PR 213 `0e25a440`: QA Verified** (модель перевірки Claude Opus 5.6; автор коміту Claude Sonnet 5.6). Дані 5 карток прийнято раніше (Opus, `c56bc839`: прапорці 25/25, 20 пояснень), пошук із `9a4e6ef4` перевірила Sonnet 5.6, її зауваження в цьому коміті виправлено: «кал» як випорожнення не ховає картку лілії, розділові знаки є межею, «лілія слави» та «superba lily» без картки Lilium, «Should water lilies…» без картки, а «Should I water lilies?» з нею. Злиття `main`: код лише з PR, у журналах жодного рядка не втрачено з обох боків. `testDebugUnitTest` (JDK 21): 699 тестів, 0 помилок; CI на `0e25a440` зелений (3 з 3). Дрібні залишки, не блокують: рідкісні форми «лілією калою», «лілії калі», російське «калу» з одним «л» отримують картку Lilium; «з'їв лілію калу немає» без розділового знака лишається без картки. На телефоні не перевірено. Наступний крок: тестова збірка й перевірка Власником; не зливати до неї.

- 2027-01-01, PR 213: Власник перевірив картки небезпечних рослин на телефоні (тестова збірка 1.0.90 / 94): «всі інші добре», лілія й лілія кала — теж. Окремо: фраза Лії «без першої допомоги» вводить в оману, виправлення передано головній сесії (не в цьому PR). PR ще не злитий.

## 2027-01-01 — топ-50 і розширені картки (PR 216)

- На запит Власника складено топ-50 кімнатних рослин Європи (експертна оцінка, не продажі) і 50 розширених карток у `docs/content/extended/`. У застосунок не підключені.
- Незалежна QA (Claude Opus, автор Sonnet): три раунди, QA Verified на `95d8e63b`. 37 карток мають одне джерело догляду.
- Відкрито: картка `citrus_limon` у каталозі застосунку каже UNKNOWN, а NC State називає рослину отруйною (запропоновано окреме завдання); правило щодо мітки NCSU «non-toxic» (ADR-020).

- 2027-01-01, «ви» (PR 215): перевірено Власником на телефоні (1.0.94 / 98) і злито в `main` (`c1dbe1ad`); QA Verified на `f8f1517c`, CI зелений. Відкрито: (1) наступна збірка повинна мати versionCode > 98 (у `main` 93); (2) PR 212: рядок `style_saved_garden` у de/es перевести на Sie/usted; (3) дрібний повтор заклику до ветеринара, коли відповідь каже «везіть до ветеринарної клініки».

## 2027-01-01 — безпека картки лимона (`fix/citrus-limon-safety`)

- `citrus_limon`: cats/dogs/children UNKNOWN → LOW за видовою сторінкою NC State Citrus x limon (нове джерело `ncsu_citrus_limon`), `toxicParts` UNSPECIFIED, пояснення 4 мовами, `contentVersion` 5 → 6.
- `testDebugUnitTest` + `lintDebug` (JDK 21): 699 тестів, 0 помилок.
- Далі: незалежна QA іншою моделлю, потім перевірка Власником на телефоні. До цього не зливати.
- 2027-01-01, PR 217: перша незалежна QA (Claude Opus) — QA Failed (uk «зелені частини» звужувало небезпеку); виправлено разом із дрібними зауваженнями. Важливо: екран каталогу бере 20 рослин з `content/PLANT_CATALOG.json`, тому на телефоні лимон перевіряти запитанням Лії.
## 2027-01-01 — картка за гібридною назвою («Citrus x limon»)

- Лія не знаходила картку каталогу, якщо вид записано з латинською «x» («Citrus x limon» замість «Citrus limon»). Помилку відтворено тестом; тепер окрема «x» чи «х» пропускається, «×» і раніше не був словом.
- Тести: 708, помилок 0; lintDebug успішний. Каталог і тексти не змінювались.
- Наступний крок: незалежна QA, потім перевірка Власником на телефоні; до неї не зливати (зміна видима в застосунку).

- 2027-01-01, PR 217 (безпека лимона) і PR 219 (латинська «x»): перевірено Власником на телефоні й злито (`f8014154`, `67d54a52`). Відкрито: PR 212 чекає перевірки навігації Власником; у `main` versionCode 93, тестові збірки дійшли до 100, тож наступна збірка — не менше 101.

- 2027-01-01, PR 212 (нова навігація за замовчуванням): перевірено Власником на телефоні (1.0.96 / 100) і злито (`b709d2a8`). Відкрито: права на зображення Лії №16 до публікації; наступна збірка — versionCode не менше 101; нестабільні тести чату з фото та одне зависання AddPlantUserScenarioTest у CI (очікування обмежене 60 с, причина не з'ясована).

## 2027-01-02 — збірка для закритого тестування 1.0.97 (101)
- З `main` (`18d2b1be`) зібрано підписаний AAB `Lianta-1.0.97-101.aab`, SHA-256 `b381f273edf723b487aa21184e5f8175ff3735ea375a16ea76302fd48fde7744`; unit-тести 709/0, `lintRelease` пройшов. У Play не завантажено; на телефоні ця збірка не перевірялась.
- Відкрито: права на зображення Лії (`assets/lia/*.webp`, див. `docs/design/proposals/lia_avatar/PROVENANCE.md`) не перевірені, а файли є у збірці.
