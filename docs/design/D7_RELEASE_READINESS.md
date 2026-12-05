# D7 — Release Readiness & L10n Audit (`Flowers 2.0` Hybrid A+C)

- **Статус:** 🟡 `READY FOR QA & CI` (гілка `feat/d7-l10n-strings`, PR #77)
- **Дата:** 2026-12-05
- **Базова лінія `main`:** `14d1f99` (`ADR-025`: завжди світла тема)
- **Бюджет:** `0 PLN`

---

## 1. Аудит і міграція рядків (`uk` / `en` / `de` / `es` / `ru`)

### 1.1. Нові ключі D7 (16 ключів у 5 локалях) + існуючий ключ
У `app/src/main/res/values/strings.xml`, `values-en/strings.xml`, `values-de/strings.xml`, `values-es/strings.xml`, `values-ru/strings.xml` додано **16 нових ключів** для екранів `D6` (`Today`, `MyPlants`, `PlantDetail`, `Settings`):
1. `today_due_action_check_soil`
2. `today_due_action_still_moist`
3. `empty_plants_title`
4. `empty_plants_add_first`
5. `plants_search_empty_title`
6. `plants_search_show_all`
7. `plants_status_check_today`
8. `plants_status_check_in_days`
9. `light_level_direct`
10. `light_level_shade`
11. `light_level_indirect`
12. `plant_detail_update_photo_title`
13. `plant_detail_update_photo_body`
14. `plant_detail_back_to_plants`
15. `plant_detail_ask_ai` (короткий ключ для кнопки на `393dp` поруч із `Діагностика` / `Diagnostics`)
16. `settings_app_check_protected`

Крім того, у `PlantsListScreen.kt` порожнє фото замінено на існуючий локалізований ресурс `R.string.photo_missing_placeholder` (усі 5 мов).

### 1.2. Чесна базова лінія залишкових hardcoded UI-рядків і `Locale("uk")`
Цей PR закриває міграцію **нових `D6` ключів** у 5 мовах і додає локалізаційні smoke-тести. Наступні legacy- та D6-фрагменти свідомо **не перенесені** в `strings.xml` на цьому кроці та задокументовані як техборг (не змінюють Room/Backup/AI-контракти):
- **`TodayScreen.kt`**: заголовки й стани (`"Сьогодні"`, `"Додати"`, `"Усе гаразд на сьогодні"`, `"%d рослина..."`, `"Усі вазони перевірені!"`), форматування дат через `SimpleDateFormat(..., Locale("uk"))`.
- **`PlantsListScreen.kt`**: заголовок `"Мої рослини"`, лічильник `"$n рослина/и/рослин"`, CTA `"+ Додати рослину"`, підказки пошуку й фільтрів.
- **`AddEditPlantScreen.kt`**: форми додавання/редагування та підписи полів, успадковані з D6.4.
- **`PlantDetailScreen.kt`**: діалоги `S07`/`S08`, кнопка `"Діагностика"`, статуси `"Перевірка ґрунту сьогодні"`, `"Кожні ... дн."`, заголовок `"Історія догляду (...)"`, форматування дат `Locale("uk")`.
- **`PlantDiagnosisScreen.kt`**: підписи діагностики та AI-помічника.
- **`SettingsScreen.kt`**: секції налаштувань поза блоком Backup (`settings_app_check_protected` уже винесено; решта секцій лишається на `uk`).
- **`AiDisclaimer.kt` (`AiTexts`)**: системні повідомлення й попередження AI-модуля.

---

## 2. Матриця тестування

### 2.1. Перевірено на фінальному коді `D7` (`feat/d7-l10n-strings`)
Середовище: Windows + JDK 21 (`jbr-21.0.11`), емулятор `api28_flowers` (`API 28`).
- **JVM unit tests (`./gradlew.bat testDebugUnitTest --no-daemon`):** **460 / 460 PASS** (`40` XML-файлів, `0` failures, `0` errors, `0` skipped).
- **Release bundle (`./gradlew.bat bundleRelease --no-daemon`):** **PASS**.
- **Debug APK (`./gradlew.bat assembleDebug --no-daemon`):** **PASS**.
- **Compose UI tests (`D61`–`D67` + `D7LocaleSmokeComposeTest` на `emulator-5554`):** **36 / 36 PASS**:
  - `D61ThemeAndSharedComponentsComposeTest`: `3/3 PASS`
  - `D62TodayScreenComposeTest`: `4/4 PASS`
  - `D63MyPlantsScreenComposeTest`: `3/3 PASS`
  - `D64AddEditPlantScreenComposeTest`: `4/4 PASS`
  - `D65PlantDetailScreenComposeTest`: `5/5 PASS`
  - `D66DiagnosisAndChatComposeTest`: `6/6 PASS`
  - `D67SettingsAndBackupComposeTest`: `6/6 PASS`
  - `D7LocaleSmokeComposeTest`: `5/5 PASS` (окремі `@Test` для локалей `uk`, `en`, `de`, `es`, `ru` на `DuePlantCard` + `PlantDetailContent`, включно з перевіркою touch-targets >= `48.dp`).

### 2.2. Базова лінія з попередніх злиттів `main` (`D6.6` `d259aa4` / `D6.7` `27a77c9`, НЕ перезапускалися на `D7`)
- `PhotoDiagnosisComposeTest`: `6/6 PASS` (на `D6.6` `main`).
- `PlantChatComposeTest`: `32/32 PASS` (на `D6.6` `main`).
- `BackupAndSafeModeComposeTest` + `SettingsScreenComposeTest`: `16/16 PASS` (на `D6.7` `main`).
- Legacy UI-тести з попередніх злиттів `main` (НЕ перезапускалися на `D7`): `SoilCheckAndNavigationComposeTest` (`4/4 PASS`), `AddEditPlantComposeUiTest` (`4/4 PASS`), `AddPlantUserScenarioTest` (`5/5 PASS`).

### 2.3. Фізичний пристрій і API 35/36
- **Samsung S24 Ultra (`RZCX326349A`):** попередньо перевірено Власником на `ADR-025` (завжди світла тема); фінальну збірку `D7` `app-debug.apk` встановлено поверх на `RZCX326349A` (`adb -s RZCX326349A install -r`); очікує візуального підтвердження Власника.
- **Емулятор API 35/36:** не запускався (Compose-перевірка виконана на `api28_flowers`, API 28).

---

## 3. Інваріанти та обмеження
- Room schema (`database` / migrations), Backup/Restore JSON/ZIP контракти та AI-контракти **не змінювалися**.
- Тема застосунку примусово світла (`ADR-025`).
- Витрати: **0 PLN**.
