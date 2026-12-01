package com.flowers.app.data.preferences

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserPreferencesTest {

    @Test
    fun notificationsEnabled_defaultsToTrue() {
        val prefs = InMemorySharedPreferences()
        val userPreferences = UserPreferences.createForTesting(prefs)

        assertTrue(userPreferences.notificationsEnabled)
    }

    @Test
    fun notificationsEnabled_persistsFalseAndTrue() {
        val prefs = InMemorySharedPreferences()
        val userPreferences = UserPreferences.createForTesting(prefs)

        userPreferences.notificationsEnabled = false
        assertFalse(userPreferences.notificationsEnabled)
        assertFalse(prefs.getBoolean(UserPreferences.KEY_NOTIFICATIONS_ENABLED, true))

        val reloaded = UserPreferences.createForTesting(prefs)
        assertFalse(reloaded.notificationsEnabled)

        reloaded.notificationsEnabled = true
        assertTrue(reloaded.notificationsEnabled)
        assertTrue(prefs.getBoolean(UserPreferences.KEY_NOTIFICATIONS_ENABLED, false))
    }

    @Test
    fun init_removesLegacyGeminiApiKeyWithoutTouchingNotifications() {
        val prefs = InMemorySharedPreferences().apply {
            edit()
                .putString("key_gemini_api_key", "legacy-key")
                .putBoolean(UserPreferences.KEY_NOTIFICATIONS_ENABLED, false)
                .apply()
        }

        val userPreferences = UserPreferences.createForTesting(prefs)

        assertFalse(prefs.contains("key_gemini_api_key"))
        assertFalse(userPreferences.notificationsEnabled)
        assertEquals(true, userPreferences.isPremium)
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = Editor(data)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        private class Editor(private val target: MutableMap<String, Any?>) : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = values?.toSet()
            }
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) removals.add(key)
            }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearAll) target.clear()
                removals.forEach { target.remove(it) }
                target.putAll(pending)
                pending.clear()
                removals.clear()
                clearAll = false
            }
        }
    }
}
