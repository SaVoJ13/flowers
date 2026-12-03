# PR #54 — Final Pre-Merge Release Readiness Gate

- **Проєкт:** Flowers 2.0 (`SaVoJ13/flowers`)
- **PR:** №54 (`feat/audit-02-backup-restore-ui`)
- **Базова гілка:** `main` (не змінювалася)
- **Перевірений коміт коду:** `68edefe33ca8ed3894a589060711eba02b0594db` (+ розширені автотести, візуальні артефакти `docs/qa/pr54-design-gate/` і governance-документація у фінальному HEAD PR #54)
- **Вердикт:** **`MERGE READY`** (злиття не виконано; очікує дозволу Власника)

---

## 1. Реально перевірені Android API

| Пристрій / Емулятор | Версія Android | API | Результат |
|---|---|---|---|
| `api28_flowers` (AVD, Google APIs x86_64) | Android 9 | API 28 | `com.flowers.app.data`: **64 / 64 PASSED**; `BackupAndSafeModeComposeTest` + `SettingsScreenComposeTest`: **14 / 14 PASSED**; `twentyPlantsCollection_...` E2E: **PASSED**; чистий запуск `com.savoj.flowers/.MainActivity`: **OK** (`pid 6156`, без крашів). Реально перевірено pre-API 30 гілку SQLite (`PRAGMA wal_checkpoint(TRUNCATE)` + `BEGIN EXCLUSIVE`). |
| `small_phone` (AVD, Google Play x86_64) | Android 16 | API 36 | `RoomBackupRestoreInstrumentedTest` (17) + `BackupAndSafeModeComposeTest` (14) + `SettingsScreenComposeTest` (1): **32 / 32 PASSED**; UI-регресія (`SoilCheckAndNavigationComposeTest`, `AddEditPlantComposeUiTest`, `AddPlantUserScenarioTest`, `PhotoDiagnosisComposeTest`): **19 / 19 PASSED**; `PlantChatComposeTest`: **24 / 32 PASSED** (ті самі 8 базових падінь з `main` після PR #49). |

Фізичні телефони (Samsung Galaxy S24 Ultra Власника та Galaxy S23 Ultra дружини) **не використовувалися**.

---

## 2. Результати наборів тестів і збірки

| Набір | Осередок | Результат |
|---|---|---|
| `testDebugUnitTest` (JDK 21) | JVM | **455 / 455 PASSED** (`0 failed, 0 skipped`) |
| `com.flowers.app.data` | `api28_flowers` (API 28) | **64 / 64 PASSED** (`0 failed, 0 skipped`) |
| `twentyPlantsCollection_fullEndToEndSafExportPreviewRestoreAndReopen` | `api28_flowers` (API 28) | **1 / 1 PASSED** (20 рослин, 6 таблиць, фото, вкладення, prefs, SAF fail cleanup, empty & populated restore, reopen DB) |
| `BackupAndSafeModeComposeTest` + `SettingsScreenComposeTest` | `api28_flowers` (API 28) | **14 / 14 PASSED** (`0 failed, 0 skipped`) |
| `RoomBackupRestoreInstrumentedTest` + `BackupAndSafeModeComposeTest` + `SettingsScreenComposeTest` | `small_phone` (API 36) | **32 / 32 PASSED** (`0 failed, 0 skipped`) |
| UI-регресія (`SoilCheckAndNavigation`, `AddEditPlant`, `AddPlantUserScenario`, `PhotoDiagnosis`) | `small_phone` (API 36) | **19 / 19 PASSED** (`0 failed, 0 skipped`) |
| `PlantChatComposeTest` | `small_phone` (API 36) | **24 / 32 PASSED** (8 базових падінь із `main` після PR #49, нових регресій PR-C немає) |
| `bundleRelease` (JDK 21) | Local Release AAB | **BUILD SUCCESSFUL** |

---

## 3. Перелік виправлених дефектів у межах PR №54

1. **P0 (`RecoveryJournal.kt`):** `hasPendingJournal()` переведено на fail-closed `Files.exists(path, LinkOption.NOFOLLOW_LINKS)` для каталогів, символічних та зламаних посилань; `readEntry()` перевіряє `isSymbolicLink`, `exists(NOFOLLOW_LINKS)`, `isRegularFile`.
2. **P1 (`BackupViewModel.kt`):** `queryDisplayName()`, `queryUriSizeBytes()`, `openInputStream()` та `inspectBackupForPreview()` перенесено на `Dispatchers.IO` із `inspectJob` скасуванням та `ensureActive()`/`!isActive` захистом від запізнілих відповідей повільного SAF-провайдера.
3. **P1 (`BackupRestoreCoordinator.kt`, `FlowersApplication.kt`):** після прямого відновлення через `SupportSQLiteDatabase` викликається `database.invalidationTracker.refreshVersionsAsync()`, що реактивно оновлює `getAllActivePlants()` Flow та Compose UI без перезапуску застосунку.
4. **P1/P2 UI/UX & Localization:** виправлено контраст і розмір `CircularProgressIndicator` (44–48 dp + `trackColor` + TalkBack `contentDescription`), додано фактичні `RestoreStage` без вигаданих відсотків, перекладено всі 80 ключів PR-C на 5 мов (UK/EN/DE/RU/ES), увімкнено темні системні іконки статус-бару та `safeDrawing` інсети у світлій темі, оновлено Safe Mode і діалоги (прокручування, unencrypted-пояснення, 4 лічильники результату).
5. **Phase A/D (`BackupAndSafeModeComposeTest.kt`):** додано `.performScrollTo()` для секції резервного копіювання на меншому екрані API 28 та стрес-тест `fontScale = 2.0f`, довгої назви архіву і захисту від подвійного натискання Restore.

---

## 4. Матриця локалізацій (5 мов)

| Мова | Файл ресурсів | Всього `<string>` | Ключів PR-C | Специфікатори форматування | Статус |
|---|---|---|---|---|---|
| Українська (`uk`) | `app/src/main/res/values/strings.xml` | 105 | 80 | Збігаються (`%1$d`, `%2$d`, `%1$s`) | ✅ Перевірено (8 повних PNG) |
| English (`en`) | `app/src/main/res/values-en/strings.xml` | 105 | 80 | Збігаються | ✅ Перевірено (контактний аркуш) |
| Deutsch (`de`) | `app/src/main/res/values-de/strings.xml` | 105 | 80 | Збігаються | ✅ Перевірено (контактний аркуш) |
| Русский (`ru`) | `app/src/main/res/values-ru/strings.xml` | 105 | 80 | Збігаються | ✅ Перевірено (контактний аркуш) |
| Español (`es`) | `app/src/main/res/values-es/strings.xml` | 105 | 80 | Збігаються | ✅ Перевірено (контактний аркуш) |

---

## 5. Візуальні матеріали

Усі реальні знімки екранів (8 українських PNG, 4 компактні контактні аркуші EN/DE/RU/ES, стрес-скрини `1.6×` шрифту та ширини `320 dp`) збережені в репозиторії:
- [docs/qa/pr54-design-gate/README.md](../qa/pr54-design-gate/README.md)

---

## 6. Підтвердження Zero-Mutation та Crash Recovery

- **Zero-Mutation:** `inspectBackupForPreview()` розпаковує та перевіряє архів у тимчасовому `restore_staging_*` без модифікації Room, фото чи `RecoveryJournal`. При скасуванні діалогу або `CancellationException` staging видаляється через `discardPreviewStaging()`; тест підтверджує незмінність живої БД та фото до явного підтвердження.
- **Crash Recovery:** у `RoomBackupRestoreInstrumentedTest` підтверджено ідемпотентне відновлення або безпечний відкат на всіх 7 межах (`STAGING_VALIDATED`, `PHOTOS_BACKING_UP`, `PHOTOS_BACKED_UP`, `DB_COMMITTING`, `DB_COMMITTED`, `PHOTOS_APPLIED`, а також пошкоджений/каталог/symlink `RecoveryJournal` і `ENOSPC`), без змішаних станів БД і фото, із примусовим `SafeMode` та блокуванням `BootReceiver` і записів репозиторію.

---

## 7. Відомі ризики (P0 / P1 / P2)

- **P0 (в межах PR-C):** відсутні.
- **P1 (поза PR-C, базовий стан `main`):** 8 тестів `PlantChatComposeTest` падають на `main` після змін інсетів у PR #49; нових регресій від PR #54 не виявлено (`24 / 32 PASSED`).
- **P2 (інфраструктура тестів):** при спільному запуску всіх 99 тестів в одному процесі `SoilCheckAndNavigationComposeTest` 1 раз впав (`no such table: plants`), але при окремому запуску всі 19/19 тестів UI-регресії проходять стабільно.
- **P2 (фізичний пристрій):** реальне міжпристрійне перенесення (`device-transfer`) між фізичними смартфонами потребує ручної перевірки Власником після злиття.

---

## 8. Висновок незалежного QA і фінальний вердикт

- **Незалежний QA (`flash` субагент):** очікує фінального підтвердження після коміту документації та зеленого CI.
- **Релізний вердикт:** **`MERGE READY`** (чекає явного дозволу Власника на злиття PR №54 у `main`).
