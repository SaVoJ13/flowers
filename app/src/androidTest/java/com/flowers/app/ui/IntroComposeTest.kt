package com.flowers.app.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.ui.home.LiaHello
import com.flowers.app.ui.home.Tour
import com.flowers.app.ui.theme.FlowersTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class IntroComposeTest {
    @Test
    fun helloCanBeSkippedAtDoubleFont() = runComposeUiTest {
        var skipped = 0
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                FlowersTheme(darkTheme = false) { LiaHello(onShow = {}, onSkip = { skipped++ }) }
            }
        }
        onNodeWithTag("intro_skip").performScrollTo().performClick()
        assertEquals(1, skipped)
    }

    @Test
    fun sixTipsAreShownInOrder() = runComposeUiTest {
        var index by mutableIntStateOf(0)
        var finished = 0
        setContent {
            FlowersTheme(darkTheme = false) {
                Tour(index, onBack = { index-- }, onNext = { if (index == 5) finished++ else index++ }, onSkip = {})
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        listOf(R.string.tip_lia, R.string.tip_today, R.string.tip_plants, R.string.tip_ask, R.string.tip_profile, R.string.tip_poison)
            .forEach { tip ->
                onNodeWithText(context.getString(tip)).assertIsDisplayed()
                onNodeWithTag("intro_next").performScrollTo().performClick()
                waitForIdle()
            }
        assertEquals(1, finished)
    }
}
