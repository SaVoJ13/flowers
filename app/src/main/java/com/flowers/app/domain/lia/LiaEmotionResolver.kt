package com.flowers.app.domain.lia

import java.util.Locale

/**
 * Deterministic controller ensuring LIA's emotional state always matches local facts.
 * Prevents the AI model from inventing new emotions or exaggerating severity/joy.
 */
object LiaEmotionResolver {

    fun resolve(
        modelSuggestedEmotion: String?,
        facts: LiaEmotionFacts
    ): LiaEmotion {
        val parsed = LiaEmotion.parseOrNull(modelSuggestedEmotion)
        val normalizedConfidence = facts.confidence.trim().uppercase(Locale.ROOT)

        // 1. Low confidence always overrides overly confident emotions unless worsening needs careful concern
        if (normalizedConfidence == "LOW") {
            return if (facts.trend == PlantHealthTrend.WORSENING && parsed == LiaEmotion.CONCERNED) {
                LiaEmotion.CONCERNED
            } else {
                LiaEmotion.UNCERTAIN
            }
        }

        // 2. Confirmed new growth (leaf, shoot, bud) or confirmed recovery -> DELIGHTED
        if (facts.newGrowthDetected || facts.trend == PlantHealthTrend.CONFIRMED_RECOVERY) {
            return LiaEmotion.DELIGHTED
        }

        // 3. Worsening trend -> CONCERNED (calm, never panicked)
        if (facts.trend == PlantHealthTrend.WORSENING) {
            return LiaEmotion.CONCERNED
        }

        // 4. Improving trend -> ENCOURAGED (or DELIGHTED if model suggested DELIGHTED)
        if (facts.trend == PlantHealthTrend.IMPROVING) {
            return if (parsed == LiaEmotion.DELIGHTED) LiaEmotion.DELIGHTED else LiaEmotion.ENCOURAGED
        }

        // 5. Needs more observation/photo
        if (facts.requiresMoreData) {
            return if (parsed == LiaEmotion.UNCERTAIN) LiaEmotion.UNCERTAIN else LiaEmotion.CURIOUS
        }

        // 6. Multiple causes being weighed
        if (facts.multipleCausesConsidered) {
            return LiaEmotion.THOUGHTFUL
        }

        // 7. No important change -> CALM
        if (facts.noImportantChange) {
            return LiaEmotion.CALM
        }

        // 8. Validate model suggestion when facts are neutral; never allow unknown states
        return when (parsed) {
            LiaEmotion.CALM,
            LiaEmotion.CURIOUS,
            LiaEmotion.CONCERNED,
            LiaEmotion.ENCOURAGED,
            LiaEmotion.DELIGHTED,
            LiaEmotion.THOUGHTFUL,
            LiaEmotion.UNCERTAIN -> parsed
            null -> LiaEmotion.CALM
        }
    }
}
