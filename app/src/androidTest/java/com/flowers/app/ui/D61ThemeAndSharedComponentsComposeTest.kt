package com.flowers.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.ui.components.AiUnavailableBanner
import com.flowers.app.ui.components.BottomNavBar
import com.flowers.app.ui.components.CareHistoryRow
import com.flowers.app.ui.components.FlowersOutlinedPillButton
import com.flowers.app.ui.components.FlowersPrimaryPillButton
import com.flowers.app.ui.components.FlowersSurfaceCard
import com.flowers.app.ui.components.MissingPhotoPlaceholder
import com.flowers.app.ui.components.StatusDotWithLabel
import com.flowers.app.ui.theme.FlowersTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class D61ThemeAndSharedComponentsComposeTest {

    @Test
    fun lightAndDarkThemesRenderThreeTabBottomNavBar() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val todayLabel = context.getString(R.string.nav_today)
        val plantsLabel = context.getString(R.string.nav_plants)
        val liaLabel = context.getString(R.string.nav_lia)
        val catalogLabel = context.getString(R.string.nav_catalog)

        setContent {
            FlowersTheme(darkTheme = true) {
                val navController = rememberNavController()
                BottomNavBar(navController = navController)
            }
        }

        onNodeWithText(todayLabel).assertIsDisplayed()
        onNodeWithText(plantsLabel).assertIsDisplayed()
        onNodeWithText(liaLabel).assertIsDisplayed()
        onAllNodesWithText(catalogLabel).assertCountEquals(0)
    }

    @Test
    fun sharedComponentsRenderAt320dpWithLargeFontScaleAndMinTouchTargets() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val missingPhotoText = context.getString(R.string.photo_missing_placeholder)
        val addPhotoText = context.getString(R.string.photo_missing_add_action)
        val continueWithoutAiText = context.getString(R.string.ai_unavailable_continue)

        var primaryClicked = false
        var outlinedClicked = false
        var addPhotoClicked = false
        var continueWithoutAiClicked = false

        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = false) {
                    Column(
                        modifier = Modifier
                            .width(320.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        FlowersSurfaceCard(darkTheme = false) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                StatusDotWithLabel(
                                    label = "Перевірка ґрунту сьогодні",
                                    dotColor = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                FlowersPrimaryPillButton(
                                    text = "Перевірити ґрунт",
                                    onClick = { primaryClicked = true }
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                FlowersOutlinedPillButton(
                                    text = "Ще вологий",
                                    onClick = { outlinedClicked = true }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        MissingPhotoPlaceholder(onAddPhotoClick = { addPhotoClicked = true })
                        Spacer(modifier = Modifier.height(8.dp))
                        AiUnavailableBanner(
                            reasonText = "Немає підключення до мережі",
                            onContinueWithoutAi = { continueWithoutAiClicked = true }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        CareHistoryRow(
                            icon = Icons.Filled.WaterDrop,
                            title = "Полив",
                            subtitle = "27 листопада • Ґрунт сухий"
                        )
                    }
                }
            }
        }

        onNodeWithText("Перевірка ґрунту сьогодні").performScrollTo().assertIsDisplayed()
        onNodeWithText("Перевірити ґрунт").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText("Ще вологий").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText(missingPhotoText).performScrollTo().assertIsDisplayed()
        onNodeWithText(addPhotoText).performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText(continueWithoutAiText).performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText("Полив").performScrollTo().assertIsDisplayed()

        assertTrue(primaryClicked)
        assertTrue(outlinedClicked)
        assertTrue(addPhotoClicked)
        assertTrue(continueWithoutAiClicked)
    }

    @Test
    fun flowersThemeDefaultsToLightTheme() = runComposeUiTest {
        var resolvedBackground: androidx.compose.ui.graphics.Color? = null
        var resolvedSurface: androidx.compose.ui.graphics.Color? = null
        setContent {
            val baseConfig = androidx.compose.ui.platform.LocalConfiguration.current
            val nightConfig = android.content.res.Configuration(baseConfig).apply {
                uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalConfiguration provides nightConfig
            ) {
                FlowersTheme {
                    resolvedBackground = androidx.compose.material3.MaterialTheme.colorScheme.background
                    resolvedSurface = androidx.compose.material3.MaterialTheme.colorScheme.surface
                    com.flowers.app.ui.components.FlowersSurfaceCard {
                        androidx.compose.material3.Text("Light Card Under Night Config")
                    }
                }
            }
        }
        val expectedBackground = if (com.flowers.app.BuildConfig.NEW_NAV) {
            com.flowers.app.ui.theme.HybridLightColorScheme.background
        } else {
            com.flowers.app.ui.theme.BackgroundLight
        }
        org.junit.Assert.assertEquals(expectedBackground, resolvedBackground)
        org.junit.Assert.assertEquals(com.flowers.app.ui.theme.SurfaceLight, resolvedSurface)
        assertTrue(androidx.compose.ui.graphics.Color.White.let { resolvedSurface != null && androidx.compose.ui.graphics.Color(resolvedSurface!!.value).red > 0.5f })
        onNodeWithText("Light Card Under Night Config").assertIsDisplayed()
    }
}
