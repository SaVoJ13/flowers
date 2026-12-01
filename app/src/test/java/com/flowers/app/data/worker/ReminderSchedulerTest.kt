package com.flowers.app.data.worker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReminderSchedulerTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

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
