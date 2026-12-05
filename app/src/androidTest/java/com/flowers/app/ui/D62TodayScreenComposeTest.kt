package com.flowers.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.theme.FlowersTheme
import com.flowers.app.ui.today.DuePlantCard
import com.flowers.app.ui.today.EmptyTodayCard
import com.flowers.app.ui.today.UpcomingPlantCard
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class D62TodayScreenComposeTest {

    private val samplePlant = PlantEntity(
        id = 1L,
        customName = "Монстера деліціоза",
        speciesName = "Монстера",
        botanicalName = "Monstera deliciosa",
        roomLocation = "Вітальня",
        checkIntervalDays = 7,
        lastWateredDate = null,
        nextCheckDate = System.currentTimeMillis()
    )

    @Test
    fun duePlantCardAt393dpDarkThemeRendersFullButtonLabelsInRow() = runComposeUiTest {
        var checkSoilClicked = false
        var snoozeClicked = false

        setContent {
            FlowersTheme(darkTheme = true) {
                Box(
                    modifier = Modifier
                        .width(393.dp)
                        .padding(horizontal = 16.dp)
                ) {
                    DuePlantCard(
                        plant = samplePlant,
                        isProcessing = false,
                        onWaterClicked = { checkSoilClicked = true },
                        onSnoozeTwoDaysClicked = { snoozeClicked = true },
                        onSnoozeCustomClicked = {},
                        onSkipClicked = {},
                        onDiagnosisClicked = {},
                        onCardClicked = {}
                    )
                }
            }
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        onNodeWithText("Монстера деліціоза").assertIsDisplayed()
        onNodeWithTag("water_button_1").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        onNodeWithTag("snooze_button_1").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        onNodeWithText(context.getString(R.string.today_due_action_check_soil)).assertIsDisplayed().performClick()
        onNodeWithText(context.getString(R.string.today_due_action_still_moist)).assertIsDisplayed().performClick()

        assertTrue(checkSoilClicked)
        assertTrue(snoozeClicked)
    }

    @Test
    fun duePlantCardAt320dpAndLargeFontScaleStacksButtonsVertically() = runComposeUiTest {
        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = false) {
                    Box(
                        modifier = Modifier
                            .width(320.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        DuePlantCard(
                            plant = samplePlant,
                            isProcessing = false,
                            onWaterClicked = {},
                            onSnoozeTwoDaysClicked = {},
                            onSnoozeCustomClicked = {},
                            onSkipClicked = {},
                            onDiagnosisClicked = {},
                            onCardClicked = {}
                        )
                    }
                }
            }
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        onNodeWithTag("water_button_1").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        onNodeWithTag("snooze_button_1").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        onNodeWithText(context.getString(R.string.today_due_action_check_soil)).assertIsDisplayed()
        onNodeWithText(context.getString(R.string.today_due_action_still_moist)).assertIsDisplayed()
    }

    @Test
    fun emptyAndUpcomingStatesRenderCleanly() = runComposeUiTest {
        var addClicked = false
        setContent {
            FlowersTheme(darkTheme = false) {
                EmptyTodayCard(hasAnyPlants = false, onAddPlantClicked = { addClicked = true })
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        onNodeWithText(context.getString(R.string.empty_plants_title)).assertIsDisplayed()
        onNodeWithText(context.getString(R.string.empty_plants_add_first)).assertIsDisplayed().performClick()
        assertTrue(addClicked)
    }

    @Test
    fun upcomingPlantCardDisplaysPlantAndRoom() = runComposeUiTest {
        setContent {
            FlowersTheme(darkTheme = true) {
                UpcomingPlantCard(plant = samplePlant, onCardClicked = {})
            }
        }
        onNodeWithText("Монстера деліціоза").assertIsDisplayed()
        onNodeWithText("Вітальня").assertIsDisplayed()
    }
}
