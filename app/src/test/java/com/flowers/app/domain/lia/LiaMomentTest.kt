package com.flowers.app.domain.lia

import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.domain.PlantChatContextBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaMomentTest {

    private val plant = PlantEntity(id = 1L, customName = "Монстера", checkIntervalDays = 7, nextCheckDate = Long.MAX_VALUE / 2)

    private fun moment(id: Long, text: String, time: Long, plantId: Long = 1L) =
        CareEventEntity(id = id, plantId = plantId, eventType = LiaMoment.EVENT_TYPE, timestamp = time, notes = text)

    @Test
    fun proposalKeepsFactsAndRejectsCausesDiagnosesAndPeople() {
        assertEquals("Новий листок, два прорізи", LiaMoment.acceptProposal("  Новий листок,\n два прорізи "))
        assertEquals("Пожовк нижній листок", LiaMoment.acceptProposal("Пожовк нижній листок"))
        assertEquals("Пересадили в новий горщик", LiaMoment.acceptProposal("Пересадили в новий горщик"))
        listOf(
            "Пожовк листок через перелив", "Грибкова інфекція на листку", "Root rot on the roots",
            "The leaf fell because it was cold", "Хазяйка пише з лікарні", "Call me at +48 600 700 800",
            "me@example.com", "<b>листок</b>", "", "а".repeat(LiaMoment.MAX_TEXT_CHARS + 1)
        ).forEach { assertNull(it, LiaMoment.acceptProposal(it)) }
    }

    @Test
    fun personsOwnEditIsOnlyBoundedByLength() {
        assertEquals("Листок пожовк, бо перелив", LiaMoment.normalize("Листок пожовк, бо перелив"))
        assertNull(LiaMoment.normalize("   "))
        assertNull(LiaMoment.normalize("а".repeat(121)))
    }

    @Test
    fun crisisMessagesAreRecognisedInFiveLanguages() {
        listOf("Кіт з'їв листок", "Собака съела лист", "My dog ate a leaf", "Die Katze hat gefressen", "El gato se comió una hoja")
            .forEach { assertTrue(it, LiaMoment.isCrisis(it)) }
        assertFalse(LiaMoment.isCrisis("У монстери новий листок"))
        assertFalse(LiaMoment.isCrisis("The plate under the pot is wet"))
    }

    @Test
    fun validatorDropsBadProposalAndKeepsGoodOne() {
        fun run(text: String, message: String = "Гарна новина.") = LiaResponseValidator.validate(
            raw = LiaStructuredResponse(message = message, memoryProposal = LiaMemoryProposal(text)),
            facts = LiaEmotionFacts(), languageCode = "uk"
        ).response.memoryProposal

        assertEquals("Новий листок", run("Новий листок")?.text)
        assertNull(run("Грибкова хвороба"))
        assertNull(run("Новий листок", message = "Побризкай інсектицидом."))
    }

    @Test
    fun promptCarriesOnlyThisPlantsMomentsWithinLimit() {
        val prompt = PlantChatContextBuilder.buildPrompt(
            plant = plant,
            careEvents = listOf(moment(1, "Старий запис", 1_000)),
            chatHistory = emptyList(),
            userQuestion = "Як там листок із прорізами?",
            moments = listOf(
                moment(2, "Листок із прорізами розгорнувся", 1_000),
                moment(3, "Чужий запис", 9_000, plantId = 2L)
            ) + (4L..12L).map { moment(it, "Бутон номер $it " + "дуже ".repeat(15), it * 10_000) }
        )
        val block = prompt.userPrompt.substringAfter("<moments>").substringBefore("</moments>")
        assertTrue(block, block.contains("Листок із прорізами розгорнувся"))
        assertFalse(prompt.userPrompt.contains("Чужий запис"))
        assertFalse(prompt.userPrompt.substringAfter("<care_history>").contains("Старий запис"))
        assertTrue(block.length <= PlantChatContextBuilder.MAX_MOMENTS_CHARS)
        assertTrue(prompt.systemInstruction.contains("moments —"))
        assertTrue(prompt.estimatedChars <= PlantChatContextBuilder.MAX_TOTAL_PROMPT_CHARS + 50)
    }

    @Test
    fun promptWithoutMomentsIsUnchanged() {
        val prompt = PlantChatContextBuilder.buildPrompt(plant, emptyList(), emptyList(), "Привіт")
        assertFalse(prompt.combinedPrompt.contains("moments"))
    }

    @Test
    fun momentDoesNotTriggerNewGrowthReminder() {
        val now = 1_000_000_000L
        val observation = LiaProactiveObserver.evaluate(plant, listOf(moment(1, "новий листок", now)), null, now)
        assertTrue(observation?.triggerType != ProactiveTriggerType.NEW_GROWTH)
    }
}
