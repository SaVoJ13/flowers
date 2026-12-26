package com.flowers.app.domain.lia

import com.flowers.app.data.local.LiaTopicMemory
import com.flowers.app.data.local.entity.PlantEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaPersonalizationTest {
    @Test fun `direct requests are recognized in five languages`() {
        assertEquals(LiaStyleRequest.SHORTER, LiaPersonalization.detect("Відповідай коротше, будь ласка"))
        assertEquals(LiaStyleRequest.SHORTER, LiaPersonalization.detect("Отвечай короче"))
        assertEquals(LiaStyleRequest.SHORTER, LiaPersonalization.detect("Please keep your answers short"))
        assertEquals(LiaStyleRequest.SHORTER, LiaPersonalization.detect("Antworte kürzer"))
        assertEquals(LiaStyleRequest.SHORTER, LiaPersonalization.detect("Responde más corto"))
        assertEquals(LiaStyleRequest.NO_JOKES, LiaPersonalization.detect("Без жартів, будь ласка"))
        assertEquals(LiaStyleRequest.NO_JOKES, LiaPersonalization.detect("no jokes"))
        assertEquals(LiaStyleRequest.STOP_REMINDERS, LiaPersonalization.detect("Не нагадуй про це"))
        assertEquals(LiaStyleRequest.STOP_REMINDERS, LiaPersonalization.detect("don't remind me"))
        assertEquals(LiaStyleRequest.STOP_REMINDERS, LiaPersonalization.detect("Больше не напоминай"))
        assertEquals(LiaStyleRequest.SHORTER, LiaPersonalization.detect("Коротше, будь ласка"))
        assertEquals(LiaStyleRequest.SHORTER, LiaPersonalization.detect("Покороче"))
        assertEquals(LiaStyleRequest.NO_JOKES, LiaPersonalization.detect("Досить жартувати"))
    }

    @Test fun `ordinary talk and negated wishes are not requests`() {
        assertNull(LiaPersonalization.detect("Листок став коротшим і підсох"))
        assertNull(LiaPersonalization.detect("Як часто поливати монстеру?"))
        assertNull(LiaPersonalization.detect("не відповідай коротше"))
        assertNull(LiaPersonalization.detect("Це не жарти, листок гниє"))
        assertNull(LiaPersonalization.detect("Ich erinnere mich nicht, wann ich gegossen habe"))
        assertNull(LiaPersonalization.detect("Keep it short and bushy when pruning"))
    }

    @Test fun `style rules are empty until the person agrees`() {
        assertEquals("", LiaStyle().rules())
        assertTrue(LiaStyle(shortAnswers = true).rules().contains("коротко"))
        assertTrue(LiaStyle(noJokes = true).rules().contains("без жартів"))
        assertTrue(LiaStyle(shortAnswers = true).rules().contains("Правила безпеки"))
        assertTrue(LiaStyle(noJokes = true).rules().contains("ознаки отруєння"))
    }

    @Test fun `muted plant has no topics until reminders are brought back`() {
        val stored = mutableMapOf<String, String>()
        val memory = LiaTopicMemory(read = { stored[it] }, write = { k, v -> stored[k] = v })
        val plant = PlantEntity(id = 1L, customName = "Монстера", createdAt = 5L)
        assertFalse(memory.isMuted(1L, 5L))
        memory.mute(1L, 5L, nowMillis = 100L)
        assertTrue(memory.isMuted(1L, 5L))
        assertFalse(memory.isMuted(2L, 5L))
        assertTrue(LiaTopics.candidates(listOf(plant), emptyMap(), emptyMap(), memory::state, 1L) { memory.isMuted(it.id, it.createdAt) }.isEmpty())
        memory.resetMutes(nowMillis = 200L)
        assertFalse(memory.isMuted(1L, 5L))
    }
}
