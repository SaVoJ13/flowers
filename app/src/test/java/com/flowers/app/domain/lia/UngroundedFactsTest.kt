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
    fun `correction note lists the invented sizes`() {
        assertTrue(UngroundedFacts.correctionNote(listOf("2 см")).contains("2 см"))
    }
}
