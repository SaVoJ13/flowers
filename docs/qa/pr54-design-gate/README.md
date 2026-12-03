# PR #54 — Design Gate & Localization Visual Assets

Усі знімки зроблено з реального працюючого Android UI (`FlowersTheme`, світла тема) на емуляторі `small_phone` (API 36) із синтетичними тестовими даними.

## 1. Основні екрани українською мовою (`uk`)

| № | Екран / Діалог | Файл |
|---|---|---|
| 1 | Створення резервної копії (без пароля + попередження) | [uk_01_export_dialog.png](uk_01_export_dialog.png) |
| 2 | Введення пароля копії | [uk_02_password_prompt.png](uk_02_password_prompt.png) |
| 3 | Перевірка архіву (індикатор + етап) | [uk_03_inspecting_archive.png](uk_03_inspecting_archive.png) |
| 4 | Підтвердження заміни та перегляд вмісту | [uk_04_preview_confirmation.png](uk_04_preview_confirmation.png) |
| 5 | Прогрес відновлення (`Відновлюємо колекцію…`) | [uk_05_restore_progress.png](uk_05_restore_progress.png) |
| 6 | Результат відновлення (4 лічильники) | [uk_06_restore_result.png](uk_06_restore_result.png) |
| 7 | Startup Recovery (світлий фон, темний статус-бар) | [uk_07_startup_recovery.png](uk_07_startup_recovery.png) |
| 8 | Safe Mode (реальні МБ, інструкція, Read-Only) | [uk_08_safe_mode.png](uk_08_safe_mode.png) |

## 2. Контактні аркуші локалізацій (EN, DE, RU, ES)

| Мова | Ресурси | Файл |
|---|---|---|
| English (`en`) | `values-en/strings.xml` (105 ключів) | [contact_sheet_en.png](contact_sheet_en.png) |
| Deutsch (`de`) | `values-de/strings.xml` (105 ключів) | [contact_sheet_de.png](contact_sheet_de.png) |
| Русский (`ru`) | `values-ru/strings.xml` (105 ключів) | [contact_sheet_ru.png](contact_sheet_ru.png) |
| Español (`es`) | `values-es/strings.xml` (105 ключів) | [contact_sheet_es.png](contact_sheet_es.png) |

## 3. Стрес-перевірки доступності (Шрифт 1.6× і ширина 320 dp)

| Сценарій | Файл |
|---|---|
| Підтвердження відновлення при `fontScale = 1.6f` | [stress_font_1_6_preview.png](stress_font_1_6_preview.png) |
| Safe Mode при `fontScale = 1.6f` | [stress_font_1_6_safe_mode.png](stress_font_1_6_safe_mode.png) |
| Підтвердження відновлення при ширині `320 dp` | [stress_width_320dp_preview.png](stress_width_320dp_preview.png) |
| Safe Mode при ширині `320 dp` | [stress_width_320dp_safe_mode.png](stress_width_320dp_safe_mode.png) |

## 4. Матриця перевірок локалізації та UX

- **Синхронізація ключів:** усі 5 `strings.xml` містять ідентичні 105 ключів (`80` нових ключів PR-C), форматні специфікатори (`%1$d`, `%2$d`, `%1$s`) збігаються, англійського fallback у перекладах немає.
- **Прокрутка та перекриття:** діалоги мають `verticalScroll(rememberScrollState())`; `StartupRecoveryScreen` і `SafeModeScreen` використовують `statusBarsPadding()` / `navigationBarsPadding()` / `WindowInsets.safeDrawing`; перевірено при `fontScale = 1.6f`, `2.0f` та ширині `320 dp`.
- **TalkBack і захист:** індикатори прогресу мають `contentDescription`; `BackupViewModel.confirmRestoreFromPreview()` і `BackupRestoreCoordinator` (`restoreInFlight`) блокують повторний запуск Restore при подвійному натисканні.
