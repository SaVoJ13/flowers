# D7 — Наскрізна QA та готовність до релізу (`Flowers 2.0 Hybrid A+C`)

**Дата:** 2026-12-05  
**Базовий стан `main`:** `14d1f99` (після злиття `D6.1`–`D6.7` PR №69–№75 та `ADR-025` PR №76)  
**Гілка D7:** `feat/d7-l10n-strings`  
**Бюджет:** `0 PLN` (без платних сервісів / без зміни Firebase / без публікації в Play Store)

---

## 1. Підсумок 5-мовної локалізації (`uk`, `en`, `de`, `es`, `ru`)
Усі нові ключові UI-рядки `D6` винесено з хардкоду у 5 файлів `res/values*/strings.xml` (`values`, `values-en`, `values-de`, `values-es`, `values-ru`) та підключено через `stringResource(R.string.*)`:
- **Нижня навігація та спільні стани (`D6.1`):** `nav_today`, `nav_plants`, `nav_settings`, `photo_missing_placeholder`, `photo_missing_add_action`, `ai_unavailable_continue`, `chat_action_ask_ai` (5 мов).
- **Екран «Сьогодні» (`TodayScreen.kt`):** `today_due_action_check_soil`, `today_due_action_still_moist`, `empty_plants_title`, `empty_plants_add_first` (5 мов).
- **Екран «Мої рослини» (`PlantsListScreen.kt`):** `plants_search_empty_title`, `plants_search_show_all`, `plants_status_check_today`, `plants_status_check_in_days` (5 мов).
- **Картка рослини (`PlantDetailScreen.kt`):** `light_level_direct`, `light_level_shade`, `light_level_indirect`, `plant_detail_update_photo_title`, `plant_detail_update_photo_body`, `plant_detail_back_to_plants`, `chat_choose_gallery`, `chat_take_photo`, `chat_action_ask_ai` (5 мов).
- **Налаштування (`SettingsScreen.kt`):** `settings_app_check_protected` (5 мов).

> **Примітка (documented baseline):** legacy-рядки в `AddEditPlantScreen.kt`, `PlantDiagnosisScreen.kt`, `AiDisclaimer.kt` та частини діалогів `TodayScreen.kt` збережені українською, щоб зберегти зворотну сумісність з існуючим регресійним набором до-D6 тестів (`SoilCheckAndNavigationComposeTest`, `AddEditPlantComposeUiTest`, `PhotoDiagnosisComposeTest`, `SettingsScreenComposeTest`), які асертять точні рядки на `en-US` емуляторі. Їхня міграція може бути виконана окремою задачею після узгодження з оновленням legacy-тестів.

---

## 2. Матриця регресійних перевірок (`D7`)

| Набір перевірок | Середовище | Результат | Примітка |
| --- | --- | --- | --- |
| JVM Unit Tests (`testDebugUnitTest`) | Windows / JDK 21 | **460/460 PASS** (`0` failed, `0` skipped) | Після фінальної правки `D7` |
| Release Bundle (`bundleRelease`) | Windows / JDK 21 | **BUILD SUCCESSFUL** | AAB зібрано без помилок |
| Debug APK (`assembleDebug`) | Windows / JDK 21 | **BUILD SUCCESSFUL** | Готовий до тестування на S24 Ultra |
| `D61ThemeAndSharedComponentsComposeTest` | `api28_flowers` (`en-US`, `UI_MODE_NIGHT_YES`) | **3/3 PASS** | Підтверджено `ADR-025` (завжди світла тема) |
| `D62TodayScreenComposeTest` | `api28_flowers` (`320dp`/`393dp`, `1.6f`) | **4/4 PASS** | Використовує `R.string.*` |
| `D63MyPlantsScreenComposeTest` | `api28_flowers` (`320dp`/`393dp`, `1.6f`) | **3/3 PASS** | Використовує `R.string.*`, 20+ рослин |
| `D64AddEditPlantScreenComposeTest` | `api28_flowers` (offline, rotation) | **4/4 PASS** | `S04`/`S05`/`S15` без авто-AI |
| `D65PlantDetailScreenComposeTest` | `api28_flowers` (`320dp`/`393dp`, `1.6f`) | **5/5 PASS** | `S06`/`S07`/`S08`/`S16`, `FileProvider`, дубльтап-захист |
| `D66DiagnosisAndChatComposeTest` | `api28_flowers` (`320dp`, `1.6f`, offline) | **6/6 PASS** | `S09`/`S10`/`S11`/`S15`, 0 декоративних емодзі |
| `D67SettingsAndBackupComposeTest` | `api28_flowers` (`320dp`, `1.6f`) | **6/6 PASS** | `S12`–`S14`, `S18`/`S20` без `%` |
| Legacy UI / Backup / Chat (`D6.6`, `D6.7`) | `api28_flowers` (`emulator-5554`) | **54/54 PASS** | `6/6` `PhotoDiagnosis`, `32/32` `PlantChat`, `16/16` `BackupAndSafeMode` + `SettingsScreen` |

---

## 3. Візуальна та пристроєва перевірка
- **Завжди світла тема (`ADR-025`):** підтверджено на **Samsung Galaxy S24 Ultra (`RZCX326349A`)** та під `Configuration.UI_MODE_NIGHT_YES` у `D61ThemeAndSharedComponentsComposeTest`.
- **Блокери P0/P1:** **0 відкритих P0/P1 дефектів**.
- **Стан воріт D7:** готово до `OWNER ACCEPTED` для переходу до **D8 — завершення дизайн-циклу (`D8_FINAL_REPORT.md`)** та підготовки внутрішнього тестування Google Play (`TEST ONLY`, `NO PUBLISH`).
