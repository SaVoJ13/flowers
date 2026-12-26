package com.flowers.app.data

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import com.flowers.app.data.image.ChatPhotoManager
import com.flowers.app.data.image.MinimalJpeg
import com.flowers.app.data.image.TestImageDecoderEngine
import com.flowers.app.data.local.dao.CareEventDao
import com.flowers.app.data.local.dao.CarePodDao
import com.flowers.app.data.local.dao.CatalogDao
import com.flowers.app.data.local.dao.ChatAttachmentDao
import com.flowers.app.data.local.dao.ChatMessageDao
import com.flowers.app.data.local.dao.PlantDao
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.ChatAttachmentEntity
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.ChatMessageWithAttachments
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.remote.AiErrorMapper
import com.flowers.app.data.remote.DiagnosePlantHealthResult
import com.flowers.app.data.remote.GeminiPlantService
import com.flowers.app.data.remote.GeneratePlantResult
import com.flowers.app.data.remote.IdentifyPlantResult
import com.flowers.app.data.remote.NetworkChecker
import com.flowers.app.data.remote.PlantChatResult
import com.flowers.app.data.remote.PlantChatTokenEstimator
import com.flowers.app.data.remote.PlantSafetyGuardrail
import com.flowers.app.data.remote.RawChatGenerationResponse
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.domain.PlantChatContextBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.lang.reflect.Proxy
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Комплексний тест-сьют мультимодального сервісу Gemini та його інтеграції з репозиторієм і локальним сховищем
 * (TASK-056 / PR №45 — покриття всіх 20 обов'язкових сценаріїв).
 */
class MultimodalPlantChatIntegrationTest {

    private lateinit var testRootDir: File
    private lateinit var filesDir: File
    private lateinit var galleryDir: File
    private lateinit var photoManager: ChatPhotoManager
    private lateinit var plantDao: FakePlantDao
    private lateinit var chatMessageDao: FakeChatMessageDao
    private lateinit var chatAttachmentDao: FakeChatAttachmentDao
    private lateinit var careEventDao: FakeCareEventDao

    private val isNetworkOnline = AtomicBoolean(true)

    data class CapturedChatCall(
        val systemInstruction: String,
        val userPrompt: String,
        val bitmapProvided: Boolean,
        val decodedFileNames: List<String>
    )

    private val capturedCalls = CopyOnWriteArrayList<CapturedChatCall>()
    private val decodedFilePaths = CopyOnWriteArrayList<String>()

    private class FakePlantDao : PlantDao() {
        val plants = ConcurrentHashMap<Long, PlantEntity>()
        override fun getAllActivePlants(): Flow<List<PlantEntity>> = emptyFlow()
        override fun getPlantsDueForCheck(endOfDayTimestamp: Long): Flow<List<PlantEntity>> = emptyFlow()
        override suspend fun getPlantById(plantId: Long): PlantEntity? = plants[plantId]
        override fun getPlantFlowById(plantId: Long): Flow<PlantEntity?> = emptyFlow()
        override suspend fun insertPlant(plant: PlantEntity): Long {
            val id = if (plant.id == 0L) (plants.keys.maxOrNull() ?: 0L) + 1L else plant.id
            plants[id] = plant.copy(id = id)
            return id
        }
        override suspend fun updatePlant(plant: PlantEntity) { plants[plant.id] = plant }
        override suspend fun deletePlant(plant: PlantEntity) { plants.remove(plant.id) }
        override suspend fun deletePlantById(plantId: Long) { plants.remove(plantId) }
        override suspend fun insertCareEvent(event: CareEventEntity): Long = 1L
        override suspend fun updateWateringDates(plantId: Long, lastWatered: Long, nextCheck: Long): Int = 1
        override suspend fun updateNextCheckDate(plantId: Long, nextCheck: Long): Int = 1
    }

    private class FakeCareEventDao : CareEventDao {
        val events = CopyOnWriteArrayList<CareEventEntity>()
        override fun getEventsForPlant(plantId: Long): Flow<List<CareEventEntity>> = emptyFlow()
        override fun getRecentEvents(): Flow<List<CareEventEntity>> = emptyFlow()
        override suspend fun getRecentEventsForPlant(plantId: Long, limit: Int, eventType: String?): List<CareEventEntity> =
            events.filter { it.plantId == plantId && (eventType == null || it.eventType == eventType) }
                .sortedByDescending { it.timestamp }
                .take(limit)
        override suspend fun getLastWateringEvent(plantId: Long): CareEventEntity? =
            events.filter { it.plantId == plantId && it.eventType == "WATER" }.maxByOrNull { it.timestamp }
        override suspend fun getPlanSummaries(plantId: Long, limit: Int): List<CareEventEntity> = emptyList()
        override suspend fun getMoments(plantId: Long, limit: Int): List<CareEventEntity> = emptyList()
        override suspend fun updateMoment(id: Long, text: String): Int = 0
        override suspend fun deleteMoment(id: Long): Int = 0
        override suspend fun insertEvent(event: CareEventEntity): Long {
            events.add(event)
            return events.size.toLong()
        }
    }

    private class FakeChatMessageDao(
        private val attachmentDaoProvider: () -> FakeChatAttachmentDao
    ) : ChatMessageDao() {
        private val idGen = AtomicLong(1L)
        val messages = ConcurrentHashMap<Long, ChatMessageEntity>()

        override fun observeMessages(plantId: Long): Flow<List<ChatMessageEntity>> = emptyFlow()
        override fun observeMessagesWithAttachments(plantId: Long): Flow<List<ChatMessageWithAttachments>> = emptyFlow()
        override suspend fun getMessagesWithAttachments(plantId: Long): List<ChatMessageWithAttachments> =
            getMessages(plantId).map { msg ->
                ChatMessageWithAttachments(
                    message = msg,
                    attachments = attachmentDaoProvider().getAttachmentsForMessage(msg.id)
                )
            }
        override suspend fun getMessages(plantId: Long): List<ChatMessageEntity> =
            messages.values.filter { it.plantId == plantId }.sortedWith(compareBy({ it.timestamp }, { it.id }))
        override suspend fun getLastMessages(plantId: Long, limit: Int): List<ChatMessageEntity> =
            getMessages(plantId).takeLast(limit)
        override suspend fun getLastSentMessages(plantId: Long, limit: Int): List<ChatMessageEntity> =
            getMessages(plantId).filter { it.status == MessageStatus.SENT }.takeLast(limit)
        override suspend fun getById(id: Long): ChatMessageEntity? = messages[id]
        override suspend fun insertMessage(message: ChatMessageEntity): Long {
            val id = if (message.id == 0L) idGen.getAndIncrement() else message.id
            messages[id] = message.copy(id = id)
            return id
        }
        override suspend fun updateStatus(id: Long, status: MessageStatus, errorMessage: String?): Int {
            val msg = messages[id] ?: return 0
            messages[id] = msg.copy(status = status, errorMessage = errorMessage)
            return 1
        }
        override suspend fun beginRetry(id: Long): Int = 1
        override suspend fun beginRetryForPlant(id: Long, plantId: Long): Int {
            val msg = messages[id] ?: return 0
            if (msg.plantId == plantId && msg.status == MessageStatus.ERROR && msg.role == MessageRole.USER) {
                messages[id] = msg.copy(status = MessageStatus.SENDING, errorMessage = null)
                return 1
            }
            return 0
        }
        override suspend fun markInterruptedSendingAsError(errorMessage: String): Int = 0
        override suspend fun markSendingAsErrorForPlant(plantId: Long, errorMessage: String): Int = 0
        override suspend fun deleteAllForPlant(plantId: Long): Int {
            val ids = messages.values.filter { it.plantId == plantId }.map { it.id }
            ids.forEach { id ->
                messages.remove(id)
                attachmentDaoProvider().deleteByMessageId(id)
            }
            return ids.size
        }
    }

    private class FakeChatAttachmentDao : ChatAttachmentDao() {
        private val idGen = AtomicLong(1L)
        val attachments = ConcurrentHashMap<Long, ChatAttachmentEntity>()

        override suspend fun insertAttachment(attachment: ChatAttachmentEntity): Long {
            val id = if (attachment.id == 0L) idGen.getAndIncrement() else attachment.id
            attachments[id] = attachment.copy(id = id)
            return id
        }
        override suspend fun insertAttachments(attachmentsList: List<ChatAttachmentEntity>): List<Long> =
            attachmentsList.map { insertAttachment(it) }
        override suspend fun getAttachmentForMessage(messageId: Long): ChatAttachmentEntity? =
            attachments.values.filter { it.messageId == messageId }.minByOrNull { it.id }
        override suspend fun getAttachmentsForMessage(messageId: Long): List<ChatAttachmentEntity> =
            attachments.values.filter { it.messageId == messageId }.sortedBy { it.id }
        override suspend fun getAttachmentsForMessages(messageIds: List<Long>): List<ChatAttachmentEntity> =
            attachments.values.filter { it.messageId in messageIds }.sortedWith(compareBy({ it.messageId }, { it.id }))
        override suspend fun getAttachmentsForPlant(plantId: Long): List<ChatAttachmentEntity> = emptyList()
        override suspend fun getAllFilePathsForPlant(plantId: Long): List<String> =
            attachments.values.map { it.filePath }
        override suspend fun getAllStoredAttachmentPaths(): List<String> =
            attachments.values.map { it.filePath }
        override suspend fun deleteByMessageId(messageId: Long): Int {
            val ids = attachments.values.filter { it.messageId == messageId }.map { it.id }
            ids.forEach { attachments.remove(it) }
            return ids.size
        }
        override suspend fun count(): Int = attachments.size
        override suspend fun getById(id: Long): ChatAttachmentEntity? = attachments[id]
        override fun observeAttachmentsForMessage(messageId: Long): Flow<List<ChatAttachmentEntity>> = emptyFlow()
    }

    private inline fun <reified T : Any> stubProxy(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ ->
            if (m.name == "count") 1 else null
        } as T

    /**
     * Створює екземпляр `android.graphics.Bitmap` для JVM unit-тестів без Android runtime,
     * перевіряючи при цьому реальні байти JPEG через [MinimalJpeg.parseBounds].
     */
    private fun allocateJvmBitmapForValidJpeg(file: File): Bitmap? {
        decodedFilePaths.add(file.canonicalPath)
        val bounds = runCatching { file.inputStream().use { MinimalJpeg.parseBounds(it) } }.getOrNull()
            ?: return null
        if (bounds.width <= 0 || bounds.height <= 0) return null
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafeField = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null)
        val allocateMethod = unsafeClass.getMethod("allocateInstance", Class::class.java)
        return allocateMethod.invoke(unsafe, Bitmap::class.java) as Bitmap
    }

    @Before
    fun setUp() {
        testRootDir = File(
            System.getProperty("java.io.tmpdir"),
            "flowers_mm_chat_test_${System.currentTimeMillis()}_${System.nanoTime()}"
        ).apply { mkdirs() }
        filesDir = File(testRootDir, "files").apply { mkdirs() }
        galleryDir = File(testRootDir, "gallery").apply { mkdirs() }

        photoManager = ChatPhotoManager(
            filesDir = filesDir,
            engine = TestImageDecoderEngine()
        )
        plantDao = FakePlantDao().apply {
            plants[1L] = PlantEntity(
                id = 1L,
                customName = "Монстера Делікатесна",
                speciesName = "Monstera deliciosa",
                roomLocation = "Вітальня",
                lightLevel = "INDIRECT",
                checkIntervalDays = 7,
                lastWateredDate = 1_700_000_000_000L
            )
            plants[2L] = PlantEntity(
                id = 2L,
                customName = "Фікус Еластика",
                speciesName = "Ficus elastica",
                roomLocation = "Кабінет",
                lightLevel = "BRIGHT",
                checkIntervalDays = 5,
                lastWateredDate = 1_700_100_000_000L
            )
        }
        careEventDao = FakeCareEventDao().apply {
            events.add(CareEventEntity(id = 1L, plantId = 1L, eventType = "WATER", timestamp = 1_700_000_000_000L, notes = "Полив теплою водою"))
            events.add(CareEventEntity(id = 2L, plantId = 2L, eventType = "WATER", timestamp = 1_700_100_000_000L, notes = "Полив фікуса"))
        }
        chatAttachmentDao = FakeChatAttachmentDao()
        chatMessageDao = FakeChatMessageDao { chatAttachmentDao }
        isNetworkOnline.set(true)
        capturedCalls.clear()
        decodedFilePaths.clear()
    }

    @After
    fun tearDown() {
        testRootDir.deleteRecursively()
    }

    private fun createGalleryJpeg(name: String, width: Int = 1600, height: Int = 1200): File {
        val file = File(galleryDir, name)
        FileOutputStream(file).use { it.write(MinimalJpeg.createBytes(width, height)) }
        return file
    }

    private fun calculateMd5(file: File): String {
        val md = MessageDigest.getInstance("MD5")
        file.inputStream().use { stream ->
            val buf = ByteArray(8192)
            var r: Int
            while (stream.read(buf).also { r = it } > 0) {
                md.update(buf, 0, r)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun createRepository(
        multimodalHandler: suspend (sys: String, user: String, bitmap: Bitmap?) -> RawChatGenerationResponse = { sys, user, bmp ->
            capturedCalls.add(
                CapturedChatCall(
                    systemInstruction = sys,
                    userPrompt = user,
                    bitmapProvided = (bmp != null),
                    decodedFileNames = decodedFilePaths.map { File(it).name }
                )
            )
            RawChatGenerationResponse(
                text = "Попередня оцінка: ознак критичного ураження немає, перевірте вологість ґрунту.",
                promptTokenCount = if (bmp != null) 1420 else 380,
                outputTokenCount = 45,
                totalTokenCount = if (bmp != null) 1465 else 425
            )
        },
        tokenCounter: (suspend (sys: String, user: String, bitmap: Bitmap?) -> Int?)? = { _, _, bmp ->
            if (bmp != null) 1420 else 380
        },
        customDecoder: (File) -> Bitmap? = { file -> allocateJvmBitmapForValidJpeg(file) }
    ): FlowersRepositoryImpl {
        val catalogDao: CatalogDao = stubProxy()
        val carePodDao: CarePodDao = stubProxy()
        val service = GeminiPlantService(
            catalogDao = catalogDao,
            carePodDao = carePodDao,
            networkChecker = object : NetworkChecker {
                override fun isOnline(): Boolean = isNetworkOnline.get()
            },
            generateChatMultimodal = multimodalHandler,
            countChatTokens = tokenCounter,
            chatBitmapDecoder = customDecoder
        )
        val dummyContext: Context = object : ContextWrapper(null) {}
        return FlowersRepositoryImpl(
            plantDao = plantDao,
            careEventDao = careEventDao,
            catalogDao = catalogDao,
            carePodDao = carePodDao,
            context = dummyContext,
            chatMessageDao = chatMessageDao,
            geminiPlantService = service,
            chatAttachmentDao = chatAttachmentDao,
            chatPhotoManager = photoManager,
            transactionRunner = { block -> block() }
        )
    }

    // 1. Текстовий запит без фото (Mode A)
    @Test
    fun `test 1 - text-only request does not load any image and has zero photo token overhead`() = runBlocking {
        val repo = createRepository()
        val msgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Як часто поливати монстеру?", status = MessageStatus.SENDING)
        )

        val result = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Як часто поливати монстеру?",
            language = "uk",
            currentMessageId = msgId
        )

        assertTrue(result is PlantChatResult.Success)
        val success = result as PlantChatResult.Success
        assertEquals(1, capturedCalls.size)
        assertFalse("Bitmap must NOT be provided for text-only chat", capturedCalls[0].bitmapProvided)
        assertEquals("Zero image files must be decoded", 0, decodedFilePaths.size)
        assertNotNull(success.tokenUsage)
        assertFalse(success.tokenUsage!!.hasPhoto)
        assertEquals(0, success.tokenUsage!!.approximatePhotoRequestTokens)
        assertEquals(380, success.tokenUsage!!.promptTokens)
        assertEquals(425, success.tokenUsage!!.totalTokens)
    }

    // 2. Запит із текстом і JPEG (Mode B)
    @Test
    fun `test 2 - text plus JPEG request sends bitmap question passport care history and separate systemInstruction`() = runBlocking {
        val repo = createRepository()
        val src = createGalleryJpeg("monstera_spot.jpg", 1800, 1200)
        val saved = repo.saveUserMessageWithPhoto(
            plantId = 1L,
            content = "Що це за жовта облямівка на листку?",
            sourceFile = src
        ).getOrThrow()

        val result = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = saved.message.content,
            language = "uk",
            currentMessageId = saved.message.id
        )

        assertTrue(result is PlantChatResult.Success)
        val success = result as PlantChatResult.Success
        assertEquals(1, capturedCalls.size)
        val call = capturedCalls[0]
        assertTrue("Bitmap MUST be passed to Gemini", call.bitmapProvided)
        assertEquals(1, decodedFilePaths.size)
        assertTrue(call.userPrompt.contains("Монстера Делікатесна"))
        assertTrue(call.userPrompt.contains("Полив теплою водою"))
        assertTrue(call.userPrompt.contains("Що це за жовта облямівка на листку?"))
        assertTrue(call.systemInstruction.contains("попереднє припущення"))
        assertFalse("System instruction must not contain user plant name", call.systemInstruction.contains("Монстера Делікатесна"))

        assertNotNull(success.tokenUsage)
        assertTrue(success.tokenUsage!!.hasPhoto)
        assertEquals(1420, success.tokenUsage!!.promptTokens)
        assertEquals(45, success.tokenUsage!!.outputTokens)
        assertEquals(1465, success.tokenUsage!!.totalTokens)
        assertEquals(1420, success.tokenUsage!!.precountedPromptTokens)
        assertTrue(success.tokenUsage!!.approximatePhotoRequestTokens > 0)
    }

    // 3. Запит тільки з JPEG (Mode C — порожній текст запитання)
    @Test
    fun `test 3 - photo-only request with blank text automatically injects localized photo evaluation question`() = runBlocking {
        val repo = createRepository()
        val src = createGalleryJpeg("photo_only.jpg", 1500, 1000)
        val saved = repo.saveUserMessageWithPhoto(
            plantId = 1L,
            content = "",
            sourceFile = src
        ).getOrThrow()

        val result = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "   ",
            language = "uk",
            currentMessageId = saved.message.id
        )

        assertTrue("Photo-only request with blank question must succeed", result is PlantChatResult.Success)
        assertEquals(1, capturedCalls.size)
        val call = capturedCalls[0]
        assertTrue(call.bitmapProvided)
        assertTrue(call.userPrompt.contains(PlantChatContextBuilder.defaultPhotoQuestion("uk")))
    }

    // 4. Локалізація п'ятьма мовами (uk, en, de, ru, es)
    @Test
    fun `test 4 - multimodal photo-only request supports all 5 languages uk en de ru es`() = runBlocking {
        val repo = createRepository()
        val src = createGalleryJpeg("multilang.jpg", 1200, 900)
        val saved = repo.saveUserMessageWithPhoto(1L, "", src).getOrThrow()

        val expectedLangMap = mapOf(
            "uk" to Pair("українська", "Оціни, будь ласка, стан моєї рослини за цим фото."),
            "en" to Pair("English", "Please evaluate the condition of my plant based on this photo."),
            "de" to Pair("Deutsch", "Bitte bewerte den Zustand meiner Pflanze anhand dieses Fotos."),
            "ru" to Pair("русский", "Оцени, пожалуйста, состояние моего растения по этому фото."),
            "es" to Pair("Español", "Por favor, evalúa el estado de mi planta según esta foto.")
        )

        for ((langCode, expectedPair) in expectedLangMap) {
            capturedCalls.clear()
            val res = repo.sendPlantChatMessage(
                plantId = 1L,
                userQuestion = "",
                language = langCode,
                currentMessageId = saved.message.id
            )
            assertTrue("Must succeed for language $langCode", res is PlantChatResult.Success)
            val call = capturedCalls.single()
            assertTrue("System instruction must specify ${expectedPair.first}", call.systemInstruction.contains(expectedPair.first))
            assertTrue("User prompt must contain localized photo question for $langCode", call.userPrompt.contains(expectedPair.second))
        }
    }

    // 5. Відсутній JPEG (не виконує тихий текстовий фолбек!)
    @Test
    fun `test 5 - missing JPEG file returns controlled ServiceError without calling Gemini or falling back to text`() = runBlocking {
        val repo = createRepository()
        val src = createGalleryJpeg("to_be_deleted.jpg", 1200, 900)
        val saved = repo.saveUserMessageWithPhoto(1L, "Подивись на фото", src).getOrThrow()
        val storedFile = File(saved.primaryPhoto!!.filePath)

        // Видаляємо фізичний файл із диска (наприклад, після відновлення з Google Auto Backup)
        assertTrue(storedFile.delete())

        val result = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Подивись на фото",
            language = "uk",
            currentMessageId = saved.message.id
        )

        assertTrue("Must return ServiceError when JPEG is missing", result is PlantChatResult.ServiceError)
        assertEquals(GeminiPlantService.MSG_CHAT_PHOTO_MISSING, (result as PlantChatResult.ServiceError).message)
        assertEquals("Gemini must NOT be called silently as text-only", 0, capturedCalls.size)
    }

    // 6. Пошкоджений JPEG
    @Test
    fun `test 6 - corrupted JPEG on disk returns controlled ServiceError without calling Gemini`() = runBlocking {
        val repo = createRepository()
        val src = createGalleryJpeg("to_be_corrupted.jpg", 1200, 900)
        val saved = repo.saveUserMessageWithPhoto(1L, "Чи є тут шкідники?", src).getOrThrow()
        val storedFile = File(saved.primaryPhoto!!.filePath)

        // Перезаписуємо файл на диску битими не-JPEG байтами
        storedFile.writeText("CORRUPTED_NON_JPEG_BYTES_ON_DISK")

        val result = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Чи є тут шкідники?",
            language = "uk",
            currentMessageId = saved.message.id
        )

        assertTrue("Must return ServiceError for corrupt JPEG", result is PlantChatResult.ServiceError)
        assertEquals(GeminiPlantService.MSG_CHAT_PHOTO_CORRUPT, (result as PlantChatResult.ServiceError).message)
        assertEquals("Gemini must NOT be called when JPEG is corrupt", 0, capturedCalls.size)
    }

    // 7. Відмова при некоректному шляху (Path Traversal або вихід за межі chat_photos)
    @Test
    fun `test 7 - unsafe or traversal path in attachment record is rejected before opening file or calling Gemini`() = runBlocking {
        val repo = createRepository()
        val msgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Хакерський шлях", status = MessageStatus.SENDING)
        )
        val evilFile = File(filesDir, "secret_outside.jpg").apply {
            writeBytes(MinimalJpeg.createBytes(400, 300))
        }
        chatAttachmentDao.insertAttachment(
            ChatAttachmentEntity(
                messageId = msgId,
                filePath = "${filesDir.absolutePath}/chat_photos/plant_1/../../secret_outside.jpg"
            )
        )

        val result = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Хакерський шлях",
            language = "uk",
            currentMessageId = msgId
        )

        assertTrue(result is PlantChatResult.ServiceError)
        assertTrue((result as PlantChatResult.ServiceError).message.contains("Некоректний або небезпечний шлях"))
        assertEquals("No file should be decoded", 0, decodedFilePaths.size)
        assertEquals("Gemini must not be called", 0, capturedCalls.size)
    }

    // 8. Відмова при вкладенні іншої рослини
    @Test
    fun `test 8 - attachment belonging to another plant is strictly rejected`() = runBlocking {
        val repo = createRepository()
        val src2 = createGalleryJpeg("plant2_secret.jpg", 1200, 900)
        val savedPlant2 = repo.saveUserMessageWithPhoto(2L, "Фото фікуса", src2).getOrThrow()

        // 8A: Спроба викликати sendPlantChatMessage для рослини 1 із currentMessageId від рослини 2
        val crossMsgResult = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Покажи чуже фото",
            language = "uk",
            currentMessageId = savedPlant2.message.id
        )
        assertTrue(crossMsgResult is PlantChatResult.ServiceError)
        assertTrue((crossMsgResult as PlantChatResult.ServiceError).message.contains("не належить обраній рослині"))
        assertEquals(0, capturedCalls.size)

        // 8B: Навіть якщо запис вкладення рослини 1 у БД посилається на файл у папці plant_2
        val msg1Id = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Підміна шляху", status = MessageStatus.SENDING)
        )
        chatAttachmentDao.insertAttachment(
            ChatAttachmentEntity(
                messageId = msg1Id,
                filePath = savedPlant2.primaryPhoto!!.filePath // шлях у папці plant_2!
            )
        )
        val crossPathResult = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Підміна шляху",
            language = "uk",
            currentMessageId = msg1Id
        )
        assertTrue(crossPathResult is PlantChatResult.ServiceError)
        assertTrue((crossPathResult as PlantChatResult.ServiceError).message.contains("Некоректний або небезпечний шлях"))
        assertEquals(0, capturedCalls.size)
    }

    // 9. HTTP 429 (RateLimited)
    @Test
    fun `test 9 - HTTP 429 quota exceeded during multimodal request returns RateLimited and preserves photo`() = runBlocking {
        val repo = createRepository(
            multimodalHandler = { _, _, _ -> throw SdkExceptions.quota() }
        )
        val src = createGalleryJpeg("rate_limited.jpg", 1200, 900)
        val saved = repo.saveUserMessageWithPhoto(1L, "Оціни стан", src).getOrThrow()

        val result = repo.sendPlantChatMessage(1L, "Оціни стан", "uk", saved.message.id)
        assertTrue(result is PlantChatResult.RateLimited)
        assertEquals(AiErrorMapper.MSG_RATE_LIMIT, (result as PlantChatResult.RateLimited).message)
        assertTrue("Photo file must remain intact on disk for later retry", File(saved.primaryPhoto!!.filePath).exists())
        assertFalse("Photo file lock must be released", photoManager.isPhotoInUse(File(saved.primaryPhoto!!.filePath).canonicalPath))
    }

    // 10. Offline
    @Test
    fun `test 10 - offline mode returns Offline without decoding bitmap or calling Gemini`() = runBlocking {
        val repo = createRepository()
        val src = createGalleryJpeg("offline_photo.jpg", 1200, 900)
        val saved = repo.saveUserMessageWithPhoto(1L, "Офлайн запит", src).getOrThrow()

        isNetworkOnline.set(false)
        val result = repo.sendPlantChatMessage(1L, "Офлайн запит", "uk", saved.message.id)

        assertTrue(result is PlantChatResult.Offline)
        assertEquals(0, decodedFilePaths.size)
        assertEquals(0, capturedCalls.size)
    }

    // 11. Timeout
    @Test
    fun `test 11 - timeout during multimodal request returns Timeout and releases photo lock`() = runBlocking {
        val repo = createRepository(
            multimodalHandler = { _, _, _ -> throw SocketTimeoutException("Multimodal request timed out") }
        )
        val src = createGalleryJpeg("timeout_photo.jpg", 1200, 900)
        val saved = repo.saveUserMessageWithPhoto(1L, "Таймаут запит", src).getOrThrow()
        val canonicalPath = File(saved.primaryPhoto!!.filePath).canonicalPath

        val result = repo.sendPlantChatMessage(1L, "Таймаут запит", "uk", saved.message.id)
        assertTrue(result is PlantChatResult.Timeout)
        assertFalse("Photo lock must be released after timeout", photoManager.isPhotoInUse(canonicalPath))
    }

    // 12. Відповідь із порожнім текстом
    @Test
    fun `test 12 - empty or blank text from multimodal model returns InvalidResponse`() = runBlocking {
        val repo = createRepository(
            multimodalHandler = { _, _, _ -> RawChatGenerationResponse(text = "   \n  ") }
        )
        val src = createGalleryJpeg("blank_reply.jpg", 1200, 900)
        val saved = repo.saveUserMessageWithPhoto(1L, "Порожня відповідь", src).getOrThrow()

        val result = repo.sendPlantChatMessage(1L, "Порожня відповідь", "uk", saved.message.id)
        assertTrue(result is PlantChatResult.InvalidResponse)
    }

    // 13. Небезпечна рекомендація від моделі (PlantSafetyGuardrail)
    @Test
    fun `test 13 - unsafe chemical recommendation in multimodal response is sanitized by PlantSafetyGuardrail`() = runBlocking {
        val repo = createRepository(
            multimodalHandler = { _, _, _ ->
                RawChatGenerationResponse(
                    text = "На фото павутинний кліщ! Негайно обприскайте листя дихлофосом або хлороталонілом у спальні."
                )
            }
        )
        val src = createGalleryJpeg("unsafe_reply.jpg", 1200, 900)
        val saved = repo.saveUserMessageWithPhoto(1L, "Що за павутинка?", src).getOrThrow()

        val result = repo.sendPlantChatMessage(1L, "Що за павутинка?", "uk", saved.message.id)
        assertTrue(result is PlantChatResult.Success)
        val success = result as PlantChatResult.Success
        assertTrue("Safety guardrail must sanitize toxic advice", success.isSafetySanitized)
        assertFalse(success.reply.contains("дихлофос", ignoreCase = true))
        assertFalse(success.reply.contains("хлороталоніл", ignoreCase = true))
        assertTrue(success.reply.contains(PlantSafetyGuardrail.SAFETY_NOTICE_MODIFIED))
    }

    // 14. Скасування корутини (не залишає заблокованих файлів!)
    @Test
    fun `test 14 - coroutine cancellation during active multimodal request releases photo lock and sending counter`() = runBlocking {
        withTimeout(5_000L) {
            val enteredGemini = CompletableDeferred<Unit>()
            val holdGemini = CompletableDeferred<Unit>()

            val repo = createRepository(
                multimodalHandler = { _, _, _ ->
                    enteredGemini.complete(Unit)
                    holdGemini.await()
                    RawChatGenerationResponse(text = "Не дійде")
                }
            )
            val src = createGalleryJpeg("cancel_active.jpg", 1200, 900)
            val saved = repo.saveUserMessageWithPhoto(1L, "Запит для скасування", src).getOrThrow()
            val canonicalPath = File(saved.primaryPhoto!!.filePath).canonicalPath

            var cancellationCaught = false
            val job = launch(Dispatchers.IO) {
                try {
                    repo.sendPlantChatMessage(1L, "Запит для скасування", "uk", saved.message.id)
                } catch (e: CancellationException) {
                    cancellationCaught = true
                    throw e
                }
            }

            enteredGemini.await()
            assertTrue("Photo must be marked in-use while request is active", photoManager.isPhotoInUse(canonicalPath))
            assertTrue("Plant must be marked sending while request is active", repo.isPlantChatSending(1L))

            job.cancel()
            job.join()

            assertTrue("CancellationException must propagate", cancellationCaught)
            assertFalse("Photo lock MUST be released after coroutine cancellation", photoManager.isPhotoInUse(canonicalPath))
            assertFalse("Sending counter MUST be decremented after coroutine cancellation", repo.isPlantChatSending(1L))
            assertTrue("Photo file must still exist on disk for retry", File(canonicalPath).exists())
        }
    }

    // 15. Одночасні запити різних рослин
    @Test
    fun `test 15 - simultaneous multimodal requests for different plants execute in parallel with isolated contexts`() = runBlocking {
        withTimeout(5_000L) {
            val plant1Entered = CompletableDeferred<Unit>()
            val plant2Entered = CompletableDeferred<Unit>()
            val releaseBoth = CompletableDeferred<Unit>()

            val repo = createRepository(
                multimodalHandler = { sys, user, bmp ->
                    capturedCalls.add(CapturedChatCall(sys, user, bmp != null, emptyList()))
                    if (user.contains("Монстера Делікатесна")) {
                        plant1Entered.complete(Unit)
                    } else if (user.contains("Фікус Еластика")) {
                        plant2Entered.complete(Unit)
                    }
                    releaseBoth.await()
                    RawChatGenerationResponse(text = "Відповідь готова")
                }
            )

            val saved1 = repo.saveUserMessageWithPhoto(1L, "Питання про монстеру", createGalleryJpeg("p1.jpg")).getOrThrow()
            val saved2 = repo.saveUserMessageWithPhoto(2L, "Питання про фікус", createGalleryJpeg("p2.jpg")).getOrThrow()

            val job1 = async(Dispatchers.IO) {
                repo.sendPlantChatMessage(1L, "Питання про монстеру", "uk", saved1.message.id)
            }
            val job2 = async(Dispatchers.IO) {
                repo.sendPlantChatMessage(2L, "Питання про фікус", "uk", saved2.message.id)
            }

            // Обидві рослини одночасно входять у мультимодальний виклик без взаємного блокування!
            plant1Entered.await()
            plant2Entered.await()
            releaseBoth.complete(Unit)

            val res1 = job1.await()
            val res2 = job2.await()
            assertTrue(res1 is PlantChatResult.Success)
            assertTrue(res2 is PlantChatResult.Success)

            val callPlant1 = capturedCalls.first { it.userPrompt.contains("Монстера Делікатесна") }
            val callPlant2 = capturedCalls.first { it.userPrompt.contains("Фікус Еластика") }
            assertFalse("Plant 1 prompt must not leak Plant 2 data", callPlant1.userPrompt.contains("Фікус Еластика"))
            assertFalse("Plant 2 prompt must not leak Plant 1 data", callPlant2.userPrompt.contains("Монстера Делікатесна"))
        }
    }

    @Test
    fun `a watering question retrieves an older watering for the selected plant only`() = runBlocking {
        val repo = createRepository(
            multimodalHandler = { sys, user, bmp ->
                capturedCalls.add(CapturedChatCall(sys, user, bmp != null, emptyList()))
                RawChatGenerationResponse(text = "Відповідь готова")
            }
        )
        careEventDao.events.clear()
        careEventDao.events.add(CareEventEntity(id = 1, plantId = 1, eventType = "WATER", timestamp = 1000, notes = "Примітка про давній полив"))
        careEventDao.events.add(CareEventEntity(id = 2, plantId = 2, eventType = "WATER", timestamp = 2000, notes = "Полив іншої рослини"))
        repeat(60) { i ->
            careEventDao.events.add(CareEventEntity(id = i + 3L, plantId = 1, eventType = "DELAY", timestamp = 3000L + i, notes = "Перевірка $i"))
        }

        assertTrue(repo.sendPlantChatMessage(1L, "Коли востаннє поливали?", "uk", null) is PlantChatResult.Success)
        val prompt = capturedCalls.single().userPrompt
        assertTrue(prompt.contains("Примітка про давній полив"))
        assertFalse(prompt.contains("Полив іншої рослини"))
        assertFalse(prompt.contains("Перевірка 0"))

        capturedCalls.clear()
        assertTrue(repo.sendPlantChatMessage(1L, "Де їй краще стояти?", "uk", null) is PlantChatResult.Success)
        assertFalse(capturedCalls.single().userPrompt.contains("Примітка про давній полив"))

        capturedCalls.clear()
        careEventDao.events.removeAll { it.eventType == "DELAY" }
        repeat(9) { i ->
            careEventDao.events.add(CareEventEntity(id = i + 3L, plantId = 1, eventType = "DELAY", timestamp = 3000L + i, notes = "довга нотатка ".repeat(11)))
        }
        assertTrue(repo.sendPlantChatMessage(1L, "Коли востаннє поливали?", "uk", null) is PlantChatResult.Success)
        assertTrue(capturedCalls.single().userPrompt.contains("Примітка про давній полив"))
    }

    // 16. Відсутність повторної відправки старих фото з історії
    @Test
    fun `test 16 - past photos from history are never re-decoded or re-sent only text marker is included`() = runBlocking {
        val repo = createRepository()

        // 1. Попередній завершений обмін із фотографією
        val oldPhotoSrc = createGalleryJpeg("old_history_photo.jpg", 1200, 900)
        val oldSaved = repo.saveUserMessageWithPhoto(1L, "Ось старий листок", oldPhotoSrc).getOrThrow()
        val oldPhotoFile = File(oldSaved.primaryPhoto!!.filePath)
        repo.saveAssistantResponse(
            userMessageId = oldSaved.message.id,
            modelMessage = ChatMessageEntity(
                plantId = 1L,
                role = MessageRole.MODEL,
                content = "Тоді листок був здоровий.",
                status = MessageStatus.SENT
            )
        )

        // 2. Новий суто текстовий запит
        decodedFilePaths.clear()
        capturedCalls.clear()
        val newTextMsgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "А що робити зараз?", status = MessageStatus.SENDING)
        )
        val textFollowUpResult = repo.sendPlantChatMessage(1L, "А що робити зараз?", "uk", newTextMsgId)
        assertTrue(textFollowUpResult is PlantChatResult.Success)

        // Перевіряємо: старий файл фотографії НЕ декодувався і НЕ передавався, але в текстовій історії є маркер [Додано фото]
        assertEquals("Old photo file must NOT be decoded on subsequent turn", 0, decodedFilePaths.size)
        val call = capturedCalls.single()
        assertFalse("Bitmap must be null on text follow-up turn", call.bitmapProvided)
        assertTrue("Dialogue history must contain text photo marker", call.userPrompt.contains("[Додано фото] Ось старий листок"))
        assertFalse("Dialogue history must not contain file path", call.userPrompt.contains(oldPhotoFile.name))
    }

    // 17. Збереження Retry без повторного копіювання JPEG
    @Test
    fun `test 17 - retry after failure reuses the exact same stored JPEG without creating copies`() = runBlocking {
        val failFirstCall = AtomicBoolean(true)
        val repo = createRepository(
            multimodalHandler = { sys, user, bmp ->
                capturedCalls.add(CapturedChatCall(sys, user, bmp != null, decodedFilePaths.toList()))
                if (failFirstCall.get()) {
                    throw SocketTimeoutException("First attempt timed out")
                }
                RawChatGenerationResponse(text = "Успішна відповідь після повтору")
            }
        )

        val src = createGalleryJpeg("retry_no_copy.jpg", 1400, 1000)
        val saved = repo.saveUserMessageWithPhoto(1L, "Перевір після помилки", src).getOrThrow()
        val msgId = saved.message.id
        val photoFile = File(saved.primaryPhoto!!.filePath)
        val initialMd5 = calculateMd5(photoFile)
        val plant1Dir = photoFile.parentFile!!

        // Перша спроба -> Timeout -> статус ERROR
        val firstAttempt = repo.sendPlantChatMessage(1L, "Перевір після помилки", "uk", msgId)
        assertTrue(firstAttempt is PlantChatResult.Timeout)
        repo.updateChatMessageStatus(msgId, MessageStatus.ERROR, firstAttempt.let { (it as PlantChatResult.Timeout).message })

        assertEquals(1, plant1Dir.listFiles()?.size)

        // Друга спроба (Retry за тим самим msgId)
        failFirstCall.set(false)
        assertTrue(repo.beginChatMessageRetry(msgId, 1L))
        val retryAttempt = repo.sendPlantChatMessage(1L, "Перевір після помилки", "uk", msgId)
        assertTrue(retryAttempt is PlantChatResult.Success)
        assertEquals("Успішна відповідь після повтору", (retryAttempt as PlantChatResult.Success).reply)

        // Жодних нових копій JPEG не створено, MD5 файла ідентичний, кількість повідомлень користувача = 1
        assertEquals("Still only 1 JPEG file in plant_1 directory", 1, plant1Dir.listFiles()?.size)
        assertEquals("JPEG content must be unchanged", initialMd5, calculateMd5(photoFile))
        assertEquals("Both attempts decoded the exact same canonical path", decodedFilePaths[0], decodedFilePaths[1])
    }

    // 18. Очищення чату під час активного мультимодального запиту
    @Test
    fun `test 18 - clearing chat during active multimodal request protects active file during call deletes it on exit and drops stale reply`() = runBlocking {
        withTimeout(5_000L) {
            val enteredGemini = CompletableDeferred<Unit>()
            val finishGemini = CompletableDeferred<Unit>()
            var fileExistedWhileGeminiRunning = false

            val src = createGalleryJpeg("clear_while_active.jpg", 1200, 900)
            lateinit var activeFileRef: File

            val repo = createRepository(
                multimodalHandler = { _, _, _ ->
                    enteredGemini.complete(Unit)
                    finishGemini.await()
                    fileExistedWhileGeminiRunning = activeFileRef.exists()
                    RawChatGenerationResponse(text = "Запізніла відповідь після очищення")
                }
            )

            val saved = repo.saveUserMessageWithPhoto(1L, "Запит перед очищенням", src).getOrThrow()
            val msgId = saved.message.id
            activeFileRef = File(saved.primaryPhoto!!.filePath)

            val requestJob = async(Dispatchers.IO) {
                val res = repo.sendPlantChatMessage(1L, "Запит перед очищенням", "uk", msgId)
                // Спроба записати відповідь асистента після завершення мережевого виклику
                val savedModelId = repo.saveAssistantResponse(
                    userMessageId = msgId,
                    modelMessage = ChatMessageEntity(
                        plantId = 1L,
                        role = MessageRole.MODEL,
                        content = "Запізніла відповідь після очищення",
                        status = MessageStatus.SENT
                    )
                )
                Pair(res, savedModelId)
            }

            enteredGemini.await()
            assertTrue("Photo must be locked in withPhotoInUse during active call", photoManager.isPhotoInUse(activeFileRef.canonicalPath))

            // Очищуємо історію чату під час активного запиту
            val clearedRows = repo.clearChatHistory(1L)
            assertEquals(1, clearedRows)
            assertTrue("Active file must still exist while Gemini is reading it", activeFileRef.exists())

            finishGemini.complete(Unit)
            val (_, savedModelId) = requestJob.await()

            assertTrue("File existed throughout Gemini execution", fileExistedWhileGeminiRunning)
            assertFalse("Active file must be automatically deleted upon exiting withPhotoInUse", activeFileRef.exists())
            assertEquals("Stale assistant response must be rejected (-1L)", -1L, savedModelId)
            assertEquals("Chat history in Room must remain empty", 0, chatMessageDao.getMessages(1L).size)
        }
    }

    // 19. Коректна передача systemInstruction окремо від даних у всіх трьох режимах
    @Test
    fun `test 19 - systemInstruction is strictly separated from userPrompt in text text-plus-photo and photo-only modes`() = runBlocking {
        val repo = createRepository()
        val src = createGalleryJpeg("sep_test.jpg", 1200, 900)

        // Mode A: Text-only
        val textId = repo.insertChatMessage(ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Текстове питання", status = MessageStatus.SENDING))
        repo.sendPlantChatMessage(1L, "Текстове питання", "uk", textId)

        // Mode B: Text + Photo
        val textPhotoSaved = repo.saveUserMessageWithPhoto(1L, "Питання з фото", src).getOrThrow()
        repo.sendPlantChatMessage(1L, "Питання з фото", "en", textPhotoSaved.message.id)

        // Mode C: Photo-only
        val photoOnlySaved = repo.saveUserMessageWithPhoto(1L, "", src).getOrThrow()
        repo.sendPlantChatMessage(1L, "", "de", photoOnlySaved.message.id)

        assertEquals(3, capturedCalls.size)
        capturedCalls.forEach { call ->
            assertTrue(call.systemInstruction.contains("ПРАВИЛА БЕЗПЕКИ ТА ПОВЕДІНКИ"))
            assertFalse(call.systemInstruction.contains("</plant_passport>"))
            assertFalse(call.systemInstruction.contains("Монстера Делікатесна"))
            assertFalse(call.systemInstruction.contains("Вітальня"))
            assertTrue(call.userPrompt.contains("<plant_passport>"))
            assertTrue(call.userPrompt.contains("</plant_passport>"))
            assertTrue(call.userPrompt.contains("<user_question>"))
            assertFalse(call.userPrompt.contains("ПРАВИЛА БЕЗПЕКИ ТА ПОВЕДІНКИ"))
        }
    }

    // 20. Відсутність регресій інших функцій GeminiPlantService та перевірка countPlantChatTokens
    @Test
    fun `test 20 - other GeminiPlantService functions and countPlantChatTokens work without regressions`() = runBlocking {
        val catalogDao: CatalogDao = Proxy.newProxyInstance(CatalogDao::class.java.classLoader, arrayOf(CatalogDao::class.java)) { _, _, _ -> Unit } as CatalogDao
        val carePodDao: CarePodDao = Proxy.newProxyInstance(CarePodDao::class.java.classLoader, arrayOf(CarePodDao::class.java)) { _, _, _ -> Unit } as CarePodDao

        val service = GeminiPlantService(
            catalogDao = catalogDao,
            carePodDao = carePodDao,
            networkChecker = object : NetworkChecker {
                override fun isOnline(): Boolean = true
            },
            generateText = {
                """{"name_uk":"Алое Вера","name_latin":"Aloe vera","popular_name":"Алое","difficulty":"Легка","light":"Яскраве","default_check_interval_days":10,"soil_type":"Сукулентний","care_tip":"Не заливати"}"""
            },
            generateMultimodal = { _, prompt ->
                if (prompt.contains("probable_cause")) {
                    """{"is_plant":true,"probable_cause":"Недостатній полив","confidence":"MEDIUM","visible_symptoms":["Сухі кінчики"],"alternative_causes":["Сухе повітря"],"first_aid_steps":["Полити помірно"],"follow_up_advice":"Оглянути через 3 дні"}"""
                } else {
                    """{"is_plant":true,"name_uk":"Фікус","name_latin":"Ficus","confidence":"HIGH","light_level":"INDIRECT","default_check_interval_days":7}"""
                }
            },
            countChatTokens = { _, _, bmp -> if (bmp != null) 1510 else 390 },
            chatBitmapDecoder = { file -> allocateJvmBitmapForValidJpeg(file) }
        )

        // 1. Генерація картки рослини
        val cardRes = service.generatePlantCareCard("Алое")
        assertTrue(cardRes is GeneratePlantResult.Success)

        // 2. Розпізнавання рослини за фото
        val sampleFile = createGalleryJpeg("identify.jpg", 800, 600)
        val idRes = service.identifyPlantFromPhoto(sampleFile, decoder = { allocateJvmBitmapForValidJpeg(it) })
        assertTrue(idRes is IdentifyPlantResult.Success)

        // 3. Фото-діагностика здоров'я
        val diagRes = service.diagnosePlantHealth(sampleFile, plantDao.plants[1L]!!, decoder = { allocateJvmBitmapForValidJpeg(it) })
        assertTrue(diagRes is DiagnosePlantHealthResult.Success)

        // 4. Підрахунок токенів та калькулятор тайлів
        val prompt = PlantChatContextBuilder.buildPrompt(plantDao.plants[1L]!!, emptyList(), emptyList(), "Питання", "uk", hasCurrentPhoto = true)
        val dummyBmp = allocateJvmBitmapForValidJpeg(sampleFile)
        assertEquals(390, service.countPlantChatTokens(prompt, bitmap = null))
        assertEquals(1510, service.countPlantChatTokens(prompt, bitmap = dummyBmp))
        assertEquals(1032, PlantChatTokenEstimator.estimateImageTokens(1536, 1152)) // 2x2 тайли по 258 токенів
        assertEquals(258, PlantChatTokenEstimator.estimateImageTokens(384, 384)) // <= 384 px = 1 тайл (258 токенів)

        // Розмежування фактичних серверних usageMetadata та приблизної оцінки PlantChatTokenEstimator
        val usageFromSdk = PlantChatTokenEstimator.buildUsage(
            prompt = prompt,
            replyText = "Відповідь",
            hasPhoto = true,
            sdkPromptTokens = 1400,
            sdkOutputTokens = 35,
            sdkTotalTokens = 1435,
            precountedTokens = 1400
        )
        assertFalse("When SDK usageMetadata is present, isEstimatedFallback must be false", usageFromSdk.isEstimatedFallback)
        assertEquals(1400, usageFromSdk.promptTokens)
        assertEquals(1435, usageFromSdk.totalTokens)

        val usageEstimatedFallback = PlantChatTokenEstimator.buildUsage(
            prompt = prompt,
            replyText = "Відповідь",
            hasPhoto = true,
            sdkPromptTokens = null,
            sdkOutputTokens = null,
            sdkTotalTokens = null,
            precountedTokens = null
        )
        assertTrue("When SDK usageMetadata is absent, isEstimatedFallback must be true", usageEstimatedFallback.isEstimatedFallback)
        assertTrue(usageEstimatedFallback.approximatePhotoRequestTokens > 0)
    }

    // 21. Сувора валідація currentMessageId: всі 8 детермінованих перевірок життєвого циклу повідомлення
    @Test
    fun `test 21 - strict currentMessageId validation enforces existence plant ownership USER role and SENDING status`() = runBlocking {
        val repo = createRepository()
        val src = createGalleryJpeg("validation_test.jpg", 1200, 900)

        // 1) currentMessageId вказує на видалене або неіснуюче повідомлення — Gemini не викликається
        val deletedMsgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Буде видалено", status = MessageStatus.SENDING)
        )
        repo.clearChatHistory(1L)
        capturedCalls.clear()

        val resDeleted = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Буде видалено",
            language = "uk",
            currentMessageId = deletedMsgId
        )
        assertTrue("Deleted messageId must be rejected", resDeleted is PlantChatResult.ServiceError)
        assertTrue((resDeleted as PlantChatResult.ServiceError).message.contains("не знайдено або його було видалено"))
        assertEquals("Gemini must NOT be called for deleted message", 0, capturedCalls.size)

        // 2) currentMessageId належить іншій рослині (plantId = 2L при виклику для plantId = 1L) — виклик відхиляється
        val plant2MsgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 2L, role = MessageRole.USER, content = "Питання рослини 2", status = MessageStatus.SENDING)
        )
        val resWrongPlant = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Питання рослини 2",
            language = "uk",
            currentMessageId = plant2MsgId
        )
        assertTrue("Cross-plant messageId must be rejected", resWrongPlant is PlantChatResult.ServiceError)
        assertTrue((resWrongPlant as PlantChatResult.ServiceError).message.contains("не належить обраній рослині"))
        assertEquals("Gemini must NOT be called for wrong plant message", 0, capturedCalls.size)

        // 3) currentMessageId вказує на повідомлення з роллю MODEL — виклик відхиляється
        val modelMsgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.MODEL, content = "Відповідь моделі", status = MessageStatus.SENDING)
        )
        val resModelRole = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Відповідь моделі",
            language = "uk",
            currentMessageId = modelMsgId
        )
        assertTrue("MODEL role messageId must be rejected", resModelRole is PlantChatResult.ServiceError)
        assertTrue((resModelRole as PlantChatResult.ServiceError).message.contains("USER"))
        assertEquals("Gemini must NOT be called for MODEL message", 0, capturedCalls.size)

        // 4) currentMessageId вказує на USER зі статусом SENT (або ERROR без процедури Retry) — повтор без Retry відхиляється
        val sentUserMsgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Вже надіслане питання", status = MessageStatus.SENT)
        )
        val resAlreadySent = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Вже надіслане питання",
            language = "uk",
            currentMessageId = sentUserMsgId
        )
        assertTrue("USER message with SENT status must be rejected", resAlreadySent is PlantChatResult.ServiceError)
        assertTrue((resAlreadySent as PlantChatResult.ServiceError).message.contains("неприпустимий для відправки статус"))
        assertEquals("Gemini must NOT be called for already SENT message", 0, capturedCalls.size)

        val errorUserMsgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Помилкове без Retry", status = MessageStatus.ERROR)
        )
        val resErrorWithoutRetry = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Помилкове без Retry",
            language = "uk",
            currentMessageId = errorUserMsgId
        )
        assertTrue("USER message with ERROR status without beginChatMessageRetry must be rejected", resErrorWithoutRetry is PlantChatResult.ServiceError)
        assertEquals("Gemini must NOT be called for ERROR message without Retry", 0, capturedCalls.size)

        // 5) USER SENDING — текстовий запит працює
        val validTextMsgId = repo.insertChatMessage(
            ChatMessageEntity(plantId = 1L, role = MessageRole.USER, content = "Валідний текстовий запит", status = MessageStatus.SENDING)
        )
        val resValidText = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Валідний текстовий запит",
            language = "uk",
            currentMessageId = validTextMsgId
        )
        assertTrue("Valid USER SENDING text request must succeed", resValidText is PlantChatResult.Success)
        assertEquals(1, capturedCalls.size)
        assertFalse(capturedCalls.last().bitmapProvided)

        // 6) USER SENDING із фотографією — мультимодальний запит працює
        val validPhotoSaved = repo.saveUserMessageWithPhoto(1L, "Валідний фото-запит", src).getOrThrow()
        assertEquals(MessageRole.USER, validPhotoSaved.message.role)
        assertEquals(MessageStatus.SENDING, validPhotoSaved.message.status)
        val resValidPhoto = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Валідний фото-запит",
            language = "uk",
            currentMessageId = validPhotoSaved.message.id
        )
        assertTrue("Valid USER SENDING photo request must succeed", resValidPhoto is PlantChatResult.Success)
        assertEquals(2, capturedCalls.size)
        assertTrue(capturedCalls.last().bitmapProvided)

        // 7) USER ERROR після успішного beginChatMessageRetry переходить у SENDING і повторно надсилається з тим самим JPEG
        val savedPhotoPath = validPhotoSaved.primaryPhoto!!.filePath
        val savedPhotoMd5 = calculateMd5(File(savedPhotoPath))
        repo.updateChatMessageStatus(validPhotoSaved.message.id, MessageStatus.ERROR, "Тимчасовий збій")

        // Без beginChatMessageRetry повтор відхиляється:
        val rejectedBeforeRetry = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Валідний фото-запит",
            language = "uk",
            currentMessageId = validPhotoSaved.message.id
        )
        assertTrue(rejectedBeforeRetry is PlantChatResult.ServiceError)
        assertEquals(2, capturedCalls.size)

        // Після beginChatMessageRetry статус переходить у SENDING і запит успішно виконується з тим самим JPEG:
        assertTrue(repo.beginChatMessageRetry(validPhotoSaved.message.id, 1L))
        assertEquals(MessageStatus.SENDING, repo.getChatMessageById(validPhotoSaved.message.id)?.status)
        val resAfterRetry = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Валідний фото-запит",
            language = "uk",
            currentMessageId = validPhotoSaved.message.id
        )
        assertTrue("After beginChatMessageRetry, request must succeed", resAfterRetry is PlantChatResult.Success)
        assertEquals(3, capturedCalls.size)
        assertTrue(capturedCalls.last().bitmapProvided)
        assertEquals("Same JPEG file must be reused without modification", savedPhotoMd5, calculateMd5(File(savedPhotoPath)))

        // 8) currentMessageId == null — збережена попередня поведінка текстового чату без прив'язки до збереженої репліки
        val resLegacyNullId = repo.sendPlantChatMessage(
            plantId = 1L,
            userQuestion = "Запит без currentMessageId",
            language = "uk",
            currentMessageId = null
        )
        assertTrue("Null currentMessageId text request must remain supported", resLegacyNullId is PlantChatResult.Success)
        assertEquals(4, capturedCalls.size)
        assertFalse(capturedCalls.last().bitmapProvided)
    }
}
