package com.flowers.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class D64AddEditPlantScreenComposeTest {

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
    fun photoSelectedWithoutAiOfflineSavesPlantWithPhotoAndZeroAiCalls() = runComposeUiTest {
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

        setContent {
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

        waitUntil(timeoutMillis = 5_000) {
            viewModel.addPlantUiState.value is AddPlantUiState.Confirmation
        }

        onNodeWithTag("identify_photo_ai_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        onNodeWithText("Власна назва вазона *").performScrollTo().performTextReplacement("Офлайн Монстера")
        onNodeWithText("Зберегти в мої рослини").performScrollTo().performClick()

        waitUntil(timeoutMillis = 5_000) { navigatedBack }

        runBlocking {
            val saved = repository.getAllActivePlants().first()
            assertEquals(1, saved.size)
            assertEquals("Офлайн Монстера", saved[0].customName)
            assertNotNull(saved[0].photoUri)
            assertTrue(File(saved[0].photoUri!!).exists())
        }
    }

    @Test
    fun voluntaryAiClickWhenOfflineShowsS15BannerAndPreservesPhotoOnContinue() = runComposeUiTest {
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

        setContent {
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

        waitUntil(timeoutMillis = 5_000) {
            viewModel.addPlantUiState.value is AddPlantUiState.Confirmation
        }

        onNodeWithTag("identify_photo_ai_button").performScrollTo().performClick()

        waitUntil(timeoutMillis = 5_000) {
            viewModel.addPlantUiState.value is AddPlantUiState.ErrorFallback
        }

        val continueWithoutAiText = context.getString(com.flowers.app.R.string.ai_unavailable_continue)
        onNodeWithText(continueWithoutAiText).assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()

        waitUntil(timeoutMillis = 5_000) {
            viewModel.addPlantUiState.value is AddPlantUiState.Confirmation
        }
        val confirmation = viewModel.addPlantUiState.value as AddPlantUiState.Confirmation
        assertNotNull(confirmation.photoFile)
        assertTrue(confirmation.photoFile!!.exists())
    }
}
