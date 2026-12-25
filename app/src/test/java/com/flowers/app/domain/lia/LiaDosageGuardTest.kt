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

    @Test fun `round four forms are caught`() {
        listOf(
            "Розчини один грам добрива в літрі води", "Додай два мілілітри добрива", "Раствори один грамм удобрения в литре воды", "Mix one gram of fertilizer into a liter of water",
            "Ein Gramm Dünger pro Liter", "Un gramo por litro", "Підживи половиною рекомендованої дози", "Розведи добриво вдвічі слабше", "Зменш дозу добрива вдвічі",
            "Используй 1/4 дозы удобрения", "Используй четверть дозы", "Разведи удобрение вдвое слабее", "Use a half-strength fertilizer", "Use a balanced fertilizer at 1/4 strength",
            "Verwende die halbe Dosis", "Dünge mit halber Dosis", "Usa media dosis de fertilizante", "Usa la mitad de la dosis recomendada",
            "Добриво: 5 мл", "Добриво для орхідей, 2 мл, розведи у воді", "Підживлюй, але не більше ніж 5 мл на поливання", "Fertilize, but not more than 5 ml",
            "one capful per gallon", "Додайте дві краплі добрива на літр", "Две капли на литр"
        ).let { l -> val bad = l.filterNot { LiaDosageGuard.containsDose(it) }; assertTrue("missed: $bad", bad.isEmpty()) }
    }

    @Test fun `round four ordinary advice is fine`() {
        listOf(
            "Змішай ґрунт і перліт 2:1", "Додай 30% перліту до ґрунту", "Смешай грунт и перлит 2:1", "Mix 2 parts potting soil with 1 part perlite", "Mische Erde und Perlit 2:1", "Mezcla sustrato y perlita 2:1",
            "Використай горщик на 2 л із дренажними отворами", "Use a 2 liter pot with drainage holes", "Add 200 ml of room temperature water", "Use 200 ml rainwater",
            "Gib etwa 200 ml Leitungswasser", "Gib der Pflanze 200 ml Regenwasser", "Use a pebble tray and aim for 60% humidity", "Use a humidifier to reach 50-60% humidity", "Додай вологості до 60%",
            "If a leaf drops, take a photo", "When a plant drops leaves, check the roots", "Water until a few drops come out of the drainage holes", "Полий, поки одна крапля не вийде знизу",
            "Añade agua hasta que salgan gotas por el drenaje", "Добриво внось о 9:30", "Fertilize at 10:30", "Не додавай жодної краплі добрива", "Підживіть за інструкцією на упаковці, пересадіть у горщик"
        ).let { l -> val bad = l.filter { LiaDosageGuard.containsDose(it) }; assertTrue("false positives: $bad", bad.isEmpty()) }
    }

    @Test fun `round five forms are caught and water amounts stay fine`() {
        val dosed = listOf(
            "Додай 5 мл добрива до води", "Gib 10 ml Dünger ins Gießwasser", "Gib 5 ml Dünger zum Gießwasser", "Añade 5 ml de abono al agua de riego",
            "Add 5 ml fertilizer per watering can of water", "Dünge mit der Hälfte der empfohlenen Dosis", "Dünge mit halber Konzentration",
            "Використай половину рекомендованої кількості добрива", "Use half the amount of fertilizer recommended on the label", "Use fertilizer at half the recommended rate",
            "Usa la mitad de la cantidad recomendada de abono", "Mische Wasserstoffperoxid im Verhältnis 1:4 mit Wasser", "Mezcla agua oxigenada con agua 1:4"
        )
        val fine = listOf("Use half the amount of water", "Додай 200 мл води до піддона", "Gib 200 ml Wasser ins Gießwasser", "Полий половиною звичайної кількості води")
        val missed = dosed.filterNot { LiaDosageGuard.containsDose(it) }
        val wrong = fine.filter { LiaDosageGuard.containsDose(it) }
        assertTrue("missed: $missed; false positives: $wrong", missed.isEmpty() && wrong.isEmpty())
    }

    @Test fun `round six dose fractions are caught without catching peonies or south windows`() {
        val dosed = listOf(
            "Use half of the recommended dose.", "Apply a balanced houseplant fertilizer diluted to one-quarter of the recommended dose.",
            "Fertilize at half of the recommended strength.", "Fertilize with half of the recommended amount.", "Use a quarter of the recommended fertilizer amount.",
            "Dünge nur mit einem Viertel der angegebenen Dosis.", "Aplica un cuarto de la dosis recomendada del fertilizante.", "Використай третину дози добрива.",
            "Розведи добриво у два рази слабше, ніж радить виробник.", "Разведи удобрение в 2 раза слабее, чем на упаковке.", "Разведи удобрение в два раза слабее."
        )
        val fine = listOf(
            "Півонії не люблять великої дози азоту", "Південне вікно дає велику дозу світла", "Water with half the usual amount",
            "На третій день перевірте ґрунт", "Підживіть за інструкцією на упаковці"
        )
        val missed = dosed.filterNot { LiaDosageGuard.containsDose(it) }
        val wrong = fine.filter { LiaDosageGuard.containsDose(it) }
        assertTrue("missed: $missed; false positives: $wrong", missed.isEmpty() && wrong.isEmpty())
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
