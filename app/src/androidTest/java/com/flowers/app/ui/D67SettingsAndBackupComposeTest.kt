package com.flowers.app.ui

import android.content.Context
import android.net.Uri
import org.junit.Assert.assertEquals
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.data.backup.BackupCounts
import com.flowers.app.data.backup.BackupManifest
import com.flowers.app.data.backup.BackupPreviewInfo
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.backup.RecoveryOutcome
import com.flowers.app.data.backup.SqliteSnapshotInfo
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.ui.backup.BackupPasswordPromptDialog
import com.flowers.app.ui.backup.BackupPreviewDialog
import com.flowers.app.ui.backup.BackupProgressDialog
import com.flowers.app.ui.backup.BackupResultDialog
import com.flowers.app.ui.backup.BackupSessionManager
import com.flowers.app.ui.backup.BackupUriGateway
import com.flowers.app.ui.backup.BackupViewModel
import com.flowers.app.ui.backup.SafeModeReason
import com.flowers.app.ui.backup.SafeModeScreen
import com.flowers.app.ui.backup.StartupRecoveryCoordinator
import com.flowers.app.ui.settings.AppLanguageManager
import com.flowers.app.ui.settings.SettingsScreen
import com.flowers.app.ui.theme.FlowersTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.InputStream
import java.io.OutputStream

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class D67SettingsAndBackupComposeTest {

    @Test
    fun settingsScreenS12RendersWithoutCheckEmojiAndKeepsSwitchVisibleAt320dpDark() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = UserPreferences(context)
        prefs.notificationsEnabled = false
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val lock = BackupRestoreLock()
        val startupCoord = StartupRecoveryCoordinator(scope, lock, { RecoveryOutcome.NothingToRecover })
        val gateway = object : BackupUriGateway {
            override fun openInputStream(uri: Uri): InputStream? = null
            override fun openOutputStream(uri: Uri): OutputStream? = null
            override fun deleteDocument(uri: Uri): Boolean = false
            override fun querySizeBytes(uri: Uri): Long = -1L
            override fun queryDisplayName(uri: Uri): String = "backup.flwb"
        }
        val sessionManager = BackupSessionManager(gateway, scope, { error("unused") }, startupCoord)
        val backupVm = BackupViewModel(context, sessionManager, { error("unused") })

        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        SettingsScreen(userPreferences = prefs, backupViewModel = backupVm)
                    }
                }
            }
        }

        onNodeWithText(context.getString(R.string.settings_app_check_protected)).performScrollTo().assertIsDisplayed()
        onAllNodesWithText("✅", substring = true).assertCountEquals(0)
        onNodeWithTag("switch_notifications_enabled").performScrollTo().assertIsDisplayed()
        onNodeWithTag("btn_create_backup")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
        onNodeWithTag("btn_restore_backup")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun backupPasswordPromptDialogHas48dpSubmitButton() = runComposeUiTest {
        var submitted = false

        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = true) {
                    BackupPasswordPromptDialog(
                        fileName = "backup.flwb",
                        errorMessage = null,
                        onDismiss = {},
                        onSubmitPassword = { submitted = true }
                    )
                }
            }
        }

        onNodeWithTag("input_restore_password").performTextInput("Secret123")
        onNodeWithTag("btn_submit_restore_password")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(submitted)
    }

    @Test
    fun backupPreviewDialogS18RendersAccessible48dpButtonsAndWarningAt320dpDark() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preview = BackupPreviewInfo(
            operationId = "op-d67",
            manifest = BackupManifest(
                formatVersion = 1,
                appVersionName = "2.0.0",
                dbVersion = 5,
                createdAtEpochMs = 1_700_000_000_000L,
                isEncrypted = true,
                counts = BackupCounts(plants = 5, careEvents = 12, chatMessages = 8, photoFiles = 4)
            ),
            snapshotInfo = SqliteSnapshotInfo(
                snapshotFile = File("dummy.db"),
                dbVersion = 5,
                counts = BackupCounts(plants = 5, careEvents = 12, chatMessages = 8, photoFiles = 4),
                photoReferences = emptyList()
            ),
            stagingDir = File("restore_staging_d67"),
            wasEncrypted = true,
            archiveSizeBytes = 8_192L
        )
        val plantsText = context.getString(R.string.backup_preview_plants, 5)
        val careText = context.getString(R.string.backup_preview_care, 12)
        val chatText = context.getString(R.string.backup_preview_chat, 8)
        val photosText = context.getString(R.string.backup_preview_photos, 4)
        var cancelled = false

        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        BackupPreviewDialog(
                            fileName = "flowers_backup_2026_12_05.flwb",
                            previewInfo = preview,
                            onCancel = { cancelled = true },
                            onConfirmReplaceAndRestore = {}
                        )
                    }
                }
            }
        }

        onNodeWithTag("dialog_backup_preview").assertIsDisplayed()
        onNodeWithText(plantsText).performScrollTo().assertIsDisplayed()
        onNodeWithText(careText).performScrollTo().assertIsDisplayed()
        onNodeWithText(chatText).performScrollTo().assertIsDisplayed()
        onNodeWithText(photosText).performScrollTo().assertIsDisplayed()
        onNodeWithTag("txt_restore_replace_warning").performScrollTo().assertIsDisplayed()
        onNodeWithTag("btn_confirm_replace_restore").assertHeightIsAtLeast(48.dp)
        onNodeWithTag("btn_cancel_restore_preview").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(cancelled)
    }

    @Test
    fun backupResultDialogS13Has48dpOkSixCountersAndNoEmojisAt16fDark() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val okText = context.getString(R.string.backup_result_ok)
        val partialMsg = context.getString(
            R.string.backup_result_export_partial_msg,
            3, 2, 1, 4, 1, 2
        )
        var dismissed = false

        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = true) {
                    BackupResultDialog(
                        title = context.getString(R.string.backup_result_export_partial_title),
                        message = partialMsg,
                        isError = false,
                        isWarning = true,
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }

        onNodeWithText(partialMsg).assertIsDisplayed()
        onNodeWithText(okText).assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(dismissed)
        onAllNodesWithText("✅", substring = true).assertCountEquals(0)
        onAllNodesWithText("⚠️", substring = true).assertCountEquals(0)
    }

    @Test
    fun backupProgressDialogS20DoesNotShowPercentagesAt16fDark() = runComposeUiTest {
        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = true) {
                    BackupProgressDialog(
                        title = "Створення резервної копії",
                        subtitle = "Копіювання бази даних та фотографій...",
                        processed = 3,
                        total = 10,
                        indeterminate = false
                    )
                }
            }
        }

        onNodeWithText("Створення резервної копії").assertIsDisplayed()
        onAllNodesWithText("%", substring = true).assertCountEquals(0)
    }

    @Test
    fun safeModeScreenS14Renders48dpPillButtonsAt320dpDark() = runComposeUiTest {
        var retried = false
        var openedReadOnly = false

        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        SafeModeScreen(
                            reason = SafeModeReason.InsufficientSpace(
                                requiredBytes = 50L * 1024L * 1024L,
                                availableBytes = 10L * 1024L * 1024L,
                                message = "Insufficient space"
                            ),
                            onRetryRecovery = { retried = true },
                            onOpenReadOnlyPlants = { openedReadOnly = true }
                        )
                    }
                }
            }
        }

        onNodeWithTag("screen_safe_mode").assertIsDisplayed()
        onNodeWithTag("btn_safe_mode_retry")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        onNodeWithTag("btn_safe_mode_read_only")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertTrue(retried)
        assertTrue(openedReadOnly)
    }

    @Test
    fun settingsLanguagePickerOpensAndSelectsLanguage() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = UserPreferences.createForTesting(
            context.getSharedPreferences("d67_language_test_prefs", Context.MODE_PRIVATE).apply {
                edit().clear().commit()
            }
        )

        setContent {
            FlowersTheme(darkTheme = false) {
                SettingsScreen(
                    userPreferences = prefs,
                    backupViewModel = null,
                    onApplyLanguage = { tag ->
                        prefs.appLanguageTag = AppLanguageManager.normalizeTag(tag)
                    }
                )
            }
        }

        onNodeWithTag("settings_language_row")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        onNodeWithTag("language_option_system").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        onNodeWithTag("language_option_uk").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        onNodeWithTag("language_option_en").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        onNodeWithTag("language_option_de").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        onNodeWithTag("language_option_es").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        onNodeWithTag("language_option_ru").assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        onNodeWithTag("language_option_en").performClick()

        assertEquals("en", prefs.appLanguageTag)
        onNodeWithText("English").assertIsDisplayed()
    }
}
