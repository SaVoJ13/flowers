package com.flowers.app.data.remote

import com.flowers.app.data.analytics.LiaBillableTokens
import com.flowers.app.data.analytics.LiaCostFeature
import com.flowers.app.data.analytics.LiaCostLedger
import com.flowers.app.data.analytics.LiaGenerationOutcome
import com.flowers.app.domain.lia.LiaPersonaEngine
import com.flowers.app.domain.lia.RecoveryPlan
import com.flowers.app.domain.lia.RecoveryStepStatus

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.backup.RecoverySafeModeException
import com.flowers.app.data.local.dao.CarePodDao
import com.flowers.app.data.local.dao.CatalogDao
import com.flowers.app.data.local.entity.CarePodEntity
import com.flowers.app.data.local.entity.CatalogPlantEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.thinkingConfig
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

data class GeneratedPlantResponse(
    @SerializedName("name_uk")
    val nameUk: String,

    @SerializedName("name_latin")
    val nameLatin: String,

    @SerializedName("popular_name")
    val popularName: String,

    @SerializedName("difficulty")
    val difficulty: String,

    @SerializedName("light")
    val light: String,

    @SerializedName("default_check_interval_days")
    val defaultCheckIntervalDays: Int,

    @SerializedName("soil_type")
    val soilType: String,

    @SerializedName("care_tip")
    val careTip: String
)

sealed class GeneratePlantResult {
    data class Success(val plant: CatalogPlantEntity, val pod: CarePodEntity) : GeneratePlantResult()
    data class Error(val message: String) : GeneratePlantResult()
}

/**
 * Відповідь моделі на мультимодальне розпізнавання рослини за фото (TASK-053).
 */
data class PlantIdentificationResponse(
    @SerializedName("is_plant")
    val isPlant: Boolean = true,

    @SerializedName("name_uk")
    val nameUk: String = "",

    @SerializedName("name_latin")
    val nameLatin: String = "",

    @SerializedName("confidence")
    val confidence: String = "MEDIUM",

    @SerializedName("description")
    val description: String? = null,

    @SerializedName("light_level")
    val lightLevel: String = "INDIRECT",

    @SerializedName("light")
    val light: String? = null,

    @SerializedName("default_check_interval_days")
    val defaultCheckIntervalDays: Int = 7,

    @SerializedName("watering_advice")
    val wateringAdvice: String? = null,

    @SerializedName("soil_type")
    val soilType: String? = null,

    @SerializedName("toxicity_info")
    val toxicityInfo: String? = null,

    @SerializedName("alternative_species")
    val alternativeSpecies: List<String> = emptyList()
)

sealed class IdentifyPlantResult {
    data class Success(val response: PlantIdentificationResponse) : IdentifyPlantResult()
    data class NotAPlant(
        val message: String = "На фото не виявлено рослину. Спробуйте сфотографувати рослину ближче при кращому освітленні."
    ) : IdentifyPlantResult()
    data class Error(
        val message: String,
        val isOffline: Boolean = false
    ) : IdentifyPlantResult()
}

/**
 * Відповідь моделі на мультимодальну діагностику здоров'я та шкідників рослини (TASK-055).
 */
data class PlantHealthDiagnosisResponse(
    @SerializedName("is_plant")
    val isPlant: Boolean = true,

    @SerializedName("probable_cause")
    val probableCause: String = "",

    @SerializedName("confidence")
    val confidence: String = "MEDIUM",

    @SerializedName("visible_symptoms")
    val visibleSymptoms: List<String> = emptyList(),

    @SerializedName("alternative_causes")
    val alternativeCauses: List<String> = emptyList(),

    @SerializedName("first_aid_steps")
    val firstAidSteps: List<String> = emptyList(),

    @SerializedName("follow_up_advice")
    val followUpAdvice: String = "",

    @SerializedName("preliminary_notice")
    val preliminaryNotice: String = "Попередня оцінка за фотографією. Не замінює очного огляду фахівцем.",

    val isSafetySanitized: Boolean = false
)

sealed class DiagnosePlantHealthResult {
    data class Success(val response: PlantHealthDiagnosisResponse) : DiagnosePlantHealthResult()
    data class NotAPlant(
        val message: String = "На фото не виявлено рослину. Будь ласка, сфотографуйте уражену частину рослини при кращому освітленні."
    ) : DiagnosePlantHealthResult()
    data class Error(
        val message: String,
        val isOffline: Boolean = false
    ) : DiagnosePlantHealthResult()
}

/**
 * Сира відповідь генерації чату разом із метаданими використання токенів із Firebase AI Logic SDK (TASK-056 / PR №45).
 */
data class RawChatGenerationResponse(
    val text: String?,
    val promptTokenCount: Int? = null,
    val outputTokenCount: Int? = null,
    val totalTokenCount: Int? = null,
    val billableTokens: LiaBillableTokens? = null
)

private fun sumBillable(a: LiaBillableTokens?, b: LiaBillableTokens?): LiaBillableTokens? = when {
    a == null -> b
    b == null -> a
    else -> LiaBillableTokens(a.input + b.input, a.cachedInput + b.cachedInput, a.output + b.output, a.thinking + b.thinking)
}

private fun com.google.firebase.ai.type.GenerateContentResponse.billableTokens(): LiaBillableTokens? =
    usageMetadata?.let {
        LiaBillableTokens(it.promptTokenCount, it.cachedContentTokenCount,
            it.candidatesTokenCount ?: 0, it.thoughtsTokenCount)
    }

class GeminiPlantService(
    private val catalogDao: CatalogDao,
    private val carePodDao: CarePodDao,
    private val networkChecker: NetworkChecker,
    /** Виклик моделі; за замовчуванням Firebase AI Logic. Підміняється в тестах. */
    private val generateText: suspend (String) -> String? = { prompt -> defaultModel().generateContent(prompt).text },
    /** Мультимодальний виклик моделі з передачею зображення та промпту (TASK-053). */
    private val generateMultimodal: (suspend (Bitmap?, String) -> String?)? = null,
    /** Текстовий виклик моделі для персонального ШІ-чату з передачею systemInstruction окремо (TASK-056 / Крок 2). */
    private val generateChatText: (suspend (systemInstruction: String, userPrompt: String) -> String?)? = null,
    /**
     * Мультимодальний виклик моделі для персонального ШІ-чату з окремою systemInstruction,
     * опціональним Bitmap та поверненням UsageMetadata (TASK-056 / PR №45).
     */
    private val generateChatMultimodal: (suspend (systemInstruction: String, userPrompt: String, bitmap: Bitmap?) -> RawChatGenerationResponse)? = null,
    /**
     * Попередній підрахунок токенів через офіційний `GenerativeModel.countTokens` (TASK-056 / PR №45).
     */
    private val countChatTokens: (suspend (systemInstruction: String, userPrompt: String, bitmap: Bitmap?) -> Int?)? = null,
    /**
     * Декодер локального JPEG-файла у Bitmap (підміняється в JVM unit-тестах, у production — BitmapFactory.decodeFile).
     */
    private val chatBitmapDecoder: (File) -> Bitmap? = { file -> BitmapFactory.decodeFile(file.absolutePath) },
    /** Повертає активний код мови застосунку ("uk", "en", "de", "es", "ru") для формування ШІ-промптів. */
    private val languageProvider: () -> String = { "uk" },
    /** Безпечна preflight-перевірка App Check перед запитом до Gemini (не логує токен). */
    private val appCheckPreflight: suspend () -> com.flowers.app.data.security.AppCheckPreflightResult = {
        com.flowers.app.data.security.AppCheckPreflight.check()
    },
    private val costLedger: LiaCostLedger? = null,
    /** Шлях через наш сервер (TASK-062); null — напряму через Firebase AI Logic. */
    private val server: LiaGateway? = null
) {
    private val gson = Gson()
    private val plantChatMutexes = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.sync.Mutex>()

    private fun newActionId() = java.util.UUID.randomUUID().toString()

    private suspend fun generatePhotoResponse(
        bitmap: Bitmap?,
        prompt: String,
        kind: LiaCall.Kind
    ): RawChatGenerationResponse {
        server?.let {
            return it.generate(LiaCall(kind, newActionId(), languageProvider(), userPrompt = prompt, image = bitmap))
        }
        val generator = generateMultimodal
        if (generator != null) return RawChatGenerationResponse(generator(bitmap, prompt))
        val response = defaultModel().generateContent(content {
            bitmap?.let { image(it) }
            text(prompt)
        })
        return RawChatGenerationResponse(text = response.text, billableTokens = response.billableTokens())
    }

    private fun recordCost(
        feature: LiaCostFeature,
        hasPhoto: Boolean,
        outcome: LiaGenerationOutcome,
        tokens: LiaBillableTokens? = null
    ) {
        try {
            costLedger?.record(feature, hasPhoto, outcome, tokens)
        } catch (_: java.io.IOException) {
            android.util.Log.w("GeminiPlantService", "Could not save local Gemini cost metrics")
        }
    }

    companion object {
        const val MSG_CHAT_PHOTO_MISSING =
            "Прикріплений файл фото не знайдено на пристрої. Будь ласка, зробіть нове фото."
        const val MSG_CHAT_PHOTO_CORRUPT =
            "Не вдалося прочитати або декодувати фотографію. Будь ласка, виберіть інше фото."
        const val MSG_CHAT_PHOTO_OOM =
            "Недостатньо оперативної пам'яті для обробки фотографії."

        /** Ліміт вихідних токенів для структурованих JSON-запитів (картка догляду, розпізнавання, діагностика) для контролю вартості. */
        const val DEFAULT_MAX_OUTPUT_TOKENS = 8192

        /** Ліміт вихідних токенів для персонального ШІ-чату (ADR-027 / контроль вартості). */
        const val CHAT_MAX_OUTPUT_TOKENS = 8192

        private val defaultModels = java.util.concurrent.ConcurrentHashMap<String, com.google.firebase.ai.GenerativeModel>()

        private fun defaultModel(): com.google.firebase.ai.GenerativeModel = defaultModels.getOrPut(GeminiModelChoice.current) {
            Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = GeminiModelChoice.current,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    maxOutputTokens = DEFAULT_MAX_OUTPUT_TOKENS
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                }
            )
        }

        /**
         * Конфігурація генерації для персонального чату на `gemini-4-hydrogen` (TASK-056 / PR №45 / TASK-057).
         * Застарілі параметри семплювання (`temperature`, `topP`, `topK`) вилучено згідно з офіційною
         * документацією Gemini 3.5 Flash-Lite (`gemini-api-guides/whats-new-gemini-3.6.md`).
         * Задано `maxOutputTokens = CHAT_MAX_OUTPUT_TOKENS` для безпечного виведення відповідей і контролю вартості.
         */
        val chatGenerationConfig by lazy {
            generationConfig {
                responseMimeType = "text/plain"
                maxOutputTokens = CHAT_MAX_OUTPUT_TOKENS
                // Рівень MEDIUM: баланс швидкості й якості (HIGH було надто повільним).
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MEDIUM }
            }
        }

        /**
         * Створює об'єкт Content для системної інструкції з обов'язковою роллю "system".
         * Стандартний білдер content {} у Firebase AI SDK за замовчуванням виставляє role = "user",
         * що призводить до відхилення запиту бекендом Gemini з HTTP 400 Bad Request.
         */
        internal fun buildSystemInstructionContent(sysInstruction: String): com.google.firebase.ai.type.Content? {
            return if (sysInstruction.isNotBlank()) {
                content(role = "system") { text(sysInstruction) }
            } else null
        }

        internal fun createChatGenerativeModel(sysInstruction: String) =
            Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = GeminiModelChoice.current,
                generationConfig = chatGenerationConfig,
                systemInstruction = buildSystemInstructionContent(sysInstruction)
            )
    }

    suspend fun generatePlantCareCard(
        plantQuery: String
    ): GeneratePlantResult = withContext(Dispatchers.IO) {
        val trimmedQuery = plantQuery.trim()
        if (trimmedQuery.isBlank()) {
            return@withContext GeneratePlantResult.Error("Вкажіть назву рослини для пошуку.")
        }

        // Немає мережі: одразу повідомляємо, без запиту до ШІ.
        if (!networkChecker.isOnline()) {
            return@withContext GeneratePlantResult.Error(AiErrorMapper.MSG_NO_INTERNET)
        }

        val prompt = AiPrompt.plantCareCard(trimmedQuery, languageProvider())

        try {
            val responseText = if (server == null) generateText(prompt) ?: "" else server.generate(
                LiaCall(LiaCall.Kind.CARD, newActionId(), languageProvider(), plantQuery = trimmedQuery)
            ).text.orEmpty()
            val generated = parseGeminiResponse(responseText)

            if (generated != null) {
                val plantId = "ai_" + System.currentTimeMillis() + "_" + generated.nameLatin.lowercase()
                    .replace(" ", "_")
                    .filter { it.isLetterOrDigit() || it == '_' }

                val catalogEntity = CatalogPlantEntity(
                    id = plantId,
                    nameUk = generated.nameUk,
                    nameLatin = generated.nameLatin,
                    popularName = generated.popularName,
                    difficulty = generated.difficulty,
                    light = generated.light,
                    defaultCheckIntervalDays = generated.defaultCheckIntervalDays.coerceIn(3, 28),
                    soilType = generated.soilType,
                    toxicToPets = false, // не використовується: для ШІ-карток токсичність невідома (TASK-025)
                    isAiGenerated = true
                )

                val podEntity = CarePodEntity(
                    id = "pod_$plantId",
                    plantSpeciesId = plantId,
                    category = "general_rule",
                    titleUk = com.flowers.app.data.content.CodeTexts.of(languageProvider()).careTip(generated.popularName),
                    contentUk = generated.careTip,
                    icon = "psychology"
                )

                BackupRestoreLock.global.withWriteLock {
                    catalogDao.insertAll(listOf(catalogEntity))
                    carePodDao.insertAll(listOf(podEntity))
                }

                return@withContext GeneratePlantResult.Success(catalogEntity, podEntity)
            } else {
                return@withContext GeneratePlantResult.Error("Не вдалося розпізнати відповідь ШІ для цієї рослини. Спробуйте уточнити назву.")
            }
        } catch (e: RecoverySafeModeException) {
            return@withContext GeneratePlantResult.Error(
                e.message ?: "Застосунок у безпечному режимі відновлення: запис даних тимчасово заблоковано."
            )
        } catch (e: Exception) {
            val errorMsg = AiErrorMapper.map(e)
            return@withContext GeneratePlantResult.Error(errorMsg)
        }
    }

    fun parseGeminiResponse(rawText: String): GeneratedPlantResponse? {
        return try {
            val cleaned = rawText
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            // If rawText is wrapped in candidates JSON (legacy/REST format or test mock)
            if (cleaned.startsWith("{") && cleaned.contains("\"candidates\"")) {
                val root = gson.fromJson(cleaned, Map::class.java)
                val candidates = root["candidates"] as? List<*>
                val firstCandidate = candidates?.firstOrNull() as? Map<*, *>
                val content = firstCandidate?.get("content") as? Map<*, *>
                val parts = content?.get("parts") as? List<*>
                val firstPart = parts?.firstOrNull() as? Map<*, *>
                val text = firstPart?.get("text") as? String
                if (text != null) {
                    val candidateCleaned = text
                        .trim()
                        .removePrefix("```json")
                        .removePrefix("```")
                        .removeSuffix("```")
                        .trim()
                    return gson.fromJson(candidateCleaned, GeneratedPlantResponse::class.java)
                }
            }

            gson.fromJson(cleaned, GeneratedPlantResponse::class.java)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Мультимодальне розпізнавання рослини за Bitmap (TASK-053).
     */
    suspend fun identifyPlantFromPhoto(
        bitmap: Bitmap?
    ): IdentifyPlantResult = withContext(Dispatchers.IO) {
        if (!networkChecker.isOnline()) {
            return@withContext IdentifyPlantResult.Error(AiErrorMapper.MSG_NO_INTERNET, isOffline = true)
        }

        val prompt = AiPrompt.identifyPlantFromPhotoPrompt(languageProvider())

        try {
            val responseText = generatePhotoResponse(bitmap, prompt, LiaCall.Kind.IDENTIFY).text.orEmpty()
            val identified = parseIdentificationResponse(responseText)

            if (identified != null) {
                if (!identified.isPlant) {
                    return@withContext IdentifyPlantResult.NotAPlant()
                }
                return@withContext IdentifyPlantResult.Success(identified)
            } else {
                return@withContext IdentifyPlantResult.Error("Не вдалося розпізнати рослину за фотографією. Спробуйте інший ракурс або введіть дані вручну.")
            }
        } catch (e: Exception) {
            val errorMsg = AiErrorMapper.map(e)
            val isOffline = !networkChecker.isOnline()
            return@withContext IdentifyPlantResult.Error(errorMsg, isOffline = isOffline)
        }
    }

    /**
     * Мультимодальне розпізнавання рослини за файлом фотографії (TASK-053).
     * Декодує файл у Bitmap, виконує запит та негайно звільняє нативну пам'ять (recycle).
     */
    suspend fun identifyPlantFromPhoto(
        imageFile: File,
        decoder: (File) -> Bitmap? = { file -> BitmapFactory.decodeFile(file.absolutePath) }
    ): IdentifyPlantResult = withContext(Dispatchers.IO) {
        if (!imageFile.exists() || imageFile.length() == 0L) {
            return@withContext IdentifyPlantResult.Error("Файл фотографії не знайдено або він порожній.")
        }

        val bitmap = try {
            decoder(imageFile)
        } catch (e: OutOfMemoryError) {
            return@withContext IdentifyPlantResult.Error("Недостатньо оперативної пам'яті для обробки фотографії.")
        } catch (e: Exception) {
            return@withContext IdentifyPlantResult.Error("Не вдалося прочитати файл фотографії: ${e.message}")
        } ?: return@withContext IdentifyPlantResult.Error("Не вдалося декодувати зображення для аналізу.")

        try {
            identifyPlantFromPhoto(bitmap)
        } finally {
            try {
                bitmap.recycle()
            } catch (_: Throwable) {}
        }
    }

    fun parseIdentificationResponse(rawText: String): PlantIdentificationResponse? {
        return try {
            val cleaned = rawText
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            val candidateText = if (cleaned.startsWith("{") && cleaned.contains("\"candidates\"")) {
                val root = gson.fromJson(cleaned, Map::class.java)
                val candidates = root["candidates"] as? List<*>
                val firstCandidate = candidates?.firstOrNull() as? Map<*, *>
                val content = firstCandidate?.get("content") as? Map<*, *>
                val parts = content?.get("parts") as? List<*>
                val firstPart = parts?.firstOrNull() as? Map<*, *>
                val text = firstPart?.get("text") as? String
                text?.trim()?.removePrefix("```json")?.removePrefix("```")?.removeSuffix("```")?.trim() ?: cleaned
            } else {
                cleaned
            }

            val parsed = gson.fromJson(candidateText, PlantIdentificationResponse::class.java) ?: return null

            val sanitizedConfidence = when (parsed.confidence.uppercase()) {
                "HIGH" -> "HIGH"
                "LOW" -> "LOW"
                else -> "MEDIUM"
            }

            val sanitizedLightLevel = when (parsed.lightLevel.uppercase()) {
                "SHADE" -> "SHADE"
                "DIRECT" -> "DIRECT"
                else -> "INDIRECT"
            }

            val sanitizedInterval = parsed.defaultCheckIntervalDays.coerceIn(3, 21)

            parsed.copy(
                confidence = sanitizedConfidence,
                lightLevel = sanitizedLightLevel,
                defaultCheckIntervalDays = sanitizedInterval,
                toxicityInfo = "UNKNOWN"
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun diagnosePlantHealth(
        bitmap: Bitmap?,
        plant: PlantEntity,
        lastWateredTimestamp: Long? = null
    ): DiagnosePlantHealthResult = withContext(Dispatchers.IO) {
        if (!networkChecker.isOnline()) {
            return@withContext DiagnosePlantHealthResult.Error(
                message = AiErrorMapper.MSG_NO_INTERNET,
                isOffline = true
            )
        }

        val plantSummary = buildString {
            append("Назва: ${plant.customName}")
            if (!plant.speciesName.isNullOrBlank()) append(", Вид: ${plant.speciesName}")
            if (!plant.botanicalName.isNullOrBlank()) append(" (${plant.botanicalName})")
            append(", Освітлення: ${plant.lightLevel}")
            append(", Кімната: ${plant.roomLocation}")
            if (!plant.wateringAdvice.isNullOrBlank()) append(", Рекомендація щодо поливу: ${plant.wateringAdvice}")
            if (lastWateredTimestamp != null) {
                val daysAgo = ((System.currentTimeMillis() - lastWateredTimestamp) / 86400000L).coerceAtLeast(0)
                append(", Останній полив: $daysAgo дн. тому")
            }
        }

        val prompt = AiPrompt.diagnosePlantHealthPrompt(plantSummary, languageProvider())

        var generation: RawChatGenerationResponse? = null
        var outcome = LiaGenerationOutcome.ERROR
        try {
            generation = generatePhotoResponse(bitmap, prompt, LiaCall.Kind.DIAGNOSE)
            outcome = LiaGenerationOutcome.INVALID_RESPONSE
            val responseText = generation.text.orEmpty()
            if (responseText.isBlank()) {
                return@withContext DiagnosePlantHealthResult.Error("Отримано порожню відповідь від сервісу діагностики.")
            }

            val parsed = parseHealthDiagnosisResponse(responseText)
                ?: return@withContext DiagnosePlantHealthResult.Error(
                    "Не вдалося розпізнати або валідувати результат діагностики. Спробуйте зробити чіткіше фото."
                )

            outcome = LiaGenerationOutcome.RESPONSE
            if (!parsed.isPlant) {
                return@withContext DiagnosePlantHealthResult.NotAPlant(
                    message = parsed.probableCause.ifBlank {
                        "На фото не виявлено рослину. Будь ласка, сфотографуйте уражену частину рослини при кращому освітленні."
                    }
                )
            }

            DiagnosePlantHealthResult.Success(parsed)
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            outcome = LiaGenerationOutcome.TIMEOUT
            DiagnosePlantHealthResult.Error(AiErrorMapper.MSG_TIMEOUT)
        } catch (e: kotlinx.coroutines.CancellationException) {
            outcome = LiaGenerationOutcome.CANCELLED
            throw e
        } catch (e: Exception) {
            val mapped = AiErrorMapper.map(e)
            val isOffline = !networkChecker.isOnline()
            DiagnosePlantHealthResult.Error(mapped, isOffline = isOffline)
        } finally {
            recordCost(LiaCostFeature.PHOTO_ANALYSIS, bitmap != null, outcome, generation?.billableTokens)
        }
    }

    suspend fun diagnosePlantHealth(
        imageFile: File,
        plant: PlantEntity,
        lastWateredTimestamp: Long? = null,
        decoder: (File) -> Bitmap? = { BitmapFactory.decodeFile(it.absolutePath) }
    ): DiagnosePlantHealthResult = withContext(Dispatchers.IO) {
        if (!imageFile.exists() || !imageFile.isFile) {
            return@withContext DiagnosePlantHealthResult.Error("Файл фотографії не знайдено.")
        }

        val bitmap = try {
            decoder(imageFile)
        } catch (e: OutOfMemoryError) {
            return@withContext DiagnosePlantHealthResult.Error("Недостатньо оперативної пам'яті для обробки фотографії.")
        } catch (e: Exception) {
            return@withContext DiagnosePlantHealthResult.Error("Не вдалося прочитати файл фотографії: ${e.message}")
        } ?: return@withContext DiagnosePlantHealthResult.Error("Не вдалося декодувати зображення для аналізу.")

        try {
            diagnosePlantHealth(bitmap, plant, lastWateredTimestamp)
        } finally {
            try {
                bitmap.recycle()
            } catch (_: Throwable) {}
        }
    }

    fun parseHealthDiagnosisResponse(rawText: String): PlantHealthDiagnosisResponse? {
        return try {
            val cleaned = rawText
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            if (cleaned.isBlank() || cleaned == "{}" || cleaned == "[]") {
                return null
            }

            val candidateText = if (cleaned.startsWith("{") && cleaned.contains("\"candidates\"")) {
                val root = gson.fromJson(cleaned, Map::class.java)
                val candidates = root["candidates"] as? List<*>
                val firstCandidate = candidates?.firstOrNull() as? Map<*, *>
                val content = firstCandidate?.get("content") as? Map<*, *>
                val parts = content?.get("parts") as? List<*>
                val firstPart = parts?.firstOrNull() as? Map<*, *>
                val text = firstPart?.get("text") as? String
                text?.trim()?.removePrefix("```json")?.removePrefix("```")?.removeSuffix("```")?.trim() ?: cleaned
            } else {
                cleaned
            }

            if (candidateText.isBlank() || candidateText == "{}" || candidateText == "[]") {
                return null
            }

            // Сувора валідація JSON: розбір через JsonParser для перевірки типів і відсутності обов'язкових полів
            val jsonElement = com.google.gson.JsonParser.parseString(candidateText)
            if (!jsonElement.isJsonObject) {
                return null
            }
            val jsonObject = jsonElement.asJsonObject
            if (jsonObject.size() == 0) {
                return null
            }

            // Строгий контракт: is_plant має бути явним булевим значенням
            val isPlantElement = jsonObject.get("is_plant")
            if (isPlantElement == null || !isPlantElement.isJsonPrimitive || !isPlantElement.asJsonPrimitive.isBoolean) {
                return null
            }
            val isPlant = isPlantElement.asBoolean

            // Якщо на фото не виявлено рослину
            if (!isPlant) {
                val cause = jsonObject.get("probable_cause")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString?.trim() ?: ""
                return PlantHealthDiagnosisResponse(
                    isPlant = false,
                    probableCause = cause.takeUnless { it.isBlank() || PlantSafetyGuardrail.containsUnsafeAdvice(listOf(it)) }
                        ?: "На фотографії не розпізнано рослину.",
                    confidence = "LOW",
                    visibleSymptoms = emptyList(),
                    alternativeCauses = emptyList(),
                    firstAidSteps = emptyList(),
                    followUpAdvice = "",
                    preliminaryNotice = "На фотографії не розпізнано рослину."
                )
            }

            // 1. Обов'язкове поле: ймовірна причина (не порожній рядок)
            val probableCauseElement = jsonObject.get("probable_cause")
            if (probableCauseElement == null || !probableCauseElement.isJsonPrimitive || !probableCauseElement.asJsonPrimitive.isString) {
                return null
            }
            val probableCause = probableCauseElement.asString.trim()
            if (probableCause.isBlank()) {
                return null
            }

            // 2. Обов'язкове поле: рекомендація повторного огляду (не порожній рядок)
            val followUpElement = jsonObject.get("follow_up_advice")
            if (followUpElement == null || !followUpElement.isJsonPrimitive || !followUpElement.asJsonPrimitive.isString) {
                return null
            }
            val followUpAdvice = followUpElement.asString.trim()
            if (followUpAdvice.isBlank()) {
                return null
            }

            // 3. Обов'язкове поле: перша допомога (непустий масив валідних рядків)
            val firstAidElement = jsonObject.get("first_aid_steps")
            if (firstAidElement == null || !firstAidElement.isJsonArray) {
                return null
            }
            val rawFirstAidArray = firstAidElement.asJsonArray
            if (rawFirstAidArray.size() == 0) {
                return null
            }
            val rawFirstAidSteps = mutableListOf<String>()
            for (element in rawFirstAidArray) {
                if (!element.isJsonPrimitive || !element.asJsonPrimitive.isString) {
                    return null // некоректний тип елемента у списку (null, об'єкт або число)
                }
                val step = element.asString.trim()
                if (step.isNotBlank()) {
                    rawFirstAidSteps.add(step)
                }
            }
            if (rawFirstAidSteps.isEmpty()) {
                return null
            }

            // 4. Строга валідація видимих симптомів (масив валідних рядків, null/не-рядки заборонені)
            val visibleSymptoms = mutableListOf<String>()
            val symptomsElement = jsonObject.get("visible_symptoms")
            if (symptomsElement == null || !symptomsElement.isJsonArray) {
                return null
            }
            for (element in symptomsElement.asJsonArray) {
                if (!element.isJsonPrimitive || !element.asJsonPrimitive.isString) {
                    return null
                }
                val sym = element.asString.trim()
                if (sym.isNotBlank()) {
                    visibleSymptoms.add(sym)
                }
            }

            // 5. Строга валідація альтернативних причин (масив валідних рядків, null/не-рядки заборонені)
            val alternativeCauses = mutableListOf<String>()
            val altElement = jsonObject.get("alternative_causes")
            if (altElement == null || !altElement.isJsonArray) {
                return null
            }
            for (element in altElement.asJsonArray) {
                if (!element.isJsonPrimitive || !element.asJsonPrimitive.isString) {
                    return null
                }
                val alt = element.asString.trim()
                if (alt.isNotBlank()) {
                    alternativeCauses.add(alt)
                }
            }

            // 6. Валідація confidence: невідоме значення не підвищується до MEDIUM
            val rawConfidence = jsonObject.get("confidence")?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.uppercase()
            val sanitizedConfidence = when (rawConfidence) {
                "HIGH" -> "HIGH"
                "MEDIUM" -> "MEDIUM"
                "LOW" -> "LOW"
                "UNCERTAIN" -> "LOW"
                else -> "LOW" // Будь-яке невідоме значення чи відсутність поля maps to LOW
            }

            // 7. Попередження
            val language = languageProvider()
            val modelNotice = jsonObject.get("preliminary_notice")?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.ifBlank { null }

            // 8. Захисний шар безпеки (Safety Guardrail)
            // Перевіряється кожне текстове поле, яке показують або зберігають, а не лише кроки допомоги.
            fun unsafe(text: String) = PlantSafetyGuardrail.containsUnsafeAdvice(listOf(text))
            val (sanitizedSteps, stepsSanitized) = PlantSafetyGuardrail.sanitizeFirstAidSteps(rawFirstAidSteps, language)
            val causeUnsafe = unsafe(probableCause)
            val followUpUnsafe = unsafe(followUpAdvice)
            val safeSymptoms = visibleSymptoms.filterNot { unsafe(it) }
            val safeAlternatives = alternativeCauses.filterNot { unsafe(it) }
            val noticeUnsafe = modelNotice != null && unsafe(modelNotice)
            val preliminaryNotice = modelNotice?.takeUnless { noticeUnsafe } ?: PlantSafetyGuardrail.preliminaryNotice(language)
            val isSanitized = stepsSanitized || causeUnsafe || followUpUnsafe || noticeUnsafe ||
                safeSymptoms.size != visibleSymptoms.size || safeAlternatives.size != alternativeCauses.size
            val finalNotice = if (isSanitized) {
                "$preliminaryNotice\n${PlantSafetyGuardrail.safetyNotice(language)}"
            } else {
                preliminaryNotice
            }

            PlantHealthDiagnosisResponse(
                isPlant = true,
                probableCause = if (causeUnsafe) PlantSafetyGuardrail.safeProbableCause(language) else probableCause,
                confidence = if (causeUnsafe) "LOW" else sanitizedConfidence,
                visibleSymptoms = safeSymptoms,
                alternativeCauses = safeAlternatives,
                firstAidSteps = sanitizedSteps,
                followUpAdvice = if (followUpUnsafe) PlantSafetyGuardrail.safeFollowUpAdvice(language) else followUpAdvice,
                preliminaryNotice = finalNotice,
                isSafetySanitized = isSanitized
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Виконує підрахунок токенів запиту чату (текстового або з фотографією) через офіційний
     * метод `GenerativeModel.countTokens` Firebase AI Logic (або інжектований провайдер у тестах).
     */
    suspend fun countPlantChatTokens(
        prompt: com.flowers.app.domain.PlantChatPrompt,
        bitmap: Bitmap? = null
    ): Int? = withContext(Dispatchers.IO) {
        val customCounter = countChatTokens
        if (customCounter != null) {
            return@withContext customCounter(prompt.systemInstruction, prompt.userPrompt, bitmap)
        }
        val model = createChatGenerativeModel(prompt.systemInstruction)
        val countResponse = if (bitmap != null) {
            val inputContent = content {
                image(bitmap)
                text(prompt.userPrompt)
            }
            model.countTokens(inputContent)
        } else {
            model.countTokens(prompt.userPrompt)
        }
        countResponse.totalTokens
    }

    /**
     * Надсилає репліку користувача з ізольованим контекстом рослини (та опціональною фотографією)
     * до Gemini (`gemini-4-hydrogen`) через Firebase AI Logic (TASK-056 / Крок 2 та PR №45).
     *
     * Режими роботи:
     * - Mode A (`imageFile == null`): суто текстовий запит без читання зображень та без зайвих токенів.
     * - Mode B / Mode C (`imageFile != null`): декодує перевірений JPEG у `Bitmap`, передає разом із
     *   `prompt.userPrompt` та окремою `prompt.systemInstruction`, після чого гарантовано звільняє `Bitmap.recycle()`.
     *   При відсутньому або пошкодженому фото повертає контрольовану помилку `ServiceError` (без тихого фолбеку на текст).
     */
    suspend fun sendPlantChatMessage(
        prompt: com.flowers.app.domain.PlantChatPrompt,
        plantId: Long = 0L
    ): PlantChatResult {
        return sendPlantChatMessage(
            prompt = prompt,
            imageFile = null,
            plantId = plantId,
            decoder = chatBitmapDecoder
        )
    }

    suspend fun sendPlantChatMessage(
        prompt: com.flowers.app.domain.PlantChatPrompt,
        imageFile: File?,
        plantId: Long = 0L,
        decoder: (File) -> Bitmap? = chatBitmapDecoder,
        activePlan: RecoveryPlan? = null
    ): PlantChatResult = withContext(Dispatchers.IO) {
        if (!networkChecker.isOnline()) {
            return@withContext PlantChatResult.Offline()
        }

        // Захист від повторних одночасних викликів для тієї самої рослини
        val mutex = plantChatMutexes.computeIfAbsent(plantId) { kotlinx.coroutines.sync.Mutex() }
        if (!mutex.tryLock()) {
            return@withContext PlantChatResult.ServiceError("Попередній запит для цієї рослини ще обробляється. Зачекайте відповіді.")
        }

        var decodedBitmap: Bitmap? = null
        var attempted = false
        var billableTokens: LiaBillableTokens? = null
        var outcome = LiaGenerationOutcome.ERROR
        var feature = if (imageFile == null) LiaCostFeature.CHAT else LiaCostFeature.PHOTO_ANALYSIS
        try {
            if (imageFile != null) {
                if (!imageFile.exists() || !imageFile.isFile || !imageFile.canRead() || imageFile.length() <= 0L) {
                    return@withContext PlantChatResult.ServiceError(MSG_CHAT_PHOTO_MISSING)
                }

                decodedBitmap = try {
                    decoder(imageFile)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: OutOfMemoryError) {
                    return@withContext PlantChatResult.ServiceError(MSG_CHAT_PHOTO_OOM)
                } catch (_: Exception) {
                    return@withContext PlantChatResult.ServiceError(MSG_CHAT_PHOTO_CORRUPT)
                }

                if (decodedBitmap == null) {
                    return@withContext PlantChatResult.ServiceError(MSG_CHAT_PHOTO_CORRUPT)
                }
            }

            val bitmapForRequest = decodedBitmap
            val imageWidth = runCatching { bitmapForRequest?.width ?: 0 }.getOrDefault(0)
                .let { if (it > 0) it else if (imageFile != null) PlantChatTokenEstimator.DEFAULT_PHOTO_DIMENSION_PX else 0 }
            val imageHeight = runCatching { bitmapForRequest?.height ?: 0 }.getOrDefault(0)
                .let { if (it > 0) it else if (imageFile != null) PlantChatTokenEstimator.DEFAULT_PHOTO_DIMENSION_PX else 0 }

            appCheckPreflight()

            attempted = true
            val actionId = newActionId()
            var measures = emptyList<String>()
            suspend fun generateOnce(userText: String, safetyRetry: Boolean = false): RawChatGenerationResponse {
                if (server != null) {
                    // Сервер сам додає поправки, тож userText із ними тут не потрібен.
                    return server.generate(
                        LiaCall(
                            LiaCall.Kind.CHAT, actionId, languageProvider(),
                            systemInstruction = prompt.systemInstruction, userPrompt = prompt.userPrompt,
                            image = bitmapForRequest, unverifiedMeasures = measures, safetyRetry = safetyRetry
                        )
                    )
                }
                val multimodalGenerator = generateChatMultimodal
                return when {
                    multimodalGenerator != null -> {
                        multimodalGenerator(prompt.systemInstruction, userText, bitmapForRequest)
                    }
                    bitmapForRequest == null && generateChatText != null ->
                        RawChatGenerationResponse(generateChatText.invoke(prompt.systemInstruction, userText))
                    else -> {
                        val model = createChatGenerativeModel(prompt.systemInstruction)
                        val inputContent = content {
                            bitmapForRequest?.let { image(it) }
                            text(userText)
                        }
                        val response = if (bitmapForRequest == null) model.generateContent(userText)
                        else model.generateContent(inputContent)
                        val usage = response.usageMetadata
                        RawChatGenerationResponse(
                            text = response.text,
                            promptTokenCount = usage?.promptTokenCount,
                            outputTokenCount = usage?.candidatesTokenCount,
                            totalTokenCount = usage?.totalTokenCount,
                            billableTokens = response.billableTokens()
                        )
                    }
                }
            }

            var sizeNote = ""
            var firstReply: RawChatGenerationResponse? = null
            val rawGenResponse = kotlinx.coroutines.withTimeoutOrNull(90_000L) {
                val first = generateOnce(prompt.userPrompt)
                firstReply = first
                // Захист від вигадок: розміри, яких немає в даних, — одна повторна генерація з поправкою.
                val ungrounded = first.text?.let {
                    com.flowers.app.domain.lia.UngroundedFacts.find(it, prompt.systemInstruction + "\n" + prompt.userPrompt) +
                        com.flowers.app.domain.lia.UngroundedFacts.obsoleteIn(it, prompt.obsoleteMeasures)
                }.orEmpty().distinct()
                if (ungrounded.isEmpty()) first
                else {
                    sizeNote = com.flowers.app.domain.lia.UngroundedFacts.correctionNote(ungrounded)
                    measures = ungrounded
                    // Повтор лише уточнює розміри: якщо він не вдався, лишається перша, уже готова відповідь.
                    val second = try {
                        generateOnce(prompt.userPrompt + sizeNote)
                    } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        null
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    val billable = if (second == null) first.billableTokens else sumBillable(first.billableTokens, second.billableTokens)
                    (second?.takeUnless { it.text.isNullOrBlank() } ?: first).copy(billableTokens = billable)
                }
            } ?: firstReply
            if (rawGenResponse == null) {
                outcome = LiaGenerationOutcome.TIMEOUT
                return@withContext PlantChatResult.Timeout()
            }

            billableTokens = rawGenResponse.billableTokens
            outcome = LiaGenerationOutcome.INVALID_RESPONSE

            // Фільтр відхиляє всю відповідь через одне слово, тому спершу одна повторна генерація.
            // Заготовка лишається, лише якщо й друга відповідь небезпечна або не прийшла.
            var finalResponse = rawGenResponse
            if (rawGenResponse.text?.let { PlantSafetyGuardrail.containsUnsafeAdvice(listOf(it.trim())) } == true) {
                val retry = try {
                    kotlinx.coroutines.withTimeoutOrNull(45_000L) {
                        generateOnce(prompt.userPrompt + sizeNote + PlantSafetyGuardrail.retryNote(), safetyRetry = true)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (retry != null) {
                    billableTokens = sumBillable(rawGenResponse.billableTokens, retry.billableTokens)
                    val text = retry.text
                    if (!text.isNullOrBlank() && !PlantSafetyGuardrail.containsUnsafeAdvice(listOf(text.trim()))) {
                        finalResponse = retry
                    }
                }
            }
            val rawResponse = finalResponse.text
            if (rawResponse.isNullOrBlank()) {
                return@withContext PlantChatResult.InvalidResponse()
            }

            val trimmed = rawResponse.trim()

            // Додатковий захист: верифікація через PlantSafetyGuardrail на отрутохімікати/токсичні суміші
            val (sanitizedReply, isSanitized) = if (PlantSafetyGuardrail.containsUnsafeAdvice(listOf(trimmed))) {
                Pair(
                    languageProvider().let { PlantSafetyGuardrail.safeFirstAidSteps(it).joinToString("\n") + "\n\n" + PlantSafetyGuardrail.safetyNotice(it) },
                    true
                )
            } else {
                Pair(trimmed, false)
            }

            val precounted = countChatTokens?.let { counter ->
                runCatching { counter(prompt.systemInstruction, prompt.userPrompt, bitmapForRequest) }.getOrNull()
            }

            val tokenUsage = PlantChatTokenEstimator.buildUsage(
                prompt = prompt,
                replyText = sanitizedReply,
                hasPhoto = (imageFile != null),
                imageWidth = imageWidth,
                imageHeight = imageHeight,
                sdkPromptTokens = finalResponse.promptTokenCount,
                sdkOutputTokens = finalResponse.outputTokenCount,
                sdkTotalTokens = finalResponse.totalTokenCount,
                precountedTokens = precounted
            )

            if (costLedger != null && plantId > 0L && !isSanitized) {
                feature = runCatching {
                    val proposal = LiaPersonaEngine.parseStructuredOrPlain(sanitizedReply)
                        .recoveryPlanProposal ?: return@runCatching feature
                    if (proposal.steps.isEmpty() || proposal.steps.any { it.description.isBlank() }) {
                        return@runCatching feature
                    }
                    when {
                        activePlan == null && proposal.steps.size in 3..6 -> LiaCostFeature.PLAN_CREATE
                        activePlan != null && proposal.reason.isNotBlank() &&
                            proposal.steps.size + activePlan.steps.count { it.status != RecoveryStepStatus.PENDING } <= 6 ->
                            LiaCostFeature.PLAN_UPDATE
                        else -> feature
                    }
                }.getOrDefault(feature)
            }
            outcome = LiaGenerationOutcome.RESPONSE
            PlantChatResult.Success(
                reply = sanitizedReply,
                isSafetySanitized = isSanitized,
                tokenUsage = tokenUsage
            )
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            outcome = LiaGenerationOutcome.TIMEOUT
            PlantChatResult.Timeout()
        } catch (e: kotlinx.coroutines.CancellationException) {
            outcome = LiaGenerationOutcome.CANCELLED
            throw e
        } catch (e: Exception) {
            mapChatError(e)
        } finally {
            try {
                decodedBitmap?.recycle()
            } catch (_: Throwable) {
            }
            mutex.unlock()
            if (attempted) recordCost(feature, imageFile != null, outcome, billableTokens)
        }
    }

    private fun mapChatError(e: Throwable): PlantChatResult {
        runCatching {
            android.util.Log.w(
                "GeminiPlantService",
                "Chat AI failed [${com.flowers.app.BuildConfig.BUILD_TYPE}/${com.flowers.app.BuildConfig.VERSION_NAME}]: ${AiErrorMapper.sanitizeDiagnostics(e)}"
            )
        }
        val errorMsg = AiErrorMapper.map(e)
        return when (errorMsg) {
            AiErrorMapper.MSG_TIMEOUT -> PlantChatResult.Timeout(errorMsg)
            AiErrorMapper.MSG_NO_INTERNET -> PlantChatResult.Offline(errorMsg)
            AiErrorMapper.MSG_RATE_LIMIT -> PlantChatResult.RateLimited(errorMsg)
            AiErrorMapper.MSG_UNKNOWN -> PlantChatResult.ServiceError("Не вдалося отримати відповідь від помічника. Перевірте підключення до інтернету та спробуйте ще раз.")
            else -> PlantChatResult.ServiceError(errorMsg)
        }
    }
}
