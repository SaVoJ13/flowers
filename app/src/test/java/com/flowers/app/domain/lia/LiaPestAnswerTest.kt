package com.flowers.app.domain.lia

import com.flowers.app.data.remote.PlantSafetyGuardrail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaPestAnswerTest {
    @Test
    fun `insecticidal soap is allowed but other insecticides are not`() {
        listOf(
            "Протри листя інсектицидним милом за інструкцією на упаковці.",
            "Используй инсектицидное мыло по инструкции.",
            "Use insecticidal soap as the label says.",
            "Nutze Insektizidseife nach Packungsangabe.",
            "Usa jabón insecticida según el envase."
        ).forEach { assertFalse(it, PlantSafetyGuardrail.containsUnsafeAdvice(listOf(it))) }
        listOf(
            "Обробіть інсектицидом.",
            "Розведи інсектицидний концентрат.",
            "Use an insecticide spray.",
            "Додай у мильний розчин хлор."
        ).forEach { assertTrue(it, PlantSafetyGuardrail.containsUnsafeAdvice(listOf(it))) }
    }

    @Test
    fun `markdown signs are removed from the reply`() {
        val reply = LiaReplyGuard.apply("## Догляд\n**Правила безпеки:**\n1. Не чекай.", "Саговник?", "uk", false)
        assertEquals("Догляд\nПравила безпеки:\n1. Не чекай.", reply)
    }

    @Test
    fun `fighting pests is not a poisoning report`() {
        listOf(
            "Я хочу отруїти слимаків",
            "Чим отруїти мурах, якщо вдома кіт?",
            "Я отруїла слимаків",
            "Я хочу отравить слизней",
            "I poisoned the slugs",
            "Ich habe die Schnecken vergiftet",
            "Quiero envenenar las babosas, tengo un gato"
        ).forEach { assertFalse(it, LiaPoisoning.isExposure(it)) }
        listOf(
            "Я отруїлась",
            "Кіт міг отруїтися?",
            "Мене отруїло це листя",
            "Моя собака отравилась",
            "I think my cat was poisoned"
        ).forEach { assertTrue(it, LiaPoisoning.isExposure(it)) }
    }
}
