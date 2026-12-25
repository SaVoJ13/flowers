package com.flowers.app.i18n

import com.flowers.app.ui.settings.AppLanguageManager
import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultLanguageTest {

    @Test
    fun liaLanguageFollowsResourceResolution() {
        assertEquals("en", AppLanguageManager.systemLanguageTag(listOf("pl")))
        assertEquals("uk", AppLanguageManager.systemLanguageTag(listOf("pl", "uk")))
        assertEquals("de", AppLanguageManager.systemLanguageTag(listOf("de", "en")))
        assertEquals("en", AppLanguageManager.systemLanguageTag(emptyList()))
    }
}
