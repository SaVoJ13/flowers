package com.flowers.app.domain.lia

import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.domain.ReminderCalculator
import java.util.Locale

enum class ProactiveTriggerType {
    NEW_GROWTH,
    NEW_PHOTO,
    CHECK_DUE,
    STEP_COMPLETED,
    POSITIVE_TREND,
    NEGATIVE_TREND,
    STALE_CONTROL_PHOTO,
    MISSED_IMPORTANT_CHECK
}

data class ProactiveObservation(
    val triggerType: ProactiveTriggerType,
    val emotion: LiaEmotion,
    val plantId: Long,
    val offersPhotoButton: Boolean = false
)

/**
 * Generates proactive LIA observations strictly from real local plant events and recovery plans.
 */
object LiaProactiveObserver {

    private const val STALE_PHOTO_DAYS_MS = 10L * 86_400_000L
    private const val MISSED_CHECK_GRACE_MS = 2L * 86_400_000L

    fun evaluate(
        plant: PlantEntity,
        events: List<CareEventEntity>,
        activePlan: RecoveryPlan?,
        nowMillis: Long = System.currentTimeMillis()
    ): ProactiveObservation? {
        val plantEvents = events
            .filter {
                it.plantId == plant.id && it.eventType != LiaMoment.EVENT_TYPE &&
                    it.eventType != LiaPlanCompletion.EVENT_TYPE
            }
            .sortedByDescending { it.timestamp }

        val latestEvent = plantEvents.firstOrNull()
        val notesLower = latestEvent?.notes.orEmpty().lowercase(Locale.ROOT)

        // 1. New leaf / shoot / bud mentioned in recent observation
        if (latestEvent != null &&
            (nowMillis - latestEvent.timestamp) <= 3L * 86_400_000L &&
            listOf("новий листок", "пагін", "бутон", "new leaf", "new shoot", "bud", "neues blatt", "nueva hoja", "новый лист")
                .any { notesLower.contains(it) }
        ) {
            return ProactiveObservation(
                triggerType = ProactiveTriggerType.NEW_GROWTH,
                emotion = LiaEmotion.DELIGHTED,
                plantId = plant.id,
                offersPhotoButton = true
            )
        }

        // 2. Active recovery plan step recently completed
        if (activePlan != null && activePlan.completedStepsCount > 0 && activePlan.status == RecoveryPlanStatus.ACTIVE) {
            return ProactiveObservation(
                triggerType = ProactiveTriggerType.STEP_COMPLETED,
                emotion = LiaEmotion.ENCOURAGED,
                plantId = plant.id,
                offersPhotoButton = true
            )
        }

        // 3. Missed important check (>2 days overdue)
        if (plant.nextCheckDate + MISSED_CHECK_GRACE_MS < nowMillis) {
            return ProactiveObservation(
                triggerType = ProactiveTriggerType.MISSED_IMPORTANT_CHECK,
                emotion = LiaEmotion.CURIOUS,
                plantId = plant.id,
                offersPhotoButton = false
            )
        }

        // 4. Stale control photo when plant has active plan or health check history
        val lastPhotoEvent = plantEvents.firstOrNull { !it.photoUri.isNullOrBlank() }
        if (activePlan != null &&
            (lastPhotoEvent == null || (nowMillis - lastPhotoEvent.timestamp) > STALE_PHOTO_DAYS_MS)
        ) {
            return ProactiveObservation(
                triggerType = ProactiveTriggerType.STALE_CONTROL_PHOTO,
                emotion = LiaEmotion.CURIOUS,
                plantId = plant.id,
                offersPhotoButton = true
            )
        }

        // 5. Check due today
        if (ReminderCalculator.isDue(plant.nextCheckDate, nowMillis)) {
            return ProactiveObservation(
                triggerType = ProactiveTriggerType.CHECK_DUE,
                emotion = LiaEmotion.CALM,
                plantId = plant.id,
                offersPhotoButton = false
            )
        }

        // 6. Recent photo added
        if (lastPhotoEvent != null && (nowMillis - lastPhotoEvent.timestamp) <= 2L * 86_400_000L) {
            return ProactiveObservation(
                triggerType = ProactiveTriggerType.NEW_PHOTO,
                emotion = LiaEmotion.ENCOURAGED,
                plantId = plant.id,
                offersPhotoButton = false
            )
        }

        return null
    }
}
