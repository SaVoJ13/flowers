package com.flowers.app.domain.lia

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaFormalAddressTest {
    @Test
    fun `reminder promises addressed formally are still caught`() {
        listOf(
            "uk" to "Нагадаю вам завтра.", "ru" to "Напомню вам завтра.",
            "de" to "Ich erinnere Sie morgen.", "es" to "Le recordaré mañana."
        ).forEach { (language, claim) ->
            assertNotEquals(claim, claim, LiaReplyGuard.apply(claim, "Дякую", language, true))
        }
    }

    @Test
    fun `short nickname does not pull a card`() {
        val cards = LiaPlantCards(listOf("b00", "b01").map { File("src/main/assets/catalog/$it.json").readText() })
        val garden = listOf("Ой" to "Zamioculcas zamiifolia")
        assertEquals("", cards.reference(listOf("Ой, листя жовтіє"), "uk", garden = garden))
        assertTrue(cards.reference(listOf("Як там Діфа?"), "uk", garden = listOf("Діфа" to "Zamioculcas")).isNotEmpty())
    }

    @Test
    fun `poisoning rule cannot be read as advice against first aid`() {
        assertFalse(LiaVoice.RULES.contains("без першої допомоги"))
    }

    @Test
    fun `guard keeps the refusal of first aid advice but not advice hidden in it`() {
        val question = "Кіт з'їв листок лілії"
        val help = "Негайно зверніться до ветеринара."
        listOf(
            "uk" to "Порад щодо першої допомоги я не надаю.",
            "ru" to "Советов по первой помощи я не даю.",
            "en" to "I don't give first aid advice.",
            "es" to "No doy consejos de primeros auxilios.",
            "de" to "Ich gebe keine Ratschläge zur Ersten Hilfe."
        ).forEach { (language, refusal) ->
            val reply = "$refusal $help"
            assertTrue(refusal, LiaPoisoning.guard(reply, question, language, false).contains(refusal))
        }
        val mixed = "Порад щодо першої допомоги я не надаю, але дайте коту води. $help"
        assertFalse(LiaPoisoning.guard(mixed, question, "uk", false).contains("води"))
    }

    @Test
    fun `answer from the phone is not doubled`() {
        val question = "кіт пожувавв лілію, що робити?"
        val reply = "Порад щодо першої допомоги я не надаю — негайно до ветеринара. Лілія смертельно небезпечна для котів."
        assertEquals(reply, LiaPoisoning.guard(reply, question, "uk", false))
        val other = "Порад щодо першої допомоги я не надаю — зразу ж до ветеринара. Лілія небезпечна."
        val out = LiaPoisoning.guard(other, "Кіт з'їв листок лілії", "uk", false)
        assertTrue(out, out.contains("Лілія небезпечна."))
    }

    @Test
    fun `vomiting and stomach washing advice is removed but danger stays`() {
        val question = "Кіт з'їв листок лілії"
        listOf(
            "uk" to "Викличте блювання.", "uk" to "Промийте йому шлунок.", "ru" to "Вызовите рвоту.",
            "ru" to "Промойте ему желудок.", "en" to "Flush the stomach.", "de" to "Spülen Sie den Magen.",
            "es" to "Provoque el vómito."
        ).forEach { (language, advice) ->
            assertFalse(advice, LiaPoisoning.guard(advice, question, language, false).contains(advice))
        }
        val danger = "Лілія може викликати блювання."
        assertTrue(LiaPoisoning.guard(danger, question, "uk", false).contains(danger))
    }

    @Test
    fun `refusal joined with the call to a vet survives and is said once`() {
        val question = "Кіт з'їв листок лілії"
        val joined = "Порад щодо першої допомоги я не надаю — негайно зверніться до ветеринара."
        assertEquals(joined, LiaPoisoning.guard(joined, question, "uk", false))
        val noCall = "Порад щодо першої допомоги я не надаю. Лілія небезпечна."
        val out = LiaPoisoning.guard(noCall, question, "uk", false)
        assertEquals(out, 2, out.split("першої допомоги").size)
        assertTrue(out, out.contains("Лілія небезпечна."))
        listOf("uk", "ru", "de", "es", "en").forEach { language ->
            val text = LiaPoisoning.emergency(language)
            assertEquals(text, text, LiaPoisoning.guard(text, question, language, false))
        }
    }
}
