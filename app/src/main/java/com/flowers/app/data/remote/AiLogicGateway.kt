package com.flowers.app.data.remote

import android.graphics.Bitmap
import com.google.firebase.ai.type.content

/** Виклик моделі напряму з телефона через Firebase AI Logic. */
class AiLogicGateway : LiaGateway {
    override suspend fun card(plantQuery: String, language: String): String? =
        GeminiPlantService.defaultModel().generateContent(AiPrompt.plantCareCard(plantQuery, language)).text

    override suspend fun photo(kind: LiaPhotoKind, bitmap: Bitmap?, prompt: String): RawChatGenerationResponse {
        val response = GeminiPlantService.defaultModel().generateContent(content {
            bitmap?.let { image(it) }
            text(prompt)
        })
        return RawChatGenerationResponse(text = response.text, billableTokens = response.billableTokens())
    }

    override suspend fun chat(
        systemInstruction: String,
        userPrompt: String,
        bitmap: Bitmap?,
        unverifiedMeasures: List<String>,
        safetyRetry: Boolean
    ): RawChatGenerationResponse {
        val userText = LiaGateway.chatUserText(userPrompt, unverifiedMeasures, safetyRetry)
        val model = GeminiPlantService.createChatGenerativeModel(systemInstruction)
        val response = if (bitmap == null) model.generateContent(userText)
        else model.generateContent(content {
            image(bitmap)
            text(userText)
        })
        val usage = response.usageMetadata
        return RawChatGenerationResponse(
            text = response.text,
            promptTokenCount = usage?.promptTokenCount,
            outputTokenCount = usage?.candidatesTokenCount,
            totalTokenCount = usage?.totalTokenCount,
            billableTokens = response.billableTokens()
        )
    }

    override suspend fun countChatTokens(systemInstruction: String, userPrompt: String, bitmap: Bitmap?): Int? {
        val model = GeminiPlantService.createChatGenerativeModel(systemInstruction)
        val response = if (bitmap != null) model.countTokens(content {
            image(bitmap)
            text(userPrompt)
        }) else model.countTokens(userPrompt)
        return response.totalTokens
    }
}
