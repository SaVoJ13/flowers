package com.flowers.app.ui.backup

import android.net.Uri
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.backup.RecoveryOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class BackupViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val fakeGateway = object : BackupUriGateway {
        override fun openInputStream(uri: Uri): InputStream? = null
        override fun openOutputStream(uri: Uri): OutputStream? = null
        override fun deleteDocument(uri: Uri): Boolean = false
        override fun querySizeBytes(uri: Uri): Long = -1L
        override fun queryDisplayName(uri: Uri): String = "test.flwbak"
    }

    @Test
    fun exportDialogAndPasswordZeroing_behaveSafelyOnCancel() = runTest(testDispatcher) {
        val startupCoord = StartupRecoveryCoordinator(
            scope = TestScope(testDispatcher),
            lock = BackupRestoreLock(),
            recoverAction = { RecoveryOutcome.NothingToRecover }
        )
        val sessionManager = BackupSessionManager(
            uriGateway = fakeGateway,
            applicationScope = TestScope(testDispatcher),
            coordinatorProvider = { error("Not expected") },
            startupRecoveryCoordinator = startupCoord
        )
        val vm = BackupViewModel(
            sessionManager = sessionManager,
            coordinatorProvider = { error("Not expected") }
        )

        val collectJob = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(BackupDialogState.None, vm.uiState.value.dialogState)
        vm.openExportDialog()
        advanceUntilIdle()
        assertEquals(BackupDialogState.ExportConfig, vm.uiState.value.dialogState)

        val secret = "MySecret123".toCharArray()
        vm.prepareExportPassword(secret)
        assertTrue(secret.all { it == '\u0000' })

        // Скасування SAF (uri == null) закриває діалог і не запускає експорт
        vm.onExportDestinationPicked(null)
        advanceUntilIdle()
        assertEquals(BackupDialogState.None, vm.uiState.value.dialogState)
        assertEquals(BackupOperationState.Idle, vm.uiState.value.operationState)
        collectJob.cancel()
    }
}
