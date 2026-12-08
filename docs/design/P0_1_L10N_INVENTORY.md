# P0.1 — Повна інвентаризація локалізації та план контрольованих PR (`uk`/`en`/`de`/`es`/`ru`)

- **Дата:** 2026-12-06
- **Базова лінія `main`:** `b45872d` (PR #78 `feat/settings-language-picker` злито)
- **Підстава:** `OWNER APPROVED — D8 RELEASE CANDIDATE REMEDIATION PLAN` (п. 2)
- **Охоплення скану:** 86 `.kt` файлів у `app/src/main/java/com/flowers/app/` (коментарі `//` та `/* */` виключено)
- **Результат скану:** виявлено **43 `.kt` файли**, що містять **788 кириличних рядкових літералів**, а також **3 жорсткі `Locale("uk")`**, **3 блоки ручної плюралізації**, **131 ключ** у 5 `strings.xml` (`0` `<plurals>`), **3 одномовні JSON-асети** (`uk`) та **`AiPrompt`** лише українською.

---

## 1. Класифікація 43 файлів (788 літералів) за категоріями A / B / C / D / E

### Категорія A — Користувацький UI (обов'язково локалізувати у `strings.xml` + `<plurals>`)
| Файл | Літералів | Що локалізувати |
|---|---:|---|
| `ui/plants/AddEditPlantScreen.kt` | 78 | Заголовки TopAppBar, `contentDescription`, стани обробки/помилок, Камера/Галерея/Вручну, поля форми, світло, інтервал, поради, бейджі впевненості |
| `ui/diagnosis/PlantDiagnosisScreen.kt` | 49 | TopAppBar, `contentDescription`, вибір режиму, фото-діагностика, error states, кроки симптомів, результати ШІ-діагностики та дисклеймери |
| `ui/plants/PlantDetailScreen.kt` | 32 | Заголовок, `contentDescription`, діалоги перевірки ґрунту/поливу/видалення, статус (`через X дн.`), секції та `Locale("uk")` на L140 |
| `ui/catalog/CatalogScreen.kt` | 23 | Пошук, `contentDescription`, прогрес, секції, empty state, діалог ШІ, поля картки |
| `ui/today/TodayScreen.kt` | 21 | Секції, діалог підтвердження поливу, hero-тексти, меню картки (`на 1 день` / `на 3 дні`), empty states, ручні закінчення `рослина/рослини/рослин` (L327–330) і `Locale("uk")` (L115, L694) |
| `ui/settings/SettingsScreen.kt` | 15 | Заголовок `"Налаштування"`, картка ШІ, сповіщення, приватність, «Про Flowers» |
| `ui/plants/PlantsListScreen.kt` | 14 | Лічильник рослин (`plurals`), пошук, чіп `"Всі"`, CTA `+ Додати рослину`, empty states |
| `ui/components/AiDisclaimer.kt` | 9 | Усі константи `AiTexts` (дисклеймер, приватність, безпека, ASPCA) |
| `ui/components/AiReportButton.kt` | 9 | Усі константи `ReportTexts` (кнопка, діалог, підказки, кнопки) |
| `ui/chat/ChatViewModel.kt` | 20 | Повідомлення помилок фото/валідації/чату, що показуються у `SnackbarHost` / UI |
| `ui/backup/BackupSessionManager.kt` | 5 | Повідомлення помилок експорту/відновлення |
| `ui/backup/BackupViewModel.kt` | 3 | Повідомлення `InspectionError` |
| `ui/backup/StartupRecoveryCoordinator.kt` | 3 | Повідомлення станів `SafeModeReason` |
| `data/remote/AiErrorMapper.kt` | 6 | Усі `MSG_*` помилки ШІ |
| `data/remote/PlantChatResult.kt` | 1 | Повідомлення про порожню/некоректну відповідь ШІ |
| `data/report/AiReportRepository.kt` | 3 | `MSG_QUEUED`, `MSG_FAILED`, `MSG_THANKS` |
| `domain/SymptomCorrelationEngine.kt` | 7 | `contextNote` (`X дн. тому`) і fallback-результати |
| `ui/diagnosis/DiagnosisViewModel.kt` | 2 (з 13) | UI-помилки `L190`, `L334` (інші 11 — категорія D) |
| `ui/plants/PlantsViewModel.kt` | 1 (з 10) | Помилка фото `L204` (інші 9 — категорія D) |
| `data/remote/GeminiPlantService.kt` | ~26 (з 34) | UI-повідомлення про помилки/статуси (інші ~8 у `plantSummary` — категорія C) |
| `domain/SoilCheckAdvisor.kt` | 12 (з 46) | `L43–62`, `L86–89` — UI-поради щодо поливу/світла/сезону (інші 34 — категорія E) |
| `data/remote/PlantSafetyGuardrail.kt` | 6 (з 57) | `L71–75`, `L78` — безпечний план дій і попередження (інші 51 — категорія E) |
| `data/report/AiReport.kt` | 4 (з 10) | `ReportReason.label` (інші 6 у `cardText` — категорія D) |

*Додатково (форматування дат/часу без `Locale("uk")` та з ключами локалі у `remember`):* `TodayScreen.kt:114-117,694-695`, `PlantDetailScreen.kt:140,427,650`, `PlantsListScreen.kt:120`, `BackupDialogs.kt:365`, `PlantChatScreen.kt:774-775`.

---

### Категорія B — Notifications, Workers і механізм локалі (обов'язково локалізувати)
| Файл | Літералів | Що виправити |
|---|---:|---|
| `data/worker/DailyReminderWorker.kt` | 6 | Заголовок/текст сповіщення у `strings.xml` + `<plurals>`, обгортка контексту збереженою локаллю на API < 33 |
| `data/worker/NotificationHelper.kt` | 2 | Назва й опис каналу через ресурси + оновлення каналу при зміні мови |
| `FlowersApplication.kt` | 0 | Перевірити/обгорнути `attachBaseContext` на API < 33 |
| `ui/settings/AppLanguageManager.kt` | 2 (E) | Коректно скидати `Locale.setDefault(...)` при виборі `TAG_SYSTEM` на API < 33 |

---

### Категорія C — AI Prompts (зробити залежними від активної мови застосунку)
| Файл | Літералів | Що змінити |
|---|---:|---|
| `data/remote/AiPrompt.kt` | 33 | Передавати `language` у промпти картки, фото-розпізнавання та фото-діагностики, щоб відповідь Gemini формувалася активною мовою застосунку |
| `domain/PlantChatContextBuilder.kt` | 28 | Інструкція системи, заголовки паспорта/журналу та `roleName` мають узгоджуватися з активною мовою без зміни лімітів токенів |
| `data/remote/GeminiPlantService.kt` | ~8 (з 34) | `plantSummary` (`L470–478`) мовою застосунку |

---

### Категорія D — Збережені системні дані (сумісність без зміни Room schema)
| Файл / Асет | Літералів | Рішення щодо сумісності |
|---|---:|---|
| `data/local/entity/PlantEntity.kt` (`L11`), `ui/plants/PlantsViewModel.kt` (`L34,35,50,86,107,108,315,352,375`) | 10 | Не змінювати Room schema: фільтр `"Всі"` замінити на внутрішній маркер `ROOM_ALL`; стандартні кімнати (`Вітальня`, `Спальня`, `Кухня`, `Балкон`, `Офіс`) мапити для відображення через `strings.xml`, зберігаючи сумісність зі старими записами |
| `data/repository/FlowersRepositoryImpl.kt` (`L186,192,198`), `ui/diagnosis/DiagnosisViewModel.kt` (`L290-309,394-399`) | 14 | Нові системні нотатки формувати з ресурсів активного контексту або відображати локалізовано за `eventType`; існуючі записи користувача в Room не змінюються |
| `data/report/AiReport.kt` (`L59-64`) | 6 | Технічний текст звіту в Firestore (`cardText`) лишити стабільним або узгодити без зміни схеми Firestore |
| `assets/content/PLANT_CATALOG.json`, `CARE_PODS.json`, `SYMPTOM_DECISION_TREE.json` | JSON | Одномовні `uk` асети; для перекладу підказок `CARE_PODS` і ручної діагностики без зміни Room schema підготувати локалізовані ресурси/мапінг в окремому PR |

---

### Категорія E — Коментарі, внутрішні константи, regex-ключові слова та низькорівневі винятки (НЕ перекладати без необхідності)
| Файл | Літералів | Причина |
|---|---:|---|
| `ui/settings/AppLanguageManager.kt` (`L24, L28`) | 2 | Нативні назви мов (`"Українська"`, `"Русский"`) у селекторі мови |
| `data/remote/PlantSafetyGuardrail.kt` (`L23–67`) | 51 | Внутрішні regex-патерни фільтрації токсичних порад (можна доповнювати токенами інших мов, не видаляючи `uk`/`ru`) |
| `domain/SoilCheckAdvisor.kt` (`L29–30, L95–126`) | 34 | Внутрішні ключові слова класифікації видів/сезону |
| `data/remote/NetworkChecker.kt` (`L21`) | 1 | Внутрішній `IllegalStateException` |
| `data/backup/*` (`BackupArchiveManager` 32, `BackupCrypto` 26, `RecoveryJournal` 26, `SqliteSnapshotManager` 20, `PhotoSnapshotManager` 18, `BackupManifest` 15, `BackupRestoreCoordinator` 13, `BackupRestoreLock` 9) та `data/image/*` (`ChatPhotoManager` 25, `ImageProcessor` 21, `AppPhotoPathResolver` 17, `ImageSource` 2) та `data/repository/FlowersRepositoryImpl.kt` (внутрішні throws) | ~245 | Низькорівневі технічні винятки й лог-повідомлення; локалізувати **лише** ті повідомлення, що реально прокидаються у UI (`BackupResultDialog` / `SafeModeScreen` / `Snackbar`), не чіпаючи внутрішніх контрактів і тестів |

---

## 2. План розбиття `P0.1` на контрольовані PR

1. **`P0.1-PR1` (Інфраструктура + Locale Parity Test + Workers/LanguageManager):**
   - JVM-тест валідації всіх 5 `strings.xml` (ідентичність ключів, `<plurals>`, format args, відсутність порожніх значень і випадкової кирилиці в `en`/`de`/`es`, коректне XML-екранування).
   - Усунення `AppLanguageManager` скидання `Locale.setDefault`, `FlowersApplication.attachBaseContext`, `DailyReminderWorker` + `NotificationHelper` у 5 мовах.
2. **`P0.1-PR2` (`SettingsScreen` + `TodayScreen` + `PlantsListScreen`):**
   - Повна міграція `SettingsScreen`, `TodayScreen`, `PlantsListScreen` у `strings.xml` + `<plurals>`, видалення всіх `Locale("uk")`, ключі локалі в `remember`, оновлення тексту приватності в `SettingsScreen` (синхронізація з `PRIVACY_POLICY.md`).
3. **`P0.1-PR3` (`PlantDetailScreen` + `AddEditPlantScreen` + `CatalogScreen` + `PlantsViewModel`):**
   - Повна міграція карток деталей і додавання/редагування рослин, сумісний мапінг кімнат (`ROOM_ALL` + `Вітальня`), `320dp` + `fontScale 2.0` фікси (`FlowRow`/перенесення/ellipsis).
4. **`P0.1-PR4` (`PlantDiagnosisScreen` + `AiDisclaimer` + `AiReportButton` + `ChatViewModel` + `BackupSessionManager` / `ViewModel` / `StartupRecoveryCoordinator`):**
   - Міграція всіх UI-повідомлень діагностики, чату, помилок AI та резервного копіювання/SafeMode.
5. **`P0.1-PR5` (`AiPrompt` + `PlantChatContextBuilder` + фінальна верифікація 5 мов × 15 екранів):**
   - Локалізація `AiPrompt` за активною мовою застосунку; розширені Compose-тести `320dp` / `fontScale 2.0` у 5 мовах; ручна матриця на Samsung S24 Ultra (`RZCX326349A`) зі скриншотами `Settings`, `Today`, `My Plants`, `Plant Detail`, `Diagnosis` та `Chat` для кожної з 5 локалей.
