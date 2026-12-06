package com.flowers.app.data.security

import android.util.Log
import com.flowers.app.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

data class AppCheckPreflightResult(
    val success: Boolean,
    val exceptionClass: String? = null,
    val sanitizedCode: String? = null
)

/**
 * Безпечна preflight-перевірка Firebase App Check перед запитом до Gemini.
 * Ніколи не зберігає й не логує сам App Check токен.
 */
object AppCheckPreflight {
    private const val TAG = "AppCheckPreflight"
    private const val PREFLIGHT_TIMEOUT_MS = 4_000L
    private val CODE_REGEX = Regex("""\b(?:code[:= ]*|HTTP\s*)([45]\d{2})\b""", RegexOption.IGNORE_CASE)

    suspend fun check(
        tokenFetcher: suspend () -> String? = {
            withTimeout(PREFLIGHT_TIMEOUT_MS) {
                Firebase.appCheck.getAppCheckToken(false).await().token
            }
        }
    ): AppCheckPreflightResult {
        return try {
            val token = tokenFetcher()
            val ok = !token.isNullOrBlank()
            val result = if (ok) {
                AppCheckPreflightResult(success = true)
            } else {
                AppCheckPreflightResult(success = false, exceptionClass = "EmptyToken")
            }
            logSafely(result)
            result
        } catch (t: Throwable) {
            val result = AppCheckPreflightResult(
                success = false,
                exceptionClass = t.javaClass.simpleName.ifBlank { t.javaClass.name },
                sanitizedCode = extractSanitizedCode(t)
            )
            logSafely(result)
            result
        }
    }

    internal fun extractSanitizedCode(t: Throwable): String? {
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < 8) {
            val msg = cur.message.orEmpty()
            val match = CODE_REGEX.find(msg)
            if (match != null) return match.groupValues[1]
            cur = cur.cause
            depth++
        }
        return null
    }

    private fun logSafely(result: AppCheckPreflightResult) {
        runCatching {
            val env = "${BuildConfig.BUILD_TYPE}/${BuildConfig.VERSION_NAME}"
            if (result.success) {
                Log.i(TAG, "AppCheck preflight [$env]: success=true")
            } else {
                Log.w(
                    TAG,
                    "AppCheck preflight [$env]: success=false, exception=${result.exceptionClass}, code=${result.sanitizedCode ?: "none"}"
                )
            }
        }
    }
}
