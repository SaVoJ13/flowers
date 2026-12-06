package com.flowers.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flowers.app.R
import com.flowers.app.data.image.ImageProcessor
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.remote.GeminiPlantService
import com.flowers.app.data.remote.NetworkChecker
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.ui.plants.AddEditPlantScreen
import com.flowers.app.ui.plants.AddPlantUiState
import com.flowers.app.ui.plants.PlantsViewModel
import com.flowers.app.ui.theme.FlowersTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class D64AddEditPlantScreenComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: FlowersDatabase
    private lateinit var testOutputDir: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FlowersDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testOutputDir = File(context.cacheDir, "d64_test_photos_${System.currentTimeMillis()}").apply {
            mkdirs()
        }
    }

    @After
    fun tearDown() {
        db.close()
        testOutputDir.deleteRecursively()
    }

    private fun createDummyJpeg(): File {
        val file = File(testOutputDir, "sample_plant.jpg")
        val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()
        return file
    }

    @Test
    fun photoSelectedWithoutAiOfflineSavesPlantWithPhotoAndZeroAiCalls() {
        val repository = FlowersRepositoryImpl(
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
        val processor = ImageProcessor(context, outputDirectory = testOutputDir)
        val viewModel = PlantsViewModel(repository, imageProcessorProvider = { processor })
        var navigatedBack = false

        composeRule.setContent {
            FlowersTheme(darkTheme = false) {
                AddEditPlantScreen(
                    plantId = null,
                    viewModel = viewModel,
                    repository = repository,
                    onNavigateBack = { navigatedBack = true }
                )
            }
        }

        val sourceJpeg = createDummyJpeg()
        viewModel.onPhotoSelectedWithoutAi(Uri.fromFile(sourceJpeg), context)

        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.addPlantUiState.value is AddPlantUiState.Confirmation
        }

        composeRule.onNodeWithTag("identify_photo_ai_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText(context.getString(R.string.add_plant_field_custom_name))
            .performScrollTo()
            .performTextReplacement("Офлайн Монстера")
        composeRule.onNodeWithText(context.getString(R.string.add_plant_save_cta))
            .performScrollTo()
            .performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { navigatedBack }

        runBlocking {
            val saved = repository.getAllActivePlants().first()
            assertEquals(1, saved.size)
            assertEquals("Офлайн Монстера", saved[0].customName)
            assertNotNull(saved[0].photoUri)
            assertTrue(File(saved[0].photoUri!!).exists())
        }
    }

    @Test
    fun voluntaryAiClickWhenOfflineShowsS15BannerAndPreservesDraftAndPhotoOnContinue() {
        val repository = FlowersRepositoryImpl(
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
        val processor = ImageProcessor(context, outputDirectory = testOutputDir)
        val viewModel = PlantsViewModel(repository, imageProcessorProvider = { processor })

        composeRule.setContent {
            FlowersTheme(darkTheme = true) {
                AddEditPlantScreen(
                    plantId = null,
                    viewModel = viewModel,
                    repository = repository,
                    onNavigateBack = {}
                )
            }
        }

        val sourceJpeg = createDummyJpeg()
        viewModel.onPhotoSelectedWithoutAi(Uri.fromFile(sourceJpeg), context)

        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.addPlantUiState.value is AddPlantUiState.Confirmation
        }

        composeRule.onNodeWithText(context.getString(R.string.add_plant_field_custom_name))
            .performScrollTo()
            .performTextReplacement("Моя драцена")
        composeRule.onNodeWithTag("identify_photo_ai_button")
            .performScrollTo()
            .performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.addPlantUiState.value is AddPlantUiState.ErrorFallback
        }

        val continueWithoutAiText = context.getString(com.flowers.app.R.string.ai_unavailable_continue)
        composeRule.onNodeWithText(continueWithoutAiText)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.addPlantUiState.value is AddPlantUiState.Confirmation
        }
        composeRule.onNodeWithText("Моя драцена").assertExists()
        val confirmation = viewModel.addPlantUiState.value as AddPlantUiState.Confirmation
        assertNotNull(confirmation.photoFile)
        assertTrue(confirmation.photoFile!!.exists())
    }

    @Test
    fun rotationRestoresFormDraftAndPhoto() {
        val repository = FlowersRepositoryImpl(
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
        val processor = ImageProcessor(context, outputDirectory = testOutputDir)
        val viewModel = PlantsViewModel(repository, imageProcessorProvider = { processor })
        val restorationTester = StateRestorationTester(composeRule)

        restorationTester.setContent {
            FlowersTheme(darkTheme = false) {
                AddEditPlantScreen(
                    plantId = null,
                    viewModel = viewModel,
                    repository = repository,
                    onNavigateBack = {}
                )
            }
        }

        val sourceJpeg = createDummyJpeg()
        viewModel.onPhotoSelectedWithoutAi(Uri.fromFile(sourceJpeg), context)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.addPlantUiState.value is AddPlantUiState.Confirmation
        }

        composeRule.onNodeWithText(context.getString(R.string.add_plant_field_custom_name))
            .performScrollTo()
            .performTextReplacement("Повернутий Фікус")
        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("Повернутий Фікус").assertExists()
        val confirmation = viewModel.addPlantUiState.value as AddPlantUiState.Confirmation
        assertNotNull(confirmation.photoFile)
        assertTrue(confirmation.photoFile!!.exists())
    }

    @Test
    fun voluntaryAiClickWhenOnlinePopulatesAiIdentifiedFields() {
        val stubGemini = GeminiPlantService(
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            networkChecker = NetworkChecker { true },
            generateMultimodal = { _, _ ->
                """
                {
                  "is_plant": true,
                  "name_uk": "Монстера деліціоза",
                  "name_latin": "Monstera deliciosa",
                  "confidence": "HIGH",
                  "description": "Тропічна ліана",
                  "light_level": "INDIRECT",
                  "default_check_interval_days": 7,
                  "watering_advice": "Перевіряйте верхні 3 см ґрунту",
                  "soil_type": "Легкий субстрат для ароїдних",
                  "toxicity_info": "Токсична для котів і собак",
                  "alternative_species": []
                }
                """.trimIndent()
            }
        )
        val repository = FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context,
            geminiPlantService = stubGemini
        )
        val processor = ImageProcessor(context, outputDirectory = testOutputDir)
        val viewModel = PlantsViewModel(repository, imageProcessorProvider = { processor })

        composeRule.setContent {
            FlowersTheme(darkTheme = false) {
                AddEditPlantScreen(
                    plantId = null,
                    viewModel = viewModel,
                    repository = repository,
                    onNavigateBack = {}
                )
            }
        }

        val sourceJpeg = createDummyJpeg()
        viewModel.onPhotoSelectedWithoutAi(Uri.fromFile(sourceJpeg), context)

        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.addPlantUiState.value is AddPlantUiState.Confirmation
        }

        composeRule.onNodeWithTag("identify_photo_ai_button")
            .performScrollTo()
            .performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            val state = viewModel.addPlantUiState.value
            state is AddPlantUiState.Confirmation &&
                state.identification.nameUk == "Монстера деліціоза"
        }

        composeRule.onNodeWithText(context.getString(R.string.add_plant_badge_conf_high)).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Монстера деліціоза").assertCountEquals(2)
        composeRule.onNodeWithText("Monstera deliciosa").assertExists()
    }
}
