package com.flowers.app.i18n

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flowers.app.R
import com.flowers.app.ui.settings.AppLanguageManager
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class DefaultLanguageInstrumentedTest {

    private fun navToday(tag: String): String {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(context.resources.configuration)
        config.setLocale(Locale.forLanguageTag(tag))
        return context.createConfigurationContext(config).getString(R.string.nav_today)
    }

    @Test
    fun unsupportedPhoneLanguagesGetEnglish() {
        listOf("pl-PL", "fr-FR", "pt-PT", "en-IE").forEach { assertEquals(it, "Today", navToday(it)) }
    }

    @Test
    fun ukrainianPhoneKeepsUkrainian() {
        assertEquals("Сьогодні", navToday("uk-UA"))
    }

    @Test
    fun interfaceAndLiaAgreeForALanguageList() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags("pl-PL,uk-UA"))
        assertEquals("Сьогодні", context.createConfigurationContext(config).getString(R.string.nav_today))
        assertEquals("uk", AppLanguageManager.systemLanguageTag(listOf("pl", "uk")))
    }
}
