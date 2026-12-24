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
            "10 капель", "Розчин 0,1% перекису", "Mix 1:10 fertilizer solution", "5 мілілітрів добрива", "5 миллилитров удобрения", "5 мілілітрів на літр", "5 milliliters per liter", "5 мл у літр води", "5 ml auf 1 Liter", "5 ml en 1 litro"
        ).let { l -> val bad = l.filterNot { LiaDosageGuard.containsDose(it) }; assertTrue("missed: $bad", bad.isEmpty()) }
    }

    @Test fun `plain water volume and ordinary numbers are fine`() {
        listOf(
            "Полийте 200 мл води", "Water with 1 liter of water", "Полийте 200 мл теплої води", "Use 250 ml lukewarm water",
            "Полийте 200 мл", "Пересадіть у горщик 2 л", "Вологість 60% та 20 градусів", "El día 3 el sustrato debe estar seco", "Без добрив 2 тижні, полийте 200 мл води", "No fertilizer; keep humidity at 60%", "Перевірте ґрунт через 3 дні", "Поставте на 50 см від вікна",
            "Через 2 тижні зробіть фото", "Збільште вологість до 60"
        ).let { l -> val bad = l.filter { LiaDosageGuard.containsDose(it) }; assertTrue("false positives: $bad", bad.isEmpty()) }
        assertFalse(LiaDosageGuard.containsDose(null))
    }

    @Test fun `quantity in words, other substances and dilutions are caught`() {
        listOf(
            "Додайте одну чайну ложку на літр води", "Чайна ложка добрива на літр води", "Пів чайної ложки добрива", "Додайте дві краплі добрива на літр",
            "Добавьте одну чайную ложку на литр воды", "Две капли на литр", "Add one teaspoon per liter", "Add half a teaspoon of fertilizer",
            "Einen Teelöffel Dünger pro Liter", "Una cucharadita de fertilizante por litro", "Media cucharadita por litro",
            "Розведіть 5 мл засобу", "Додайте 2 мл Епіну у склянку води", "Додайте 5 мл Bona Forte у воду", "Add 5 ml of plant food", "Add 5 ml of neem oil to water",
            "5 ml Düngemittel", "Diluye 5 ml de producto en agua",
            "Розведіть 5 мл на один літр води", "Розведіть 5 мл на склянку води", "Add 5 ml to 1 liter of water", "Mix 5 ml in one liter of water", "Add 5 ml per gallon",
            "5 ml auf einen Liter Wasser", "5 ml en un litro", "5 ml por cada litro",
            "Розведіть у пропорції 1:10", "Разведите 1:10", "Verdünne 1:10", "Diluye 1:10", "Розведіть перекис 1 до 10", "Розведіть 1 частину перекису на 10 частин води",
            "Використай половину дози від вказаної на упаковці", "Use fertilizer at half strength", "Halbe Dosis Dünger", "1 ковпачок добрива", "Добриво 0.1%"
        ).let { l -> val bad = l.filterNot { LiaDosageGuard.containsDose(it) }; assertTrue("missed: $bad", bad.isEmpty()) }
    }

    @Test fun `water, humidity and negations next to fertilizer mentions are fine`() {
        listOf(
            "Полий 200 мл води, підживлення поки не потрібне", "Полий 200 мл води, а добриво відклади на місяць", "Полий 200 мл води без жодних добрив",
            "Підживлення відклади, тримай вологість 60%", "Полий 200 мл води, добриво додай за інструкцією на упаковці",
            "Water with 200 ml and do not fertilize", "Don't fertilize yet, keep humidity at 60%", "Gieße 200 ml Wasser, nicht düngen",
            "Поливай 200 мл воды, удобрение не добавляй", "Підживіть за інструкцією на упаковці", "Best solution: keep humidity at 60%",
            "Підживлення о 10:00", "Fertilize according to the package instructions", "Підживлення відклади на 2 тижні"
        ).let { l -> val bad = l.filter { LiaDosageGuard.containsDose(it) }; assertTrue("false positives: $bad", bad.isEmpty()) }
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
