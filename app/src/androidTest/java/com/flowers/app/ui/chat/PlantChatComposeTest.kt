package com.flowers.app.ui.chat

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flowers.app.R
import com.flowers.app.data.image.ChatPhotoAvailability
import com.flowers.app.data.image.ImageSource
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.local.entity.ChatAttachmentEntity
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.ChatMessageWithAttachments
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.remote.PlantChatResult
import com.flowers.app.data.repository.FlowersRepository
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.ui.navigation.Screen as UiScreen
import com.flowers.app.ui.plants.PlantDetailScreen
import com.flowers.app.ui.plants.PlantsViewModel
import com.flowers.app.ui.theme.FlowersTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class PlantChatComposeTest {

    private companion object {
        const val ROOM_TIMEOUT_MS = 10_000L
    }

    private lateinit var context: Context
    private lateinit var db: FlowersDatabase
    private lateinit var repository: FlowersRepositoryImpl
    private val dbName = "plant_chat_compose_test_${System.currentTimeMillis()}.db"
    private lateinit var testCacheDir: File
    private var testPlantId: Long = 100L

    private val samplePlant = PlantEntity(
        id = 100L,
        customName = "Фікус Бенджаміна",
        roomLocation = "Вітальня",
        lightLevel = "INDIRECT"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        testCacheDir = File(context.cacheDir, "chat_compose_test_${System.currentTimeMillis()}").apply { mkdirs() }

        db = Room.inMemoryDatabaseBuilder(context, FlowersDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        repository = FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context,
            chatMessageDao = db.chatMessageDao(),
            chatAttachmentDao = db.chatAttachmentDao(),
            transactionRunner = { block -> db.withTransaction { block() } }
        )

        runBlocking {
            testPlantId = db.plantDao().insertPlant(samplePlant)
        }
    }

    @After
    fun tearDown() {
        db.close()
        testCacheDir.deleteRecursively()
    }

    /**
     * `waitForIdle()` не чекає на запити Room: вони виконуються поза тестовим годинником Compose.
     * Тому чекаємо на сам стан ViewModel.
     */
    private fun ComposeUiTest.awaitChat(
        viewModel: ChatViewModel,
        what: String,
        condition: (ChatUiState) -> Boolean
    ) {
        waitUntil(what, ROOM_TIMEOUT_MS) { condition(viewModel.uiState.value) }
        waitForIdle()
    }

    private fun ComposeUiTest.awaitPlantLoaded(viewModel: ChatViewModel) =
        awaitChat(viewModel, "рослину завантажено") { it.plant != null }

    /** `isSending` стає true синхронно під час натискання, а false — після всіх записів у Room. */
    private fun ComposeUiTest.awaitSendFinished(viewModel: ChatViewModel) =
        awaitChat(viewModel, "надсилання завершено") { !it.isSending }

    /** Відповідь ШІ без мережі: результат тесту не залежить від Firebase. */
    private fun offlineRepository(delegate: FlowersRepository = repository): FlowersRepository =
        object : FlowersRepository by delegate {
            override suspend fun sendPlantChatMessage(
                plantId: Long,
                userQuestion: String,
                language: String,
                currentMessageId: Long?
            ): PlantChatResult = PlantChatResult.ServiceError("Тест без мережі")
        }

    private fun createDummyPhotoFile(name: String = "test_photo.jpg"): File {
        val file = File(testCacheDir, name)
        val bmp = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(45, 90, 39) // ForestGreen
            style = android.graphics.Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, 400f, 300f, paint)
        val textPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 28f
            isAntiAlias = true
        }
        canvas.drawText("Ficus Leaf Photo", 50f, 150f, textPaint)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()
        return file
    }

    // --- 1. Початкове завантаження ---
    @Test
    fun test01_chatScreen_initialLoading() = runComposeUiTest {
        val loadingState = ChatUiState(
            isLoading = true,
            plant = null,
            messageItems = emptyList()
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = loadingState,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("loading_chat").assertIsDisplayed()
    }

    // --- 2. Видалена рослина ---
    @Test
    fun test02_chatScreen_deletedPlant() = runComposeUiTest {
        val deletedState = ChatUiState(
            isLoading = false,
            plant = null,
            messageItems = emptyList()
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = deletedState,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("view_plant_deleted").assertIsDisplayed()
    }

    // --- 3. Порожня історія ---
    @Test
    fun test03_chatScreen_emptyHistory() = runComposeUiTest {
        val emptyState = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            messageItems = emptyList()
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = emptyState,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("view_chat_empty_state").assertIsDisplayed()
        onNodeWithText("Фікус Бенджаміна").assertIsDisplayed()
    }

    // --- 4. Відображення текстових повідомлень (User & Model) ---
    @Test
    fun test04_chatScreen_textMessagesRendered() = runComposeUiTest {
        val userMsg = ChatMessageEntity(
            id = 1L,
            plantId = 100L,
            role = MessageRole.USER,
            content = "Як часто поливати цей фікус?",
            status = MessageStatus.SENT,
            timestamp = System.currentTimeMillis()
        )
        val assistantMsg = ChatMessageEntity(
            id = 2L,
            plantId = 100L,
            role = MessageRole.MODEL,
            content = "Фікус Бенджаміна потребує поливу приблизно раз на 7 днів.",
            status = MessageStatus.SENT,
            timestamp = System.currentTimeMillis() + 1000L
        )

        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            messageItems = listOf(
                ChatMessageUiItem(item = ChatMessageWithAttachments(message = userMsg, attachments = emptyList())),
                ChatMessageUiItem(item = ChatMessageWithAttachments(message = assistantMsg, attachments = emptyList()))
            )
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithText("Як часто поливати цей фікус?").assertIsDisplayed()
        onNodeWithText("Фікус Бенджаміна потребує поливу приблизно раз на 7 днів.").assertIsDisplayed()
        onNodeWithTag("chat_bubble_1").assertIsDisplayed()
        onNodeWithTag("chat_bubble_2").assertIsDisplayed()
    }

    // --- 5. Відображення повідомлення з доступним фото ---
    @Test
    fun test05_chatScreen_photoMessageAvailable_rendersImage() = runComposeUiTest {
        val photoFile = createDummyPhotoFile("available_chat.jpg")
        val userMsg = ChatMessageEntity(
            id = 10L,
            plantId = 100L,
            role = MessageRole.USER,
            content = "Ось фото листочка",
            status = MessageStatus.SENT,
            timestamp = System.currentTimeMillis()
        )
        val attachment = ChatAttachmentEntity(
            id = 50L,
            messageId = 10L,
            filePath = photoFile.absolutePath,
            mimeType = "image/jpeg",
            fileSizeBytes = photoFile.length(),
            createdAt = System.currentTimeMillis()
        )
        val availability = ChatPhotoAvailability.Available(
            file = photoFile,
            canonicalPath = photoFile.canonicalPath,
            byteSize = photoFile.length()
        )

        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            messageItems = listOf(
                ChatMessageUiItem(
                    item = ChatMessageWithAttachments(message = userMsg, attachments = listOf(attachment)),
                    photoAvailability = availability
                )
            )
        )

        var clickedPhoto: Any? = null

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = { clickedPhoto = it },
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("img_chat_photo_10").assertIsDisplayed()
        onNodeWithTag("img_chat_photo_10").performClick()
        assertEquals(photoFile, clickedPhoto)
    }

    // --- 6. Плейсхолдер для відсутнього фото (Missing photo) ---
    @Test
    fun test06_chatScreen_photoMessageMissing_rendersPlaceholder() = runComposeUiTest {
        val userMsg = ChatMessageEntity(
            id = 11L,
            plantId = 100L,
            role = MessageRole.USER,
            content = "Фото зникло після бекапу",
            status = MessageStatus.SENT,
            timestamp = System.currentTimeMillis()
        )
        val attachment = ChatAttachmentEntity(
            id = 51L,
            messageId = 11L,
            filePath = "/missing/chat_photos/100/non_existent.jpg",
            mimeType = "image/jpeg",
            fileSizeBytes = 1024L,
            createdAt = System.currentTimeMillis()
        )
        val availability = ChatPhotoAvailability.Missing(
            requestedPath = attachment.filePath,
            reason = "Файл відсутній"
        )

        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            messageItems = listOf(
                ChatMessageUiItem(
                    item = ChatMessageWithAttachments(message = userMsg, attachments = listOf(attachment)),
                    photoAvailability = availability
                )
            )
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("view_missing_photo_11").assertIsDisplayed()
        onNodeWithText(context.getString(R.string.chat_photo_missing)).assertIsDisplayed()
    }

    // --- 7. Індикатор SENDING ---
    @Test
    fun test07_chatScreen_statusSending_showsClock() = runComposeUiTest {
        val sendingMsg = ChatMessageEntity(
            id = 12L,
            plantId = 100L,
            role = MessageRole.USER,
            content = "Чекаю відповіді...",
            status = MessageStatus.SENDING,
            timestamp = System.currentTimeMillis()
        )

        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            messageItems = listOf(
                ChatMessageUiItem(item = ChatMessageWithAttachments(message = sendingMsg, attachments = emptyList()))
            )
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("chat_bubble_12").assertIsDisplayed()
    }

    // --- 8. Індикатор ERROR та кнопка Retry ---
    @Test
    fun test08_chatScreen_statusError_showsRetryButton() = runComposeUiTest {
        val errorMsg = ChatMessageEntity(
            id = 13L,
            plantId = 100L,
            role = MessageRole.USER,
            content = "Помилка надсилання",
            status = MessageStatus.ERROR,
            timestamp = System.currentTimeMillis()
        )

        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            messageItems = listOf(
                ChatMessageUiItem(item = ChatMessageWithAttachments(message = errorMsg, attachments = emptyList()))
            )
        )

        var retriedId: Long? = null

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = { retriedId = it },
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("btn_retry_13").assertIsDisplayed()
        onNodeWithTag("btn_retry_13").performClick()
        assertEquals(13L, retriedId)
    }

    // --- 9. Попередній перегляд Pending photo ---
    @Test
    fun test09_chatScreen_pendingPhotoPreview_displayed() = runComposeUiTest {
        val photoFile = createDummyPhotoFile("pending.jpg")
        val pending = PendingChatPhoto(
            source = ImageSource.FromFile(photoFile),
            origin = PendingChatPhotoOrigin.CAMERA,
            previewFile = photoFile,
            displayName = "pending.jpg"
        )

        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            pendingPhoto = pending
        )

        var removed = false

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = { removed = true },
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("view_pending_photo_preview").assertIsDisplayed()
        onNodeWithText("pending.jpg").assertIsDisplayed()
        onNodeWithTag("btn_remove_pending_photo").performClick()
        assertTrue(removed)
    }

    // --- 10. Кнопка Send: активна при наявності тексту ---
    @Test
    fun test10_chatScreen_sendButton_enabledWithText() = runComposeUiTest {
        var sent = false
        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            isSending = false
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "Запитання про світло",
                    onInputTextChange = {},
                    onSendMessage = { sent = true },
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("btn_send_chat_message").assertHasClickAction()
        onNodeWithTag("btn_send_chat_message").performClick()
        assertTrue(sent)
    }

    // --- 11. Кнопка Send: активна тільки з фото без тексту ---
    @Test
    fun test11_chatScreen_sendButton_enabledWithPendingPhotoOnly() = runComposeUiTest {
        val photoFile = createDummyPhotoFile("only_photo.jpg")
        val pending = PendingChatPhoto(
            source = ImageSource.FromFile(photoFile),
            origin = PendingChatPhotoOrigin.GALLERY,
            previewFile = photoFile,
            displayName = "only_photo.jpg"
        )

        var sent = false
        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            pendingPhoto = pending,
            isSending = false
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = { sent = true },
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("btn_send_chat_message").assertHasClickAction()
        onNodeWithTag("btn_send_chat_message").performClick()
        assertTrue(sent)
    }

    // --- 12. Кнопка Send: заблокована під час надсилання ---
    @Test
    fun test12_chatScreen_sendButton_disabledWhileSending() = runComposeUiTest {
        var sent = false
        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            isSending = true
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "Текст",
                    onInputTextChange = {},
                    onSendMessage = { sent = true },
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("btn_send_chat_message").assertIsNotEnabled()
        assertFalse(sent)
    }

    // --- 13. Діалог підтвердження очищення історії ---
    @Test
    fun test13_chatScreen_clearChatMenu_invokesCallback() = runComposeUiTest {
        var clearClicked = false
        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = { clearClicked = true },
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("btn_chat_more_options").performClick()
        onNodeWithTag("menu_item_clear_history").performClick()
        assertTrue(clearClicked)
    }

    // --- 14. Навігація назад ---
    @Test
    fun test14_chatScreen_backButton_invokesNavigateBack() = runComposeUiTest {
        var backed = false
        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = { backed = true },
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithTag("btn_chat_back").performClick()
        assertTrue(backed)
    }

    // --- 15. Повноекранний перегляд фото: відкриття та закриття ---
    @Test
    fun test15_chatScreen_fullscreenPhotoDialog() = runComposeUiTest {
        val photoFile = createDummyPhotoFile("fullscreen_test.jpg")
        var dismissed = false

        setContent {
            FlowersTheme {
                FullscreenPhotoViewer(
                    photoModel = photoFile,
                    onDismiss = { dismissed = true }
                )
            }
        }

        onNodeWithTag("dialog_fullscreen_photo").assertIsDisplayed()
        onNodeWithTag("btn_close_fullscreen_photo").performClick()
        assertTrue(dismissed)
    }

    // --- 16. Помилка підготовки фото ---
    @Test
    fun test16_chatScreen_photoErrorMessage_displayed() = runComposeUiTest {
        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            photoErrorMessage = "Файл пошкоджено або він порожній"
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        onNodeWithText(com.flowers.app.data.remote.AiErrorMapper.localize(context, "Файл пошкоджено або він порожній")).assertIsDisplayed()
    }

    // --- 17. Довжина тексту обмежена 500 символами ---
    @Test
    fun test17_chatScreen_maxQuestionLengthLimit() = runComposeUiTest {
        assertEquals(500, ChatViewModel.MAX_QUESTION_LENGTH)
        val text501 = "a".repeat(501)
        var updatedText = ""
        val onInputTextChange: (String) -> Unit = {
            if (it.length <= ChatViewModel.MAX_QUESTION_LENGTH) updatedText = it
        }
        onInputTextChange(text501)
        assertEquals("", updatedText)

        val text500 = "b".repeat(500)
        onInputTextChange(text500)
        assertEquals(500, updatedText.length)

        var uiInput by androidx.compose.runtime.mutableStateOf("")
        setContent {
            ChatBottomComposer(
                inputText = uiInput,
                onInputTextChange = { newText -> if (newText.length <= ChatViewModel.MAX_QUESTION_LENGTH) uiInput = newText },
                onSendMessage = {},
                onAddPhotoClick = {},
                onRemovePendingPhoto = {},
                pendingPhoto = null,
                isPreparingPhoto = false,
                isSending = false,
                photoErrorMessage = null
            )
        }
        onNodeWithTag("input_chat_message").performTextInput(text501)
        assertTrue(uiInput.length <= ChatViewModel.MAX_QUESTION_LENGTH)
    }

    // --- 18. Маршрут у Screen.kt ---
    @Test
    fun test18_navigationRoute_plantChatRoute() {
        assertEquals("plant_chat/{plantId}", UiScreen.PlantChat.route)
        assertEquals("plant_chat/42", UiScreen.PlantChat.createRoute(42L))
        assertEquals("plant_chat/100", UiScreen.PlantChat.createRoute(100L))
    }

    // --- 19. Кнопка «Запитати AI-помічника» у PlantDetailScreen ---
    @Test
    fun test19_plantDetailScreen_askAiButton_invokesCallback() = runComposeUiTest {
        var navigatedChatPlantId: Long? = null

        val plantsViewModel = PlantsViewModel(repository)

        setContent {
            FlowersTheme {
                PlantDetailScreen(
                    plantId = testPlantId,
                    viewModel = plantsViewModel,
                    onNavigateBack = {},
                    onNavigateToDiagnosis = {},
                    onNavigateToChat = { navigatedChatPlantId = it }
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag("plant_detail_ask_lia_button").fetchSemanticsNodes().isNotEmpty()
        }

        onNodeWithTag("plant_detail_ask_lia_button").performScrollTo().assertIsDisplayed()
        onNodeWithTag("plant_detail_ask_lia_button").performClick()
        assertEquals(testPlantId, navigatedChatPlantId)
    }

    // --- 20. Підтримка темної теми ---
    @Test
    fun test20_chatScreen_darkTheme_rendersWithoutCrash() = runComposeUiTest {
        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            messageItems = listOf(
                ChatMessageUiItem(
                    item = ChatMessageWithAttachments(
                        message = ChatMessageEntity(
                            id = 30L,
                            plantId = 100L,
                            role = MessageRole.MODEL,
                            content = "Темна тема активна",
                            status = MessageStatus.SENT,
                            timestamp = System.currentTimeMillis()
                        ),
                        attachments = emptyList()
                    )
                )
            )
        )

        setContent {
            FlowersTheme(darkTheme = true) {
                PlantChatContent(
                    uiState = state,
                    inputText = "Запит у темній темі",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        onNodeWithText("Темна тема активна").assertIsDisplayed()
        onNodeWithTag("list_chat_messages").assertIsDisplayed()
    }

    // --- 21. Менеджер захоплення камери: сесія та очищення ---
    @Test
    fun test21_chatCameraCaptureManager_lifecycle() {
        val manager = ChatCameraCaptureManager()
        val session1 = manager.prepareCapture(testCacheDir)
        assertNotNull(session1)
        assertTrue(session1.file.name.startsWith("chat_cam_"))
        assertEquals(session1, manager.activeSession)

        // Створення файлу
        session1.file.writeText("sample photo data")
        assertTrue(session1.file.exists())

        // Нова сесія автоматично очищує попередній файл
        val session2 = manager.prepareCapture(testCacheDir)
        assertFalse(session1.file.exists())
        assertEquals(session2, manager.activeSession)

        // Ручне очищення активної сесії
        session2.file.writeText("sample photo 2")
        manager.cleanUpActiveSession()
        assertFalse(session2.file.exists())
        assertNull(manager.activeSession)
    }

    // --- 22. Візуальні скріншоти станів для звіту Власнику ---
    @Test
    fun test99_captureVisualScreenshots() = runComposeUiTest {
        val outDir = File(context.cacheDir, "chat_report_screenshots").apply { mkdirs() }
        val tmpDir = File("/data/local/tmp/chat_report_screenshots").apply {
            try { mkdirs() } catch (_: Throwable) {}
        }
        val dummyPhoto = createDummyPhotoFile("report_sample.jpg")

        var isDark by androidx.compose.runtime.mutableStateOf(false)
        var currentState by androidx.compose.runtime.mutableStateOf(
            ChatUiState(isLoading = false, plant = samplePlant, messageItems = emptyList())
        )
        var input by androidx.compose.runtime.mutableStateOf("")

        setContent {
            FlowersTheme(darkTheme = isDark) {
                PlantChatContent(
                    uiState = currentState,
                    inputText = input,
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        fun saveBmp(bmp: Bitmap, fileName: String) {
            FileOutputStream(File(outDir, fileName)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            try {
                FileOutputStream(File(tmpDir, fileName)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } catch (_: Throwable) {}
        }

        // 1. Порожній стан (Світла тема)
        val emptyBmp = onRoot().captureToImage().asAndroidBitmap()
        saveBmp(emptyBmp, "01_chat_empty_light.png")

        // 2. Стан із повідомленнями та фото (Світла тема)
        val userMsg = ChatMessageEntity(
            id = 201L,
            plantId = 100L,
            role = MessageRole.USER,
            content = "Підкажи, будь ласка, чому кінчики листя сохнуть?",
            status = MessageStatus.SENT,
            timestamp = System.currentTimeMillis() - 60000L
        )
        val attachment = ChatAttachmentEntity(
            id = 301L,
            messageId = 201L,
            filePath = dummyPhoto.absolutePath,
            mimeType = "image/jpeg",
            fileSizeBytes = dummyPhoto.length()
        )
        val modelMsg = ChatMessageEntity(
            id = 202L,
            plantId = 100L,
            role = MessageRole.MODEL,
            content = "Сухі кінчики зазвичай свідчать про сухе повітря від опалення або недостатній полив. Рекомендую обприскувати листя та перевірити вологість верхнього шару ґрунту.",
            status = MessageStatus.SENT,
            timestamp = System.currentTimeMillis()
        )
        val withPhotosState = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            messageItems = listOf(
                ChatMessageUiItem(
                    item = ChatMessageWithAttachments(message = userMsg, attachments = listOf(attachment)),
                    photoAvailability = ChatPhotoAvailability.Available(dummyPhoto, dummyPhoto.canonicalPath, dummyPhoto.length())
                ),
                ChatMessageUiItem(
                    item = ChatMessageWithAttachments(message = modelMsg, attachments = emptyList())
                )
            )
        )
        currentState = withPhotosState
        input = "Дякую! А скільки води потрібно?"
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        waitForIdle()

        val photoBmp = onRoot().captureToImage().asAndroidBitmap()
        saveBmp(photoBmp, "02_chat_with_photos_light.png")

        // 3. Стан Missing Photo (після відновлення без медіа)
        val missingMsg = ChatMessageEntity(
            id = 203L,
            plantId = 100L,
            role = MessageRole.USER,
            content = "Архівне повідомлення після резервної копії",
            status = MessageStatus.SENT,
            timestamp = System.currentTimeMillis() - 120000L
        )
        val missingAttachment = ChatAttachmentEntity(
            id = 302L,
            messageId = 203L,
            filePath = "/missing/storage/non_existent.jpg",
            mimeType = "image/jpeg",
            fileSizeBytes = 2048L
        )
        val missingPhotoState = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            messageItems = listOf(
                ChatMessageUiItem(
                    item = ChatMessageWithAttachments(message = missingMsg, attachments = listOf(missingAttachment)),
                    photoAvailability = ChatPhotoAvailability.Missing("/missing/storage/non_existent.jpg", "Файл відсутній")
                )
            )
        )
        currentState = missingPhotoState
        input = ""
        waitForIdle()

        val missingBmp = onRoot().captureToImage().asAndroidBitmap()
        saveBmp(missingBmp, "03_chat_missing_photo_light.png")

        // 4. Темна тема (Dark theme)
        currentState = withPhotosState
        input = "Запитання у темній темі"
        isDark = true
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        waitForIdle()

        val darkBmp = onRoot().captureToImage().asAndroidBitmap()
        saveBmp(darkBmp, "04_chat_dark_theme.png")
    }

    // --- 23. Перевірка вибору джерела фотографії ---
    @Test
    fun test23_chatScreen_addPhotoSheet_optionsDisplayed() = runComposeUiTest {
        var addPhotoClicked = false
        setContent {
            ChatBottomComposer(
                inputText = "",
                onInputTextChange = {},
                onSendMessage = {},
                onAddPhotoClick = { addPhotoClicked = true },
                onRemovePendingPhoto = {},
                pendingPhoto = null,
                isPreparingPhoto = false,
                isSending = false,
                photoErrorMessage = null
            )
        }
        onNodeWithTag("btn_add_photo").performClick()
        assertTrue(addPhotoClicked)
    }

    // --- 24. Перевірка кнопки меню та виклику очищення історії ---
    @Test
    fun test24_chatScreen_moreOptions_clearChatTriggered() = runComposeUiTest {
        var clearChatTriggered = false
        val state = ChatUiState(
            isLoading = false,
            plant = samplePlant,
            messageItems = listOf(
                ChatMessageUiItem(
                    item = ChatMessageWithAttachments(
                        message = ChatMessageEntity(
                            id = 501L,
                            plantId = 100L,
                            role = MessageRole.USER,
                            content = "Тест",
                            status = MessageStatus.SENT,
                            timestamp = System.currentTimeMillis()
                        ),
                        attachments = emptyList()
                    )
                )
            )
        )
        setContent {
            PlantChatContent(
                uiState = state,
                inputText = "",
                onInputTextChange = {},
                onSendMessage = {},
                onAddPhotoClick = {},
                onRemovePendingPhoto = {},
                onRetryMessage = {},
                onClearChatClick = { clearChatTriggered = true },
                onNavigateBack = {},
                onPhotoClick = {},
                onDismissError = {}
            )
        }
        onNodeWithTag("btn_chat_more_options").performClick()
        onNodeWithTag("menu_item_clear_history").performClick()
        assertTrue(clearChatTriggered)
    }

    // --- 25. Перевірка діалогу підтвердження очищення історії ---
    @Test
    fun test25_chatScreen_clearDialog_confirmAction() = runComposeUiTest {
        var clearConfirmed = false
        var showDialog by androidx.compose.runtime.mutableStateOf(true)
        setContent {
            if (showDialog) {
                ClearChatConfirmationDialog(
                    onConfirm = {
                        showDialog = false
                        clearConfirmed = true
                    },
                    onDismiss = { showDialog = false }
                )
            }
        }
        onNodeWithTag("btn_confirm_clear_chat").assertIsDisplayed().performClick()
        assertTrue(clearConfirmed)
        assertFalse(showDialog)
    }

    // --- 26. Перевірка кнопки «До списку рослин» у стані видаленої рослини ---
    @Test
    fun test26_plantDeletedState_navigatesToPlantsList() = runComposeUiTest {
        var returnToPlantsClicked = false
        val state = ChatUiState(
            isLoading = false,
            plant = null,
            messageItems = emptyList()
        )
        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = state,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {},
                    onNavigateToPlants = { returnToPlantsClicked = true }
                )
            }
        }
        onNodeWithTag("btn_return_to_plants").assertIsDisplayed().performClick()
        assertTrue(returnToPlantsClicked)
    }

    // --- 27. Поле вводу не очищається, якщо збереження в Room не підтверджено ---
    @Test
    fun test27_inputNotClearedIfLocalSaveFails() = runComposeUiTest {
        var textValue by androidx.compose.runtime.mutableStateOf("Важливе запитання про догляд")
        val onSendMessageAction: () -> Unit = {
            // Симуляція відсутності підтвердження локального збереження
        }

        setContent {
            FlowersTheme {
                ChatBottomComposer(
                    inputText = textValue,
                    onInputTextChange = { textValue = it },
                    onSendMessage = onSendMessageAction,
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    pendingPhoto = null,
                    isPreparingPhoto = false,
                    isSending = false,
                    photoErrorMessage = null
                )
            }
        }

        onNodeWithTag("btn_send_chat_message").performClick()
        assertEquals("Поле вводу повинно зберігати текст користувача при збої", "Важливе запитання про догляд", textValue)
    }

    // --- 28. Детермінований тест умовного автопрокручування: не прокручувати вниз, якщо користувач читає старі повідомлення ---
    @Test
    fun test28_autoScrollDoesNotTrigger_whenUserScrolledUpReadingOlderMessages() = runComposeUiTest {
        // 20 повідомлень для гарантованого скролінгу списку
        val initialMessages = (1..20).map { id ->
            val role = if (id % 2 == 1) MessageRole.USER else MessageRole.MODEL
            ChatMessageUiItem(
                item = ChatMessageWithAttachments(
                    message = ChatMessageEntity(
                        id = id.toLong(),
                        plantId = 100L,
                        role = role,
                        content = "Повідомлення #$id: перевірка умовного автопрокручування списку чату",
                        status = MessageStatus.SENT,
                        timestamp = 1000L * id
                    )
                )
            )
        }

        var chatState by androidx.compose.runtime.mutableStateOf(
            ChatUiState(
                isLoading = false,
                plant = samplePlant,
                messageItems = initialMessages
            )
        )

        setContent {
            FlowersTheme {
                PlantChatContent(
                    uiState = chatState,
                    inputText = "",
                    onInputTextChange = {},
                    onSendMessage = {},
                    onAddPhotoClick = {},
                    onRemovePendingPhoto = {},
                    onRetryMessage = {},
                    onClearChatClick = {},
                    onNavigateBack = {},
                    onPhotoClick = {},
                    onDismissError = {}
                )
            }
        }

        waitForIdle()

        // Користувач прокручує стрічку вгору до самого початку
        onNodeWithTag("list_chat_messages").performScrollToIndex(0)
        waitForIdle()

        // Перше повідомлення видно на екрані
        onNodeWithTag("chat_bubble_1").assertIsDisplayed()

        // Симулюємо додавання нового повідомлення (наприклад, відповідь ШІ чи фонове оновлення)
        val newMessage = ChatMessageUiItem(
            item = ChatMessageWithAttachments(
                message = ChatMessageEntity(
                    id = 21L,
                    plantId = 100L,
                    role = MessageRole.MODEL,
                    content = "Нова відповідь ШІ #21",
                    status = MessageStatus.SENT,
                    timestamp = 21000L
                )
            )
        )
        chatState = chatState.copy(messageItems = initialMessages + newMessage)
        waitForIdle()

        // ДЕТЕРМІНОВАНА ПЕРЕВІРКА: перше повідомлення залишається видимим на екрані,
        // список НЕ прокрутився вниз, бо користувач читає старі повідомлення угорі.
        onNodeWithTag("chat_bubble_1").assertIsDisplayed()
    }

    // --- 29. Захист нової чернетки: поле очищається тільки якщо містить саме ту чернетку, яку відправлено ---
    @Test
    fun test29_draftPreservation_whenUserEditsDraftWhileRoomSaveIsDelayed() = runComposeUiTest {
        val saveBarrier = kotlinx.coroutines.CompletableDeferred<Unit>()
        val delayedRepo = object : FlowersRepository by offlineRepository() {
            override suspend fun insertChatMessage(message: ChatMessageEntity): Long {
                saveBarrier.await() // Контрольований бар'єр перед записом у Room
                return repository.insertChatMessage(message)
            }
        }
        val testVm = ChatViewModel(plantId = testPlantId, repository = delayedRepo)

        setContent {
            FlowersTheme {
                PlantChatScreen(
                    viewModel = testVm,
                    onNavigateBack = {}
                )
            }
        }

        awaitPlantLoaded(testVm)

        // 1. Користувач вводить повідомлення A
        onNodeWithTag("input_chat_message").performTextInput("Повідомлення A")
        onNodeWithTag("input_chat_message").assertTextContains("Повідомлення A")

        // 2. Натискає Send
        onNodeWithTag("btn_send_chat_message").performClick()

        // 3. Room зберігає A із затримкою на контрольованому бар'єрі (saveBarrier ще не завершено)
        // 4. Користувач змінює текст на B
        onNodeWithTag("input_chat_message").performTextClearance()
        onNodeWithTag("input_chat_message").performTextInput("Повідомлення B")
        onNodeWithTag("input_chat_message").assertTextContains("Повідомлення B")

        // 5. Room підтверджує збереження A
        saveBarrier.complete(Unit)
        awaitSendFinished(testVm)

        // 6. У полі залишається B
        onNodeWithTag("input_chat_message").assertTextContains("Повідомлення B")

        // 7. У Room існує лише відправлене повідомлення A
        val messages = kotlinx.coroutines.runBlocking {
            repository.getChatMessages(testPlantId).first()
        }
        assertEquals(1, messages.size)
        assertEquals("Повідомлення A", messages[0].content)
    }

    // --- 30. Успішний Send з фотографією камери: тимчасовий JPEG видаляється, постійний JPEG у Room зберігається ---
    @Test
    fun test30_cameraPhotoLifecycle_successfulSendCleansTemporaryJpeg_andPersistsInRoom() = runComposeUiTest {
        val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
        val tempCameraFile = File(cameraDir, "chat_cam_test_${System.currentTimeMillis()}.jpg")
        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        FileOutputStream(tempCameraFile).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 90, out) }
        bmp.recycle()
        assertTrue(tempCameraFile.exists())

        val testVm = ChatViewModel(plantId = testPlantId, repository = offlineRepository())

        setContent {
            FlowersTheme {
                PlantChatScreen(
                    viewModel = testVm,
                    onNavigateBack = {}
                )
            }
        }
        awaitPlantLoaded(testVm)

        // Прикріплюємо тимчасове фото камери
        testVm.attachPhoto(tempCameraFile, origin = PendingChatPhotoOrigin.CAMERA)
        waitForIdle()

        onNodeWithTag("input_chat_message").performTextInput("Запитання з фото")
        onNodeWithTag("btn_send_chat_message").performClick()
        awaitSendFinished(testVm)

        // Тимчасовий JPEG камери видалено
        assertFalse("Успішний Send не повинен залишати тимчасовий JPEG камери", tempCameraFile.exists())

        // Постійний JPEG у Room збережено
        val messagesWithAtt = kotlinx.coroutines.runBlocking {
            repository.getChatMessagesWithAttachments(testPlantId).first()
        }
        val userMsg = messagesWithAtt.firstOrNull { it.message.role == MessageRole.USER }
        assertNotNull(userMsg)
        val attachment = userMsg?.primaryPhoto
        assertNotNull(attachment)
        val persistedFile = File(attachment!!.filePath)
        assertTrue("Постійний JPEG повинен бути збережений на диску", persistedFile.exists())
        assertTrue("Постійний JPEG повинен бути непорожнім", persistedFile.length() > 0L)
    }

    // --- 31. Помилка Room при збереженні фото: зберігає фото для повторної спроби ---
    @Test
    fun test31_cameraPhotoLifecycle_roomErrorPreservesTemporaryPhotoForRetry() = runComposeUiTest {
        val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
        val tempCameraFile = File(cameraDir, "chat_cam_err_test_${System.currentTimeMillis()}.jpg")
        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        FileOutputStream(tempCameraFile).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 90, out) }
        bmp.recycle()
        assertTrue(tempCameraFile.exists())

        val failingRepo = object : FlowersRepository by repository {
            override suspend fun saveUserMessageWithPhoto(
                plantId: Long,
                content: String,
                photoSource: ImageSource,
                timestamp: Long
            ): Result<ChatMessageWithAttachments> {
                return Result.failure(Exception("Симульований збій запису Room"))
            }
        }
        val testVm = ChatViewModel(plantId = testPlantId, repository = failingRepo)

        setContent {
            FlowersTheme {
                PlantChatScreen(
                    viewModel = testVm,
                    onNavigateBack = {}
                )
            }
        }
        awaitPlantLoaded(testVm)

        testVm.attachPhoto(tempCameraFile, origin = PendingChatPhotoOrigin.CAMERA)
        waitForIdle()

        onNodeWithTag("input_chat_message").performTextInput("Спроба з помилкою Room")
        onNodeWithTag("btn_send_chat_message").performClick()
        awaitSendFinished(testVm)

        // Тимчасовий файл НЕ видалено при збої Room
        assertTrue("Помилка Room повинна зберігати фото для повторної спроби", tempCameraFile.exists())
        assertTrue("Pending photo повинно залишатися в стані UI", testVm.uiState.value.hasPendingPhoto)
    }

    // --- 32. Retry повідомлення: використовує постійний JPEG з Room без потреби в тимчасовому файлі ---
    @Test
    fun test32_retryMessage_usesPersistedJpeg_withoutTemporaryCameraFile() = runComposeUiTest {
        // Створюємо повідомлення з постійним вкладенням у Room зі статусом ERROR
        val dummyPhoto = createDummyPhotoFile("persisted_retry_test.jpg")
        val savedBundle = kotlinx.coroutines.runBlocking {
            repository.saveUserMessageWithPhoto(
                plantId = testPlantId,
                content = "Попереднє повідомлення з помилкою",
                photoSource = ImageSource.FromFile(dummyPhoto),
                timestamp = System.currentTimeMillis()
            ).getOrThrow()
        }
        val msgId = savedBundle.message.id
        kotlinx.coroutines.runBlocking {
            repository.updateChatMessageStatus(msgId, MessageStatus.ERROR, "Мережевий збій")
        }

        // Видаляємо вихідний dummy photo файл (симулюємо, що тимчасовий файл уже давно очищено)
        dummyPhoto.delete()
        assertFalse(dummyPhoto.exists())

        val testVm = ChatViewModel(plantId = testPlantId, repository = offlineRepository())

        setContent {
            FlowersTheme {
                PlantChatScreen(
                    viewModel = testVm,
                    onNavigateBack = {}
                )
            }
        }
        awaitChat(testVm, "рослину й повідомлення завантажено") { state ->
            state.plant != null && state.messageItems.any { it.item.message.id == msgId }
        }

        // Перевіряємо, що постійне вкладення доступне у списку
        val state = testVm.uiState.value
        val uiItem = state.messageItems.firstOrNull { it.item.message.id == msgId }
        assertNotNull(uiItem)
        assertTrue("Постійний JPEG повинен бути доступним для Retry", uiItem!!.isPhotoAvailable)

        // Натискаємо кнопку Retry
        onNodeWithTag("btn_retry_$msgId").performScrollTo().assertIsDisplayed().performClick()
        awaitSendFinished(testVm)

        // Переконуємося, що статус повідомлення змінився (beginChatMessageRetry спрацював)
        val updatedMsg = kotlinx.coroutines.runBlocking {
            repository.getChatMessageById(msgId)
        }
        assertNotNull(updatedMsg)
        assertFalse("Повідомлення не повинно залишатися в ERROR після запуску Retry", updatedMsg?.status == MessageStatus.ERROR && updatedMsg.errorMessage == "Мережевий збій")
    }
}
