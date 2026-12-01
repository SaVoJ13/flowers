package com.flowers.app.data.worker

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.flowers.app.data.preferences.UserPreferences
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Єдине джерело планування та скасування щоденних нагадувань про перевірку ґрунту через WorkManager.
 */
object ReminderScheduler {

    const val TARGET_HOUR = 9
    const val TARGET_MINUTE = 0

    /**
     * Обчислює початкову затримку до наступного вікна нагадування (за замовчуванням 09:00 локального часу).
     */
    fun calculateInitialDelayMillis(
        nowMillis: Long = System.currentTimeMillis(),
        targetHour: Int = TARGET_HOUR,
        targetMinute: Int = TARGET_MINUTE,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val now = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
        }
        val target = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(now)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(0L)
    }

    /**
     * Синхронізує стан WorkManager зі збереженим налаштуванням сповіщень.
     */
    fun syncSchedule(
        context: Context,
        userPreferences: UserPreferences,
        policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.KEEP
    ) {
        if (userPreferences.notificationsEnabled) {
            scheduleDailyReminder(context, policy)
        } else {
            cancelDailyReminder(context)
        }
    }

    /**
     * Планує періодичне нагадування через WorkManager (раз на ~24 години, без точних будильників).
     */
    fun scheduleDailyReminder(
        context: Context,
        policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.KEEP
    ) {
        val initialDelay = calculateInitialDelayMillis()
        val workRequest = PeriodicWorkRequestBuilder<DailyReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            DailyReminderWorker.WORK_NAME,
            policy,
            workRequest
        )
    }

    /**
     * Скасовує заплановану задачу щоденних нагадувань.
     */
    fun cancelDailyReminder(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(DailyReminderWorker.WORK_NAME)
    }
}
