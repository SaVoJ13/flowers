package com.flowers.app.ui.lia

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.flowers.app.data.analytics.LiaAnalytics
import com.flowers.app.data.analytics.LiaAnalyticsEventName
import com.flowers.app.data.analytics.LiaAnalyticsParams
import com.flowers.app.data.image.ChatPhotoAvailability
import com.flowers.app.data.image.ChatPhotoException
import com.flowers.app.data.image.ImageProcessingException
import com.flowers.app.data.image.ImageSource
import com.flowers.app.data.local.RecoveryPlanStore
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.ChatMessageWithAttachments
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.remote.AiErrorMapper
import com.flowers.app.data.remote.PlantChatResult
import com.flowers.app.data.repository.FlowersRepository
import com.flowers.app.domain.ReminderCalculator
import com.flowers.app.domain.lia.LiaEmotion
import com.flowers.app.domain.lia.LiaMoment
import com.flowers.app.domain.lia.LiaPersonaEngine
import com.flowers.app.data.local.LiaTopicMemory
import com.flowers.app.domain.lia.LiaPersonalization
import com.flowers.app.domain.lia.LiaStyleRequest
import com.flowers.app.domain.lia.LiaTopic
import com.flowers.app.domain.lia.LiaTopicKind
import com.flowers.app.domain.lia.LiaTopics
import com.flowers.app.domain.lia.LiaRecoveryPlanProposal
import com.flowers.app.domain.lia.LiaPlanCompletion
import com.flowers.app.domain.lia.LiaReplyGuard
import com.flowers.app.domain.lia.LiaPoisoning
import com.flowers.app.domain.lia.LiaResponseValidator
import com.flowers.app.domain.lia.RecoveryPlan
import com.flowers.app.domain.lia.RecoveryPlanStatus
import com.flowers.app.domain.lia.RecoveryStepStatus
import com.flowers.app.ui.chat.ChatMessageUiItem
import com.flowers.app.ui.chat.PendingChatPhoto
import com.flowers.app.ui.chat.PendingChatPhotoOrigin
import com.flowers.app.ui.components.ConfidenceLevel
import com.flowers.app.ui.components.LiaPresenceState
import com.flowers.app.ui.components.toPresenceState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEmpty
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class LiaConnectionIssue {
    NONE,
    OFFLINE,
    RATE_LIMIT,
    APP_CHECK_OR_API,
    UNAVAILABLE
}

/** Дії під відповіддю. Жодна не записує в журнал догляду: натискання кнопки не доводить, що щось зроблено. */
enum class LiaSuggestedAction {
    REMIND_LATER,
    OPEN_PHOTO_DIAGNOSIS
}

data class LiaReplyInsight(
    val confidence: ConfidenceLevel,
    val suggestedAction: LiaSuggestedAction?,
    val isCaution: Boolean,
    val emotion: LiaEmotion = LiaEmotion.CALM,
    val safetyNotice: String? = null
)

data class LiaPendingMoment(val plantId: Long, val plantCreatedAt: Long, val text: String)

data class LiaPendingCardCorrection(val plantId: Long, val plantCreatedAt: Long, val correction: com.flowers.app.domain.lia.LiaCardCorrection)

data class LiaUiState(
    val plants: List<PlantEntity> = emptyList(),
    val selectedPlant: PlantEntity? = null,
    val messageItems: List<ChatMessageUiItem> = emptyList(),
    val insightsByMessageId: Map<Long, LiaReplyInsight> = emptyMap(),
    val topic: LiaTopic? = null,
    val followOffer: LiaFollowUp? = null,
    val pendingStyle: LiaPendingStyle? = null,
    val styleSaved: LiaStyleRequest? = null,
    val activeRecoveryPlan: RecoveryPlan? = null,
    val pendingPlanChange: LiaPendingPlanChange? = null,
    /** Пропозиція запису в щоденник; нічого не зберігає без «Запам'ятати». */
    val pendingMoment: LiaPendingMoment? = null,
    val savedMomentPlantId: Long? = null,
    /** Щойно записане Лією в досьє; кожен запис можна прибрати. */
    val dossierNotes: List<com.flowers.app.domain.lia.DossierEntry> = emptyList(),
    /** Пропозиція виправити картку; змінює дані лише після «Виправити». */
    val pendingCardCorrection: LiaPendingCardCorrection? = null,
    val momentSaveFailed: Boolean = false,
    val ratedMessageIds: Map<Long, Boolean> = emptyMap(),
    val draftText: String = "",
    val pendingPhoto: PendingChatPhoto? = null,
    val isSending: Boolean = false,
    val isLoading: Boolean = true,
    val connectionIssue: LiaConnectionIssue = LiaConnectionIssue.NONE,
    val errorMessage: String? = null,
    val photoErrorMessage: String? = null,
    val actionFeedbackMessageId: Long? = null,
    val liaState: LiaPresenceState = LiaPresenceState.Idle
) {
    val totalPlantCount: Int get() = plants.size
    val hasPendingPhoto: Boolean get() = pendingPhoto != null
}

object LiaReplyAnalyzer {
    private val LOW_CONFIDENCE_MARKERS = listOf(
        "не впевнен", "складно сказати", "недостатньо даних", "нечітк",
        "not sure", "uncertain", "unclear", "hard to tell", "insufficient",
        "unsicher", "unklar", "schwer zu sagen",
        "no estoy segura", "incierto", "poco claro",
        "не уверен", "сложно сказать", "недостаточно данных"
    )

    private val MEDIUM_CONFIDENCE_MARKERS = listOf(
        "можливо", "ймовірно", "схоже на", "попередньо",
        "maybe", "likely", "probably", "possibly", "might be",
        "vielleicht", "wahrscheinlich", "vermutlich",
        "posiblemente", "probablemente", "parece",
        "возможно", "вероятно", "похоже на"
    )

    private val CAUTION_MARKERS = listOf(
        "токсич", "отруйн", "небезпеч", "фахівц", "спеціаліст",
        "toxic", "poison", "danger", "specialist", "vet", "pediatric",
        "giftig", "toxisch", "fachmann", "tierarzt",
        "tóxic", "venenos", "peligro", "especialista",
        "токсич", "ядовит", "опасн", "специалист"
    )

    /** Збережені емоція й упевненість мають перевагу над здогадом із тексту; старі репліки вгадуються, як раніше. */
    fun fromMessage(message: ChatMessageEntity): LiaReplyInsight {
        val guessed = analyze(message.content)
        val confidence = ConfidenceLevel.entries.firstOrNull { it.name == message.confidence } ?: guessed.confidence
        return guessed.copy(
            confidence = confidence,
            emotion = LiaEmotion.parseOrNull(message.emotion) ?: guessed.emotion,
            isCaution = guessed.isCaution || confidence == ConfidenceLevel.LOW
        )
    }

    fun analyze(replyText: String): LiaReplyInsight {
        val lower = replyText.lowercase()
        val isCaution = CAUTION_MARKERS.any { lower.contains(it) }
        val confidence = when {
            LOW_CONFIDENCE_MARKERS.any { lower.contains(it) } -> ConfidenceLevel.LOW
            MEDIUM_CONFIDENCE_MARKERS.any { lower.contains(it) } -> ConfidenceLevel.MEDIUM
            else -> ConfidenceLevel.HIGH
        }
        val emotion = LiaEmotion.parseOrNull(
            LiaPersonaEngine.parseStructuredOrPlain(replyText).emotion
        ) ?: when {
            isCaution || confidence == ConfidenceLevel.LOW -> LiaEmotion.CONCERNED
            else -> LiaEmotion.CALM
        }
        return LiaReplyInsight(
            confidence = confidence,
            suggestedAction = null,
            isCaution = isCaution || confidence == ConfidenceLevel.LOW,
            emotion = emotion
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LiaViewModel(
    private val repository: FlowersRepository,
    private val savedStateHandle: SavedStateHandle,
    private val language: String = "uk",
    initialPlantId: Long? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val recoveryPlanStore: RecoveryPlanStore? = null,
    private val dossierStore: com.flowers.app.data.local.PlantDossierStore? = null,
    private val topicMemory: LiaTopicMemory? = null
) : ViewModel() {

    private val _selectedPlantId = MutableStateFlow(
        initialPlantId?.takeIf { it > 0L }
            ?: savedStateHandle.get<Long>(KEY_SELECTED_PLANT_ID)?.takeIf { it > 0L }
    )

    private val _uiState = MutableStateFlow(
        LiaUiState(
            draftText = savedStateHandle.get<String>(KEY_DRAFT_TEXT).orEmpty()
        )
    )
    val uiState: StateFlow<LiaUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var activeRequestToken: Long = 0L
    /** Після «Не треба» наступна відповідь для цієї рослини нічого не пропонує. */
    private var declineCooldownPlantId: Long? = null
    private var latestCareEvents: List<CareEventEntity> = emptyList()
    private var hasTrackedOpen = false

    init {
        if (initialPlantId != null && initialPlantId > 0L) {
            savedStateHandle[KEY_SELECTED_PLANT_ID] = initialPlantId
        }
        observePlantsAndMessages()
    }

    private fun observePlantsAndMessages() {
        viewModelScope.launch {
            repository.getAllActivePlants()
                .catch { e ->
                    _uiState.update { it.copy(errorMessage = e.message, isLoading = false) }
                }
                .collect { plants ->
                    val currentId = _selectedPlantId.value
                    val resolved = plants.firstOrNull { it.id == currentId } ?: plants.firstOrNull()
                    if (resolved != null && resolved.id != currentId) {
                        _selectedPlantId.value = resolved.id
                        savedStateHandle[KEY_SELECTED_PLANT_ID] = resolved.id
                    } else if (resolved == null) {
                        _selectedPlantId.value = null
                    }
                    _uiState.update {
                        it.copy(
                            plants = plants,
                            selectedPlant = resolved,
                            isLoading = false
                        )
                    }
                    loadTopic(plants)
                    if (!hasTrackedOpen) {
                        hasTrackedOpen = true
                        LiaAnalytics.track(
                            LiaAnalyticsEventName.LIA_OPENED,
                            LiaAnalyticsParams(
                                plantCountBucket = LiaAnalytics.plantCountBucket(plants.size),
                                appLanguage = language
                            )
                        )
                    }
                }
        }

        if (recoveryPlanStore != null) {
            viewModelScope.launch {
                _selectedPlantId.flatMapLatest { plantId ->
                    if (plantId == null) flowOf(null) else recoveryPlanStore.observeActivePlan(plantId)
                }.collect { plan ->
                    _uiState.update { it.copy(activeRecoveryPlan = plan) }
                }
            }
        }

        viewModelScope.launch {
            _selectedPlantId.flatMapLatest { plantId ->
                if (plantId == null) flowOf(emptyList()) else repository.getEventsForPlant(plantId)
            }.catch { }.collect { events ->
                latestCareEvents = events
            }
        }

        viewModelScope.launch {
            _selectedPlantId.flatMapLatest { plantId ->
                if (plantId == null) {
                    flowOf(emptyList())
                } else {
                    try {
                        repository.recoverStaleSendingMessages(plantId)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                    }
                    repository.getChatMessagesWithAttachments(plantId)
                        .onEmpty {
                            repository.getChatMessages(plantId).collect { plain ->
                                applyMessages(
                                    plain.map { ChatMessageWithAttachments(it, emptyList()) }
                                )
                            }
                        }
                }
            }.catch { e ->
                _uiState.update { it.copy(errorMessage = e.message) }
            }.collect { items ->
                applyMessages(items)
            }
        }
    }

    private suspend fun applyMessages(items: List<ChatMessageWithAttachments>) {
        val currentPlantId = _selectedPlantId.value
        val uiItems = withContext(ioDispatcher) {
            items.map { item ->
                val availability = item.primaryPhoto?.let { attachment ->
                    resolvePhotoAvailability(attachment.filePath, currentPlantId)
                }
                ChatMessageUiItem(item = item, photoAvailability = availability)
            }
        }
        _uiState.update { state ->
            val mergedInsights = uiItems
                .filter { it.message.role == MessageRole.MODEL && it.message.status == MessageStatus.SENT }
                .associate { item ->
                    val existing = state.insightsByMessageId[item.message.id]
                    item.message.id to (existing ?: LiaReplyAnalyzer.fromMessage(item.message))
                }

            val lastModelInsight = uiItems
                .lastOrNull { it.message.role == MessageRole.MODEL && it.message.status == MessageStatus.SENT }
                ?.let { mergedInsights[it.message.id] }

            val computedLiaState = when {
                state.isSending -> LiaPresenceState.Thinking
                state.connectionIssue == LiaConnectionIssue.OFFLINE -> LiaPresenceState.Offline
                state.connectionIssue != LiaConnectionIssue.NONE -> LiaPresenceState.Concerned
                lastModelInsight != null -> lastModelInsight.emotion.toPresenceState()
                else -> LiaPresenceState.Idle
            }
            state.copy(
                messageItems = uiItems,
                insightsByMessageId = mergedInsights,
                liaState = computedLiaState
            )
        }
    }

    private fun resolvePhotoAvailability(rawPath: String, plantId: Long?): ChatPhotoAvailability {
        return try {
            repository.checkChatPhotoAvailability(rawPath, expectedPlantId = plantId)
        } catch (_: UnsupportedOperationException) {
            val file = File(rawPath)
            if (file.exists() && file.isFile && file.canRead() && file.length() > 0L) {
                ChatPhotoAvailability.Available(file, file.canonicalPath, file.length())
            } else {
                ChatPhotoAvailability.Missing(rawPath, "Missing")
            }
        } catch (e: ChatPhotoException.SecurityViolation) {
            ChatPhotoAvailability.InvalidPath(rawPath, e)
        } catch (e: Exception) {
            ChatPhotoAvailability.Missing(rawPath, e.message ?: "Missing")
        }
    }

    fun selectPlant(plantId: Long) {
        if (_uiState.value.isSending) return
        _selectedPlantId.value = plantId
        savedStateHandle[KEY_SELECTED_PLANT_ID] = plantId
        val matched = _uiState.value.plants.firstOrNull { it.id == plantId }
        _uiState.update {
            it.copy(
                selectedPlant = matched,
                pendingPlanChange = null,
                pendingMoment = null,
                pendingStyle = null,
                pendingCardCorrection = null,
                dossierNotes = emptyList(),
                savedMomentPlantId = null,
                followOffer = null,
                connectionIssue = LiaConnectionIssue.NONE,
                errorMessage = null
            )
        }
    }

    fun updateDraftText(text: String) {
        val clipped = text.take(MAX_QUESTION_LENGTH)
        savedStateHandle[KEY_DRAFT_TEXT] = clipped
        _uiState.update { it.copy(draftText = clipped) }
    }

    fun attachPhoto(file: File, origin: PendingChatPhotoOrigin = PendingChatPhotoOrigin.CAMERA) {
        if (_uiState.value.isSending) return
        if (!file.exists() || !file.isFile || !file.canRead() || file.length() <= 0L) {
            _uiState.update { it.copy(photoErrorMessage = "Photo unavailable") }
            return
        }
        val pending = PendingChatPhoto(
            source = ImageSource.FromFile(file),
            origin = origin,
            previewFile = file,
            displayName = file.name
        )
        _uiState.update {
            it.copy(pendingPhoto = pending, photoErrorMessage = null, errorMessage = null)
        }
    }

    fun attachPhoto(uri: Uri, context: Context, origin: PendingChatPhotoOrigin = PendingChatPhotoOrigin.GALLERY) {
        if (_uiState.value.isSending) return
        val appContext = context.applicationContext ?: context
        val source = ImageSource.ContentUri(uri) { target -> appContext.contentResolver.openInputStream(target) }
        val pending = PendingChatPhoto(
            source = source,
            origin = origin,
            previewUri = uri,
            displayName = uri.toString()
        )
        _uiState.update {
            it.copy(pendingPhoto = pending, photoErrorMessage = null, errorMessage = null)
        }
    }

    fun removeAttachedPhoto() {
        _uiState.update { it.copy(pendingPhoto = null, photoErrorMessage = null) }
    }

    fun sendQuickPrompt(prompt: String) {
        updateDraftText(prompt)
        sendMessage()
    }

    fun sendMessage(onMessageSavedLocally: (() -> Unit)? = null) {
        val plant = _uiState.value.selectedPlant ?: return
        val trimmedText = _uiState.value.draftText.trim()
        val pending = _uiState.value.pendingPhoto
        if (trimmedText.isEmpty() && pending == null) return
        if (_uiState.value.isSending) return

        val boundedText = trimmedText.take(MAX_QUESTION_LENGTH)
        val requestToken = ++activeRequestToken
        val planAtRequest = recoveryPlanStore?.activePlanForPlant(plant.id, plant.createdAt)

        _uiState.update {
            it.copy(
                isSending = true,
                errorMessage = null,
                photoErrorMessage = null,
                connectionIssue = LiaConnectionIssue.NONE,
                pendingMoment = null,
                pendingStyle = null,
                pendingCardCorrection = null,
                dossierNotes = emptyList(),
                savedMomentPlantId = null,
                followOffer = null,
                liaState = LiaPresenceState.Thinking
            )
        }

        activeJob = viewModelScope.launch {
            var userMsgId: Long? = null
            try {
                repository.withChatSending(plant.id) {
                    val savedAttachmentPath: String?
                    if (pending != null) {
                        val saved = repository.saveUserMessageWithPhoto(
                            plantId = plant.id,
                            content = boundedText,
                            photoSource = pending.source
                        )
                        val item = saved.getOrThrow()
                        userMsgId = item.message.id
                        savedAttachmentPath = item.primaryPhoto?.filePath
                    } else {
                        val userMessage = ChatMessageEntity(
                            plantId = plant.id,
                            role = MessageRole.USER,
                            content = boundedText,
                            status = MessageStatus.SENDING
                        )
                        val insertedId = repository.insertChatMessage(userMessage)
                        // Не збережено: зупиняємось до очищення чернетки, щоб текст людини лишився в полі.
                        check(insertedId > 0L) { com.flowers.app.data.content.CodeTexts.of(language).saveFailed }
                        userMsgId = insertedId
                        savedAttachmentPath = null
                    }

                    savedStateHandle[KEY_DRAFT_TEXT] = ""
                    _uiState.update { it.copy(draftText = "", pendingPhoto = null) }
                    onMessageSavedLocally?.invoke()

                    val result = if (savedAttachmentPath != null) {
                        repository.withChatPhotoInUse(savedAttachmentPath, expectedPlantId = plant.id) { photoFile ->
                            repository.sendPlantChatMessage(
                                plantId = plant.id,
                                userQuestion = boundedText,
                                language = language,
                                currentMessageId = userMsgId
                            )
                        }
                    } else {
                        repository.sendPlantChatMessage(
                            plantId = plant.id,
                            userQuestion = boundedText,
                            language = language,
                            currentMessageId = userMsgId
                        )
                    }

                    handleChatResult(plant.id, plant.createdAt, userMsgId!!, result, planAtRequest, boundedText)
                }
            } catch (ce: CancellationException) {
                userMsgId?.let { id ->
                    runCatching { repository.updateChatMessageStatus(id, MessageStatus.ERROR, AiErrorMapper.MSG_SERVER) }
                }
                throw ce
            } catch (e: ImageProcessingException) {
                if (requestToken == activeRequestToken) {
                    _uiState.update { it.copy(photoErrorMessage = e.message, liaState = LiaPresenceState.Caution) }
                }
            } catch (e: Exception) {
                userMsgId?.let { id ->
                    val errText = e.message ?: AiErrorMapper.MSG_SERVER
                    runCatching { repository.updateChatMessageStatus(id, MessageStatus.ERROR, errText) }
                }
                if (requestToken == activeRequestToken) {
                    _uiState.update {
                        it.copy(
                            connectionIssue = LiaConnectionIssue.UNAVAILABLE,
                            errorMessage = e.message,
                            liaState = LiaPresenceState.Caution
                        )
                    }
                }
            } finally {
                if (requestToken == activeRequestToken) {
                    _uiState.update { state ->
                        val fallbackLiaState = if (state.liaState == LiaPresenceState.Thinking) {
                            LiaPresenceState.Idle
                        } else {
                            state.liaState
                        }
                        state.copy(isSending = false, liaState = fallbackLiaState)
                    }
                }
            }
        }
    }

    fun retryMessage(messageId: Long) {
        val plant = _uiState.value.selectedPlant ?: return
        if (_uiState.value.isSending) return
        val item = _uiState.value.messageItems.firstOrNull { it.message.id == messageId } ?: return
        if (item.message.role != MessageRole.USER || item.message.status != MessageStatus.ERROR) return

        val requestToken = ++activeRequestToken
        val planAtRequest = recoveryPlanStore?.activePlanForPlant(plant.id, plant.createdAt)
        _uiState.update {
            it.copy(
                isSending = true,
                errorMessage = null,
                connectionIssue = LiaConnectionIssue.NONE,
                pendingMoment = null,
                pendingStyle = null,
                pendingCardCorrection = null,
                dossierNotes = emptyList(),
                savedMomentPlantId = null,
                followOffer = null,
                liaState = LiaPresenceState.Thinking
            )
        }

        activeJob = viewModelScope.launch {
            try {
                repository.withChatSending(plant.id) {
                    val began = repository.beginChatMessageRetry(messageId, plant.id)
                    if (!began) return@withChatSending

                    val photoPath = item.primaryPhoto?.filePath
                    val result = if (photoPath != null) {
                        repository.withChatPhotoInUse(photoPath, expectedPlantId = plant.id) {
                            repository.sendPlantChatMessage(
                                plantId = plant.id,
                                userQuestion = item.message.content,
                                language = language,
                                currentMessageId = messageId
                            )
                        }
                    } else {
                        repository.sendPlantChatMessage(
                            plantId = plant.id,
                            userQuestion = item.message.content,
                            language = language,
                            currentMessageId = messageId
                        )
                    }

                    handleChatResult(plant.id, plant.createdAt, messageId, result, planAtRequest, item.message.content)
                }
            } catch (ce: CancellationException) {
                runCatching { repository.updateChatMessageStatus(messageId, MessageStatus.ERROR, AiErrorMapper.MSG_SERVER) }
                throw ce
            } catch (e: Exception) {
                runCatching {
                    repository.updateChatMessageStatus(messageId, MessageStatus.ERROR, e.message ?: AiErrorMapper.MSG_SERVER)
                }
                if (requestToken == activeRequestToken) {
                    _uiState.update {
                        it.copy(
                            connectionIssue = LiaConnectionIssue.UNAVAILABLE,
                            errorMessage = e.message,
                            liaState = LiaPresenceState.Caution
                        )
                    }
                }
            } finally {
                if (requestToken == activeRequestToken) {
                    _uiState.update { it.copy(isSending = false) }
                }
            }
        }
    }

    private suspend fun handleChatResult(
        plantId: Long,
        plantCreatedAt: Long,
        userMessageId: Long,
        result: PlantChatResult,
        planAtRequest: RecoveryPlan?,
        userMessage: String
    ) {
        when (result) {
            is PlantChatResult.Success -> {
                val plant = _uiState.value.selectedPlant ?: PlantEntity(id = plantId, customName = "")
                val validated = LiaPersonaEngine.processModelOutput(
                    rawModelText = if (result.isSafetySanitized) {
                        LiaResponseValidator.localizedSafeCareFallback(language)
                    } else {
                        result.reply
                    },
                    plant = plant,
                    careEvents = latestCareEvents,
                    languageCode = language
                )
                val structured = validated.response
                val finishOffer = planAtRequest?.takeIf {
                    LiaPlanCompletion.shouldOffer(userMessage, structured)
                }
                val hasHistory = _uiState.value.messageItems.any { it.message.role == MessageRole.MODEL }
                val replyText = buildString {
                    if (structured.headline.isNotBlank()) {
                        append(structured.headline).append("\n")
                    }
                    append(structured.message)
                    if (!structured.followUpQuestion.isNullOrBlank()) {
                        append("\n\n").append(structured.followUpQuestion)
                    }
                }.trim()
                val displayText = LiaPoisoning.guard(
                    reply = finishOffer?.let { LiaPlanCompletion.message(it, language) }
                        ?: LiaReplyGuard.apply(replyText, userMessage, language, hasHistory),
                    question = userMessage,
                    language = language,
                    replaced = validated.isFallback ||
                        structured.message == LiaResponseValidator.localizedSafeCareFallback(language),
                    earlier = _uiState.value.messageItems.map { it.message }
                        .filter { it.role == MessageRole.USER && it.id != userMessageId }.map { it.content }
                )

                val resolvedEmotion = LiaEmotion.parseOrNull(structured.emotion) ?: LiaEmotion.CALM
                val confidenceLevel = when (structured.confidence.uppercase()) {
                    "HIGH" -> ConfidenceLevel.HIGH
                    "LOW" -> ConfidenceLevel.LOW
                    else -> ConfidenceLevel.MEDIUM
                }
                val newMsgId = repository.saveAssistantResponse(
                    userMessageId = userMessageId,
                    modelMessage = ChatMessageEntity(
                        plantId = plantId,
                        role = MessageRole.MODEL,
                        content = displayText,
                        status = MessageStatus.SENT,
                        emotion = resolvedEmotion.name,
                        confidence = confidenceLevel.name
                    )
                )

                LiaAnalytics.track(
                    LiaAnalyticsEventName.LIA_EMOTION_RENDERED,
                    LiaAnalyticsParams(
                        emotion = resolvedEmotion,
                        confidence = confidenceLevel,
                        appLanguage = language
                    )
                )
                if (structured.photoSuggestion?.requested == true) {
                    LiaAnalytics.track(
                        LiaAnalyticsEventName.LIA_PHOTO_SUGGESTION_SHOWN,
                        LiaAnalyticsParams(emotion = resolvedEmotion, appLanguage = language)
                    )
                }
                if (structured.recoveryPlanProposal != null) {
                    LiaAnalytics.track(
                        LiaAnalyticsEventName.LIA_RECOVERY_PLAN_PROPOSED,
                        LiaAnalyticsParams(emotion = resolvedEmotion, appLanguage = language)
                    )
                }

                val analyzed = LiaReplyAnalyzer.analyze(displayText)
                val insight = analyzed.copy(
                    suggestedAction = if (finishOffer == null) suggestedActionFor(structured.primaryAction?.type) else null,
                    confidence = confidenceLevel,
                    emotion = resolvedEmotion,
                    safetyNotice = structured.safetyNotice
                )
                val proposal = structured.recoveryPlanProposal
                val pendingChange = when {
                    finishOffer != null -> LiaPendingPlanChange.Finish(finishOffer)
                    proposal != null && planAtRequest == null && proposal.steps.size >= 3 ->
                        LiaPendingPlanChange.Proposal(plantId, plantCreatedAt, null, proposal)
                    proposal != null && planAtRequest != null && proposal.reason.isNotBlank() &&
                        proposal.steps.size + planAtRequest.steps.count { it.status != RecoveryStepStatus.PENDING } <= 6 ->
                        LiaPendingPlanChange.Proposal(plantId, plantCreatedAt, planAtRequest, proposal)
                    else -> null
                }
                // Одна пропозиція на відповідь: план важливіший; у кризі й після заміни відповіді моменту немає.
                val cardCorrection = structured.cardCorrection?.takeIf {
                    pendingChange == null && !result.isSafetySanitized && structured.safetyNotice.isNullOrBlank()
                }
                val dossierNotes = if (result.isSafetySanitized) emptyList() else runCatching {
                    dossierStore?.apply(plantId, plantCreatedAt, structured.dossier.orEmpty()).orEmpty()
                }.getOrDefault(emptyList())
                // Людина сама описала пошкодження: пропозиція запису не залежить від того, чи згадала її модель.
                val ownDamageWords = userMessage.takeIf { LiaTopics.isDamage(it) }?.let(LiaMoment::acceptProposal)
                val styleRequest = LiaPersonalization.detect(userMessage)?.takeIf { request ->
                    request !in styleDeclined && !result.isSafetySanitized && structured.safetyNotice.isNullOrBlank() &&
                        when (request) {
                            LiaStyleRequest.SHORTER -> !preferences().liaShortAnswers
                            LiaStyleRequest.NO_JOKES -> !preferences().liaNoJokes
                            LiaStyleRequest.STOP_REMINDERS -> topicMemory?.isMuted(plantId, plantCreatedAt) == false
                        }
                }
                val momentText = (structured.memoryProposal?.text ?: ownDamageWords)?.takeIf {
                    pendingChange == null && cardCorrection == null && !result.isSafetySanitized && structured.safetyNotice.isNullOrBlank() &&
                        !LiaMoment.isCrisis(userMessage)
                }?.takeUnless { text ->
                    declineCooldownPlantId == plantId ||
                        latestCareEvents.any {
                            it.eventType == LiaMoment.EVENT_TYPE &&
                                it.timestamp >= System.currentTimeMillis() - LiaMoment.SAVED_REPEAT_WINDOW_MS &&
                                LiaMoment.sameFact(it.notes, text)
                        } ||
                        runCatching { repository.isMomentDeclined(plantId, text) }.getOrDefault(false)
                }
                if (declineCooldownPlantId == plantId) declineCooldownPlantId = null
                _uiState.update { state ->
                    state.copy(
                        dossierNotes = if (state.selectedPlant?.id == plantId) dossierNotes else emptyList(),
                        pendingCardCorrection = cardCorrection?.let { LiaPendingCardCorrection(plantId, plantCreatedAt, it) }
                            ?.takeIf { state.selectedPlant?.id == plantId && state.selectedPlant.createdAt == plantCreatedAt },
                        pendingStyle = styleRequest?.takeIf { pendingChange == null && cardCorrection == null && momentText == null }
                            ?.let { LiaPendingStyle(plantId, plantCreatedAt, it) }
                            ?.takeIf { state.selectedPlant?.id == plantId && state.selectedPlant.createdAt == plantCreatedAt },
                        pendingMoment = momentText?.let { LiaPendingMoment(plantId, plantCreatedAt, it) }
                            ?.takeIf { state.selectedPlant?.id == plantId && state.selectedPlant.createdAt == plantCreatedAt },
                        connectionIssue = LiaConnectionIssue.NONE,
                        errorMessage = null,
                        pendingPlanChange = pendingChange?.takeIf { state.selectedPlant?.id == plantId && state.selectedPlant.createdAt == plantCreatedAt },
                        insightsByMessageId = state.insightsByMessageId + (newMsgId to insight),
                        liaState = resolvedEmotion.toPresenceState()
                    )
                }
            }
            is PlantChatResult.Offline -> {
                repository.updateChatMessageStatus(userMessageId, MessageStatus.ERROR, result.message)
                _uiState.update {
                    it.copy(
                        connectionIssue = LiaConnectionIssue.OFFLINE,
                        errorMessage = result.message,
                        liaState = LiaPresenceState.Offline
                    )
                }
            }
            is PlantChatResult.RateLimited -> {
                repository.updateChatMessageStatus(userMessageId, MessageStatus.ERROR, result.message)
                _uiState.update {
                    it.copy(
                        connectionIssue = LiaConnectionIssue.RATE_LIMIT,
                        errorMessage = result.message,
                        liaState = LiaPresenceState.Caution
                    )
                }
            }
            is PlantChatResult.Timeout -> {
                repository.updateChatMessageStatus(userMessageId, MessageStatus.ERROR, result.message)
                _uiState.update {
                    it.copy(
                        connectionIssue = LiaConnectionIssue.UNAVAILABLE,
                        errorMessage = result.message,
                        liaState = LiaPresenceState.Caution
                    )
                }
            }
            is PlantChatResult.InvalidResponse -> {
                repository.updateChatMessageStatus(userMessageId, MessageStatus.ERROR, result.message)
                _uiState.update {
                    it.copy(
                        connectionIssue = LiaConnectionIssue.UNAVAILABLE,
                        errorMessage = result.message,
                        liaState = LiaPresenceState.Caution
                    )
                }
            }
            is PlantChatResult.ServiceError -> {
                repository.updateChatMessageStatus(userMessageId, MessageStatus.ERROR, result.message)
                val issue = if (result.message == AiErrorMapper.MSG_APP_CHECK) {
                    LiaConnectionIssue.APP_CHECK_OR_API
                } else {
                    LiaConnectionIssue.UNAVAILABLE
                }
                _uiState.update {
                    it.copy(
                        connectionIssue = issue,
                        errorMessage = result.message,
                        liaState = LiaPresenceState.Caution
                    )
                }
            }
        }
    }

    fun executeSuggestedAction(
        messageId: Long,
        action: LiaSuggestedAction,
        onOpenPhotoDiagnosis: (Long) -> Unit,
        onActionLogged: () -> Unit
    ) {
        val plant = _uiState.value.selectedPlant ?: return
        if (action == LiaSuggestedAction.OPEN_PHOTO_DIAGNOSIS) {
            onOpenPhotoDiagnosis(plant.id)
            return
        }
        viewModelScope.launch {
            val current = repository.getPlantById(plant.id) ?: return@launch
            repository.updatePlant(
                current.copy(nextCheckDate = ReminderCalculator.calculateSnoozeDate(REMIND_LATER_DAYS, System.currentTimeMillis()))
            )
            _uiState.update { it.copy(actionFeedbackMessageId = messageId) }
            onActionLogged()
        }
    }

    private fun suggestedActionFor(type: String?): LiaSuggestedAction? = when (type) {
        "REMIND_LATER" -> LiaSuggestedAction.REMIND_LATER
        "OPEN_PHOTO_DIAGNOSIS", "TAKE_PHOTO" -> LiaSuggestedAction.OPEN_PHOTO_DIAGNOSIS
        else -> null
    }

    fun clearHistory() {
        val plant = _uiState.value.selectedPlant ?: return
        if (_uiState.value.isSending) return
        _uiState.update { it.copy(pendingMoment = null, pendingCardCorrection = null, dossierNotes = emptyList(), savedMomentPlantId = null, followOffer = null, pendingStyle = null) }
        viewModelScope.launch {
            repository.clearChatHistory(plant.id)
        }
    }

    fun dismissError() {
        _uiState.update {
            it.copy(errorMessage = null, photoErrorMessage = null, connectionIssue = LiaConnectionIssue.NONE)
        }
    }

    private fun loadTopic(plants: List<PlantEntity>) {
        val memory = topicMemory ?: return
        viewModelScope.launch {
            val topic = runCatching {
                val now = System.currentTimeMillis()
                val events = plants.associate { it.id to repository.getEventsForPlant(it.id).first() }
                val plans = plants.mapNotNull { plant ->
                    recoveryPlanStore?.activePlanForPlant(plant.id, plant.createdAt)?.let { plant.id to it }
                }.toMap()
                memory.choose(
                    LiaTopics.candidates(plants, events, plans, memory::state, now) { memory.isMuted(it.id, it.createdAt) },
                    now
                )
            }.getOrNull()
            _uiState.update { it.copy(topic = topic) }
        }
    }

    fun postponeTopic() {
        topicMemory?.later()
        _uiState.update { it.copy(topic = null) }
    }

    fun closeTopic() {
        val topic = _uiState.value.topic ?: return
        topicMemory?.close(topic.key)
        _uiState.update { it.copy(topic = null) }
    }

    /** Людина відповідає на тему: перемикаємося на цю рослину й більше про це не питаємо. */
    fun answerTopic(draft: String? = null): Boolean {
        val topic = _uiState.value.topic ?: return false
        if (_uiState.value.isSending) return false
        selectPlant(topic.plantId)
        draft?.let { updateDraftText(it) }
        closeTopic()
        return true
    }

    /** «Так, нагадай» під щойно збереженим записом про пошкодження. */
    fun followSavedMoment(): LiaFollowUp? {
        val offer = _uiState.value.followOffer ?: return null
        val memory = topicMemory ?: return null
        memory.follow(offer.key, System.currentTimeMillis() + LiaTopics.FOLLOW_UP_DELAY_MS)
        _uiState.update { it.copy(followOffer = null) }
        return offer
    }

    fun acceptRecoveryPlanProposal() {
        val state = _uiState.value
        val change = state.pendingPlanChange ?: return
        if (state.isSending || state.selectedPlant?.id != change.plantId ||
            state.selectedPlant.createdAt != change.plantCreatedAt
        ) return
        val store = recoveryPlanStore ?: return
        _uiState.update { it.copy(pendingPlanChange = null) }
        viewModelScope.launch {
            val currentPlant = repository.getPlantById(change.plantId)
            if (currentPlant == null || currentPlant.isArchived || currentPlant.createdAt != change.plantCreatedAt) return@launch
            val updated = when (change) {
                is LiaPendingPlanChange.Proposal -> if (change.existingPlan == null) {
                    store.createPlanIfNoneActive(change.plantId, change.proposal, change.plantCreatedAt)
                } else {
                    store.replacePendingSteps(change.existingPlan, change.proposal)
                }
                is LiaPendingPlanChange.Finish -> store.finishPlanEarly(change.plan.id, expected = change.plan)
            } ?: return@launch
            LiaAnalytics.track(
                if (updated.status == RecoveryPlanStatus.COMPLETED) LiaAnalyticsEventName.LIA_RECOVERY_PLAN_COMPLETED
                else LiaAnalyticsEventName.LIA_RECOVERY_PLAN_ACCEPTED,
                LiaAnalyticsParams(planStatus = updated.status, appLanguage = language)
            )
        }
    }

    fun acceptMomentProposal() {
        val moment = _uiState.value.pendingMoment ?: return
        val tokenAtAccept = activeRequestToken
        _uiState.update { it.copy(pendingMoment = null) }
        viewModelScope.launch {
            var savedId: Long? = null
            val saved = try {
                savedId = repository.saveMoment(moment.plantId, moment.text)
                savedId != null
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                false
            }
            _uiState.update { state ->
                when {
                    state.selectedPlant?.id != moment.plantId ||
                        state.selectedPlant.createdAt != moment.plantCreatedAt -> state
                    // Після нового повідомлення стара картка й рядок уже не стосуються відповіді.
                    tokenAtAccept != activeRequestToken -> if (saved) state else state.copy(momentSaveFailed = true)
                    saved -> state.copy(
                        savedMomentPlantId = moment.plantId,
                        followOffer = followOfferFor(state.selectedPlant, savedId, moment.text)
                    )
                    // Картка повертається, щоб можна було спробувати ще раз.
                    else -> state.copy(pendingMoment = state.pendingMoment ?: moment, momentSaveFailed = true)
                }
            }
        }
    }

    private val styleDeclined = mutableSetOf<LiaStyleRequest>()

    private fun preferences() = repository.userPreferences

    fun acceptStyle() {
        val pending = _uiState.value.pendingStyle ?: return
        _uiState.update { it.copy(pendingStyle = null) }
        when (pending.request) {
            LiaStyleRequest.SHORTER -> preferences().liaShortAnswers = true
            LiaStyleRequest.NO_JOKES -> preferences().liaNoJokes = true
            LiaStyleRequest.STOP_REMINDERS -> {
                topicMemory?.mute(pending.plantId, pending.plantCreatedAt)
                _uiState.update { state -> state.copy(topic = state.topic?.takeIf { it.plantId != pending.plantId }) }
            }
        }
        _uiState.update { it.copy(styleSaved = pending.request) }
    }

    fun declineStyle() {
        val pending = _uiState.value.pendingStyle ?: return
        styleDeclined += pending.request
        _uiState.update { it.copy(pendingStyle = null) }
    }

    fun consumeStyleSaved() {
        _uiState.update { it.copy(styleSaved = null) }
    }

    private fun followOfferFor(plant: PlantEntity, momentId: Long?, text: String): LiaFollowUp? {
        if (topicMemory == null || momentId == null || !LiaTopics.isDamage(text)) return null
        return LiaFollowUp(plant.id, momentId, LiaTopics.key(LiaTopicKind.DAMAGE, plant, momentId.toString()))
    }

    fun acceptCardCorrection() {
        val pending = _uiState.value.pendingCardCorrection ?: return
        _uiState.update { it.copy(pendingCardCorrection = null) }
        viewModelScope.launch {
            try {
                val plant = repository.getPlantById(pending.plantId) ?: return@launch
                if (plant.createdAt != pending.plantCreatedAt) return@launch
                val c = pending.correction
                var updated = plant
                c.name?.takeIf { it.isNotBlank() }?.let { updated = updated.copy(customName = it) }
                c.room?.takeIf { it.isNotBlank() }?.let { updated = updated.copy(roomLocation = it) }
                c.species?.takeIf { com.flowers.app.domain.SpeciesCorrection.changed(plant.speciesName.orEmpty(), it) }?.let {
                    // Новий вид: дані попереднього виду більше не діють.
                    updated = updated.copy(
                        speciesName = it, speciesId = null, botanicalName = "", description = "",
                        wateringAdvice = "", soilType = "", toxicityInfo = "UNKNOWN"
                    )
                }
                repository.updatePlant(updated)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            }
        }
    }

    fun removeDossierNote(id: String) {
        _uiState.update { state -> state.copy(dossierNotes = state.dossierNotes.filterNot { it.id == id }) }
        viewModelScope.launch { runCatching { dossierStore?.remove(id) } }
    }

    fun dismissCardCorrection() {
        _uiState.update { it.copy(pendingCardCorrection = null) }
    }

    fun dismissMomentProposal() {
        val moment = _uiState.value.pendingMoment ?: return
        declineCooldownPlantId = moment.plantId
        _uiState.update { it.copy(pendingMoment = null) }
        viewModelScope.launch {
            try {
                repository.rememberDeclinedMoment(moment.plantId, moment.text)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            }
        }
    }

    fun consumeMomentSaveFailed() {
        _uiState.update { it.copy(momentSaveFailed = false) }
    }

    fun dismissRecoveryPlanProposal() {
        _uiState.update { it.copy(pendingPlanChange = null) }
    }

    fun completeRecoveryStep(stepId: String) {
        val plan = _uiState.value.activeRecoveryPlan ?: return
        val store = recoveryPlanStore ?: return
        viewModelScope.launch {
            val updated = store.completeStep(plan.id, stepId)
            LiaAnalytics.track(
                LiaAnalyticsEventName.LIA_RECOVERY_STEP_COMPLETED,
                LiaAnalyticsParams(planStatus = updated?.status, appLanguage = language)
            )
            if (updated?.status == RecoveryPlanStatus.COMPLETED) {
                LiaAnalytics.track(
                    LiaAnalyticsEventName.LIA_RECOVERY_PLAN_COMPLETED,
                    LiaAnalyticsParams(planStatus = RecoveryPlanStatus.COMPLETED, appLanguage = language)
                )
            }
        }
    }

    fun skipRecoveryStep(stepId: String) {
        val plan = _uiState.value.activeRecoveryPlan ?: return
        val store = recoveryPlanStore ?: return
        viewModelScope.launch {
            store.skipStep(plan.id, stepId)
        }
    }

    fun finishRecoveryPlanEarly() {
        val plan = _uiState.value.activeRecoveryPlan ?: return
        val store = recoveryPlanStore ?: return
        viewModelScope.launch {
            store.finishPlanEarly(plan.id)
            LiaAnalytics.track(
                LiaAnalyticsEventName.LIA_RECOVERY_PLAN_COMPLETED,
                LiaAnalyticsParams(planStatus = RecoveryPlanStatus.COMPLETED, appLanguage = language)
            )
        }
    }

    fun markReplyHelpful(messageId: Long, helpful: Boolean) {
        _uiState.update { it.copy(ratedMessageIds = it.ratedMessageIds + (messageId to helpful)) }
        LiaAnalytics.track(
            if (helpful) LiaAnalyticsEventName.LIA_RESPONSE_HELPFUL else LiaAnalyticsEventName.LIA_RESPONSE_NOT_HELPFUL,
            LiaAnalyticsParams(appLanguage = language)
        )
    }

    companion object {
        const val MAX_QUESTION_LENGTH = 500
        private const val REMIND_LATER_DAYS = 2
        private const val KEY_SELECTED_PLANT_ID = "selected_plant_id"
        private const val KEY_DRAFT_TEXT = "lia_draft_text"

        fun provideFactory(
            repository: FlowersRepository,
            language: String,
            initialPlantId: Long? = null,
            recoveryPlanStore: RecoveryPlanStore? = null,
            dossierStore: com.flowers.app.data.local.PlantDossierStore? = null,
            topicMemory: LiaTopicMemory? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val savedStateHandle = extras.createSavedStateHandle()
                return LiaViewModel(
                    repository = repository,
                    savedStateHandle = savedStateHandle,
                    language = language,
                    initialPlantId = initialPlantId,
                    recoveryPlanStore = recoveryPlanStore,
                    dossierStore = dossierStore,
                    topicMemory = topicMemory
                ) as T
            }
        }
    }
}
/** Прохання людини змінити стиль, яке чекає її згоди. */
data class LiaPendingStyle(val plantId: Long, val plantCreatedAt: Long, val request: LiaStyleRequest)

/** Пропозиція нагадати про щойно записане пошкодження. */
data class LiaFollowUp(val plantId: Long, val momentId: Long, val key: String)

sealed interface LiaPendingPlanChange {
    val plantId: Long
    val plantCreatedAt: Long?

    data class Proposal(
        override val plantId: Long,
        override val plantCreatedAt: Long,
        val existingPlan: RecoveryPlan?,
        val proposal: LiaRecoveryPlanProposal
    ) : LiaPendingPlanChange

    data class Finish(val plan: RecoveryPlan) : LiaPendingPlanChange {
        override val plantId: Long get() = plan.plantId
        override val plantCreatedAt: Long? get() = plan.plantCreatedAt
    }
}
