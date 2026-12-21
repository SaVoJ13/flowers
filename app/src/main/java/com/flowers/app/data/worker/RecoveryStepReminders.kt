package com.flowers.app.data.worker

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import androidx.work.workDataOf
import com.flowers.app.FlowersApplication
import com.flowers.app.MainActivity
import com.flowers.app.R
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.domain.lia.RecoveryPlan
import com.flowers.app.domain.lia.RecoveryPlanStatus
import com.flowers.app.domain.lia.RecoveryStepStatus
import com.flowers.app.ui.settings.AppLanguageManager
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

internal data class RecoveryStepReminder(
    val key: String,
    val dueAtMillis: Long,
    val description: String
) {
    companion object {
        const val EXTRA_KEY = "recovery_reminder"
        const val PREFIX = "lia-recovery:"
        const val NOTIFICATION_ID = 1002

        fun plantId(key: String): Long? =
            key.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)
                ?.substringBefore(':')?.toLongOrNull()

        fun pending(plan: RecoveryPlan): List<RecoveryStepReminder> {
            if (plan.status != RecoveryPlanStatus.ACTIVE) return emptyList()
            return plan.steps.filter { it.status == RecoveryStepStatus.PENDING }.map { step ->
                RecoveryStepReminder(
                    key = "$PREFIX${plan.plantId}:${plan.id}:${step.id}:${step.scheduledAtMillis}",
                    dueAtMillis = step.scheduledAtMillis,
                    description = step.description
                )
            }
        }
    }
}

internal object RecoveryStepReminders {
    private const val WORK_TAG = "lia-recovery-step"

    // Called on the application's IO scope. Reconcile persisted work after restart as well as mutations.
    suspend fun sync(context: Context, plans: List<RecoveryPlan>) {
        val desired = plans.flatMap { RecoveryStepReminder.pending(it) }.associateBy { it.key }
        val workManager = WorkManager.getInstance(context)
        val work = workManager.getWorkInfosByTagFlow(WORK_TAG).first()
        val knownKeys = mutableSetOf<String>()
        for (info in work) {
            val key = info.tags.firstOrNull { it.startsWith(RecoveryStepReminder.PREFIX) } ?: continue
            if (key in desired && info.state != androidx.work.WorkInfo.State.CANCELLED) {
                knownKeys.add(key)
            } else if (key !in desired && !info.state.isFinished) {
                workManager.cancelWorkById(info.id).await()
            }
        }

        val notifications = context.getSystemService(NotificationManager::class.java)
        for (notification in notifications.activeNotifications) {
            val tag = notification.tag ?: continue
            if (tag.startsWith(RecoveryStepReminder.PREFIX) && tag !in desired) {
                notifications.cancel(tag, RecoveryStepReminder.NOTIFICATION_ID)
            }
        }

        for (reminder in desired.values) {
            if (reminder.key in knownKeys) continue
            val request = OneTimeWorkRequestBuilder<RecoveryStepReminderWorker>()
                .setInputData(workDataOf(RecoveryStepReminder.EXTRA_KEY to reminder.key))
                .setInitialDelay(
                    (reminder.dueAtMillis - System.currentTimeMillis()).coerceAtLeast(0L),
                    TimeUnit.MILLISECONDS
                )
                .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.MINUTES)
                .keepResultsForAtLeast(365, TimeUnit.DAYS)
                .addTag(WORK_TAG)
                .addTag(reminder.key)
                .build()
            workManager.enqueueUniqueWork(reminder.key, ExistingWorkPolicy.KEEP, request).await()
        }
    }
}

class RecoveryStepReminderWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val key = inputData.getString(RecoveryStepReminder.EXTRA_KEY) ?: return Result.failure()
        val plantId = RecoveryStepReminder.plantId(key) ?: return Result.failure()
        val app = context.applicationContext as FlowersApplication
        val prefs = UserPreferences(context)
        val category = LiaNotificationCategory.RECOVERY_STEP
        val permitted = NotificationHelper.hasNotificationPermission(context)
        if (!prefs.notificationsEnabled || !permitted || !LiaNotificationPolicy.isCategoryEnabled(prefs, category)) {
            return Result.success()
        }

        val lock = BackupRestoreLock.global
        if (lock.isRecoveryBlocked()) return Result.retry()
        return lock.withOperationLock {
            if (lock.isRecoveryBlocked()) return@withOperationLock Result.retry()
            val plant = app.database.plantDao().getPlantById(plantId)
                ?.takeUnless { it.isArchived } ?: return@withOperationLock Result.success()
            var result = Result.success()
            app.recoveryPlanStore.withActivePlan(plant) { plan ->
                val reminder = RecoveryStepReminder.pending(plan).firstOrNull { it.key == key }
                    ?: return@withActivePlan
                if (LiaNotificationPolicy.canSendNotification(prefs, permitted, category, hasFactualTrigger = true)) {
                    showNotification(plant.customName, reminder)
                } else {
                    result = Result.retry()
                }
            }
            result
        }
    }

    private fun showNotification(plantName: String, reminder: RecoveryStepReminder) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            data = Uri.Builder().scheme("flowers").authority("recovery").appendPath(reminder.key).build()
            putExtra(RecoveryStepReminder.EXTRA_KEY, reminder.key)
        }
        val tap = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(
                AppLanguageManager.wrapContextWithSavedLocale(context)
                    .getString(R.string.topic_step_notification_title, plantName)
            )
            .setContentText(reminder.description)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.description))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)
            .notify(reminder.key, RecoveryStepReminder.NOTIFICATION_ID, notification)
    }
}
