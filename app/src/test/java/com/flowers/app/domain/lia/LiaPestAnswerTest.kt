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

    @Test
    fun `fighting pests is not a poisoning report`() {
        listOf(
            "Я хочу отруїти слимаків",
            "Чим отруїти мурах, якщо вдома кіт?",
            "Я отруїла слимаків",
            "Як отруїти мошок, якщо вдома кіт?",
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
            "I think my cat was poisoned",
            "Сусід хотів отруїти мого собаку, він лежить і не встає",
            "Хтось намагався отруїти мого кота, йому погано",
            "Alguien intentó envenenar a mi perro, está temblando",
            "Чи могла ця рослина отруїти мою дитину?",
            "¿Pudo la planta envenenar a mi gato?",
            "Мій пес отруївся слимаками",
            "Кіт отруївся жуком",
            "Кіт отруївся слимаковою приманкою",
            "Моя собака отравилась слизнями",
            "I poisoned the slugs and now my dog is shaking",
            "Я отруїла слимаків, і тепер кіт блює",
            "Я отравила слизней, теперь собаку рвёт",
            "Envenené las babosas y ahora mi perro vomita",
            "I poisoned the slugs and now my dog has collapsed",
            "I poisoned the slugs and my dog is foaming at the mouth",
            "I poisoned the slugs, my dog is throwing up",
            "I poisoned the mice and my cat died",
            "I poisoned the mice, my cat caught one",
            "Я отруїла слимаків, а в кота піна з рота",
            "Я отруїла слимаків, а пес не встає",
            "Я отравила слизней, собаке стало нехорошо",
            "Envenené las babosas y mi perro no respira",
            "Мою собаку отруїв слимак",
            "Мого кота отруїв жук",
            "Кота отруїла гусениця",
            "My dog found poisoned slug pellets"
        ).forEach { assertTrue(it, LiaPoisoning.isExposure(it)) }
    }
}
