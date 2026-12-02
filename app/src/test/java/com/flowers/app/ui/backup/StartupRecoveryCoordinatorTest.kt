package com.flowers.app.ui.backup

import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.backup.CorruptedRecoveryJournalException
import com.flowers.app.data.backup.RecoveryJournal
import com.flowers.app.data.backup.RecoveryOutcome
import com.flowers.app.data.backup.RecoveryState
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StartupRecoveryCoordinatorTest {

    @Test
    fun onApplicationCreate_withoutJournal_startsReadyImmediately() = runTest {
        val lock = BackupRestoreLock()
        var bgCalls = 0
        val coord = StartupRecoveryCoordinator(
            scope = TestScope(StandardTestDispatcher(testScheduler)),
            lock = lock,
            recoverAction = { RecoveryOutcome.NothingToRecover },
            onReadyBackgroundWork = { bgCalls++ }
        )

        coord.onApplicationCreate(hasPendingJournal = false)

        assertEquals(StartupRecoveryState.Ready, coord.state.value)
        assertFalse(lock.isRecoveryBlocked())
        assertEquals(1, bgCalls)
    }

    @Test
    fun onApplicationCreate_withJournal_blocksImmediatelyThenRecoversAsync() = runTest {
        val lock = BackupRestoreLock()
        val gate = CompletableDeferred<Unit>()
        var bgCalls = 0

        val coord = StartupRecoveryCoordinator(
            scope = this,
            lock = lock,
            recoverAction = {
                gate.await()
                RecoveryOutcome.CompletedForwardRecovery(RecoveryState.DB_COMMITTED, restoredPhotosCount = 3)
            },
            onReadyBackgroundWork = { bgCalls++ }
        )

        coord.onApplicationCreate(hasPendingJournal = true)

        assertEquals(StartupRecoveryState.Recovering, coord.state.value)
        assertTrue(lock.isRecoveryBlocked())
        assertEquals(0, bgCalls)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(StartupRecoveryState.Ready, coord.state.value)
        assertFalse(lock.isRecoveryBlocked())
        assertEquals(1, bgCalls)
    }

    @Test
    fun liveDbProviderCrash_transitionsToCriticalSafeModeWithoutReading() = runTest {
        val lock = BackupRestoreLock()
        var bgCalls = 0
        val coord = StartupRecoveryCoordinator(
            scope = this,
            lock = lock,
            recoverAction = { throw IllegalStateException("Cannot open corrupted SQLite") },
            onReadyBackgroundWork = { bgCalls++ }
        )

        coord.onApplicationCreate(hasPendingJournal = true)
        advanceUntilIdle()

        val state = coord.state.value as StartupRecoveryState.SafeMode
        assertTrue(state.reason is SafeModeReason.CriticalJournalOrDbFailure)
        assertFalse(state.reason.isDbReadable)
        assertTrue(lock.isRecoveryBlocked())
        assertEquals(0, bgCalls)
    }

    @Test
    fun inSessionSyncWithLockState_andRetry_transitionsToSafeModeThenReady() = runTest {
        val lock = BackupRestoreLock()
        var shouldSucceed = false
        var bgCalls = 0
        val coord = StartupRecoveryCoordinator(
            scope = this,
            lock = lock,
            recoverAction = {
                if (shouldSucceed) {
                    RecoveryOutcome.CompletedForwardRecovery(RecoveryState.DB_COMMITTED)
                } else {
                    RecoveryOutcome.PausedInsufficientSpace(100L, 10L, "Мало місця")
                }
            },
            onReadyBackgroundWork = { bgCalls++ }
        )

        coord.onApplicationCreate(hasPendingJournal = false)
        assertEquals(1, bgCalls)

        lock.enterRecoveryBlockedMode("Потрібно 50 МБ")
        coord.syncWithLockState(insufficientSpaceRequiredBytes = 50L * 1024L * 1024L, insufficientSpaceAvailableBytes = 1024L)

        val safeState = coord.state.value as StartupRecoveryState.SafeMode
        assertTrue(safeState.reason is SafeModeReason.InsufficientSpace)

        shouldSucceed = true
        coord.retryRecovery()
        advanceUntilIdle()

        assertEquals(StartupRecoveryState.Ready, coord.state.value)
        assertFalse(lock.isRecoveryBlocked())
        assertEquals(1, bgCalls) // onReadyBackgroundWork не дублюється
    }

    @Test
    fun recoveryOutcomeFailed_respectsIsDbReadableFlagOnStartupAndInSession() = runTest {
        val lock = BackupRestoreLock()
        var readableFlag = true
        val coord = StartupRecoveryCoordinator(
            scope = this,
            lock = lock,
            recoverAction = {
                RecoveryOutcome.Failed(
                    state = RecoveryState.DB_COMMITTED,
                    reason = "Помилка staging",
                    isDbReadable = readableFlag
                )
            }
        )

        coord.onApplicationCreate(hasPendingJournal = true)
        advanceUntilIdle()
        val stateReadable = coord.state.value as StartupRecoveryState.SafeMode
        assertTrue(stateReadable.reason is SafeModeReason.RecoverableFailure)
        assertTrue(stateReadable.reason.isDbReadable)

        readableFlag = false
        coord.retryRecovery()
        advanceUntilIdle()
        val stateCritical = coord.state.value as StartupRecoveryState.SafeMode
        assertTrue(stateCritical.reason is SafeModeReason.CriticalJournalOrDbFailure)
        assertFalse(stateCritical.reason.isDbReadable)

        // syncWithLockState також враховує isDbReadable = false
        lock.enterRecoveryBlockedMode("Пошкоджений журнал", isDbReadable = false)
        assertTrue(coord.syncWithLockState())
        val synced = coord.state.value as StartupRecoveryState.SafeMode
        assertTrue(synced.reason is SafeModeReason.CriticalJournalOrDbFailure)
        assertFalse(synced.reason.isDbReadable)
    }

    @Test
    fun recoveryJournal_directoryAtJournalPath_isFailClosed() {
        val tempRoot = Files.createTempDirectory("journal_fail_closed_").toFile()
        try {
            val journal = RecoveryJournal(tempRoot)
            val marker = File(journal.journalFile, "keep.txt")
            assertTrue(journal.journalFile.mkdirs())
            marker.writeText("important")

            assertTrue(journal.hasPendingJournal())
            var threw = false
            try {
                journal.readEntry()
            } catch (_: CorruptedRecoveryJournalException) {
                threw = true
            }
            assertTrue(threw)
            assertTrue(marker.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
