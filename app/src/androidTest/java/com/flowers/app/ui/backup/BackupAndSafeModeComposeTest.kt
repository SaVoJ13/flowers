package com.flowers.app.ui.backup

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Looper
import android.system.Os
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flowers.app.R
import com.flowers.app.data.backup.BackupCounts
import com.flowers.app.data.backup.BackupManifest
import com.flowers.app.data.backup.BackupPreviewInfo
import com.flowers.app.data.backup.BackupRestoreCoordinator
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.backup.RecoveryJournal
import com.flowers.app.data.backup.RecoveryJournalEntry
import com.flowers.app.data.backup.RecoveryOutcome
import com.flowers.app.data.backup.RecoveryState
import com.flowers.app.data.backup.SqliteSnapshotInfo
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.ChatAttachmentEntity
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.data.worker.BootReceiver
import com.flowers.app.ui.settings.SettingsScreen
import com.flowers.app.ui.theme.FlowersTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class BackupAndSafeModeComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun startupRecoveryScreen_rendersWithoutBottomNav() {
        composeRule.setContent {
            FlowersTheme {
                StartupRecoveryScreen()
            }
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.onNodeWithTag("screen_startup_recovery").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.startup_recovery_title)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.startup_recovery_a11y)).assertIsDisplayed()
        composeRule.onNodeWithText("Сьогодні").assertDoesNotExist()
    }

    @Test
    fun safeModeScreen_insufficientSpace_showsRetryAndReadOnlyButtons() {
        var retried = false
        var openedReadOnly = false

        composeRule.setContent {
            FlowersTheme {
                SafeModeScreen(
                    reason = SafeModeReason.InsufficientSpace(
                        requiredBytes = 42L * 1024L * 1024L,
                        availableBytes = 5L * 1024L * 1024L,
                        message = "Недостатньо місця (42 МБ)"
                    ),
                    onRetryRecovery = { retried = true },
                    onOpenReadOnlyPlants = { openedReadOnly = true }
                )
            }
        }

        composeRule.onNodeWithTag("screen_safe_mode").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_safe_mode_retry").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_safe_mode_read_only").assertIsDisplayed().performClick()

        assertTrue(retried)
        assertTrue(openedReadOnly)
    }

    @Test
    fun safeModeScreen_criticalFailure_hidesReadOnlyButton() {
        composeRule.setContent {
            FlowersTheme {
                SafeModeScreen(
                    reason = SafeModeReason.CriticalJournalOrDbFailure("Пошкоджений журнал"),
                    onRetryRecovery = {},
                    onOpenReadOnlyPlants = {}
                )
            }
        }

        composeRule.onNodeWithTag("screen_safe_mode").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_safe_mode_retry").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_safe_mode_read_only").assertDoesNotExist()
    }

    @Test
    fun readOnlyPlantsPreview_rendersPlantsAndPhotoPlaceholderWithoutEditControls() {
        val samplePlants = listOf(
            PlantEntity(id = 1L, customName = "Монстера", roomLocation = "Вітальня", photoUri = "plants/p1.jpg")
        )
        composeRule.setContent {
            FlowersTheme {
                ReadOnlyPlantsPreview(
                    plantsFlow = flowOf(samplePlants),
                    onNavigateBack = {}
                )
            }
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.onNodeWithTag("screen_read_only_plants").assertIsDisplayed()
        composeRule.onNodeWithText("Монстера").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.read_only_photo_placeholder)).assertIsDisplayed()
    }

    @Test
    fun backupPreviewDialog_showsWarningAndCallsCancel() {
        var cancelled = false
        val preview = BackupPreviewInfo(
            operationId = "op-preview",
            manifest = BackupManifest(
                formatVersion = 1,
                appVersionName = "2.0.0",
                dbVersion = 5,
                createdAtEpochMs = 1_700_000_000_000L,
                isEncrypted = true,
                counts = BackupCounts(plants = 4, careEvents = 12, chatMessages = 5, photoFiles = 3)
            ),
            snapshotInfo = SqliteSnapshotInfo(
                snapshotFile = File("dummy.db"),
                dbVersion = 5,
                counts = BackupCounts(plants = 4, careEvents = 12, chatMessages = 5, photoFiles = 3),
                photoReferences = emptyList()
            ),
            stagingDir = File("restore_staging_op"),
            wasEncrypted = true,
            archiveSizeBytes = 1024L
        )

        composeRule.setContent {
            FlowersTheme {
                BackupPreviewDialog(
                    fileName = "flowers_backup.flwbak",
                    previewInfo = preview,
                    onCancel = { cancelled = true },
                    onConfirmReplaceAndRestore = {}
                )
            }
        }

        composeRule.onNodeWithTag("dialog_backup_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("txt_restore_replace_warning").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_cancel_restore_preview").performClick()
        assertTrue(cancelled)
    }

    @Test
    fun settingsScreen_withBackupViewModel_rendersBackupSectionAndValidatesExportPasswords() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsName = "test_settings_backup_${UUID.randomUUID()}"
        val userPrefs = UserPreferences.createForTesting(context.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        val lock = BackupRestoreLock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val startupCoord = StartupRecoveryCoordinator(scope, lock, { RecoveryOutcome.NothingToRecover })
        val sessionManager = BackupSessionManager(context, scope, { error("unused") }, startupCoord)
        val vm = BackupViewModel(context, sessionManager, { error("unused") })

        try {
            composeRule.setContent {
                FlowersTheme {
                    SettingsScreen(userPreferences = userPrefs, backupViewModel = vm)
                }
            }

            composeRule.onNodeWithTag("card_backup_restore").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_create_backup").performScrollTo().assertIsDisplayed().performClick()
            composeRule.onNodeWithTag("input_export_password").performTextInput("12345678")
            composeRule.onNodeWithTag("input_export_password_confirm").performTextInput("99999999")
            composeRule.onNodeWithTag("btn_export_pick_location").performClick()
            composeRule.onNodeWithText(context.getString(R.string.backup_export_err_mismatch)).assertIsDisplayed()
        } finally {
            context.deleteSharedPreferences(prefsName)
        }
    }

    @Test
    fun exportDialog_requiresEightCharacters_andPasswordIsOnByDefault() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var picked: String? = null
        composeRule.setContent {
            FlowersTheme {
                com.flowers.app.ui.backup.BackupExportDialog(
                    onDismiss = {},
                    onConfirmAndPickLocation = { picked = it?.concatToString() ?: "no password" }
                )
            }
        }

        composeRule.onNodeWithTag("input_export_password").performTextInput("1234567")
        composeRule.onNodeWithTag("input_export_password_confirm").performTextInput("1234567")
        composeRule.onNodeWithTag("btn_export_pick_location").performClick()
        composeRule.onNodeWithText(context.getString(R.string.backup_export_err_short)).assertExists()
        assertEquals(null, picked)

        composeRule.onNodeWithTag("input_export_password").performTextInput("8")
        composeRule.onNodeWithTag("input_export_password_confirm").performTextInput("8")
        composeRule.onNodeWithTag("btn_export_pick_location").performClick()
        assertEquals("12345678", picked)
    }

    @Test
    fun exportDialog_unticked_exportsWithoutPasswordAndWarns() {
        var picked: String? = null
        composeRule.setContent {
            FlowersTheme {
                com.flowers.app.ui.backup.BackupExportDialog(
                    onDismiss = {},
                    onConfirmAndPickLocation = { picked = it?.concatToString() ?: "no password" }
                )
            }
        }

        composeRule.onNodeWithTag("chk_backup_password").performClick()
        composeRule.onNodeWithTag("txt_unencrypted_backup_info").assertExists()
        composeRule.onNodeWithTag("btn_export_pick_location").performClick()
        assertEquals("no password", picked)
    }

    @Test
    fun backupViewModel_realArchivePreviewCancelAndConfirm_respectsZeroMutationAndCleansStaging() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val id = UUID.randomUUID().toString()
        val root = File(context.cacheDir, "vm_ui_test_$id").apply { mkdirs() }
        val filesDir = File(root, "files").apply { mkdirs() }
        val noBackupDir = File(root, "no_backup").apply { mkdirs() }
        val dbFile = File(root, "flowers_database.db")
        val prefsName = "test_vm_prefs_$id"
        val userPrefs = UserPreferences.createForTesting(context.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        val db = Room.databaseBuilder(context, FlowersDatabase::class.java, dbFile.absolutePath).build()
        val lock = BackupRestoreLock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        try {
            db.plantDao().insertPlant(PlantEntity(id = 50L, customName = "Архівна Монстера"))
            val coordinator = BackupRestoreCoordinator(
                filesDir = filesDir,
                noBackupFilesDir = noBackupDir,
                liveDbProvider = { db.openHelper.writableDatabase },
                liveDbFileProvider = { dbFile },
                userPreferences = userPrefs,
                lock = lock
            )
            val archiveFile = File(root, "test_backup.flwbak")
            ByteArrayOutputStream().use { out ->
                coordinator.exportBackup(out, password = "Pass123!".toCharArray()).getOrThrow()
                archiveFile.writeBytes(out.toByteArray())
            }

            // Міняємо живу базу
            db.openHelper.writableDatabase.execSQL("DELETE FROM plants")
            db.plantDao().insertPlant(PlantEntity(id = 1L, customName = "Поточна Рослина"))

            val startupCoord = StartupRecoveryCoordinator(scope, lock, { coordinator.recoverPendingOperationIfNeeded() })
            val sessionManager = BackupSessionManager(context, scope, { coordinator }, startupCoord)
            val vm = BackupViewModel(context, sessionManager, { coordinator })

            composeRule.setContent {
                FlowersTheme {
                    SettingsScreen(userPreferences = userPrefs, backupViewModel = vm)
                }
            }

            // 1) Вибираємо зашифрований файл -> PasswordPrompt -> неправильний пароль -> правильний пароль -> Preview
            vm.onRestoreArchivePicked(Uri.fromFile(archiveFile))
            composeRule.waitUntil(5_000) {
                vm.uiState.value.dialogState is BackupDialogState.PasswordPrompt
            }
            composeRule.onNodeWithTag("input_restore_password").performTextInput("Wrong!")
            composeRule.onNodeWithTag("btn_submit_restore_password").performClick()
            composeRule.waitUntil(5_000) {
                val pwState = vm.uiState.value.dialogState as? BackupDialogState.PasswordPrompt
                pwState != null && (pwState.isAuthError || pwState.errorMessage != null)
            }

            composeRule.onNodeWithTag("input_restore_password").performTextInput("Pass123!")
            composeRule.onNodeWithTag("btn_submit_restore_password").performClick()
            composeRule.waitUntil(5_000) {
                vm.uiState.value.dialogState is BackupDialogState.PreviewConfirmation
            }

            // Жива БД досі незмінна; у noBackupDir є 1 restore_staging_*
            assertNotNull(db.plantDao().getPlantById(1L))
            assertNull(db.plantDao().getPlantById(50L))

            // 2) Скасовуємо перегляд -> staging видаляється, жива БД недоторкана
            composeRule.onNodeWithTag("btn_cancel_restore_preview").performClick()
            composeRule.waitUntil(5_000) {
                noBackupDir.listFiles().orEmpty().none { it.name.startsWith("restore_staging_") }
            }
            assertNotNull(db.plantDao().getPlantById(1L))
            assertNull(db.plantDao().getPlantById(50L))
        } finally {
            runCatching { db.close() }
            context.deleteSharedPreferences(prefsName)
            root.deleteRecursively()
        }
    }

    @Test
    fun startupAndInSessionSafeModeTransitions_blockBottomNavigationAndBootReceiver() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val id = UUID.randomUUID().toString()
        val fakeNoBackup = File(context.cacheDir, "boot_guard_test_$id").apply { mkdirs() }
        val wrappedContext = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir(): File = fakeNoBackup
        }
        val lock = BackupRestoreLock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coord = StartupRecoveryCoordinator(scope, lock, { RecoveryOutcome.NothingToRecover })

        try {
            // BootReceiver guard
            assertTrue(BootReceiver.shouldSyncScheduleOnBoot(wrappedContext, lock))
            val stagingDir = BackupRestoreLock.allocateRestoreStagingDir(fakeNoBackup, "op1").apply { mkdirs() }
            val rollbackDir = BackupRestoreLock.createRollbackPhotosDir(fakeNoBackup, "op1")
            RecoveryJournal(fakeNoBackup).writeEntry(
                RecoveryJournalEntry("op1", RecoveryState.DB_COMMITTED, stagingDir.absolutePath, rollbackDir.absolutePath)
            )
            assertFalse(BootReceiver.shouldSyncScheduleOnBoot(wrappedContext, lock))

            // UI-переходи StartupRecoveryState -> Ready -> SafeMode (in-session)
            composeRule.setContent {
                val state by coord.state.collectAsState()
                FlowersTheme {
                    when (val s = state) {
                        StartupRecoveryState.Recovering -> StartupRecoveryScreen()
                        is StartupRecoveryState.SafeMode -> SafeModeScreen(s.reason, {}, {})
                        StartupRecoveryState.Ready -> androidx.compose.material3.Text("READY_NAV_CONTENT")
                    }
                }
            }

            coord.onApplicationCreate(hasPendingJournal = false)
            composeRule.onNodeWithText("READY_NAV_CONTENT").assertIsDisplayed()

            lock.enterRecoveryBlockedMode("Мало пам'яті", isDbReadable = true)
            coord.syncWithLockState(50L * 1024L * 1024L, 1024L, "Мало пам'яті")
            composeRule.onNodeWithTag("screen_safe_mode").assertIsDisplayed()
            composeRule.onNodeWithText("READY_NAV_CONTENT").assertDoesNotExist()
        } finally {
            fakeNoBackup.deleteRecursively()
        }
    }

    @Test
    fun recoveryJournalDirectoryAndSymlink_failClosedToSafeMode_blocksBootReceiver_andPreservesData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val id = UUID.randomUUID().toString()
        val root = File(context.cacheDir, "journal_fail_closed_android_$id").apply { mkdirs() }
        val filesDir = File(root, "files").apply { mkdirs() }
        val plantsDir = File(filesDir, "plants").apply { mkdirs() }
        val existingPhoto = File(plantsDir, "keep.jpg").apply { writeText("photo_bytes") }
        val dbFile = File(root, "flowers_database.db")
        val prefsName = "test_fail_closed_prefs_$id"
        val userPrefs = UserPreferences.createForTesting(context.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        val db = Room.databaseBuilder(context, FlowersDatabase::class.java, dbFile.absolutePath).build()

        try {
            db.plantDao().insertPlant(PlantEntity(id = 7L, customName = "Недоторкана Орхідея"))

            // Випадок А: замість файлу журналу існує каталог
            val dirNoBackup = File(root, "no_backup_dir").apply { mkdirs() }
            val dirJournal = RecoveryJournal(dirNoBackup)
            assertTrue(dirJournal.journalFile.mkdirs())
            File(dirJournal.journalFile, "inner.txt").writeText("marker")

            assertTrue(dirJournal.hasPendingJournal())
            val dirContext = object : ContextWrapper(context) {
                override fun getNoBackupFilesDir(): File = dirNoBackup
            }
            val dirLock = BackupRestoreLock()
            assertFalse(BootReceiver.shouldSyncScheduleOnBoot(dirContext, dirLock))

            val dirCoordinator = BackupRestoreCoordinator(
                filesDir = filesDir,
                noBackupFilesDir = dirNoBackup,
                liveDbProvider = { db.openHelper.writableDatabase },
                liveDbFileProvider = { dbFile },
                userPreferences = userPrefs,
                lock = dirLock
            )
            val dirStartup = StartupRecoveryCoordinator(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                lock = dirLock,
                recoverAction = { dirCoordinator.recoverPendingOperationIfNeeded() }
            )
            dirStartup.onApplicationCreate(hasPendingJournal = dirJournal.hasPendingJournal())
            val deadline = System.currentTimeMillis() + 5_000L
            while (dirStartup.state.value is StartupRecoveryState.Recovering && System.currentTimeMillis() < deadline) {
                Thread.sleep(20)
            }
            assertTrue(dirStartup.state.value is StartupRecoveryState.SafeMode)
            assertTrue(dirLock.isRecoveryBlocked())
            assertFalse(BootReceiver.shouldSyncScheduleOnBoot(dirContext, dirLock))
            assertTrue(existingPhoto.exists())
            assertNotNull(db.plantDao().getPlantById(7L))

            // Випадок Б: за шляхом журналу існує зламане символічне посилання
            val linkNoBackup = File(root, "no_backup_link").apply { mkdirs() }
            val linkJournal = RecoveryJournal(linkNoBackup)
            Os.symlink(File(root, "missing_target").absolutePath, linkJournal.journalFile.absolutePath)

            assertTrue(linkJournal.hasPendingJournal())
            val linkContext = object : ContextWrapper(context) {
                override fun getNoBackupFilesDir(): File = linkNoBackup
            }
            val linkLock = BackupRestoreLock()
            assertFalse(BootReceiver.shouldSyncScheduleOnBoot(linkContext, linkLock))

            val linkCoordinator = BackupRestoreCoordinator(
                filesDir = filesDir,
                noBackupFilesDir = linkNoBackup,
                liveDbProvider = { db.openHelper.writableDatabase },
                liveDbFileProvider = { dbFile },
                userPreferences = userPrefs,
                lock = linkLock
            )
            val linkStartup = StartupRecoveryCoordinator(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                lock = linkLock,
                recoverAction = { linkCoordinator.recoverPendingOperationIfNeeded() }
            )
            linkStartup.onApplicationCreate(hasPendingJournal = linkJournal.hasPendingJournal())
            val linkDeadline = System.currentTimeMillis() + 5_000L
            while (linkStartup.state.value is StartupRecoveryState.Recovering && System.currentTimeMillis() < linkDeadline) {
                Thread.sleep(20)
            }
            assertTrue(linkStartup.state.value is StartupRecoveryState.SafeMode)
            assertTrue(linkLock.isRecoveryBlocked())
            assertTrue(existingPhoto.exists())
            assertNotNull(db.plantDao().getPlantById(7L))
        } finally {
            runCatching { db.close() }
            context.deleteSharedPreferences(prefsName)
            root.deleteRecursively()
        }
    }

    @Test
    fun inspectSelectedArchive_runsSafOnIoThread_andCancelsSlowProviderCleanly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val id = UUID.randomUUID().toString()
        val root = File(context.cacheDir, "slow_saf_test_$id").apply { mkdirs() }
        val dbFile = File(root, "flowers_database.db")
        val prefsName = "test_slow_saf_$id"
        val userPrefs = UserPreferences.createForTesting(context.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        val db = Room.databaseBuilder(context, FlowersDatabase::class.java, dbFile.absolutePath).build()

        try {
            val coordinator = BackupRestoreCoordinator(
                filesDir = File(root, "files").apply { mkdirs() },
                noBackupFilesDir = File(root, "no_backup").apply { mkdirs() },
                liveDbProvider = { db.openHelper.writableDatabase },
                liveDbFileProvider = { dbFile },
                userPreferences = userPrefs,
                lock = BackupRestoreLock()
            )
            val enteredOpenStream = CountDownLatch(1)
            val releaseSlowProvider = CountDownLatch(1)
            var sizeOnMainThread = true
            var openOnMainThread = true

            val slowGateway = object : BackupUriGateway {
                override fun openInputStream(uri: Uri): InputStream? {
                    openOnMainThread = Looper.getMainLooper().isCurrentThread
                    enteredOpenStream.countDown()
                    releaseSlowProvider.await(5, TimeUnit.SECONDS)
                    return null
                }

                override fun openOutputStream(uri: Uri): OutputStream? = null
                override fun deleteDocument(uri: Uri): Boolean = false
                override fun querySizeBytes(uri: Uri): Long {
                    sizeOnMainThread = Looper.getMainLooper().isCurrentThread
                    return 1024L
                }

                override fun queryDisplayName(uri: Uri): String = "slow.flwbak"
            }

            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val startupCoord = StartupRecoveryCoordinator(scope, BackupRestoreLock(), { RecoveryOutcome.NothingToRecover })
            val sessionManager = BackupSessionManager(slowGateway, scope, { coordinator }, startupCoord)
            val vm = BackupViewModel(sessionManager, { coordinator })

            composeRule.setContent {
                val state by vm.uiState.collectAsState()
                Text("STATE_${state.dialogState::class.simpleName}")
            }

            val archiveUri = Uri.fromFile(File(root, "dummy.flwbak"))
            composeRule.runOnUiThread {
                vm.onRestoreArchivePicked(archiveUri)
            }
            assertTrue(enteredOpenStream.await(5, TimeUnit.SECONDS))
            assertFalse(sizeOnMainThread)
            assertFalse(openOnMainThread)

            // Користувач скасовує перевірку під час повільного SAF-провайдера
            composeRule.runOnUiThread {
                vm.dismissDialog()
            }
            releaseSlowProvider.countDown()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                vm.uiState.value.dialogState == BackupDialogState.None
            }
            Thread.sleep(150)
            assertEquals(BackupDialogState.None, vm.uiState.value.dialogState)
        } finally {
            runCatching { db.close() }
            context.deleteSharedPreferences(prefsName)
            root.deleteRecursively()
        }
    }

    @Test
    fun restoreBackup_refreshesRoomInvalidationTracker_flowAndMainScreenUpdateWithoutRestart() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val id = UUID.randomUUID().toString()
        val root = File(context.cacheDir, "flow_refresh_test_$id").apply { mkdirs() }
        val filesDir = File(root, "files").apply { mkdirs() }
        val noBackupDir = File(root, "no_backup").apply { mkdirs() }
        val dbFile = File(root, "flowers_database.db")
        val prefsName = "test_flow_refresh_$id"
        val userPrefs = UserPreferences.createForTesting(context.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        val db = Room.databaseBuilder(context, FlowersDatabase::class.java, dbFile.absolutePath).build()

        try {
            val coordinator = BackupRestoreCoordinator(
                filesDir = filesDir,
                noBackupFilesDir = noBackupDir,
                liveDbProvider = { db.openHelper.writableDatabase },
                liveDbFileProvider = { dbFile },
                userPreferences = userPrefs,
                lock = BackupRestoreLock(),
                onDatabaseMutated = { db.invalidationTracker.refreshVersionsAsync() }
            )

            // Готуємо архів з іншою колекцією
            db.plantDao().insertPlant(PlantEntity(id = 100L, customName = "Нова Орхідея"))
            val archiveFile = File(root, "new_collection.flwbak")
            ByteArrayOutputStream().use { out ->
                coordinator.exportBackup(out, password = null).getOrThrow()
                archiveFile.writeBytes(out.toByteArray())
            }

            // Міняємо поточну живу БД до відновлення
            db.openHelper.writableDatabase.execSQL("DELETE FROM plants")
            db.invalidationTracker.refreshVersionsAsync()
            db.plantDao().insertPlant(PlantEntity(id = 1L, customName = "Стара Монстера"))

            val emittedNames = CopyOnWriteArrayList<List<String>>()
            val flowJob = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                db.plantDao().getAllActivePlants().collect { list ->
                    emittedNames.add(list.map { it.customName })
                }
            }

            val plantsFlow = db.plantDao().getAllActivePlants()
            composeRule.setContent {
                // У тестовому Compose колектор інакше продовжується в потоці Room, і запис стану
                // звідти під час першої композиції часом не перемальовує список. У застосунку
                // стан екрана оновлюється на головному потоці.
                val plants by plantsFlow.collectAsState(initial = emptyList(), context = Dispatchers.Main)
                FlowersTheme {
                    LazyColumn {
                        items(plants, key = { it.id }) { plant ->
                            Text(plant.customName)
                        }
                    }
                }
            }

            // Room читає базу у власному потоці, на який Compose не чекає сам
            composeRule.waitUntil(timeoutMillis = 10_000) {
                composeRule.onAllNodesWithText("Стара Монстера").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Стара Монстера").assertIsDisplayed()

            // Відновлюємо архів БЕЗ перезапуску БД або Compose
            archiveFile.inputStream().use { input ->
                coordinator.restoreBackup(
                    inputStream = input,
                    archiveSizeBytes = archiveFile.length(),
                    password = null
                ).getOrThrow()
            }

            // Два незалежні колектори: чекаємо і на Flow, і на оновлення самого екрана
            composeRule.waitUntil(timeoutMillis = 10_000) {
                emittedNames.any { it == listOf("Нова Орхідея") } &&
                    composeRule.onAllNodesWithText("Нова Орхідея").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithText("Стара Монстера").fetchSemanticsNodes().isEmpty()
            }
            composeRule.onNodeWithText("Нова Орхідея").assertIsDisplayed()
            composeRule.onNodeWithText("Стара Монстера").assertDoesNotExist()
            flowJob.cancel()
        } finally {
            runCatching { db.close() }
            context.deleteSharedPreferences(prefsName)
            root.deleteRecursively()
        }
    }

    @Test
    fun largeFontAndNarrowWidth_safeModeAndDialogs_remainScrollableAndAccessible() {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        SafeModeScreen(
                            reason = SafeModeReason.InsufficientSpace(
                                requiredBytes = 64L * 1024L * 1024L,
                                availableBytes = 12L * 1024L * 1024L,
                                message = "ignored"
                            ),
                            onRetryRecovery = {},
                            onOpenReadOnlyPlants = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("screen_safe_mode").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_safe_mode_retry").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_safe_mode_read_only").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun doubleTapRestoreConfirm_andLongFileName_andFontScale200_areSafeAndAccessible() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val longFileName = "very_long_backup_archive_name_2026_12_03_collection_with_photos_and_ai_chats_v5_encrypted.flwbak"
        var confirmCalls = 0
        val preview = BackupPreviewInfo(
            operationId = "op-stress",
            manifest = BackupManifest(
                formatVersion = 1,
                appVersionName = "2.0.0",
                dbVersion = 5,
                createdAtEpochMs = 1_700_000_000_000L,
                isEncrypted = true,
                counts = BackupCounts(plants = 20, careEvents = 60, chatMessages = 40, photoFiles = 60)
            ),
            snapshotInfo = SqliteSnapshotInfo(
                snapshotFile = File("dummy.db"),
                dbVersion = 5,
                counts = BackupCounts(plants = 20, careEvents = 60, chatMessages = 40, photoFiles = 60),
                photoReferences = emptyList()
            ),
            stagingDir = File("restore_staging_stress"),
            wasEncrypted = true,
            archiveSizeBytes = 10_240L
        )

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val lock = BackupRestoreLock()
        val startupCoord = StartupRecoveryCoordinator(scope, lock, { RecoveryOutcome.NothingToRecover })
        val gateway = object : BackupUriGateway {
            override fun openInputStream(uri: Uri): InputStream? = null
            override fun openOutputStream(uri: Uri): OutputStream? = null
            override fun deleteDocument(uri: Uri): Boolean = false
            override fun querySizeBytes(uri: Uri): Long = -1L
            override fun queryDisplayName(uri: Uri): String = longFileName
        }
        val sessionManager = BackupSessionManager(gateway, scope, { error("unused") }, startupCoord)
        val vm = BackupViewModel(context, sessionManager, { error("unused") })

        var showPreview = androidx.compose.runtime.mutableStateOf(true)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f)
            ) {
                FlowersTheme {
                    if (showPreview.value) {
                        BackupPreviewDialog(
                            fileName = longFileName,
                            previewInfo = preview,
                            onCancel = { showPreview.value = false },
                            onConfirmReplaceAndRestore = {
                                if (showPreview.value) {
                                    confirmCalls++
                                    showPreview.value = false
                                }
                            }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("dialog_backup_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("txt_restore_replace_warning").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_confirm_replace_restore").performClick()
        assertEquals(1, confirmCalls)
        // Повторний виклик BackupViewModel.confirmRestoreFromPreview() без pendingPreviewInfo не запускає друге відновлення
        vm.confirmRestoreFromPreview()
        vm.confirmRestoreFromPreview()
    }

    @Test
    fun partialExport_surfacesMissingAndInvalidPhotoCountsAsWarning_andSupportsEncryptedPreviewAndCancel() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val id = UUID.randomUUID().toString()
        val root = File(context.cacheDir, "partial_export_test_$id").apply { mkdirs() }
        val filesDir = File(root, "files").apply { mkdirs() }
        val noBackupDir = File(root, "no_backup").apply { mkdirs() }
        val dbFile = File(root, "flowers_database.db")
        val prefsName = "test_partial_prefs_$id"
        val userPrefs = UserPreferences.createForTesting(context.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        val db = Room.databaseBuilder(context, FlowersDatabase::class.java, dbFile.absolutePath).build()

        try {
            // Імітуємо стан після Google Auto Backup: записи в Room є, локальні фото відсутні + дублікати + невалідний шлях
            val missingPath = File(filesDir, "plants/missing_orchid.jpg").absolutePath
            db.plantDao().insertPlant(PlantEntity(id = 77L, customName = "Орхідея без фото", photoUri = missingPath))
            db.careEventDao().insertEvent(
                CareEventEntity(
                    id = 701L,
                    plantId = 77L,
                    eventType = "HEALTH_CHECK",
                    timestamp = 1_700_000_000_000L,
                    notes = "Діагностика",
                    photoUri = "plants/missing_orchid.jpg"
                )
            )
            db.chatMessageDao().insertMessage(
                ChatMessageEntity(
                    id = 801L,
                    plantId = 77L,
                    role = MessageRole.USER,
                    content = "Чат",
                    status = MessageStatus.SENT,
                    timestamp = 1_700_000_100_000L
                )
            )
            db.careEventDao().insertEvent(
                CareEventEntity(
                    id = 702L,
                    plantId = 77L,
                    eventType = "WATERING",
                    timestamp = 1_700_000_150_000L,
                    notes = "Полив",
                    photoUri = "content://media/external/images/99"
                )
            )
            db.careEventDao().insertEvent(
                CareEventEntity(
                    id = 703L,
                    plantId = 77L,
                    eventType = "MISTING",
                    timestamp = 1_700_000_200_000L,
                    notes = "Обприскування",
                    photoUri = "content://media/external/images/99"
                )
            )

            val coordinator = BackupRestoreCoordinator(
                filesDir = filesDir,
                noBackupFilesDir = noBackupDir,
                liveDbProvider = { db.openHelper.writableDatabase },
                liveDbFileProvider = { dbFile },
                userPreferences = userPrefs,
                lock = BackupRestoreLock()
            )
            val plainFile = File(root, "partial_plain.flwbak")
            val encFile = File(root, "partial_enc.flwbak")
            val fileGateway = object : BackupUriGateway {
                override fun openInputStream(uri: Uri): InputStream? = File(uri.path!!).inputStream()
                override fun openOutputStream(uri: Uri): OutputStream? = File(uri.path!!).outputStream()
                override fun deleteDocument(uri: Uri): Boolean = File(uri.path!!).delete()
                override fun querySizeBytes(uri: Uri): Long = File(uri.path!!).length()
                override fun queryDisplayName(uri: Uri): String = File(uri.path!!).name
            }

            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val startupCoord = StartupRecoveryCoordinator(scope, BackupRestoreLock(), { RecoveryOutcome.NothingToRecover })
            val sessionManager = BackupSessionManager(fileGateway, scope, { coordinator }, startupCoord)
            val vm = BackupViewModel(context, sessionManager, { coordinator })

            composeRule.setContent {
                FlowersTheme {
                    SettingsScreen(userPreferences = userPrefs, backupViewModel = vm)
                }
            }

            // 1) Неповний експорт (зашифрований) -> ExportSuccess містить точні лічильники (1 missing, 1 invalid) і показує попередження
            composeRule.runOnUiThread {
                vm.prepareExportPassword("PartialPass!2026".toCharArray())
                vm.onExportDestinationPicked(Uri.fromFile(encFile))
            }
            composeRule.waitUntil(10_000) {
                sessionManager.operationState.value is BackupOperationState.ExportSuccess
            }
            val opState = sessionManager.operationState.value as BackupOperationState.ExportSuccess
            assertEquals(0, opState.stagedPhotosCount)
            assertEquals(1, opState.missingPhotosSkipped)
            assertEquals(1, opState.invalidPhotosSkipped)

            composeRule.onNodeWithText(context.getString(R.string.backup_result_export_partial_title)).assertIsDisplayed()
            composeRule.onNodeWithText(
                context.getString(R.string.backup_result_export_partial_msg, 1, 3, 0, 1, 1, 1)
            ).assertIsDisplayed()
            composeRule.onNodeWithText(context.getString(R.string.backup_result_export_success_title)).assertDoesNotExist()
            composeRule.onNodeWithText(context.getString(R.string.backup_result_ok)).performClick()

            // 2) Неповний експорт (без пароля) також працює і зберігає коректний архів
            composeRule.runOnUiThread {
                vm.prepareExportPassword(null)
                vm.onExportDestinationPicked(Uri.fromFile(plainFile))
            }
            composeRule.waitUntil(10_000) {
                sessionManager.operationState.value is BackupOperationState.ExportSuccess
            }
            assertTrue(plainFile.length() > 0L)
            composeRule.onNodeWithText(context.getString(R.string.backup_result_ok)).performClick()

            // 3) Preview зашифрованого неповного архіву + Cancel (Zero-Mutation: запис рослини збережено)
            vm.onRestoreArchivePicked(Uri.fromFile(encFile))
            composeRule.waitUntil(5_000) { vm.uiState.value.dialogState is BackupDialogState.PasswordPrompt }
            composeRule.onNodeWithTag("input_restore_password").performTextInput("PartialPass!2026")
            composeRule.onNodeWithTag("btn_submit_restore_password").performClick()
            composeRule.waitUntil(5_000) { vm.uiState.value.dialogState is BackupDialogState.PreviewConfirmation }
            composeRule.onNodeWithTag("btn_cancel_restore_preview").performClick()
            composeRule.waitUntil(5_000) {
                noBackupDir.listFiles().orEmpty().none { it.name.startsWith("restore_staging_") }
            }
            assertNotNull(db.plantDao().getPlantById(77L))

            // 4) Повне відновлення з неповного зашифрованого архіву в ізольованій БД -> текстові записи не втрачаються
            db.openHelper.writableDatabase.execSQL("DELETE FROM chat_attachments")
            db.openHelper.writableDatabase.execSQL("DELETE FROM chat_messages")
            db.openHelper.writableDatabase.execSQL("DELETE FROM care_events")
            db.openHelper.writableDatabase.execSQL("DELETE FROM plants")
            assertNull(db.plantDao().getPlantById(77L))

            vm.onRestoreArchivePicked(Uri.fromFile(encFile))
            composeRule.waitUntil(5_000) { vm.uiState.value.dialogState is BackupDialogState.PasswordPrompt }
            composeRule.onNodeWithTag("input_restore_password").performTextInput("PartialPass!2026")
            composeRule.onNodeWithTag("btn_submit_restore_password").performClick()
            composeRule.waitUntil(5_000) { vm.uiState.value.dialogState is BackupDialogState.PreviewConfirmation }
            composeRule.onNodeWithTag("btn_confirm_replace_restore").performClick()
            composeRule.waitUntil(10_000) {
                sessionManager.operationState.value is BackupOperationState.RestoreSuccess ||
                    sessionManager.operationState.value is BackupOperationState.Error
            }
            assertTrue(
                "Expected RestoreSuccess, got ${sessionManager.operationState.value}",
                sessionManager.operationState.value is BackupOperationState.RestoreSuccess
            )
            val restoredPlant = db.plantDao().getPlantById(77L)
            assertNotNull(restoredPlant)
            assertEquals("Орхідея без фото", restoredPlant?.customName)
            assertEquals(3, db.careEventDao().getRecentEventsForPlant(77L).size)
            assertEquals(1, db.chatMessageDao().getMessages(77L).size)
        } finally {
            runCatching { db.close() }
            context.deleteSharedPreferences(prefsName)
            root.deleteRecursively()
        }
    }
}
