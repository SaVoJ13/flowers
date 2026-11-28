package com.flowers.app.data.remote

import com.flowers.app.domain.PlantChatPrompt
import kotlin.math.ceil

/**
 * Метрики споживання токенів для запиту персонального ШІ-чату (TASK-056 / PR №45).
 *
 * Чітке розмежування джерел значень:
 * 1. `usageMetadata` ([sdkPromptTokens], [sdkOutputTokens], [sdkTotalTokens] у `GenerateContentResponse.usageMetadata`) —
 *    **фактичні серверні значення**, коли вони надійшли у відповіді від Firebase AI Logic SDK.
 * 2. `countTokens` ([precountedPromptTokens] із `GenerativeModel.countTokens`) —
 *    **фактичний попередній підрахунок**, коли цей метод SDK було викликано.
 * 3. [PlantChatTokenEstimator] — **приблизна локальна оцінка**, яка використовується виключно як фолбек
 *    ([isEstimatedFallback] == `true`), якщо серверні значення `usageMetadata` відсутні (наприклад, у мок-тестах).
 *    Приблизні значення (зокрема орієнтир ~2000 токенів для фото-запиту) НЕ є гарантовано фактичними.
 *
 * Повні промпти, зображення або приватні дані рослин ніколи не записуються в журнали.
 */
data class PlantChatTokenUsage(
    val promptTokens: Int = 0,
    val outputTokens: Int = 0,
    val totalTokens: Int = 0,
    val precountedPromptTokens: Int? = null,
    val approximatePhotoRequestTokens: Int = 0,
    val hasPhoto: Boolean = false,
    val isEstimatedFallback: Boolean = true
)

/**
 * Калькулятор **приблизної локальної оцінки** обсягу токенів та агрегатор фактичних метаданих
 * `usageMetadata` і `countTokens` без логування приватного вмісту.
 *
 * Важливо: розрахунки цього класу є лише приблизною оцінкою на випадок відсутності серверних значень
 * від SDK і ніколи не повинні трактуватися як гарантована фактична токенізація сервера Gemini.
 */
object PlantChatTokenEstimator {
    const val TOKENS_PER_IMAGE_TILE = 258
    const val IMAGE_TILE_DIMENSION_PX = 768
    const val SMALL_IMAGE_THRESHOLD_PX = 384
    const val DEFAULT_PHOTO_DIMENSION_PX = 1536

    /**
     * Оцінює приблизну кількість токенів для одного зображення за правилом тайлів Gemini API
     * (зображення <= 384 px по обох сторонах = 258 токенів; більші розбиваються на тайли 768x768 по 258 токенів).
     */
    fun estimateImageTokens(
        widthPx: Int = DEFAULT_PHOTO_DIMENSION_PX,
        heightPx: Int = DEFAULT_PHOTO_DIMENSION_PX
    ): Int {
        if (widthPx <= 0 || heightPx <= 0) return 0
        if (widthPx <= SMALL_IMAGE_THRESHOLD_PX && heightPx <= SMALL_IMAGE_THRESHOLD_PX) {
            return TOKENS_PER_IMAGE_TILE
        }
        val tilesX = ceil(widthPx.toDouble() / IMAGE_TILE_DIMENSION_PX.toDouble()).toInt().coerceAtLeast(1)
        val tilesY = ceil(heightPx.toDouble() / IMAGE_TILE_DIMENSION_PX.toDouble()).toInt().coerceAtLeast(1)
        return tilesX * tilesY * TOKENS_PER_IMAGE_TILE
    }

    /**
     * Оцінює приблизну кількість текстових токенів (~1 токен на 3.5–4 символи).
     */
    fun estimateTextTokens(charCount: Int): Int {
        if (charCount <= 0) return 0
        return ((charCount + 3) / 4).coerceAtLeast(1)
    }

    /**
     * Формує підсумкову структуру [PlantChatTokenUsage]:
     * - якщо надійшли фактичні серверні значення `usageMetadata` ([sdkPromptTokens] / [sdkTotalTokens]),
     *   використовує їх і встановлює `isEstimatedFallback = false`;
     * - якщо серверні значення відсутні, використовує приблизну локальну оцінку (`isEstimatedFallback = true`).
     */
    fun buildUsage(
        prompt: PlantChatPrompt,
        replyText: String,
        hasPhoto: Boolean,
        imageWidth: Int = if (hasPhoto) DEFAULT_PHOTO_DIMENSION_PX else 0,
        imageHeight: Int = if (hasPhoto) DEFAULT_PHOTO_DIMENSION_PX else 0,
        sdkPromptTokens: Int? = null,
        sdkOutputTokens: Int? = null,
        sdkTotalTokens: Int? = null,
        precountedTokens: Int? = null
    ): PlantChatTokenUsage {
        val approxTextPromptTokens = estimateTextTokens(prompt.estimatedChars)
        val approxImageTokens = if (hasPhoto) estimateImageTokens(imageWidth, imageHeight) else 0
        val approxOutputTokens = estimateTextTokens(replyText.length)
        val approxPhotoTotal = if (hasPhoto) {
            approxTextPromptTokens + approxImageTokens + approxOutputTokens
        } else {
            0
        }

        val hasActualSdkUsage = (sdkPromptTokens != null && sdkTotalTokens != null)
        val resolvedPromptTokens = sdkPromptTokens
            ?: precountedTokens
            ?: (approxTextPromptTokens + approxImageTokens)
        val resolvedOutputTokens = sdkOutputTokens ?: approxOutputTokens
        val resolvedTotalTokens = sdkTotalTokens ?: (resolvedPromptTokens + resolvedOutputTokens)

        return PlantChatTokenUsage(
            promptTokens = resolvedPromptTokens,
            outputTokens = resolvedOutputTokens,
            totalTokens = resolvedTotalTokens,
            precountedPromptTokens = precountedTokens,
            approximatePhotoRequestTokens = if (hasPhoto) approxPhotoTotal else 0,
            hasPhoto = hasPhoto,
            isEstimatedFallback = !hasActualSdkUsage
        )
    }
}

/**
 * Типізований результат запиту до персонального ШІ-чату рослини (TASK-056 / Крок 2 та PR №45).
 */
sealed class PlantChatResult {
    /** Успішна відповідь моделі. */
    data class Success(
        val reply: String,
        val isSafetySanitized: Boolean = false,
        val tokenUsage: PlantChatTokenUsage? = null
    ) : PlantChatResult()

    /** Відсутнє інтернет-з'єднання. */
    data class Offline(
        val message: String = AiErrorMapper.MSG_NO_INTERNET
    ) : PlantChatResult()

    /** Перевищено безкоштовний ліміт запитів (HTTP 429). */
    data class RateLimited(
        val message: String = AiErrorMapper.MSG_RATE_LIMIT
    ) : PlantChatResult()

    /** Таймаут очікування відповіді від сервісу. */
    data class Timeout(
        val message: String = AiErrorMapper.MSG_TIMEOUT
    ) : PlantChatResult()

    /** Отримано порожню, пропущену або некоректну відповідь від моделі. */
    data class InvalidResponse(
        val message: String = "Отримано порожню або некоректну відповідь від ШІ-сервісу."
    ) : PlantChatResult()

    /** Помилка виклику сервісу (App Check, 5xx, відсутнє/пошкоджене фото, системний збій). */
    data class ServiceError(
        val message: String
    ) : PlantChatResult()
}
