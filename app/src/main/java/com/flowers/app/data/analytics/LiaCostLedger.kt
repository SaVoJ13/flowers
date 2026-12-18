package com.flowers.app.data.analytics

import com.flowers.app.data.remote.GeminiModelChoice
import java.io.File
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

enum class LiaCostFeature { CHAT, PHOTO_ANALYSIS, PLAN_CREATE, PLAN_UPDATE }

enum class LiaGenerationOutcome { RESPONSE, INVALID_RESPONSE, TIMEOUT, ERROR, CANCELLED }

data class LiaBillableTokens(
    val input: Int,
    val cachedInput: Int,
    val output: Int,
    val thinking: Int
) {
    // USD per million tokens за вибраною моделлю (GeminiModelChoice); кешований вхід умовно 10% (не підтверджено).
    fun estimatedUsd(model: String = GeminiModelChoice.current): Double {
        val price = GeminiModelChoice.optionFor(model)
        return ((input - cachedInput).coerceAtLeast(0) * price.inputUsd + cachedInput * price.inputUsd * 0.1 +
            (output.toLong() + thinking) * price.outputUsd) / 1_000_000
    }
}

class LiaCostLedger(private val file: File) {

    fun record(
        feature: LiaCostFeature,
        hasPhoto: Boolean,
        outcome: LiaGenerationOutcome,
        tokens: LiaBillableTokens?
    ) = synchronized(fileLock) {
        val day = Instant.now().truncatedTo(ChronoUnit.DAYS).atOffset(ZoneOffset.UTC).toLocalDate()
        file.appendText(
            listOf(
                day, GeminiModelChoice.current, feature.name, hasPhoto, outcome.name,
                tokens?.input, tokens?.cachedInput, tokens?.output, tokens?.thinking,
                tokens?.estimatedUsd()?.let { java.math.BigDecimal.valueOf(it).toPlainString() },
                if (tokens == null) "" else "gemini_standard_2026-12-11"
            ).joinToString(",") { it?.toString().orEmpty() } + "\n"
        )
    }

    fun export(output: OutputStream) = synchronized(fileLock) {
        output.write(HEADER.toByteArray(Charsets.UTF_8))
        if (file.exists()) file.inputStream().use { it.copyTo(output) }
    }

    private companion object {
        val fileLock = Any()
        const val HEADER =
            "date_utc,model,feature,has_photo,outcome,input_tokens,cached_input_tokens," +
                "output_tokens,thinking_tokens,estimated_usd,tariff\n"
    }
}
