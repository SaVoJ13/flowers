package com.flowers.app.data.repository

import android.content.Context
import com.flowers.app.data.content.CodeTexts
import com.flowers.app.data.content.ContentLanguage
import com.flowers.app.data.content.ContentLocalizer
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.backup.RecoverySafeModeException
import com.flowers.app.data.image.ChatPhotoAvailability
import com.flowers.app.data.image.ChatPhotoException
import com.flowers.app.data.image.ChatPhotoManager
import com.flowers.app.data.image.ImageSource
import com.flowers.app.data.image.OrphanCleanupReport
import com.flowers.app.data.local.dao.CareEventDao
import com.flowers.app.data.local.dao.CarePodDao
import com.flowers.app.data.local.dao.CatalogDao
import com.flowers.app.data.local.dao.ChatAttachmentDao
import com.flowers.app.data.local.dao.ChatMessageDao
import com.flowers.app.data.local.dao.PlantDao
import com.flowers.app.data.local.RecoveryPlanStore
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
import com.flowers.app.data.remote.AndroidNetworkChecker
import com.flowers.app.data.remote.DiagnosePlantHealthResult
import com.flowers.app.data.remote.GeminiPlantService
import com.flowers.app.data.remote.GeneratePlantResult
import com.flowers.app.data.remote.IdentifyPlantResult
import com.flowers.app.domain.PlantChatContextBuilder
import com.flowers.app.domain.lia.LiaMoment
import com.flowers.app.domain.ReminderCalculator
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private const val MOMENT_DECLINES_PREFS = "lia_moment_declines"
private const val MAX_MOMENT_DECLINES = 30

class FlowersRepositoryImpl(
    private val plantDao: PlantDao,
    private val careEventDao: CareEventDao,
    private val catalogDao: CatalogDao,
    private val carePodDao: CarePodDao,
    private val context: Context,
    private val chatMessageDao: ChatMessageDao? = null,
    private val geminiPlantService: GeminiPlantService = GeminiPlantService(
        catalogDao = catalogDao,
        carePodDao = carePodDao,
        networkChecker = AndroidNetworkChecker(context),
        languageProvider = { com.flowers.app.ui.settings.AppLanguageManager.getActiveLanguageTag(context) }
    ),
    private val chatAttachmentDao: ChatAttachmentDao? = null,
    private val chatPhotoManager: ChatPhotoManager = ChatPhotoManager(
        filesDir = runCatching { context.applicationContext?.filesDir ?: context.filesDir }.getOrNull()
            ?: File(System.getProperty("java.io.tmpdir"), "flowers_fallback_files")
    ),
    private val transactionRunner: (suspend (suspend () -> Unit) -> Unit)? = null,
    private val backupLock: BackupRestoreLock = BackupRestoreLock.global,
    private val recoveryPlanStore: RecoveryPlanStore? = null,
    private val dossierStore: com.flowers.app.data.local.PlantDossierStore? = null
) : FlowersRepository {
    suspend fun sendLiaConversation(prompt: com.flowers.app.domain.PlantChatPrompt, photo: java.io.File? = null):
        com.flowers.app.data.remote.PlantChatResult = geminiPlantService.sendPlantChatMessage(prompt, imageFile = photo)

    private val liaPlantCards by lazy {
        runCatching {
            fun read(name: String) = context.assets.open("catalog/$name").bufferedReader().use { it.readText() }
            val batches = com.google.gson.JsonParser.parseString(read("manifest.json")).asJsonObject.getAsJsonArray("batches")
            com.flowers.app.domain.lia.LiaPlantCards(batches.map { read("${it.asString}.json") })
        }.getOrNull()
    }

    /** Довідка з карток для названих рослин; порожня, якщо жодної не впізнано чи картки не прочитались. */
    fun liaReference(
        primary: List<String>,
        language: String,
        earlier: List<String> = emptyList(),
        garden: List<Pair<String, String>> = emptyList()
    ): String = runCatching { liaPlantCards?.reference(primary, language, earlier, garden) }.getOrNull().orEmpty()

    override val userPreferences: UserPreferences by lazy { UserPreferences(context) }
    private val cachedSymptomTrees = java.util.concurrent.ConcurrentHashMap<String, SymptomTreeRoot>()
    private val localizer = ContentLocalizer(
        readAsset = { path -> context.assets.open(path).bufferedReader().use { it.readText() } },
        language = { com.flowers.app.ui.settings.AppLanguageManager.getActiveLanguageTag(context) }
    )

    override fun contentLanguage(): String = localizer.language()

    private fun Flow<List<CatalogPlantEntity>>.localizedPlants() =
        combine(this, ContentLanguage.changes) { plants, _ -> localizer.plants(plants) }

    private fun Flow<List<CarePodEntity>>.localizedPods() =
        combine(this, ContentLanguage.changes) { pods, _ -> pods.map(localizer::pod) }

    init {
        CoroutineScope(Dispatchers.IO).launch {
            ensurePopulated()
        }
    }

    private suspend fun ensurePopulated() {
        try {
            backupLock.withOperationLock {
                if (backupLock.isRecoveryBlocked()) {
                    return@withOperationLock
                }
                if (catalogDao.count() == 0) {
                    val catalogJson = context.assets.open("content/PLANT_CATALOG.json")
                        .bufferedReader().use { it.readText() }
                    val catalogType = object : TypeToken<List<CatalogPlantEntity>>() {}.type
                    val catalogList: List<CatalogPlantEntity> = Gson().fromJson(catalogJson, catalogType)
                    catalogDao.insertAll(catalogList)
                }
                if (carePodDao.count() == 0) {
                    val podsJson = context.assets.open("content/CARE_PODS.json")
                        .bufferedReader().use { it.readText() }
                    val podsType = object : TypeToken<List<CarePodEntity>>() {}.type
                    val podsList: List<CarePodEntity> = Gson().fromJson(podsJson, podsType)
                    carePodDao.insertAll(podsList)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("FlowersRepository", "Failed to populate catalog/pods", e)
        }
    }

    override fun getAllActivePlants(): Flow<List<PlantEntity>> = plantDao.getAllActivePlants()

    override fun getPlantsDueForCheck(endOfDayTimestamp: Long): Flow<List<PlantEntity>> =
        plantDao.getPlantsDueForCheck(endOfDayTimestamp)

    override suspend fun getPlantById(plantId: Long): PlantEntity? = plantDao.getPlantById(plantId)

    override fun getPlantFlowById(plantId: Long): Flow<PlantEntity?> = plantDao.getPlantFlowById(plantId)

    override suspend fun insertPlant(plant: PlantEntity): Long = backupLock.withWriteLock {
        val id = plantDao.insertPlant(plant)
        if (id > 0L) {
            deletedPlantIds.remove(id)
        }
        id
    }

    override suspend fun updatePlant(plant: PlantEntity) = backupLock.withWriteLock {
        plantDao.updatePlant(plant)
    }

    override suspend fun deletePlant(plant: PlantEntity) = withContext(Dispatchers.IO) {
        backupLock.withWriteLock {
            val plantId = plant.id
            val mutex = getPlantMutex(plantId)
            val filePaths = mutex.withLock {
                deletedPlantIds.add(plantId)
                val paths = runCatching { chatAttachmentDao?.getAllFilePathsForPlant(plantId) }.getOrNull().orEmpty()
                chatMessageDao?.deleteAllForPlant(plantId)
                plantDao.deletePlant(plant)
                paths
            }
            for (path in filePaths) {
                chatPhotoManager.deletePhotoForPlant(plantId, path)
            }
            chatPhotoManager.deleteAllPhotosForPlant(plantId)
            runCatching { dossierStore?.deleteForPlant(plantId) }
            runCatching { recoveryPlanStore?.deletePlansForPlant(plantId) }
            runCatching { momentDeclines.edit().remove(declinesKey(plantId)).apply() }
            Unit
        }
    }

    override fun getEventsForPlant(plantId: Long): Flow<List<CareEventEntity>> =
        careEventDao.getEventsForPlant(plantId)

    override suspend fun getLastWateringEvent(plantId: Long): CareEventEntity? =
        careEventDao.getLastWateringEvent(plantId)

    private val momentJournal by lazy { MomentJournal(careEventDao, plantDao, backupLock) }

    override suspend fun saveMoment(plantId: Long, text: String): Long? = momentJournal.save(plantId, text)
    override suspend fun editMoment(momentId: Long, text: String): Boolean = momentJournal.edit(momentId, text)
    override suspend fun deleteMoment(momentId: Long): Boolean = momentJournal.delete(momentId)

    private val momentDeclines by lazy { context.getSharedPreferences(MOMENT_DECLINES_PREFS, Context.MODE_PRIVATE) }
    private fun declinesKey(plantId: Long) = "plant_$plantId"
    private fun readDeclines(plantId: Long): List<String> =
        momentDeclines.getString(declinesKey(plantId), null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    override suspend fun isMomentDeclined(plantId: Long, text: String): Boolean = withContext(Dispatchers.IO) {
        val key = LiaMoment.sameKey(text) ?: return@withContext false
        runCatching { readDeclines(plantId).any { LiaMoment.sameFact(it, key) } }.getOrDefault(false)
    }

    override suspend fun rememberDeclinedMoment(plantId: Long, text: String) = withContext(Dispatchers.IO) {
        val key = LiaMoment.sameKey(text) ?: return@withContext
        runCatching {
            val list = (readDeclines(plantId) - key + key).takeLast(MAX_MOMENT_DECLINES)
            momentDeclines.edit().putString(declinesKey(plantId), list.joinToString("\n")).apply()
        }
        Unit
    }

    override suspend fun logCareEvent(event: CareEventEntity): Long = backupLock.withWriteLock {
        careEventDao.insertEvent(event)
    }

    override fun getAllCatalogPlants(): Flow<List<CatalogPlantEntity>> =
        catalogDao.getAllCatalogPlants().localizedPlants()

    override fun searchCatalog(query: String): Flow<List<CatalogPlantEntity>> =
        catalogDao.getAllCatalogPlants().localizedPlants().map { plants ->
            val trimmed = query.trim()
            if (trimmed.isBlank()) plants
            else plants.filter { plant ->
                plant.nameUk.contains(trimmed, ignoreCase = true) ||
                plant.nameLatin.contains(trimmed, ignoreCase = true) ||
                plant.popularName.contains(trimmed, ignoreCase = true)
            }
        }

    override suspend fun getCatalogPlantById(speciesId: String): CatalogPlantEntity? =
        catalogDao.getCatalogPlantById(speciesId)?.let(localizer::plant)

    override fun getPodsForSpecies(speciesId: String): Flow<List<CarePodEntity>> =
        carePodDao.getPodsForSpecies(speciesId).localizedPods()

    override fun getGeneralPods(): Flow<List<CarePodEntity>> =
        carePodDao.getGeneralPods().localizedPods()

    override suspend fun getSymptomTree(): SymptomTreeRoot = withContext(Dispatchers.IO) {
        val language = localizer.language()
        cachedSymptomTrees[language] ?: run {
            val json = context.assets.open(localizer.symptomTreeAsset(language))
                .bufferedReader().use { it.readText() }
            val tree = Gson().fromJson(json, SymptomTreeRoot::class.java)
            cachedSymptomTrees[language] = tree
            tree
        }
    }

    override suspend fun performWatering(plant: PlantEntity, notes: String?) {
        backupLock.withWriteLock {
            plantDao.applyWatering(plant.id, System.currentTimeMillis(), notes ?: CodeTexts.of(contentLanguage()).watered)
        }
    }

    override suspend fun snoozePlant(plant: PlantEntity, days: Int) {
        backupLock.withWriteLock {
            plantDao.applySnooze(plant.id, days, System.currentTimeMillis(), CodeTexts.of(contentLanguage()).snoozed(days))
        }
    }

    override suspend fun skipPlant(plant: PlantEntity) {
        backupLock.withWriteLock {
            plantDao.applySkip(plant.id, System.currentTimeMillis(), CodeTexts.of(contentLanguage()).skipped)
        }
    }
    override suspend fun generatePlantWithAi(plantQuery: String): GeneratePlantResult {
        return geminiPlantService.generatePlantCareCard(
            plantQuery = plantQuery
        )
    }

    override suspend fun identifyPlantFromPhoto(imageFile: File): IdentifyPlantResult {
        return geminiPlantService.identifyPlantFromPhoto(imageFile)
    }

    override suspend fun diagnosePlantHealth(imageFile: File, plant: PlantEntity): DiagnosePlantHealthResult {
        val lastWatering = careEventDao.getLastWateringEvent(plant.id)
        return geminiPlantService.diagnosePlantHealth(imageFile, plant, lastWatering?.timestamp)
    }

    private val activeSendingCounters = java.util.concurrent.ConcurrentHashMap<Long, java.util.concurrent.atomic.AtomicInteger>()
    private val plantMutexes = java.util.concurrent.ConcurrentHashMap<Long, Mutex>()
    private val deletedPlantIds = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()

    /**
     * Базу замінено (відновлення копії): номери рослин у ній можуть збігатися з видаленими раніше,
     * тож позначки видалення з попередньої бази більше не чинні.
     */
    fun onDatabaseReplaced() = deletedPlantIds.clear()

    /** Тестовий хук для детермінованої перевірки конкурентності між очищенням Room та видаленням файлів у clearChatHistory. */
    internal var onAfterClearDbBeforeFileDelete: (suspend (Long) -> Unit)? = null

    private fun getPlantMutex(plantId: Long): Mutex {
        return plantMutexes.computeIfAbsent(plantId) { Mutex() }
    }

    private fun pathsReferToSameFile(pathA: String, pathB: String): Boolean {
        if (pathA == pathB) return true
        val canonicalA = runCatching { File(pathA).canonicalPath }.getOrNull() ?: pathA
        val canonicalB = runCatching { File(pathB).canonicalPath }.getOrNull() ?: pathB
        return canonicalA == canonicalB
    }

    override fun isPlantChatSending(plantId: Long): Boolean {
        return (activeSendingCounters[plantId]?.get() ?: 0) > 0
    }

    override suspend fun <T> withChatSending(plantId: Long, block: suspend () -> T): T {
        val mutex = getPlantMutex(plantId)
        mutex.withLock {
            activeSendingCounters.compute(plantId) { _, existing ->
                (existing ?: java.util.concurrent.atomic.AtomicInteger(0)).apply { incrementAndGet() }
            }
        }
        try {
            return block()
        } finally {
            withContext(NonCancellable) {
                mutex.withLock {
                    activeSendingCounters.computeIfPresent(plantId) { _, counter ->
                        if (counter.decrementAndGet() <= 0) null else counter
                    }
                }
            }
        }
    }

    override fun getChatMessages(plantId: Long): Flow<List<ChatMessageEntity>> {
        return chatMessageDao?.observeMessages(plantId) ?: flowOf(emptyList())
    }

    override fun getChatMessagesWithAttachments(plantId: Long): Flow<List<ChatMessageWithAttachments>> {
        return chatMessageDao?.observeMessagesWithAttachments(plantId) ?: flowOf(emptyList())
    }

    override suspend fun getChatMessageById(messageId: Long): ChatMessageEntity? {
        return chatMessageDao?.getById(messageId)
    }

    override suspend fun getChatAttachmentForMessage(messageId: Long): ChatAttachmentEntity? {
        return chatAttachmentDao?.getAttachmentForMessage(messageId)
    }

    override suspend fun insertChatMessage(message: ChatMessageEntity): Long = backupLock.withWriteLock {
        val mutex = getPlantMutex(message.plantId)
        mutex.withLock {
            if (deletedPlantIds.contains(message.plantId)) {
                return@withLock -1L
            }
            chatMessageDao?.insertMessage(message) ?: -1L
        }
    }

    /**
     * Двофазне атомарне збереження повідомлення користувача з фотографією (TASK-056 / PR №44):
     * 1. Вимагає наявності справжнього транзакційного механізму [transactionRunner] (у production — `database.withTransaction`).
     *    Якщо транзакційний механізм недоступний, повертає контрольовану помилку без модифікації існуючих повідомлень чи файлів.
     * 2. Фаза 1: обробка та атомарне збереження JPEG через [ChatPhotoManager] у `filesDir/chat_photos/plant_<plantId>/`
     *    із негайною реєстрацією в `inFlightSavingFiles`.
     * 3. Фаза 2: створення записів [ChatMessageEntity] та [ChatAttachmentEntity] у транзакції Room.
     * 4. Якщо транзакція Room завершується помилкою, скасовується або рослину було видалено — транзакція БД
     *    відкочує лише поточну вставку (зберігаючи всю попередню історію чату), а щойно створений JPEG негайно видаляється.
     */
    override suspend fun saveUserMessageWithPhoto(
        plantId: Long,
        content: String,
        photoSource: ImageSource,
        timestamp: Long
    ): Result<ChatMessageWithAttachments> = withContext(Dispatchers.IO) {
        try {
            backupLock.withWriteLock {
                saveUserMessageWithPhotoLocked(plantId, content, photoSource, timestamp)
            }
        } catch (e: RecoverySafeModeException) {
            Result.failure(e)
        }
    }

    private suspend fun saveUserMessageWithPhotoLocked(
        plantId: Long,
        content: String,
        photoSource: ImageSource,
        timestamp: Long
    ): Result<ChatMessageWithAttachments> {
        return if (plantId <= 0L) {
            Result.failure(
                ChatPhotoException.SecurityViolation("Некоректний ідентифікатор рослини: $plantId")
            )
        } else {
            saveUserMessageWithPhotoValidated(plantId, content, photoSource, timestamp)
        }
    }

    private suspend fun saveUserMessageWithPhotoValidated(
        plantId: Long,
        content: String,
        photoSource: ImageSource,
        timestamp: Long
    ): Result<ChatMessageWithAttachments> {

        val runner = transactionRunner
            ?: return Result.failure(
                ChatPhotoException.DatabaseFailure(
                    "Транзакційний механізм Room недоступний: збереження фото-повідомлення відхилено для захисту історії чату"
                )
            )

        val msgDao = chatMessageDao
        val attDao = chatAttachmentDao
        if (msgDao == null || attDao == null) {
            return Result.failure(
                ChatPhotoException.DatabaseFailure("DAO чату або вкладень не ініціалізовано")
            )
        }

        val mutex = getPlantMutex(plantId)
        val plantExistsInitially = mutex.withLock {
            !deletedPlantIds.contains(plantId) && plantDao.getPlantById(plantId) != null
        }
        if (!plantExistsInitially) {
            return Result.failure(
                ChatPhotoException.PlantNotFound("Рослину з ID $plantId не знайдено або вона була видалена")
            )
        }

        // Фаза 1: обробка зображення та атомарне збереження постійного JPEG з миттєвою позначкою in-flight
        val savedPhoto = chatPhotoManager.saveChatPhoto(
            plantId = plantId,
            source = photoSource,
            registerInFlight = true
        ).getOrElse { err ->
            return Result.failure(err)
        }

        return try {
            // Фаза 2: короткочасна критична секція під м'ютексом рослини та транзакція Room
            mutex.withLock {
                if (deletedPlantIds.contains(plantId) || plantDao.getPlantById(plantId) == null) {
                    chatPhotoManager.markInFlightSaveEnd(savedPhoto.canonicalPath)
                    chatPhotoManager.deletePhotoForPlant(plantId, savedPhoto.canonicalPath)
                    return@withLock Result.failure(
                        ChatPhotoException.PlantNotFound("Рослину з ID $plantId було видалено під час збереження фото")
                    )
                }

                // Не створюємо запис про вкладення, якщо постійний файл не збережений або недоступний
                if (!chatPhotoManager.isPhotoAvailable(savedPhoto.canonicalPath, expectedPlantId = plantId)) {
                    chatPhotoManager.markInFlightSaveEnd(savedPhoto.canonicalPath)
                    return@withLock Result.failure(
                        ChatPhotoException.PhotoMissing("Постійний файл фотографії відсутній на диску перед записом у Room")
                    )
                }

                var createdMessage: ChatMessageEntity? = null
                var createdAttachment: ChatAttachmentEntity? = null

                runner {
                    val userMsg = ChatMessageEntity(
                        plantId = plantId,
                        role = MessageRole.USER,
                        content = content,
                        status = MessageStatus.SENDING,
                        timestamp = timestamp
                    )
                    val msgId = msgDao.insertMessage(userMsg)
                    if (msgId <= 0L) {
                        throw ChatPhotoException.DatabaseFailure("Не вдалося створити повідомлення в Room")
                    }
                    createdMessage = userMsg.copy(id = msgId)

                    val attachment = ChatAttachmentEntity(
                        messageId = msgId,
                        filePath = savedPhoto.canonicalPath,
                        mimeType = savedPhoto.mimeType,
                        fileSizeBytes = savedPhoto.fileSizeBytes,
                        width = savedPhoto.width,
                        height = savedPhoto.height,
                        createdAt = savedPhoto.createdAt
                    )
                    val attId = attDao.insertAttachment(attachment)
                    if (attId <= 0L) {
                        throw ChatPhotoException.DatabaseFailure("Не вдалося створити запис вкладення в Room")
                    }
                    createdAttachment = attachment.copy(id = attId)
                }

                Result.success(
                    ChatMessageWithAttachments(
                        message = createdMessage!!,
                        attachments = listOf(createdAttachment!!)
                    )
                )
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                chatPhotoManager.markInFlightSaveEnd(savedPhoto.canonicalPath)
                chatPhotoManager.deletePhotoForPlant(plantId, savedPhoto.canonicalPath)
            }
            throw e
        } catch (t: Throwable) {
            // При помилці транзакції Room негайно видаляємо ЛИШЕ щойно створений файл без жодного впливу на стару історію
            withContext(NonCancellable) {
                chatPhotoManager.markInFlightSaveEnd(savedPhoto.canonicalPath)
                chatPhotoManager.deletePhotoForPlant(plantId, savedPhoto.canonicalPath)
            }
            val mapped = if (t is ChatPhotoException) {
                t
            } else {
                ChatPhotoException.DatabaseFailure(
                    "Помилка транзакції Room після запису JPEG: ${t.message}",
                    t
                )
            }
            Result.failure(mapped)
        } finally {
            chatPhotoManager.markInFlightSaveEnd(savedPhoto.canonicalPath)
        }
    }

    override suspend fun saveUserMessageWithPhoto(
        plantId: Long,
        content: String,
        sourceFile: File,
        timestamp: Long
    ): Result<ChatMessageWithAttachments> {
        return saveUserMessageWithPhoto(plantId, content, ImageSource.FromFile(sourceFile), timestamp)
    }

    override fun checkChatPhotoAvailability(
        filePath: String,
        expectedPlantId: Long?
    ): ChatPhotoAvailability {
        return chatPhotoManager.checkPhotoAvailability(filePath, expectedPlantId)
    }

    override fun getSavedChatPhotoFile(
        filePath: String,
        expectedPlantId: Long?
    ): Result<File> {
        return chatPhotoManager.getSavedPhotoFile(filePath, expectedPlantId)
    }

    override suspend fun <T> withChatPhotoInUse(
        filePath: String,
        expectedPlantId: Long?,
        block: suspend (File) -> T
    ): T {
        return chatPhotoManager.withPhotoInUse(filePath, expectedPlantId, block)
    }

    override suspend fun cleanupOrphanChatPhotos(): OrphanCleanupReport = withContext(Dispatchers.IO) {
        backupLock.withOperationLock {
            if (backupLock.isRecoveryBlocked()) {
                return@withOperationLock OrphanCleanupReport()
            }
            chatPhotoManager.cleanupOrphanFiles(
                fetchStoredPaths = {
                    chatAttachmentDao?.getAllStoredAttachmentPaths()?.toSet() ?: emptySet()
                },
                isPlantActive = { plantId ->
                    isPlantChatSending(plantId)
                }
            )
        }
    }

    override suspend fun retryPendingChatPhotoDeletions(): Int = withContext(Dispatchers.IO) {
        backupLock.withOperationLock {
            if (backupLock.isRecoveryBlocked()) {
                return@withOperationLock 0
            }
            chatPhotoManager.retryPendingDeletions(
                fetchStoredPaths = {
                    chatAttachmentDao?.getAllStoredAttachmentPaths()?.toSet() ?: emptySet()
                }
            )
        }
    }

    override suspend fun updateChatMessageStatus(
        messageId: Long,
        status: MessageStatus,
        errorMessage: String?
    ): Boolean = backupLock.withWriteLock {
        val rows = chatMessageDao?.updateStatus(messageId, status, errorMessage) ?: 0
        rows > 0
    }

    override suspend fun saveAssistantResponse(
        userMessageId: Long,
        modelMessage: ChatMessageEntity
    ): Long = backupLock.withWriteLock {
        val mutex = getPlantMutex(modelMessage.plantId)
        mutex.withLock {
            if (deletedPlantIds.contains(modelMessage.plantId)) {
                return@withLock -1L
            }
            chatMessageDao?.saveAssistantResponse(userMessageId, modelMessage) ?: -1L
        }
    }

    override suspend fun beginChatMessageRetry(messageId: Long, plantId: Long): Boolean = backupLock.withWriteLock {
        val rows = chatMessageDao?.beginRetryForPlant(messageId, plantId) ?: 0
        rows > 0
    }

    override suspend fun clearChatHistory(plantId: Long): Int = withContext(Dispatchers.IO) {
        val mutex = getPlantMutex(plantId)
        val (deletedRows, filePathsToDelete) = backupLock.withWriteLock {
            mutex.withLock {
                val paths = runCatching { chatAttachmentDao?.getAllFilePathsForPlant(plantId) }
                    .getOrNull()
                    .orEmpty()
                    .distinct()
                val rows = chatMessageDao?.deleteAllForPlant(plantId) ?: 0
                Pair(rows, paths)
            }
        }

        onAfterClearDbBeforeFileDelete?.invoke(plantId)

        // Видаляємо ВИКЛЮЧНО ті файли, які належали очищеним записам історії і не прив'язані до нових повідомлень у Room.
        // Безумовний deleteAllPhotosForPlant тут НЕ викликається, щоб не видалити фото нових повідомлень,
        // створених після завершення транзакції очищення Room.
        for (path in filePathsToDelete) {
            backupLock.withWriteLock {
                val isReferencedByNewRecord = mutex.withLock {
                    val activePaths = runCatching { chatAttachmentDao?.getAllFilePathsForPlant(plantId) }
                        .getOrNull()
                        .orEmpty()
                    activePaths.any { activePath -> pathsReferToSameFile(activePath, path) }
                }
                if (!isReferencedByNewRecord) {
                    chatPhotoManager.deletePhotoForPlant(plantId, path)
                }
            }
        }
        deletedRows
    }

    override suspend fun recoverStaleSendingMessages(plantId: Long): Int = backupLock.withWriteLock {
        val mutex = getPlantMutex(plantId)
        mutex.withLock {
            if (isPlantChatSending(plantId)) {
                return@withLock 0
            }
            chatMessageDao?.markSendingAsErrorForPlant(
                plantId,
                "Запит перервано через перезапуск застосунку"
            ) ?: 0
        }
    }

    override suspend fun sendPlantChatMessage(
        plantId: Long,
        userQuestion: String,
        language: String,
        currentMessageId: Long?
    ): com.flowers.app.data.remote.PlantChatResult = withContext(Dispatchers.IO) {
        val mutex = getPlantMutex(plantId)
        mutex.withLock {
            activeSendingCounters.compute(plantId) { _, existing ->
                (existing ?: java.util.concurrent.atomic.AtomicInteger(0)).apply { incrementAndGet() }
            }
        }
        try {
            if (deletedPlantIds.contains(plantId)) {
                return@withContext com.flowers.app.data.remote.PlantChatResult.ServiceError(
                    "Рослину з ID $plantId не знайдено."
                )
            }

            // 1. Сувора валідація currentMessageId (якщо передано) та визначення вкладення через ChatAttachmentDao:
            // Якщо currentMessageId != null, до виклику Gemini обов'язково перевіряємо:
            // - повідомлення фізично існує в Room (не видалене);
            // - повідомлення належить саме переданому plantId;
            // - роль повідомлення — MessageRole.USER (не MODEL);
            // - статус повідомлення — MessageStatus.SENDING (вже надіслані SENT або ERROR без процедури Retry відхиляються).
            // Якщо currentMessageId == null, зберігається сумісність із текстовими викликами без прив'язки до збереженої репліки.
            var verifiedAttachment: ChatAttachmentEntity? = null
            if (currentMessageId != null) {
                val msgDao = chatMessageDao
                    ?: return@withContext com.flowers.app.data.remote.PlantChatResult.ServiceError(
                        "DAO повідомлень чату не ініціалізовано."
                    )

                val currentMsg = msgDao.getById(currentMessageId)
                    ?: return@withContext com.flowers.app.data.remote.PlantChatResult.ServiceError(
                        "Повідомлення з ID $currentMessageId не знайдено або його було видалено."
                    )

                if (currentMsg.plantId != plantId) {
                    return@withContext com.flowers.app.data.remote.PlantChatResult.ServiceError(
                        "Повідомлення не належить обраній рослині."
                    )
                }

                if (currentMsg.role != MessageRole.USER) {
                    return@withContext com.flowers.app.data.remote.PlantChatResult.ServiceError(
                        "Надсилати до ШІ дозволено лише повідомлення користувача (USER)."
                    )
                }

                if (currentMsg.status != MessageStatus.SENDING) {
                    return@withContext com.flowers.app.data.remote.PlantChatResult.ServiceError(
                        "Повідомлення має неприпустимий для відправки статус (${currentMsg.status}). Повторна відправка можлива лише через процедуру Retry."
                    )
                }

                val candidateAttachment = chatAttachmentDao?.getAttachmentForMessage(currentMessageId)
                if (candidateAttachment != null) {
                    // Перевіряємо безпеку canonical path, належність папці plant_<plantId> та фізичну наявність JPEG
                    when (chatPhotoManager.checkPhotoAvailability(candidateAttachment.filePath, expectedPlantId = plantId)) {
                        is ChatPhotoAvailability.InvalidPath -> {
                            return@withContext com.flowers.app.data.remote.PlantChatResult.ServiceError(
                                "Некоректний або небезпечний шлях до фотографії чату."
                            )
                        }
                        is ChatPhotoAvailability.Missing -> {
                            return@withContext com.flowers.app.data.remote.PlantChatResult.ServiceError(
                                GeminiPlantService.MSG_CHAT_PHOTO_MISSING
                            )
                        }
                        is ChatPhotoAvailability.Available -> {
                            verifiedAttachment = candidateAttachment
                        }
                    }
                }
            }

            // 2. Перевірка тексту запитання:
            // Для режиму "Тільки текст" (без фото) порожній рядок заборонений;
            // Для режиму "Тільки фото" порожній рядок автоматично замінюється локалізованим запитом у PlantChatContextBuilder.
            val hasCurrentPhoto = (verifiedAttachment != null)
            if (!hasCurrentPhoto && userQuestion.isBlank()) {
                return@withContext com.flowers.app.data.remote.PlantChatResult.ServiceError(
                    "Запитання не може бути порожнім."
                )
            }

            val plant = plantDao.getPlantById(plantId)
                ?: return@withContext com.flowers.app.data.remote.PlantChatResult.ServiceError(
                    "Рослину з ID $plantId не знайдено."
                )

            val careEvents = careEventDao.getRecentEventsForPlant(
                plantId,
                limit = PlantChatContextBuilder.MAX_CARE_EVENTS
            )
            val historicalCareEvent = PlantChatContextBuilder.careEventTypeForQuestion(userQuestion)?.let { type ->
                careEvents.firstOrNull { it.eventType == type }
                    ?: careEventDao.getRecentEventsForPlant(plantId, limit = 1, eventType = type).firstOrNull()
            }
            val chatHistory = chatMessageDao?.getLastSentMessages(
                plantId,
                limit = com.flowers.app.domain.PlantChatContextBuilder.MAX_CHAT_MESSAGES
            ) ?: emptyList()

            // 3. Визначаємо, які з попередніх повідомлень історії мали фотографії, щоб додати лише текстовий маркер
            // без повторного завантаження чи відправки старих фотографій до Gemini.
            val historyMessageIds = chatHistory.map { it.id }.filter { it > 0L }
            val historyPhotoMessageIds = if (historyMessageIds.isNotEmpty() && chatAttachmentDao != null) {
                runCatching {
                    chatAttachmentDao.getAttachmentsForMessages(historyMessageIds)
                        .map { it.messageId }
                        .toSet()
                }.getOrDefault(emptySet())
            } else {
                emptySet()
            }

            val activePlan = recoveryPlanStore?.activePlanForPlant(plant.id, plant.createdAt)
            val reference = liaReference(
                primary = listOf(plant.speciesName.orEmpty(), plant.botanicalName.orEmpty(), userQuestion),
                language = language
            )
            val built = com.flowers.app.domain.PlantChatContextBuilder.buildPrompt(
                plant = plant,
                careEvents = careEvents,
                chatHistory = chatHistory,
                userQuestion = userQuestion,
                language = language,
                currentMessageId = currentMessageId,
                photoMessageIds = historyPhotoMessageIds,
                hasCurrentPhoto = hasCurrentPhoto,
                historicalCareEvent = historicalCareEvent,
                activeRecoveryPlan = activePlan,
                maxPromptChars = com.flowers.app.domain.PlantChatContextBuilder.MAX_TOTAL_PROMPT_CHARS - reference.length,
                moments = careEventDao.getMoments(plantId),
                planSummaries = careEventDao.getPlanSummaries(plantId),
                style = runCatching {
                    com.flowers.app.domain.lia.LiaStyle(userPreferences.liaShortAnswers, userPreferences.liaNoJokes)
                }.getOrDefault(com.flowers.app.domain.lia.LiaStyle()),
                otherPlants = plantDao.getAllActivePlants().firstOrNull().orEmpty(),
                dossier = dossierStore?.entries(plant.id, plant.createdAt).orEmpty(),
                removedFacts = dossierStore?.removedTexts(plant.id, plant.createdAt).orEmpty()
            )
            val prompt = if (reference.isEmpty()) built else built.copy(
                userPrompt = reference + built.userPrompt,
                combinedPrompt = "${built.systemInstruction}\n\n$reference${built.userPrompt}",
                estimatedChars = built.estimatedChars + reference.length
            )

            // 4. Виконання запиту:
            // - Тільки текст: без файлових операцій та без завантаження зображень.
            // - З фотографією: через withPhotoInUse (захист активного файла від видалення під час читання/передавання).
            val activeAttachment = verifiedAttachment
            if (activeAttachment == null) {
                geminiPlantService.sendPlantChatMessage(
                    prompt = prompt, imageFile = null, plantId = plantId, activePlan = activePlan
                )
            } else {
                try {
                    chatPhotoManager.withPhotoInUse(
                        filePath = activeAttachment.filePath,
                        expectedPlantId = plantId
                    ) { validatedPhotoFile ->
                        geminiPlantService.sendPlantChatMessage(
                            prompt = prompt,
                            imageFile = validatedPhotoFile,
                            plantId = plantId,
                            activePlan = activePlan
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: ChatPhotoException.SecurityViolation) {
                    com.flowers.app.data.remote.PlantChatResult.ServiceError(
                        "Некоректний або небезпечний шлях до фотографії чату."
                    )
                } catch (_: ChatPhotoException.PhotoMissing) {
                    com.flowers.app.data.remote.PlantChatResult.ServiceError(
                        GeminiPlantService.MSG_CHAT_PHOTO_MISSING
                    )
                }
            }
        } finally {
            withContext(NonCancellable) {
                mutex.withLock {
                    activeSendingCounters.computeIfPresent(plantId) { _, counter ->
                        if (counter.decrementAndGet() <= 0) null else counter
                    }
                }
            }
        }
    }
}
