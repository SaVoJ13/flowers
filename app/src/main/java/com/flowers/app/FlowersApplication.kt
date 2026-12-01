package com.flowers.app

import android.app.Application
import androidx.room.withTransaction
import com.flowers.app.data.backup.BackupRestoreCoordinator
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.backup.RecoveryJournal
import com.flowers.app.data.image.ChatPhotoManager
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.data.remote.AndroidNetworkChecker
import com.flowers.app.data.report.AiReportRepository
import com.flowers.app.data.report.FirestoreReportSink
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.data.security.AppCheckHelper
import com.flowers.app.data.worker.NotificationHelper
import com.flowers.app.data.worker.ReminderScheduler
import com.google.firebase.Firebase
import com.google.firebase.initialize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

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
            transactionRunner = { block -> database.withTransaction { block() } }
        )
    }

    /** Скарги на відповіді ШІ (TASK-027); Firestore ініціалізується ліниво, лише при надсиланні. */
    val aiReportRepository by lazy { AiReportRepository(AndroidNetworkChecker(this), FirestoreReportSink()) }

    val backupRestoreCoordinator by lazy {
        BackupRestoreCoordinator(
            context = this,
            liveDbProvider = { database.openHelper.writableDatabase },
            liveDbFileProvider = { getDatabasePath(BackupRestoreCoordinator.DATABASE_FILE_NAME) },
            userPreferences = UserPreferences(this),
            lock = BackupRestoreLock.global
        )
    }

    override fun onCreate() {
        super.onCreate()
        Firebase.initialize(this)
        AppCheckHelper.initAppCheck()
        NotificationHelper.createNotificationChannel(this)
        // Обов'язково ДО фонового автозаповнення Room та очищення осиротілих фотографій
        runCrashRecoveryBeforeBackgroundWork()
        ReminderScheduler.syncSchedule(this, repository.userPreferences)
        scheduleBackgroundOrphanChatPhotoCleanup()
    }

    private fun runCrashRecoveryBeforeBackgroundWork() {
        if (!RecoveryJournal(noBackupFilesDir).hasPendingJournal()) {
            return
        }
        runBlocking(Dispatchers.IO) {
            runCatching {
                backupRestoreCoordinator.recoverPendingOperationIfNeeded()
            }.onFailure { e ->
                android.util.Log.e("FlowersApplication", "Crash recovery failed on startup", e)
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
