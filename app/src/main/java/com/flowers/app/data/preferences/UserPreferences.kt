package com.flowers.app.data.preferences

import android.content.Context
import android.content.SharedPreferences

class UserPreferences private constructor(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    init {
        // TASK-019: Видаляємо раніше збережений локальний API-ключ Gemini, щоб він не лишався на пристроях
        if (prefs.contains(KEY_GEMINI_API_KEY)) {
            prefs.edit().remove(KEY_GEMINI_API_KEY).apply()
        }
    }

    var isPremium: Boolean
        get() = prefs.getBoolean(KEY_IS_PREMIUM, true) // Enabled by default for Owner / test device
        set(value) = prefs.edit().putBoolean(KEY_IS_PREMIUM, value).apply()

    var aiModel: String
        get() = prefs.getString("key_ai_model", null) ?: com.flowers.app.data.remote.GEMINI_MODEL
        set(value) = prefs.edit().putString("key_ai_model", value).apply()

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, value).apply()

    /** Пояс і зсув, за якими розраховано щоденне нагадування; null, якщо ще не планували. */
    var reminderZoneKey: String?
        get() = prefs.getString(KEY_REMINDER_ZONE, null)
        set(value) = prefs.edit().putString(KEY_REMINDER_ZONE, value).apply()

    /** CR-006 introduction: -1 not decided, 0 LIA's window, then the tips, 100 done. */
    var introStep: Int
        get() = prefs.getInt("key_intro_step", -1)
        set(value) = prefs.edit().putInt("key_intro_step", value).apply()

    /** Conversations started from the poisoning screen: their instructions stay pinned when reopened. */
    var poisonChats: Set<String>
        get() = prefs.getStringSet("key_poison_chats", emptySet()).orEmpty().toSet()
        set(value) = prefs.edit().putStringSet("key_poison_chats", value).apply()

    var appLanguageTag: String
        get() = prefs.getString(KEY_APP_LANGUAGE_TAG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_APP_LANGUAGE_TAG, value).apply()

    // LIA ethical notification categories (each independently toggleable)
    var notifRecoveryStepEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_RECOVERY_STEP, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIF_RECOVERY_STEP, value).apply()

    var notifControlPhotoEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_CONTROL_PHOTO, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIF_CONTROL_PHOTO, value).apply()

    var notifNewGrowthEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_NEW_GROWTH, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIF_NEW_GROWTH, value).apply()

    var notifPostActionEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_POST_ACTION, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIF_POST_ACTION, value).apply()

    var notifRoutineCareEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_ROUTINE_CARE, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIF_ROUTINE_CARE, value).apply()

    // Стиль відповідей Лії: вмикається лише після прохання людини в чаті та її згоди.
    var liaShortAnswers: Boolean
        get() = prefs.getBoolean(KEY_LIA_SHORT, false)
        set(value) = prefs.edit().putBoolean(KEY_LIA_SHORT, value).apply()

    var liaNoJokes: Boolean
        get() = prefs.getBoolean(KEY_LIA_NO_JOKES, false)
        set(value) = prefs.edit().putBoolean(KEY_LIA_NO_JOKES, value).apply()

    // Quiet hours
    var quietHoursEnabled: Boolean
        get() = prefs.getBoolean(KEY_QUIET_HOURS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_QUIET_HOURS_ENABLED, value).apply()

    var quietStartHour: Int
        get() = prefs.getInt(KEY_QUIET_START_HOUR, 22)
        set(value) = prefs.edit().putInt(KEY_QUIET_START_HOUR, value.coerceIn(0, 23)).apply()

    var quietEndHour: Int
        get() = prefs.getInt(KEY_QUIET_END_HOUR, 8)
        set(value) = prefs.edit().putInt(KEY_QUIET_END_HOUR, value.coerceIn(0, 23)).apply()

    var lastEmotionalNotificationKey: String
        get() = prefs.getString(KEY_LAST_EMOTIONAL_NOTIF_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_EMOTIONAL_NOTIF_KEY, value).apply()

    companion object {
        private const val PREFS_NAME = "flowers_user_preferences"
        private const val KEY_IS_PREMIUM = "key_is_premium"
        private const val KEY_GEMINI_API_KEY = "key_gemini_api_key"
        const val KEY_NOTIFICATIONS_ENABLED = "key_notifications_enabled"
        private const val KEY_REMINDER_ZONE = "key_reminder_zone"
        const val KEY_APP_LANGUAGE_TAG = "key_app_language_tag"
        const val KEY_NOTIF_RECOVERY_STEP = "key_notif_recovery_step"
        const val KEY_NOTIF_CONTROL_PHOTO = "key_notif_control_photo"
        const val KEY_NOTIF_NEW_GROWTH = "key_notif_new_growth"
        const val KEY_NOTIF_POST_ACTION = "key_notif_post_action"
        const val KEY_NOTIF_ROUTINE_CARE = "key_notif_routine_care"
        const val KEY_LIA_SHORT = "key_lia_short_answers"
        const val KEY_LIA_NO_JOKES = "key_lia_no_jokes"
        const val KEY_QUIET_HOURS_ENABLED = "key_quiet_hours_enabled"
        const val KEY_QUIET_START_HOUR = "key_quiet_start_hour"
        const val KEY_QUIET_END_HOUR = "key_quiet_end_hour"
        const val KEY_LAST_EMOTIONAL_NOTIF_KEY = "key_last_emotional_notif_key"

        internal fun createForTesting(prefs: SharedPreferences): UserPreferences =
            UserPreferences(prefs)
    }
}
