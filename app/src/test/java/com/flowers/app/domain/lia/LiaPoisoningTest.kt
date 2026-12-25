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
        "Mi hijo mordió una hoja de difenbaquia"
    ).forEach { assertTrue(it, LiaPoisoning.isExposure(it)) }

    @Test fun ordinaryQuestionsAreNotExposure() = listOf(
        "Мені подарували букет з лілеями, вдома кіт. Це проблема?",
        "Хочу саговник (цикас), а в мене собака. Можна?",
        "Чи безпечна пілея пеперомієподібна для кота?",
        "Слимаки з'їли листя хости",
        "Хто погриз листя монстери?",
        "Листя має трохи синій відтінок, я полив учора",
        "Is pilea a bit risky for cats?"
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

    @Test fun emergencyTextPassesChemicalFilter() = listOf("uk", "ru", "en", "de", "es").forEach {
        val text = LiaPoisoning.emergency(it)
        assertFalse(it, com.flowers.app.data.remote.PlantSafetyGuardrail.containsUnsafeAdvice(listOf(text)))
    }
}
