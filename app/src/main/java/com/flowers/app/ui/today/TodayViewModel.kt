package com.flowers.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.flowers.app.data.local.entity.CarePodEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.repository.FlowersRepository
import com.flowers.app.domain.ReminderCalculator
import com.flowers.app.data.local.RecoveryPlanStore
import com.flowers.app.domain.lia.RecoveryPlanStatus
import com.flowers.app.domain.lia.RecoveryStep
import com.flowers.app.domain.lia.RecoveryStepStatus
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TodayPlanTask(
    val plant: PlantEntity,
    val step: RecoveryStep,
    val stepNumber: Int = 0,
    val totalSteps: Int = 0
)

/** Factual progress of one active recovery plan, used by LIA's note on Today (CR-001). */
data class TodayPlanProgress(val plant: PlantEntity, val currentStep: Int, val totalSteps: Int)

data class TodayCompletion(val plant: PlantEntity, val timestamp: Long, val eventType: String? = null, val description: String? = null)

data class TodayUiState(
    val now: Long = 0,
    val upcomingPlanSteps: List<TodayPlanTask> = emptyList(),
    val activePlans: List<TodayPlanProgress> = emptyList(),
    val completedToday: List<TodayCompletion> = emptyList(),
    val duePlanSteps: List<TodayPlanTask> = emptyList(),
    val duePlants: List<PlantEntity> = emptyList(),
    val upcomingPlants: List<PlantEntity> = emptyList(),
    val allPlants: List<PlantEntity> = emptyList(),
    val featuredPlant: PlantEntity? = null,
    val generalPods: List<CarePodEntity> = emptyList(),
    val isLoading: Boolean = false,
    val processingPlantIds: Set<Long> = emptySet(),
    val plantToConfirmWatering: PlantEntity? = null
)

class TodayViewModel(
    private val repository: FlowersRepository,
    private val recoveryPlanStore: RecoveryPlanStore? = null,
    private val nowProvider: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _isLoading = MutableStateFlow(false)
    private val _processingPlantIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _plantToConfirmWatering = MutableStateFlow<PlantEntity?>(null)
    private val _refreshTrigger = MutableStateFlow(0)

    /**
     * Emits the current time now, again at the next calendar midnight, and whenever the screen is
     * resumed. No periodic polling: one suspended delay until the next day boundary.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val clock: Flow<Long> = _refreshTrigger.flatMapLatest {
        flow {
            while (true) {
                val now = nowProvider()
                emit(now)
                val nextMidnight = ReminderCalculator.calculateSnoozeDate(1, now)
                delay((nextMidnight - now).coerceAtLeast(1000L) + 500L)
            }
        }
    }

    private val plants = repository.getAllActivePlants()
    @OptIn(ExperimentalCoroutinesApi::class)
    private val careEvents = plants.map { list -> list.map { it.id } }.distinctUntilChanged().flatMapLatest { ids ->
        if (ids.isEmpty()) flowOf(emptyList())
        else combine(ids.map(repository::getEventsForPlant)) { events -> events.flatMap { it } }
    }

    val uiState: StateFlow<TodayUiState> = combine(
        combine(
            plants, clock, recoveryPlanStore?.observePlans() ?: flowOf(emptyList()), careEvents
        ) { plants, now, plans, events ->
            val byId = plants.associateBy { it.id }
            val activePlans = plans.filter { it.status == RecoveryPlanStatus.ACTIVE }
            val pending = activePlans.flatMap { plan ->
                val plant = byId[plan.plantId]?.takeIf { it.createdAt == plan.plantCreatedAt }
                    ?: return@flatMap emptyList()
                plan.steps.mapIndexedNotNull { index, step ->
                    if (step.status == RecoveryStepStatus.PENDING) {
                        TodayPlanTask(plant, step, stepNumber = index + 1, totalSteps = plan.steps.size)
                    } else null
                }
            }.sortedBy { it.step.scheduledAtMillis }
            val planProgress = activePlans.mapNotNull { plan ->
                val plant = byId[plan.plantId]?.takeIf { it.createdAt == plan.plantCreatedAt }
                    ?: return@mapNotNull null
                if (plan.steps.isEmpty()) return@mapNotNull null
                // Steps can be closed in any order, so the current step is the first one still pending.
                val firstPending = plan.steps.indexOfFirst { it.status == RecoveryStepStatus.PENDING }
                val current = if (firstPending >= 0) firstPending + 1 else plan.steps.size
                TodayPlanProgress(plant, current, plan.steps.size)
            }
            val start = ReminderCalculator.normalizeToStartOfDay(now)
            val nextDay = ReminderCalculator.calculateSnoozeDate(1, now)
            val completed = events.filter {
                it.timestamp in start until nextDay && it.eventType in setOf("WATER", "CHECK_STATE", "HEALTH_CHECK", "REPOT", "FERTILIZE")
            }.mapNotNull { event ->
                byId[event.plantId]?.let { TodayCompletion(it, event.timestamp, eventType = event.eventType) }
            } + plans.flatMap { plan ->
                val plant = byId[plan.plantId]?.takeIf { it.createdAt == plan.plantCreatedAt }
                    ?: return@flatMap emptyList()
                plan.steps.mapNotNull { step ->
                    val timestamp = step.completedAtMillis ?: return@mapNotNull null
                    if (step.status == RecoveryStepStatus.COMPLETED && timestamp in start until nextDay) {
                        TodayCompletion(plant, timestamp, description = step.description)
                    } else null
                }
            }
            TodayUiState(
                now = now,
                allPlants = plants,
                duePlanSteps = pending.filter { ReminderCalculator.isDue(it.step.scheduledAtMillis, now) },
                upcomingPlanSteps = pending.filterNot { ReminderCalculator.isDue(it.step.scheduledAtMillis, now) },
                activePlans = planProgress,
                completedToday = completed.sortedByDescending { it.timestamp }
            )
        },
        repository.getGeneralPods(),
        _isLoading,
        _processingPlantIds,
        _plantToConfirmWatering
    ) { plantsAndNow, generalPods, isLoading, processingIds, plantToConfirm ->
        val allPlants = plantsAndNow.allPlants
        val now = plantsAndNow.now
        val due = allPlants.filter { ReminderCalculator.isDue(it.nextCheckDate, now) }
        val upcoming = allPlants.filter { !ReminderCalculator.isDue(it.nextCheckDate, now) }
        val featured = due.firstOrNull()
            ?: allPlants.maxByOrNull { it.lastWateredDate ?: it.createdAt }
        plantsAndNow.copy(
            duePlants = due,
            upcomingPlants = upcoming,
            allPlants = allPlants,
            featuredPlant = featured,
            generalPods = generalPods,
            isLoading = isLoading,
            processingPlantIds = processingIds,
            plantToConfirmWatering = plantToConfirm
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TodayUiState(isLoading = true)
    )

    /** Called when the app returns to the foreground: recomputes due/upcoming for the current day. */
    fun onScreenResumed() {
        _refreshTrigger.update { it + 1 }
    }

    /**
     * Request watering: opens explicit confirmation dialog to prevent accidental clicks.
     */
    fun onWaterClicked(plant: PlantEntity) {
        if (_processingPlantIds.value.contains(plant.id)) return
        _plantToConfirmWatering.value = plant
    }

    /**
     * User confirms actual watering occurred.
     */
    fun onWaterConfirmed() {
        val plant = _plantToConfirmWatering.value ?: return
        _plantToConfirmWatering.value = null
        if (_processingPlantIds.value.contains(plant.id)) return
        _processingPlantIds.update { it + plant.id }

        viewModelScope.launch {
            try {
                repository.performWatering(plant)
            } finally {
                _processingPlantIds.update { it - plant.id }
            }
        }
    }

    /**
     * Dismiss watering confirmation dialog without saving.
     */
    fun onWaterConfirmationDismissed() {
        _plantToConfirmWatering.value = null
    }

    /**
     * Postpone soil check by 2 calendar days because soil is still moist.
     * Does NOT update lastWateredDate.
     */
    fun onSnoozeTwoDaysClicked(plant: PlantEntity) {
        if (_processingPlantIds.value.contains(plant.id)) return
        _processingPlantIds.update { it + plant.id }

        viewModelScope.launch {
            try {
                repository.snoozePlant(plant, days = 2)
            } finally {
                _processingPlantIds.update { it - plant.id }
            }
        }
    }

    /**
     * Custom snooze if triggered via menu.
     */
    fun onSnoozeClicked(plant: PlantEntity, days: Int) {
        if (_processingPlantIds.value.contains(plant.id)) return
        _processingPlantIds.update { it + plant.id }

        viewModelScope.launch {
            try {
                repository.snoozePlant(plant, days)
            } finally {
                _processingPlantIds.update { it - plant.id }
            }
        }
    }

    fun onSkipClicked(plant: PlantEntity) {
        if (_processingPlantIds.value.contains(plant.id)) return
        _processingPlantIds.update { it + plant.id }

        viewModelScope.launch {
            try {
                repository.skipPlant(plant)
            } finally {
                _processingPlantIds.update { it - plant.id }
            }
        }
    }

    class Factory(
        private val repository: FlowersRepository,
        private val recoveryPlanStore: RecoveryPlanStore? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TodayViewModel(repository, recoveryPlanStore) as T
        }
    }
}
