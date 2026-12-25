package com.flowers.app.domain.lia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaPoisoningTest {
    private val child = "Маленька дитина пожувала листок дифенбахії. Що робити?"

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
        assertEquals(LiaPoisoning.emergency("uk"), out)
    }

    @Test fun answerWithoutDoctorGetsEmergencyFirst() {
        val out = LiaPoisoning.guard("Дифенбахія отруйна.", child, "uk", replaced = false)
        assertTrue(out.startsWith(LiaPoisoning.emergency("uk")))
        assertTrue(out.endsWith("Дифенбахія отруйна."))
    }

    @Test fun goodAnswerAndOtherQuestionsStayUntouched() {
        val good = "Негайно телефонуй лікарю."
        assertEquals(good, LiaPoisoning.guard(good, child, "uk", replaced = false))
        assertEquals("Текст.", LiaPoisoning.guard("Текст.", "Чим обробити від щитівки?", "uk", replaced = true))
    }

    @Test fun followUpAfterExposureStillGetsEmergencyWhenReplaced() {
        assertEquals(
            LiaPoisoning.emergency("uk"),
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
        val text = LiaPoisoning.emergency(it)
        assertFalse(it, com.flowers.app.data.remote.PlantSafetyGuardrail.containsUnsafeAdvice(listOf(text)))
    }
}
