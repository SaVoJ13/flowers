package com.flowers.app.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.home.GardenContent
import com.flowers.app.ui.home.PoisonScreen
import com.flowers.app.ui.theme.FlowersTheme
import com.flowers.app.ui.today.TodayUiState
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class GardenComposeTest {
    private val plant = PlantEntity(id = 1L, customName = "Monstera")

    @Test
    fun dueSoilCheckIsOfferedAndAskBarOpensLia() = runComposeUiTest {
        var checked: PlantEntity? = null
        var asked = 0
        setContent {
            FlowersTheme(darkTheme = false) {
                GardenContent(
                    TodayUiState(duePlants = listOf(plant), allPlants = listOf(plant)),
                    onAddPlant = {}, onProfile = {}, onPoison = {}, onPlant = {},
                    onAskLia = { asked++ }, onAskAboutPlant = {}, onCheckSoil = { checked = it }
                )
            }
        }
        onNodeWithTag("garden_check_button").performClick()
        onNodeWithTag("garden_ask_bar").assertIsDisplayed().performClick()
        assertEquals(plant, checked)
        assertEquals(1, asked)
    }

    @Test
    fun poisoningStaysReachableInAnEmptyGardenWithLargeFont() = runComposeUiTest {
        var opened = 0
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                FlowersTheme(darkTheme = false) {
                    GardenContent(
                        TodayUiState(), onAddPlant = {}, onProfile = {}, onPoison = { opened++ }, onPlant = {},
                        onAskLia = {}, onAskAboutPlant = {}, onCheckSoil = {}
                    )
                }
            }
        }
        onNodeWithTag("garden_screen").performScrollToNode(hasTestTag("poison_entry"))
        onNodeWithTag("poison_entry").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun poisonScreenShowsTheCallInstructionAndNeverCallsAPlantSafe() = runComposeUiTest {
        setContent {
            FlowersTheme(darkTheme = false) { PoisonScreen(listOf(plant), onBack = {}, onTellLia = {}) }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        onNodeWithText(context.getString(R.string.poison_call)).assertIsDisplayed()
        onNodeWithText(context.getString(R.string.poison_unknown)).assertExists()
        onAllNodesWithTag("poison_tell_lia")[0].assertExists()
    }
}
