package com.flowers.app.ui

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.remote.GeminiPlantService
import com.flowers.app.data.remote.NetworkChecker
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.ui.chat.ChatUiState
import com.flowers.app.ui.chat.PlantChatContent
import com.flowers.app.ui.components.AiDisclaimerText
import com.flowers.app.ui.components.AiTexts
import com.flowers.app.ui.components.SafetyNotice
import com.flowers.app.ui.diagnosis.DiagnosisMode
import com.flowers.app.ui.diagnosis.DiagnosisViewModel
import com.flowers.app.ui.diagnosis.PlantDiagnosisScreen
import com.flowers.app.ui.theme.FlowersTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class D66DiagnosisAndChatComposeTest {

    @Test
    fun diagnosisModeSelectionAndManualResultHaveZeroEmojisAndAccessibleButtons() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = createInMemoryDb(context)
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
            val viewModel = DiagnosisViewModel(plantId = plantId, repository = repository)

            setContent {
                FlowersTheme(darkTheme = false) {
                    PlantDiagnosisScreen(
                        viewModel = viewModel,
                        onNavigateBack = {}
                    )
                }
            }

            waitUntil(timeoutMillis = 5000L) {
                onAllNodesWithText("Діагностика за фото (ШІ)").fetchSemanticsNodes().isNotEmpty()
            }
            onAllNodesWithText("📸", substring = true).assertCountEquals(0)
            onAllNodesWithText("📋", substring = true).assertCountEquals(0)

            onNodeWithTag("card_manual_diagnosis").performClick()
            assertEquals(DiagnosisMode.MANUAL_SYMPTOMS, viewModel.uiState.value.mode)

            val firstCategory = viewModel.uiState.value.categories.first()
            onNodeWithText(firstCategory.name_uk).performScrollTo().performClick()
            val firstSymptom = firstCategory.symptoms.first()
            onNodeWithText(firstSymptom.name_uk).performScrollTo().performClick()

            onNodeWithText("Ймовірна причина:").performScrollTo().assertIsDisplayed()
            onNodeWithText("Покроковий план дій:").performScrollTo().assertIsDisplayed()
            onNodeWithText("Зберегти результат у журнал")
                .performScrollTo()
                .assertHeightIsAtLeast(48.dp)
            onAllNodesWithText("🔍", substring = true).assertCountEquals(0)
            onAllNodesWithText("⚡", substring = true).assertCountEquals(0)
        } finally {
            db.close()
        }
    }

    @Test
    fun aiDisclaimerAndSafetyNoticeRenderWithoutDecorativeEmojis() = runComposeUiTest {
        setContent {
            FlowersTheme(darkTheme = true) {
                androidx.compose.foundation.layout.Column {
                    AiDisclaimerText()
                    SafetyNotice(toxic = true)
                    SafetyNotice(toxic = false)
                }
            }
        }

        onNodeWithText(AiTexts.DISCLAIMER).assertIsDisplayed()
        onNodeWithText(AiTexts.TOXIC_WARNING).assertIsDisplayed()
        onNodeWithText(AiTexts.SAFETY_NOT_VERIFIED).assertIsDisplayed()
        onAllNodesWithText("🤖", substring = true).assertCountEquals(0)
        onAllNodesWithText("🐾", substring = true).assertCountEquals(0)
    }

    @Test
    fun plantChatContentRendersCleanHeaderInputAndDisclaimer() = runComposeUiTest {
        val plant = PlantEntity(
            id = 5L,
            customName = "Заміокулькас",
            speciesName = "Заміокулькас",
            roomLocation = "Коридор",
            lightLevel = "SHADE",
            checkIntervalDays = 14,
            nextCheckDate = System.currentTimeMillis()
        )

        setContent {
            FlowersTheme(darkTheme = false) {
                PlantChatContent(
                    uiState = ChatUiState(plant = plant, isLoading = false),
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

        onNodeWithText("Заміокулькас").assertIsDisplayed()
        onNodeWithTag("input_chat_message").assertIsDisplayed()
        onNodeWithTag("btn_send_chat_message").assertIsDisplayed()
        onAllNodesWithText("🤖", substring = true).assertCountEquals(0)
    }

    private fun createInMemoryDb(context: Context): FlowersDatabase {
        return Room.inMemoryDatabaseBuilder(context, FlowersDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    private fun createRepository(db: FlowersDatabase, context: Context): FlowersRepositoryImpl {
        return FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context,
            geminiPlantService = GeminiPlantService(
                catalogDao = db.catalogDao(),
                carePodDao = db.carePodDao(),
                networkChecker = NetworkChecker { false }
            )
        )
    }
}
