package com.flowers.app.data.worker

import androidx.work.ExistingPeriodicWorkPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReminderSchedulerTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun effectivePolicy_restartsPeriodOnlyWhenZoneChanged() {
        val now = 1_800_000_000_000L
        val kyiv = ReminderScheduler.zoneKey(now, TimeZone.getTimeZone("Europe/Kiev"))
        val lisbon = ReminderScheduler.zoneKey(now, TimeZone.getTimeZone("Europe/Lisbon"))
        val keep = ExistingPeriodicWorkPolicy.KEEP

        assertEquals(keep, ReminderScheduler.effectivePolicy(keep, kyiv, kyiv))
        assertEquals(
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
            ReminderScheduler.effectivePolicy(keep, kyiv, lisbon)
        )
        assertEquals(
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
            ReminderScheduler.effectivePolicy(keep, null, kyiv)
        )
    }

    @Test
    fun zoneKey_changesWithDaylightSaving() {
        val zone = TimeZone.getTimeZone("Europe/Kiev")
        fun at(month: Int) = Calendar.getInstance(utc).apply { set(2026, month, 15, 12, 0, 0) }.timeInMillis
        assertFalse(ReminderScheduler.zoneKey(at(Calendar.JANUARY), zone) == ReminderScheduler.zoneKey(at(Calendar.JULY), zone))
    }

    @Test
    fun calculateInitialDelayMillis_beforeTargetTime_schedulesSameDay() {
        val now = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 1, 7, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val delay = ReminderScheduler.calculateInitialDelayMillis(
            nowMillis = now,
            targetHour = 9,
            targetMinute = 0,
            timeZone = utc
        )

        assertEquals(90L * 60L * 1000L, delay)
    }

    @Test
    fun calculateInitialDelayMillis_afterTargetTime_schedulesNextDay() {
        val now = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 1, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val delay = ReminderScheduler.calculateInitialDelayMillis(
            nowMillis = now,
            targetHour = 9,
            targetMinute = 0,
            timeZone = utc
        )

        assertEquals(23L * 60L * 60L * 1000L, delay)
    }

    @Test
    fun calculateInitialDelayMillis_exactTargetTime_schedulesNextDay() {
        val now = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 1, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val delay = ReminderScheduler.calculateInitialDelayMillis(
            nowMillis = now,
            targetHour = 9,
            targetMinute = 0,
            timeZone = utc
        )

        assertEquals(24L * 60L * 60L * 1000L, delay)
    }

    @Test
    fun shouldShowReminder_requiresBothEnabledAndPermission() {
        assertTrue(DailyReminderWorker.shouldShowReminder(notificationsEnabled = true, hasNotificationPermission = true))
        assertFalse(DailyReminderWorker.shouldShowReminder(notificationsEnabled = false, hasNotificationPermission = true))
        assertFalse(DailyReminderWorker.shouldShowReminder(notificationsEnabled = true, hasNotificationPermission = false))
        assertFalse(DailyReminderWorker.shouldShowReminder(notificationsEnabled = false, hasNotificationPermission = false))
    }
}
