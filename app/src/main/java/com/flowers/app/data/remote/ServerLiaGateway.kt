package com.flowers.app.data.remote

import android.graphics.Bitmap
import android.util.Base64
import com.flowers.app.data.analytics.LiaBillableTokens
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.auth
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.HttpsCallableOptions
import com.google.firebase.functions.functions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Виклик функції `liaGenerate`: анонімний вхід перед першим запитом, одноразовий токен App Check.
 * Увімкнено лише прапорцем `BuildConfig.LIA_SERVER`; функція ще не розгорнута.
 */
class ServerLiaGateway : LiaGateway {

    override suspend fun generate(call: LiaCall): RawChatGenerationResponse {
        val auth = Firebase.auth
        if (auth.currentUser == null) {
            try {
                auth.signInAnonymously().await()
            } catch (e: FirebaseNetworkException) {
                throw java.io.IOException("Anonymous sign-in: no network", e)
            } catch (e: FirebaseException) {
                throw LiaServerException("UNAUTHENTICATED", "SIGN_IN", e)
            }
        }
        val callable = Firebase.functions(REGION).getHttpsCallable(
            FUNCTION, HttpsCallableOptions.Builder().setLimitedUseAppCheckTokens(true).build()
        )
        // Довше за тайм-аут функції (120 с).
        callable.setTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        val data = try {
            callable.call(payload(call, call.image?.let(::jpegBase64).orEmpty())).await().getData()
        } catch (e: FirebaseFunctionsException) {
            val reason = (e.details as? Map<*, *>)?.get("reason") as? String
            throw LiaServerException(e.code.name, reason, e)
        }
        return parse(data)
    }

    private fun jpegBase64(bitmap: Bitmap): String {
        val bytes = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, bytes)
        return Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            val error = task.exception
            if (error != null) continuation.resumeWithException(error)
            else if (task.isCanceled) continuation.cancel()
            else continuation.resume(task.result)
        }
    }

    companion object {
        private const val REGION = "europe-west1"
        private const val FUNCTION = "liaGenerate"
        private const val TIMEOUT_SECONDS = 130L
        /** Так стискає фото й Firebase AI Logic SDK. */
        private const val JPEG_QUALITY = 80

        /** Поля, які приймає `parseRequest` на сервері. */
        internal fun payload(call: LiaCall, imageBase64: String): Map<String, Any> = mapOf(
            "kind" to call.kind.wire,
            "actionId" to call.actionId,
            "language" to call.language,
            "plantQuery" to call.plantQuery,
            "systemInstruction" to call.systemInstruction,
            "userPrompt" to call.userPrompt,
            "image" to imageBase64,
            "unverifiedMeasures" to call.unverifiedMeasures.take(MAX_MEASURES),
            "safetyRetry" to call.safetyRetry
        )

        private const val MAX_MEASURES = 5

        internal fun parse(data: Any?): RawChatGenerationResponse {
            val body = data as? Map<*, *>
            val text = body?.get("text") as? String ?: throw LiaServerException("INTERNAL", "BAD_RESPONSE")
            val tokens = body["tokens"] as? Map<*, *>
            fun count(name: String) = (tokens?.get(name) as? Number)?.toInt()
            val prompt = count("promptTokenCount")
            val output = count("candidatesTokenCount")
            return RawChatGenerationResponse(
                text = text,
                promptTokenCount = prompt,
                outputTokenCount = output,
                totalTokenCount = count("totalTokenCount"),
                billableTokens = prompt?.let {
                    LiaBillableTokens(it, count("cachedContentTokenCount") ?: 0, output ?: 0, count("thoughtsTokenCount") ?: 0)
                }
            )
        }
    }
}
