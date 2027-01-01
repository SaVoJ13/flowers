package com.flowers.app.domain.lia

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaFormalAddressTest {
    @Test
    fun `reminder promises addressed formally are still caught`() {
        listOf(
            "uk" to "Нагадаю вам завтра.", "ru" to "Напомню вам завтра.",
            "de" to "Ich erinnere Sie morgen.", "es" to "Le recordaré mañana."
        ).forEach { (language, claim) ->
            assertNotEquals(claim, claim, LiaReplyGuard.apply(claim, "Дякую", language, true))
        }
    }

    @Test
    fun `short nickname does not pull a card`() {
        val cards = LiaPlantCards(listOf("b00", "b01").map { File("src/main/assets/catalog/$it.json").readText() })
        val garden = listOf("Ой" to "Zamioculcas zamiifolia")
        assertEquals("", cards.reference(listOf("Ой, листя жовтіє"), "uk", garden = garden))
        assertTrue(cards.reference(listOf("Як там Діфа?"), "uk", garden = listOf("Діфа" to "Zamioculcas")).isNotEmpty())
    }

    @Test
    fun `poisoning rule cannot be read as advice against first aid`() {
        assertFalse(LiaVoice.RULES.contains("першої допомоги"))
    }
}
