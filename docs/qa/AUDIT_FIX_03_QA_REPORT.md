# AUDIT-FIX-03 — QA-звіт (PR №55)

- **Гілка:** `fix/audit-03-backup-integrity`
- **PR:** `#55`
- **Перевірений SHA коду й тестів:** `dcf42d4fd0c78096762691d10a191879ca4784e9`
- **Бюджет:** `0 PLN`
- **Статус злиття:** Не злито в `main` (очікує окремого дозволу Власника)

## 1. Перевірені виправлення

1. **Контраст іконки `Icons.Default.Warning` у `BackupResultDialog` ([BackupDialogs.kt](file:///c:/Users/cocro/Downloads/flowers/app/src/main/java/com/flowers/app/ui/backup/BackupDialogs.kt)):**
   - У світлій темі (`surface.luminance() >= 0.5f`) застосовано `Color(0xFF9E5200)` (відносна яскравість ~0.132; контраст ~5.77:1 на `#FFFFFF` та >= 4.67:1 на світлому M3-діалозі `#ECE6F0`, що перевищує поріг WCAG AA для нетекстових елементів >= 3:1).
   - У темній темі (`surface.luminance() < 0.5f`) використано `AccentAmber` (`0xFFFFA000`; контраст > 6:1 на `SurfaceDark = #222521` та `#2B2930`).

2. **Відображення обох лічильників пропущених фото в UI-діалозі ([BackupAndSafeModeComposeTest.kt](file:///c:/Users/cocro/Downloads/flowers/app/src/androidTest/java/com/flowers/app/ui/backup/BackupAndSafeModeComposeTest.kt)):**
   - Тест `partialExport_surfacesMissingAndInvalidPhotoCountsAsWarning_andSupportsEncryptedPreviewAndCancel` перевіряє:
     - точність `BackupOperationState.ExportSuccess` (`stagedPhotosCount == 0`, `missingPhotosSkipped == 1`, `invalidPhotosSkipped == 1`, дедуплікація повторюваних посилань);
     - фактичне відображення заголовка `backup_result_export_partial_title` і повного відформатованого тексту `backup_result_export_partial_msg` з обома лічильниками (`1` відсутнє фото, `1` некоректний шлях, `1` рослина, `3` події догляду, `1` повідомлення AI-чату, `0` фото в копії).

3. **Restore створеного неповного `.flwbak` в ізольованому тестовому середовищі:**
   - У межах того самого тесту після очищення таблиць ізольованої тестової БД виконано повний цикл `onRestoreArchivePicked` -> `PasswordPrompt` -> `PreviewConfirmation` -> `btn_confirm_replace_restore` із зашифрованого неповного архіву `partial_enc.flwbak`.
   - Підтверджено перехід у `BackupOperationState.RestoreSuccess` без втрати текстових записів:
     - `PlantEntity(id = 77L, customName = "Орхідея без фото")` збережено;
     - усі `3` записи `CareEventEntity` збережено;
     - запис `ChatMessageEntity(id = 801L)` збережено.

## 2. Результати автоматизованих перевірок (на SHA `dcf42d4fd0c78096762691d10a191879ca4784e9`)

| Перевірка | Команда / середовище | Результат |
|---|---|---|
| JVM Unit Tests | `./gradlew testDebugUnitTest --no-daemon` | **456/456 PASS** (0 failed, 0 errors, 0 skipped) |
| Release Bundle | `./gradlew bundleRelease --no-daemon` | **BUILD SUCCESSFUL** |
| Android Instrumented Tests | `connectedDebugAndroidTest` на `small_phone(AVD)` API 36 (`emulator-5554`): `RoomBackupRestoreInstrumentedTest`, `BackupAndSafeModeComposeTest`, `SettingsScreenComposeTest` | **33/33 PASS** (0 failed, 0 skipped) |

## 3. Фізичне тестування на Samsung Galaxy S24 Ultra (Device UI Gate)

- **Пристрій:** Samsung Galaxy S24 Ultra (`SM_S928B`, `RZCX326349A`)
- **Перевірений HEAD PR №55 під час Device Gate:** `b23ac337f8c10d9849d6a1b038fa1a82ff1d19ba` (код і тести: `dcf42d4fd0c78096762691d10a191879ca4784e9`)
- **Встановлений APK:** `app/build/outputs/apk/debug/app-debug.apk`
  - **SHA-256 файлу APK:** `EBD46FD47DEF327667C14EC2817B82567D57E4272B533D9328D3EFD61C4FE152`
  - **Підпис APK (`apksigner`):** `CN=Android Debug`, SHA-256 `4170d604c7741cfdee1e2aea5010263604798c0d9bb75bd44300ed0cd0e19d17` (100% збіг із попереднім встановленням)
  - **Спосіб оновлення:** `adb install -r` поверх наявного без видалення даних (`Performing Streamed Install -> Success`)
- **Збереження поточних даних до оновлення:**
  - Повний архів `databases`, `files`, `shared_prefs` через `run-as com.savoj.flowers`: `s24_app_data.tar` (`374 536` байтів, SHA-256 `0243ACCEDC01D81EE3158E96FA174799E33FA11945249BE5B5142B2AD3A60095`, перевірено `tar -tf`).
- **Перевірка часткового експорту та точність лічильників:**
  - Фактичний стан БД `flowers_database.db` на S24 Ultra: `3` рослини, `5` подій догляду, `22` повідомлення AI-чату, `5` унікальних валідних шляхів фото (`1` у `plants`, `3` у `care_events`, `1` у `chat_attachments`), відсутніх на диску.
  - Попереджувальний діалог «Резервну копію створено частково» відобразив точні значення: `Рослин: 3`, `Подій догляду: 5`, `Фотографій у копії: 0`, `Повідомлень AI-чату: 22`, `Відсутніх фото пропущено: 5`, `Некоректних шляхів пропущено: 0`.
  - Restore на S24 Ultra не виконувався; тимчасовий архів у `Download` видалено.
- **Скриншоти діалогу на пристрої (обидві теми, без перекриттів):**
  - Темна тема: [01_partial_export_dialog_dark.png](file:///c:/Users/cocro/Downloads/flowers/docs/qa/audit-fix-03/01_partial_export_dialog_dark.png) (`SHA-256: 92A32DFC7520C27FE321954BCC1C79A75F535923647E40149308863ACF47A0BA`)
  - Світла тема: [02_partial_export_dialog_light.png](file:///c:/Users/cocro/Downloads/flowers/docs/qa/audit-fix-03/02_partial_export_dialog_light.png) (`SHA-256: C856C4F5697E2B1FB641FCD591BE0E7B42CE0A00C6E894F9A575DCD53FC40751`)
- **Незалежний QA-висновок (`bce35deb-e166-4fd8-950d-7a3a27b22018`):** **`GO`** — підтверджено збіг усіх лічильників із read-only запитом до `flowers_database.db`, читабельність і контрастність іконки `Warning` в обох темах, чистоту робочого дерева на `b23ac337f8c10d9849d6a1b038fa1a82ff1d19ba`.

## 4. Залишкові ризики

1. **`AUDIT-FIX-04` — Історичні `content://` URI у `chat_attachments` під час Restore:**
   - Під час підготовки тесту Restore виявлено, що [SqliteSnapshotManager.kt](file:///c:/Users/cocro/Downloads/flowers/app/src/main/java/com/flowers/app/data/backup/SqliteSnapshotManager.kt) безпечно очищує `content://` у `null` для `plants.photoUri` та `care_events.photoUri`, але для `chat_attachments.filePath` (`NOT NULL`) викидає `BackupSnapshotException.SecurityViolation("Неприпустимий шлях вкладення чату у резервній копії: ...")`.
   - Реальні дані S24 Ultra цей ризик не зачіпає (`chat_attachments` містить локальний шлях `chat_photos/plant_4/...`). У межах PR №55 формат `.flwbak`, Room v5 і логіку `SqliteSnapshotManager` не змінювали; винесено як окреме завдання `AUDIT-FIX-04`.
2. **Базові обмеження на `main` (не регресії PR №55):**
   - Відомі 8 базових падінь `PlantChatComposeTest` на `main` із PR #49 та flakiness спільного прогону `SoilCheckAndNavigationComposeTest`.
