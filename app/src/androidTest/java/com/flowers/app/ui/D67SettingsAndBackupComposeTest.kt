package com.flowers.app.ui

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
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowers.app.R
import com.flowers.app.data.backup.BackupCounts
import com.flowers.app.data.backup.BackupManifest
import com.flowers.app.data.backup.BackupPreviewInfo
import com.flowers.app.data.backup.SqliteSnapshotInfo
import com.flowers.app.ui.backup.BackupPreviewDialog
import com.flowers.app.ui.backup.BackupProgressDialog
import com.flowers.app.ui.backup.BackupResultDialog
import com.flowers.app.ui.backup.SafeModeReason
import com.flowers.app.ui.backup.SafeModeScreen
import com.flowers.app.ui.theme.FlowersTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class D67SettingsAndBackupComposeTest {

    @Test
    fun backupPreviewDialogS18RendersAccessible48dpButtonsAndWarningAt320dpDark() = runComposeUiTest {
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
        var cancelled = false

        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f)
            ) {
                FlowersTheme(darkTheme = true) {
                    BackupPreviewDialog(
                        fileName = "flowers_backup_2026_12_05.flwb",
                        previewInfo = preview,
                        onCancel = { cancelled = true },
                        onConfirmReplaceAndRestore = {}
                    )
                }
            }
        }

        onNodeWithTag("dialog_backup_preview").assertIsDisplayed()
        onNodeWithTag("txt_restore_replace_warning").performScrollTo().assertIsDisplayed()
        onNodeWithTag("btn_confirm_replace_restore").assertHeightIsAtLeast(48.dp)
        onNodeWithTag("btn_cancel_restore_preview").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(cancelled)
    }

    @Test
    fun backupResultDialogS13Has48dpOkAndNoEmojis() = runComposeUiTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val okText = context.getString(R.string.backup_result_ok)
        var dismissed = false

        setContent {
            FlowersTheme(darkTheme = false) {
                BackupResultDialog(
                    title = context.getString(R.string.backup_result_export_partial_title),
                    message = "Рослини: 3 • Фото: 2 • Пропущено: 1",
                    isError = false,
                    isWarning = true,
                    onDismiss = { dismissed = true }
                )
            }
        }

        onNodeWithText("Рослини: 3 • Фото: 2 • Пропущено: 1").assertIsDisplayed()
        onNodeWithText(okText).assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(dismissed)
        onAllNodesWithText("✅", substring = true).assertCountEquals(0)
        onAllNodesWithText("⚠️", substring = true).assertCountEquals(0)
    }

    @Test
    fun backupProgressDialogS20DoesNotShowPercentages() = runComposeUiTest {
        setContent {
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
}
