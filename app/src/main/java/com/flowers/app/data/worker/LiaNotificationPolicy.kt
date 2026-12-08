package com.flowers.app.data.worker

import com.flowers.app.data.preferences.UserPreferences
import java.util.Calendar
import java.util.TimeZone

enum class LiaNotificationCategory(val isEmotional: Boolean) {
    RECOVERY_STEP(isEmotional = false),
    CONTROL_PHOTO(isEmotional = true),
    NEW_GROWTH(isEmotional = true),
    POST_ACTION_CHECK(isEmotional = false),
    ROUTINE_CARE(isEmotional = false)
}

/**
 * Ethical notification policy for LIA (§10):
 * - Category-level opt-out
 * - Quiet hours honoring local timezone and DST
 * - Deduplication of emotional notifications for the same event
 * - Requires a real factual trigger
 */
object LiaNotificationPolicy {

    fun isCategoryEnabled(prefs: UserPreferences, category: LiaNotificationCategory): Boolean = when (category) {
        LiaNotificationCategory.RECOVERY_STEP -> prefs.notifRecoveryStepEnabled
        LiaNotificationCategory.CONTROL_PHOTO -> prefs.notifControlPhotoEnabled
        LiaNotificationCategory.NEW_GROWTH -> prefs.notifNewGrowthEnabled
        LiaNotificationCategory.POST_ACTION_CHECK -> prefs.notifPostActionEnabled
        LiaNotificationCategory.ROUTINE_CARE -> prefs.notifRoutineCareEnabled
    }

    fun isWithinQuietHours(
        nowMillis: Long,
        timeZone: TimeZone,
        quietHoursEnabled: Boolean,
        startHour: Int,
        endHour: Int
    ): Boolean {
        if (!quietHoursEnabled) return false
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return if (startHour == endHour) {
            false
        } else if (startHour < endHour) {
            hour in startHour until endHour
        } else {
            // Overnight window e.g. 22:00 -> 08:00
            hour >= startHour || hour < endHour
        }
    }

    fun canSendNotification(
        prefs: UserPreferences,
        hasSystemPermission: Boolean,
        category: LiaNotificationCategory,
        hasFactualTrigger: Boolean,
        eventDedupeKey: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (!prefs.notificationsEnabled || !hasSystemPermission || !hasFactualTrigger) {
            return false
        }
        if (!isCategoryEnabled(prefs, category)) {
            return false
        }
        if (isWithinQuietHours(nowMillis, timeZone, prefs.quietHoursEnabled, prefs.quietStartHour, prefs.quietEndHour)) {
            return false
        }
        if (category.isEmotional && !eventDedupeKey.isNullOrBlank()) {
            if (prefs.lastEmotionalNotificationKey == eventDedupeKey) {
                return false
            }
        }
        return true
    }

    fun recordNotificationSent(
        prefs: UserPreferences,
        category: LiaNotificationCategory,
        eventDedupeKey: String?
    ) {
        if (category.isEmotional && !eventDedupeKey.isNullOrBlank()) {
            prefs.lastEmotionalNotificationKey = eventDedupeKey
        }
    }
}
