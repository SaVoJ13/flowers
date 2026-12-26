package com.flowers.app.data.worker

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.flowers.app.FlowersApplication
import com.flowers.app.MainActivity
import com.flowers.app.R
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.domain.lia.LiaTopicKind
import com.flowers.app.domain.lia.LiaTopics
import com.flowers.app.ui.settings.AppLanguageManager
import java.util.concurrent.TimeUnit

/** Сповіщення про момент — лише після «Так, нагадай». */
object LiaFollowUpReminders {
    private const val NOTIFICATION_ID = 1003
    private const val PLANT = "plantId"
    private const val MOMENT = "momentId"

    fun schedule(context: Context, plantId: Long, momentId: Long, key: String, delayMillis: Long) {
        val request = OneTimeWorkRequestBuilder<LiaFollowUpWorker>()
            .setInputData(workDataOf(PLANT to plantId, MOMENT to momentId))
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 1, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("lia-follow:$key", ExistingWorkPolicy.REPLACE, request)
    }

    class LiaFollowUpWorker(private val context: Context, params: WorkerParameters) :
        CoroutineWorker(context, params) {

        override suspend fun doWork(): Result {
            val app = context.applicationContext as FlowersApplication
            val prefs = UserPreferences(context)
            val category = LiaNotificationCategory.POST_ACTION_CHECK
            val permitted = NotificationHelper.hasNotificationPermission(context)
            if (!prefs.notificationsEnabled || !permitted || !LiaNotificationPolicy.isCategoryEnabled(prefs, category)) {
                return Result.success()
            }
            val lock = BackupRestoreLock.global
            if (lock.isRecoveryBlocked()) return Result.retry()
            return lock.withOperationLock {
                val plant = app.database.plantDao().getPlantById(inputData.getLong(PLANT, 0L))
                    ?.takeUnless { it.isArchived } ?: return@withOperationLock Result.success()
                // Видалений запис не нагадується, виправлений — з новим текстом.
                val moment = app.database.careEventDao().getMoments(plant.id)
                    .firstOrNull { it.id == inputData.getLong(MOMENT, 0L) }
                    ?: return@withOperationLock Result.success()
                val key = LiaTopics.key(LiaTopicKind.DAMAGE, plant, moment.id.toString())
                if (app.liaTopicMemory.state(key).closed || app.liaTopicMemory.isMuted(plant.id, plant.createdAt)) {
                    return@withOperationLock Result.success()
                }
                val now = System.currentTimeMillis()
                if (app.liaTopicMemory.followUpSentRecently(now) ||
                    !LiaNotificationPolicy.canSendNotification(prefs, permitted, category, hasFactualTrigger = true, nowMillis = now)
                ) {
                    return@withOperationLock Result.retry()
                }
                show(plant.customName, moment.notes.orEmpty(), key)
                app.liaTopicMemory.markFollowUpSent(now)
                Result.success()
            }
        }

        private fun show(plantName: String, note: String, key: String) {
            val strings = AppLanguageManager.wrapContextWithSavedLocale(context)
            val text = strings.getString(R.string.topic_follow_notification_text, note)
            val tap = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_agenda)
                .setContentTitle(strings.getString(R.string.topic_follow_notification_title, plantName))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build()
            context.getSystemService(NotificationManager::class.java).notify(key, NOTIFICATION_ID, notification)
        }
    }
}
