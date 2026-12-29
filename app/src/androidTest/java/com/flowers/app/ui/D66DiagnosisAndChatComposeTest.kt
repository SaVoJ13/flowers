package com.flowers.app.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.ChatMessageWithAttachments
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.remote.GeminiPlantService
import com.flowers.app.data.remote.NetworkChecker
import com.flowers.app.data.remote.PlantHealthDiagnosisResponse
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.ui.chat.ChatMessageUiItem
import com.flowers.app.ui.chat.ChatUiState
import com.flowers.app.ui.chat.ChatViewModel
import com.flowers.app.ui.chat.PlantChatContent
import com.flowers.app.ui.chat.PlantChatScreen
import com.flowers.app.ui.components.AiDisclaimerText
import com.flowers.app.ui.components.AiTexts
import com.flowers.app.ui.components.SafetyNotice
import com.flowers.app.ui.diagnosis.DiagnosisMode
import com.flowers.app.ui.diagnosis.DiagnosisViewModel
import com.flowers.app.ui.diagnosis.PhotoDiagnosisResultView
import com.flowers.app.ui.diagnosis.PhotoDiagnosisStep
import com.flowers.app.ui.diagnosis.PlantDiagnosisScreen
import com.flowers.app.ui.theme.FlowersTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class D66DiagnosisAndChatComposeTest {

    @Test
    fun diagnosisModeSelectionAndManualResultHaveZeroEmojisAndAccessibleButtons() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = createInMemoryDb(context)
        val store = ViewModelStore()
        try {
            val repository = createRepository(db, context)
            val plantId = runBlocking {
                repository.insertPlant(
                    PlantEntity(
                        customName = "Спатифілум",
                        roomLocation = "Вітальня",
                        lightLevel = "INDIRECT",
                        checkIntervalDays = 7,
                        nextCheckDate = System.currentTimeMillis()
                    )
                )
            }
            val viewModel = ViewModelProvider(
                store,
                DiagnosisViewModel.Factory(plantId = plantId, repository = repository)
            )[DiagnosisViewModel::class.java]

            setContent {
                FlowersTheme(darkTheme = false) {
                    PlantDiagnosisScreen(
                        viewModel = viewModel,
                        onNavigateBack = {}
                    )
                }
            }

            val photoModeTitle = context.getString(R.string.diagnosis_photo_mode_title)
            waitUntil(timeoutMillis = 5000L) {
                onAllNodesWithText(photoModeTitle).fetchSemanticsNodes().isNotEmpty()
            }
            onAllNodesWithText("📸", substring = true).assertCountEquals(0)
            onAllNodesWithText("📋", substring = true).assertCountEquals(0)

            onNodeWithTag("card_manual_diagnosis").performClick()
            assertEquals(DiagnosisMode.MANUAL_SYMPTOMS, viewModel.uiState.value.mode)

            val firstCategory = viewModel.uiState.value.categories.first()
            onNodeWithText(firstCategory.name_uk).performScrollTo().performClick()
            val firstSymptom = firstCategory.symptoms.first()
            onNodeWithText(firstSymptom.name_uk).performScrollTo().performClick()

            onNodeWithText(context.getString(R.string.diagnosis_probable_cause)).performScrollTo().assertIsDisplayed()
            onNodeWithText(context.getString(R.string.diagnosis_action_plan)).performScrollTo().assertIsDisplayed()
            onNodeWithText(context.getString(R.string.diagnosis_save_to_journal))
                .performScrollTo()
                .assertHeightIsAtLeast(48.dp)
            onAllNodesWithText("🔍", substring = true).assertCountEquals(0)
            onAllNodesWithText("⚡", substring = true).assertCountEquals(0)
        } finally {
            runOnIdle { store.clear() }
            db.close()
        }
    }

    @Test
    fun diagnosisOfflineErrorShowsS15BannerAndTransitionsToManualAt320dpDark() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val continueWithoutAi = context.getString(R.string.ai_unavailable_continue)
        val db = createInMemoryDb(context)
        val store = ViewModelStore()
        val samplePhoto = createDummyJpeg(context)
        try {
            val repository = createRepository(db, context, isOnline = false)
            val plantId = runBlocking {
                repository.insertPlant(
                    PlantEntity(
                        customName = "Фікус",
                        roomLocation = "Спальня",
                        lightLevel = "DIRECT",
                        checkIntervalDays = 5,
                        nextCheckDate = System.currentTimeMillis()
                    )
                )
            }
            val viewModel = ViewModelProvider(
                store,
                DiagnosisViewModel.Factory(plantId = plantId, repository = repository)
            )[DiagnosisViewModel::class.java]

            setContent {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
                ) {
                    FlowersTheme(darkTheme = true) {
                        Box(modifier = Modifier.width(320.dp)) {
                            PlantDiagnosisScreen(
                                viewModel = viewModel,
                                onNavigateBack = {}
                            )
                        }
                    }
                }
            }

            // Until the plant is read from the database, onConfirmAnalysis() does nothing.
            waitUntil(timeoutMillis = 5000L) {
                !viewModel.uiState.value.isLoading
            }

            runOnIdle {
                viewModel.selectMode(DiagnosisMode.PHOTO_DIAGNOSIS)
                viewModel.onPhotoSelected(samplePhoto)
            }
            waitUntil(timeoutMillis = 5000L) {
                viewModel.uiState.value.photoStep is PhotoDiagnosisStep.PreviewAndConfirm
            }
            runOnIdle {
                viewModel.onConfirmAnalysis()
            }

            waitUntil(timeoutMillis = 5000L) {
                onAllNodesWithText(continueWithoutAi).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText(continueWithoutAi)
                .performScrollTo()
                .assertHeightIsAtLeast(48.dp)
                .performClick()

            assertEquals(DiagnosisMode.MANUAL_SYMPTOMS, viewModel.uiState.value.mode)
        } finally {
            runOnIdle { store.clear() }
            db.close()
            samplePhoto.delete()
        }
    }

    @Test
    fun photoDiagnosisResultViewS10RendersWithoutShieldOrWarningEmojis() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val photoFile = createDummyJpeg(context)
        try {
            val diagnosis = PlantHealthDiagnosisResponse(
                probableCause = "Перелив ґрунту",
                confidence = "MEDIUM",
                visibleSymptoms = listOf("Жовті нижні листки"),
                alternativeCauses = listOf("Нестача світла"),
                firstAidSteps = listOf("Перевірити дренаж горщика"),
                followUpAdvice = "Перевірити ґрунт через 5 днів",
                preliminaryNotice = "Орієнтовна оцінка ШІ",
                isSafetySanitized = true
            )

            setContent {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
                ) {
                    FlowersTheme(darkTheme = false) {
                        Box(modifier = Modifier.width(320.dp)) {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                PhotoDiagnosisResultView(
                                    photoFile = photoFile,
                                    diagnosis = diagnosis,
                                    isSaving = false,
                                    saveErrorMessage = null,
                                    onSaveToHistory = {},
                                    onTryAnotherPhoto = {}
                                )
                            }
                        }
                    }
                }
            }

            onNodeWithText("Перелив ґрунту").assertIsDisplayed()
            onNodeWithText(context.getString(R.string.diagnosis_safe_first_aid)).performScrollTo().assertIsDisplayed()
            onNodeWithText("Орієнтовна оцінка ШІ").performScrollTo().assertIsDisplayed()
            onNodeWithTag("btn_save_diagnosis").performScrollTo().assertHeightIsAtLeast(48.dp)
            onNodeWithTag("btn_retry_photo").performScrollTo().assertHeightIsAtLeast(48.dp)
            onAllNodesWithText("🛡️", substring = true).assertCountEquals(0)
            onAllNodesWithText("⚠️", substring = true).assertCountEquals(0)
            onAllNodesWithText("📅", substring = true).assertCountEquals(0)
        } finally {
            photoFile.delete()
        }
    }

    @Test
    fun aiDisclaimerAndSafetyNoticeRenderWithoutDecorativeEmojis() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        setContent {
            FlowersTheme(darkTheme = true) {
                Column {
                    AiDisclaimerText()
                    SafetyNotice(toxic = true)
                    SafetyNotice(toxic = false)
                }
            }
        }

        onNodeWithText(context.getString(R.string.ai_disclaimer)).assertIsDisplayed()
        onNodeWithText(context.getString(R.string.ai_toxic_warning)).assertIsDisplayed()
        onNodeWithText(context.getString(R.string.ai_safety_not_verified)).assertIsDisplayed()
        onAllNodesWithText("🤖", substring = true).assertCountEquals(0)
        onAllNodesWithText("🐾", substring = true).assertCountEquals(0)
    }

    @Test
    fun plantChatContentRendersDisclaimerS15OfflineBannerAnd48dpRetryAt320dpDark() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val continueWithoutAi = context.getString(R.string.ai_unavailable_continue)
        val plant = PlantEntity(
            id = 5L,
            customName = "Заміокулькас",
            speciesName = "Заміокулькас",
            roomLocation = "Коридор",
            lightLevel = "SHADE",
            checkIntervalDays = 14,
            nextCheckDate = System.currentTimeMillis()
        )
        val failedMessage = ChatMessageUiItem(
            item = ChatMessageWithAttachments(
                message = ChatMessageEntity(
                    id = 42L,
                    plantId = 5L,
                    role = MessageRole.USER,
                    content = "Чому жовтіє лист?",
                    status = MessageStatus.ERROR,
                    errorMessage = "Немає з'єднання"
                ),
                attachments = emptyList()
            ),
            photoAvailability = null
        )
        var dismissCalled = false

        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        PlantChatContent(
                            uiState = ChatUiState(
                                plant = plant,
                                messageItems = listOf(failedMessage),
                                isLoading = false,
                                errorMessage = "Немає підключення до інтернету."
                            ),
                            inputText = "Моя чернетка питання",
                            onInputTextChange = {},
                            onSendMessage = {},
                            onAddPhotoClick = {},
                            onRemovePendingPhoto = {},
                            onRetryMessage = {},
                            onClearChatClick = {},
                            onNavigateBack = {},
                            onPhotoClick = {},
                            onDismissError = { dismissCalled = true }
                        )
                    }
                }
            }
        }

        onNodeWithText(context.getString(R.string.ai_disclaimer)).assertIsDisplayed()
        onNodeWithText(com.flowers.app.data.remote.AiErrorMapper.localize(context, "Немає підключення до інтернету.")).assertIsDisplayed()
        onNodeWithTag("input_chat_message").assertTextContains("Моя чернетка питання")
        onNodeWithTag("btn_retry_42").assertHeightIsAtLeast(48.dp)
        onNodeWithText(continueWithoutAi).performClick()
        assertTrue(dismissCalled)
    }

    @Test
    fun plantChatScreenOfflineSendActivatesS15BannerPreservesDraftAndRetry() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val continueWithoutAi = context.getString(R.string.ai_unavailable_continue)
        val db = createInMemoryDb(context)
        val store = ViewModelStore()
        try {
            val repository = createRepository(db, context, isOnline = false)
            val plantId = runBlocking {
                repository.insertPlant(
                    PlantEntity(
                        customName = "Антуріум",
                        roomLocation = "Вітальня",
                        lightLevel = "INDIRECT",
                        checkIntervalDays = 7,
                        nextCheckDate = System.currentTimeMillis()
                    )
                )
            }
            val viewModel = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return ChatViewModel(plantId = plantId, repository = repository) as T
                    }
                }
            )[ChatViewModel::class.java]

            setContent {
                FlowersTheme(darkTheme = false) {
                    PlantChatScreen(
                        viewModel = viewModel,
                        onNavigateBack = {}
                    )
                }
            }

            waitUntil(timeoutMillis = 5000L) {
                !viewModel.uiState.value.isLoading &&
                    onAllNodesWithText("Антуріум").fetchSemanticsNodes().isNotEmpty()
            }

            onNodeWithTag("input_chat_message").performTextInput("Як часто поливати?")
            waitForIdle()
            onNodeWithTag("btn_send_chat_message").performClick()

            waitUntil(timeoutMillis = 5000L) {
                viewModel.uiState.value.errorMessage != null &&
                    onAllNodesWithText(continueWithoutAi).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText(continueWithoutAi).assertIsDisplayed()

            onNodeWithTag("input_chat_message").performTextInput("Чернетка офлайн")
            onNodeWithText(continueWithoutAi).performClick()

            waitUntil(timeoutMillis = 5000L) {
                onAllNodesWithText(continueWithoutAi).fetchSemanticsNodes().isEmpty()
            }
            onNodeWithTag("input_chat_message").assertTextContains("Чернетка офлайн")
        } finally {
            runOnIdle { store.clear() }
            db.close()
        }
    }

    private fun createInMemoryDb(context: Context): FlowersDatabase {
        return Room.inMemoryDatabaseBuilder(context, FlowersDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    private fun createRepository(
        db: FlowersDatabase,
        context: Context,
        isOnline: Boolean = false
    ): FlowersRepositoryImpl {
        return FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context,
            chatMessageDao = db.chatMessageDao(),
            chatAttachmentDao = db.chatAttachmentDao(),
            geminiPlantService = GeminiPlantService(
                catalogDao = db.catalogDao(),
                carePodDao = db.carePodDao(),
                networkChecker = NetworkChecker { isOnline }
            )
        )
    }

    private fun createDummyJpeg(context: Context): File {
        val file = File(context.cacheDir, "d66_sample_${System.currentTimeMillis()}.jpg")
        val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()
        return file
    }
}
