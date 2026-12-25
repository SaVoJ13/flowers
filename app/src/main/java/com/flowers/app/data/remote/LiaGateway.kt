package com.flowers.app.data.remote

import android.graphics.Bitmap
import com.flowers.app.domain.lia.UngroundedFacts

enum class LiaPhotoKind { IDENTIFY, DIAGNOSE }

/**
 * Шлях запиту до моделі (TASK-062). Зараз — Firebase AI Logic; далі з'явиться серверна реалізація.
 * Параметри відповідають тому, що приймає серверна функція: для картки — лише назва й мова,
 * поправка про вигадані розміри передається окремо від тексту людини.
 */
interface LiaGateway {
    suspend fun card(plantQuery: String, language: String): String?

    suspend fun photo(kind: LiaPhotoKind, bitmap: Bitmap?, prompt: String): RawChatGenerationResponse

    suspend fun chat(
        systemInstruction: String,
        userPrompt: String,
        bitmap: Bitmap?,
        unverifiedMeasures: List<String>,
        safetyRetry: Boolean
    ): RawChatGenerationResponse

    /** null, якщо шлях не вміє рахувати токени заздалегідь. */
    suspend fun countChatTokens(systemInstruction: String, userPrompt: String, bitmap: Bitmap?): Int?

    companion object {
        fun chatUserText(userPrompt: String, unverifiedMeasures: List<String>, safetyRetry: Boolean = false): String {
            val sizeNote = if (unverifiedMeasures.isEmpty()) "" else UngroundedFacts.correctionNote(unverifiedMeasures)
            val safetyNote = if (safetyRetry) PlantSafetyGuardrail.retryNote() else ""
            return userPrompt + sizeNote + safetyNote
        }
    }
}
