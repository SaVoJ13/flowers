package com.flowers.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flowers.app.R
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.remote.GeminiPlantService
import com.flowers.app.data.remote.NetworkChecker
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.ui.lia.LiaScreen
import com.flowers.app.ui.lia.LiaViewModel
import com.flowers.app.ui.plants.PlantDetailContent
import com.flowers.app.ui.theme.FlowersTheme
import com.flowers.app.ui.today.TodayScreen
import com.flowers.app.ui.today.TodayViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class CalmCoachUiComposeTest {

    private lateinit var context: Context
    private lateinit var db: FlowersDatabase
    private lateinit var repository: FlowersRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FlowersDatabase::class.java).build()
        val gemini = GeminiPlantService(
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            networkChecker = object : NetworkChecker {
                override fun isOnline(): Boolean = false
            }
        )
        repository = FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context,
            chatMessageDao = db.chatMessageDao(),
            geminiPlantService = gemini,
            chatAttachmentDao = db.chatAttachmentDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun todayScreen_profileButtonOpensSettings_andShowsHeroAndPrimaryAction() = runComposeUiTest {
        val now = System.currentTimeMillis()
        runBlocking {
            db.plantDao().insertPlant(
                PlantEntity(
                    customName = "Монстера",
                    speciesName = "Monstera deliciosa",
                    nextCheckDate = now - 1000L
                )
            )
        }
        val vm = TodayViewModel(repository)
        var settingsOpened = false

        setContent {
            FlowersTheme {
                TodayScreen(
                    viewModel = vm,
                    onNavigateToAddPlant = {},
                    onNavigateToSettings = { settingsOpened = true },
                    onNavigateToLia = {}
                )
            }
        }

        onNodeWithTag("profile_settings_button").assertIsDisplayed().performClick()
        assertTrue(settingsOpened)
        assertTaskRowShown()
    }

    /** The row is loaded from the database after the first frame and may start below the fold. */
    @OptIn(ExperimentalTestApi::class)
    private fun ComposeUiTest.assertTaskRowShown() {
        waitUntil(timeoutMillis = 5_000) {
            runCatching { onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("today_task_row")) }.isSuccess
        }
        onNodeWithTag("today_task_row").assertIsDisplayed()
    }

    @Test
    fun todayScreen_supportsNarrow320dpAndLargeFontScale() = runComposeUiTest {
        val now = System.currentTimeMillis()
        runBlocking {
            db.plantDao().insertPlant(
                PlantEntity(
                    customName = "Фікус Еластіка",
                    nextCheckDate = now - 1000L
                )
            )
        }
        val vm = TodayViewModel(repository)

        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f)
            ) {
                FlowersTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        TodayScreen(
                            viewModel = vm,
                            onNavigateToAddPlant = {},
                        )
                    }
                }
            }
        }

        onNodeWithTag("profile_settings_button").assertIsDisplayed()
        assertTaskRowShown()
    }

    @Test
    fun liaScreen_showsHeaderPlantCountQuickPromptsAndInput() = runComposeUiTest {
        runBlocking {
            db.plantDao().insertPlant(PlantEntity(customName = "Орхідея"))
            db.plantDao().insertPlant(PlantEntity(customName = "Алое"))
        }
        val vm = LiaViewModel(
            repository = repository,
            savedStateHandle = SavedStateHandle(),
            language = "uk"
        )

        setContent {
            FlowersTheme {
                LiaScreen(
                    viewModel = vm,
                    onNavigateToAddPlant = {},
                    onNavigateToDiagnosis = {}
                )
            }
        }

        onNodeWithText(context.getString(R.string.lia_title)).assertIsDisplayed()
        onNodeWithTag("lia_plant_context_selector").assertIsDisplayed()
        onNodeWithTag("lia_quick_prompts").assertIsDisplayed()
        onNodeWithTag("lia_input_field").assertIsDisplayed()
        onNodeWithTag("lia_send_button").assertIsDisplayed()
    }

    @Test
    fun plantDetailContent_showsObservationActionInsightAndEmptyGrowthHistory() = runComposeUiTest {
        val plant = PlantEntity(
            id = 1L,
            customName = "Монстера",
            botanicalName = "Monstera deliciosa",
            aiConfidence = "HIGH"
        )
        val dateFormat = SimpleDateFormat("d MMMM yyyy, HH:mm", Locale.getDefault())

        setContent {
            FlowersTheme {
                PlantDetailContent(
                    plant = plant,
                    speciesNameUk = "Монстера",
                    speciesNameLatin = "Monstera deliciosa",
                    speciesIsAi = true,
                    speciesToxic = false,
                    species = null,
                    pods = emptyList(),
                    events = emptyList(),
                    dateFormat = dateFormat,
                    onCheckSoilClick = {},
                    onDiagnosisClick = {},
                    onChatClick = {}
                )
            }
        }

        onNodeWithTag("plant_detail_growth_history").assertDoesNotExist()
        onNodeWithTag("plant_detail_ask_lia_button").assertIsDisplayed()
        onNodeWithTag("plant_detail_diagnosis_button").assertIsDisplayed()
        onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_growth_history_button"))
        onNodeWithTag("plant_detail_growth_history_button").performClick()
        onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_growth_history"))
        onNodeWithTag("plant_detail_growth_history").assertIsDisplayed()
        onNodeWithText(context.getString(R.string.plant_detail_growth_empty_title)).assertIsDisplayed()
        onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_care_history_button"))
        onNodeWithTag("plant_detail_care_history_button").performClick()
        onNodeWithText(context.getString(R.string.plant_detail_history_empty)).assertIsDisplayed()
    }
}
