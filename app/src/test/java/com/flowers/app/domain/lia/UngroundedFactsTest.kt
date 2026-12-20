package com.flowers.app.domain.lia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UngroundedFactsTest {
    @Test
    fun `size from the conversation is grounded`() {
        assertTrue(UngroundedFacts.find("Діточка близько 8 см, це добре.", "користувач: діточка 8 см над водою").isEmpty())
    }

    @Test
    fun `invented size is found`() {
        assertEquals(listOf("1-2 см".replace("-", "–")).size, 1)
        assertEquals(listOf("2 см"), UngroundedFacts.find("Висота діточки лише 2 см.", "користувач: 8 см над водою"))
    }

    @Test
    fun `decimal comma and dot are the same number`() {
        assertTrue(UngroundedFacts.find("Корінь 2,5 см", "довжина кореня 2.5 см").isEmpty())
    }

    @Test
    fun `value replaced by the person is masked in old talk and caught in the reply`() {
        val obsolete = UngroundedFacts.superseded(
            removedFacts = listOf("дітка на висоті 8 см", "корінець 2 см"),
            currentFacts = listOf("дітка на висоті 9 см", "корінець 3 см")
        )
        assertEquals(setOf("8 см", "2 см"), obsolete)
        assertEquals("висота [застаріле значення], корінь [застаріле значення], горщик 12 см",
            UngroundedFacts.mask("висота 8 см, корінь 2–3 см, горщик 12 см", obsolete))
        assertEquals(listOf("2-3 см"), UngroundedFacts.obsoleteIn("Корінець 2-3 см і висота 9 см", obsolete))
    }

    @Test
    fun `value still present in the dossier is not obsolete`() {
        assertTrue(UngroundedFacts.superseded(listOf("корінь 2 см"), listOf("листок 2 см")).isEmpty())
    }

    @Test
    fun `correction note lists the invented sizes`() {
        assertTrue(UngroundedFacts.correctionNote(listOf("2 см")).contains("2 см"))
    }
}
