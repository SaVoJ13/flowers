package com.flowers.app.domain.lia

import com.flowers.app.domain.lia.LiaPoisoning.Audience
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaPoisoningTest {
    private val child = "Маленька дитина пожувала листок дифенбахії. Що робити?"

    private val forChild = LiaPoisoning.emergency("uk", Audience.HUMAN)

    private fun assertAudience(expected: Audience, vararg questions: String) =
        questions.forEach { assertEquals(it, expected, LiaPoisoning.audience(it)) }

    @Test fun childOrPersonGetsOnlyDoctor() = assertAudience(
        Audience.HUMAN,
        child,
        "Дитина взяла в рот листок дифенбахії",
        "Моя дитина. Вона з'їла листок дифенбахії!",
        "Я випадково проковтнула ягоду плюща",
        "Я з'їла дифенбахію",
        "Ребёнок съел лист диффенбахии",
        "My toddler chewed a dieffenbachia leaf",
        "My 2 year old ate a leaf",
        "I ate a lily",
        "Mein Kind hat an einem Blatt gekaut",
        "Mi hijo mordió una hoja de difenbaquia"
    )

    @Test fun animalGetsOnlyVet() = assertAudience(
        Audience.ANIMAL,
        "Кіт з'їв квітку лілії",
        "Собака погризла саговник, що робити?",
        "Цуценя зжерло цибулину",
        "Кошка жуёт спатифиллум",
        "The dog ate a sago palm seed",
        "My 2 year old cat ate a lily",
        "Meine Katze hat an der Lilie geknabbert",
        "Mi gato come lirio"
    )

    @Test fun unclearKeepsBoth() = assertAudience(
        Audience.UNKNOWN,
        "Випадково з'їла листок дифенбахії",
        "Монстера, два листки",
        "Дитина і кіт жували листок",
        "Вдома дитина, а Мурчик з'їв лілію",
        "У мене дитина. Мурчик з'їв лілію",
        "Мурчик моєї доньки з'їв лілію",
        "У нас кіт, а Саша з'їла листок",
        "Кіт доньки з'їв лілію",
        "Дитина каже, що він з'їв листок",
        "My son saw Tom eating a lily",
        "I think he ate a leaf",
        "He ate the cat palm",
        "Minka meiner Tochter hat die Lilie gefressen"
    )

    @Test fun followUpTakesAudienceFromEarlierReplies() {
        assertEquals(Audience.HUMAN, LiaPoisoning.audience("А що тепер?", listOf(child)))
        assertEquals(Audience.ANIMAL, LiaPoisoning.audience("What now?", listOf("My cat ate a lily")))
        assertEquals(Audience.UNKNOWN, LiaPoisoning.audience("А що тепер?", listOf(child, "Кіт теж гриз листок")))
        assertEquals(Audience.UNKNOWN, LiaPoisoning.audience("А Мурчик?", listOf(child)))
        assertEquals(Audience.UNKNOWN, LiaPoisoning.audience("Мурчик теж лизнув", listOf(child)))
    }

    @Test fun eachAudienceTextNamesOnlyItsHelperInFiveLanguages() = listOf(
        Triple("uk", "лікар", "ветеринар"), Triple("ru", "врач", "ветеринар"), Triple("en", "doctor", " vet"),
        Triple("de", "Arzt ", "Tierarzt"), Triple("es", "médico", "veterinari")
    ).forEach { (language, doctor, vet) ->
        val human = LiaPoisoning.emergency(language, Audience.HUMAN)
        val animal = LiaPoisoning.emergency(language, Audience.ANIMAL)
        val both = LiaPoisoning.emergency(language)
        assertTrue(human, human.contains(doctor) && human.contains("112") && !human.contains(vet))
        assertTrue(animal, animal.contains(vet) && !animal.contains(doctor) && !animal.contains("112"))
        assertTrue(both, both.contains(doctor) && both.contains(vet))
    }

    @Test fun detectsExposureInFiveLanguages() = listOf(
        child,
        "Кіт з'їв квітку лілії",
        "Собака погризла саговник, що робити?",
        "Я випадково проковтнула ягоду плюща",
        "Ребёнок съел лист диффенбахии",
        "Кошка жуёт спатифиллум",
        "My toddler chewed a dieffenbachia leaf",
        "The dog ate a sago palm seed",
        "Meine Katze hat an der Lilie geknabbert",
        "Mi hijo mordió una hoja de difenbaquia",
        "Дитина взяла в рот листок дифенбахії",
        "Кіт їсть лілію",
        "Цуценя зжерло цибулину",
        "Випадково з'їла листок дифенбахії",
        "Моя дитина. Вона з'їла листок дифенбахії!",
        "Котенок съел лист",
        "My cat bit a lily",
        "My 2 year old ate a leaf",
        "Meine Katze fraß die Lilie",
        "Mi gato come lirio",
        "Me comí una hoja",
        "Ich habe mich an Oleander vergiftet",
        "I have been poisoned by oleander",
        "Yo me he intoxicado",
        "Я, здається, отруїлась",
        "I ate some pothos",
        "Я з'їла саговник",
        "Я по ошибке съела луковицу нарцисса",
        "Ich habe eine Lilie gegessen",
        "Кіт з'їв лілію і тепер не їсть",
        "Кот съел лилию и теперь ничего не ест",
        "My cat ate a lily and is not eating now",
        "Mi gato comió lirio y ya no come",
        "Дитина з'їла листок, не знаю скільки з'їла",
        "My cat ate a lily and vomited",
        "Собака з'їла рослину, оброблену від слимаків",
        "My cat ate a plant I sprayed with insecticide",
        "My dog ate slug pellets and a leaf",
        "Ich habe ein Blatt gegessen",
        "I ate a lily",
        "Я з'їла дифенбахію",
        "Я отруїлась олеандром"
    ).forEach { assertTrue(it, LiaPoisoning.isExposure(it)) }

    @Test fun ordinaryQuestionsAreNotExposure() = listOf(
        "Мені подарували букет з лілеями, вдома кіт. Це проблема?",
        "Хочу саговник (цикас), а в мене собака. Можна?",
        "Чи безпечна пілея пеперомієподібна для кота?",
        "Слимаки з'їли листя хости",
        "Хто погриз листя монстери?",
        "Листя має трохи синій відтінок, я полив учора",
        "Is pilea a bit risky for cats?",
        "I think snails ate my hosta",
        "Does the baby rubber plant come in other colours?",
        "How come my baby spider plant is brown?",
        "Дочка спробувала розмножити фіалку",
        "My son got into gardening, which plant is easy?",
        "I see caterpillars eating my plant",
        "Дочірні цибулини з'їли миші",
        "I ate lunch and watered the plant",
        "Я поел и полил цветок",
        "Я поїла і полила фікус",
        "Кот спит, а улитки съели хосту",
        "Кіт ніколи не гризе рослини, чи можна лілію?"
    ).forEach { assertFalse(it, LiaPoisoning.isExposure(it)) }

    @Test fun replacedAnswerBecomesEmergencyHelp() {
        val canned = LiaResponseValidator.localizedSafeCareFallback("uk")
        val out = LiaPoisoning.guard(canned, child, "uk", replaced = true)
        assertEquals(forChild, out)
    }

    @Test fun answerWithoutDoctorGetsEmergencyFirst() {
        val out = LiaPoisoning.guard("Дифенбахія отруйна.", child, "uk", replaced = false)
        assertTrue(out.startsWith(forChild))
        assertTrue(out.endsWith("Дифенбахія отруйна."))
    }

    @Test fun goodAnswerAndOtherQuestionsStayUntouched() {
        val good = "Негайно телефонуй лікарю."
        assertEquals(good, LiaPoisoning.guard(good, child, "uk", replaced = false))
        assertEquals("Текст.", LiaPoisoning.guard("Текст.", "Чим обробити від щитівки?", "uk", replaced = true))
    }

    @Test fun followUpAfterExposureStillGetsEmergencyWhenReplaced() {
        assertEquals(
            forChild,
            LiaPoisoning.guard("Заготовка", "А що тепер?", "uk", replaced = true, earlier = listOf(child))
        )
    }

    @Test fun cannedTextAlwaysNamesDoctorAndVet() = mapOf(
        "uk" to "ветеринар", "ru" to "ветеринар", "en" to "vet", "de" to "Tierarzt", "es" to "veterinario"
    ).forEach { (language, word) ->
        val canned = LiaResponseValidator.localizedSafeCareFallback(language)
        assertTrue(canned, canned.contains(word))
        assertFalse(canned, com.flowers.app.data.remote.PlantSafetyGuardrail.containsUnsafeAdvice(listOf(canned.substringAfterLast(". "))))
    }

    @Test fun emergencyTextPassesChemicalFilter() = listOf("uk", "ru", "en", "de", "es").forEach {
        val texts = Audience.entries.map { audience -> LiaPoisoning.emergency(it, audience) }
        assertFalse(it, com.flowers.app.data.remote.PlantSafetyGuardrail.containsUnsafeAdvice(texts))
    }
}
