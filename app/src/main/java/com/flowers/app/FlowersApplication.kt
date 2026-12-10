package com.flowers.app

import android.app.Application
import android.content.Context
import androidx.room.withTransaction
import com.flowers.app.ui.settings.AppLanguageManager
import com.flowers.app.data.backup.BackupRestoreCoordinator
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.backup.RecoveryJournal
import com.flowers.app.data.image.ChatPhotoManager
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.local.RecoveryPlanStore
import java.io.File
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.data.remote.AndroidNetworkChecker
import com.flowers.app.data.report.AiReportRepository
import com.flowers.app.data.report.FirestoreReportSink
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.data.security.AppCheckHelper
import com.flowers.app.data.worker.NotificationHelper
import com.flowers.app.data.worker.ReminderScheduler
import com.flowers.app.ui.backup.BackupSessionManager
import com.flowers.app.ui.backup.StartupRecoveryCoordinator
import com.google.firebase.Firebase
import com.google.firebase.initialize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FlowersApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database by lazy { FlowersDatabase.getInstance(this) }
    val chatPhotoManager by lazy { ChatPhotoManager(this) }
    val repository by lazy {
        FlowersRepositoryImpl(
            plantDao = database.plantDao(),
            careEventDao = database.careEventDao(),
            catalogDao = database.catalogDao(),
            carePodDao = database.carePodDao(),
            context = this,
            chatMessageDao = database.chatMessageDao(),
            chatAttachmentDao = database.chatAttachmentDao(),
            chatPhotoManager = chatPhotoManager,
            recoveryPlanStore = recoveryPlanStore,
            transactionRunner = { block -> database.withTransaction { block() } }
        )
    }

    /** Скарги на відповіді ШІ (TASK-027); Firestore ініціалізується ліниво, лише при надсиланні. */
    val aiReportRepository by lazy { AiReportRepository(AndroidNetworkChecker(this), FirestoreReportSink()) }

    val recoveryPlanStore by lazy {
        RecoveryPlanStore(File(filesDir, "lia_recovery_plans.json"))
    }

    val backupRestoreCoordinator by lazy {
        BackupRestoreCoordinator(
            context = this,
            liveDbProvider = { database.openHelper.writableDatabase },
            liveDbFileProvider = { getDatabasePath(BackupRestoreCoordinator.DATABASE_FILE_NAME) },
            userPreferences = UserPreferences(this),
            lock = BackupRestoreLock.global,
            onDatabaseMutated = { database.invalidationTracker.refreshVersionsAsync() }
        )
    }

    val startupRecoveryCoordinator by lazy {
        StartupRecoveryCoordinator(
            scope = applicationScope,
            lock = BackupRestoreLock.global,
            recoverAction = { backupRestoreCoordinator.recoverPendingOperationIfNeeded() },
            onReadyBackgroundWork = { startReadyBackgroundWork() },
            stringProvider = { resId ->
                AppLanguageManager.wrapContextWithSavedLocale(this).getString(resId)
            }
        )
    }

    val backupSessionManager by lazy {
        BackupSessionManager(
            context = this,
            applicationScope = applicationScope,
            coordinatorProvider = { backupRestoreCoordinator },
            startupRecoveryCoordinator = startupRecoveryCoordinator
        )
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguageManager.wrapContextWithSavedLocale(base))
    }

    override fun onCreate() {
        super.onCreate()
        Firebase.initialize(this)
        AppCheckHelper.initAppCheck()
        NotificationHelper.createNotificationChannel(AppLanguageManager.wrapContextWithSavedLocale(this))
        // Без ANR: лише швидкий File.exists() на головному потоці; за наявності журналу
        // відновлення стартує асинхронно до автозаповнення Room та очищення фотографій.
        val hasPendingJournal = RecoveryJournal(noBackupFilesDir).hasPendingJournal()
        startupRecoveryCoordinator.onApplicationCreate(hasPendingJournal)
    }

    private fun startReadyBackgroundWork() {
        ReminderScheduler.syncSchedule(this, UserPreferences(this))
        scheduleBackgroundOrphanChatPhotoCleanup()
        scheduleOrphanBackupDirCleanup()
    }

    private fun scheduleOrphanBackupDirCleanup() {
        applicationScope.launch {
            runCatching {
                backupRestoreCoordinator.cleanupOrphanTempDirsWhenIdle()
            }.onFailure { e ->
                android.util.Log.w("FlowersApplication", "Orphan backup temp dir cleanup failed", e)
            }
        }
    }

    private fun scheduleBackgroundOrphanChatPhotoCleanup() {
        applicationScope.launch {
            runCatching {
                repository.cleanupOrphanChatPhotos()
            }.onFailure { e ->
                android.util.Log.w("FlowersApplication", "Orphan chat photo cleanup failed", e)
            }
        }
    }
}
