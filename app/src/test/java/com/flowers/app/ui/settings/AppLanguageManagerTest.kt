package com.flowers.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLanguageManagerTest {

    @Test
    fun supportedTagsContainAllFiveAppLocales() {
        assertEquals(setOf("uk", "en", "de", "es", "ru"), AppLanguageManager.supportedTags)
        assertEquals(6, AppLanguageManager.options.size)
        assertTrue(AppLanguageManager.options.first().tag.isEmpty())
    }

    @Test
    fun normalizeTagMapsSupportedRegionTagsAndFallsBackToSystem() {
        assertEquals("uk", AppLanguageManager.normalizeTag("uk-UA"))
        assertEquals("en", AppLanguageManager.normalizeTag(" EN_US ".replace('_', '-')))
        assertEquals("de", AppLanguageManager.normalizeTag("de"))
        assertEquals("es", AppLanguageManager.normalizeTag("es-ES"))
        assertEquals("ru", AppLanguageManager.normalizeTag("ru"))
        assertEquals(AppLanguageManager.TAG_SYSTEM, AppLanguageManager.normalizeTag(""))
        assertEquals(AppLanguageManager.TAG_SYSTEM, AppLanguageManager.normalizeTag("fr"))
        assertEquals(AppLanguageManager.TAG_SYSTEM, AppLanguageManager.normalizeTag(null))
    }
}
