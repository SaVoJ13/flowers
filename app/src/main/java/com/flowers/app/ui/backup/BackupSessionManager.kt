package com.flowers.app.ui.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.flowers.app.data.backup.BackupCounts
import com.flowers.app.data.backup.BackupManifest
import com.flowers.app.data.backup.BackupPreviewInfo
import com.flowers.app.data.backup.BackupRestoreCoordinator
import com.flowers.app.data.backup.BackupRestoreResult
import com.flowers.app.data.backup.RestoreStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream

interface BackupUriGateway {
    fun openInputStream(uri: Uri): InputStream?
    fun openOutputStream(uri: Uri): OutputStream?
    fun deleteDocument(uri: Uri): Boolean
    fun querySizeBytes(uri: Uri): Long
    fun queryDisplayName(uri: Uri): String
}

class AndroidBackupUriGateway(private val context: Context) : BackupUriGateway {
    override fun openInputStream(uri: Uri): InputStream? =
        context.contentResolver.openInputStream(uri)

    override fun openOutputStream(uri: Uri): OutputStream? =
        context.contentResolver.openOutputStream(uri)

    override fun deleteDocument(uri: Uri): Boolean =
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)

    override fun querySizeBytes(uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                } else {
                    -1L
                }
            } ?: -1L
        }.getOrDefault(-1L)
    }

    override fun queryDisplayName(uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull() ?: "backup.flwbak"
    }
}

sealed class BackupOperationState {
    data object Idle : BackupOperationState()
    data class Exporting(
        val processedEntries: Int = 0,
        val totalEntries: Int = 0,
        val isEncryptingPhase: Boolean = false
    ) : BackupOperationState()

    data class ExportSuccess(
        val manifest: BackupManifest,
        val stagedPhotosCount: Int,
        val missingPhotosSkipped: Int,
        val invalidPhotosSkipped: Int
    ) : BackupOperationState()

    data class Restoring(val stage: RestoreStage = RestoreStage.PREPARING_RESTORE) :
        BackupOperationState()

    data class RestoreSuccess(
        val manifest: BackupManifest,
        val restoredCounts: BackupCounts,
        val restoredPhotosCount: Int
    ) : BackupOperationState()

    data class Error(val message: String) : BackupOperationState()
}

/**
 * Менеджер тривалих операцій експорту та фінального відновлення, прив'язаний до `applicationScope`.
 * Гарантує, що навігація з екрана Налаштувань не перериває активний запис у SAF чи Stage 4 відновлення.
 */
class BackupSessionManager(
    val uriGateway: BackupUriGateway,
    private val applicationScope: CoroutineScope,
    private val coordinatorProvider: () -> BackupRestoreCoordinator,
    private val startupRecoveryCoordinator: StartupRecoveryCoordinator,
    private val stringProvider: ((Int) -> String)? = null
) {
    constructor(
        context: Context,
        applicationScope: CoroutineScope,
        coordinatorProvider: () -> BackupRestoreCoordinator,
        startupRecoveryCoordinator: StartupRecoveryCoordinator
    ) : this(
        uriGateway = AndroidBackupUriGateway(context.applicationContext),
        applicationScope = applicationScope,
        coordinatorProvider = coordinatorProvider,
        startupRecoveryCoordinator = startupRecoveryCoordinator,
        stringProvider = { resId ->
            com.flowers.app.ui.settings.AppLanguageManager.wrapContextWithSavedLocale(context).getString(resId)
        }
    )

    private fun resolveString(resId: Int, fallback: String): String =
        stringProvider?.invoke(resId) ?: fallback
    private val _operationState = MutableStateFlow<BackupOperationState>(BackupOperationState.Idle)
    val operationState: StateFlow<BackupOperationState> = _operationState.asStateFlow()

    fun clearOperationState() {
        if (_operationState.value !is BackupOperationState.Exporting &&
            _operationState.value !is BackupOperationState.Restoring
        ) {
            _operationState.value = BackupOperationState.Idle
        }
    }

    fun startExport(destinationUri: Uri, password: CharArray?) {
        if (_operationState.value is BackupOperationState.Exporting ||
            _operationState.value is BackupOperationState.Restoring
        ) {
            password?.fill('\u0000')
            return
        }

        _operationState.value = BackupOperationState.Exporting()
        applicationScope.launch {
            var exportSucceeded = false
            try {
                val out = uriGateway.openOutputStream(destinationUri)
                    ?: throw IllegalStateException(
                        resolveString(
                            com.flowers.app.R.string.backup_err_open_write,
                            "Не вдалося відкрити файл для запису резервної копії"
                        )
                    )

                val result = out.use { stream ->
                    coordinatorProvider().exportBackup(
                        outputStream = stream,
                        password = password,
                        onProgress = { processed, total ->
                            _operationState.value = BackupOperationState.Exporting(
                                processedEntries = processed,
                                totalEntries = total,
                                isEncryptingPhase = (password != null && password.isNotEmpty() && total > 0 && processed >= total)
                            )
                        }
                    )
                }

                result.fold(
                    onSuccess = { exportRes ->
                        exportSucceeded = true
                        _operationState.value = BackupOperationState.ExportSuccess(
                            manifest = exportRes.manifest,
                            stagedPhotosCount = exportRes.stagedPhotosCount,
                            missingPhotosSkipped = exportRes.missingPhotosSkipped,
                            invalidPhotosSkipped = exportRes.invalidPhotosSkipped
                        )
                    },
                    onFailure = { error ->
                        if (!exportSucceeded) {
                            uriGateway.deleteDocument(destinationUri)
                        }
                        _operationState.value = BackupOperationState.Error(
                            resolveString(
                                com.flowers.app.R.string.backup_err_create,
                                "Не вдалося створити резервну копію"
                            ).let { local -> if (local == "Не вдалося створити резервну копію") error.message ?: local else local }
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (!exportSucceeded) {
                    uriGateway.deleteDocument(destinationUri)
                }
                _operationState.value = BackupOperationState.Error(
                    resolveString(
                        com.flowers.app.R.string.backup_err_unexpected_create,
                        "Помилка під час створення резервної копії"
                    ).let { local -> if (local == "Помилка під час створення резервної копії") t.message ?: local else local }
                )
            } finally {
                password?.fill('\u0000')
            }
        }
    }

    fun startRestoreFromValidatedStaging(previewInfo: BackupPreviewInfo) {
        if (_operationState.value is BackupOperationState.Exporting ||
            _operationState.value is BackupOperationState.Restoring
        ) {
            return
        }

        _operationState.value = BackupOperationState.Restoring(RestoreStage.PREPARING_RESTORE)
        applicationScope.launch {
            try {
                val result = coordinatorProvider().restoreFromValidatedStaging(
                    previewInfo = previewInfo,
                    onStageChanged = { stage ->
                        _operationState.value = BackupOperationState.Restoring(stage)
                    }
                )
                result.fold(
                    onSuccess = { restoreResult ->
                        when (restoreResult) {
                            is BackupRestoreResult.Success -> {
                                _operationState.value = BackupOperationState.RestoreSuccess(
                                    manifest = restoreResult.manifest,
                                    restoredCounts = restoreResult.restoredCounts,
                                    restoredPhotosCount = restoreResult.restoredPhotosCount
                                )
                            }

                            is BackupRestoreResult.PausedInsufficientSpace -> {
                                _operationState.value = BackupOperationState.Idle
                                startupRecoveryCoordinator.syncWithLockState(
                                    insufficientSpaceRequiredBytes = restoreResult.requiredBytes,
                                    insufficientSpaceAvailableBytes = restoreResult.availableBytes,
                                    overrideMessage = restoreResult.message
                                )
                            }
                        }
                    },
                    onFailure = { error ->
                        val movedToSafeMode = startupRecoveryCoordinator.syncWithLockState(
                            overrideMessage = error.message
                        )
                        _operationState.value = if (movedToSafeMode) {
                            BackupOperationState.Idle
                        } else {
                            BackupOperationState.Error(
                                resolveString(
                                    com.flowers.app.R.string.backup_err_restore,
                                    "Помилка під час відновлення резервної копії"
                                ).let { local -> if (local == "Помилка під час відновлення резервної копії") error.message ?: local else local }
                            )
                        }
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val movedToSafeMode = startupRecoveryCoordinator.syncWithLockState(
                    overrideMessage = t.message
                )
                _operationState.value = if (movedToSafeMode) {
                    BackupOperationState.Idle
                } else {
                    BackupOperationState.Error(
                        resolveString(
                            com.flowers.app.R.string.backup_err_unexpected_restore,
                            "Несподівана помилка під час відновлення"
                        ).let { local -> if (local == "Несподівана помилка під час відновлення") t.message ?: local else local }
                    )
                }
            }
        }
    }

    fun discardPreviewStagingAsync(previewInfo: BackupPreviewInfo) {
        applicationScope.launch {
            runCatching { coordinatorProvider().discardPreviewStaging(previewInfo) }
        }
    }

    fun queryUriSizeBytes(uri: Uri): Long = uriGateway.querySizeBytes(uri)

    fun queryDisplayName(uri: Uri): String = uriGateway.queryDisplayName(uri)
}
