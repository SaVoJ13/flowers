package com.flowers.app.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.flowers.app.R
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.ui.settings.AppLanguageManager
import kotlinx.coroutines.flow.first
import java.util.Calendar

class DailyReminderWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val WORK_NAME = "DailyPlantReminderWork"

        fun shouldShowReminder(
            notificationsEnabled: Boolean,
            hasNotificationPermission: Boolean
        ): Boolean = notificationsEnabled && hasNotificationPermission

        fun formatReminderMessage(plantNames: List<String>): String {
            return when {
                plantNames.isEmpty() -> ""
                plantNames.size == 1 -> "Час перевірити ґрунт у ${plantNames.first()}"
                plantNames.size == 2 -> "Час перевірити ґрунт у ${plantNames[0]} та ${plantNames[1]}"
                else -> {
                    val firstTwo = "${plantNames[0]}, ${plantNames[1]}"
                    val remaining = plantNames.size - 2
                    val remainderWord = when {
                        remaining % 10 == 1 && remaining % 100 != 11 -> "рослини"
                        else -> "рослин"
                    }
                    "Час перевірити ґрунт у $firstTwo та ще $remaining $remainderWord"
                }
            }
        }

        fun formatReminderMessage(context: Context, plantNames: List<String>): String {
            return when {
                plantNames.isEmpty() -> ""
                plantNames.size == 1 ->
                    context.getString(R.string.notification_reminder_single, plantNames.first())
                plantNames.size == 2 ->
                    context.getString(R.string.notification_reminder_two, plantNames[0], plantNames[1])
                else -> {
                    val firstTwo = "${plantNames[0]}, ${plantNames[1]}"
                    val remaining = plantNames.size - 2
                    context.resources.getQuantityString(
                        R.plurals.notification_reminder_many,
                        remaining,
                        firstTwo,
                        remaining
                    )
                }
            }
        }
    }

    override suspend fun doWork(): Result {
        return try {
            if (BackupRestoreLock.global.isRecoveryBlocked()) {
                return Result.success()
            }
            val userPreferences = UserPreferences(context)
            val hasPermission = NotificationHelper.hasNotificationPermission(context)
            if (!shouldShowReminder(userPreferences.notificationsEnabled, hasPermission)) {
                return Result.success()
            }

            val database = FlowersDatabase.getInstance(context)
            val now = System.currentTimeMillis()
            val endOfDay = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }.timeInMillis

            val duePlants = BackupRestoreLock.global.withOperationLock {
                if (BackupRestoreLock.global.isRecoveryBlocked()) {
                    emptyList()
                } else {
                    database.plantDao().getPlantsDueForCheck(endOfDay).first()
                }
            }

            if (duePlants.isNotEmpty() && LiaNotificationPolicy.canSendNotification(
                    prefs = userPreferences,
                    hasSystemPermission = hasPermission,
                    category = LiaNotificationCategory.ROUTINE_CARE,
                    hasFactualTrigger = true,
                    nowMillis = now
                )
            ) {
                val localizedContext = AppLanguageManager.wrapContextWithSavedLocale(context)
                val title = localizedContext.getString(R.string.notification_reminder_title)
                val message = formatReminderMessage(localizedContext, duePlants.map { it.customName })
                NotificationHelper.showReminderNotification(localizedContext, title, message)
            }
            Result.success()
        } catch (e: Exception) {
            android.util.Log.w("DailyReminderWorker", "Daily reminder failed: ${e.javaClass.simpleName}")
            Result.retry()
        }
    }
}
