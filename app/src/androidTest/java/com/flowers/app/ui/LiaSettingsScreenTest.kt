package com.flowers.app.ui

import android.content.Context
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.flowers.app.R
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.ui.lia.LiaJadeSpace
import com.flowers.app.ui.lia.LiaSettingsScreen
import com.flowers.app.ui.theme.FlowersTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LiaSettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @After
    fun restorePreferences() {
        UserPreferences(context).apply {
            liaShortAnswers = false
            notificationsEnabled = true
        }
    }

    @Test
    fun gearOnLiaTabOpensSettings() {
        var opened = false
        compose.setContent {
            FlowersTheme { LiaJadeSpace(emptyList(), onNewChat = {}, onOpenChat = {}, onOpenSettings = { opened = true }) }
        }
        compose.onNodeWithTag("lia_space_settings").performClick()
        assertTrue(opened)
    }

    @Test
    fun answerStyleToggleIsSaved() {
        val prefs = UserPreferences(context)
        prefs.liaShortAnswers = false
        prefs.notificationsEnabled = false
        compose.setContent { FlowersTheme { LiaSettingsScreen(userPreferences = prefs) } }
        val row = compose.onNodeWithText(context.getString(R.string.settings_lia_style_short))
        row.assertIsOff().performClick()
        row.assertIsOn()
        assertTrue(prefs.liaShortAnswers)
        compose.onNodeWithTag("lia_settings_open_app").performScrollTo()
    }
}
