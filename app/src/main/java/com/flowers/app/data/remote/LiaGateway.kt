package com.flowers.app.data.remote

import android.graphics.Bitmap

/**
 * Один виклик Лії через наш сервер (TASK-062). Без шлюзу [GeminiPlantService] звертається до Firebase AI Logic напряму.
 * [actionId] один на дію людини: автоповтори чату під ним не коштують другої монети, тому сервер отримує
 * незмінний [userPrompt], а поправки додає сам за [unverifiedMeasures] і [safetyRetry].
 */
data class LiaCall(
    val kind: Kind,
    val actionId: String,
    val language: String,
    /** Лише для картки: запит для неї складає сервер. */
    val plantQuery: String = "",
    val systemInstruction: String = "",
    val userPrompt: String = "",
    val image: Bitmap? = null,
    val unverifiedMeasures: List<String> = emptyList(),
    val safetyRetry: Boolean = false
) {
    enum class Kind(val wire: String) { CARD("card"), IDENTIFY("identify"), DIAGNOSE("diagnose"), CHAT("chat") }
}

fun interface LiaGateway {
    suspend fun generate(call: LiaCall): RawChatGenerationResponse
}

/** Відмова сервера: лише код callable-функції та причина, без текстів людини. */
class LiaServerException(val code: String, val reason: String?, cause: Throwable? = null) :
    Exception("Lia server: $code ${reason.orEmpty()}", cause)
