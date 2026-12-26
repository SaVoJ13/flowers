package com.flowers.app.ui.lia

import androidx.lifecycle.SavedStateHandle
import com.flowers.app.domain.ReminderCalculator
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.CarePodEntity
import com.flowers.app.data.local.entity.CatalogPlantEntity
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.ChatMessageWithAttachments
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.model.SymptomTreeRoot
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.data.remote.AiErrorMapper
import com.flowers.app.data.remote.DiagnosePlantHealthResult
import com.flowers.app.data.remote.GeneratePlantResult
import com.flowers.app.data.remote.IdentifyPlantResult
import com.flowers.app.data.remote.PlantChatResult
import com.flowers.app.data.repository.FlowersRepository
import com.flowers.app.ui.components.ConfidenceLevel
import com.flowers.app.ui.components.LiaPresenceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class LiaViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun samplePlants(): List<PlantEntity> = listOf(
        PlantEntity(id = 1L, customName = "Орхідея", speciesName = "Phalaenopsis"),
        PlantEntity(id = 2L, customName = "Монстера", speciesName = "Monstera deliciosa")
    )

    @Test
    fun `initial load selects first plant and exposes total plant count`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        val vm = LiaViewModel(
            repository = repo,
            savedStateHandle = SavedStateHandle(),
            language = "uk",
            ioDispatcher = testDispatcher
        )
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.totalPlantCount)
        assertEquals(1L, state.selectedPlant?.id)
        assertEquals(LiaPresenceState.Idle, state.liaState)
    }

    @Test
    fun `savedStateHandle restores selectedPlantId and draftText across process death`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        val savedHandle = SavedStateHandle(
            mapOf(
                "selected_plant_id" to 2L,
                "lia_draft_text" to "Чи варто обприскувати?"
            )
        )
        val vm = LiaViewModel(
            repository = repo,
            savedStateHandle = savedHandle,
            language = "uk",
            ioDispatcher = testDispatcher
        )
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(2L, state.selectedPlant?.id)
        assertEquals("Монстера", state.selectedPlant?.customName)
        assertEquals("Чи варто обприскувати?", state.draftText)
    }

    @Test
    fun `failed local save keeps the typed draft and shows an error`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants()).apply { rejectInsert = true }
        val vm = LiaViewModel(repo, SavedStateHandle(), language = "uk", ioDispatcher = testDispatcher)
        advanceUntilIdle()

        vm.updateDraftText("Чому жовтіє листя?")
        var saved = false
        vm.sendMessage { saved = true }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("Чому жовтіє листя?", state.draftText)
        assertEquals("Не вдалося зберегти запис у базі даних. Спробуйте ще раз.", state.errorMessage)
        assertFalse(state.isSending)
        assertFalse(saved)
        assertTrue(state.messageItems.isEmpty())
    }

    @Test
    fun `sendMessage success stores model reply and computes confidence and action`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        repo.nextChatResult = PlantChatResult.Success(
            reply = "Ґрунт ще виглядає вологим. Сьогодні не поливаємо. Перевіримо знову через 2 дні."
        )
        val vm = LiaViewModel(
            repository = repo,
            savedStateHandle = SavedStateHandle(),
            language = "uk",
            ioDispatcher = testDispatcher
        )
        advanceUntilIdle()

        vm.updateDraftText("Чи треба її поливати сьогодні?")
        vm.sendMessage()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isSending)
        assertEquals("", state.draftText)
        assertEquals(LiaConnectionIssue.NONE, state.connectionIssue)
        assertEquals(2, state.messageItems.size)
        val modelMsg = state.messageItems.last().message
        assertEquals(MessageRole.MODEL, modelMsg.role)
        val insight = state.insightsByMessageId[modelMsg.id]
        assertNotNull(insight)
        assertEquals(ConfidenceLevel.HIGH, insight?.confidence)
        assertEquals(insight?.emotion?.name, modelMsg.emotion)
        assertEquals("HIGH", modelMsg.confidence)
        assertNull(insight?.suggestedAction)
        assertEquals(LiaPresenceState.Idle, state.liaState)
    }

    @Test
    fun `monstera conversation moves from joy to concern and accepts declining a photo`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        val vm = LiaViewModel(
            repository = repo,
            savedStateHandle = SavedStateHandle(mapOf("selected_plant_id" to 2L)),
            language = "uk",
            ioDispatcher = testDispatcher
        )
        advanceUntilIdle()

        fun replyWith(question: String, reply: String) {
            repo.nextChatResult = PlantChatResult.Success(reply = reply)
            vm.updateDraftText(question)
            vm.sendMessage()
            advanceUntilIdle()
        }

        replyWith(
            "Ліє, у монстери аж два прорізи!",
            """{"emotion":"DELIGHTED","headline":"","message":"Два?! Оце так новина!","confidence":"HIGH"}"""
        )
        assertEquals(LiaPresenceState.Delighted, vm.uiState.value.liaState)

        replyWith(
            "Стривай, здається, я його порвала.",
            """{"emotion":"CONCERNED","headline":"","message":"Ох, покажеш край листочка?","confidence":"LOW","observation":{"type":"NEW_GROWTH"}}"""
        )
        assertEquals(LiaPresenceState.Concerned, vm.uiState.value.liaState)

        replyWith(
            "Зараз без фото, будь ласка.",
            """{"emotion":"CALM","headline":"","message":"Звісно. Можна описати словами, коли буде зручно.","confidence":"MEDIUM"}"""
        )
        val state = vm.uiState.value
        assertEquals(6, state.messageItems.size)
        val lastMessage = state.messageItems.last().message
        assertEquals("Звісно. Можна описати словами, коли буде зручно.", lastMessage.content)
        assertEquals(LiaPresenceState.Idle, state.liaState)
        assertNull(state.insightsByMessageId.getValue(lastMessage.id).suggestedAction)

        vm.selectPlant(1L)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.messageItems.isEmpty())
        assertEquals(LiaPresenceState.Idle, vm.uiState.value.liaState)
    }

    @Test
    fun `offline error transitions user message to ERROR and allows retry`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        repo.nextChatResult = PlantChatResult.Offline()
        val vm = LiaViewModel(
            repository = repo,
            savedStateHandle = SavedStateHandle(),
            language = "uk",
            ioDispatcher = testDispatcher
        )
        advanceUntilIdle()

        vm.updateDraftText("Жовтіє листя")
        vm.sendMessage()
        advanceUntilIdle()

        val afterError = vm.uiState.value
        assertFalse(afterError.isSending)
        assertEquals(LiaConnectionIssue.OFFLINE, afterError.connectionIssue)
        assertEquals(LiaPresenceState.Offline, afterError.liaState)
        assertEquals(1, afterError.messageItems.size)
        val failedMsg = afterError.messageItems.first().message
        assertEquals(MessageStatus.ERROR, failedMsg.status)

        // Retry when online
        repo.nextChatResult = PlantChatResult.Success(reply = "Ймовірно, забагато вологи. Перевірте дренаж.")
        vm.retryMessage(failedMsg.id)
        advanceUntilIdle()

        val afterRetry = vm.uiState.value
        assertFalse(afterRetry.isSending)
        assertEquals(LiaConnectionIssue.NONE, afterRetry.connectionIssue)
        assertEquals(2, afterRetry.messageItems.size)
        assertEquals(MessageStatus.SENT, afterRetry.messageItems.first().message.status)
        assertEquals(MessageRole.MODEL, afterRetry.messageItems.last().message.role)
    }

    @Test
    fun `rate limit and app check errors map to specific connection issues`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        val vm = LiaViewModel(
            repository = repo,
            savedStateHandle = SavedStateHandle(),
            language = "uk",
            ioDispatcher = testDispatcher
        )
        advanceUntilIdle()

        repo.nextChatResult = PlantChatResult.RateLimited()
        vm.sendQuickPrompt("План догляду")
        advanceUntilIdle()
        assertEquals(LiaConnectionIssue.RATE_LIMIT, vm.uiState.value.connectionIssue)
        assertEquals(LiaPresenceState.Concerned, vm.uiState.value.liaState)

        repo.nextChatResult = PlantChatResult.ServiceError(AiErrorMapper.MSG_APP_CHECK)
        vm.sendQuickPrompt("Перевірити світло")
        advanceUntilIdle()
        assertEquals(LiaConnectionIssue.APP_CHECK_OR_API, vm.uiState.value.connectionIssue)
    }

    @Test
    fun `button comes only from the model action and never from a check request`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        val vm = LiaViewModel(repo, SavedStateHandle(), "uk", ioDispatcher = testDispatcher)
        advanceUntilIdle()

        fun actionFor(type: String): LiaSuggestedAction? {
            repo.nextChatResult = PlantChatResult.Success(
                """{"message":"Відповідь","primaryAction":{"type":"$type","label":"Дія"}}"""
            )
            vm.updateDraftText("Що далі?")
            vm.sendMessage()
            advanceUntilIdle()
            val state = vm.uiState.value
            return state.insightsByMessageId.getValue(state.messageItems.last().message.id).suggestedAction
        }

        assertEquals(LiaSuggestedAction.REMIND_LATER, actionFor("REMIND_LATER"))
        assertEquals(LiaSuggestedAction.OPEN_PHOTO_DIAGNOSIS, actionFor("OPEN_PHOTO_DIAGNOSIS"))
        assertEquals(LiaSuggestedAction.OPEN_PHOTO_DIAGNOSIS, actionFor("TAKE_PHOTO"))
        assertNull(actionFor("ADD_CHECK"))
        assertNull(actionFor("ADD_OBSERVATION"))
        assertTrue(repo.loggedEvents.isEmpty())
    }

    @Test
    fun `remind later moves the next check without writing to the care journal`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        val vm = LiaViewModel(repo, SavedStateHandle(), "uk", ioDispatcher = testDispatcher)
        advanceUntilIdle()
        val before = System.currentTimeMillis()
        var confirmed = 0

        vm.executeSuggestedAction(11L, LiaSuggestedAction.REMIND_LATER, {}, { confirmed++ })
        advanceUntilIdle()

        val plant = requireNotNull(repo.getPlantById(1L))
        assertEquals(1, confirmed)
        assertTrue(plant.nextCheckDate >= ReminderCalculator.calculateSnoozeDate(2, before))
        assertTrue(plant.nextCheckDate <= ReminderCalculator.calculateSnoozeDate(2, System.currentTimeMillis()))
        assertTrue(repo.loggedEvents.isEmpty())
        assertTrue(repo.snoozedDays.isEmpty())
    }

    @Test
    fun `photo diagnosis action only navigates`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        val vm = LiaViewModel(repo, SavedStateHandle(), "uk", ioDispatcher = testDispatcher)
        advanceUntilIdle()
        var openedFor: Long? = null

        vm.executeSuggestedAction(12L, LiaSuggestedAction.OPEN_PHOTO_DIAGNOSIS, { openedFor = it }, {})

        assertEquals(1L, openedFor)
        assertTrue(repo.loggedEvents.isEmpty())
    }

    @Test
    fun `moment proposal is saved only after accept`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        repo.nextChatResult = PlantChatResult.Success(reply = "{\"emotion\":\"DELIGHTED\",\"headline\":\"\",\"message\":\"Вітаю з першою квіткою!\",\"confidence\":\"HIGH\",\"memoryProposal\":{\"text\":\"Перша квітка\"}}")
        val vm = LiaViewModel(repo, SavedStateHandle(), "uk", ioDispatcher = testDispatcher)
        advanceUntilIdle()

        vm.updateDraftText("Сьогодні розкрилася перша квітка")
        vm.sendMessage()
        advanceUntilIdle()
        val plantId = vm.uiState.value.selectedPlant!!.id
        assertEquals(LiaPendingMoment(plantId, vm.uiState.value.selectedPlant!!.createdAt, "Перша квітка"), vm.uiState.value.pendingMoment)
        assertTrue(repo.savedMoments.isEmpty())

        vm.acceptMomentProposal()
        advanceUntilIdle()
        assertEquals(listOf(plantId to "Перша квітка"), repo.savedMoments)
        assertNull(vm.uiState.value.pendingMoment)
        assertEquals(plantId, vm.uiState.value.savedMomentPlantId)

        vm.updateDraftText("Дякую")
        vm.sendMessage()
        advanceUntilIdle()
        assertNull(vm.uiState.value.savedMomentPlantId)
    }

    @Test
    fun `declined or already saved moment is not offered again`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        repo.nextChatResult = PlantChatResult.Success(reply = "{\"emotion\":\"DELIGHTED\",\"headline\":\"\",\"message\":\"Вітаю з першою квіткою!\",\"confidence\":\"HIGH\",\"memoryProposal\":{\"text\":\"Перша квітка\"}}")
        val vm = LiaViewModel(repo, SavedStateHandle(), "uk", ioDispatcher = testDispatcher)
        advanceUntilIdle()
        val plantId = vm.uiState.value.selectedPlant!!.id

        vm.updateDraftText("Перша квітка!")
        vm.sendMessage()
        advanceUntilIdle()
        vm.dismissMomentProposal()
        advanceUntilIdle()
        assertEquals(listOf(plantId to "Перша квітка"), repo.declined)

        vm.updateDraftText("Знову про квітку")
        vm.sendMessage()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingMoment)

        repo.declined.clear()
        repo.eventsFlow.value = listOf(
            CareEventEntity(id = 9L, plantId = plantId, eventType = "MOMENT", timestamp = System.currentTimeMillis(), notes = "перша  квітка")
        )
        advanceUntilIdle()
        vm.updateDraftText("І ще раз")
        vm.sendMessage()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingMoment)

        // Схожий момент, збережений понад два тижні тому, вже не заважає.
        repo.eventsFlow.value = listOf(
            CareEventEntity(
                id = 9L, plantId = plantId, eventType = "MOMENT",
                timestamp = System.currentTimeMillis() - 15L * 24 * 60 * 60 * 1000, notes = "перша  квітка"
            )
        )
        advanceUntilIdle()
        vm.updateDraftText("Знову квітка")
        vm.sendMessage()
        advanceUntilIdle()
        assertEquals("Перша квітка", vm.uiState.value.pendingMoment?.text)
    }

    @Test
    fun `declined fact in other words is not offered, a different one is`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        repo.nextChatResult = PlantChatResult.Success(reply = "{\"emotion\":\"DELIGHTED\",\"headline\":\"\",\"message\":\"Чудово!\",\"confidence\":\"HIGH\",\"memoryProposal\":{\"text\":\"Розкрилася перша квітка\"}}")
        val vm = LiaViewModel(repo, SavedStateHandle(), "uk", ioDispatcher = testDispatcher)
        advanceUntilIdle()
        vm.updateDraftText("Розкрилася перша квітка")
        vm.sendMessage()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.pendingMoment)
        vm.dismissMomentProposal()
        advanceUntilIdle()

        // Одразу після відмови — тиша навіть для іншого факту.
        repo.nextChatResult = PlantChatResult.Success(reply = "{\"emotion\":\"DELIGHTED\",\"headline\":\"\",\"message\":\"Гарно!\",\"confidence\":\"HIGH\",\"memoryProposal\":{\"text\":\"Новий листок\"}}")
        vm.updateDraftText("І новий листок")
        vm.sendMessage()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingMoment)

        // Той самий факт іншими словами не повертається.
        repo.nextChatResult = PlantChatResult.Success(reply = "{\"emotion\":\"DELIGHTED\",\"headline\":\"\",\"message\":\"Чудово!\",\"confidence\":\"HIGH\",\"memoryProposal\":{\"text\":\"Розкрилася перша квітка\"}}".replace("Розкрилася перша квітка", "Перша квітка розкрилася"))
        vm.updateDraftText("Квітка!")
        vm.sendMessage()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingMoment)

        // Інший факт пізніше — пропонується.
        repo.nextChatResult = PlantChatResult.Success(reply = "{\"emotion\":\"DELIGHTED\",\"headline\":\"\",\"message\":\"Гарно!\",\"confidence\":\"HIGH\",\"memoryProposal\":{\"text\":\"Новий листок\"}}")
        vm.updateDraftText("Новий листок")
        vm.sendMessage()
        advanceUntilIdle()
        assertEquals("Новий листок", vm.uiState.value.pendingMoment?.text)
    }

    @Test
    fun `failed save keeps the card and reports it`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        repo.nextChatResult = PlantChatResult.Success(reply = "{\"emotion\":\"DELIGHTED\",\"headline\":\"\",\"message\":\"Вітаю з першою квіткою!\",\"confidence\":\"HIGH\",\"memoryProposal\":{\"text\":\"Перша квітка\"}}")
        repo.failSave = true
        val vm = LiaViewModel(repo, SavedStateHandle(), "uk", ioDispatcher = testDispatcher)
        advanceUntilIdle()
        vm.updateDraftText("Перша квітка!")
        vm.sendMessage()
        advanceUntilIdle()
        vm.acceptMomentProposal()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.pendingMoment)
        assertTrue(vm.uiState.value.momentSaveFailed)
        assertNull(vm.uiState.value.savedMomentPlantId)
        vm.consumeMomentSaveFailed()
        assertFalse(vm.uiState.value.momentSaveFailed)
    }

    @Test
    fun `moment proposal is dropped on decline, crisis and sanitized reply`() = runTest(testDispatcher) {
        val repo = FakeLiaRepository(samplePlants())
        repo.nextChatResult = PlantChatResult.Success(reply = "{\"emotion\":\"DELIGHTED\",\"headline\":\"\",\"message\":\"Вітаю з першою квіткою!\",\"confidence\":\"HIGH\",\"memoryProposal\":{\"text\":\"Перша квітка\"}}")
        val vm = LiaViewModel(repo, SavedStateHandle(), "uk", ioDispatcher = testDispatcher)
        advanceUntilIdle()

        vm.updateDraftText("Перша квітка!")
        vm.sendMessage()
        advanceUntilIdle()
        vm.dismissMomentProposal()
        assertNull(vm.uiState.value.pendingMoment)

        vm.updateDraftText("Кіт з'їв листок і квітку")
        vm.sendMessage()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingMoment)

        repo.nextChatResult = PlantChatResult.Success(reply = "{\"emotion\":\"DELIGHTED\",\"headline\":\"\",\"message\":\"Вітаю з першою квіткою!\",\"confidence\":\"HIGH\",\"memoryProposal\":{\"text\":\"Перша квітка\"}}", isSafetySanitized = true)
        vm.updateDraftText("Ще квітка")
        vm.sendMessage()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingMoment)
        assertTrue(repo.savedMoments.isEmpty())
    }

    @Test
    fun `stored emotion and confidence win over guessing, old messages are still guessed`() {
        val old = ChatMessageEntity(plantId = 1, role = MessageRole.MODEL, content = "Все добре.")
        assertEquals(LiaReplyAnalyzer.analyze(old.content), LiaReplyAnalyzer.fromMessage(old))
        val stored = LiaReplyAnalyzer.fromMessage(old.copy(emotion = "DELIGHTED", confidence = "LOW"))
        assertEquals("DELIGHTED", stored.emotion.name)
        assertEquals(ConfidenceLevel.LOW, stored.confidence)
        assertTrue(stored.isCaution)
    }

    @Test
    fun `analyzer detects caution and low confidence markers`() {
        val insight = LiaReplyAnalyzer.analyze(
            "На жаль, за цим описом складно сказати точно. Рослина може бути токсична для котів — зверніться до фахівця."
        )
        assertEquals(ConfidenceLevel.LOW, insight.confidence)
        assertTrue(insight.isCaution)
    }

    private class FakeLiaRepository(
        initialPlants: List<PlantEntity>
    ) : FlowersRepository {
        private val plantsFlow = MutableStateFlow(initialPlants)
        private val messagesFlow = MutableStateFlow<List<ChatMessageWithAttachments>>(emptyList())
        private var nextMsgId = 1L

        var nextChatResult: PlantChatResult = PlantChatResult.Success("Спокійна порада.")
        val loggedEvents = mutableListOf<CareEventEntity>()
        val snoozedDays = mutableListOf<Int>()
        val savedMoments = mutableListOf<Pair<Long, String>>()
        var failSave = false
        var rejectInsert = false
        val declined = mutableListOf<Pair<Long, String>>()
        override suspend fun saveMoment(plantId: Long, text: String): Long? {
            if (failSave) return null
            savedMoments += plantId to text
            return savedMoments.size.toLong()
        }
        override suspend fun isMomentDeclined(plantId: Long, text: String): Boolean =
            declined.any { it.first == plantId && com.flowers.app.domain.lia.LiaMoment.sameFact(it.second, text) }
        override suspend fun rememberDeclinedMoment(plantId: Long, text: String) {
            declined += plantId to text
        }

        override val userPreferences: UserPreferences
            get() = Proxy.newProxyInstance(
                UserPreferences::class.java.classLoader,
                arrayOf(UserPreferences::class.java)
            ) { _, _, _ -> null } as UserPreferences

        override fun getAllActivePlants(): Flow<List<PlantEntity>> = plantsFlow
        override fun getPlantsDueForCheck(endOfDayTimestamp: Long): Flow<List<PlantEntity>> = emptyFlow()
        override suspend fun getPlantById(plantId: Long): PlantEntity? = plantsFlow.value.firstOrNull { it.id == plantId }
        override fun getPlantFlowById(plantId: Long): Flow<PlantEntity?> =
            plantsFlow.map { list -> list.firstOrNull { it.id == plantId } }

        override suspend fun insertPlant(plant: PlantEntity): Long = 1L
        override suspend fun updatePlant(plant: PlantEntity) {
            plantsFlow.value = plantsFlow.value.map { if (it.id == plant.id) plant else it }
        }
        override suspend fun deletePlant(plant: PlantEntity) {}
        val eventsFlow = MutableStateFlow<List<CareEventEntity>>(emptyList())
        override fun getEventsForPlant(plantId: Long): Flow<List<CareEventEntity>> = eventsFlow
        override suspend fun getLastWateringEvent(plantId: Long): CareEventEntity? = null
        override suspend fun logCareEvent(event: CareEventEntity): Long {
            loggedEvents.add(event)
            return loggedEvents.size.toLong()
        }

        override fun getAllCatalogPlants(): Flow<List<CatalogPlantEntity>> = emptyFlow()
        override fun searchCatalog(query: String): Flow<List<CatalogPlantEntity>> = emptyFlow()
        override suspend fun getCatalogPlantById(speciesId: String): CatalogPlantEntity? = null
        override fun getPodsForSpecies(speciesId: String): Flow<List<CarePodEntity>> = emptyFlow()
        override fun getGeneralPods(): Flow<List<CarePodEntity>> = emptyFlow()
        override suspend fun getSymptomTree(): SymptomTreeRoot = error("Unused")
        override suspend fun performWatering(plant: PlantEntity, notes: String?) {}
        override suspend fun snoozePlant(plant: PlantEntity, days: Int) {
            snoozedDays.add(days)
        }
        override suspend fun skipPlant(plant: PlantEntity) {}
        override suspend fun generatePlantWithAi(plantQuery: String): GeneratePlantResult = error("Unused")
        override suspend fun identifyPlantFromPhoto(imageFile: File): IdentifyPlantResult = error("Unused")
        override suspend fun diagnosePlantHealth(imageFile: File, plant: PlantEntity): DiagnosePlantHealthResult = error("Unused")

        override suspend fun sendPlantChatMessage(
            plantId: Long,
            userQuestion: String,
            language: String,
            currentMessageId: Long?
        ): PlantChatResult = nextChatResult

        override fun getChatMessages(plantId: Long): Flow<List<ChatMessageEntity>> =
            messagesFlow.map { list -> list.filter { it.message.plantId == plantId }.map { it.message } }

        override fun getChatMessagesWithAttachments(plantId: Long): Flow<List<ChatMessageWithAttachments>> =
            messagesFlow.map { list -> list.filter { it.message.plantId == plantId } }

        override suspend fun getChatMessageById(messageId: Long): ChatMessageEntity? =
            messagesFlow.value.firstOrNull { it.message.id == messageId }?.message

        override suspend fun insertChatMessage(message: ChatMessageEntity): Long {
            if (rejectInsert) return -1L
            val id = nextMsgId++
            val saved = message.copy(id = id)
            messagesFlow.value = messagesFlow.value + ChatMessageWithAttachments(saved, emptyList())
            return id
        }

        override suspend fun updateChatMessageStatus(
            messageId: Long,
            status: MessageStatus,
            errorMessage: String?
        ): Boolean {
            messagesFlow.value = messagesFlow.value.map { item ->
                if (item.message.id == messageId) {
                    item.copy(message = item.message.copy(status = status, errorMessage = errorMessage))
                } else {
                    item
                }
            }
            return true
        }

        override suspend fun saveAssistantResponse(
            userMessageId: Long,
            modelMessage: ChatMessageEntity
        ): Long {
            val modelId = nextMsgId++
            val savedModel = modelMessage.copy(id = modelId, status = MessageStatus.SENT)
            messagesFlow.value = messagesFlow.value.map { item ->
                if (item.message.id == userMessageId) {
                    item.copy(message = item.message.copy(status = MessageStatus.SENT, errorMessage = null))
                } else {
                    item
                }
            } + ChatMessageWithAttachments(savedModel, emptyList())
            return modelId
        }

        override suspend fun beginChatMessageRetry(messageId: Long, plantId: Long): Boolean {
            return updateChatMessageStatus(messageId, MessageStatus.SENDING, null)
        }

        override suspend fun clearChatHistory(plantId: Long): Int {
            val before = messagesFlow.value.size
            messagesFlow.value = messagesFlow.value.filterNot { it.message.plantId == plantId }
            return before - messagesFlow.value.size
        }

        override suspend fun recoverStaleSendingMessages(plantId: Long): Int = 0
        override fun isPlantChatSending(plantId: Long): Boolean = false
    }
}
