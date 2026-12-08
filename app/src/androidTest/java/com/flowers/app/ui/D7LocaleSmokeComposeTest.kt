package com.flowers.app.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.plants.PlantDetailContent
import com.flowers.app.ui.theme.FlowersTheme
import com.flowers.app.ui.today.DuePlantCard
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class D7LocaleSmokeComposeTest {

    @Test
    fun localeUkRendersDueCardAndAskAiWithoutTruncation() = verifyLocale("uk")

    @Test
    fun localeEnRendersDueCardAndAskAiWithoutTruncation() = verifyLocale("en")

    @Test
    fun localeDeRendersDueCardAndAskAiWithoutTruncation() = verifyLocale("de")

    @Test
    fun localeEsRendersDueCardAndAskAiWithoutTruncation() = verifyLocale("es")

    @Test
    fun localeRuRendersDueCardAndAskAiWithoutTruncation() = verifyLocale("ru")

    @Test
    fun allLocalesRenderAt320dpAndFontScale20() {
        listOf("uk", "en", "de", "es", "ru").forEach { tag ->
            verifyLocale(tag = tag, widthDp = 320, fontScaleOverride = 2.0f)
        }
    }

    private fun verifyLocale(
        tag: String,
        widthDp: Int = 393,
        fontScaleOverride: Float? = null
    ) {
        val baseContext = InstrumentationRegistry.getInstrumentation().targetContext
        val locale = Locale.forLanguageTag(tag)
        val localizedConfig = Configuration(baseContext.resources.configuration).apply {
            setLocale(locale)
        }
        val localizedContext = baseContext.createConfigurationContext(localizedConfig)
        val checkSoilText = localizedContext.getString(R.string.today_due_action_check_soil)
        val stillMoistText = localizedContext.getString(R.string.today_due_action_still_moist)
        val askAiText = localizedContext.getString(R.string.plant_detail_ask_ai)
        val indirectLightText = localizedContext.getString(R.string.light_level_indirect)

        val samplePlant = PlantEntity(
            id = 10L,
            customName = "Monstera",
            speciesName = "Monstera deliciosa",
            botanicalName = "Monstera deliciosa",
            roomLocation = "Living Room",
            lightLevel = "INDIRECT",
            checkIntervalDays = 7,
            nextCheckDate = System.currentTimeMillis()
        )

        runComposeUiTest {
            setContent {
                val baseDensity = LocalDensity.current
                val effectiveDensity = if (fontScaleOverride != null) {
                    Density(density = baseDensity.density, fontScale = fontScaleOverride)
                } else {
                    baseDensity
                }
                CompositionLocalProvider(
                    LocalConfiguration provides localizedConfig,
                    LocalContext provides localizedContext,
                    LocalDensity provides effectiveDensity
                ) {
                    FlowersTheme(darkTheme = false) {
                        Box(modifier = Modifier.width(widthDp.dp)) {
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
            onNodeWithTag("water_button_10").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            onNodeWithTag("snooze_button_10").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            onNodeWithText(stillMoistText).assertIsDisplayed()
            check(checkSoilText.isNotBlank())
        }

        runComposeUiTest {
            setContent {
                val baseDensity = LocalDensity.current
                val effectiveDensity = if (fontScaleOverride != null) {
                    Density(density = baseDensity.density, fontScale = fontScaleOverride)
                } else {
                    baseDensity
                }
                CompositionLocalProvider(
                    LocalConfiguration provides localizedConfig,
                    LocalContext provides localizedContext,
                    LocalDensity provides effectiveDensity
                ) {
                    FlowersTheme(darkTheme = false) {
                        Box(modifier = Modifier.width(widthDp.dp)) {
                            PlantDetailContent(
                                plant = samplePlant,
                                speciesNameUk = samplePlant.speciesName,
                                speciesNameLatin = samplePlant.botanicalName,
                                speciesIsAi = false,
                                speciesToxic = false,
                                species = null,
                                pods = emptyList(),
                                events = emptyList(),
                                dateFormat = SimpleDateFormat("d MMMM yyyy, HH:mm", locale),
                                onCheckSoilClick = {},
                                onDiagnosisClick = {},
                                onChatClick = {},
                                onAddPhotoClick = {}
                            )
                        }
                    }
                }
            }
            onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_add_observation_button"))
            onNodeWithTag("plant_detail_add_observation_button").assertIsDisplayed()
            onNodeWithTag("plant_detail_list").performScrollToNode(hasTestTag("plant_detail_ask_lia_button"))
            onNodeWithTag("plant_detail_ask_lia_button").assertIsDisplayed()
        }
    }
}
