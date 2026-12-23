package com.flowers.app.domain.lia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaDosageGuardTest {
    @Test fun `doses are caught in five languages`() {
        listOf(
            "Додайте 5 мл добрива на літр", "Розведіть 2 г порошку", "Дайте 10 крапель", "1 чайна ложка на склянку",
            "Add 5 ml of fertilizer per liter", "Use 2 tsp per gallon", "Gib 3 Tropfen Dünger", "Añade 5 gotas", "Налейте 5 мл удобрения",
            "1 ст. ложка на літр", "1 ч. л.", "2 грами", "3 grams", "2 Gramm", "1 Teelöffel", "2 EL", "2 gramos", "½ ложки",
            "10 капель", "Розчин 0,1% перекису", "Добриво 5 мл води з добривом", "Mix 1:10 fertilizer solution", "5 мілілітрів добрива", "5 миллилитров удобрения", "5 мілілітрів на літр", "5 milliliters per liter", "5 мл у літр води", "5 ml auf 1 Liter", "5 ml en 1 litro"
        ).forEach { assertTrue(it, LiaDosageGuard.containsDose(it)) }
    }

    @Test fun `plain water volume and ordinary numbers are fine`() {
        listOf(
            "Полийте 200 мл води", "Water with 1 liter of water", "Полийте 200 мл теплої води", "Use 250 ml lukewarm water",
            "Полийте 200 мл", "Пересадіть у горщик 2 л", "Вологість 60% та 20 градусів", "El día 3 el sustrato debe estar seco", "Без добрив 2 тижні, полийте 200 мл води", "No fertilizer; keep humidity at 60%", "Перевірте ґрунт через 3 дні", "Поставте на 50 см від вікна",
            "Через 2 тижні зробіть фото", "Збільште вологість до 60"
        ).forEach { assertFalse(it, LiaDosageGuard.containsDose(it)) }
        assertFalse(LiaDosageGuard.containsDose(null))
    }

    private fun run(step: LiaRecoveryStepProposal) = LiaResponseValidator.validate(
        raw = LiaStructuredResponse(message = "Ось план.", recoveryPlanProposal = LiaRecoveryPlanProposal("План", "причина", 7, listOf(step))),
        facts = LiaEmotionFacts(), languageCode = "uk"
    ).response.recoveryPlanProposal

    @Test fun `dosed title or reason drops the plan and keeps completion reason hidden`() {
        fun plan(title: String, reason: String) = LiaResponseValidator.validate(
            raw = LiaStructuredResponse(
                message = "Ось план.",
                recoveryPlanProposal = LiaRecoveryPlanProposal(title, reason, 7, listOf(LiaRecoveryStepProposal("Перевірити ґрунт", 0))),
                recoveryPlanCompletionReason = "Можна завершити"
            ),
            facts = LiaEmotionFacts(), languageCode = "uk"
        ).response
        val dosed = plan("Підживлення 5 мл на літр", "причина")
        assertNull(dosed.recoveryPlanProposal)
        assertNull(dosed.recoveryPlanCompletionReason)
        assertNull(plan("План", "Додайте 2 г порошку").recoveryPlanProposal)
        assertEquals("План", plan("План", "причина").recoveryPlanProposal!!.title)
    }

    @Test fun `plan with a dosed step is not offered and a dosed note is dropped`() {
        assertNull(run(LiaRecoveryStepProposal("Додайте 5 мл добрива на літр", 0)))
        val kept = run(LiaRecoveryStepProposal("Підживіть за інструкцією на упаковці", 0, why = "Додайте 5 мл на літр"))!!.steps.single()
        assertNull(kept.why)
        assertEquals("Підживіть за інструкцією на упаковці", kept.description)
    }
}
