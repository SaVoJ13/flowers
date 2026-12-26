package com.flowers.app.ui.backup

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.flowers.app.data.backup.BackupArchiveException
import com.flowers.app.data.backup.BackupPreviewInfo
import com.flowers.app.data.backup.BackupRestoreCoordinator
import com.flowers.app.data.backup.RestoreStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class BackupDialogState {
    data object None : BackupDialogState()
    data object ExportConfig : BackupDialogState()
    data class InspectingArchive(
        val fileName: String,
        val stage: RestoreStage = RestoreStage.CHECKING_ARCHIVE
    ) : BackupDialogState()
    data class PasswordPrompt(
        val fileName: String,
        val errorMessage: String? = null,
        val isAuthError: Boolean = false
    ) : BackupDialogState()

    data class PreviewConfirmation(
        val fileName: String,
        val previewInfo: BackupPreviewInfo
    ) : BackupDialogState()

    data class InspectionError(val message: String) : BackupDialogState()
}

data class BackupScreenUiState(
    val dialogState: BackupDialogState = BackupDialogState.None,
    val operationState: BackupOperationState = BackupOperationState.Idle
)

/**
 * ViewModel для секції резервного копіювання в Налаштуваннях.
 *
 * - Пароль тимчасово зберігається виключно в приватному [CharArray] (не в `UiState`/`SavedStateHandle`)
 *   та занулюється одразу після передачі в операцію, скасування SAF або в `onCleared()`.
 * - Попередній перегляд (`inspectBackupForPreview`) виконується в `viewModelScope` без зміни живих даних,
 *   а фінальний експорт і відновлення передаються в [BackupSessionManager] (`applicationScope`).
 */
class BackupViewModel(
    private val sessionManager: BackupSessionManager,
    private val coordinatorProvider: () -> BackupRestoreCoordinator,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val stringProvider: ((Int) -> String)? = null
) : ViewModel() {

    constructor(
        context: Context,
        sessionManager: BackupSessionManager,
        coordinatorProvider: () -> BackupRestoreCoordinator
    ) : this(
        sessionManager = sessionManager,
        coordinatorProvider = coordinatorProvider,
        ioDispatcher = Dispatchers.IO,
        stringProvider = { resId ->
            com.flowers.app.ui.settings.AppLanguageManager.wrapContextWithSavedLocale(context).getString(resId)
        }
    )

    private fun resolveString(resId: Int, fallback: String): String =
        stringProvider?.invoke(resId) ?: fallback

    private val _dialogState = MutableStateFlow<BackupDialogState>(BackupDialogState.None)
    val uiState: StateFlow<BackupScreenUiState> = combine(
        _dialogState,
        sessionManager.operationState
    ) { dialog, op ->
        BackupScreenUiState(dialogState = dialog, operationState = op)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BackupScreenUiState(
            dialogState = _dialogState.value,
            operationState = sessionManager.operationState.value
        )
    )

    private var pendingExportPassword: CharArray? = null
    // Tells "the user chose no password" apart from "the process died and the choice is lost".
    private var exportPrepared = false
    private var pendingRestoreUri: Uri? = null
    private var pendingRestoreFileName: String = "backup.flwbak"
    private var pendingPreviewInfo: BackupPreviewInfo? = null
    private var inspectJob: Job? = null

    fun openExportDialog() {
        _dialogState.value = BackupDialogState.ExportConfig
    }

    fun dismissDialog() {
        inspectJob?.cancel()
        inspectJob = null
        clearPendingExportPassword()
        discardPendingPreviewIfAny()
        pendingRestoreUri = null
        _dialogState.value = BackupDialogState.None
        sessionManager.clearOperationState()
    }

    fun prepareExportPassword(password: CharArray?) {
        clearPendingExportPassword()
        pendingExportPassword = password?.copyOf()
        exportPrepared = true
        password?.fill('\u0000')
    }

    fun onExportDestinationPicked(uri: Uri?) {
        val pw = pendingExportPassword
        val prepared = exportPrepared
        pendingExportPassword = null
        exportPrepared = false
        if (uri == null) {
            pw?.fill('\u0000')
            _dialogState.value = BackupDialogState.None
            return
        }
        if (!prepared) {
            // Never fall back to an unencrypted copy: ask for the choice again.
            _dialogState.value = BackupDialogState.ExportConfig
            return
        }
        _dialogState.value = BackupDialogState.None
        sessionManager.startExport(uri, pw)
    }

    fun onRestoreArchivePicked(uri: Uri?) {
        if (uri == null) return
        discardPendingPreviewIfAny()
        pendingRestoreUri = uri
        pendingRestoreFileName = "backup.flwbak"
        inspectSelectedArchive(password = null)
    }

    fun submitRestorePassword(password: CharArray) {
        val copy = password.copyOf()
        password.fill('\u0000')
        inspectSelectedArchive(password = copy)
    }

    fun confirmRestoreFromPreview() {
        val preview = pendingPreviewInfo ?: return
        pendingPreviewInfo = null
        pendingRestoreUri = null
        _dialogState.value = BackupDialogState.None
        sessionManager.startRestoreFromValidatedStaging(preview)
    }

    fun dismissOperationResult() {
        sessionManager.clearOperationState()
    }

    private fun inspectSelectedArchive(password: CharArray?) {
        val uri = pendingRestoreUri ?: run {
            password?.fill('\u0000')
            return
        }
        inspectJob?.cancel()
        _dialogState.value = BackupDialogState.InspectingArchive(
            fileName = pendingRestoreFileName,
            stage = RestoreStage.CHECKING_ARCHIVE
        )

        inspectJob = viewModelScope.launch {
            var resolvedFileName = pendingRestoreFileName
            try {
                val result = withContext(ioDispatcher) {
                    ensureActive()
                    resolvedFileName = sessionManager.queryDisplayName(uri)
                    pendingRestoreFileName = resolvedFileName
                    if (isActive) {
                        _dialogState.value = BackupDialogState.InspectingArchive(
                            fileName = resolvedFileName,
                            stage = RestoreStage.CHECKING_ARCHIVE
                        )
                    }
                    ensureActive()
                    val sizeBytes = sessionManager.queryUriSizeBytes(uri)
                    ensureActive()
                    val stream = sessionManager.uriGateway.openInputStream(uri)
                        ?: throw IllegalStateException(
                            resolveString(
                                com.flowers.app.R.string.backup_err_open_read,
                                "Не вдалося відкрити вибраний файл"
                            )
                        )
                    if (!isActive) {
                        runCatching { stream.close() }
                        ensureActive()
                    }

                    stream.use { input ->
                        coordinatorProvider().inspectBackupForPreview(
                            inputStream = input,
                            archiveSizeBytes = sizeBytes,
                            password = password,
                            onStageChanged = { stage ->
                                if (isActive) {
                                    _dialogState.value = BackupDialogState.InspectingArchive(
                                        fileName = resolvedFileName,
                                        stage = stage
                                    )
                                }
                            }
                        )
                    }
                }

                if (!isActive) {
                    result.getOrNull()?.let { sessionManager.discardPreviewStagingAsync(it) }
                    return@launch
                }

                result.fold(
                    onSuccess = { preview ->
                        discardPendingPreviewIfAny()
                        pendingPreviewInfo = preview
                        _dialogState.value = BackupDialogState.PreviewConfirmation(
                            fileName = resolvedFileName,
                            previewInfo = preview
                        )
                    },
                    onFailure = { error ->
                        when (error) {
                            is BackupArchiveException.PasswordRequired -> {
                                _dialogState.value = BackupDialogState.PasswordPrompt(
                                    fileName = resolvedFileName,
                                    errorMessage = null,
                                    isAuthError = false
                                )
                            }

                            is BackupArchiveException.AuthenticationFailed -> {
                                _dialogState.value = BackupDialogState.PasswordPrompt(
                                    fileName = resolvedFileName,
                                    errorMessage = null,
                                    isAuthError = true
                                )
                            }

                            else -> {
                                pendingRestoreUri = null
                                _dialogState.value = BackupDialogState.InspectionError(
                                    resolveString(
                                        com.flowers.app.R.string.backup_err_verify,
                                        "Не вдалося перевірити резервну копію"
                                    ).let { local -> if (local == "Не вдалося перевірити резервну копію") error.message ?: local else local }
                                )
                            }
                        }
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (!isActive) return@launch
                pendingRestoreUri = null
                _dialogState.value = BackupDialogState.InspectionError(
                    resolveString(
                        com.flowers.app.R.string.backup_err_read,
                        "Помилка читання резервної копії"
                    ).let { local -> if (local == "Помилка читання резервної копії") t.message ?: local else local }
                )
            } finally {
                password?.fill('\u0000')
            }
        }
    }

    private fun clearPendingExportPassword() {
        pendingExportPassword?.fill('\u0000')
        pendingExportPassword = null
        exportPrepared = false
    }

    private fun discardPendingPreviewIfAny() {
        pendingPreviewInfo?.let { preview ->
            sessionManager.discardPreviewStagingAsync(preview)
            pendingPreviewInfo = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        inspectJob?.cancel()
        inspectJob = null
        clearPendingExportPassword()
        discardPendingPreviewIfAny()
        pendingRestoreUri = null
    }

    class Factory(
        private val context: Context,
        private val sessionManager: BackupSessionManager,
        private val coordinatorProvider: () -> BackupRestoreCoordinator
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BackupViewModel(
                context = context.applicationContext,
                sessionManager = sessionManager,
                coordinatorProvider = coordinatorProvider
            ) as T
        }
    }
}
