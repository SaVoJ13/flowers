package com.flowers.app.ui.chat

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.flowers.app.data.image.ChatPhotoAvailability
import com.flowers.app.data.image.ChatPhotoException
import com.flowers.app.data.image.ImageProcessingException
import com.flowers.app.data.image.ImageSource
import com.flowers.app.data.local.entity.ChatAttachmentEntity
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.ChatMessageWithAttachments
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.remote.GeminiPlantService
import com.flowers.app.data.remote.PlantChatResult
import com.flowers.app.data.repository.FlowersRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onEmpty
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * Тип джерела тимчасово вибраної фотографії (до її збереження в Room).
 */
enum class PendingChatPhotoOrigin {
    GALLERY,
    CAMERA,
    FILE
}

/**
 * Полегшена модель тимчасово вибраної фотографії (Pending photo), яка ще не збережена в Room
 * і очікує натискання «Надіслати» (TASK-056 / PR №46).
 *
 * Не містить `Bitmap` або повнорозмірних масивів байтів JPEG, щоб не обтяжувати `StateFlow`.
 */
data class PendingChatPhoto(
    val source: ImageSource,
    val origin: PendingChatPhotoOrigin = PendingChatPhotoOrigin.FILE,
    val previewFile: File? = null,
    val previewUri: Uri? = null,
    val displayName: String = source.displayName
)

/**
 * Елемент стрічки чату з інформацією про репліку, її вкладення та фізичну доступність збереженого JPEG
 * (для безпечного відображення плейсхолдера після відновлення бази з Google Auto Backup, де `chat_photos` виключено).
 */
data class ChatMessageUiItem(
    val item: ChatMessageWithAttachments,
    val photoAvailability: ChatPhotoAvailability? = null
) {
    val message: ChatMessageEntity get() = item.message
    val attachments: List<ChatAttachmentEntity> get() = item.attachments
    val primaryPhoto: ChatAttachmentEntity? get() = item.primaryPhoto
    val hasPhoto: Boolean get() = primaryPhoto != null
    val isPhotoAvailable: Boolean get() = photoAvailability is ChatPhotoAvailability.Available
    val isPhotoMissing: Boolean
        get() = photoAvailability is ChatPhotoAvailability.Missing ||
            photoAvailability is ChatPhotoAvailability.InvalidPath
}

/**
 * Стан користувацького інтерфейсу персонального мультимодального ШІ-чату рослини (TASK-056 / Крок 3 та PR №46).
 *
 * Гарантії:
 * - Не зберігає великі `Bitmap` або повнорозмірні байти JPEG у `StateFlow`.
 * - Зберігає сумісність із наявними текстовими сценаріями (`messages: List<ChatMessageEntity>`),
 *   водночас надаючи повні дані вкладень (`messagesWithAttachments`, `messageItems`, `photoAvailabilityByMessageId`)
 *   та стан тимчасово вибраної фотографії (`pendingPhoto`, `selectedPhotoFile`, `selectedPhotoUri`,
 *   `isPreparingPhoto`, `photoErrorMessage`) для майбутнього Compose UI (PR №47).
 */
data class ChatUiState(
    val plant: PlantEntity? = null,
    val messages: List<ChatMessageEntity> = emptyList(),
    val messagesWithAttachments: List<ChatMessageWithAttachments> = emptyList(),
    val messageItems: List<ChatMessageUiItem> = emptyList(),
    val photoAvailabilityByMessageId: Map<Long, ChatPhotoAvailability> = emptyMap(),
    val pendingPhoto: PendingChatPhoto? = null,
    val selectedPhotoFile: File? = null,
    val selectedPhotoUri: Uri? = null,
    val isPreparingPhoto: Boolean = false,
    val isSending: Boolean = false,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val photoErrorMessage: String? = null
) {
    val hasPendingPhoto: Boolean get() = pendingPhoto != null
}

/**
 * ViewModel персонального мультимодального ШІ-чату для конкретної рослини (TASK-056 / PR №46).
 *
 * Відповідає за:
 * - реактивне спостереження за історією повідомлень разом із вкладеннями (`getChatMessagesWithAttachments`)
 *   та даними рослини через Room Flow (із фолбеком на `getChatMessages` для сумісності зі старими тестовими стабами);
 * - легку перевірку фізичної доступності збережених JPEG (`checkChatPhotoAvailability`) без декодування Bitmap при оновленні Flow;
 * - керування тимчасово вибраним фото (`PendingChatPhoto`: `attachPhoto`, `removeAttachedPhoto`) з галереї, камери або файлу
 *   (максимум одне фото на поточне повідомлення, без запуску Gemini чи повторного стиснення під час вибору);
 * - три режими надсилання:
 *   A. «Тільки текст» (без файлових операцій та обробки фото);
 *   B. «Текст + фото» (двофазне збереження `saveUserMessageWithPhoto` -> `sendPlantChatMessage` -> `saveAssistantResponse` / `ERROR`);
 *   C. «Тільки фото» (дозволяє порожній текст у Room, стандартне локалізоване запитання для `uk`/`en`/`de`/`ru`/`es` генерується `PlantChatContextBuilder`);
 * - ідемпотентний повтор (`retryMessage`) для текстових і фото-повідомлень зі статусом `ERROR` без створення дублікатів `USER` чи нових копій JPEG;
 * - захист від повторних натискань (синхронний дебаунс), координацію `withChatSending(plantId)`, серіалізацію `clearJob` і `recoveryJob`
 *   та безпечне відновлення завислих повідомлень `SENDING` після перезапуску процесу.
 */
class ChatViewModel(
    val plantId: Long,
    private val repository: FlowersRepository,
    private val language: String = "uk"
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var clearJob: Job? = null
    private var recoveryJob: Job? = null
    private var activeRequestToken: Long = 0L

    init {
        loadPlantAndMessages()
    }

    private fun loadPlantAndMessages() {
        // 1. Спостереження за даними рослини
        viewModelScope.launch {
            repository.getPlantFlowById(plantId)
                .catch { /* ігноруємо помилки або залишаємо попередній стан */ }
                .collect { plant ->
                    _uiState.update { it.copy(plant = plant, isLoading = false) }
                }
        }

        // 2. Безпечне відновлення завислих реплік SENDING після перезапуску процесу
        recoveryJob = viewModelScope.launch {
            try {
                repository.recoverStaleSendingMessages(plantId)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            }
        }

        // 3. Спостереження за історією повідомлень разом із вкладеннями через Room v5 Flow
        // (із прозорим фолбеком на getChatMessages, якщо використовується простий текстовий тестовий стаб).
        viewModelScope.launch {
            var emittedFromWithAttachments = false
            repository.getChatMessagesWithAttachments(plantId)
                .onEmpty {
                    if (!emittedFromWithAttachments) {
                        repository.getChatMessages(plantId).collect { plainMessages ->
                            applyMessagesWithAttachments(
                                plainMessages.map { msg ->
                                    ChatMessageWithAttachments(message = msg, attachments = emptyList())
                                }
                            )
                        }
                    }
                }
                .catch { e ->
                    _uiState.update { it.copy(errorMessage = e.message, isLoading = false) }
                }
                .collect { items ->
                    emittedFromWithAttachments = true
                    applyMessagesWithAttachments(items)
                }
        }
    }

    /**
     * Оновлює список повідомлень у `ChatUiState`, виконуючи лише легку перевірку метаданих файлу
     * (`checkChatPhotoAvailability`) без читання чи декодування JPEG у `Bitmap`.
     */
    private fun applyMessagesWithAttachments(items: List<ChatMessageWithAttachments>) {
        val availabilityMap = LinkedHashMap<Long, ChatPhotoAvailability>()
        val uiItems = items.map { item ->
            val primary = item.primaryPhoto
            val availability = if (primary != null) {
                resolveAttachmentAvailability(primary)
            } else {
                null
            }
            if (availability != null && item.message.id > 0L) {
                availabilityMap[item.message.id] = availability
            }
            ChatMessageUiItem(
                item = item,
                photoAvailability = availability
            )
        }
        _uiState.update { state ->
            state.copy(
                messages = items.map { it.message },
                messagesWithAttachments = items,
                messageItems = uiItems,
                photoAvailabilityByMessageId = availabilityMap,
                isLoading = false
            )
        }
    }

    /**
     * Перевіряє фізичну наявність раніше збереженого JPEG без декодування зображення.
     * Якщо репозиторій не реалізує `checkChatPhotoAvailability` (наприклад, у базовому стабі),
     * виконує безпечну перевірку існування локального файла.
     */
    private fun resolveAttachmentAvailability(attachment: ChatAttachmentEntity): ChatPhotoAvailability {
        val rawPath = attachment.filePath.trim()
        if (rawPath.isEmpty()) {
            return ChatPhotoAvailability.Missing(
                requestedPath = attachment.filePath,
                reason = "Фото недоступне (шлях до файла порожній)"
            )
        }
        return try {
            repository.checkChatPhotoAvailability(rawPath, expectedPlantId = plantId)
        } catch (_: UnsupportedOperationException) {
            val file = File(rawPath)
            if (file.exists() && file.isFile && file.canRead() && file.length() > 0L) {
                val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                ChatPhotoAvailability.Available(
                    file = file,
                    canonicalPath = canonical,
                    byteSize = file.length()
                )
            } else {
                ChatPhotoAvailability.Missing(
                    requestedPath = rawPath,
                    reason = "Фото недоступне (файл відсутній на пристрої або не входить до резервної копії)"
                )
            }
        } catch (e: ChatPhotoException.SecurityViolation) {
            ChatPhotoAvailability.InvalidPath(rawPath, e)
        } catch (e: Exception) {
            ChatPhotoAvailability.Missing(
                requestedPath = rawPath,
                reason = e.message ?: "Фото недоступне"
            )
        }
    }

    /**
     * Прикріплює локальний файл фотографії (наприклад, із тимчасової сесії камери або файлового джерела)
     * як поточне Pending photo без запуску Gemini і без передчасного копіювання в Room.
     * Дозволено лише одне вибране фото на поточне повідомлення (нове замінює попереднє).
     */
    fun attachPhoto(
        file: File,
        origin: PendingChatPhotoOrigin = PendingChatPhotoOrigin.CAMERA
    ) {
        if (_uiState.value.isSending || _uiState.value.isPreparingPhoto) {
            return
        }
        if (file.path.isBlank() || !file.exists() || !file.isFile || !file.canRead() || file.length() <= 0L) {
            _uiState.update {
                it.copy(
                    photoErrorMessage = "Не вдалося підготувати вибране фото: файл не знайдено або він порожній."
                )
            }
            return
        }
        val pending = PendingChatPhoto(
            source = ImageSource.FromFile(file),
            origin = origin,
            previewFile = file,
            previewUri = null,
            displayName = file.name
        )
        _uiState.update {
            it.copy(
                pendingPhoto = pending,
                selectedPhotoFile = file,
                selectedPhotoUri = null,
                photoErrorMessage = null,
                errorMessage = null
            )
        }
    }

    /**
     * Прикріплює фотографію за Android Content URI (із системного Photo Picker галереї або камери).
     * Перевіряє можливість відкриття потоку даних, але не виконує стиснення чи виклику Gemini до натискання «Надіслати».
     */
    fun attachPhoto(
        uri: Uri,
        context: Context,
        origin: PendingChatPhotoOrigin = PendingChatPhotoOrigin.GALLERY
    ) {
        val appContext = context.applicationContext ?: context
        attachPhoto(
            uri = uri,
            origin = origin,
            streamProvider = { targetUri -> appContext.contentResolver.openInputStream(targetUri) }
        )
    }

    /**
     * Прикріплює фотографію за Android Content URI з явно переданим провайдером потоку.
     */
    fun attachPhoto(
        uri: Uri,
        origin: PendingChatPhotoOrigin = PendingChatPhotoOrigin.GALLERY,
        streamProvider: (Uri) -> java.io.InputStream?
    ) {
        if (_uiState.value.isSending || _uiState.value.isPreparingPhoto) {
            return
        }
        val uriText = runCatching { uri.toString() }.getOrDefault("")
        val source = ImageSource.ContentUri(uri, streamProvider)
        val pending = PendingChatPhoto(
            source = source,
            origin = origin,
            previewFile = null,
            previewUri = uri,
            displayName = uriText.ifBlank { "gallery_photo" }
        )
        _uiState.update {
            it.copy(
                pendingPhoto = pending,
                selectedPhotoFile = null,
                selectedPhotoUri = uri,
                photoErrorMessage = null,
                errorMessage = null
            )
        }
    }

    /**
     * Прикріплює довільне джерело [ImageSource] (File, ContentUri або Stream) як поточне Pending photo.
     * Дозволяє вибрати лише одне фото на поточне повідомлення (повторний виклик замінює попереднє Pending photo).
     */
    fun attachPhoto(
        source: ImageSource,
        origin: PendingChatPhotoOrigin = when (source) {
            is ImageSource.ContentUri -> PendingChatPhotoOrigin.GALLERY
            is ImageSource.FromFile -> PendingChatPhotoOrigin.FILE
            is ImageSource.Stream -> PendingChatPhotoOrigin.FILE
        }
    ) {
        if (_uiState.value.isSending || _uiState.value.isPreparingPhoto) {
            return
        }
        when (source) {
            is ImageSource.FromFile -> attachPhoto(file = source.file, origin = origin)
            is ImageSource.ContentUri -> {
                val pending = PendingChatPhoto(
                    source = source,
                    origin = origin,
                    previewFile = null,
                    previewUri = source.uri,
                    displayName = source.displayName
                )
                _uiState.update {
                    it.copy(
                        pendingPhoto = pending,
                        selectedPhotoFile = null,
                        selectedPhotoUri = source.uri,
                        photoErrorMessage = null,
                        errorMessage = null
                    )
                }
            }
            is ImageSource.Stream -> {
                val pending = PendingChatPhoto(
                    source = source,
                    origin = origin,
                    previewFile = null,
                    previewUri = null,
                    displayName = source.displayName
                )
                _uiState.update {
                    it.copy(
                        pendingPhoto = pending,
                        selectedPhotoFile = null,
                        selectedPhotoUri = null,
                        photoErrorMessage = null,
                        errorMessage = null
                    )
                }
            }
        }
    }

    /**
     * Скасовує та видаляє поточне тимчасово вибране фото (Pending photo) до його надсилання.
     * Не зачіпає вже збережені вкладення в історії Room.
     */
    fun removeAttachedPhoto() {
        if (_uiState.value.isSending || _uiState.value.isPreparingPhoto) {
            return
        }
        _uiState.update {
            it.copy(
                pendingPhoto = null,
                selectedPhotoFile = null,
                selectedPhotoUri = null,
                photoErrorMessage = null
            )
        }
    }

    /**
     * Надсилає репліку користувача до асистента в одному з трьох режимів:
     * - Mode A («Тільки текст»): непорожній текст без вибраного фото;
     * - Mode B («Текст + фото»): непорожній текст + вибране фото (`pendingPhoto`);
     * - Mode C («Тільки фото»): порожній текст + вибране фото (`pendingPhoto`), у Room зберігається `content = ""`,
     *   а локалізоване стандартне запитання підставляється існуючим `PlantChatContextBuilder`.
     */
    fun sendMessage(
        questionText: String = "",
        onMessageSavedLocally: () -> Unit = {}
    ) {
        val trimmed = questionText.trim()
        val currentState = _uiState.value
        val currentPendingPhoto = currentState.pendingPhoto

        // Для режиму без фото порожній текст ігнорується; для режиму з фото порожній текст дозволений (Mode C).
        if (trimmed.isBlank() && currentPendingPhoto == null) {
            return
        }

        if (trimmed.length > MAX_QUESTION_LENGTH) {
            _uiState.update {
                it.copy(errorMessage = "Запитання занадто довге (максимум $MAX_QUESTION_LENGTH символів).")
            }
            return
        }

        if (currentState.plant == null) {
            _uiState.update {
                it.copy(errorMessage = "Дані про рослину ще завантажуються або рослину видалено.")
            }
            return
        }

        // Синхронне блокування повторного натискання в тому самому кадрі
        if (currentState.isSending || currentState.isPreparingPhoto) {
            return
        }
        _uiState.update {
            it.copy(
                isSending = true,
                isPreparingPhoto = currentPendingPhoto != null,
                errorMessage = null,
                photoErrorMessage = null
            )
        }

        val pendingClearJob = clearJob
        val pendingRecoveryJob = recoveryJob
        val token = ++activeRequestToken
        activeJob = viewModelScope.launch {
            var createdMessageId = -1L
            try {
                // Серіалізація: очікуємо завершення активного очищення та початкового відновлення
                pendingClearJob?.join()
                pendingRecoveryJob?.join()

                if (_uiState.value.plant == null) {
                    _uiState.update {
                        it.copy(
                            isPreparingPhoto = false,
                            errorMessage = "Дані про рослину ще завантажуються або рослину видалено."
                        )
                    }
                    return@launch
                }

                repository.withChatSending(plantId) {
                    if (currentPendingPhoto == null) {
                        // Режим A: Тільки текст — зберігаємо існуючу поведінку без обробки фотографій
                        val userMessage = ChatMessageEntity(
                            plantId = plantId,
                            role = MessageRole.USER,
                            content = trimmed,
                            status = MessageStatus.SENDING,
                            errorMessage = null,
                            timestamp = System.currentTimeMillis()
                        )
                        createdMessageId = repository.insertChatMessage(userMessage)
                        if (createdMessageId <= 0L) {
                            if (activeRequestToken == token) {
                                _uiState.update {
                                    it.copy(errorMessage = com.flowers.app.data.content.CodeTexts.of(language).saveFailed)
                                }
                            }
                            return@withChatSending
                        }
                        withContext(Dispatchers.Main) {
                            onMessageSavedLocally()
                        }
                    } else {
                        // Режим B (Текст + фото) або Режим C (Тільки фото, trimmed == "")
                        val saveResult = repository.saveUserMessageWithPhoto(
                            plantId = plantId,
                            content = trimmed,
                            photoSource = currentPendingPhoto.source,
                            timestamp = System.currentTimeMillis()
                        )
                        if (saveResult.isFailure) {
                            val err = saveResult.exceptionOrNull()
                            val friendlyError = mapPhotoSaveError(err)
                            // Якщо збереження JPEG або транзакція Room не вдалися:
                            // - часткова історія не створена (відкат у репозиторії);
                            // - Pending photo залишається вибраним для повторної спроби або заміни;
                            // - показуємо контрольовану помилку.
                            if (activeRequestToken == token) {
                                _uiState.update {
                                    it.copy(
                                        isPreparingPhoto = false,
                                        errorMessage = friendlyError,
                                        photoErrorMessage = friendlyError
                                    )
                                }
                            }
                            return@withChatSending
                        }

                        val savedBundle = saveResult.getOrNull()
                        val validMsgId = savedBundle?.message?.id ?: -1L
                        val validAttachment = savedBundle?.primaryPhoto
                        if (validMsgId <= 0L || validAttachment == null || validAttachment.filePath.isBlank()) {
                            val invalidBundleMsg = "Не вдалося зберегти повідомлення з фотографією в базі даних."
                            if (validMsgId > 0L) {
                                runCatching {
                                    repository.updateChatMessageStatus(
                                        validMsgId,
                                        MessageStatus.ERROR,
                                        invalidBundleMsg
                                    )
                                }
                            }
                            if (activeRequestToken == token) {
                                _uiState.update {
                                    it.copy(
                                        isPreparingPhoto = false,
                                        errorMessage = invalidBundleMsg,
                                        photoErrorMessage = invalidBundleMsg
                                    )
                                }
                            }
                            return@withChatSending
                        }

                        createdMessageId = validMsgId
                        // Після успішного збереження USER-повідомлення та вкладення очищуємо Pending photo,
                        // оскільки його вже замінило постійне вкладення в Room та filesDir/chat_photos.
                        if (activeRequestToken == token) {
                            _uiState.update {
                                it.copy(
                                    pendingPhoto = null,
                                    selectedPhotoFile = null,
                                    selectedPhotoUri = null,
                                    isPreparingPhoto = false,
                                    photoErrorMessage = null
                                )
                            }
                        }
                        withContext(Dispatchers.Main) {
                            onMessageSavedLocally()
                        }
                    }

                    // Виклик FlowersRepository.sendPlantChatMessage та обробка результату Gemini
                    try {
                        executeChatRequest(createdMessageId, trimmed)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        if (createdMessageId > 0L) {
                            try {
                                repository.updateChatMessageStatus(
                                    createdMessageId,
                                    MessageStatus.ERROR,
                                    e.message ?: "Помилка збереження або обробки повідомлення"
                                )
                            } catch (innerCe: CancellationException) {
                                throw innerCe
                            } catch (_: Exception) {
                            }
                        }
                        throw e
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeRequestToken == token) {
                    _uiState.update {
                        it.copy(
                            isPreparingPhoto = false,
                            errorMessage = e.message ?: "Помилка відправки повідомлення"
                        )
                    }
                }
            } finally {
                if (activeRequestToken == token) {
                    _uiState.update {
                        it.copy(
                            isSending = false,
                            isPreparingPhoto = false
                        )
                    }
                }
            }
        }
    }

    /**
     * Повторює відправку невдалого повідомлення користувача (статус ERROR).
     *
     * Гарантії:
     * 1. Перевіряє належність повідомлення поточній рослині (`plantId`), роль `USER` та статус `ERROR`.
     * 2. Викликає `beginChatMessageRetry(messageId, plantId)`.
     * 3. Перевіряє наявність вкладення в репозиторії (`getChatAttachmentForMessage`).
     * 4. Якщо репліка мала фото, перевіряє фізичну доступність збереженого JPEG (`checkChatPhotoAvailability`)
     *    і використовує його без повторного копіювання; якщо файл відсутній — повертає контрольовану помилку
     *    та переводить повідомлення назад у `ERROR` без виклику Gemini.
     * 5. Не створює новий запис `USER` і не змінює інші повідомлення.
     */
    fun retryMessage(messageId: Long) {
        if (_uiState.value.plant == null) {
            _uiState.update {
                it.copy(errorMessage = "Дані про рослину ще завантажуються або рослину видалено.")
            }
            return
        }

        // Синхронне блокування повторного натискання
        if (_uiState.value.isSending || _uiState.value.isPreparingPhoto) {
            return
        }
        _uiState.update { it.copy(isSending = true, errorMessage = null) }

        val pendingClearJob = clearJob
        val pendingRecoveryJob = recoveryJob
        val token = ++activeRequestToken
        activeJob = viewModelScope.launch {
            try {
                // Серіалізація: очікуємо завершення активного очищення та початкового відновлення
                pendingClearJob?.join()
                pendingRecoveryJob?.join()

                // 1-2. Перевіряємо, що повідомлення існує, належить поточній рослині, має роль USER і статус ERROR
                val message = repository.getChatMessageById(messageId)
                if (message == null ||
                    message.plantId != plantId ||
                    message.role != MessageRole.USER ||
                    message.status != MessageStatus.ERROR
                ) {
                    return@launch
                }

                repository.withChatSending(plantId) {
                    // 3. Атомарна зміна статусу ERROR -> SENDING у БД
                    val retryStarted = repository.beginChatMessageRetry(messageId, plantId)
                    if (!retryStarted) {
                        return@withChatSending
                    }

                    try {
                        // 4-6. Перевіряємо існуюче вкладення повідомлення (якщо воно було збережене для цієї репліки)
                        val attachment = repository.getChatAttachmentForMessage(messageId)
                            ?: _uiState.value.messagesWithAttachments
                                .firstOrNull { it.message.id == messageId }
                                ?.primaryPhoto

                        if (attachment != null) {
                            when (val availability = resolveAttachmentAvailability(attachment)) {
                                is ChatPhotoAvailability.Missing -> {
                                    val missingMsg = GeminiPlantService.MSG_CHAT_PHOTO_MISSING
                                    repository.updateChatMessageStatus(
                                        messageId,
                                        MessageStatus.ERROR,
                                        missingMsg
                                    )
                                    if (activeRequestToken == token) {
                                        _uiState.update {
                                            it.copy(
                                                errorMessage = missingMsg,
                                                photoErrorMessage = missingMsg
                                            )
                                        }
                                    }
                                    return@withChatSending
                                }
                                is ChatPhotoAvailability.InvalidPath -> {
                                    val invalidPathMsg = "Некоректний або небезпечний шлях до фотографії чату."
                                    repository.updateChatMessageStatus(
                                        messageId,
                                        MessageStatus.ERROR,
                                        invalidPathMsg
                                    )
                                    if (activeRequestToken == token) {
                                        _uiState.update {
                                            it.copy(
                                                errorMessage = invalidPathMsg,
                                                photoErrorMessage = invalidPathMsg
                                            )
                                        }
                                    }
                                    return@withChatSending
                                }
                                is ChatPhotoAvailability.Available -> {
                                    // Постійний JPEG фізично доступний — використовуємо його повторно без копіювання
                                }
                            }
                        }

                        executeChatRequest(messageId, message.content)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        try {
                            repository.updateChatMessageStatus(
                                messageId,
                                MessageStatus.ERROR,
                                e.message ?: "Помилка повтору повідомлення"
                            )
                        } catch (innerCe: CancellationException) {
                            throw innerCe
                        } catch (_: Exception) {
                        }
                        throw e
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeRequestToken == token) {
                    _uiState.update { it.copy(errorMessage = e.message ?: "Помилка повтору повідомлення") }
                }
            } finally {
                if (activeRequestToken == token) {
                    _uiState.update { it.copy(isSending = false, isPreparingPhoto = false) }
                }
            }
        }
    }

    private suspend fun executeChatRequest(userMessageId: Long, questionText: String) {
        val result = repository.sendPlantChatMessage(
            plantId = plantId,
            userQuestion = questionText,
            language = language,
            currentMessageId = userMessageId
        )

        when (result) {
            is PlantChatResult.Success -> {
                val reply = result.reply.trim()
                if (reply.isNotEmpty()) {
                    val modelMessage = ChatMessageEntity(
                        plantId = plantId,
                        role = MessageRole.MODEL,
                        content = reply,
                        status = MessageStatus.SENT,
                        errorMessage = null,
                        timestamp = System.currentTimeMillis()
                    )
                    // Атомарна транзакція Room: USER -> SENT + вставка MODEL
                    repository.saveAssistantResponse(userMessageId, modelMessage)
                } else {
                    val emptyMsg = "Отримано порожню відповідь від ШІ-сервісу."
                    repository.updateChatMessageStatus(
                        userMessageId,
                        MessageStatus.ERROR,
                        emptyMsg
                    )
                    _uiState.update { it.copy(errorMessage = emptyMsg) }
                }
            }
            is PlantChatResult.Offline -> {
                repository.updateChatMessageStatus(userMessageId, MessageStatus.ERROR, result.message)
                _uiState.update { it.copy(errorMessage = result.message) }
            }
            is PlantChatResult.RateLimited -> {
                repository.updateChatMessageStatus(userMessageId, MessageStatus.ERROR, result.message)
                _uiState.update { it.copy(errorMessage = result.message) }
            }
            is PlantChatResult.Timeout -> {
                repository.updateChatMessageStatus(userMessageId, MessageStatus.ERROR, result.message)
                _uiState.update { it.copy(errorMessage = result.message) }
            }
            is PlantChatResult.InvalidResponse -> {
                repository.updateChatMessageStatus(userMessageId, MessageStatus.ERROR, result.message)
                _uiState.update { it.copy(errorMessage = result.message) }
            }
            is PlantChatResult.ServiceError -> {
                repository.updateChatMessageStatus(userMessageId, MessageStatus.ERROR, result.message)
                _uiState.update { it.copy(errorMessage = result.message) }
            }
        }
    }

    private fun mapPhotoSaveError(error: Throwable?): String {
        return when (error) {
            is ChatPhotoException.InvalidImage,
            is ImageProcessingException.InvalidImage,
            is ImageProcessingException.UnsupportedFormat ->
                error.message ?: GeminiPlantService.MSG_CHAT_PHOTO_CORRUPT
            is ChatPhotoException.OutOfMemory,
            is ImageProcessingException.OutOfMemory ->
                error.message ?: GeminiPlantService.MSG_CHAT_PHOTO_OOM
            is ChatPhotoException.PhotoMissing ->
                error.message ?: GeminiPlantService.MSG_CHAT_PHOTO_MISSING
            is ChatPhotoException.PlantNotFound ->
                error.message ?: "Дані про рослину ще завантажуються або рослину видалено."
            is ChatPhotoException.SecurityViolation ->
                error.message ?: "Некоректний або небезпечний шлях до фотографії чату."
            is ChatPhotoException.DatabaseFailure ->
                error.message ?: "Не вдалося зберегти повідомлення з фото в базі даних."
            else ->
                error?.message ?: "Не вдалося обробити або зберегти фотографію."
        }
    }

    /**
     * Очищає історію чату та вибране Pending photo для поточної рослини.
     * Скасовує активні запити та гарантує, що жодне повідомлення не буде створене після очищення.
     */
    fun clearChat() {
        val previousJob = activeJob
        val previousClearJob = clearJob
        previousJob?.cancel()
        activeJob = null
        ++activeRequestToken
        _uiState.update {
            it.copy(
                isSending = false,
                isPreparingPhoto = false,
                pendingPhoto = null,
                selectedPhotoFile = null,
                selectedPhotoUri = null,
                photoErrorMessage = null
            )
        }
        clearJob = viewModelScope.launch {
            try {
                previousJob?.join()
                previousClearJob?.join()
                repository.clearChatHistory(plantId)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Помилка очищення історії чату") }
            }
        }
    }

    /**
     * Скидає поточне повідомлення про помилку в UI.
     */
    fun clearError() {
        _uiState.update { it.copy(errorMessage = null, photoErrorMessage = null) }
    }

    companion object {
        const val MAX_QUESTION_LENGTH = 500

        fun provideFactory(
            plantId: Long,
            repository: FlowersRepository,
            language: String = "uk"
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ChatViewModel(plantId, repository, language) as T
            }
        }
    }
}
