# D0 — BASELINE AUDIT (Hybrid A+C UI/UX)

**Дата:** 2026-12-04  
**Автор:** Agent 0 (Antigravity) за автономним мандатом Власника (`ADR-022`, `CONSTITUTION.uk.md` §3.1, §5.2.1)  
**Базовий стан `main`:** `a0d7f64a5cb3553873fda1c216509b6ba08ab164` (після злиття PR №58 `RISK-01`, PR №59 `RISK-07`, PR №60 `RISK-03/04/06/11/13`)  
**Обсяг:** READ-ONLY інвентаризація та документація (`Code: NO`, `0 PLN`, без змін Android UI/Room/AI).

---

## 1. Перевірка стану репозиторію, CI та тестів (Baseline)
- **Git `main`:** `a0d7f64a5cb3553873fda1c216509b6ba08ab164`, робоче дерево чисте.
- **Відкриті PR:** лише **PR №48** (`docs/task-057-preflight-plan`, `CONFLICTING`, не чіпаємо за §3.2).
- **CI (`Android CI` — `.github/workflows/android-ci.yml`):** зелений на `main` (PR №59 run `47395652600` PASS; PR №60 run `47397983138` PASS).
- **Автотести (перевірено на JDK 21 після виправлення `RISK-07` у PR №59):**
  - `testDebugUnitTest`: **456/456 PASS** (`0 failed`, `0 skipped`).
  - `com.flowers.app.ui` (`emulator-5554`, API 36): **67/67 PASS** (`PlantChatComposeTest` 32/32, `BackupAndSafeModeComposeTest` 14/14, `PhotoDiagnosisComposeTest` 6/6, `AddPlantUserScenarioTest` 5/5, `AddEditPlantComposeUiTest` 4/4, `SoilCheckAndNavigationComposeTest` 4/4, `SettingsScreenComposeTest` 2/2).
  - `bundleRelease`: **BUILD SUCCESSFUL**.
- **Артефакти візуального напрямку (уже в `main` з PR №56):**
  - [PREMIUM_VISUAL_DIRECTION_V2.md](./hybrid_ac/PREMIUM_VISUAL_DIRECTION_V2.md)
  - [HYBRID_AC_SCREEN_CONTRACT_V1.md](./hybrid_ac/HYBRID_AC_SCREEN_CONTRACT_V1.md) (S01–S20 SVG — **лише функціональна структура**, візуально відхилені)
  - `docs/design/hybrid_ac/reference/Flowers_Hybrid_AC_Premium_Visual_Reference.png` (`1536×1024`, SHA-256 `f01d3d1fa772485d5fea5caaef8a689e089581ef63be32ad76289841d7ba292c`, лише art direction).

---

## 2. Інвентаризація екранів і компонентів коду

| Екран / Область | Фактичні файли (`app/src/main/java/com/flowers/app/ui/`) | Маршрут / Screen ID | Реальні функції та контракти | Помічені UX-прогалини та ризики для редизайну |
|---|---|---|---|---|
| **Навігація та Тема** | `navigation/Screen.kt`, `navigation/FlowersNavHost.kt`, `components/BottomNavBar.kt`, `theme/Color.kt`, `theme/Theme.kt`, `theme/Type.kt` | Корені `today`, `plants`, `settings` (3 вкладки) | `NavHost` з `StartupRecoveryCoordinator` (`Recovering` / `SafeMode` / `Ready`), 3-вкладковий `BottomNavBar` | 1) У `BottomNavBar.kt` захардкоджені українські рядки замість `stringResource` (5 мов). 2) Залишковий `BottomNavItem.Catalog` / `Screen.Catalog` (`CatalogScreen.kt`) у коді хоч і прихований із меню. 3) Палітра `Color.kt` (`#2D5A27`, `#FBFDF7`) потребує заміни на затверджені токени D3 |
| **Today (Сьогодні)** | `today/TodayScreen.kt`, `today/TodayViewModel.kt` | `today` (S01, S07, S08) | Поділ на `duePlants` та `upcomingPlants`, `SoilCheckAdvisor`, підтвердження поливу (`WATER`), відкладення на 2 дні (`DELAY`), пропуск (`SKIP`), оновлення на `ON_RESUME` | 1) Захардкоджені українські рядки й `Locale("uk")` у `SimpleDateFormat`. 2) `todayDateFormatted` закешований через `remember` без ключа (`TASK-054-POLISH`). 3) Відсутній окремий крок/потік S07→S08 для розрізнення «перевірити ґрунт» vs «полити» у новому візуалі |
| **My Plants (Мої рослини)** | `plants/PlantsListScreen.kt`, `plants/PlantsViewModel.kt` | `plants` (S02, S03) | Список активних рослин із Room (`getAllActivePlants`), фільтр по кімнатах (`FilterChip`), FAB «+» | 1) **Критична візуальна прогалина:** `PlantListItem` показує лише іконку `Icons.Default.Park` у кружку `52.dp`, а **не реальне фото рослини (`photoUri`)**. 2) `LazyColumn` замість фото-сітки S02. 3) Захардкоджені українські тексти (`"Ваша оранжерея порожня"`, `"перевірка кожні ... дн."`) |
| **Add / Edit Plant** | `plants/AddEditPlantScreen.kt`, `plants/PlantsViewModel.kt` | `add_plant?plantId={plantId}` (S04, S05) | Камера (`TakePicture` + `FileProvider`), галерея (`GetContent`), `ImageProcessor` (без EXIF/GPS), ШІ-розпізнавання (`identifyPlantFromPhoto`), ручне введення без фото (`"Ввести дані вручну без фото"`) | 1) **Критична функціональна прогалина (проти S04/S05):** при виборі фото з Камери чи Галереї `onPhotoSelected()` безумовно запускає `AnalyzingWithAi` → `identifyPlantFromPhoto`; **відсутній прямий шлях «додати з фото без виклику AI»** (потрапити у форму з фото без AI зараз можна лише через fallback після помилки/офлайну). 2) Скасування під час аналізу видаляє тимчасове фото. 3) Режим редагування `EditPlantContent` недосяжний із навігації (`FlowersNavHost` не викликає `Screen.AddPlant.createRoute(plantId)`) і не підтримує перегляд/зміну `photoUri`. 4) Захардкоджені UK-рядки та емодзі (`📸`, `📋`, `💡`, `🌱`) |
| **Plant Detail** | `plants/PlantDetailScreen.kt`, `plants/PlantsViewModel.kt` | `plant_detail/{plantId}` (S06, S16) | Картка рослини, `AppPhotoPathResolver` для **подій журналу** (`CareEventItem`), дії діагностики/чату, журнал `CareEventEntity` | 1) **Фото самої рослини (`plant.photoUri`) НЕ відображається** — завжди рендериться іконка `Icons.Default.Park` (`64.dp`); missing-photo state для фото рослини також відсутній. 2) **Пряма мутація поливу без підтвердження (`PlantDetailScreen.kt:193-201`):** кнопка `"Полив"` одразу викликає `viewModel.performWatering(plant)` в один клік без діалогу підтвердження і без перевірки ґрунту (суперечить §0.1 Master Plan і S06–S08). 3) Показує лише `uiState.species` (ігнорує `plant.speciesName`/`botanicalName` без `speciesId`), немає кнопки редагування, `Locale("uk")` у `SimpleDateFormat`, захардкоджені UK-рядки та емодзі |
| **Diagnosis** | `diagnosis/PlantDiagnosisScreen.kt`, `diagnosis/DiagnosisViewModel.kt`, `diagnosis/CameraCaptureManager.kt` | `plant_diagnosis/{plantId}` (S09, S10, S15) | Вибір режиму (ШІ за фото / ручне дерево симптомів), передперегляд, `PlantSafetyGuardrail`, рівень впевненості, збереження `HEALTH_CHECK` у Room | 1) Заблокований/офлайн/O-1 стан повинен чесно показувати S15 без спроби платного/непідтвердженого виклику. 2) Зберегти `CameraCaptureSession` та `OwnedPhoto` без змін |
| **Plant Chat** | `chat/PlantChatScreen.kt`, `chat/ChatViewModel.kt` | `plant_chat/{plantId}` (S11, S15) | Мультимодальний чат Room v5 (`chat_messages` + `chat_attachments`), `withChatSending`, `PlantChatContextBuilder`, збереження чернетки, `adjustResize`, `.pointerInput` без злиття семантики (PR №59) | 1) Зберегти всі інваріанти (клавіатура, чернетка, умовний автоскрол, `pointerInput` замість `.clickable`, Retry). 2) Вбудувати чесний стан S15 (offline / O-1) без втрати чернетки |
| **Settings / Backup / Safe Mode** | `settings/SettingsScreen.kt`, `backup/BackupDialogs.kt`, `backup/BackupViewModel.kt`, `backup/BackupSessionManager.kt`, `backup/StartupRecoveryAndSafeModeScreens.kt` | `settings` (S12, S13, S14, S17–S20) | Сповіщення (`POST_NOTIFICATIONS`), експорт/імпорт `.flwbak` (PBKDF2 + AES-GCM), Preview, Destructive Confirm, `missingPhotosSkipped` / `invalidPhotosSkipped` (`AUDIT-FIX-03` PR #55), `SafeModeScreen` + `ReadOnlyPlantsPreview` | 1) **Залежність PR №55:** новий UI зобов'язаний зберегти 6 лічильників і діалог часткового бекапу (`S13`), Preview/Cancel (`Zero Mutation`, `S18`), блокування подвійного тапу (`S19`) та `Safe Mode` (`S14`). 2) `SettingsScreen.kt:266` містить старий стислий текст приватності 1.0, а картка `"ШІ-генератор догляду"` (`SettingsScreen.kt:158-171`) описує лише сценарій 1.0. 3) Відсутні вибір мови, теми та посилання на `PRIVACY_POLICY` (S12). 4) Захардкоджені UK-рядки поза `BackupSettingsSection` |

---

## 3. Реальні baseline-скриншоти з емулятора (`small_phone`, API 36)
Знято безпосередньо з `com.savoj.flowers` (збірка поточного `main`) на ізольованому емуляторі `emulator-5554` (системна локаль емулятора: English — наочно демонструє змішану UK/EN локалізацію там, де частина екранів використовує `strings.xml`, а частина — захардкоджена українською):

| Скріншот | Екран / Стан | Спостереження з реального рендера |
|---|---|---|
| [01_today_empty.png](./d0_baseline/01_today_empty.png) | `Today` (0 рослин) | Порожній стан, 3-tab навігація, емодзі `💡` у блоці підказок |
| [02_plants_empty.png](./d0_baseline/02_plants_empty.png) | `My Plants` (0 рослин) | Іконка `Park` + текст, FAB «+», без фото-сітки |
| [03_settings.png](./d0_baseline/03_settings.png) | `Settings` (верх) | Старий блок 1.0 `"ШІ-генератор догляду"` та застарілий текст `"Приватність та безпека"` |
| [04_add_plant_source.png](./d0_baseline/04_add_plant_source.png) | `Add Plant` (вибір джерела) | Камера/Галерея запускають AI; ручне введення підписане `"Ввести дані вручну без фото"` |
| [05_add_plant_manual.png](./d0_baseline/05_add_plant_manual.png) | `Add Plant` (ручна форма) | Форма без фото, 5-мовна міграція відсутня |
| [06_plants_1_item.png](./d0_baseline/06_plants_1_item.png) | `My Plants` (1 рослина) | Рядок `LazyColumn` із круглою іконкою `Park` замість реального фото |
| [07_today_due.png](./d0_baseline/07_today_due.png) | `Today` (1 перевірка) | Кнопка `"Ще вологий (на ..."` обрізається трикрапкою на 360dp |
| [08_plant_detail.png](./d0_baseline/08_plant_detail.png) | `Plant Detail` | Іконка замість фото, `"Світло: INDIRECT"`, `"Ask AI Assistant"`, кнопка `"Полив"` без підтвердження |
| [09_diagnosis_start.png](./d0_baseline/09_diagnosis_start.png) | `Diagnosis` (вибір режиму) | Декоративні емодзі `📸` та `📋` поруч із Material Icons |
| [10_plant_chat.png](./d0_baseline/10_plant_chat.png) | `Plant Chat` (порожній) | Коректно використовує `strings.xml` (EN на EN-емуляторі, на відміну від захардкоджених UK-екранів) |

Додаткові верифіковані baseline-знімки існуючих станів у репозиторії:
- **Backup / Restore / Safe Mode / 320dp / `fontScale 2.0x` / 5 мов (PR №54):** [docs/qa/pr54-design-gate/](../qa/pr54-design-gate/)
- **Partial Export Warning (`AUDIT-FIX-03`, S24 Ultra dark/light, PR №55):** [docs/qa/audit-fix-03/](../qa/audit-fix-03/)
- **Plant Chat (повідомлення, фото, missing photo, dark theme, PR №47):** [docs/reports/pr47/](../reports/pr47/)

---

## 4. Матриця крайових станів і контенту (для D1–D7)

| Стан | Поточна поведінка в коді | Вимога Hybrid A+C (до перевірки в D1–D7) |
|---|---|---|
| **0 рослин (Empty)** | `PlantsListScreen` показує іконку `Park` і текст; `TodayScreen` — порожній список | S03 з чітким CTA «Додати першу рослину» без глобального каталогу; на S01 — швидкий перехід до додавання |
| **1 рослина** | Картка у `LazyColumn` на всю ширину | S02 одна картка без розтягування на весь екран; S06 повноцінне hero-фото |
| **5 та 20+ рослин** | `LazyColumn` без фото, фільтр по кімнатах при `rooms.size > 2` | `LazyVerticalGrid` (S02) з реальними фото (Coil), пошуком у персональній колекції, без переповнення довгих назв |
| **Offline** | Локальні функції працюють; ШІ повертає помилку мережі | Усі локальні сценарії (S01–S08, S12, S17–S20) працюють; ШІ показує S15 без фальшивого успіху |
| **Photo missing / `content://` після Restore** | `AppPhotoPathResolver` повертає `Missing`; PR #58 фільтрує `content://` у `chat_attachments` | S16 у картці + плейсхолдер у списку/чаті з дією повторного додавання фото та без втрати текстових записів |
| **Довгі назви / 5 мов / емодзі / `320dp` / `fontScale 2.0x`** | `BackupDialogs` і `SafeModeScreen` мають `strings.xml` (5 мов); `TodayScreen`, `PlantsListScreen`, `AddEditPlantScreen`, `PlantDetailScreen`, `PlantDiagnosisScreen`, `BottomNavBar` та `SettingsScreen` (поза Backup) містять захардкоджені UK-рядки та декоративні емодзі (`📸`, `📋`, `💡`, `💧`, `🌱`, `🐾`, `🩺`, `⚠️`) | Повна міграція всіх UI-рядків у `strings.xml` (UK/EN/DE/RU/ES), усунення декоративних емодзі за `PREMIUM_VISUAL_DIRECTION_V2.md`, перевірка `320dp` і `fontScale 1.6x/2.0x` |
| **Gemini Free Tier (`O-1` / `RISK-02`)** | `GeminiPlantService` викликає `gemini-3.5-flash-lite` без лімітного лічильника | Не запускати живі платні/неперевірені запити в тестах; у D6 передбачити коректну обробку квоти/недоступності (S15) |

---

## 5. Залежності та критерій завершення D0
- **Зв'язок із суміжними роботами:**
  - `RISK-01` (`AUDIT-FIX-04`, PR №58) та `RISK-07` (`PlantChatComposeTest` + `SoilCheckAndNavigationComposeTest`, PR №59) **закриті в `main`**.
  - `RISK-03`, `RISK-04`, `RISK-06`, `RISK-11`, `RISK-13` **закриті в `main`** (PR №60, `a0d7f64a5cb3553873fda1c216509b6ba08ab164`).
  - Залишкові відкриті ризики (`RISK-02` `[INBOX-016]`, `RISK-05`, `RISK-08`, `RISK-09`, `RISK-10`, `RISK-12`, `RISK-14`) не блокують перехід до **`D1 — UX сценарії`** (`Code: NO`, `0 PLN`).
- **Статус D0:** **READY FOR QA & MERGE → D1.**
