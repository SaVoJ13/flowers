package com.flowers.app.domain.lia

import com.flowers.app.data.local.RecoveryPlanStore
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.domain.PlantChatContextBuilder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LiaPlanSummaryTest {
    @get:Rule val folder = TemporaryFolder()

    private val proposal = LiaRecoveryPlanProposal(
        title = "Просушити корені", reason = "причина", durationDays = 7,
        steps = listOf(
            LiaRecoveryStepProposal("Перевірити ґрунт.", 0),
            LiaRecoveryStepProposal("Прибрати піддон", 2),
            LiaRecoveryStepProposal("Зробити фото", 5)
        )
    )

    private fun store(finished: MutableList<RecoveryPlan>) =
        RecoveryPlanStore(File(folder.root, "plans.json"), onPlanCompleted = { finished += it })

    @Test fun `last step announces the finished plan once`() = runBlocking {
        val finished = mutableListOf<RecoveryPlan>()
        val store = store(finished)
        val plan = store.createConfirmedPlan(1L, proposal)
        store.completeStep(plan.id, plan.steps[0].id)
        store.skipStep(plan.id, plan.steps[1].id)
        assertTrue(finished.isEmpty())
        store.completeStep(plan.id, plan.steps[2].id)
        store.completeStep(plan.id, plan.steps[2].id)
        assertEquals(1, finished.size)
        assertEquals(
            "Просушити корені. Зроблено: Перевірити ґрунт; Зробити фото. Не зроблено: Прибрати піддон",
            LiaPlanCompletion.summary(finished.single(), "uk")
        )
    }

    @Test fun `early finish announces and replaced plan does not`() = runBlocking {
        val finished = mutableListOf<RecoveryPlan>()
        val store = store(finished)
        store.createConfirmedPlan(1L, proposal)
        val second = store.createConfirmedPlan(1L, proposal)
        assertTrue(finished.isEmpty())
        store.finishPlanEarly(second.id)
        assertEquals("Просушити корені. кроки не позначені", LiaPlanCompletion.summary(finished.single(), "uk"))
    }

    @Test fun `prompt keeps the summary apart from the journal`() {
        val plant = PlantEntity(id = 1L, customName = "Монстера")
        val summary = CareEventEntity(
            id = 5, plantId = 1L, eventType = LiaPlanCompletion.EVENT_TYPE,
            timestamp = 1_000L, notes = "Просушити корені. Зроблено: фото"
        )
        val prompt = PlantChatContextBuilder.buildPrompt(
            plant = plant, careEvents = listOf(summary), chatHistory = emptyList(),
            userQuestion = "Що ми робили?", language = "uk", planSummaries = listOf(summary)
        ).userPrompt
        assertTrue(prompt.contains("<finished_plans>"))
        assertEquals(1, prompt.split("Просушити корені").size - 1)
        assertFalse(prompt.contains("PLAN_SUMMARY"))
    }
}
