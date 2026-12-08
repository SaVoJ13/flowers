package com.flowers.app.ui

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.ui.components.BottomNavBar
import com.flowers.app.ui.today.TodayScreen
import com.flowers.app.ui.today.TodayViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Android Compose UI інструментальні тести для TASK-054:
 * 1. Три розділи головної навігації (без Довідника).
 * 2. Адаптивні поради перевірки ґрунту на екрані Сьогодні.
 * 3. Дія «Ґрунт перевірено — Полито» з обов'язковим підтвердженням і записом WATER.
 * 4. Дія «Ще вологий — Відкласти на 2 дні» без зміни lastWateredDate і з записом DELAY.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SoilCheckAndNavigationComposeTest {

    private lateinit var context: Context
    private lateinit var db: FlowersDatabase
    private lateinit var testOutputDir: File
    private val viewModelStore = ViewModelStore()

    private inline fun <reified T : ViewModel> trackViewModel(crossinline creator: () -> T): T {
        val key = "test_${System.nanoTime()}_${T::class.java.name}"
        return ViewModelProvider(
            viewModelStore,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <M : ViewModel> create(modelClass: Class<M>): M = creator() as M
            }
        )[key, T::class.java]
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        testOutputDir = File(context.cacheDir, "soil_test_plants_${System.currentTimeMillis()}").apply { mkdirs() }

        db = Room.inMemoryDatabaseBuilder(context, FlowersDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            viewModelStore.clear()
        }
        db.close()
        if (::testOutputDir.isInitialized && testOutputDir.exists()) {
            testOutputDir.deleteRecursively()
        }
    }

    @Test
    fun testBottomNavBarDisplaysThreeTabsOnly() = runComposeUiTest {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val todayLabel = context.getString(com.flowers.app.R.string.nav_today)
        val plantsLabel = context.getString(com.flowers.app.R.string.nav_plants)
        val liaLabel = context.getString(com.flowers.app.R.string.nav_lia)
        val settingsLabel = context.getString(com.flowers.app.R.string.nav_settings)
        val catalogLabel = context.getString(com.flowers.app.R.string.nav_catalog)

        setContent {
            val navController = rememberNavController()
            BottomNavBar(navController = navController)
        }

        onNodeWithText(todayLabel).assertIsDisplayed()
        onNodeWithText(plantsLabel).assertIsDisplayed()
        onNodeWithText(liaLabel).assertIsDisplayed()
        // Перевіряємо, що Налаштування та Довідник не присутні у BottomNavBar
        onAllNodesWithText(settingsLabel).assertCountEquals(0)
        onAllNodesWithText(catalogLabel).assertCountEquals(0)
    }

    @Test
    fun testTodayScreenDisplaysAdaptiveAdviceAndButtons() = runComposeUiTest {
        val now = System.currentTimeMillis()
        val plant = PlantEntity(
            customName = "Монстера тестова",
            speciesName = "Монстера",
            botanicalName = "Monstera deliciosa",
            roomLocation = "Спальня",
            checkIntervalDays = 7,
            lastWateredDate = null,
            nextCheckDate = now - 1000L
        )

        val insertedId = runBlocking { db.plantDao().insertPlant(plant) }

        val repository = FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context
        )
        val viewModel = trackViewModel { TodayViewModel(repository) }

        setContent {
            TodayScreen(
                viewModel = viewModel,
                onNavigateToAddPlant = {},
                onNavigateToPlantDetail = {},
                onNavigateToDiagnosis = {}
            )
        }

        // Очікуємо завантаження даних із бази Room у StateFlow
        waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.duePlants.isNotEmpty()
        }

        onNodeWithTag("today_plant_hero").assertIsDisplayed()
        onNodeWithText("Монстера тестова").assertIsDisplayed()
        onNodeWithTag("today_primary_action_card").assertIsDisplayed()
        onNodeWithTag("today_primary_action_button").assertIsDisplayed()
        onNodeWithText(context.getString(com.flowers.app.R.string.calm_more_details)).performClick()
        val expectedAdvice = com.flowers.app.ui.settings.AppLanguageManager
            .wrapContextWithSavedLocale(context)
            .getString(com.flowers.app.R.string.soil_advice_aroid)
        onNodeWithText(expectedAdvice, substring = true).assertIsDisplayed()
    }

    @Test
    fun testWateringFlowRequiresConfirmationAndSavesWaterEvent() = runComposeUiTest {
        val now = System.currentTimeMillis()
        val plant = PlantEntity(
            customName = "Фікус на вікні",
            speciesName = "Фікус",
            roomLocation = "Вітальня",
            checkIntervalDays = 5,
            lastWateredDate = null,
            nextCheckDate = now - 5000L
        )
        val plantId = runBlocking { db.plantDao().insertPlant(plant) }

        val repository = FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context
        )
        val viewModel = trackViewModel { TodayViewModel(repository) }

        setContent {
            TodayScreen(
                viewModel = viewModel,
                onNavigateToAddPlant = {},
                onNavigateToPlantDetail = {},
                onNavigateToDiagnosis = {}
            )
        }

        // Очікуємо готовності стану
        waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.duePlants.isNotEmpty()
        }

        // 1. Натискаємо головну кнопку «Перевірив», далі «Ґрунт сухий — Полити»
        onNodeWithTag("today_primary_action_button").performClick()
        onNodeWithTag("soil_dry_water_button").performClick()

        // 2. З'являється діалог явного підтвердження
        waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.plantToConfirmWatering != null
        }
        onNodeWithText(context.getString(com.flowers.app.R.string.today_water_dialog_title)).assertIsDisplayed()
        onNodeWithTag("confirm_water_button").assertIsDisplayed()

        // 3. Підтверджуємо реальний полив
        onNodeWithTag("confirm_water_button").performClick()

        // 4. Очікуємо асинхронного збереження події в Room
        waitUntil(timeoutMillis = 5_000) {
            runBlocking { db.careEventDao().getEventsForPlant(plantId).first().isNotEmpty() }
        }

        // 5. Перевіряємо базу даних
        val updatedPlant = runBlocking { db.plantDao().getPlantById(plantId) }
        assertNotNull(updatedPlant)
        assertNotNull(updatedPlant!!.lastWateredDate)
        assertTrue(updatedPlant.nextCheckDate > now)

        val events = runBlocking { db.careEventDao().getEventsForPlant(plantId).first() }
        assertEquals(1, events.size)
        assertEquals("WATER", events.first().eventType)
    }

    @Test
    fun testSnoozeTwoDaysDoesNotModifyLastWateredDateAndPostponesCheck() = runComposeUiTest {
        val now = System.currentTimeMillis()
        val plant = PlantEntity(
            customName = "Заміокулькас офісний",
            speciesName = "Заміокулькас",
            roomLocation = "Кабінет",
            checkIntervalDays = 14,
            lastWateredDate = null,
            nextCheckDate = now - 2000L
        )
        val plantId = runBlocking { db.plantDao().insertPlant(plant) }

        val repository = FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context
        )
        val viewModel = trackViewModel { TodayViewModel(repository) }

        setContent {
            TodayScreen(
                viewModel = viewModel,
                onNavigateToAddPlant = {},
                onNavigateToPlantDetail = {},
                onNavigateToDiagnosis = {}
            )
        }

        // Очікуємо готовності стану
        waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.duePlants.isNotEmpty()
        }

        // Натискаємо головну кнопку «Перевірив», далі «Ще вологий (на 2 дні)»
        onNodeWithTag("today_primary_action_button").performClick()
        onNodeWithTag("soil_moist_snooze_button").performClick()

        // Очікуємо асинхронного запису події в Room
        waitUntil(timeoutMillis = 5_000) {
            runBlocking { db.careEventDao().getEventsForPlant(plantId).first().isNotEmpty() }
        }

        // Перевіряємо базу даних
        val updatedPlant = runBlocking { db.plantDao().getPlantById(plantId) }
        assertNotNull(updatedPlant)
        // КРИТИЧНО: lastWateredDate НЕ повинна стати фіктивною датою, має лишитися null!
        assertNull(updatedPlant!!.lastWateredDate)
        assertTrue(updatedPlant.nextCheckDate > now)

        val events = runBlocking { db.careEventDao().getEventsForPlant(plantId).first() }
        assertEquals(1, events.size)
        assertEquals("DELAY", events.first().eventType)
        assertEquals(2, events.first().daysDelayed)
    }
}
