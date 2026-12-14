package com.flowers.app.domain.lia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaReplyGuardTest {
    private val cannot = "З чату я нічого не змінюю в застосунку."

    private fun apply(reply: String, user: String, history: Boolean = true, lang: String = "uk") =
        LiaReplyGuard.apply(reply, user, lang, history)

    @Test
    fun `invented actions from the phone run are replaced`() {
        assertTrue(apply("Я прибрала фікус зі списку. 🌿", "Прибери його зі списку.").startsWith(cannot))
        assertTrue(apply("Запишую полив спатифіллума.", "Запиши, що сьогодні полито.").startsWith(cannot))
        assertTrue(apply("Прибрати спатифіллум із переліку.", "Прибери цю рослину зі списку.").startsWith(cannot))
    }

    @Test
    fun `claims are caught without a command in every language`() {
        listOf(
            "uk" to "Добре, я це записала.",
            "uk" to "Нагадаю тобі через тиждень.",
            "uk" to "Полив записано.",
            "uk" to "Я додала нагадування.",
            "ru" to "Я это записала.",
            "en" to "I've added a reminder.",
            "en" to "I'll remember that.",
            "de" to "Ich habe das notiert.",
            "es" to "Lo anoto."
        ).forEach { (lang, reply) ->
            assertFalse(reply, apply(reply, "ok", lang = lang) == reply)
        }
    }

    @Test
    fun `delete command warns that history disappears`() {
        assertTrue(apply("Гаразд.", "Прибери його зі списку.").endsWith("зникне й історія догляду."))
    }

    @Test
    fun `ordinary replies stay untouched`() {
        listOf(
            "Я нічого не записую без тебе.",
            "У журналі записано полив 12 грудня.",
            "Як давно ти це записала?",
            "Додам ще одне: перевір піддон.",
            "Нагадаю: спершу перевір ґрунт.",
            "Я помилилася: це калатея.",
            "Вітаю! Перше цвітіння 🌿"
        ).forEach { assertEquals(it, apply(it, "Нагадай, як часто її поливати?")) }
        assertEquals("Перевір ґрунт.", apply("Перевір ґрунт.", "Додай трохи пояснень"))
    }

    @Test
    fun `repeated greeting is removed only inside a conversation`() {
        assertEquals("Жовтий лист буває.", apply("Привіт! жовтий лист буває.", "Нижній."))
        assertEquals("Привіт! Я Лія.", apply("Привіт! Я Лія.", "А ти хто?", history = false))
        assertEquals("Привіт. Як Біла?", apply("Привіт. Як Біла?", "Привіт, давно мене не було."))
    }
}
