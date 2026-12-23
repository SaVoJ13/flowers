package com.flowers.app.domain.lia

import com.flowers.app.data.local.RecoveryPlanStore
import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LiaPlanStepExplanationTest {
    @get:Rule val folder = TemporaryFolder()

    private fun validated(step: LiaRecoveryStepProposal) = LiaResponseValidator.validate(
        raw = LiaStructuredResponse(
            message = "Ось план.",
            recoveryPlanProposal = LiaRecoveryPlanProposal("План", "причина", 7, listOf(step))
        ),
        facts = LiaEmotionFacts(), languageCode = "uk"
    ).response.recoveryPlanProposal!!.steps.single()

    @Test fun `explanations are trimmed and bounded at a sentence`() {
        val long = "Це перше речення. " + "слово ".repeat(60)
        val step = validated(
            LiaRecoveryStepProposal("Перевірити ґрунт", 0, why = "  Щоб відрізнити пересушення від перезаливу.  ", expected = long, reviewIf = "   ")
        )
        assertEquals("Щоб відрізнити пересушення від перезаливу.", step.why)
        assertTrue(step.expected!!.length <= 140)
        assertNull(step.reviewIf)
    }

    @Test fun `unsafe explanation is dropped but the step stays`() {
        val step = validated(LiaRecoveryStepProposal("Перевірити ґрунт", 0, why = "Полий корені хлорним розчином і додай оцет у ґрунт"))
        assertNull(step.why)
        assertEquals("Перевірити ґрунт", step.description)
    }

    @Test fun `store keeps the explanation and old plans without it still load`() = runBlocking {
        val file = File(folder.root, "plans.json")
        val store = RecoveryPlanStore(file)
        val plan = store.createConfirmedPlan(
            1L,
            LiaRecoveryPlanProposal(
                "План", "причина", 7,
                listOf(
                    LiaRecoveryStepProposal("Крок один", 0, why = "навіщо", expected = "очікуємо", reviewIf = "якщо в’яне"),
                    LiaRecoveryStepProposal("Крок два", 1),
                    LiaRecoveryStepProposal("Крок три", 2)
                )
            )
        )
        assertTrue(plan.steps[0].hasExplanation)
        assertFalse(plan.steps[1].hasExplanation)
        val reloaded = RecoveryPlanStore(file).activePlanForPlant(1L, null)!!
        assertEquals("очікуємо", reloaded.steps[0].expected)
        val old = Gson().fromJson(
            """{"id":"s","description":"старий крок","scheduledAtMillis":1,"status":"PENDING"}""", RecoveryStep::class.java
        )
        assertFalse(old.hasExplanation)
    }

    @Test fun `replaced steps keep their explanation`() = runBlocking {
        val store = RecoveryPlanStore(File(folder.root, "plans2.json"))
        val plan = store.createConfirmedPlan(
            1L,
            LiaRecoveryPlanProposal("План", "причина", 7, List(3) { LiaRecoveryStepProposal("Крок $it", it) })
        )
        val updated = store.replacePendingSteps(
            plan,
            LiaRecoveryPlanProposal("План", "нова причина", 7, listOf(LiaRecoveryStepProposal("Новий", 1, why = "бо так")))
        )!!
        assertEquals("бо так", updated.steps.single().why)
    }
}
