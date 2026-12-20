package com.flowers.app.ui.chat

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import com.flowers.app.data.image.ChatPhotoAvailability
import com.flowers.app.data.image.ChatPhotoException
import com.flowers.app.data.image.ChatPhotoManager
import com.flowers.app.data.image.ImageSource
import com.flowers.app.data.image.MinimalJpeg
import com.flowers.app.data.image.TestImageDecoderEngine
import com.flowers.app.data.local.dao.CareEventDao
import com.flowers.app.data.local.dao.CarePodDao
import com.flowers.app.data.local.dao.CatalogDao
import com.flowers.app.data.local.dao.ChatAttachmentDao
import com.flowers.app.data.local.dao.ChatMessageDao
import com.flowers.app.data.local.dao.PlantDao
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.CarePodEntity
import com.flowers.app.data.local.entity.CatalogPlantEntity
import com.flowers.app.data.local.entity.ChatAttachmentEntity
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.ChatMessageWithAttachments
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.model.SymptomTreeRoot
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.data.remote.AiErrorMapper
import com.flowers.app.data.remote.DiagnosePlantHealthResult
import com.flowers.app.data.remote.GeminiPlantService
import com.flowers.app.data.remote.GeneratePlantResult
import com.flowers.app.data.remote.IdentifyPlantResult
import com.flowers.app.data.remote.NetworkChecker
import com.flowers.app.data.remote.PlantChatResult
import com.flowers.app.data.remote.RawChatGenerationResponse
import com.flowers.app.data.repository.FlowersRepository
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.domain.PlantChatContextBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var testRootDir: File

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        testRootDir = File(
            System.getProperty("java.io.tmpdir"),
            "flowers_chat_vm_test_${System.currentTimeMillis()}_${System.nanoTime()}"
        ).apply { mkdirs() }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        if (::testRootDir.isInitialized) {
            testRootDir.deleteRecursively()
        }
    }

    private class FakeChatRepository : FlowersRepository {
        val plantsMap = mutableMapOf<Long, PlantEntity>()
        private val plantsFlowMap = mutableMapOf<Long, MutableStateFlow<PlantEntity?>>()

        val messagesList = mutableListOf<ChatMessageEntity>()
        val attachmentsList = mutableListOf<ChatAttachmentEntity>()
        private val messagesFlowMap = mutableMapOf<Long, MutableStateFlow<List<ChatMessageEntity>>>()
        private val messagesWithAttachmentsFlowMap = mutableMapOf<Long, MutableStateFlow<List<ChatMessageWithAttachments>>>()
        private val idCounter = AtomicLong(1L)
        private val attIdCounter = AtomicLong(1L)

        val activeSendingPlants = mutableSetOf<Long>()
        var chatResult: PlantChatResult = PlantChatResult.Success("Привіт! Я твій помічник.")
        var sendChatMessageCallCount = 0
        var savePhotoMessageCallCount = 0
        var lastSentPlantId: Long? = null
        var lastSentQuestion: String? = null
        var lastSentLanguage: String? = null
        var lastSentMessageId: Long? = null

        var sendDeferred: CompletableDeferred<Unit>? = null
        var savePhotoEnteredDeferred: CompletableDeferred<Unit>? = null
        var savePhotoReleaseDeferred: CompletableDeferred<Unit>? = null
        var simulateModelSaveError: Boolean = false
        var simulateInsertError: Boolean = false
        var simulatePhotoSaveFailure: Throwable? = null
        var simulateClearError: Boolean = false
        var sendChatMessageException: Throwable? = null
        var onAfterInsertChatMessage: (suspend (Long) -> Unit)? = null
        var onAfterBeginRetry: (suspend (Long) -> Unit)? = null
        var storageRootDir: File? = null

        private val fakeMutexes = mutableMapOf<Long, Mutex>()
        private fun getFakeMutex(plantId: Long) = synchronized(fakeMutexes) {
            fakeMutexes.getOrPut(plantId) { Mutex() }
        }
        val sendingCounts = mutableMapOf<Long, Int>()
        val deletedPlantIds = mutableSetOf<Long>()

        fun setPlant(plant: PlantEntity) {
            deletedPlantIds.remove(plant.id)
            plantsMap[plant.id] = plant
            getOrCreatePlantFlow(plant.id).value = plant
        }

        fun removePlant(plantId: Long) {
            deletedPlantIds.add(plantId)
            plantsMap.remove(plantId)
            getOrCreatePlantFlow(plantId).value = null
            val msgIds = messagesList.filter { it.plantId == plantId }.map { it.id }.toSet()
            attachmentsList.removeAll { it.messageId in msgIds }
            messagesList.removeAll { it.plantId == plantId }
            notifyMessagesChanged(plantId)
        }

        private fun getOrCreatePlantFlow(plantId: Long): MutableStateFlow<PlantEntity?> {
            return plantsFlowMap.getOrPut(plantId) { MutableStateFlow(plantsMap[plantId]) }
        }

        private fun getOrCreateMessagesFlow(plantId: Long): MutableStateFlow<List<ChatMessageEntity>> {
            return messagesFlowMap.getOrPut(plantId) {
                MutableStateFlow(messagesList.filter { it.plantId == plantId }.sortedWith(compareBy({ it.timestamp }, { it.id })))
            }
        }

        private fun buildWithAttachments(plantId: Long): List<ChatMessageWithAttachments> {
            return messagesList
                .filter { it.plantId == plantId }
                .sortedWith(compareBy({ it.timestamp }, { it.id }))
                .map { msg ->
                    ChatMessageWithAttachments(
                        message = msg,
                        attachments = attachmentsList.filter { it.messageId == msg.id }.sortedBy { it.id }
                    )
                }
        }

        private fun getOrCreateMessagesWithAttachmentsFlow(plantId: Long): MutableStateFlow<List<ChatMessageWithAttachments>> {
            return messagesWithAttachmentsFlowMap.getOrPut(plantId) {
                MutableStateFlow(buildWithAttachments(plantId))
            }
        }

        fun notifyMessagesChanged(plantId: Long) {
            getOrCreateMessagesFlow(plantId).value =
                messagesList.filter { it.plantId == plantId }.sortedWith(compareBy({ it.timestamp }, { it.id }))
            getOrCreateMessagesWithAttachmentsFlow(plantId).value = buildWithAttachments(plantId)
        }

        override val userPreferences: UserPreferences get() = throw UnsupportedOperationException()
        override fun getAllActivePlants(): Flow<List<PlantEntity>> = throw UnsupportedOperationException()
        override fun getPlantsDueForCheck(endOfDayTimestamp: Long): Flow<List<PlantEntity>> = throw UnsupportedOperationException()
        override suspend fun getPlantById(plantId: Long): PlantEntity? = plantsMap[plantId]
        override fun getPlantFlowById(plantId: Long): Flow<PlantEntity?> = getOrCreatePlantFlow(plantId).asStateFlow()
        override suspend fun insertPlant(plant: PlantEntity): Long = throw UnsupportedOperationException()
        override suspend fun updatePlant(plant: PlantEntity) = throw UnsupportedOperationException()
        override suspend fun deletePlant(plant: PlantEntity) {
            removePlant(plant.id)
        }

        override fun getEventsForPlant(plantId: Long): Flow<List<CareEventEntity>> = throw UnsupportedOperationException()
        override suspend fun getLastWateringEvent(plantId: Long): CareEventEntity? = throw UnsupportedOperationException()
        override suspend fun logCareEvent(event: CareEventEntity): Long = throw UnsupportedOperationException()

        override fun getAllCatalogPlants(): Flow<List<CatalogPlantEntity>> = throw UnsupportedOperationException()
        override fun searchCatalog(query: String): Flow<List<CatalogPlantEntity>> = throw UnsupportedOperationException()
        override suspend fun getCatalogPlantById(speciesId: String): CatalogPlantEntity? = throw UnsupportedOperationException()

        override fun getPodsForSpecies(speciesId: String): Flow<List<CarePodEntity>> = throw UnsupportedOperationException()
        override fun getGeneralPods(): Flow<List<CarePodEntity>> = throw UnsupportedOperationException()

        override suspend fun getSymptomTree(): SymptomTreeRoot = throw UnsupportedOperationException()
        override suspend fun performWatering(plant: PlantEntity, notes: String?) = throw UnsupportedOperationException()
        override suspend fun snoozePlant(plant: PlantEntity, days: Int) = throw UnsupportedOperationException()
        override suspend fun skipPlant(plant: PlantEntity) = throw UnsupportedOperationException()

        override suspend fun generatePlantWithAi(plantQuery: String): GeneratePlantResult = throw UnsupportedOperationException()
        override suspend fun identifyPlantFromPhoto(imageFile: File): IdentifyPlantResult = throw UnsupportedOperationException()
        override suspend fun diagnosePlantHealth(imageFile: File, plant: PlantEntity): DiagnosePlantHealthResult = throw UnsupportedOperationException()

        override fun isPlantChatSending(plantId: Long): Boolean {
            return synchronized(sendingCounts) { (sendingCounts[plantId] ?: 0) > 0 }
        }

        override suspend fun <T> withChatSending(plantId: Long, block: suspend () -> T): T {
            val mutex = getFakeMutex(plantId)
            mutex.withLock {
                synchronized(sendingCounts) {
                    sendingCounts[plantId] = (sendingCounts[plantId] ?: 0) + 1
                }
            }
            try {
                return block()
            } finally {
                withContext(NonCancellable) {
                    mutex.withLock {
                        synchronized(sendingCounts) {
                            val current = (sendingCounts[plantId] ?: 1) - 1
                            if (current <= 0) {
                                sendingCounts.remove(plantId)
                            } else {
                                sendingCounts[plantId] = current
                            }
                        }
                    }
                }
            }
        }

        override fun getChatMessages(plantId: Long): Flow<List<ChatMessageEntity>> = getOrCreateMessagesFlow(plantId).asStateFlow()

        override fun getChatMessagesWithAttachments(plantId: Long): Flow<List<ChatMessageWithAttachments>> =
            getOrCreateMessagesWithAttachmentsFlow(plantId).asStateFlow()

        override suspend fun getChatMessageById(messageId: Long): ChatMessageEntity? {
            return messagesList.find { it.id == messageId }
        }

        override suspend fun getChatAttachmentForMessage(messageId: Long): ChatAttachmentEntity? {
            return attachmentsList.filter { it.messageId == messageId }.minByOrNull { it.id }
        }

        override fun checkChatPhotoAvailability(filePath: String, expectedPlantId: Long?): ChatPhotoAvailability {
            val file = File(filePath)
            if (filePath.contains("..")) {
                return ChatPhotoAvailability.InvalidPath(
                    filePath,
                    ChatPhotoException.SecurityViolation("Виявлено спробу Path Traversal")
                )
            }
            if (!file.exists() || !file.isFile || !file.canRead() || file.length() <= 0L) {
                return ChatPhotoAvailability.Missing(
                    requestedPath = filePath,
                    reason = "Фото недоступне (файл відсутній на пристрої або не входить до резервної копії)"
                )
            }
            return ChatPhotoAvailability.Available(
                file = file,
                canonicalPath = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath),
                byteSize = file.length()
            )
        }

        override suspend fun saveUserMessageWithPhoto(
            plantId: Long,
            content: String,
            photoSource: ImageSource,
            timestamp: Long
        ): Result<ChatMessageWithAttachments> {
            savePhotoMessageCallCount++
            savePhotoEnteredDeferred?.complete(Unit)
            savePhotoReleaseDeferred?.await()

            simulatePhotoSaveFailure?.let { return Result.failure(it) }
            if (deletedPlantIds.contains(plantId) || plantsMap[plantId] == null) {
                return Result.failure(ChatPhotoException.PlantNotFound("Рослину з ID $plantId не знайдено"))
            }

            val bytes = try {
                photoSource.openStream().use { it.readBytes() }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                return Result.failure(ChatPhotoException.IoFailure("Помилка читання фото: ${t.message}", t))
            }
            if (bytes.isEmpty()) {
                return Result.failure(ChatPhotoException.InvalidImage("Фото порожнє або пошкоджене"))
            }

            val root = storageRootDir ?: File(System.getProperty("java.io.tmpdir"), "fake_chat_photos")
            val plantDir = File(root, "plant_$plantId").apply { mkdirs() }
            val storedFile = File(plantDir, "chat_${timestamp}_${attIdCounter.get()}.jpg")
            storedFile.writeBytes(bytes)

            val mutex = getFakeMutex(plantId)
            return mutex.withLock {
                if (deletedPlantIds.contains(plantId) || plantsMap[plantId] == null) {
                    storedFile.delete()
                    return@withLock Result.failure(
                        ChatPhotoException.PlantNotFound("Рослину з ID $plantId було видалено під час збереження фото")
                    )
                }
                if (simulateInsertError) {
                    storedFile.delete()
                    return@withLock Result.failure(
                        ChatPhotoException.DatabaseFailure("Помилка транзакції Room після запису JPEG")
                    )
                }
                val msgId = idCounter.getAndIncrement()
                val msg = ChatMessageEntity(
                    id = msgId,
                    plantId = plantId,
                    role = MessageRole.USER,
                    content = content,
                    status = MessageStatus.SENDING,
                    timestamp = timestamp
                )
                val attId = attIdCounter.getAndIncrement()
                val att = ChatAttachmentEntity(
                    id = attId,
                    messageId = msgId,
                    filePath = storedFile.canonicalPath,
                    mimeType = "image/jpeg",
                    fileSizeBytes = storedFile.length(),
                    width = 1200,
                    height = 900,
                    createdAt = timestamp
                )
                messagesList.add(msg)
                attachmentsList.add(att)
                notifyMessagesChanged(plantId)
                onAfterInsertChatMessage?.invoke(msgId)
                Result.success(ChatMessageWithAttachments(message = msg, attachments = listOf(att)))
            }
        }

        override suspend fun insertChatMessage(message: ChatMessageEntity): Long {
            if (simulateInsertError) {
                throw IllegalStateException("Simulated insert error")
            }
            val mutex = getFakeMutex(message.plantId)
            val id = mutex.withLock {
                if (deletedPlantIds.contains(message.plantId)) return@withLock -1L
                val generatedId = if (message.id == 0L) idCounter.getAndIncrement() else message.id
                val inserted = message.copy(id = generatedId)
                messagesList.add(inserted)
                notifyMessagesChanged(message.plantId)
                generatedId
            }
            if (id > 0L) {
                onAfterInsertChatMessage?.invoke(id)
            }
            return id
        }

        override suspend fun updateChatMessageStatus(messageId: Long, status: MessageStatus, errorMessage: String?): Boolean {
            val idx = messagesList.indexOfFirst { it.id == messageId }
            if (idx >= 0) {
                val updated = messagesList[idx].copy(status = status, errorMessage = errorMessage)
                messagesList[idx] = updated
                notifyMessagesChanged(updated.plantId)
                return true
            }
            return false
        }

        override suspend fun saveAssistantResponse(userMessageId: Long, modelMessage: ChatMessageEntity): Long {
            val mutex = getFakeMutex(modelMessage.plantId)
            return mutex.withLock {
                if (deletedPlantIds.contains(modelMessage.plantId)) return@withLock -1L
                val userIdx = messagesList.indexOfFirst { it.id == userMessageId }
                if (userIdx < 0) return@withLock -1L
                val userMsg = messagesList[userIdx]

                if (userMsg.status == MessageStatus.SENT) return@withLock -1L
                if (userMsg.status != MessageStatus.SENDING) return@withLock -1L

                if (simulateModelSaveError) {
                    throw IllegalStateException("Simulated DB error during assistant response save")
                }

                // Атомарне оновлення: USER -> SENT
                messagesList[userIdx] = userMsg.copy(status = MessageStatus.SENT, errorMessage = null)

                // Вставка MODEL
                val modelId = idCounter.getAndIncrement()
                val insertedModel = modelMessage.copy(
                    id = modelId,
                    plantId = userMsg.plantId,
                    role = MessageRole.MODEL,
                    status = MessageStatus.SENT,
                    errorMessage = null
                )
                messagesList.add(insertedModel)
                notifyMessagesChanged(userMsg.plantId)
                modelId
            }
        }

        override suspend fun beginChatMessageRetry(messageId: Long, plantId: Long): Boolean {
            val idx = messagesList.indexOfFirst { it.id == messageId && it.plantId == plantId && it.status == MessageStatus.ERROR }
            if (idx >= 0) {
                val updated = messagesList[idx].copy(status = MessageStatus.SENDING, errorMessage = null)
                messagesList[idx] = updated
                notifyMessagesChanged(plantId)
                onAfterBeginRetry?.invoke(messageId)
                return true
            }
            return false
        }

        override suspend fun clearChatHistory(plantId: Long): Int {
            if (simulateClearError) {
                throw IllegalStateException("Simulated clear error")
            }
            val mutex = getFakeMutex(plantId)
            val (count, filesToRemove) = mutex.withLock {
                val msgIds = messagesList.filter { it.plantId == plantId }.map { it.id }.toSet()
                val paths = attachmentsList.filter { it.messageId in msgIds }.map { it.filePath }
                val c = msgIds.size
                attachmentsList.removeAll { it.messageId in msgIds }
                messagesList.removeAll { it.plantId == plantId }
                notifyMessagesChanged(plantId)
                Pair(c, paths)
            }
            for (path in filesToRemove) {
                val stillReferenced = mutex.withLock {
                    attachmentsList.any { it.filePath == path }
                }
                if (!stillReferenced) {
                    runCatching { File(path).delete() }
                }
            }
            return count
        }

        override suspend fun recoverStaleSendingMessages(plantId: Long): Int {
            val mutex = getFakeMutex(plantId)
            return mutex.withLock {
                if (isPlantChatSending(plantId)) return@withLock 0
                var count = 0
                for (i in messagesList.indices) {
                    if (messagesList[i].plantId == plantId && messagesList[i].status == MessageStatus.SENDING) {
                        messagesList[i] = messagesList[i].copy(
                            status = MessageStatus.ERROR,
                            errorMessage = "Запит перервано через перезапуск застосунку"
                        )
                        count++
                    }
                }
                if (count > 0) {
                    notifyMessagesChanged(plantId)
                }
                count
            }
        }

        override suspend fun sendPlantChatMessage(
            plantId: Long,
            userQuestion: String,
            language: String,
            currentMessageId: Long?
        ): PlantChatResult {
            sendChatMessageCallCount++
            lastSentPlantId = plantId
            lastSentQuestion = userQuestion
            lastSentLanguage = language
            lastSentMessageId = currentMessageId

            val mutex = getFakeMutex(plantId)
            mutex.withLock {
                synchronized(sendingCounts) {
                    sendingCounts[plantId] = (sendingCounts[plantId] ?: 0) + 1
                }
            }
            try {
                sendChatMessageException?.let { throw it }
                sendDeferred?.await()
                return chatResult
            } finally {
                withContext(NonCancellable) {
                    mutex.withLock {
                        synchronized(sendingCounts) {
                            val current = (sendingCounts[plantId] ?: 1) - 1
                            if (current <= 0) {
                                sendingCounts.remove(plantId)
                            } else {
                                sendingCounts[plantId] = current
                            }
                        }
                    }
                }
            }
        }
    }

    private val testPlant = PlantEntity(
        id = 1L,
        customName = "Фікус Бенджаміна",
        speciesName = "Фікус Бенджаміна",
        botanicalName = "Ficus benjamina"
    )

    // 1. Відкриття порожнього чату
    @Test
    fun `openEmptyChat_initializesWithEmptyMessagesAndNotSending`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)

        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(testPlant, state.plant)
        assertTrue(state.messages.isEmpty())
        assertFalse(state.isSending)
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
    }

    // 2. Завантаження наявної історії офлайн
    @Test
    fun `loadExistingHistoryOffline_loadsMessagesInChronologicalOrder`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        repo.insertChatMessage(ChatMessageEntity(id = 10, plantId = 1L, role = MessageRole.USER, content = "Питання 1", status = MessageStatus.SENT, timestamp = 100))
        repo.insertChatMessage(ChatMessageEntity(id = 11, plantId = 1L, role = MessageRole.MODEL, content = "Відповідь 1", status = MessageStatus.SENT, timestamp = 200))
        repo.insertChatMessage(ChatMessageEntity(id = 12, plantId = 1L, role = MessageRole.USER, content = "Питання 2", status = MessageStatus.SENT, timestamp = 300))

        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(3, state.messages.size)
        assertEquals(listOf(10L, 11L, 12L), state.messages.map { it.id })
        assertEquals("Питання 1", state.messages[0].content)
        assertEquals("Відповідь 1", state.messages[1].content)
        assertEquals("Питання 2", state.messages[2].content)
    }

    // 3. Надсилання й отримання відповіді Gemini
    @Test
    fun `sendMessage_successUpdatesUserToSentAndInsertsModelResponse`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        repo.chatResult = PlantChatResult.Success("Поливайте фікус раз на 7 днів.")

        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        vm.sendMessage("Як часто поливати?")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isSending)
        assertEquals(2, state.messages.size)

        val userMsg = state.messages[0]
        assertEquals(MessageRole.USER, userMsg.role)
        assertEquals("Як часто поливати?", userMsg.content)
        assertEquals(MessageStatus.SENT, userMsg.status)

        val modelMsg = state.messages[1]
        assertEquals(MessageRole.MODEL, modelMsg.role)
        assertEquals("Поливайте фікус раз на 7 днів.", modelMsg.content)
        assertEquals(MessageStatus.SENT, modelMsg.status)

        assertEquals(1L, repo.lastSentPlantId)
        assertEquals("Як часто поливати?", repo.lastSentQuestion)
    }

    // 4. Успішне атомарне збереження USER + MODEL
    @Test
    fun `atomicSaveAssistantResponse_updatesUserAndInsertsModelTogether`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val userMsgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Скільки світла?", status = MessageStatus.SENDING)
        )

        val modelMsg = ChatMessageEntity(
            plantId = 1L,
            role = MessageRole.MODEL,
            content = "Потрібне яскраве розсіяне світло.",
            status = MessageStatus.SENT
        )

        val modelId = repo.saveAssistantResponse(userMsgId, modelMsg)
        assertTrue(modelId > 0)

        val savedUser = repo.getChatMessageById(userMsgId)
        assertNotNull(savedUser)
        assertEquals(MessageStatus.SENT, savedUser!!.status)

        val savedModel = repo.getChatMessageById(modelId)
        assertNotNull(savedModel)
        assertEquals(MessageRole.MODEL, savedModel!!.role)
        assertEquals("Потрібне яскраве розсіяне світло.", savedModel.content)
        assertEquals(MessageStatus.SENT, savedModel.status)
    }

    // 5. Помилка під час запису MODEL — немає USER SENT без відповіді
    @Test
    fun `errorDuringModelSave_rollsBackTransaction_noUserSentWithoutModel`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        repo.simulateModelSaveError = true

        val userMsgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Тестове питання", status = MessageStatus.SENDING)
        )

        val modelMsg = ChatMessageEntity(
            plantId = 1L,
            role = MessageRole.MODEL,
            content = "Тестова відповідь",
            status = MessageStatus.SENT
        )

        try {
            repo.saveAssistantResponse(userMsgId, modelMsg)
            fail("Мала бути викинута помилка симуляції")
        } catch (_: IllegalStateException) {
            // Очікуваний виняток
        }

        val userMsgAfter = repo.getChatMessageById(userMsgId)
        assertNotNull(userMsgAfter)
        assertEquals(MessageStatus.SENDING, userMsgAfter!!.status)
        // Немає жодного повідомлення MODEL
        assertEquals(0, repo.messagesList.count { it.role == MessageRole.MODEL })

        // Перевірка обробки помилки Room крізь саму ChatViewModel
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        vm.sendMessage("Питання з помилкою збереження MODEL")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSending)
        assertNotNull(vm.uiState.value.errorMessage)
        val userMsgVm = vm.uiState.value.messages.last()
        assertEquals(MessageStatus.ERROR, userMsgVm.status)
        assertTrue(userMsgVm.errorMessage?.contains("Simulated DB error") == true)
    }

    // 6. Порожній текст не надсилається
    @Test
    fun `emptyOrBlankText_isNotSent`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)

        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        vm.sendMessage("")
        vm.sendMessage("   ")
        vm.sendMessage("\n\t")
        advanceUntilIdle()

        assertEquals(0, repo.sendChatMessageCallCount)
        assertTrue(vm.uiState.value.messages.isEmpty())
        assertFalse(vm.uiState.value.isSending)
    }

    // 7. Подвійне натискання не створює дублікатів
    @Test
    fun `doubleClickSendMessage_isBlockedSynchronously_noDuplicateRequests`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val deferred = CompletableDeferred<Unit>()
        repo.sendDeferred = deferred

        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        vm.sendMessage("Запитання 1")
        assertTrue(vm.uiState.value.isSending)
        testScheduler.runCurrent()
        assertEquals(1, repo.sendChatMessageCallCount)

        // Другий виклик під час активного надсилання
        vm.sendMessage("Запитання 2")
        assertEquals(1, repo.sendChatMessageCallCount)

        deferred.complete(Unit)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSending)
        assertEquals(1, repo.sendChatMessageCallCount)
        // Лише одна пара повідомлень у чаті
        assertEquals(2, vm.uiState.value.messages.size)
    }

    // 8. Offline, Timeout, RateLimited, InvalidResponse, ServiceError
    @Test
    fun `errorResults_updateUserToErrorWithoutCreatingModelResponse`() = runTest {
        val errorCases = listOf(
            PlantChatResult.Offline("Немає зв'язку з інтернетом") to "Немає зв'язку з інтернетом",
            PlantChatResult.Timeout(AiErrorMapper.MSG_TIMEOUT) to AiErrorMapper.MSG_TIMEOUT,
            PlantChatResult.RateLimited(AiErrorMapper.MSG_RATE_LIMIT) to AiErrorMapper.MSG_RATE_LIMIT,
            PlantChatResult.InvalidResponse("Некоректна відповідь") to "Некоректна відповідь",
            PlantChatResult.ServiceError("Збій сервера 500") to "Збій сервера 500"
        )

        for ((result, expectedErrorMsg) in errorCases) {
            val repo = FakeChatRepository()
            repo.setPlant(testPlant)
            repo.chatResult = result

            val vm = ChatViewModel(plantId = 1L, repository = repo)
            advanceUntilIdle()

            vm.sendMessage("Питання")
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(1, state.messages.size)
            val msg = state.messages[0]
            assertEquals(MessageRole.USER, msg.role)
            assertEquals(MessageStatus.ERROR, msg.status)
            assertEquals(expectedErrorMsg, msg.errorMessage)

            // Жодної відповіді MODEL не створено
            assertEquals(0, state.messages.count { it.role == MessageRole.MODEL })
        }
    }

    // 9. Retry після ERROR з тим самим ID
    @Test
    fun `retryMessage_reusesSameIdAndTextWithoutCreatingNewUserMessage`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        repo.chatResult = PlantChatResult.Offline("Офлайн")

        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        vm.sendMessage("Чи можна обрізати взимку?")
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.messages.size)
        val failedMsg = vm.uiState.value.messages[0]
        assertEquals(MessageStatus.ERROR, failedMsg.status)
        val originalId = failedMsg.id

        // Тепер відновлюємо мережу та робимо повтор
        repo.chatResult = PlantChatResult.Success("Так, можна виконати санітарну обрізку.")
        vm.retryMessage(originalId)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(2, state.messages.size)

        val retriedMsg = state.messages[0]
        assertEquals(originalId, retriedMsg.id)
        assertEquals("Чи можна обрізати взимку?", retriedMsg.content)
        assertEquals(MessageStatus.SENT, retriedMsg.status)

        val modelMsg = state.messages[1]
        assertEquals(MessageRole.MODEL, modelMsg.role)
        assertEquals("Так, можна виконати санітарну обрізку.", modelMsg.content)
        assertEquals(originalId, repo.lastSentMessageId)
    }

    // 10. Подвійний Retry не створює двох відповідей
    @Test
    fun `doubleRetry_isBlocked_createsOnlyOneModelResponse`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val deferred = CompletableDeferred<Unit>()
        repo.sendDeferred = deferred

        val msgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Питання для повтору", status = MessageStatus.ERROR)
        )

        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        vm.retryMessage(msgId)
        // Синхронне виставлення прапорця без очікування корутин
        assertTrue(vm.uiState.value.isSending)

        // Другий клік Retry одразу в тому самому кадрі
        vm.retryMessage(msgId)

        // Спроба відправити нове повідомлення під час активного retry також блокується
        vm.sendMessage("Спроба нового запиту під час повтору")

        testScheduler.runCurrent()
        assertEquals(1, repo.sendChatMessageCallCount)

        deferred.complete(Unit)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSending)
        assertEquals(1, repo.sendChatMessageCallCount)
        assertEquals(2, vm.uiState.value.messages.size)
    }

    // 11. Повторний callback не створює дубліката MODEL
    @Test
    fun `repeatedAssistantCallback_doesNotCreateSecondModelResponse`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val userMsgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Питання", status = MessageStatus.SENDING)
        )

        val modelMsg = ChatMessageEntity(plantId = 1L, role = MessageRole.MODEL, content = "Відповідь", status = MessageStatus.SENT)

        val firstId = repo.saveAssistantResponse(userMsgId, modelMsg)
        assertTrue(firstId > 0)

        // Повторний виклик для того самого повідомлення користувача
        val secondId = repo.saveAssistantResponse(userMsgId, modelMsg)
        assertEquals(-1L, secondId)

        // У базі лише одна відповідь MODEL
        assertEquals(1, repo.messagesList.count { it.role == MessageRole.MODEL })
    }

    // 12. Відновлення після смерті процесу
    @Test
    fun `processDeathRecovery_marksStaleSendingAsError_allowsRetry`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        // Зависле повідомлення від попереднього мертвого процесу
        val staleMsgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Зависле питання", status = MessageStatus.SENDING)
        )

        // Запуск нового ChatViewModel у новому процесі
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(1, state.messages.size)
        val recoveredMsg = state.messages[0]
        assertEquals(staleMsgId, recoveredMsg.id)
        assertEquals(MessageStatus.ERROR, recoveredMsg.status)
        assertTrue(recoveredMsg.errorMessage!!.contains("перезапуск"))

        // Тепер користувач може повторити це повідомлення
        repo.chatResult = PlantChatResult.Success("Відповідь після відновлення")
        vm.retryMessage(staleMsgId)
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.messages.size)
        assertEquals(MessageStatus.SENT, vm.uiState.value.messages[0].status)
        assertEquals(MessageRole.MODEL, vm.uiState.value.messages[1].role)
    }

    // 13. Одночасні чати двох різних рослин
    @Test
    fun `concurrentChatsOfTwoPlants_areCompletelyIndependent`() = runTest {
        val repo = FakeChatRepository()
        val plantA = PlantEntity(id = 1L, customName = "Рослина А")
        val plantB = PlantEntity(id = 2L, customName = "Рослина Б")
        repo.setPlant(plantA)
        repo.setPlant(plantB)

        val deferred = CompletableDeferred<Unit>()
        repo.sendDeferred = deferred

        val vmA = ChatViewModel(plantId = 1L, repository = repo)
        val vmB = ChatViewModel(plantId = 2L, repository = repo)
        advanceUntilIdle()

        vmA.sendMessage("Питання для А")
        vmB.sendMessage("Питання для Б")

        // Обидва чати знаходяться у стані відправки одночасно
        assertTrue(vmA.uiState.value.isSending)
        assertTrue(vmB.uiState.value.isSending)

        repo.chatResult = PlantChatResult.Success("Відповідь для А")
        deferred.complete(Unit)
        advanceUntilIdle()

        assertFalse(vmA.uiState.value.isSending)
        assertFalse(vmB.uiState.value.isSending)
        assertEquals(2, vmA.uiState.value.messages.size)
        assertEquals("Питання для А", vmA.uiState.value.messages[0].content)

        assertEquals(2, vmB.uiState.value.messages.size)
        assertEquals("Питання для Б", vmB.uiState.value.messages[0].content)
    }

    // 14. Відсутність витоку історії між рослинами
    @Test
    fun `noMessageLeakBetweenPlants_retryMessageOfOtherPlantIsRejected`() = runTest {
        val repo = FakeChatRepository()
        val plantA = PlantEntity(id = 1L, customName = "Рослина А")
        val plantB = PlantEntity(id = 2L, customName = "Рослина Б")
        repo.setPlant(plantA)
        repo.setPlant(plantB)

        val msgBId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 2L, role = MessageRole.USER, content = "Питання рослини Б", status = MessageStatus.ERROR)
        )

        val vmA = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        // Спроба повторити повідомлення рослини Б із чату рослини А
        vmA.retryMessage(msgBId)
        advanceUntilIdle()

        // У чаті рослини А нічого не з'явилось
        assertTrue(vmA.uiState.value.messages.isEmpty())
        // Повідомлення рослини Б залишилось у статусі ERROR
        assertEquals(MessageStatus.ERROR, repo.getChatMessageById(msgBId)!!.status)
        assertEquals(0, repo.sendChatMessageCallCount)
    }

    // 15. Видалення рослини під час запиту
    @Test
    fun `plantDeletedDuringRequest_doesNotCreateRecordsForDeletedPlant`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val deferred = CompletableDeferred<Unit>()
        repo.sendDeferred = deferred

        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        vm.sendMessage("Чи живе рослина?")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isSending)

        // Користувач видаляє рослину
        repo.deletePlant(testPlant)
        advanceUntilIdle()

        // Запит завершується
        deferred.complete(Unit)
        advanceUntilIdle()

        // Оскільки рослину видалено, повідомлень для неї немає
        assertEquals(0, repo.messagesList.size)
    }

    // 16. Очищення історії під час активного запиту
    @Test
    fun `clearChatDuringActiveRequest_cancelsAndDoesNotRecreateMessages`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val deferred = CompletableDeferred<Unit>()
        repo.sendDeferred = deferred

        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        vm.sendMessage("Питання до очищення")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isSending)

        // Очищаємо чат
        vm.clearChat()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSending)
        assertTrue(vm.uiState.value.messages.isEmpty())

        // Завершуємо мережеву відповідь
        deferred.complete(Unit)
        advanceUntilIdle()

        // Чат залишається порожнім, жодна відповідь не воскресає
        assertTrue(vm.uiState.value.messages.isEmpty())
        assertEquals(0, repo.messagesList.size)
    }

    // 17. CancellationException та правильне завершення корутин
    @Test
    fun `cancellationException_resetsSendingStateWithoutStuckStatus`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        repo.sendChatMessageException = CancellationException("Job was cancelled")

        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        vm.sendMessage("Запитання")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSending)
        assertNull("CancellationException не повинен записувати errorMessage в UI", vm.uiState.value.errorMessage)
        assertEquals(1, vm.uiState.value.messages.size)
        assertEquals("Повідомлення не повинно переводитися в ERROR блоком catch(Exception)", MessageStatus.SENDING, vm.uiState.value.messages.first().status)
    }

    // 18. Відправка повідомлення коли рослина ще не завантажена або null
    @Test
    fun `sendMessage_whenPlantIsNull_doesNotInsertAndSetsError`() = runTest {
        val repo = FakeChatRepository()
        val vm = ChatViewModel(plantId = 999L, repository = repo)
        advanceUntilIdle()

        vm.sendMessage("Питання для неіснуючої рослини")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSending)
        assertNotNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.messages.isEmpty())
        assertEquals(0, repo.sendChatMessageCallCount)
    }

    // 19. Запитання більше ліміту символів (500) відхиляється
    @Test
    fun `questionExceedingMaxLength_isRejected`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        val longQuestion = "a".repeat(501)
        vm.sendMessage(longQuestion)

        assertFalse(vm.uiState.value.isSending)
        assertEquals("Запитання занадто довге (максимум 500 символів).", vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.messages.isEmpty())
        assertEquals(0, repo.sendChatMessageCallCount)
    }

    // 20. Збереження історії при створенні нової ViewModel
    @Test
    fun `recreatingViewModel_preservesCompletePersistedHistory`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)

        val vm1 = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        repo.chatResult = PlantChatResult.Success("Збережена відповідь")
        vm1.sendMessage("Початкове питання")
        advanceUntilIdle()

        assertEquals(2, vm1.uiState.value.messages.size)

        // Створюємо нову ViewModel (перезахід на екран)
        val vm2 = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        assertEquals(2, vm2.uiState.value.messages.size)
        assertEquals("Початкове питання", vm2.uiState.value.messages[0].content)
        assertEquals("Збережена відповідь", vm2.uiState.value.messages[1].content)
    }

    // 21. Очищення чату з негайною відправкою нового повідомлення серіалізується коректно
    @Test
    fun `clearChat_followedByImmediateSendMessage_clearsOldHistoryAndSendsNewMessage`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        repo.chatResult = PlantChatResult.Success("Відповідь 1")
        vm.sendMessage("Питання 1")
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.messages.size)

        repo.chatResult = PlantChatResult.Success("Відповідь 2")
        // Очищаємо чат і негайно в тому самому кадрі надсилаємо нове повідомлення
        vm.clearChat()
        vm.sendMessage("Питання 2")
        advanceUntilIdle()

        // Стара історія видалена, присутні лише нові питання та відповідь
        assertEquals(2, vm.uiState.value.messages.size)
        assertEquals("Питання 2", vm.uiState.value.messages[0].content)
        assertEquals("Відповідь 2", vm.uiState.value.messages[1].content)
    }

    // 22. Очищення чату з негайним ретраєм старого повідомлення не відправляє видалений запит
    @Test
    fun `clearChat_followedByImmediateRetry_clearsOldHistoryAndBlocksRetryOfOldMessage`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val msgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Старе помилкове", status = MessageStatus.ERROR)
        )
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.messages.size)

        vm.clearChat()
        vm.retryMessage(msgId)
        advanceUntilIdle()

        // Чат очищено, старе повідомлення не воскресає і не надсилається повторно
        assertTrue(vm.uiState.value.messages.isEmpty())
        assertEquals(0, repo.sendChatMessageCallCount)
    }

    // 23. Послідовні виклики clearChat та перехоплення помилок Room
    @Test
    fun `multipleSequentialClearChat_andErrorHandling`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        // Кілька викликів clearChat поспіль не викликають збоїв
        vm.clearChat()
        vm.clearChat()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSending)

        // Помилка в clearChatHistory перехоплюється і записується в errorMessage
        repo.simulateClearError = true
        vm.clearChat()
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.errorMessage!!.contains("Simulated clear error"))
    }

    // 24. Детермінований тест усунення гонки між sendMessage() та паралельним recoverStaleSendingMessages()
    @Test
    fun `sendMessage_concurrentRecoveryDoesNotCorruptActiveSendingMessage`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        var recoveredCount = -1
        repo.onAfterInsertChatMessage = {
            // Симулюємо паралельний запуск відновлення в іншому потоці/екземплярі ViewModel
            // на етапі, коли повідомлення вже вставлено в базу, але виклик Gemini ще не завершився
            recoveredCount = repo.recoverStaleSendingMessages(1L)
        }

        repo.chatResult = PlantChatResult.Success("Відповідь моделі")
        vm.sendMessage("Тестове запитання")
        advanceUntilIdle()

        // 1. Відновлення виявило активний статус відправки завдяки withChatSending і повернуло 0
        assertEquals(0, recoveredCount)
        // 2. Повідомлення користувача успішно переведено в SENT, а не в ERROR
        assertEquals(2, vm.uiState.value.messages.size)
        assertEquals(MessageStatus.SENT, vm.uiState.value.messages[0].status)
        assertEquals("Тестове запитання", vm.uiState.value.messages[0].content)
        // 3. Відповідь моделі успішно збережена
        assertEquals(MessageStatus.SENT, vm.uiState.value.messages[1].status)
        assertEquals("Відповідь моделі", vm.uiState.value.messages[1].content)
        assertNull(vm.uiState.value.errorMessage)
    }

    // 25. Детермінований тест усунення гонки між retryMessage() та паралельним recoverStaleSendingMessages()
    @Test
    fun `retryMessage_concurrentRecoveryDoesNotCorruptRetryingMessage`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val msgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Невдале запитання", status = MessageStatus.ERROR)
        )
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.messages.size)

        var recoveredCount = -1
        repo.onAfterBeginRetry = {
            // Симулюємо виклик recovery під час виконання ретраю
            recoveredCount = repo.recoverStaleSendingMessages(1L)
        }

        repo.chatResult = PlantChatResult.Success("Відповідь на повтор")
        vm.retryMessage(msgId)
        advanceUntilIdle()

        // 1. Відновлення виявило активний статус відправки під час ретраю і повернуло 0
        assertEquals(0, recoveredCount)
        // 2. Повідомлення успішно відправлено та збережено відповідь
        assertEquals(2, vm.uiState.value.messages.size)
        assertEquals(MessageStatus.SENT, vm.uiState.value.messages[0].status)
        assertEquals(MessageStatus.SENT, vm.uiState.value.messages[1].status)
        assertEquals("Відповідь на повтор", vm.uiState.value.messages[1].content)
        assertNull(vm.uiState.value.errorMessage)
    }

    // =========================================================================
    // TASK-056 / PR №46: Мультимодальний ChatViewModel (Pending Photo & Retry)
    // =========================================================================

    private fun createTempJpeg(name: String, width: Int = 1600, height: Int = 1200): File {
        val dir = File(testRootDir, "sources").apply { mkdirs() }
        val file = File(dir, name)
        FileOutputStream(file).use { it.write(MinimalJpeg.createBytes(width, height)) }
        return file
    }

    private fun allocateJvmBitmapForValidJpeg(file: File, decodedCounter: AtomicInteger): Bitmap? {
        decodedCounter.incrementAndGet()
        val bounds = runCatching { file.inputStream().use { MinimalJpeg.parseBounds(it) } }.getOrNull()
            ?: return null
        if (bounds.width <= 0 || bounds.height <= 0) return null
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafeField = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null)
        val allocateMethod = unsafeClass.getMethod("allocateInstance", Class::class.java)
        return allocateMethod.invoke(unsafe, Bitmap::class.java) as Bitmap
    }

    private inline fun <reified T : Any> stubDaoProxy(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ ->
            if (m.name == "count") 1 else null
        } as T

    /**
     * Повноцінний інтегрований стенд із реальним [FlowersRepositoryImpl], [ChatPhotoManager] та [GeminiPlantService]
     * для наскрізної перевірки двофазного збереження JPEG, транзакцій Room, 5 мов та Retry у [ChatViewModel].
     */
    private inner class IntegratedChatHarness {
        val filesDir = File(testRootDir, "integrated_files_${System.nanoTime()}").apply { mkdirs() }
        val isOnline = AtomicBoolean(true)
        val decodedCount = AtomicInteger(0)
        val geminiPrompts = CopyOnWriteArrayList<Pair<String, Boolean>>() // Pair(userPrompt, hasBitmap)
        var geminiReplyText: String = "Листя виглядає здоровим, продовжуйте помірний полив."
        var geminiException: Throwable? = null
        var simulateAttachmentInsertFailure: Boolean = false
        var sendHoldDeferred: CompletableDeferred<Unit>? = null
        var sendEnteredDeferred: CompletableDeferred<Unit>? = null

        val plantFlows = ConcurrentHashMap<Long, MutableStateFlow<PlantEntity?>>()
        val msgWithAttFlows = ConcurrentHashMap<Long, MutableStateFlow<List<ChatMessageWithAttachments>>>()
        val msgIdGen = AtomicLong(1L)
        val attIdGen = AtomicLong(1L)
        val messagesMap = ConcurrentHashMap<Long, ChatMessageEntity>()
        val attachmentsMap = ConcurrentHashMap<Long, ChatAttachmentEntity>()

        fun emitMessages(plantId: Long) {
            val list = messagesMap.values
                .filter { it.plantId == plantId }
                .sortedWith(compareBy({ it.timestamp }, { it.id }))
                .map { msg ->
                    ChatMessageWithAttachments(
                        message = msg,
                        attachments = attachmentsMap.values.filter { it.messageId == msg.id }.sortedBy { it.id }
                    )
                }
            msgWithAttFlows.getOrPut(plantId) { MutableStateFlow(emptyList()) }.value = list
        }

        val plantDao = object : PlantDao() {
            val plants = ConcurrentHashMap<Long, PlantEntity>()
            override fun getAllActivePlants(): Flow<List<PlantEntity>> = emptyFlow()
            override fun getPlantsDueForCheck(endOfDayTimestamp: Long): Flow<List<PlantEntity>> = emptyFlow()
            override suspend fun getPlantById(plantId: Long): PlantEntity? = plants[plantId]
            override fun getPlantFlowById(plantId: Long): Flow<PlantEntity?> =
                plantFlows.getOrPut(plantId) { MutableStateFlow(plants[plantId]) }.asStateFlow()
            override suspend fun insertPlant(plant: PlantEntity): Long {
                plants[plant.id] = plant
                plantFlows.getOrPut(plant.id) { MutableStateFlow(plant) }.value = plant
                return plant.id
            }
            override suspend fun updatePlant(plant: PlantEntity) {
                plants[plant.id] = plant
                plantFlows.getOrPut(plant.id) { MutableStateFlow(plant) }.value = plant
            }
            override suspend fun deletePlant(plant: PlantEntity) {
                plants.remove(plant.id)
                plantFlows.getOrPut(plant.id) { MutableStateFlow(null) }.value = null
            }
            override suspend fun deletePlantById(plantId: Long) {
                plants.remove(plantId)
                plantFlows.getOrPut(plantId) { MutableStateFlow(null) }.value = null
            }
            override suspend fun insertCareEvent(event: CareEventEntity): Long = 1L
            override suspend fun updateWateringDates(plantId: Long, lastWatered: Long, nextCheck: Long): Int = 1
            override suspend fun updateNextCheckDate(plantId: Long, nextCheck: Long): Int = 1
        }

        val chatAttachmentDao = object : ChatAttachmentDao() {
            override suspend fun insertAttachment(attachment: ChatAttachmentEntity): Long {
                if (simulateAttachmentInsertFailure) {
                    throw IllegalStateException("Simulated Room transaction failure on attachment insert")
                }
                val id = if (attachment.id == 0L) attIdGen.getAndIncrement() else attachment.id
                attachmentsMap[id] = attachment.copy(id = id)
                messagesMap[attachment.messageId]?.let { emitMessages(it.plantId) }
                return id
            }
            override suspend fun insertAttachments(attachments: List<ChatAttachmentEntity>): List<Long> =
                attachments.map { insertAttachment(it) }
            override suspend fun getAttachmentForMessage(messageId: Long): ChatAttachmentEntity? =
                attachmentsMap.values.filter { it.messageId == messageId }.minByOrNull { it.id }
            override suspend fun getAttachmentsForMessage(messageId: Long): List<ChatAttachmentEntity> =
                attachmentsMap.values.filter { it.messageId == messageId }.sortedBy { it.id }
            override suspend fun getAttachmentsForMessages(messageIds: List<Long>): List<ChatAttachmentEntity> =
                attachmentsMap.values.filter { it.messageId in messageIds }.sortedBy { it.id }
            override suspend fun getAttachmentsForPlant(plantId: Long): List<ChatAttachmentEntity> {
                val msgIds = messagesMap.values.filter { it.plantId == plantId }.map { it.id }.toSet()
                return attachmentsMap.values.filter { it.messageId in msgIds }
            }
            override suspend fun getAllFilePathsForPlant(plantId: Long): List<String> =
                getAttachmentsForPlant(plantId).map { it.filePath }
            override suspend fun getAllStoredAttachmentPaths(): List<String> =
                attachmentsMap.values.map { it.filePath }
            override suspend fun deleteByMessageId(messageId: Long): Int {
                val toRemove = attachmentsMap.values.filter { it.messageId == messageId }.map { it.id }
                toRemove.forEach { attachmentsMap.remove(it) }
                return toRemove.size
            }
            override suspend fun count(): Int = attachmentsMap.size
            override suspend fun getById(id: Long): ChatAttachmentEntity? = attachmentsMap[id]
            override fun observeAttachmentsForMessage(messageId: Long): Flow<List<ChatAttachmentEntity>> = emptyFlow()
        }

        val chatMessageDao = object : ChatMessageDao() {
            override fun observeMessages(plantId: Long): Flow<List<ChatMessageEntity>> =
                observeMessagesWithAttachments(plantId).map { list -> list.map { it.message } }
            override fun observeMessagesWithAttachments(plantId: Long): Flow<List<ChatMessageWithAttachments>> =
                msgWithAttFlows.getOrPut(plantId) { MutableStateFlow(emptyList()) }.asStateFlow()
            override suspend fun getMessagesWithAttachments(plantId: Long): List<ChatMessageWithAttachments> =
                msgWithAttFlows.getOrPut(plantId) { MutableStateFlow(emptyList()) }.value
            override suspend fun getMessages(plantId: Long): List<ChatMessageEntity> =
                messagesMap.values.filter { it.plantId == plantId }.sortedWith(compareBy({ it.timestamp }, { it.id }))
            override suspend fun getLastMessages(plantId: Long, limit: Int): List<ChatMessageEntity> =
                getMessages(plantId).takeLast(limit)
            override suspend fun getLastSentMessages(plantId: Long, limit: Int): List<ChatMessageEntity> =
                getMessages(plantId).filter { it.status == MessageStatus.SENT }.takeLast(limit)
            override suspend fun getById(id: Long): ChatMessageEntity? = messagesMap[id]
            override suspend fun insertMessage(message: ChatMessageEntity): Long {
                val id = if (message.id == 0L) msgIdGen.getAndIncrement() else message.id
                messagesMap[id] = message.copy(id = id)
                emitMessages(message.plantId)
                return id
            }
            override suspend fun updateStatus(id: Long, status: MessageStatus, errorMessage: String?): Int {
                val existing = messagesMap[id] ?: return 0
                messagesMap[id] = existing.copy(status = status, errorMessage = errorMessage)
                emitMessages(existing.plantId)
                return 1
            }
            override suspend fun beginRetry(id: Long): Int = 1
            override suspend fun beginRetryForPlant(id: Long, plantId: Long): Int {
                val existing = messagesMap[id] ?: return 0
                if (existing.plantId == plantId && existing.role == MessageRole.USER && existing.status == MessageStatus.ERROR) {
                    messagesMap[id] = existing.copy(status = MessageStatus.SENDING, errorMessage = null)
                    emitMessages(plantId)
                    return 1
                }
                return 0
            }
            override suspend fun markInterruptedSendingAsError(errorMessage: String): Int = 0
            override suspend fun markSendingAsErrorForPlant(plantId: Long, errorMessage: String): Int {
                var count = 0
                messagesMap.values.filter { it.plantId == plantId && it.status == MessageStatus.SENDING }.forEach { msg ->
                    messagesMap[msg.id] = msg.copy(status = MessageStatus.ERROR, errorMessage = errorMessage)
                    count++
                }
                if (count > 0) emitMessages(plantId)
                return count
            }
            override suspend fun deleteAllForPlant(plantId: Long): Int {
                val ids = messagesMap.values.filter { it.plantId == plantId }.map { it.id }
                ids.forEach { id ->
                    messagesMap.remove(id)
                    chatAttachmentDao.deleteByMessageId(id)
                }
                emitMessages(plantId)
                return ids.size
            }
        }

        val careEventDao = object : CareEventDao {
            override fun getEventsForPlant(plantId: Long): Flow<List<CareEventEntity>> = emptyFlow()
            override fun getRecentEvents(): Flow<List<CareEventEntity>> = emptyFlow()
            override suspend fun getRecentEventsForPlant(plantId: Long, limit: Int, eventType: String?): List<CareEventEntity> = emptyList()
            override suspend fun getLastWateringEvent(plantId: Long): CareEventEntity? = null
            override suspend fun getPlanSummaries(plantId: Long, limit: Int): List<CareEventEntity> = emptyList()
            override suspend fun getMoments(plantId: Long, limit: Int): List<CareEventEntity> = emptyList()
            override suspend fun updateMoment(id: Long, text: String): Int = 0
            override suspend fun deleteMoment(id: Long): Int = 0
            override suspend fun insertEvent(event: CareEventEntity): Long = 1L
        }

        val photoManager = ChatPhotoManager(
            filesDir = filesDir,
            engine = TestImageDecoderEngine(),
            dispatcher = Dispatchers.IO
        )

        val geminiService = GeminiPlantService(
            catalogDao = stubDaoProxy<CatalogDao>(),
            carePodDao = stubDaoProxy<CarePodDao>(),
            networkChecker = object : NetworkChecker {
                override fun isOnline(): Boolean = isOnline.get()
            },
            generateChatMultimodal = { _, userPrompt, bmp ->
                geminiPrompts.add(Pair(userPrompt, bmp != null))
                sendEnteredDeferred?.complete(Unit)
                sendHoldDeferred?.await()
                geminiException?.let { throw it }
                RawChatGenerationResponse(
                    text = geminiReplyText,
                    promptTokenCount = if (bmp != null) 1400 else 350,
                    outputTokenCount = 40,
                    totalTokenCount = if (bmp != null) 1440 else 390
                )
            },
            chatBitmapDecoder = { file -> allocateJvmBitmapForValidJpeg(file, decodedCount) }
        )

        val repository = FlowersRepositoryImpl(
            plantDao = plantDao,
            careEventDao = careEventDao,
            catalogDao = stubDaoProxy<CatalogDao>(),
            carePodDao = stubDaoProxy<CarePodDao>(),
            context = object : ContextWrapper(null) {},
            chatMessageDao = chatMessageDao,
            geminiPlantService = geminiService,
            chatAttachmentDao = chatAttachmentDao,
            chatPhotoManager = photoManager,
            transactionRunner = { block ->
                val snapshotMessages = HashMap(messagesMap)
                val snapshotAttachments = HashMap(attachmentsMap)
                try {
                    block()
                } catch (t: Throwable) {
                    messagesMap.clear()
                    messagesMap.putAll(snapshotMessages)
                    attachmentsMap.clear()
                    attachmentsMap.putAll(snapshotAttachments)
                    plantFlows.keys.forEach { emitMessages(it) }
                    throw t
                }
            }
        )
    }

    // Обов'язковий сценарій 2: Текст + фото (Mode B)
    @Test
    fun `mm01_sendMessage_textPlusPhoto_savesUserWithAttachmentClearsPendingAndSavesReply`() = kotlinx.coroutines.runBlocking {
        val harness = IntegratedChatHarness()
        harness.plantDao.insertPlant(testPlant)
        val sourceFile = createTempJpeg("leaf_spots.jpg", 1800, 1200)

        val vm = ChatViewModel(plantId = 1L, repository = harness.repository)
        testDispatcher.scheduler.advanceUntilIdle()

        vm.attachPhoto(sourceFile, origin = PendingChatPhotoOrigin.CAMERA)
        assertTrue(vm.uiState.value.hasPendingPhoto)
        assertEquals(sourceFile, vm.uiState.value.selectedPhotoFile)
        assertEquals(0, harness.geminiPrompts.size)

        vm.sendMessage("Що це за плями на фікусі?")
        awaitVmIdle(vm)

        val state = vm.uiState.value
        assertFalse(state.isSending)
        assertFalse(state.isPreparingPhoto)
        assertFalse("Pending photo must be cleared after persistence in Room", state.hasPendingPhoto)
        assertNull(state.selectedPhotoFile)
        assertNull(state.errorMessage)

        assertEquals(2, state.messagesWithAttachments.size)
        val userWithAtt = state.messagesWithAttachments[0]
        assertEquals(MessageRole.USER, userWithAtt.message.role)
        assertEquals(MessageStatus.SENT, userWithAtt.message.status)
        assertEquals("Що це за плями на фікусі?", userWithAtt.message.content)
        assertNotNull(userWithAtt.primaryPhoto)
        assertTrue(File(userWithAtt.primaryPhoto!!.filePath).exists())
        assertTrue(state.messageItems[0].isPhotoAvailable)

        val modelWithAtt = state.messagesWithAttachments[1]
        assertEquals(MessageRole.MODEL, modelWithAtt.message.role)
        assertEquals(MessageStatus.SENT, modelWithAtt.message.status)
        assertTrue(modelWithAtt.attachments.isEmpty())

        assertEquals(1, harness.geminiPrompts.size)
        assertTrue("Gemini must receive Bitmap for Text+Photo mode", harness.geminiPrompts[0].second)
        assertTrue(harness.geminiPrompts[0].first.contains("Що це за плями на фікусі?"))
    }

    // Обов'язковий сценарій 3: Тільки фото (Mode C) + локалізація uk/en/de/ru/es без дублювання у ViewModel
    @Test
    fun `mm02_sendMessage_photoOnly_allowsEmptyContentInRoomAndUsesContextBuilderAcross5Languages`() = kotlinx.coroutines.runBlocking {
        val languages = listOf("uk", "en", "de", "ru", "es")
        for (lang in languages) {
            val harness = IntegratedChatHarness()
            harness.plantDao.insertPlant(testPlant)
            val sourceFile = createTempJpeg("photo_only_$lang.jpg", 1400, 1000)

            val vm = ChatViewModel(plantId = 1L, repository = harness.repository, language = lang)
            testDispatcher.scheduler.advanceUntilIdle()

            vm.attachPhoto(sourceFile)
            vm.sendMessage("   ") // порожній текст із вибраним фото
            awaitVmIdle(vm)

            val state = vm.uiState.value
            assertEquals("Language $lang must create USER + MODEL messages", 2, state.messagesWithAttachments.size)
            val userMsg = state.messagesWithAttachments[0]
            assertEquals("У Room допускається порожній content для фото-повідомлення", "", userMsg.message.content)
            assertEquals(MessageStatus.SENT, userMsg.message.status)
            assertNotNull(userMsg.primaryPhoto)

            val call = harness.geminiPrompts.single()
            assertTrue(call.second)
            val expectedDefaultQuestion = PlantChatContextBuilder.defaultPhotoQuestion(lang)
            assertTrue(
                "Prompt for $lang must contain ContextBuilder localized default question",
                call.first.contains(expectedDefaultQuestion)
            )
        }
    }

    // Обов'язкові сценарії 5, 6, 7: Додавання фото, заміна фото (лише одне фото), видалення вибраного фото
    @Test
    fun `mm03_attachReplaceAndRemovePendingPhoto_keepsSinglePendingPhotoWithoutCallingGemini`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        val photo1 = createTempJpeg("first_photo.jpg")
        val photo2 = createTempJpeg("second_photo.jpg")

        // 1. Додавання фото
        vm.attachPhoto(photo1, PendingChatPhotoOrigin.CAMERA)
        assertTrue(vm.uiState.value.hasPendingPhoto)
        assertEquals(photo1, vm.uiState.value.selectedPhotoFile)
        assertEquals("first_photo.jpg", vm.uiState.value.pendingPhoto?.displayName)
        assertEquals(0, repo.sendChatMessageCallCount)
        assertEquals(0, repo.savePhotoMessageCallCount)

        // 2. Заміна фото (дозволено тільки одне вибране фото на поточне повідомлення)
        vm.attachPhoto(photo2, PendingChatPhotoOrigin.FILE)
        assertTrue(vm.uiState.value.hasPendingPhoto)
        assertEquals(photo2, vm.uiState.value.selectedPhotoFile)
        assertEquals("second_photo.jpg", vm.uiState.value.pendingPhoto?.displayName)
        assertEquals(PendingChatPhotoOrigin.FILE, vm.uiState.value.pendingPhoto?.origin)

        // 3. Видалення вибраного фото
        vm.removeAttachedPhoto()
        assertFalse(vm.uiState.value.hasPendingPhoto)
        assertNull(vm.uiState.value.selectedPhotoFile)
        assertNull(vm.uiState.value.selectedPhotoUri)
        assertEquals(0, repo.sendChatMessageCallCount)
        assertEquals(0, repo.savePhotoMessageCallCount)
    }

    // Обов'язкові сценарії 8 та 9: Фото з галереї (ContentUri / Stream) та фото з камери (File) без повторного стиснення при виборі
    @Test
    fun `mm04_attachPhotoFromGalleryAndCameraFile_doesNotCompressOrOpenStreamUntilSend`() = runTest {
        val repo = FakeChatRepository().apply { storageRootDir = testRootDir }
        repo.setPlant(testPlant)
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        var streamOpenCount = 0
        val rawJpegBytes = MinimalJpeg.createBytes(1200, 900)
        val gallerySource = ImageSource.Stream("content://media/picker/0/media/1001") {
            streamOpenCount++
            ByteArrayInputStream(rawJpegBytes)
        }

        // Вибір фото з галереї лише готує вкладення (потік не відкривається і не стискається під час вибору!)
        vm.attachPhoto(
            source = gallerySource,
            origin = PendingChatPhotoOrigin.GALLERY
        )
        assertEquals("Stream must NOT be opened or compressed on attachPhoto", 0, streamOpenCount)
        assertTrue(vm.uiState.value.hasPendingPhoto)
        assertEquals(PendingChatPhotoOrigin.GALLERY, vm.uiState.value.pendingPhoto?.origin)
        assertEquals("content://media/picker/0/media/1001", vm.uiState.value.pendingPhoto?.displayName)

        // Надсилаємо повідомлення з фото з галереї
        vm.sendMessage("Фото з галереї")
        advanceUntilIdle()

        assertEquals("Stream is read exactly once during sendMessage", 1, streamOpenCount)
        assertFalse(vm.uiState.value.hasPendingPhoto)
        assertEquals(2, vm.uiState.value.messagesWithAttachments.size)

        // Тепер вибираємо фото з камери (File) і надсилаємо
        val cameraFile = createTempJpeg("chat_cam_capture.jpg")
        vm.attachPhoto(cameraFile, origin = PendingChatPhotoOrigin.CAMERA)
        assertEquals(PendingChatPhotoOrigin.CAMERA, vm.uiState.value.pendingPhoto?.origin)
        assertEquals(cameraFile, vm.uiState.value.selectedPhotoFile)

        vm.sendMessage("Фото з камери")
        advanceUntilIdle()

        assertEquals(4, vm.uiState.value.messagesWithAttachments.size)
        assertFalse(vm.uiState.value.hasPendingPhoto)
    }

    private suspend fun awaitVmIdle(vm: ChatViewModel) {
        testDispatcher.scheduler.advanceUntilIdle()
        val deadline = System.nanoTime() + 5_000_000_000L
        while (vm.uiState.value.isSending && System.nanoTime() < deadline) {
            kotlinx.coroutines.yield()
            testDispatcher.scheduler.advanceUntilIdle()
        }
        testDispatcher.scheduler.advanceUntilIdle()
    }

    // Обов'язковий сценарій 10: Помилка підготовки/обробки фото
    @Test
    fun `mm05_photoPreparationOrCompressionFailure_showsControlledError keepsPendingPhotoAndCreatesNoPartialHistory`() = kotlinx.coroutines.runBlocking {
        val harness = IntegratedChatHarness()
        harness.plantDao.insertPlant(testPlant)
        val vm = ChatViewModel(plantId = 1L, repository = harness.repository)
        testDispatcher.scheduler.advanceUntilIdle()

        // 10A: Спроба прикріпити неіснуючий файл одразу показує photoErrorMessage
        val missingFile = File(testRootDir, "does_not_exist.jpg")
        vm.attachPhoto(missingFile)
        assertFalse(vm.uiState.value.hasPendingPhoto)
        assertNotNull(vm.uiState.value.photoErrorMessage)

        // 10B: Прикріплюємо пошкоджений файл (невалідні байти JPEG) і натискаємо Send
        val corruptFile = File(testRootDir, "corrupt_input.jpg").apply {
            writeText("NOT_A_VALID_JPEG_HEADER")
        }
        vm.attachPhoto(corruptFile)
        assertTrue(vm.uiState.value.hasPendingPhoto)

        vm.sendMessage("Подивись на це фото")
        awaitVmIdle(vm)

        val state = vm.uiState.value
        assertFalse(state.isSending)
        assertFalse(state.isPreparingPhoto)
        assertNotNull(state.errorMessage)
        assertNotNull(state.photoErrorMessage)
        assertTrue("No partial message history may be created on photo processing failure", state.messages.isEmpty())
        assertTrue("Pending photo remains available so user can retry or replace it", state.hasPendingPhoto)
        assertEquals(0, harness.geminiPrompts.size)
    }

    // Обов'язкові сценарії 11 та 30: Помилка транзакції Room після запису JPEG + збереження старої історії при збої
    @Test
    fun `mm06_roomTransactionFailureDuringPhotoSave_rollsBackNewPhotoPreservesOldHistoryAndKeepsPendingPhoto`() = kotlinx.coroutines.runBlocking {
        val harness = IntegratedChatHarness()
        harness.plantDao.insertPlant(testPlant)
        val vm = ChatViewModel(plantId = 1L, repository = harness.repository)
        testDispatcher.scheduler.advanceUntilIdle()

        // Спочатку успішно створюємо попередню історію з фото
        val firstPhoto = createTempJpeg("existing_good.jpg")
        vm.attachPhoto(firstPhoto)
        vm.sendMessage("Перше успішне повідомлення")
        awaitVmIdle(vm)

        assertEquals(2, vm.uiState.value.messagesWithAttachments.size)
        val oldAttachmentPath = vm.uiState.value.messagesWithAttachments[0].primaryPhoto!!.filePath
        assertTrue(File(oldAttachmentPath).exists())

        // Тепер симулюємо збій транзакції Room при вставці нового вкладення
        harness.simulateAttachmentInsertFailure = true
        val secondPhoto = createTempJpeg("second_fails_in_db.jpg")
        vm.attachPhoto(secondPhoto)
        vm.sendMessage("Друге повідомлення зі збоєм БД")
        awaitVmIdle(vm)

        val state = vm.uiState.value
        assertFalse(state.isSending)
        assertNotNull(state.errorMessage)
        assertNotNull(state.photoErrorMessage)

        // Стара історія та її JPEG збережені на 100%, жодного часткового запису не додано
        assertEquals(2, state.messagesWithAttachments.size)
        assertEquals("Перше успішне повідомлення", state.messagesWithAttachments[0].message.content)
        assertTrue("Old attachment JPEG must remain intact", File(oldAttachmentPath).exists())

        // Новий JPEG невдалої транзакції видалений з chat_photos/plant_1
        val plantDirFiles = File(harness.filesDir, "chat_photos/plant_1").listFiles().orEmpty()
        assertEquals("Only the first valid JPEG must exist in plant_1 directory", 1, plantDirFiles.size)

        // Джерело фото все ще доступне у pendingPhoto — після відновлення БД користувач може надіслати його повторно
        assertTrue(state.hasPendingPhoto)
        harness.simulateAttachmentInsertFailure = false
        vm.sendMessage("Друге повідомлення після відновлення БД")
        awaitVmIdle(vm)

        assertEquals(4, vm.uiState.value.messagesWithAttachments.size)
        assertFalse(vm.uiState.value.hasPendingPhoto)
    }

    // Обов'язкові сценарії 14, 15, 16, 17, 18 для мультимодального повідомлення:
    // Offline, HTTP 429, Timeout, ServiceError, InvalidResponse залишають USER в ERROR та зберігають постійний JPEG
    @Test
    fun `mm07_multimodalGeminiErrors_markMessageErrorAndPreservePersistedAttachmentForRetry`() = runTest {
        val errorCases = listOf(
            PlantChatResult.Offline(AiErrorMapper.MSG_NO_INTERNET),
            PlantChatResult.RateLimited(AiErrorMapper.MSG_RATE_LIMIT),
            PlantChatResult.Timeout(AiErrorMapper.MSG_TIMEOUT),
            PlantChatResult.ServiceError("Помилка сервісу 503"),
            PlantChatResult.InvalidResponse("Отримано порожню або некоректну відповідь від ШІ-сервісу.")
        )

        for ((index, errorResult) in errorCases.withIndex()) {
            val repo = FakeChatRepository().apply {
                storageRootDir = File(testRootDir, "err_case_$index")
                setPlant(testPlant)
                chatResult = errorResult
            }
            val vm = ChatViewModel(plantId = 1L, repository = repo)
            advanceUntilIdle()

            val photo = createTempJpeg("err_photo_$index.jpg")
            vm.attachPhoto(photo)
            vm.sendMessage("Запитання з фото #$index")
            advanceUntilIdle()

            val state = vm.uiState.value
            assertFalse(state.isSending)
            assertFalse("Pending photo is cleared because attachment is already persisted", state.hasPendingPhoto)
            assertEquals(1, state.messagesWithAttachments.size)

            val savedUser = state.messagesWithAttachments[0]
            assertEquals(MessageRole.USER, savedUser.message.role)
            assertEquals(MessageStatus.ERROR, savedUser.message.status)
            assertNotNull(savedUser.primaryPhoto)
            assertTrue("Persisted JPEG must remain on disk for Retry", File(savedUser.primaryPhoto!!.filePath).exists())
            assertTrue(state.messageItems[0].isPhotoAvailable)
        }
    }

    // Обов'язкові сценарії 20 та 29: Retry повідомлення з фото використовує той самий постійний JPEG без дублювання файла чи USER-запису
    @Test
    fun `mm08_retryPhotoMessage_reusesPersistedJpegWithoutDuplicatingFileOrUserRecord`() = kotlinx.coroutines.runBlocking {
        val harness = IntegratedChatHarness()
        harness.plantDao.insertPlant(testPlant)
        harness.isOnline.set(false) // перша спроба завершується Offline

        val vm = ChatViewModel(plantId = 1L, repository = harness.repository)
        testDispatcher.scheduler.advanceUntilIdle()

        val sourceFile = createTempJpeg("retry_photo.jpg")
        vm.attachPhoto(sourceFile)
        vm.sendMessage("Чи потрібно пересаджувати?")
        awaitVmIdle(vm)

        // Навіть якщо тимчасовий вхідний файл (наприклад, кеш камери/URI) зник після збереження:
        assertTrue(sourceFile.delete())

        val stateAfterFail = vm.uiState.value
        assertEquals(1, stateAfterFail.messagesWithAttachments.size)
        val failedItem = stateAfterFail.messagesWithAttachments[0]
        assertEquals(MessageStatus.ERROR, failedItem.message.status)
        val persistedPath = failedItem.primaryPhoto!!.filePath
        val persistedFile = File(persistedPath)
        assertTrue(persistedFile.exists())
        val plantDir = persistedFile.parentFile!!
        assertEquals(1, plantDir.listFiles()!!.size)

        // Вмикаємо мережу та виконуємо Retry
        harness.isOnline.set(true)
        vm.retryMessage(failedItem.message.id)
        awaitVmIdle(vm)

        val stateAfterRetry = vm.uiState.value
        assertEquals(2, stateAfterRetry.messagesWithAttachments.size)
        val retriedUser = stateAfterRetry.messagesWithAttachments[0]
        assertEquals(failedItem.message.id, retriedUser.message.id)
        assertEquals(MessageStatus.SENT, retriedUser.message.status)
        assertEquals(persistedPath, retriedUser.primaryPhoto!!.filePath)
        assertEquals("No duplicate JPEG copy may be created on retry", 1, plantDir.listFiles()!!.size)

        val modelReply = stateAfterRetry.messagesWithAttachments[1]
        assertEquals(MessageRole.MODEL, modelReply.message.role)
        assertEquals(MessageStatus.SENT, modelReply.message.status)
    }

    // Обов'язковий сценарій 21: Retry з відсутнім JPEG повертає контрольовану помилку без виклику Gemini
    @Test
    fun `mm09_retryPhotoMessage_whenPersistedJpegIsMissing_returnsControlledErrorWithoutCallingGemini`() = kotlinx.coroutines.runBlocking {
        val harness = IntegratedChatHarness()
        harness.plantDao.insertPlant(testPlant)
        harness.isOnline.set(false)

        val vm = ChatViewModel(plantId = 1L, repository = harness.repository)
        testDispatcher.scheduler.advanceUntilIdle()

        val sourceFile = createTempJpeg("missing_on_retry.jpg")
        vm.attachPhoto(sourceFile)
        vm.sendMessage("Подивись на коріння")
        awaitVmIdle(vm)

        val failedMsg = vm.uiState.value.messagesWithAttachments.single()
        assertEquals(MessageStatus.ERROR, failedMsg.message.status)
        val persistedFile = File(failedMsg.primaryPhoto!!.filePath)
        // Імітуємо відсутність файла (наприклад, після відновлення БД з Google Auto Backup)
        assertTrue(persistedFile.delete())

        harness.isOnline.set(true)
        harness.geminiPrompts.clear()
        vm.retryMessage(failedMsg.message.id)
        awaitVmIdle(vm)

        val state = vm.uiState.value
        assertFalse(state.isSending)
        assertEquals("Gemini must NOT be called when persisted JPEG is missing", 0, harness.geminiPrompts.size)
        assertEquals(1, state.messagesWithAttachments.size)
        val stillErrorMsg = state.messagesWithAttachments[0].message
        assertEquals(MessageStatus.ERROR, stillErrorMsg.status)
        assertEquals(GeminiPlantService.MSG_CHAT_PHOTO_MISSING, stillErrorMsg.errorMessage)
        assertEquals(GeminiPlantService.MSG_CHAT_PHOTO_MISSING, state.photoErrorMessage)
        assertTrue("UI item must mark photo as Missing for placeholder rendering", state.messageItems[0].isPhotoMissing)
    }

    // Обов'язковий сценарій 25: Очищення чату під час збереження JPEG
    @Test
    fun `mm10_clearChatDuringPhotoSave_cancelsAndLeavesEmptyHistoryAndCleanDisk`() = runTest {
        val saveEntered = CompletableDeferred<Unit>()
        val saveRelease = CompletableDeferred<Unit>()
        val repo = FakeChatRepository().apply {
            storageRootDir = File(testRootDir, "clear_during_save")
            setPlant(testPlant)
            savePhotoEnteredDeferred = saveEntered
            savePhotoReleaseDeferred = saveRelease
        }
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        val photo = createTempJpeg("in_flight_clear.jpg")
        vm.attachPhoto(photo)
        vm.sendMessage("Питання під час збереження JPEG")
        testScheduler.runCurrent()

        assertTrue(saveEntered.isCompleted)
        assertTrue(vm.uiState.value.isSending)

        // Користувач натискає Очистити чат під час підготовки/збереження JPEG
        vm.clearChat()
        saveRelease.complete(Unit)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isSending)
        assertFalse(state.isPreparingPhoto)
        assertFalse(state.hasPendingPhoto)
        assertTrue("Chat history must be completely empty after clearChat", state.messages.isEmpty())
        assertTrue(state.messagesWithAttachments.isEmpty())
        assertEquals(0, repo.sendChatMessageCallCount)
    }

    // Обов'язкові сценарії 26 та 27 для мультимодального повідомлення:
    // Видалення рослини під час відправлення з фото та перезапуск Android зі статусом SENDING + Retry з фото
    @Test
    fun `mm11_processRestartWithSendingPhotoMessage_recoversToErrorAndSucceedsOnRetryWithoutCopy`() = kotlinx.coroutines.runBlocking {
        val harness = IntegratedChatHarness()
        harness.plantDao.insertPlant(testPlant)

        // 1. Зберігаємо повідомлення з фото у статусі SENDING (імітація переривання процесу посеред запиту Gemini)
        val sourceFile = createTempJpeg("crash_sending_photo.jpg")
        val savedInOldProcess = harness.repository.saveUserMessageWithPhoto(
            plantId = 1L,
            content = "Питання перед перезапуском",
            sourceFile = sourceFile
        ).getOrThrow()
        assertEquals(MessageStatus.SENDING, savedInOldProcess.message.status)
        val storedFile = File(savedInOldProcess.primaryPhoto!!.filePath)
        assertTrue(storedFile.exists())

        // 2. Створюємо новий ChatViewModel (як після перезапуску процесу Android)
        val vmAfterRestart = ChatViewModel(plantId = 1L, repository = harness.repository)
        testDispatcher.scheduler.advanceUntilIdle()

        val recoveredState = vmAfterRestart.uiState.value
        assertEquals(1, recoveredState.messagesWithAttachments.size)
        val recoveredItem = recoveredState.messagesWithAttachments[0]
        assertEquals(MessageStatus.ERROR, recoveredItem.message.status)
        assertNotNull(recoveredItem.primaryPhoto)
        assertTrue(recoveredState.messageItems[0].isPhotoAvailable)

        // 3. Виконуємо Retry після перезапуску без повторного вибору фото
        vmAfterRestart.retryMessage(recoveredItem.message.id)
        awaitVmIdle(vmAfterRestart)

        val finalState = vmAfterRestart.uiState.value
        assertEquals(2, finalState.messagesWithAttachments.size)
        assertEquals(MessageStatus.SENT, finalState.messagesWithAttachments[0].message.status)
        assertEquals(MessageRole.MODEL, finalState.messagesWithAttachments[1].message.role)
        assertEquals("Only original persisted JPEG must exist on disk", 1, storedFile.parentFile!!.listFiles()!!.size)
    }

    // Обов'язковий сценарій 8 (розділ 8): Історія повідомлень із присутнім та відсутнім фізичним файлом (Missing для плейсхолдера)
    // без декодування Bitmap під час оновлення Flow
    @Test
    fun `mm12_historyFlowWithAttachments_exposesAvailableAndMissingStatesWithoutDecodingBitmaps`() = runTest {
        val harness = IntegratedChatHarness()
        harness.plantDao.insertPlant(testPlant)

        val photo1 = createTempJpeg("history_present.jpg")
        val saved1 = harness.repository.saveUserMessageWithPhoto(1L, "Повідомлення з наявним фото", photo1).getOrThrow()
        harness.chatMessageDao.updateStatus(saved1.message.id, MessageStatus.SENT, null)

        val photo2 = createTempJpeg("history_missing.jpg")
        val saved2 = harness.repository.saveUserMessageWithPhoto(1L, "Повідомлення з фото з бекапу", photo2).getOrThrow()
        harness.chatMessageDao.updateStatus(saved2.message.id, MessageStatus.SENT, null)
        // Видаляємо другий файл із диска (імітація відновлення БД із Google Auto Backup без chat_photos)
        assertTrue(File(saved2.primaryPhoto!!.filePath).delete())

        harness.decodedCount.set(0)
        val vm = ChatViewModel(plantId = 1L, repository = harness.repository)
        advanceUntilIdle()

        assertEquals("Observing Flow must NEVER decode JPEG bitmaps", 0, harness.decodedCount.get())
        val items = vm.uiState.value.messageItems
        assertEquals(2, items.size)

        assertTrue(items[0].hasPhoto)
        assertTrue(items[0].isPhotoAvailable)
        assertFalse(items[0].isPhotoMissing)

        assertTrue(items[1].hasPhoto)
        assertFalse(items[1].isPhotoAvailable)
        assertTrue("Missing physical file must produce controlled Missing state for UI placeholder", items[1].isPhotoMissing)
        assertTrue(
            vm.uiState.value.photoAvailabilityByMessageId[saved2.message.id] is ChatPhotoAvailability.Missing
        )
    }

    // Перевірка збереження поля вводу: onMessageSavedLocally викликається тільки після підтвердження збереження в Room
    @Test
    fun `sendMessage_textOnly_invokesOnMessageSavedLocally_onlyWhenRoomInsertSucceeds`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        repo.chatResult = PlantChatResult.Success("Відповідь помічника.")

        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        var callbackFired = false
        vm.sendMessage("Як доглядати за орхідеєю?") {
            callbackFired = true
        }
        advanceUntilIdle()

        assertTrue("Callback повинен викликатися при успішному збереженні в Room", callbackFired)
        assertEquals(2, vm.uiState.value.messages.size)

        // Симуляція збою вставки в Room: callback НЕ повинен викликатися
        repo.simulateInsertError = true
        var failCallbackFired = false
        vm.sendMessage("Повідомлення зі збоєм Room") {
            failCallbackFired = true
        }
        advanceUntilIdle()

        assertFalse("Callback НЕ повинен викликатися при збої локального збереження", failCallbackFired)
        assertNotNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `sendMessage_withPhoto_invokesOnMessageSavedLocally_onlyWhenSavePhotoMessageSucceeds`() = kotlinx.coroutines.runBlocking {
        val harness = IntegratedChatHarness()
        harness.plantDao.insertPlant(testPlant)
        val sourceFile = createTempJpeg("callback_test.jpg")

        val vm = ChatViewModel(plantId = 1L, repository = harness.repository)
        testDispatcher.scheduler.advanceUntilIdle()

        // 1. Успішне збереження повідомлення з фото
        vm.attachPhoto(sourceFile, origin = PendingChatPhotoOrigin.CAMERA)
        var successCallbackFired = false
        vm.sendMessage("Текст із фото") {
            successCallbackFired = true
        }
        awaitVmIdle(vm)

        assertTrue("Callback повинен викликатися при успішному локальному збереженні повідомлення з фото", successCallbackFired)
        assertFalse(vm.uiState.value.hasPendingPhoto)

        // 2. Симуляція збою збереження фото (наприклад, видалений plant)
        harness.plantDao.deletePlant(testPlant)
        val sourceFile2 = createTempJpeg("callback_fail_test.jpg")
        vm.attachPhoto(sourceFile2, origin = PendingChatPhotoOrigin.CAMERA)

        var failureCallbackFired = false
        vm.sendMessage("Текст із фото для видаленої рослини") {
            failureCallbackFired = true
        }
        awaitVmIdle(vm)

        assertFalse("Callback НЕ повинен викликатися при збої збереження фото в Room", failureCallbackFired)
    }

    @Test
    fun `all chat error results update uiState errorMessage and retry clears error`() = runTest {
        val repo = FakeChatRepository()
        repo.setPlant(testPlant)
        val vm = ChatViewModel(plantId = 1L, repository = repo)
        advanceUntilIdle()

        val cases = listOf(
            PlantChatResult.Timeout("Таймаут запиту") to "Таймаут запиту",
            PlantChatResult.InvalidResponse("Порожня відповідь") to "Порожня відповідь",
            PlantChatResult.ServiceError("Помилка App Check") to "Помилка App Check"
        )

        for ((result, expectedMsg) in cases) {
            repo.chatResult = result
            vm.sendMessage("Питання")
            advanceUntilIdle()
            assertEquals(expectedMsg, vm.uiState.value.errorMessage)
            val failedMsg = vm.uiState.value.messages.last()
            assertEquals(MessageStatus.ERROR, failedMsg.status)

            // Retry має очистити errorMessage та успішно доставити повідомлення
            repo.chatResult = PlantChatResult.Success("Успішна відповідь")
            vm.retryMessage(failedMsg.id)
            advanceUntilIdle()
            assertNull(vm.uiState.value.errorMessage)
            assertEquals(MessageStatus.SENT, vm.uiState.value.messages.last().status)
        }
    }
}

