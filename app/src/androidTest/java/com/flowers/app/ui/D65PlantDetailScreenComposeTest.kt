package com.flowers.app.ui

import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import com.flowers.app.data.backup.BackupRestoreLock
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.data.image.ImageProcessor
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.remote.GeminiPlantService
import com.flowers.app.data.remote.NetworkChecker
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.ui.plants.PlantDetailContent
import com.flowers.app.ui.plants.PlantDetailScreen
import com.flowers.app.ui.plants.PlantsViewModel
import com.flowers.app.ui.plants.RoomLocationLocalizer
import com.flowers.app.ui.theme.FlowersTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class D65PlantDetailScreenComposeTest {

    @Test
    fun missingPhotoS16PreservesPassportActionsLightLabelAndHistoryAt320dpDark() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val emptyGrowthText = context.getString(R.string.plant_detail_growth_empty_title)
        val addPhotoText = context.getString(R.string.chat_add_photo)

        var addPhotoClicked = false
        var checkSoilClicked = false
        var chatClicked = false

        val plant = PlantEntity(
            id = 7L,
            customName = "Маммілярія Бокасана дуже довга назва",
            speciesName = "Маммілярія",
            botanicalName = "Mammillaria bocasana",
            roomLocation = "Вітальня",
            lightLevel = "INDIRECT",
            checkIntervalDays = 14,
            photoUri = "missing/deleted_photo.jpg",
            nextCheckDate = System.currentTimeMillis()
        )
        val events = listOf(
            CareEventEntity(id = 1L, plantId = 7L, eventType = "WATER", notes = "Полив проведено вручну"),
            CareEventEntity(id = 2L, plantId = 7L, eventType = "DELAY", notes = "Ґрунт вологий")
        )

        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        PlantDetailContent(
                            plant = plant,
                            speciesNameUk = plant.speciesName,
                            speciesNameLatin = plant.botanicalName,
                            speciesIsAi = false,
                            speciesToxic = false,
                            species = null,
                            pods = emptyList(),
                            events = events,
                            dateFormat = SimpleDateFormat("d MMMM yyyy, HH:mm", Locale("uk")),
                            onCheckSoilClick = { checkSoilClicked = true },
                            onDiagnosisClick = {},
                            onChatClick = { chatClicked = true },
                            onAddPhotoClick = { addPhotoClicked = true }
                        )
                    }
                }
            }
        }

        onNodeWithTag("plant_detail_list").performScrollToNode(hasText("Маммілярія Бокасана дуже довга назва"))
        onNodeWithText("Маммілярія Бокасана дуже довга назва").assertIsDisplayed()
        onNodeWithText("Mammillaria bocasana").assertIsDisplayed()
        onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_add_observation_button"))
        onNodeWithTag("plant_detail_add_observation_button").assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_growth_history_button"))
        onNodeWithTag("plant_detail_growth_history_button").performClick()
        onNodeWithTag("plant_detail_list").performScrollToNode(hasText(emptyGrowthText))
        onNodeWithText(emptyGrowthText).assertIsDisplayed()
        onNodeWithText(addPhotoText).assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_ask_lia_button"))
        onNodeWithTag("plant_detail_ask_lia_button").performClick()

        val waterTitle = context.getString(R.string.plant_detail_event_water)
        val delayTitle = context.getString(R.string.plant_detail_event_delay)
        onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_care_history_button"))
        onNodeWithTag("plant_detail_care_history_button").performClick()
        onNodeWithTag("plant_detail_care_history_list").performScrollToNode(hasText(waterTitle))
        onNodeWithText(waterTitle).assertIsDisplayed()
        onNodeWithTag("plant_detail_care_history_list").performScrollToNode(hasText(delayTitle))
        onNodeWithText(delayTitle).assertIsDisplayed()
        onNodeWithTag("plant_detail_care_history_list").performScrollToNode(hasText("Ґрунт вологий"))
        onNodeWithText("Ґрунт вологий").assertIsDisplayed()

        assertTrue(addPhotoClicked)
        assertTrue(checkSoilClicked)
        assertTrue(chatClicked)
    }

    @Test
    fun lightTheme393dpRowRendersDiagnosisAndAskAiWithoutTruncation() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val missingPhotoText = context.getString(R.string.photo_missing_placeholder)
        val photoFile = createDummyJpegInFilesDir(context)
        try {
            var diagnosisClicked = false
            val plant = PlantEntity(
                id = 8L,
                customName = "Монстера",
                speciesName = "Монстера деліціоза",
                botanicalName = "Monstera deliciosa",
                roomLocation = "Вітальня",
                lightLevel = "SHADE",
                checkIntervalDays = 7,
                photoUri = photoFile.absolutePath,
                nextCheckDate = System.currentTimeMillis()
            )

            setContent {
                FlowersTheme(darkTheme = false) {
                    Box(modifier = Modifier.width(393.dp)) {
                        PlantDetailContent(
                            plant = plant,
                            speciesNameUk = plant.speciesName,
                            speciesNameLatin = plant.botanicalName,
                            speciesIsAi = false,
                            speciesToxic = false,
                            species = null,
                            pods = emptyList(),
                            events = emptyList(),
                            dateFormat = SimpleDateFormat("d MMMM yyyy, HH:mm", Locale("uk")),
                            onCheckSoilClick = {},
                            onDiagnosisClick = { diagnosisClicked = true },
                            onChatClick = {},
                            onAddPhotoClick = {}
                        )
                    }
                }
            }

            onAllNodesWithText(missingPhotoText).assertCountEquals(0)
            onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_diagnosis_button"))
            onNodeWithTag("plant_detail_ask_lia_button").assertIsDisplayed()
            onNodeWithText(context.getString(R.string.plant_detail_ask_ai)).assertIsDisplayed()
            onNodeWithTag("plant_detail_diagnosis_button").assertIsDisplayed().performClick()
            assertTrue(diagnosisClicked)
        } finally {
            photoFile.delete()
        }
    }

    @Test
    fun plantDetailScreenSoilCheckFlowWateringSnoozeAndDoubleTapGuard() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, FlowersDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repository = createRepository(db, context)
            val plantId = runBlocking {
                repository.insertPlant(
                    PlantEntity(
                        customName = "Фікус",
                        speciesName = "Фікус бенджаміна",
                        roomLocation = "Спальня",
                        lightLevel = "DIRECT",
                        checkIntervalDays = 5,
                        nextCheckDate = System.currentTimeMillis()
                    )
                )
            }
            val store = ViewModelStore()
            val viewModel = ViewModelProvider(
                store,
                PlantsViewModel.Factory(repository)
            )[PlantsViewModel::class.java]

            try {
                setContent {
                    FlowersTheme(darkTheme = false) {
                        PlantDetailScreen(
                            plantId = plantId,
                            viewModel = viewModel,
                            onNavigateBack = {},
                            onNavigateToDiagnosis = {}
                        )
                    }
                }

                val startCheck = context.getString(R.string.plant_detail_start_check)
                waitUntil(timeoutMillis = 5000L) {
                    onAllNodesWithTag("plant_detail_list").fetchSemanticsNodes().isNotEmpty()
                }

                onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_add_observation_button"))

                // 1. Start check -> Snooze 2 days
                onNodeWithText(startCheck).performClick()
                onNodeWithText(context.getString(R.string.plant_detail_soil_check_title)).assertIsDisplayed()
                onNodeWithText(context.getString(R.string.plant_detail_soil_still_moist_2d)).performClick()

                waitUntil(timeoutMillis = 5000L) {
                    runBlocking {
                        repository.getEventsForPlant(plantId).first().any { it.eventType == "DELAY" }
                    }
                }
                val eventsAfterSnooze = runBlocking { repository.getEventsForPlant(plantId).first() }
                assertEquals(1, eventsAfterSnooze.count { it.eventType == "DELAY" })
                assertEquals(0, eventsAfterSnooze.count { it.eventType == "WATER" })

                // 2. Start check -> S08 -> Water now
                onNodeWithText(startCheck).performClick()
                onNodeWithText(context.getString(R.string.plant_detail_soil_dry_water)).performClick()
                onNodeWithText(context.getString(R.string.today_water_dialog_title)).assertIsDisplayed()
                onNodeWithText(context.getString(R.string.today_water_dialog_confirm)).performClick()

                waitUntil(timeoutMillis = 5000L) {
                    runBlocking {
                        repository.getEventsForPlant(plantId).first().any { it.eventType == "WATER" }
                    }
                }

                // 3. Double-tap guard on concurrent performWatering
                val currentPlant = runBlocking { repository.getPlantById(plantId)!! }
                // Hold the write lock so the first tap is still in progress when the second arrives;
                // without it the in-memory database can finish the first one in between.
                val lockHeld = CompletableDeferred<Unit>()
                val release = CompletableDeferred<Unit>()
                val holder = CoroutineScope(Dispatchers.IO).launch {
                    BackupRestoreLock.global.withWriteLock {
                        lockHeld.complete(Unit)
                        release.await()
                    }
                }
                try {
                    runBlocking { lockHeld.await() }
                    runOnIdle {
                        viewModel.performWatering(currentPlant)
                        viewModel.performWatering(currentPlant)
                    }
                } finally {
                    release.complete(Unit)
                    runBlocking { holder.join() }
                }
                waitUntil(timeoutMillis = 5000L) {
                    runBlocking {
                        repository.getEventsForPlant(plantId).first().count { it.eventType == "WATER" } >= 2
                    }
                }
                val waterCount = runBlocking {
                    repository.getEventsForPlant(plantId).first().count { it.eventType == "WATER" }
                }
                assertEquals(2, waterCount)
            } finally {
                runOnIdle { store.clear() }
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun plantDetailScreenNotFoundShowsRecoveryButton() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, FlowersDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repository = createRepository(db, context)
            val store = ViewModelStore()
            val viewModel = ViewModelProvider(
                store,
                PlantsViewModel.Factory(repository)
            )[PlantsViewModel::class.java]
            var backClicked = false

            try {
                setContent {
                    FlowersTheme(darkTheme = false) {
                        PlantDetailScreen(
                            plantId = 999L,
                            viewModel = viewModel,
                            onNavigateBack = { backClicked = true },
                            onNavigateToDiagnosis = {}
                        )
                    }
                }

                val backToPlantsText = context.getString(R.string.plant_detail_back_to_plants)
                waitUntil(timeoutMillis = 5000L) {
                    onAllNodesWithText(backToPlantsText).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithText(backToPlantsText).performClick()
                assertTrue(backClicked)
            } finally {
                runOnIdle { store.clear() }
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun plantDetailScreenMissingPhotoRecoveryOpensChooserAndUpdatesPhotoLocally() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val addPhotoText = context.getString(R.string.chat_add_photo)
        val db = Room.inMemoryDatabaseBuilder(context, FlowersDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val tempDir = File(context.filesDir, "plants").apply { mkdirs() }
        try {
            val repository = createRepository(db, context)
            val processor = ImageProcessor(context, outputDirectory = tempDir)
            val store = ViewModelStore()
            val viewModel = ViewModelProvider(
                store,
                PlantsViewModel.Factory(repository, imageProcessorProvider = { processor })
            )[PlantsViewModel::class.java]

            try {
                val plantId = runBlocking {
                    val id = repository.insertPlant(
                        PlantEntity(
                            customName = "Орхідея",
                            roomLocation = "Кухня",
                            lightLevel = "INDIRECT",
                            checkIntervalDays = 7,
                            photoUri = null,
                            nextCheckDate = System.currentTimeMillis()
                        )
                    )
                    db.careEventDao().insertEvent(
                        CareEventEntity(plantId = id, eventType = "WATER", notes = "Попередній полив")
                    )
                    id
                }

                setContent {
                    FlowersTheme(darkTheme = false) {
                        PlantDetailScreen(
                            plantId = plantId,
                            viewModel = viewModel,
                            onNavigateBack = {},
                            onNavigateToDiagnosis = {}
                        )
                    }
                }

                val emptyGrowthTitle = context.getString(R.string.plant_detail_growth_empty_title)
                waitUntil(timeoutMillis = 5000L) {
                    onAllNodesWithTag("plant_detail_list").fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_growth_history_button"))
                onNodeWithTag("plant_detail_growth_history_button").performClick()
                onNodeWithTag("plant_detail_list").performScrollToNode(hasText(emptyGrowthTitle))
                onNodeWithText(addPhotoText).performClick()
                onNodeWithText(context.getString(R.string.plant_detail_update_photo_title)).assertIsDisplayed()
                onNodeWithText(context.getString(R.string.chat_choose_gallery)).assertIsDisplayed()
                onNodeWithText(context.getString(R.string.chat_take_photo)).assertIsDisplayed()

                val newJpeg = createDummyJpegInFilesDir(context)
                val cameraProbe = File(
                    File(context.cacheDir, "camera").apply { mkdirs() },
                    "detail_camera_probe_${System.currentTimeMillis()}.jpg"
                )
                try {
                    val cameraUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        cameraProbe
                    )
                    assertNotNull(cameraUri)

                    runOnIdle {
                        viewModel.updatePlantPhotoLocally(plantId, Uri.fromFile(newJpeg), context)
                    }
                    waitUntil(timeoutMillis = 5000L) {
                        runBlocking { !repository.getPlantById(plantId)?.photoUri.isNullOrBlank() }
                    }
                    val updated = runBlocking { repository.getPlantById(plantId)!! }
                    assertNotNull(updated.photoUri)
                    assertEquals("Орхідея", updated.customName)
                    assertEquals("Кухня", updated.roomLocation)
                    val events = runBlocking { repository.getEventsForPlant(plantId).first() }
                    assertEquals(1, events.size)

                    val emptyGrowthText = context.getString(R.string.plant_detail_growth_empty_title)
                    waitUntil(timeoutMillis = 5000L) {
                        onAllNodesWithText(emptyGrowthText).fetchSemanticsNodes().isEmpty()
                    }
                    onAllNodesWithText(emptyGrowthText).assertCountEquals(0)
                    updated.photoUri?.let { File(it).delete() }
                } finally {
                    newJpeg.delete()
                    cameraProbe.delete()
                }
            } finally {
                runOnIdle { store.clear() }
            }
        } finally {
            db.close()
        }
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

    private fun createDummyJpegInFilesDir(context: Context): File {
        val dir = File(context.filesDir, "plants").apply { mkdirs() }
        val file = File(dir, "d65_sample_${System.currentTimeMillis()}.jpg")
        val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()
        return file
    }
}
