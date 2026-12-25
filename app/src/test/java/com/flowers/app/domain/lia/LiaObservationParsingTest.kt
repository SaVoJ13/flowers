package com.flowers.app.domain.lia

import com.flowers.app.data.local.entity.PlantEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaObservationParsingTest {
    private fun parse(observation: String) =
        LiaPersonaEngine.parseStructuredOrPlain("""{"emotion":"CALM","headline":"","message":"Готово","observation":$observation}""")

    private fun newGrowth(observation: String) =
        LiaPersonaEngine.deriveFacts(PlantEntity(customName = "Фікус"), emptyList(), parse(observation), 0L).newGrowthDetected

    @Test fun `observation of a wrong type does not lose the reply`() {
        listOf("\"IMPROVING\"", "[1]", "5", "null").forEach {
            assertEquals(it, "Готово", parse(it).message)
            assertNull(it, parse(it).observation)
        }
    }

    @Test fun `observation counts only with evidence`() {
        assertTrue(newGrowth("""{"type":"NEW_GROWTH","evidence":"людина бачить новий листок"}"""))
        assertFalse(newGrowth("""{"type":"NEW_GROWTH"}"""))
        assertFalse(newGrowth("""{"type":"NEW_GROWTH","evidence":"  "}"""))
    }
}
