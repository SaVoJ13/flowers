package com.flowers.app.domain

import com.flowers.app.data.content.CodeTexts
import com.flowers.app.data.model.DiagnosisResult
import com.flowers.app.data.model.SymptomNode
import java.util.concurrent.TimeUnit

object SymptomCorrelationEngine {

    /**
     * Correlates the chosen symptom with the timestamp of the last watering event.
     */
    fun evaluate(
        symptom: SymptomNode,
        lastWateredTimestamp: Long?,
        currentTimestamp: Long = System.currentTimeMillis(),
        language: String = "uk"
    ): DiagnosisResult {
        val texts = CodeTexts.of(language)
        // If symptom requires context check on recent watering
        if (symptom.context_check == "watering_recency") {
            val daysSinceWatering = if (lastWateredTimestamp != null) {
                val diffMillis = (currentTimestamp - lastWateredTimestamp).coerceAtLeast(0)
                TimeUnit.MILLISECONDS.toDays(diffMillis).toInt()
            } else {
                null
            }

            if (daysSinceWatering != null && daysSinceWatering <= 3 && symptom.branch_recent_watering_le_3_days != null) {
                val branch = symptom.branch_recent_watering_le_3_days
                return DiagnosisResult(
                    probableCause = branch.probable_cause_uk,
                    explanation = branch.explanation_uk,
                    actionPlan = branch.action_plan_uk,
                    contextNote = texts.wateredDaysAgoOverwater(daysSinceWatering)
                )
            } else if (daysSinceWatering != null && daysSinceWatering >= 7 && symptom.branch_old_watering_gt_7_days != null) {
                val branch = symptom.branch_old_watering_gt_7_days
                return DiagnosisResult(
                    probableCause = branch.probable_cause_uk,
                    explanation = branch.explanation_uk,
                    actionPlan = branch.action_plan_uk,
                    contextNote = texts.wateredDaysAgoDry(daysSinceWatering)
                )
            } else if (symptom.branch_recent_watering_le_3_days != null) {
                // Default fallback if intermediate
                val branch = symptom.branch_recent_watering_le_3_days
                return DiagnosisResult(
                    probableCause = branch.probable_cause_uk,
                    explanation = branch.explanation_uk,
                    actionPlan = branch.action_plan_uk,
                    contextNote = texts.wateredDaysAgo(daysSinceWatering)
                )
            }
        }

        // Standard symptoms without dynamic watering correlation
        return DiagnosisResult(
            probableCause = symptom.probable_cause_uk ?: texts.defaultCause,
            explanation = symptom.explanation_uk ?: texts.defaultExplanation,
            actionPlan = symptom.action_plan_uk ?: listOf(texts.defaultAction),
            contextNote = null
        )
    }
}
