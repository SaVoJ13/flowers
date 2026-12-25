package com.flowers.app.ui.settings

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.data.worker.NotificationHelper
import java.util.Locale

data class AppLanguageOption(
    val tag: String,
    val nativeLabel: String?
)

object AppLanguageManager {

    const val TAG_SYSTEM = ""

    private val initialSystemLocale: Locale = Locale.getDefault()

    val options: List<AppLanguageOption> = listOf(
        AppLanguageOption(tag = TAG_SYSTEM, nativeLabel = null),
        AppLanguageOption(tag = "uk", nativeLabel = "Українська"),
        AppLanguageOption(tag = "en", nativeLabel = "English"),
        AppLanguageOption(tag = "de", nativeLabel = "Deutsch"),
        AppLanguageOption(tag = "es", nativeLabel = "Español"),
        AppLanguageOption(tag = "ru", nativeLabel = "Русский")
    )

    val supportedTags: Set<String> = options
        .map { it.tag }
        .filter { it.isNotBlank() }
        .toSet()

    fun normalizeTag(rawTag: String?): String {
        val candidate = rawTag?.trim()?.lowercase(Locale.ROOT)?.substringBefore('-').orEmpty()
        return if (candidate in supportedTags) candidate else TAG_SYSTEM
    }

    fun getCurrentLanguageTag(context: Context, userPreferences: UserPreferences): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            if (locales != null) {
                return if (locales.isEmpty) {
                    TAG_SYSTEM
                } else {
                    normalizeTag(locales.get(0)?.language)
                }
            }
        }
        return normalizeTag(userPreferences.appLanguageTag)
    }

    fun setAppLanguage(
        context: Context,
        userPreferences: UserPreferences,
        tag: String,
        recreateOnLegacy: Boolean = true
    ) {
        val normalized = normalizeTag(tag)
        userPreferences.appLanguageTag = normalized
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            if (localeManager != null) {
                localeManager.applicationLocales = if (normalized.isBlank()) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(normalized)
                }
                NotificationHelper.createNotificationChannel(
                    createLocalizedContext(context.applicationContext ?: context, normalized)
                )
                return
            }
        }
        NotificationHelper.createNotificationChannel(
            createLocalizedContext(context.applicationContext ?: context, normalized)
        )
        if (recreateOnLegacy) {
            findActivity(context)?.recreate()
        }
    }

    fun getActiveLanguageTag(context: Context): String {
        val selected = getCurrentLanguageTag(context, UserPreferences(context))
        if (selected.isNotBlank()) return selected
        val systemLocales = LocaleList.getDefault()
        return systemLanguageTag((0 until systemLocales.size()).map { systemLocales[it].language })
    }

    /** Same pick as resource resolution: the first supported system language, else English (`values/`). */
    fun systemLanguageTag(systemLanguages: List<String>): String =
        systemLanguages.map(::normalizeTag).firstOrNull { it.isNotBlank() } ?: "en"

    fun wrapContextWithSavedLocale(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return base
        }
        val tag = normalizeTag(UserPreferences(base).appLanguageTag)
        if (tag.isBlank()) {
            Locale.setDefault(initialSystemLocale)
            return base
        }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    private fun createLocalizedContext(base: Context, tag: String): Context {
        val targetLocale = if (tag.isBlank()) initialSystemLocale else Locale.forLanguageTag(tag)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(targetLocale))
        return base.createConfigurationContext(config)
    }

    private tailrec fun findActivity(context: Context): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findActivity(context.baseContext)
        else -> null
    }
}
