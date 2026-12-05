package com.flowers.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.plants.PlantDetailContent
import com.flowers.app.ui.theme.FlowersTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class D65PlantDetailScreenComposeTest {

    @Test
    fun missingPhotoS16PreservesPassportActionsLightLabelAndHistoryAt320dpDark() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val missingPhotoText = context.getString(R.string.photo_missing_placeholder)
        val addPhotoText = context.getString(R.string.photo_missing_add_action)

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

        onNodeWithText(missingPhotoText).assertIsDisplayed()
        onNodeWithText(addPhotoText).assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText("Маммілярія Бокасана дуже довга назва").performScrollTo().assertIsDisplayed()
        onNodeWithText("Вітальня • Розсіяне світло • Кожні 14 дн.").performScrollTo().assertIsDisplayed()
        onNodeWithText("Перевірити ґрунт").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithTag("btn_ask_ai_chat").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText("Запитати AI").assertIsDisplayed()

        onNodeWithTag("plant_detail_list").performScrollToNode(hasText("Історія догляду (2)"))
        onNodeWithText("Історія догляду (2)").assertIsDisplayed()
        onNodeWithTag("plant_detail_list").performScrollToNode(hasText("Полив проведено"))
        onNodeWithText("Полив проведено").assertIsDisplayed()
        onNodeWithTag("plant_detail_list").performScrollToNode(hasText("Перевірку відкладено"))
        onNodeWithText("Перевірку відкладено").assertIsDisplayed()
        onNodeWithTag("plant_detail_list").performScrollToNode(hasText("Ґрунт вологий"))
        onNodeWithText("Ґрунт вологий").assertIsDisplayed()

        assertTrue(addPhotoClicked)
        assertTrue(checkSoilClicked)
        assertTrue(chatClicked)
    }

    @Test
    fun lightTheme393dpRowRendersDiagnosisAndAskAiWithoutTruncation() = runComposeUiTest {
        var diagnosisClicked = false
        val plant = PlantEntity(
            id = 8L,
            customName = "Монстера",
            speciesName = "Монстера деліціоза",
            botanicalName = "Monstera deliciosa",
            roomLocation = "Вітальня",
            lightLevel = "SHADE",
            checkIntervalDays = 7,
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

        onNodeWithText("Вітальня • Тінь • Кожні 7 дн.").assertIsDisplayed()
        onNodeWithText("Перевірити ґрунт").assertIsDisplayed()
        onNodeWithText("Діагностика").assertIsDisplayed().performClick()
        onNodeWithText("Запитати AI").assertIsDisplayed()
        assertTrue(diagnosisClicked)
    }
}
