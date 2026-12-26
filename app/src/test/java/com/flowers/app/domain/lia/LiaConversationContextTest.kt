package com.flowers.app.domain.lia

import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.domain.PlantChatContextBuilder
import org.junit.Assert.*
import org.junit.Test

class LiaConversationContextTest {
    @Test
    fun `a general conversation excludes unrelated chats and plant passports`() {
        val prompt = LiaConversationContext.build(
            "Які рослини ростуть у тіні?", "uk", emptyList(),
            source = listOf(LiaContextLine(MessageRole.USER, "Приватна нотатка"))
        )
        assertFalse(prompt.userPrompt.contains("Приватна нотатка"))
        assertFalse(prompt.userPrompt.contains("<plant_passport>"))
    }

    @Test
    fun `selected context keeps authors and prioritizes an older matching message within budget`() {
        val older = LiaContextLine(MessageRole.USER, "Перший квітконос у Мії")
        val later = List(12) { LiaContextLine(MessageRole.MODEL, "Довга репліка ".repeat(100)) }
        val current = List(6) { LiaContextLine(MessageRole.USER, "Опис рослини ".repeat(100)) }
        val prompt = LiaConversationContext.build(
            "Згадай про квітконос у Мії " + "листок ".repeat(100),
            "uk", current, "Мія", listOf(older) + later
        )
        assertTrue(prompt.userPrompt.contains("USER: Перший квітконос у Мії"))
        assertTrue(prompt.userPrompt.contains("MODEL:"))
        assertTrue(prompt.combinedPrompt.length <= PlantChatContextBuilder.MAX_TOTAL_PROMPT_CHARS)
    }

    @Test
    fun `a plant name is matched as a whole phrase`() {
        assertTrue(LiaConversationContext.asksForPriorChat("Згадай чат про Марта"))
        assertTrue(LiaConversationContext.matchesTitle("Згадай (МАРТА).", "Марта"))
        assertFalse(LiaConversationContext.matchesTitle("Згадай Мартас", "Марта"))
    }

    @Test
    fun `both chats share one voice`() {
        val prompt = LiaConversationContext.build("Привіт", "uk", emptyList())
        assertTrue(prompt.systemInstruction.contains(LiaVoice.RULES))
        assertTrue(prompt.systemInstruction.contains("назви всі ймовірні причини"))
        assertTrue(prompt.systemInstruction.contains("навіть якщо їх немає в <garden>"))
        assertTrue(!prompt.systemInstruction.contains("додано фото"))
        assertTrue(LiaConversationContext.build("Що з нею?", "uk", emptyList(), hasPhoto = true).systemInstruction.contains("додано фото"))
    }

    @Test
    fun `long answer is cut at a sentence boundary`() {
        val text = "Перше речення про ґрунт. ".repeat(200)
        val cut = LiaResponseValidator.boundAtSentence(text, LiaResponseValidator.MAX_MESSAGE_LENGTH)
        assertTrue(cut.length <= LiaResponseValidator.MAX_MESSAGE_LENGTH)
        assertTrue(cut.endsWith("."))
        val oneLine = LiaResponseValidator.boundAtSentence("слово ".repeat(700), LiaResponseValidator.MAX_MESSAGE_LENGTH)
        assertTrue(oneLine.length <= LiaResponseValidator.MAX_MESSAGE_LENGTH)
        assertTrue(oneLine.endsWith("слово…"))
    }
}
