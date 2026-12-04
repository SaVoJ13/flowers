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

## 3. Залишкові ризики

1. **Історичні `content://` URI у `chat_attachments` під час Restore:**
   - Під час підготовки тесту Restore виявлено, що [SqliteSnapshotManager.kt](file:///c:/Users/cocro/Downloads/flowers/app/src/main/java/com/flowers/app/data/backup/SqliteSnapshotManager.kt) безпечно очищує `content://` у `null` для `plants.photoUri` та `care_events.photoUri`, але для `chat_attachments.filePath` (`NOT NULL`) викидає `BackupSnapshotException.SecurityViolation("Неприпустимий шлях вкладення чату у резервній копії: ...")`.
   - У межах PR №55 формат `.flwbak`, Room v5 і логіку `SqliteSnapshotManager` не змінювали; винесено як окремий залишковий ризик для можливого подальшого завдання.
2. **Фізичний пристрій:**
   - Samsung Galaxy S24 Ultra (`RZCX326349A`) не модифікувався і не використовувався в цих перевірках; уся перевірка Restore виконана виключно в ізольованому тестовому середовищі на емуляторі API 36.
3. **Базові обмеження на `main` (не регресії PR №55):**
   - Відомі 8 базових падінь `PlantChatComposeTest` на `main` із PR #49 та flakiness спільного прогону `SoilCheckAndNavigationComposeTest`.
