package com.flowers.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.plants.PlantsListContent
import com.flowers.app.ui.plants.PlantsViewModel
import com.flowers.app.ui.plants.RoomLocationLocalizer
import com.flowers.app.ui.theme.FlowersTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class D63MyPlantsScreenComposeTest {

    private fun samplePlants(count: Int): List<PlantEntity> {
        val now = System.currentTimeMillis()
        return (1..count).map { idx ->
            PlantEntity(
                id = idx.toLong(),
                customName = "Рослина $idx",
                speciesName = "Фікус",
                roomLocation = if (idx % 2 == 0) "Спальня" else "Вітальня",
                checkIntervalDays = 7,
                photoUri = if (idx == 1) "missing/nonexistent_photo.jpg" else null,
                nextCheckDate = if (idx == 1) now - 1000L else now + 3 * 86_400_000L
            )
        }
    }

    @Test
    fun emptyStateRendersS03AndTriggersAddPlant() = runComposeUiTest {
        var addClicked = false
        setContent {
            FlowersTheme(darkTheme = false) {
                PlantsListContent(
                    plants = emptyList(),
                    rooms = listOf(PlantsViewModel.ROOM_ALL),
                    selectedRoom = PlantsViewModel.ROOM_ALL,
                    onRoomSelected = {},
                    onNavigateToAddPlant = { addClicked = true },
                    onNavigateToPlantDetail = {}
                )
            }
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        onNodeWithText(context.getString(R.string.empty_plants_title)).assertIsDisplayed()
        onNodeWithText(context.getString(R.string.empty_plants_add_first)).assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(addClicked)
    }

    @Test
    fun fivePlantsRenderGridSearchAndMissingPhotoInDarkTheme() = runComposeUiTest {
        var clickedPlantId = -1L
        val plants = samplePlants(5)
        setContent {
            FlowersTheme(darkTheme = true) {
                Box(modifier = Modifier.width(393.dp)) {
                    PlantsListContent(
                        plants = plants,
                        rooms = listOf(PlantsViewModel.ROOM_ALL, "Вітальня", "Спальня"),
                        selectedRoom = PlantsViewModel.ROOM_ALL,
                        onRoomSelected = {},
                        onNavigateToAddPlant = {},
                        onNavigateToPlantDetail = { clickedPlantId = it }
                    )
                }
            }
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        onNodeWithText(context.resources.getQuantityString(R.plurals.plants_count_label, 5, 5)).assertIsDisplayed()
        onNodeWithContentDescription(context.getString(R.string.photo_missing_placeholder)).assertIsDisplayed()
        onNodeWithText("${RoomLocationLocalizer.displayName(context, "Вітальня")} • ${context.getString(R.string.plants_status_check_today)}").assertIsDisplayed()
        onAllNodesWithText("${RoomLocationLocalizer.displayName(context, "Спальня")} • ${context.getString(R.string.plants_status_check_in_days, 3)}")[0].assertIsDisplayed()
        onNodeWithTag("plant_card_1").assertIsDisplayed().performClick()
        assertEquals(1L, clickedPlantId)

        onNodeWithTag("plants_search_toggle").performClick()
        onNodeWithTag("plants_search_input").performTextInput("Рослина 5")
        onNodeWithTag("plant_card_5").assertIsDisplayed()
        onAllNodesWithTag("plant_card_1").assertCountEquals(0)
        onNodeWithText(context.resources.getQuantityString(R.plurals.plants_count_label, 1, 1)).assertIsDisplayed()

        onNodeWithTag("plants_search_input").performTextInput("Неіснуюча")
        onNodeWithText(context.getString(R.string.plants_search_empty_title)).assertIsDisplayed()
        onNodeWithText(context.getString(R.string.plants_search_show_all)).performClick()
        onNodeWithText(context.resources.getQuantityString(R.plurals.plants_count_label, 5, 5)).assertIsDisplayed()
    }

    @Test
    fun twentyPlantsScrollCleanlyAt320dpAndLargeFontScale() = runComposeUiTest {
        val plants = samplePlants(20)
        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = false) {
                    Box(modifier = Modifier.width(320.dp)) {
                        PlantsListContent(
                            plants = plants,
                            rooms = listOf(PlantsViewModel.ROOM_ALL, "Вітальня", "Спальня"),
                            selectedRoom = PlantsViewModel.ROOM_ALL,
                            onRoomSelected = {},
                            onNavigateToAddPlant = {},
                            onNavigateToPlantDetail = {}
                        )
                    }
                }
            }
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        onNodeWithText(context.resources.getQuantityString(R.plurals.plants_count_label, 20, 20)).assertIsDisplayed()
        onNodeWithTag("plants_grid").performScrollToIndex(20)
        onNodeWithTag("plants_add_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }
}
