package com.flowers.app.ui.plants

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.flowers.app.R
import com.flowers.app.data.image.ImageProfile
import com.flowers.app.data.image.ImageProcessor
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.CarePodEntity
import com.flowers.app.data.local.entity.CatalogPlantEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.remote.IdentifyPlantResult
import com.flowers.app.data.remote.PlantIdentificationResponse
import com.flowers.app.data.repository.FlowersRepository
import com.flowers.app.domain.ReminderCalculator
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlantsListUiState(
    val plants: List<PlantEntity> = emptyList(),
    val rooms: List<String> = listOf(PlantsViewModel.ROOM_ALL),
    val selectedRoom: String = PlantsViewModel.ROOM_ALL
)

data class PlantDetailUiState(
    val plant: PlantEntity? = null,
    val species: CatalogPlantEntity? = null,
    val pods: List<CarePodEntity> = emptyList(),
    val events: List<CareEventEntity> = emptyList(),
    val isLoading: Boolean = true
)

data class AddPlantDraft(
    val customName: String = "",
    val speciesName: String = "",
    val botanicalName: String = "",
    val roomLocation: String = "Вітальня",
    val lightLevel: String = "INDIRECT",
    val checkIntervalDays: Int = 7,
    val wateringAdvice: String = "",
    val soilType: String = "",
    val toxicityInfo: String = "UNKNOWN"
)

/**
 * Стан майстра додавання рослини Flowers 2.0 (TASK-053).
 */
sealed class AddPlantUiState {
    object Idle : AddPlantUiState()
    object ProcessingPhoto : AddPlantUiState()
    data class AnalyzingWithAi(val photoFile: File) : AddPlantUiState()
    data class Confirmation(
        val photoFile: File?,
        val identification: PlantIdentificationResponse,
        val isOfflineFallback: Boolean = false
    ) : AddPlantUiState()
    data class NotAPlantError(
        val photoFile: File?,
        val message: String
    ) : AddPlantUiState()
    data class ErrorFallback(
        val photoFile: File?,
        val message: String,
        val isOffline: Boolean
    ) : AddPlantUiState()
}

class PlantsViewModel(
    private val repository: FlowersRepository,
    private val imageProcessorProvider: ((Context) -> ImageProcessor)? = null
) : ViewModel() {

    private val _selectedRoom = MutableStateFlow(ROOM_ALL)
    private val _addPlantUiState = MutableStateFlow<AddPlantUiState>(AddPlantUiState.Idle)
    val addPlantUiState: StateFlow<AddPlantUiState> = _addPlantUiState.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()
    private val _processingActionPlantIds = MutableStateFlow<Set<Long>>(emptySet())

    private var activeAnalysisJob: Job? = null
    private var pendingPhotoFile: File? = null
    var pendingDraft: AddPlantDraft? = null
        private set

    fun updatePendingDraft(draft: AddPlantDraft) {
        pendingDraft = draft
    }

    val listUiState: StateFlow<PlantsListUiState> = combine(
        repository.getAllActivePlants(),
        _selectedRoom
    ) { allPlants, selectedRoom ->
        val rooms = listOf(ROOM_ALL) + allPlants.map { it.roomLocation }.distinct().sorted()
        val filtered = if (selectedRoom == ROOM_ALL) allPlants else allPlants.filter { it.roomLocation == selectedRoom }
        PlantsListUiState(
            plants = filtered,
            rooms = rooms,
            selectedRoom = selectedRoom
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlantsListUiState()
    )

    fun editMoment(momentId: Long, text: String, onFailed: () -> Unit = {}) {
        viewModelScope.launch {
            if (!runCatching { repository.editMoment(momentId, text) }.getOrDefault(false)) onFailed()
        }
    }

    fun deleteMoment(momentId: Long, onFailed: () -> Unit = {}) {
        viewModelScope.launch {
            if (!runCatching { repository.deleteMoment(momentId) }.getOrDefault(false)) onFailed()
        }
    }

    fun onRoomSelected(room: String) {
        _selectedRoom.value = room
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun getPlantDetail(plantId: Long): StateFlow<PlantDetailUiState> {
        return repository.getPlantFlowById(plantId).flatMapLatest { plant ->
            if (plant == null) {
                flowOf(PlantDetailUiState(isLoading = false))
            } else {
                val speciesFlow = if (plant.speciesId != null) {
                    flowOf(repository.getCatalogPlantById(plant.speciesId))
                } else {
                    flowOf(null)
                }
                val podsFlow = if (plant.speciesId != null) {
                    repository.getPodsForSpecies(plant.speciesId)
                } else {
                    repository.getGeneralPods()
                }
                val eventsFlow = repository.getEventsForPlant(plantId)

                combine(speciesFlow, podsFlow, eventsFlow) { species, pods, events ->
                    PlantDetailUiState(
                        plant = plant,
                        species = species,
                        pods = pods,
                        events = events,
                        isLoading = false
                    )
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = PlantDetailUiState(isLoading = true)
        )
    }

    fun onPhotoSelected(uri: Uri, context: Context) {
        processSelectedPhoto(uri = uri, context = context, autoAnalyzeWithAi = true)
    }

    /**
     * D6.4 (S04 -> S05): Processes camera/gallery photo locally without calling Gemini AI.
     * AI identification remains an explicit opt-in action from S05.
     *
     * [temporarySource] is the app's own camera original (with EXIF/GPS); it is deleted once processed.
     */
    fun onPhotoSelectedWithoutAi(uri: Uri, context: Context, temporarySource: File? = null) {
        processSelectedPhoto(
            uri = uri,
            context = context,
            autoAnalyzeWithAi = false,
            temporarySource = temporarySource
        )
    }

    fun identifyPendingPhotoWithAi() {
        val photoFile = (addPlantUiState.value as? AddPlantUiState.Confirmation)?.photoFile
            ?: pendingPhotoFile
            ?: return
        if (!photoFile.exists() || !photoFile.isFile || photoFile.length() == 0L) return

        activeAnalysisJob?.cancel()
        activeAnalysisJob = viewModelScope.launch {
            analyzePhotoWithAi(photoFile)
        }
    }

    private fun processSelectedPhoto(
        uri: Uri,
        context: Context,
        autoAnalyzeWithAi: Boolean,
        temporarySource: File? = null
    ) {
        // Скасовуємо будь-яку попередню незавершену операцію ШІ
        activeAnalysisJob?.cancel()
        pendingPhotoFile?.let { if (it.exists() && it.isFile) it.delete() }
        pendingPhotoFile = null
        pendingDraft = null

        activeAnalysisJob = viewModelScope.launch {
            _addPlantUiState.value = AddPlantUiState.ProcessingPhoto
            val processor = imageProcessorProvider?.invoke(context) ?: ImageProcessor(context)
            val processResult = try {
                processor.processImage(uri, ImageProfile.SpeciesIdentification)
            } finally {
                temporarySource?.delete()
            }
            val imageResult = processResult.getOrNull()
            if (imageResult == null) {
                val error = processResult.exceptionOrNull()
                if (!isActive) return@launch
                _addPlantUiState.value = AddPlantUiState.ErrorFallback(
                    photoFile = null,
                    message = error?.message ?: context.getString(R.string.plants_error_process_photo),
                    isOffline = false
                )
                return@launch
            }

            val photoFile = imageResult.file
            pendingPhotoFile = photoFile

            if (!isActive) {
                if (photoFile.exists()) photoFile.delete()
                pendingPhotoFile = null
                return@launch
            }

            if (autoAnalyzeWithAi) {
                analyzePhotoWithAi(photoFile)
            } else {
                onManualEntryRequested(photoFile)
            }
        }
    }

    private suspend fun analyzePhotoWithAi(photoFile: File) {
        _addPlantUiState.value = AddPlantUiState.AnalyzingWithAi(photoFile = photoFile)
        val identifyResult = repository.identifyPlantFromPhoto(photoFile)

        if (!kotlinx.coroutines.currentCoroutineContext().let { coroutineContext ->
                coroutineContext[kotlinx.coroutines.Job]?.isActive != false
            }) {
            return
        }

        when (identifyResult) {
            is IdentifyPlantResult.Success -> {
                pendingDraft = null
                _addPlantUiState.value = AddPlantUiState.Confirmation(
                    photoFile = photoFile,
                    identification = identifyResult.response
                )
            }
            is IdentifyPlantResult.NotAPlant -> {
                _addPlantUiState.value = AddPlantUiState.NotAPlantError(
                    photoFile = photoFile,
                    message = identifyResult.message
                )
            }
            is IdentifyPlantResult.Error -> {
                _addPlantUiState.value = AddPlantUiState.ErrorFallback(
                    photoFile = photoFile,
                    message = identifyResult.message,
                    isOffline = identifyResult.isOffline
                )
            }
        }
    }

    fun onManualEntryRequested(photoFile: File? = null) {
        activeAnalysisJob?.cancel()
        activeAnalysisJob = null
        if (photoFile != null) {
            pendingPhotoFile = photoFile
        }
        val draft = pendingDraft

        _addPlantUiState.value = AddPlantUiState.Confirmation(
            photoFile = photoFile,
            identification = PlantIdentificationResponse(
                isPlant = true,
                nameUk = draft?.speciesName.orEmpty(),
                nameLatin = draft?.botanicalName.orEmpty(),
                confidence = "LOW",
                description = null,
                lightLevel = draft?.lightLevel ?: "INDIRECT",
                defaultCheckIntervalDays = draft?.checkIntervalDays ?: 7,
                wateringAdvice = draft?.wateringAdvice,
                soilType = draft?.soilType,
                toxicityInfo = draft?.toxicityInfo ?: "UNKNOWN",
                alternativeSpecies = emptyList()
            ),
            isOfflineFallback = true
        )
    }

    fun resetAddPlantFlow(discardPhoto: Boolean = true) {
        activeAnalysisJob?.cancel()
        activeAnalysisJob = null

        if (discardPhoto) {
            val fileToDelete = pendingPhotoFile ?: when (val state = _addPlantUiState.value) {
                is AddPlantUiState.AnalyzingWithAi -> state.photoFile
                is AddPlantUiState.Confirmation -> state.photoFile
                is AddPlantUiState.NotAPlantError -> state.photoFile
                is AddPlantUiState.ErrorFallback -> state.photoFile
                else -> null
            }
            fileToDelete?.let {
                if (it.exists() && it.isFile) {
                    it.delete()
                }
            }
            pendingPhotoFile = null
            pendingDraft = null
        }
        _addPlantUiState.value = AddPlantUiState.Idle
    }

    fun savePlant(
        plantId: Long?,
        customName: String,
        speciesId: String? = null,
        roomLocation: String = "Вітальня",
        lightLevel: String = "INDIRECT",
        checkIntervalDays: Int = 7,
        photoUri: String? = null,
        speciesName: String? = null,
        botanicalName: String? = null,
        description: String? = null,
        wateringAdvice: String? = null,
        soilType: String? = null,
        toxicityInfo: String? = null,
        aiConfidence: String? = null,
        isAiGenerated: Boolean = false,
        onSaved: () -> Unit
    ) {
        // Захист від дублікатів: блокуємо повторні натискання під час запису в Room
        if (_isSaving.value) return
        _isSaving.value = true

        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val sanitizedPhotoUri = photoUri?.takeIf { path ->
                    if (path.isBlank()) return@takeIf false
                    if (path.startsWith("content://")) true
                    else {
                        val f = File(path)
                        f.exists() && f.isFile && f.length() > 0
                    }
                }

                if (plantId == null || plantId == 0L) {
                    // Правдива історія: створення картки не є фактом поливу.
                    // lastWateredDate = null; nextCheckDate = сьогодні для перевірки стану ґрунту.
                    val initialCheck = ReminderCalculator.calculateInitialCheckDate(now)
                    val newPlant = PlantEntity(
                        customName = customName,
                        speciesId = speciesId,
                        roomLocation = roomLocation.ifBlank { "Вітальня" },
                        lightLevel = lightLevel,
                        checkIntervalDays = checkIntervalDays,
                        lastWateredDate = null,
                        nextCheckDate = initialCheck,
                        photoUri = sanitizedPhotoUri,
                        speciesName = speciesName,
                        botanicalName = botanicalName,
                        description = description,
                        wateringAdvice = wateringAdvice,
                        soilType = soilType,
                        toxicityInfo = toxicityInfo,
                        aiConfidence = aiConfidence,
                        isAiGenerated = isAiGenerated
                    )
                    repository.insertPlant(newPlant)
                    // Жодних штучних WATER подій не записується!
                } else {
                    val existing = repository.getPlantById(plantId)
                    if (existing != null) {
                        val updated = existing.copy(
                            customName = customName,
                            speciesId = speciesId ?: existing.speciesId,
                            roomLocation = roomLocation.ifBlank { "Вітальня" },
                            lightLevel = lightLevel,
                            checkIntervalDays = checkIntervalDays,
                            photoUri = sanitizedPhotoUri ?: existing.photoUri,
                            speciesName = speciesName ?: existing.speciesName,
                            botanicalName = botanicalName ?: existing.botanicalName,
                            description = description ?: existing.description,
                            wateringAdvice = wateringAdvice ?: existing.wateringAdvice,
                            soilType = soilType ?: existing.soilType,
                            toxicityInfo = toxicityInfo ?: existing.toxicityInfo,
                            aiConfidence = aiConfidence ?: existing.aiConfidence,
                            isAiGenerated = if (isAiGenerated) true else existing.isAiGenerated
                        )
                        repository.updatePlant(updated)
                    }
                }
                // Фото закріплено за новою карткою: очищаємо посилання на тимчасовий файл і чернетку
                pendingPhotoFile = null
                pendingDraft = null
                _addPlantUiState.value = AddPlantUiState.Idle
                onSaved()
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun deletePlant(plant: PlantEntity, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deletePlant(plant)
            onDeleted()
        }
    }

    fun performWatering(plant: PlantEntity) {
        if (plant.id in _processingActionPlantIds.value) return
        _processingActionPlantIds.update { it + plant.id }
        viewModelScope.launch {
            try {
                repository.performWatering(plant)
            } finally {
                _processingActionPlantIds.update { it - plant.id }
            }
        }
    }

    fun snoozeSoilCheck(plant: PlantEntity, days: Int = 2) {
        if (plant.id in _processingActionPlantIds.value) return
        _processingActionPlantIds.update { it + plant.id }
        viewModelScope.launch {
            try {
                repository.snoozePlant(plant, days)
            } finally {
                _processingActionPlantIds.update { it - plant.id }
            }
        }
    }

    /**
     * D6.5 (S16): Replaces a missing or broken plant photo locally without clearing plant fields or history,
     * and without triggering Gemini AI.
     *
     * [temporarySource] is the app's own camera original (with EXIF/GPS); it is deleted in every outcome.
     */
    fun updatePlantPhotoLocally(plantId: Long, uri: Uri, context: Context, temporarySource: File? = null) {
        if (plantId in _processingActionPlantIds.value) {
            temporarySource?.delete()
            return
        }
        _processingActionPlantIds.update { it + plantId }
        viewModelScope.launch {
            try {
                val existing = repository.getPlantById(plantId) ?: return@launch
                val processor = imageProcessorProvider?.invoke(context) ?: ImageProcessor(context)
                val imageResult = processor.processImage(uri, ImageProfile.SpeciesIdentification).getOrNull()
                    ?: return@launch
                val savedFile = imageResult.file
                if (savedFile.exists() && savedFile.isFile && savedFile.length() > 0L) {
                    repository.updatePlant(existing.copy(photoUri = savedFile.absolutePath))
                }
            } finally {
                temporarySource?.delete()
                _processingActionPlantIds.update { it - plantId }
            }
        }
    }

    companion object {
        const val ROOM_ALL = "__ALL__"
    }

    class Factory(
        private val repository: FlowersRepository,
        private val imageProcessorProvider: ((Context) -> ImageProcessor)? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlantsViewModel(repository, imageProcessorProvider) as T
        }
    }
}
