package com.flowers.app.ui

import androidx.compose.foundation.layout.Box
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
    fun missingPhotoS16PreservesPassportActionsAndHistory() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val missingPhotoText = context.getString(R.string.photo_missing_placeholder)
        val addPhotoText = context.getString(R.string.photo_missing_add_action)
        val askAiText = context.getString(R.string.chat_action_ask_ai)

        var addPhotoClicked = false
        var waterClicked = false
        var chatClicked = false

        val plant = PlantEntity(
            id = 7L,
            customName = "Маммілярія Бокасана дуже довга назва",
            speciesName = "Маммілярія",
            botanicalName = "Mammillaria bocasana",
            roomLocation = "Вітальня",
            checkIntervalDays = 14,
            photoUri = "missing/deleted_photo.jpg",
            nextCheckDate = System.currentTimeMillis()
        )
        val events = listOf(
            CareEventEntity(id = 1L, plantId = 7L, eventType = "WATER", notes = "Полив проведено"),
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
                            onWaterClick = { waterClicked = true },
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
        onNodeWithText("Маммілярія Бокасана дуже довга назва").assertIsDisplayed()
        onNodeWithText("Полив").assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithTag("btn_ask_ai_chat").assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText(askAiText).assertExists()

        assertTrue(addPhotoClicked)
        assertTrue(waterClicked)
        assertTrue(chatClicked)
    }
}
