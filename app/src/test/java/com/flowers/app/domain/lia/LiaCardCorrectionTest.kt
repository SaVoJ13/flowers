package com.flowers.app.domain.lia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiaCardCorrectionTest {
    private fun run(c: LiaCardCorrection?) = LiaResponseValidator.validate(
        raw = LiaStructuredResponse(message = "Схоже, у картці помилка.", cardCorrection = c),
        facts = LiaEmotionFacts(), languageCode = "uk"
    ).response.cardCorrection

    @Test
    fun `changed fields are kept and trimmed`() {
        val result = run(LiaCardCorrection(species = "  Фаленопсис ", name = null, room = ""))
        assertEquals("Фаленопсис", result?.species)
        assertNull(result?.name)
        assertNull(result?.room)
    }

    @Test
    fun `empty correction is dropped`() {
        assertNull(run(LiaCardCorrection(species = " ", name = "", room = null)))
    }

    @Test
    fun `angle brackets are removed`() {
        val species = run(LiaCardCorrection(species = "<b>Фаленопсис</b>"))?.species.orEmpty()
        assertEquals(false, species.contains('<') || species.contains('>'))
    }
}
