package com.flowers.app.data.local

import com.flowers.app.domain.lia.LiaRecoveryPlanProposal
import com.flowers.app.domain.lia.LiaRecoveryStepProposal
import com.flowers.app.domain.lia.RecoveryPlan
import com.flowers.app.domain.lia.RecoveryPlanStatus
import com.flowers.app.domain.lia.RecoveryStep
import com.flowers.app.domain.lia.RecoveryStepStatus
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import com.flowers.app.data.local.entity.PlantEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

private const val DETACHED_PLANT_IDENTITY = Long.MIN_VALUE

/**
 * Local atomic JSON store for adaptive LIA recovery plans.
 * Enforces max 1 active plan per plant, 3-6 steps, and explained adjustments.
 */
class RecoveryPlanStore(
    private val storageFile: File,
    private val activePlants: Flow<List<PlantEntity>>? = null,
    private val nowProvider: () -> Long = System::currentTimeMillis,
    /** Викликається один раз, коли активний план стає завершеним. */
    private val onPlanCompleted: (RecoveryPlan) -> Unit = {}
) {
    private val gson = Gson()
    private val mutex = Mutex()
    private val plansFlow = MutableStateFlow(loadFromDisk())

    fun observePlans(): Flow<List<RecoveryPlan>> = activePlants?.let { plants ->
        combine(plansFlow, plants) { plans, current ->
            val identities = current.associate { it.id to it.createdAt }
            plans.filter { it.plantCreatedAt != null && identities[it.plantId] == it.plantCreatedAt }
        }.distinctUntilChanged()
    } ?: plansFlow

    // Resolve legacy IDs before a restore can replace their rows. Keep unmatched records detached.
    suspend fun bindLegacyPlans(identities: Map<Long, Long>) = mutex.withLock {
        if (plansFlow.value.none { it.plantCreatedAt == null }) return@withLock
        persistLocked(plansFlow.value.map { plan ->
            if (plan.plantCreatedAt != null) plan else plan.copy(
                plantCreatedAt = identities[plan.plantId]?.takeIf { it <= plan.createdAtMillis }
                    ?: DETACHED_PLANT_IDENTITY
            )
        })
    }

    suspend fun withActivePlan(plant: PlantEntity, action: (RecoveryPlan) -> Unit) = mutex.withLock {
        activePlanForPlant(plant.id, plant.createdAt)?.let(action)
    }

    fun observeActivePlan(plantId: Long): Flow<RecoveryPlan?> =
        observePlans().map { list ->
            list.firstOrNull { it.plantId == plantId && it.status == RecoveryPlanStatus.ACTIVE }
        }

    fun activePlanForPlant(plantId: Long, plantCreatedAt: Long? = null): RecoveryPlan? =
        plansFlow.value.firstOrNull {
            it.plantId == plantId && it.plantCreatedAt == plantCreatedAt && it.status == RecoveryPlanStatus.ACTIVE
        }

    suspend fun replacePendingSteps(expected: RecoveryPlan, proposal: LiaRecoveryPlanProposal): RecoveryPlan? = mutex.withLock {
        val active = activePlanForPlant(expected.plantId, expected.plantCreatedAt)
        if (active != expected || proposal.reason.isBlank() || proposal.steps.isEmpty() ||
            proposal.steps.any { it.description.isBlank() }
        ) return@withLock null

        val retained = expected.steps.filter { it.status != RecoveryStepStatus.PENDING }
        if (retained.size + proposal.steps.size > 6) return@withLock null
        val now = nowProvider()
        val replacement = proposal.steps.map { step ->
            RecoveryStep(
                id = UUID.randomUUID().toString(),
                description = step.description,
                scheduledAtMillis = now + step.dayOffset.coerceIn(0, 30) * 86_400_000L,
                condition = step.condition,
                why = step.why,
                expected = step.expected,
                reviewIf = step.reviewIf
            )
        }
        val updated = expected.copy(
            durationDays = proposal.durationDays.coerceIn(2, 30),
            adjustmentNote = proposal.reason,
            steps = retained + replacement,
            updatedAtMillis = now
        )
        persistLocked(plansFlow.value.map { if (it.id == expected.id) updated else it })
        updated
    }

    fun observeAllPlansForPlant(plantId: Long): Flow<List<RecoveryPlan>> =
        observePlans().map { list ->
            list.filter { it.plantId == plantId }.sortedByDescending { it.createdAtMillis }
        }

    suspend fun createConfirmedPlan(
        plantId: Long,
        proposal: LiaRecoveryPlanProposal
    ): RecoveryPlan = mutex.withLock { createPlanLocked(plantId, proposal) }

    suspend fun createPlanIfNoneActive(plantId: Long, proposal: LiaRecoveryPlanProposal, plantCreatedAt: Long? = null): RecoveryPlan? =
        mutex.withLock {
            if (activePlanForPlant(plantId, plantCreatedAt) != null || proposal.steps.size !in 3..6 ||
                proposal.steps.any { it.description.isBlank() }
            ) return@withLock null
            createPlanLocked(plantId, proposal, plantCreatedAt)
        }

    private fun createPlanLocked(plantId: Long, proposal: LiaRecoveryPlanProposal, plantCreatedAt: Long? = null): RecoveryPlan {
        val now = nowProvider()
        val boundedSteps = proposal.steps.take(6).ifEmpty {
            listOf(
                LiaRecoveryStepProposal("Check soil moisture", 0),
                LiaRecoveryStepProposal("Check leaf undersides", 2),
                LiaRecoveryStepProposal("Take follow-up photo", 5)
            )
        }
        val normalizedSteps = if (boundedSteps.size < 3) {
            boundedSteps + List(3 - boundedSteps.size) { idx ->
                LiaRecoveryStepProposal(
                    description = "Follow-up check ${idx + 1}",
                    dayOffset = (idx + 1) * 2
                )
            }
        } else {
            boundedSteps
        }

        val steps = normalizedSteps.mapIndexed { index, step ->
            RecoveryStep(
                id = "${UUID.randomUUID().toString().take(8)}_$index",
                description = step.description,
                scheduledAtMillis = now + step.dayOffset.coerceAtLeast(0) * 86_400_000L,
                condition = step.condition,
                why = step.why,
                expected = step.expected,
                reviewIf = step.reviewIf
            )
        }

        val newPlan = RecoveryPlan(
            id = UUID.randomUUID().toString(),
            plantId = plantId,
            title = proposal.title,
            reason = proposal.reason,
            durationDays = proposal.durationDays.coerceIn(2, 30),
            createdAtMillis = now,
            updatedAtMillis = now,
            status = RecoveryPlanStatus.ACTIVE,
            steps = steps,
            plantCreatedAt = plantCreatedAt
        )

        // Max 1 active plan per plant: archive any previous active plan cleanly
        val updated = plansFlow.value.map { existing ->
            if (existing.plantId == plantId && existing.plantCreatedAt == plantCreatedAt &&
                existing.status == RecoveryPlanStatus.ACTIVE
            ) {
                existing.copy(status = RecoveryPlanStatus.DISMISSED, updatedAtMillis = now)
            } else {
                existing
            }
        } + newPlan

        persistLocked(updated)
        return newPlan
    }

    suspend fun completeStep(planId: String, stepId: String): RecoveryPlan? = mutex.withLock {
        val now = nowProvider()
        var result: RecoveryPlan? = null
        val updated = plansFlow.value.map { plan ->
            if (plan.id != planId) {
                plan
            } else {
                val newSteps = plan.steps.map { step ->
                    if (step.id == stepId) {
                        step.copy(status = RecoveryStepStatus.COMPLETED, completedAtMillis = now)
                    } else {
                        step
                    }
                }
                val nextStatus = if (newSteps.all { it.status != RecoveryStepStatus.PENDING }) {
                    RecoveryPlanStatus.COMPLETED
                } else {
                    plan.status
                }
                plan.copy(
                    steps = newSteps,
                    status = nextStatus,
                    updatedAtMillis = now
                ).also { result = it }
            }
        }
        val before = plansFlow.value
        persistLocked(updated)
        announceIfFinished(before, result)
        result
    }

    suspend fun skipStep(planId: String, stepId: String): RecoveryPlan? = mutex.withLock {
        val now = nowProvider()
        var result: RecoveryPlan? = null
        val updated = plansFlow.value.map { plan ->
            if (plan.id != planId) {
                plan
            } else {
                val newSteps = plan.steps.map { step ->
                    if (step.id == stepId) step.copy(status = RecoveryStepStatus.SKIPPED) else step
                }
                val nextStatus = if (newSteps.all { it.status != RecoveryStepStatus.PENDING }) {
                    RecoveryPlanStatus.COMPLETED
                } else {
                    plan.status
                }
                plan.copy(steps = newSteps, status = nextStatus, updatedAtMillis = now).also { result = it }
            }
        }
        val before = plansFlow.value
        persistLocked(updated)
        announceIfFinished(before, result)
        result
    }

    suspend fun rescheduleStep(planId: String, stepId: String, daysForward: Int): RecoveryPlan? = mutex.withLock {
        val now = nowProvider()
        var result: RecoveryPlan? = null
        val updated = plansFlow.value.map { plan ->
            if (plan.id != planId) {
                plan
            } else {
                val newSteps = plan.steps.map { step ->
                    if (step.id == stepId) {
                        step.copy(
                            scheduledAtMillis = now + daysForward.coerceAtLeast(1) * 86_400_000L
                        )
                    } else {
                        step
                    }
                }
                plan.copy(steps = newSteps, updatedAtMillis = now).also { result = it }
            }
        }
        persistLocked(updated)
        result
    }

    suspend fun finishPlanEarly(planId: String, reason: String? = null, expected: RecoveryPlan? = null): RecoveryPlan? = mutex.withLock {
        val now = nowProvider()
        var result: RecoveryPlan? = null
        val updated = plansFlow.value.map { plan ->
            if (plan.id != planId || plan.status != RecoveryPlanStatus.ACTIVE || (expected != null && plan != expected)) {
                plan
            } else {
                plan.copy(
                    status = RecoveryPlanStatus.COMPLETED,
                    adjustmentNote = reason ?: plan.adjustmentNote,
                    updatedAtMillis = now
                ).also { result = it }
            }
        }
        val before = plansFlow.value
        persistLocked(updated)
        announceIfFinished(before, result)
        result
    }

    /**
     * Adjusts an active plan only with an explicit explanation and new observation/photo evidence.
     */
    suspend fun adjustPlanWithExplanation(
        planId: String,
        explanation: String,
        hasNewObservationOrPhoto: Boolean,
        extraSteps: List<RecoveryStep> = emptyList()
    ): RecoveryPlan? = mutex.withLock {
        if (!hasNewObservationOrPhoto || explanation.isBlank()) return@withLock null
        val now = nowProvider()
        var result: RecoveryPlan? = null
        val updated = plansFlow.value.map { plan ->
            if (plan.id != planId || plan.status != RecoveryPlanStatus.ACTIVE) {
                plan
            } else {
                val combinedSteps = (plan.steps + extraSteps).take(6)
                plan.copy(
                    adjustmentNote = explanation.trim(),
                    steps = combinedSteps,
                    updatedAtMillis = now
                ).also { result = it }
            }
        }
        persistLocked(updated)
        result
    }

    suspend fun deletePlansForPlant(plantId: Long) = mutex.withLock {
        persistLocked(plansFlow.value.filterNot { it.plantId == plantId })
    }

    /** Вміст для резервної копії; null, якщо планів немає. */
    suspend fun exportForBackup(): ByteArray? = mutex.withLock {
        plansFlow.value.takeIf { it.isNotEmpty() }?.let { gson.toJson(it).toByteArray(Charsets.UTF_8) }
    }

    /**
     * Замінює плани вмістом резервної копії. Пошкоджений файл нічого не змінює:
     * поточні плани важливіші за нечитабельні, а відновлення колекції не повинно через нього падати.
     */
    suspend fun restoreFromBackup(source: File): Boolean = mutex.withLock {
        val plans = readPlans(source)?.takeIf { list -> list.all(::isComplete) } ?: return@withLock false
        persistLocked(plans)
        true
    }

    private fun readPlans(source: File): List<RecoveryPlan>? = runCatching {
        val type = object : TypeToken<List<RecoveryPlan>>() {}.type
        gson.fromJson<List<RecoveryPlan>>(source.readText(Charsets.UTF_8), type)
    }.getOrNull()

    // Gson лишає null у полях, яких немає в JSON, попри типи Kotlin.
    @Suppress("SENSELESS_COMPARISON", "USELESS_ELVIS")
    private fun isComplete(plan: RecoveryPlan): Boolean =
        plan != null && plan.id != null && plan.title != null && plan.reason != null &&
            plan.status != null && plan.steps != null &&
            plan.steps.all { it != null && it.id != null && it.description != null && it.status != null }

    private fun loadFromDisk(): List<RecoveryPlan> {
        if (!storageFile.exists() || storageFile.length() == 0L) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<RecoveryPlan>>() {}.type
            gson.fromJson<List<RecoveryPlan>>(storageFile.readText(Charsets.UTF_8), type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun announceIfFinished(before: List<RecoveryPlan>, after: RecoveryPlan?) {
        if (after?.status != RecoveryPlanStatus.COMPLETED) return
        if (before.any { it.id == after.id && it.status == RecoveryPlanStatus.ACTIVE }) onPlanCompleted(after)
    }

    private fun persistLocked(plans: List<RecoveryPlan>) {
        storageFile.parentFile?.mkdirs()
        val temp = File(storageFile.parentFile, "${storageFile.name}.tmp")
        FileOutputStream(temp).use { output ->
            output.write(gson.toJson(plans).toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        Files.move(temp.toPath(), storageFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        plansFlow.value = plans
    }
}
