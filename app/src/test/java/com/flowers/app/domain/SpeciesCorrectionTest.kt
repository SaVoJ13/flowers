package com.flowers.app.domain

import com.flowers.app.domain.lia.LiaConversationContext
import com.flowers.app.domain.lia.LiaGardenPlant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeciesCorrectionTest {
    @Test
    fun `only a real new species counts as a correction`() {
        assertTrue(SpeciesCorrection.changed("Традесканція зебрина", "орхідея"))
        assertFalse(SpeciesCorrection.changed("Орхідея", " орхідея "))
        assertFalse(SpeciesCorrection.changed("орхідея", "  "))
    }

    @Test
    fun `advice written by the person survives, recognised advice does not`() {
        assertEquals("", SpeciesCorrection.keepIfEdited("Поливати рясно", "Поливати рясно"))
        assertEquals("Мох біля кореня", SpeciesCorrection.keepIfEdited("Мох біля кореня", "Поливати рясно"))
    }

    @Test
    fun `garden memory keeps what the person said about every plant`() {
        val garden = LiaConversationContext.garden(
            listOf(
                LiaGardenPlant("дітка", "орхідея", "Вітальня", emptyList(), listOf("на висоті 8 см росте дітка")),
                LiaGardenPlant("Монстера", "Монстера", "Кухня", listOf("перший різаний листок"), emptyList())
            )
        )
        assertTrue(garden.contains("на висоті 8 см"))
        assertTrue(garden.contains("перший різаний листок"))
    }
}
