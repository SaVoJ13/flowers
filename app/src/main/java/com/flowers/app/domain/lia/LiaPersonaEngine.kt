package com.flowers.app.domain.lia

import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.domain.ReminderCalculator
import com.google.gson.Gson
import java.util.Locale

/**
 * Coordinates structured parsing, emotion resolution, and safety validation for LIA replies.
 */
object LiaPersonaEngine {

    private val gson = Gson()

    fun processModelOutput(
        rawModelText: String,
        plant: PlantEntity,
        careEvents: List<CareEventEntity>,
        languageCode: String,
        nowMillis: Long = System.currentTimeMillis()
    ): LiaValidationResult {
        val parsed = parseStructuredOrPlain(rawModelText)
        val facts = deriveFacts(
            plant = plant,
            careEvents = careEvents,
            parsed = parsed,
            nowMillis = nowMillis
        )
        val isToxic = plant.toxicityInfo?.let {
            val lower = it.lowercase(Locale.ROOT)
            lower.contains("токсич") || lower.contains("toxic") || lower.contains("giftig") || lower.contains("tóxic")
        } ?: false

        return LiaResponseValidator.validate(
            raw = parsed,
            facts = facts,
            languageCode = languageCode,
            isPlantToxic = isToxic
        )
    }

    internal fun parseStructuredOrPlain(rawText: String): LiaStructuredResponse {
        val trimmed = rawText.trim()
        val jsonCandidate = extractJsonObject(trimmed)
        if (jsonCandidate != null) {
            val parsed = runCatching { gson.fromJson(jsonCandidate, LiaStructuredResponse::class.java) }.getOrNull()
            if (parsed != null && parsed.message.isNotBlank()) {
                return parsed
            }
        }
        return inferStructuredFromPlainText(trimmed)
    }

    private fun extractJsonObject(text: String): String? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }

    private fun inferStructuredFromPlainText(text: String): LiaStructuredResponse {
        val lower = text.lowercase(Locale.ROOT)
        val newGrowth = listOf("новий листок", "пагін", "бутон", "new leaf", "new shoot", "bud", "neues blatt", "nueva hoja", "новый лист")
            .any { lower.contains(it) }
        val worsening = listOf("плями збільш", "погірш", "гниття", "worsen", "root rot", "flecken größer", "empeor", "ухудш")
            .any { lower.contains(it) }
        val improving = listOf("обнадійливо", "краще", "не з'являються", "encouraging", "improving", "better", "besser", "mejor", "обнадеж")
            .any { lower.contains(it) }
        val uncertain = listOf("не впевнен", "складно сказати", "недостатньо", "uncertain", "not sure", "unsicher", "incierto", "не уверен")
            .any { lower.contains(it) }
        val curious = listOf("зробімо нове фото", "порівняти", "take a new photo", "neues foto", "foto nueva", "новое фото")
            .any { lower.contains(it) }

        val emotion = when {
            newGrowth -> LiaEmotion.DELIGHTED
            worsening -> LiaEmotion.CONCERNED
            improving -> LiaEmotion.ENCOURAGED
            uncertain -> LiaEmotion.UNCERTAIN
            curious -> LiaEmotion.CURIOUS
            else -> LiaEmotion.CALM
        }
        val confidence = if (uncertain) "LOW" else if (worsening || improving) "MEDIUM" else "HIGH"

        return LiaStructuredResponse(
            emotion = emotion.name,
            headline = "",
            message = text,
            confidence = confidence
        )
    }

    internal fun deriveFacts(
        plant: PlantEntity,
        careEvents: List<CareEventEntity>,
        parsed: LiaStructuredResponse,
        nowMillis: Long
    ): LiaEmotionFacts {
        val combined = "${parsed.headline} ${parsed.message} ${parsed.observation?.type.orEmpty()}".lowercase(Locale.ROOT)
        val newGrowth = parsed.observation?.type.equals("NEW_GROWTH", ignoreCase = true) ||
            listOf("новий листок", "новий пагін", "бутон", "new leaf", "new shoot", "neues blatt", "nueva hoja", "новый лист")
                .any { combined.contains(it) }

        val trend = when {
            parsed.observation?.type.equals("CONFIRMED_RECOVERY", ignoreCase = true) -> PlantHealthTrend.CONFIRMED_RECOVERY
            parsed.observation?.type.equals("POSSIBLE_WORSENING", ignoreCase = true) -> PlantHealthTrend.WORSENING
            parsed.observation?.type.equals("IMPROVING", ignoreCase = true) -> PlantHealthTrend.IMPROVING
            else -> PlantHealthTrend.STABLE
        }

        val isDue = ReminderCalculator.isDue(plant.nextCheckDate, nowMillis)
        return LiaEmotionFacts(
            newGrowthDetected = newGrowth,
            trend = trend,
            confidence = parsed.confidence,
            requiresMoreData = parsed.photoSuggestion?.requested == true,
            noImportantChange = careEvents.isEmpty() && !isDue && !newGrowth && trend == PlantHealthTrend.STABLE
        )
    }
}
