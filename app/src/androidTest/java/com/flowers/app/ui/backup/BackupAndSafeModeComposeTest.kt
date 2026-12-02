package com.flowers.app.ui.backup

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flowers.app.data.backup.BackupCounts
import com.flowers.app.data.backup.BackupManifest
import com.flowers.app.data.backup.BackupPreviewInfo
import com.flowers.app.data.backup.SqliteSnapshotInfo
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.theme.FlowersTheme
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BackupAndSafeModeComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun startupRecoveryScreen_rendersWithoutBottomNav() {
        composeRule.setContent {
            FlowersTheme {
                StartupRecoveryScreen()
            }
        }
        composeRule.onNodeWithTag("screen_startup_recovery").assertIsDisplayed()
        composeRule.onNodeWithText("Завершуємо відновлення даних...").assertIsDisplayed()
        composeRule.onNodeWithText("Сьогодні").assertDoesNotExist()
    }

    @Test
    fun safeModeScreen_insufficientSpace_showsRetryAndReadOnlyButtons() {
        var retried = false
        var openedReadOnly = false

        composeRule.setContent {
            FlowersTheme {
                SafeModeScreen(
                    reason = SafeModeReason.InsufficientSpace(
                        requiredBytes = 42L * 1024L * 1024L,
                        availableBytes = 5L * 1024L * 1024L,
                        message = "Недостатньо місця (42 МБ)"
                    ),
                    onRetryRecovery = { retried = true },
                    onOpenReadOnlyPlants = { openedReadOnly = true }
                )
            }
        }

        composeRule.onNodeWithTag("screen_safe_mode").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_safe_mode_retry").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_safe_mode_read_only").assertIsDisplayed().performClick()

        assertTrue(retried)
        assertTrue(openedReadOnly)
    }

    @Test
    fun safeModeScreen_criticalFailure_hidesReadOnlyButton() {
        composeRule.setContent {
            FlowersTheme {
                SafeModeScreen(
                    reason = SafeModeReason.CriticalJournalOrDbFailure("Пошкоджений журнал"),
                    onRetryRecovery = {},
                    onOpenReadOnlyPlants = {}
                )
            }
        }

        composeRule.onNodeWithTag("screen_safe_mode").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_safe_mode_retry").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_safe_mode_read_only").assertDoesNotExist()
    }

    @Test
    fun readOnlyPlantsPreview_rendersPlantsAndPhotoPlaceholderWithoutEditControls() {
        val samplePlants = listOf(
            PlantEntity(id = 1L, customName = "Монстера", roomLocation = "Вітальня", photoUri = "plants/p1.jpg")
        )
        composeRule.setContent {
            FlowersTheme {
                ReadOnlyPlantsPreview(
                    plantsFlow = flowOf(samplePlants),
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("screen_read_only_plants").assertIsDisplayed()
        composeRule.onNodeWithText("Монстера").assertIsDisplayed()
        composeRule.onNodeWithText("Фото буде доступне після завершення відновлення").assertIsDisplayed()
    }

    @Test
    fun backupPreviewDialog_showsWarningAndCallsCancel() {
        var cancelled = false
        val preview = BackupPreviewInfo(
            operationId = "op-preview",
            manifest = BackupManifest(
                formatVersion = 1,
                appVersionName = "2.0.0",
                dbVersion = 5,
                createdAtEpochMs = 1_700_000_000_000L,
                isEncrypted = true,
                counts = BackupCounts(plants = 4, careEvents = 12, chatMessages = 5, photoFiles = 3)
            ),
            snapshotInfo = SqliteSnapshotInfo(
                snapshotFile = File("dummy.db"),
                dbVersion = 5,
                counts = BackupCounts(plants = 4, careEvents = 12, chatMessages = 5, photoFiles = 3),
                photoReferences = emptyList()
            ),
            stagingDir = File("restore_staging_op"),
            wasEncrypted = true,
            archiveSizeBytes = 1024L
        )

        composeRule.setContent {
            FlowersTheme {
                BackupPreviewDialog(
                    fileName = "flowers_backup.flwbak",
                    previewInfo = preview,
                    onCancel = { cancelled = true },
                    onConfirmReplaceAndRestore = {}
                )
            }
        }

        composeRule.onNodeWithTag("dialog_backup_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("txt_restore_replace_warning").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_cancel_restore_preview").performClick()
        assertTrue(cancelled)
    }
}
