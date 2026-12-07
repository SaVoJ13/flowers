package com.flowers.app.domain.lia

/**
 * Controlled emotional states of LIA Persona.
 * The model may recommend a state, but [LiaEmotionResolver] always enforces factual alignment.
 */
enum class LiaEmotion {
    CALM,
    CURIOUS,
    CONCERNED,
    ENCOURAGED,
    DELIGHTED,
    THOUGHTFUL,
    UNCERTAIN;

    companion object {
        fun parseOrNull(raw: String?): LiaEmotion? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
        }
    }
}

/**
 * Factual trend detected from local plant history, photos, and care steps.
 */
enum class PlantHealthTrend {
    STABLE,
    IMPROVING,
    CONFIRMED_RECOVERY,
    WORSENING,
    UNKNOWN
}

/**
 * Local factual signals used by [LiaEmotionResolver] to validate/override model emotion.
 */
data class LiaEmotionFacts(
    val newGrowthDetected: Boolean = false,
    val trend: PlantHealthTrend = PlantHealthTrend.STABLE,
    val confidence: String = "MEDIUM",
    val requiresMoreData: Boolean = false,
    val noImportantChange: Boolean = false,
    val multipleCausesConsidered: Boolean = false
)
