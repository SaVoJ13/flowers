package com.flowers.app

import android.app.Application
import android.content.Context
import androidx.room.withTransaction
import com.flowers.app.ui.settings.AppLanguageManager
import com.flowers.app.data.backup.BackupRestoreCoordinator
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.backup.RecoveryJournal
import com.flowers.app.data.image.CameraCacheCleaner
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
import com.flowers.app.data.worker.RecoveryStepReminders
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
    val liaCostLedger by lazy {
        com.flowers.app.data.analytics.LiaCostLedger(File(noBackupFilesDir, "lia_costs.csv"))
    }

    private val repositoryDelegate = lazy {
        FlowersRepositoryImpl(
            plantDao = database.plantDao(),
            careEventDao = database.careEventDao(),
            catalogDao = database.catalogDao(),
            carePodDao = database.carePodDao(),
            context = this,
            geminiPlantService = com.flowers.app.data.remote.GeminiPlantService(
                catalogDao = database.catalogDao(),
                carePodDao = database.carePodDao(),
                networkChecker = AndroidNetworkChecker(this),
                languageProvider = { AppLanguageManager.getActiveLanguageTag(this) },
                costLedger = liaCostLedger,
                server = if (BuildConfig.LIA_SERVER) com.flowers.app.data.remote.ServerLiaGateway() else null
            ),
            chatMessageDao = database.chatMessageDao(),
            chatAttachmentDao = database.chatAttachmentDao(),
            chatPhotoManager = chatPhotoManager,
            recoveryPlanStore = recoveryPlanStore,
            dossierStore = dossierStore,
            transactionRunner = { block -> database.withTransaction { block() } }
        )
    }
    val repository by repositoryDelegate

    /** Скарги на відповіді ШІ (TASK-027); Firestore ініціалізується ліниво, лише при надсиланні. */
    val aiReportRepository by lazy { AiReportRepository(AndroidNetworkChecker(this), FirestoreReportSink()) }

    val dossierStore by lazy {
        com.flowers.app.data.local.PlantDossierStore(File(filesDir, "lia_dossier.json"))
    }

    val liaTopicMemory by lazy {
        com.flowers.app.data.local.LiaTopicMemory(getSharedPreferences("lia_topics", Context.MODE_PRIVATE))
    }

    val recoveryPlanStore by lazy {
        RecoveryPlanStore(
            File(filesDir, "lia_recovery_plans.json"),
            activePlants = database.plantDao().getAllActivePlants(),
            onPlanCompleted = ::journalFinishedPlan
        )
    }

    val backupRestoreCoordinator by lazy {
        BackupRestoreCoordinator(
            context = this,
            liveDbProvider = { database.openHelper.writableDatabase },
            liveDbFileProvider = { getDatabasePath(BackupRestoreCoordinator.DATABASE_FILE_NAME) },
            userPreferences = UserPreferences(this),
            lock = BackupRestoreLock.global,
            onDatabaseMutated = {
                // Не створюємо репозиторій лише заради цього: новий і так не має позначок видалення.
                if (repositoryDelegate.isInitialized()) repository.onDatabaseReplaced()
                database.invalidationTracker.refreshVersionsAsync()
            },
            beforeDatabaseRestore = { bindLegacyRecoveryPlans() },
            detachUnboundPlansAfterInterruptedRestore = { recoveryPlanStore.bindLegacyPlans(emptyMap()) },
            exportRecoveryPlans = { recoveryPlanStore.exportForBackup() },
            restoreRecoveryPlans = { recoveryPlanStore.restoreFromBackup(it) },
            exportDossier = { dossierStore.exportForBackup() },
            restoreDossier = { dossierStore.restoreFromBackup(it) }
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
        // Вибір моделі існує лише для порівняння в debug; у релізі збережене значення ігноруємо.
        if (BuildConfig.DEBUG) {
            com.flowers.app.data.remote.GeminiModelChoice.select(UserPreferences(this).aiModel)
        }
        applicationScope.launch { CameraCacheCleaner.sweep(cacheDir) }
        AppCheckHelper.initAppCheck()
        NotificationHelper.createNotificationChannel(AppLanguageManager.wrapContextWithSavedLocale(this))
        // Без ANR: лише швидкий File.exists() на головному потоці; за наявності журналу
        // відновлення стартує асинхронно до автозаповнення Room та очищення фотографій.
        val hasPendingJournal = RecoveryJournal(noBackupFilesDir).hasPendingJournal()
        startupRecoveryCoordinator.onApplicationCreate(hasPendingJournal)
    }

    // Окрема корутина: замок копіювання не можна брати під замком планів.
    private fun journalFinishedPlan(plan: com.flowers.app.domain.lia.RecoveryPlan) {
        applicationScope.launch {
            runCatching {
                val plant = repository.getPlantById(plan.plantId)
                if (plant?.createdAt != plan.plantCreatedAt) return@launch
                repository.logCareEvent(
                    com.flowers.app.data.local.entity.CareEventEntity(
                        plantId = plan.plantId,
                        eventType = com.flowers.app.domain.lia.LiaPlanCompletion.EVENT_TYPE,
                        timestamp = plan.updatedAtMillis,
                        notes = com.flowers.app.domain.lia.LiaPlanCompletion.summary(
                            plan, AppLanguageManager.getActiveLanguageTag(this@FlowersApplication)
                        )
                    )
                )
            }.onFailure { android.util.Log.w("FlowersApplication", "Could not journal finished plan: ${it.javaClass.simpleName}") }
        }
    }

    private suspend fun bindLegacyRecoveryPlans() {
        val identities = database.openHelper.readableDatabase.query("SELECT id, createdAt FROM plants").use { rows ->
            buildMap {
                while (rows.moveToNext()) put(rows.getLong(0), rows.getLong(1))
            }
        }
        recoveryPlanStore.bindLegacyPlans(identities)
    }

    private fun startReadyBackgroundWork() {
        ReminderScheduler.syncSchedule(this, UserPreferences(this))
        applicationScope.launch {
            try {
                BackupRestoreLock.global.withOperationLock { bindLegacyRecoveryPlans() }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("FlowersApplication", "Could not bind legacy recovery plans: ${error.javaClass.simpleName}")
            }
            recoveryPlanStore.observePlans().collect { plans ->
                try {
                    RecoveryStepReminders.sync(this@FlowersApplication, plans)
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    android.util.Log.w("FlowersApplication", "Could not sync recovery reminders: ${error.javaClass.simpleName}")
                }
            }
        }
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
