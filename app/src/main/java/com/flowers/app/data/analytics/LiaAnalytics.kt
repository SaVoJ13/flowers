package com.flowers.app.data.analytics

import com.flowers.app.domain.lia.LiaEmotion
import com.flowers.app.domain.lia.ProactiveTriggerType
import com.flowers.app.domain.lia.RecoveryPlanStatus
import com.flowers.app.ui.components.ConfidenceLevel

enum class LiaAnalyticsEventName(val wireName: String) {
    LIA_OPENED("lia_opened"),
    LIA_EMOTION_RENDERED("lia_emotion_rendered"),
    LIA_GROWTH_DETECTED("lia_growth_detected"),
    LIA_PHOTO_SUGGESTION_SHOWN("lia_photo_suggestion_shown"),
    LIA_PHOTO_SUGGESTION_ACCEPTED("lia_photo_suggestion_accepted"),
    LIA_CHECKIN_CREATED("lia_checkin_created"),
    LIA_RESPONSE_HELPFUL("lia_response_helpful"),
    LIA_RESPONSE_NOT_HELPFUL("lia_response_not_helpful"),
    LIA_RESPONSE_REPORTED("lia_response_reported"),
    LIA_RECOVERY_PLAN_PROPOSED("lia_recovery_plan_proposed"),
    LIA_RECOVERY_PLAN_ACCEPTED("lia_recovery_plan_accepted"),
    LIA_RECOVERY_STEP_COMPLETED("lia_recovery_step_completed"),
    LIA_RECOVERY_PLAN_ADJUSTED("lia_recovery_plan_adjusted"),
    LIA_RECOVERY_PLAN_COMPLETED("lia_recovery_plan_completed"),
    LIA_NOTIFICATION_OPENED("lia_notification_opened"),
    LIA_NOTIFICATION_DISMISSED("lia_notification_dismissed")
}

/**
 * Strictly non-PII analytics payload (§15).
 * Never carries plant names, chat text, photos, notes, or problem descriptions.
 */
data class LiaAnalyticsParams(
    val emotion: LiaEmotion? = null,
    val confidence: ConfidenceLevel? = null,
    val triggerType: ProactiveTriggerType? = null,
    val plantCountBucket: String? = null,
    val appLanguage: String? = null,
    val planStatus: RecoveryPlanStatus? = null,
    val daysSincePlanStart: Int? = null
)

data class LiaAnalyticsRecord(
    val event: LiaAnalyticsEventName,
    val params: LiaAnalyticsParams,
    val timestampMillis: Long = System.currentTimeMillis()
)

interface LiaAnalyticsSink {
    fun track(record: LiaAnalyticsRecord)
}

/**
 * Local privacy-safe analytics tracker (no network telemetry, honors PRIVACY_POLICY.md).
 */
object LiaAnalytics {

    private const val MAX_BUFFER = 200
    private val localBuffer = ArrayDeque<LiaAnalyticsRecord>(MAX_BUFFER)
    @Volatile
    var customSink: LiaAnalyticsSink? = null

    fun plantCountBucket(count: Int): String = when {
        count <= 0 -> "0"
        count == 1 -> "1"
        count in 2..5 -> "2-5"
        else -> "6+"
    }

    fun track(event: LiaAnalyticsEventName, params: LiaAnalyticsParams = LiaAnalyticsParams()) {
        val record = LiaAnalyticsRecord(event = event, params = params)
        synchronized(localBuffer) {
            if (localBuffer.size >= MAX_BUFFER) {
                localBuffer.removeFirst()
            }
            localBuffer.addLast(record)
        }
        customSink?.track(record)
    }

    fun snapshot(): List<LiaAnalyticsRecord> = synchronized(localBuffer) { localBuffer.toList() }

    fun clearForTesting() {
        synchronized(localBuffer) { localBuffer.clear() }
        customSink = null
    }
}
