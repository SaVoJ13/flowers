package com.flowers.app.domain.lia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaReplyGuardTest {
    private val notice = "Сама з чату я нічого не записую й не видаляю"

    private fun apply(reply: String, user: String = "ok", history: Boolean = true, lang: String = "uk") =
        LiaReplyGuard.apply(reply, user, lang, history)

    @Test
    fun `invented actions from the phone run are removed`() {
        val removed = apply("Я прибрала фікус зі списку. 🌿", "Прибери його зі списку.")
        assertTrue(removed, removed.startsWith(notice) && removed.endsWith("зникне й історія догляду."))
        assertTrue(apply("Запишую полив спатифіллума.", "Запиши, що сьогодні полито.").startsWith(notice))
        val echo = apply("Прибрати спатифіллум із переліку.", "Прибери цю рослину зі списку.")
        assertFalse(echo, echo.contains("переліку."))
    }

    @Test
    fun `explanation copied by the model is not shown twice`() {
        val full = apply("Гаразд.", "Прибери його зі списку.").substringAfter("\n\n")
        assertEquals(full, apply("$full Прибираю.", "Прибери його зі списку."))
        assertEquals(full, apply(full, "Прибери його зі списку."))
        assertEquals(full, apply("$full Прибираю.", "Усунення цю рослину зі списку"))
    }

    @Test
    fun `claim after an opening word is removed`() {
        listOf(
            "Зробила, прибрала його зі списку.",
            "Зрозуміла, прибираю спатифілум із твого списку."
        ).forEach { reply ->
            assertFalse(reply, apply(reply, "Прибери цю рослину зі списку.").contains(reply))
        }
    }

    @Test
    fun `claims are removed in every language`() {
        listOf(
            "uk" to "Добре, я це записала.",
            "uk" to "Нагадаю тобі через тиждень.",
            "uk" to "Готово, полив відмічено.",
            "uk" to "Нагадування поставила на завтра.",
            "uk" to "Я додала нагадування.",
            "ru" to "Я это записала.",
            "ru" to "Напомню тебе завтра.",
            "ru" to "Готово, полив записан.",
            "en" to "I've added a reminder.",
            "en" to "I've set a reminder for tomorrow.",
            "en" to "I'll remember that.",
            "en" to "Done, watering logged.",
            "de" to "Ich habe das notiert.",
            "de" to "Das Gießen ist notiert.",
            "es" to "Lo anoto.",
            "es" to "Listo, riego anotado.",
            "es" to "Te lo recuerdo mañana."
        ).forEach { (lang, reply) ->
            assertFalse(reply, apply(reply, lang = lang).contains(reply))
        }
    }

    @Test
    fun `urgent advice is never lost`() {
        listOf(
            "Негайно зателефонуй ветеринару." to "Запиши полив. І кіт з'їв листок, що робити?",
            "Я це записала. Негайно звернися до ветеринара." to "Кіт погриз лист",
            "Call your vet right away." to "Please remove it from my list, my dog just chewed it!",
            "Немедленно звони врачу." to "Удали её из списка, ребёнок съел лист!",
            "Ich habe das notiert. Ruf sofort den Tierarzt an." to "Die Katze!",
            "Lo anoto. Llama al veterinario." to "¡El gato!"
        ).forEach { (reply, user) ->
            val advice = reply.substringAfter("записала. ").substringAfter("notiert. ").substringAfter("anoto. ")
            assertTrue(reply, apply(reply, user).startsWith(advice))
        }
    }

    @Test
    fun `warnings and advice survive even when phrased like a claim`() {
        listOf(
            "uk" to "Позначу головне: тримай подалі від кота, листя токсичне.",
            "ru" to "Отмечу: сок токсичен, работай в перчатках.",
            "en" to "I've noted the plant is toxic to cats, so keep it out of reach.",
            "uk" to "Запишу коротко: полив раз на тиждень.",
            "uk" to "Я це записала, а ще перевір ґрунт.",
            "en" to "I noted that the plant sits near a cold window, so move it.",
            "de" to "Ich entferne die Zweifel: Es ist Staunässe."
        ).forEach { (lang, reply) ->
            assertTrue(reply, apply(reply, lang = lang).startsWith(reply))
        }
    }

    @Test
    fun `ordinary questions and advice stay untouched`() {
        listOf(
            "Постав діагноз: чому полита, а в'яне?",
            "Видали мені сумнів: це рослина отруйна?",
            "Прибери сухі листки зі списку проблем? Чи як їх прибрати?",
            "Створи план поливу",
            "Remove the dead leaves from the plant?",
            "Set the pot near the window and add water?",
            "Wie entferne ich Läuse? Lösche ich die Blätter?",
            "Quita las hojas secas de la planta?",
            "¿Recuérdame cuánto regar?",
            "Anota: ¿cuánta luz necesita?"
        ).forEach { assertEquals(it, "Перевір ґрунт.", apply("Перевір ґрунт.", it)) }
        listOf(
            "Я нічого не записую без тебе.",
            "У журналі записано полив 12 грудня.",
            "Як давно ти це записала?",
            "Додам ще одне: перевір піддон.",
            "Нагадаю: спершу перевір ґрунт.",
            "Я б прибрала сухі листки ножицями.",
            "Я бы убрала сухие листья.",
            "Я запам'ятала б, але бачу лише цю розмову.",
            "I'm adding one thing: check the drainage holes.",
            "I'm marking this as low risk for now.",
            "Ich erinnere dich: erst die Erde prüfen.",
            "Te recordaré que no necesita abono en invierno.",
            "Registro mucha humedad en tu descripción.",
            "Я помилилася: це калатея.",
            "Вітаю! Перше цвітіння 🌿"
        ).forEach { assertEquals(it, apply(it)) }
    }

    @Test
    fun `repeated greeting is removed only inside a conversation`() {
        assertEquals("Жовтий лист буває.", apply("Привіт! жовтий лист буває.", "Нижній."))
        assertEquals("Привіт! Я Лія.", apply("Привіт! Я Лія.", "А ти хто?", history = false))
        assertEquals("Привіт. Як Біла?", apply("Привіт. Як Біла?", "Привіт, давно мене не було."))
        assertEquals("Привіт, Біла! Росте.", apply("Привіт, Біла! Росте.", "Дивись."))
    }
}
