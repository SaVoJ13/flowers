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

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, value).apply()

    var appLanguageTag: String
        get() = prefs.getString(KEY_APP_LANGUAGE_TAG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_APP_LANGUAGE_TAG, value).apply()

    companion object {
        private const val PREFS_NAME = "flowers_user_preferences"
        private const val KEY_IS_PREMIUM = "key_is_premium"
        private const val KEY_GEMINI_API_KEY = "key_gemini_api_key"
        const val KEY_NOTIFICATIONS_ENABLED = "key_notifications_enabled"
        const val KEY_APP_LANGUAGE_TAG = "key_app_language_tag"

        internal fun createForTesting(prefs: SharedPreferences): UserPreferences =
            UserPreferences(prefs)
    }
}
