package com.flowers.app.domain.lia

enum class RecoveryPlanStatus {
    ACTIVE,
    COMPLETED,
    DISMISSED
}

enum class RecoveryStepStatus {
    PENDING,
    COMPLETED,
    SKIPPED
}

data class RecoveryStep(
    val id: String,
    val description: String,
    val scheduledAtMillis: Long,
    val condition: String? = null,
    val why: String? = null,
    val expected: String? = null,
    val reviewIf: String? = null,
    val status: RecoveryStepStatus = RecoveryStepStatus.PENDING,
    val completedAtMillis: Long? = null
)

/** Чи є що показати під кроком. */
val RecoveryStep.hasExplanation: Boolean
    get() = !why.isNullOrBlank() || !expected.isNullOrBlank() || !reviewIf.isNullOrBlank()

data class RecoveryPlan(
    val id: String,
    val plantId: Long,
    val title: String,
    val reason: String,
    val durationDays: Int,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val status: RecoveryPlanStatus = RecoveryPlanStatus.ACTIVE,
    val adjustmentNote: String? = null,
    val steps: List<RecoveryStep> = emptyList(),
    val plantCreatedAt: Long? = null
) {
    val completedStepsCount: Int get() = steps.count { it.status == RecoveryStepStatus.COMPLETED }
    val allStepsDone: Boolean get() = steps.isNotEmpty() && steps.all { it.status != RecoveryStepStatus.PENDING }
}
