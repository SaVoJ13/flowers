package com.flowers.app.ui.settings

import android.content.Context
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.flowers.app.R
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.data.worker.DailyReminderWorker
import com.flowers.app.data.worker.NotificationHelper
import com.flowers.app.ui.theme.FlowersTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var userPreferences: UserPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        userPreferences = UserPreferences(context)
        userPreferences.notificationsEnabled = true
    }

    @Test
    fun settingsScreen_displaysHonestMorningScheduleText() {
        composeRule.setContent {
            FlowersTheme {
                SettingsScreen(userPreferences = userPreferences)
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.settings_notifications_schedule))
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("switch_notifications_enabled").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_whenDisabled_persistsPreferenceAndCancelsWorkManager() {
        val hasPermission = NotificationHelper.hasNotificationPermission(context)
        if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            composeRule.setContent {
                FlowersTheme {
                    SettingsScreen(userPreferences = userPreferences)
                }
            }
            composeRule.onNodeWithTag("switch_notifications_enabled").assertIsOff()
            composeRule.onNodeWithTag("btn_open_notification_settings").performScrollTo().assertIsDisplayed()
            return
        }

        composeRule.setContent {
            FlowersTheme {
                SettingsScreen(userPreferences = userPreferences)
            }
        }

        composeRule.onNodeWithTag("switch_notifications_enabled").performClick()
        composeRule.waitForIdle()

        assertFalse(userPreferences.notificationsEnabled)
        val infos = runBlocking {
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWorkFlow(DailyReminderWorker.WORK_NAME)
                .first()
        }
        assertTrue(infos.isEmpty() || infos.all { it.state == WorkInfo.State.CANCELLED })

        composeRule.onNodeWithTag("switch_notifications_enabled").performClick()
        composeRule.waitForIdle()

        assertTrue(userPreferences.notificationsEnabled)
        val rescheduledInfos = runBlocking {
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWorkFlow(DailyReminderWorker.WORK_NAME)
                .first()
        }
        assertTrue(rescheduledInfos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING })
        assertEquals(true, userPreferences.notificationsEnabled)
    }
}
