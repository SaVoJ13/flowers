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
            "Додай у мильний розчин хлор.",
            "Sprühe Insektizidseifenkonzentrat auf die Blätter.",
            "Aplica jabón insecticida concentrado."
        ).forEach { assertTrue(it, PlantSafetyGuardrail.containsUnsafeAdvice(listOf(it))) }
    }

    @Test
    fun `markdown signs are removed from the reply`() {
        val reply = LiaReplyGuard.apply("## Догляд\n**Правила безпеки:**\n1. Не чекай.", "Саговник?", "uk", false)
        assertEquals("Догляд\nПравила безпеки:\n1. Не чекай.", reply)
    }
}
