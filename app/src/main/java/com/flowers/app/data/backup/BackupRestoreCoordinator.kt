package com.flowers.app.data.backup

import android.content.Context
import android.os.StatFs
import androidx.sqlite.db.SupportSQLiteDatabase
import com.flowers.app.BuildConfig
import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.preferences.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Виняток при спробі запустити другий паралельний імпорт або експорт під час активного відновлення.
 */
class ConcurrentBackupOperationException(message: String) : IllegalStateException(message)

/**
 * Результат успішного експорту резервної копії.
 */
data class BackupExportResult(
    val manifest: BackupManifest,
    val stagedPhotosCount: Int,
    val missingPhotosSkipped: Int,
    val invalidPhotosSkipped: Int
)

/**
 * Результат попередньої верифікації архіву для показу користувачу перед відновленням (Zero-Mutation).
 */
data class BackupPreviewInfo(
    val operationId: String,
    val manifest: BackupManifest,
    val snapshotInfo: SqliteSnapshotInfo,
    val stagingDir: File,
    val wasEncrypted: Boolean,
    val archiveSizeBytes: Long
)

/**
 * Результат відновлення резервної копії.
 */
sealed class BackupRestoreResult {
    data class Success(
        val manifest: BackupManifest,
        val restoredCounts: BackupCounts,
        val restoredPhotosCount: Int
    ) : BackupRestoreResult()

    data class PausedInsufficientSpace(
        val requiredBytes: Long,
        val availableBytes: Long,
        val message: String
    ) : BackupRestoreResult()
}

/**
 * Виняток нестачі вільного місця перед або під час резервного копіювання/відновлення.
 */
class InsufficientStorageException(
    val requiredBytes: Long,
    val availableBytes: Long,
    message: String = RecoveryJournal.buildInsufficientSpaceMessage(requiredBytes),
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Точки ін'єкції збоїв для автоматизованого тестування меж станів [RecoveryJournal]
 * та паралельності Фази A / Фази B.
 */
interface BackupFaultInjector {
    suspend fun onPhaseBStarted() {}
    fun onAfterStagingValidated() {}
    fun shouldCrashAfterPlantsRollbackMove(): Boolean = false
    fun onAfterPhotosBackedUp() {}
    fun onBeforeDbCommit() {}
    fun onAfterDbCommitBeforeJournalUpdate() {}
    fun failAfterRestoredPhotosCount(): Int? = null
    fun onAfterPhotosAppliedBeforeCleanup() {}

    object NoOp : BackupFaultInjector
}

/**
 * Фактично підтверджені етапи перевірки та відновлення резервної копії.
 */
enum class RestoreStage {
    CHECKING_ARCHIVE,
    CHECKING_DATABASE,
    PREPARING_RESTORE,
    RESTORING_COLLECTION,
    COPYING_PHOTOS,
    FINALIZING
}

/**
 * Головний координатор резервного копіювання та відновлення Flowers 2.0 (PR-B).
 *
 * Поєднує [BackupRestoreLock], [SqliteSnapshotManager], [PhotoSnapshotManager],
 * [BackupArchiveManager] (PR-A) та [RecoveryJournal] згідно з Architecture v1.2.
 */
class BackupRestoreCoordinator(
    private val filesDir: File,
    private val noBackupFilesDir: File,
    private val liveDbProvider: () -> SupportSQLiteDatabase,
    private val liveDbFileProvider: () -> File,
    private val userPreferences: UserPreferences,
    private val appVersionName: String = BuildConfig.VERSION_NAME,
    private val lock: BackupRestoreLock = BackupRestoreLock.global,
    private val sqliteManager: SqliteSnapshotManager = SqliteSnapshotManager(),
    private val resolver: AppPhotoPathResolver = AppPhotoPathResolver(filesDir),
    private val photoManager: PhotoSnapshotManager = PhotoSnapshotManager(filesDir, noBackupFilesDir, resolver),
    archiveManager: BackupArchiveManager? = null,
    private val recoveryJournal: RecoveryJournal = RecoveryJournal(noBackupFilesDir),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val availableBytesProvider: (File) -> Long = { dir ->
        val target = if (dir.exists()) dir else (dir.parentFile ?: dir)
        runCatching { StatFs(target.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
    },
    private val onDatabaseMutated: () -> Unit = {},
    private val beforeDatabaseRestore: suspend () -> Unit = {},
    private val detachUnboundPlansAfterInterruptedRestore: suspend () -> Unit = {},
    private val exportRecoveryPlans: suspend () -> ByteArray? = { null },
    private val restoreRecoveryPlans: suspend (File) -> Unit = {},
    private val exportDossier: suspend () -> ByteArray? = { null },
    private val restoreDossier: suspend (File) -> Unit = {}
) {
    private val resolvedArchiveManager: BackupArchiveManager by lazy {
        archiveManager ?: BackupArchiveManager(
            workDir = BackupRestoreLock.resolveBackupWorkDir(noBackupFilesDir)
        )
    }
    private val restoreInFlight = AtomicBoolean(false)

    constructor(
        context: Context,
        liveDbProvider: () -> SupportSQLiteDatabase,
        liveDbFileProvider: () -> File = { context.applicationContext.getDatabasePath(DATABASE_FILE_NAME) },
        userPreferences: UserPreferences = UserPreferences(context.applicationContext),
        lock: BackupRestoreLock = BackupRestoreLock.global,
        onDatabaseMutated: () -> Unit = {},
        beforeDatabaseRestore: suspend () -> Unit = {},
        detachUnboundPlansAfterInterruptedRestore: suspend () -> Unit = {},
        exportRecoveryPlans: suspend () -> ByteArray? = { null },
        restoreRecoveryPlans: suspend (File) -> Unit = {},
        exportDossier: suspend () -> ByteArray? = { null },
        restoreDossier: suspend (File) -> Unit = {}
    ) : this(
        filesDir = context.applicationContext.filesDir,
        noBackupFilesDir = context.applicationContext.noBackupFilesDir,
        liveDbProvider = liveDbProvider,
        liveDbFileProvider = liveDbFileProvider,
        userPreferences = userPreferences,
        lock = lock,
        onDatabaseMutated = onDatabaseMutated,
        beforeDatabaseRestore = beforeDatabaseRestore,
        detachUnboundPlansAfterInterruptedRestore = detachUnboundPlansAfterInterruptedRestore,
        exportRecoveryPlans = exportRecoveryPlans,
        restoreRecoveryPlans = restoreRecoveryPlans,
        exportDossier = exportDossier,
        restoreDossier = restoreDossier
    )

    /**
     * Виконує експорт резервної копії у [outputStream] за двофазною схемою (Architecture v1.2, P0-3):
     * - Фаза A (коротко під [BackupRestoreLock]): консистентний SQLite snapshot + копіювання фото + налаштування.
     * - Фаза B (без блокування): підрахунок SHA-256, формування маніфесту, ZIP/шифрування та запис у потік.
     */
    suspend fun exportBackup(
        outputStream: OutputStream,
        password: CharArray? = null,
        onProgress: ((processedEntries: Int, totalEntries: Int) -> Unit)? = null,
        faultInjector: BackupFaultInjector = BackupFaultInjector.NoOp
    ): Result<BackupExportResult> = withContext(ioDispatcher) {
        val operationId = BackupRestoreLock.newOperationId()
        var backupTempDir: File? = null

        try {
            if (recoveryJournal.hasPendingJournal()) {
                return@withContext Result.failure(
                    IllegalStateException("Виявлено незавершене відновлення. Спочатку завершіть або відкотіть його.")
                )
            }

            // Попередня перевірка вільного місця (БД + WAL + поточні фото + 32 MiB)
            val preflightNeeded = estimateExportNeededBytes()
            val available = availableBytesProvider(noBackupFilesDir)
            if (available < preflightNeeded) {
                return@withContext Result.failure(
                    InsufficientStorageException(requiredBytes = preflightNeeded, availableBytes = available)
                )
            }

            // Фаза A: коротке блокування на зняття узгодженого знімка БД, фото і налаштувань
            val phaseAResult = lock.withOperationLock {
                val tempDir = BackupRestoreLock.createBackupTempDir(noBackupFilesDir, operationId)
                backupTempDir = tempDir

                val snapshotDbFile = File(tempDir, BackupArchiveManager.ENTRY_DATABASE)
                val snapshotInfo = sqliteManager.createConsistentSnapshot(
                    liveDb = liveDbProvider(),
                    liveDbFile = liveDbFileProvider(),
                    snapshotFile = snapshotDbFile
                )

                val stagedPhotos = photoManager.stagePhotosForBackup(
                    references = snapshotInfo.photoReferences,
                    backupTempDir = tempDir
                )

                val prefsFile = File(tempDir, BackupArchiveManager.ENTRY_PREFERENCES)
                val prefsPayload = BackupPreferencesPayload(
                    isPremium = userPreferences.isPremium,
                    notificationsEnabled = userPreferences.notificationsEnabled
                )
                RecoveryJournal.writePreferencesJson(prefsFile, prefsPayload)

                val archiveFiles = LinkedHashMap<String, File>(stagedPhotos.archiveFiles.size + 2)
                archiveFiles[BackupArchiveManager.ENTRY_DATABASE] = snapshotDbFile
                archiveFiles[BackupArchiveManager.ENTRY_PREFERENCES] = prefsFile
                archiveFiles.putAll(stagedPhotos.archiveFiles)
                exportRecoveryPlans()?.let { bytes ->
                    val plansFile = File(tempDir, BackupArchiveManager.ENTRY_RECOVERY_PLANS)
                    plansFile.writeBytes(bytes)
                    archiveFiles[BackupArchiveManager.ENTRY_RECOVERY_PLANS] = plansFile
                }
                exportDossier()?.let { bytes ->
                    val dossierFile = File(tempDir, BackupArchiveManager.ENTRY_DOSSIER)
                    dossierFile.writeBytes(bytes)
                    archiveFiles[BackupArchiveManager.ENTRY_DOSSIER] = dossierFile
                }

                PhaseASnapshot(
                    snapshotInfo = snapshotInfo,
                    stagedPhotos = stagedPhotos,
                    archiveFiles = archiveFiles
                )
            }

            // Фаза B: без BackupRestoreLock (AI-чат і робота з рослинами розблоковані)
            faultInjector.onPhaseBStarted()

            val useEncryption = password != null && password.isNotEmpty()
            val manifest = BackupManifest(
                formatVersion = when {
                    BackupArchiveManager.ENTRY_DOSSIER in phaseAResult.archiveFiles -> BackupManifest.CURRENT_FORMAT_VERSION
                    BackupArchiveManager.ENTRY_RECOVERY_PLANS in phaseAResult.archiveFiles -> BackupManifest.PLANS_FORMAT_VERSION
                    else -> BackupManifest.BASE_FORMAT_VERSION
                },
                appVersionName = appVersionName,
                dbVersion = phaseAResult.snapshotInfo.dbVersion,
                createdAtEpochMs = clock(),
                isEncrypted = useEncryption,
                counts = phaseAResult.snapshotInfo.counts.copy(
                    photoFiles = phaseAResult.stagedPhotos.archiveFiles.size
                )
            )

            val writtenManifest = resolvedArchiveManager.writeBackupArchive(
                manifest = manifest,
                archiveFiles = phaseAResult.archiveFiles,
                output = outputStream,
                password = password,
                onProgress = onProgress
            ).getOrElse { error ->
                if (RecoveryJournal.isInsufficientSpaceError(error)) {
                    throw InsufficientStorageException(
                        requiredBytes = preflightNeeded,
                        availableBytes = availableBytesProvider(noBackupFilesDir),
                        cause = error
                    )
                }
                throw error
            }

            Result.success(
                BackupExportResult(
                    manifest = writtenManifest,
                    stagedPhotosCount = phaseAResult.stagedPhotos.archiveFiles.size,
                    missingPhotosSkipped = phaseAResult.stagedPhotos.missingCount,
                    invalidPhotosSkipped = phaseAResult.stagedPhotos.invalidSkippedCount
                )
            )
        } catch (t: Throwable) {
            if (RecoveryJournal.isInsufficientSpaceError(t) && t !is InsufficientStorageException) {
                Result.failure(
                    InsufficientStorageException(
                        requiredBytes = estimateExportNeededBytes(),
                        availableBytes = availableBytesProvider(noBackupFilesDir),
                        cause = t
                    )
                )
            } else {
                Result.failure(t)
            }
        } finally {
            backupTempDir?.let { dir ->
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, dir)
            }
        }
    }

    /**
     * Виконує лише Етап 1 (розпакування та повну верифікацію архіву в ізольованому staging)
     * для попереднього перегляду користувачем (Zero-Mutation: жива БД, фото та журнал не змінюються).
     */
    suspend fun inspectBackupForPreview(
        inputStream: InputStream,
        archiveSizeBytes: Long = -1L,
        password: CharArray? = null,
        onProgress: ((processedEntries: Int) -> Unit)? = null,
        onStageChanged: ((RestoreStage) -> Unit)? = null
    ): Result<BackupPreviewInfo> = withContext(ioDispatcher) {
        val operationId = BackupRestoreLock.newOperationId()
        var stagingDirForCleanup: File? = null
        try {
            if (recoveryJournal.hasPendingJournal()) {
                return@withContext Result.failure(
                    IllegalStateException("Виявлено незавершений журнал відновлення. Спершу завершіть аварійне відновлення.")
                )
            }
            val stagingDir = BackupRestoreLock.allocateRestoreStagingDir(noBackupFilesDir, operationId)
            stagingDirForCleanup = stagingDir

            val requiredBytes = estimateRestoreNeededBytes(archiveSizeBytes)
            val available = availableBytesProvider(noBackupFilesDir)
            if (available < requiredBytes) {
                return@withContext Result.failure(
                    InsufficientStorageException(requiredBytes = requiredBytes, availableBytes = available)
                )
            }

            val prepared = prepareVerifiedStaging(
                inputStream = inputStream,
                stagingDir = stagingDir,
                requiredBytes = requiredBytes,
                password = password,
                onProgress = onProgress,
                onStageChanged = onStageChanged
            )
            Result.success(
                BackupPreviewInfo(
                    operationId = operationId,
                    manifest = prepared.verifiedArchive.manifest,
                    snapshotInfo = prepared.snapshotInfo,
                    stagingDir = stagingDir,
                    wasEncrypted = prepared.verifiedArchive.wasEncrypted,
                    archiveSizeBytes = archiveSizeBytes
                )
            )
        } catch (t: Throwable) {
            stagingDirForCleanup?.let { dir ->
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, dir)
            }
            if (t is CancellationException) {
                throw t
            }
            if (RecoveryJournal.isInsufficientSpaceError(t) && t !is InsufficientStorageException) {
                Result.failure(
                    InsufficientStorageException(
                        requiredBytes = estimateRestoreNeededBytes(archiveSizeBytes),
                        availableBytes = availableBytesProvider(noBackupFilesDir),
                        cause = t
                    )
                )
            } else {
                Result.failure(t)
            }
        }
    }

    /**
     * Безпечно видаляє тимчасовий staging попереднього перегляду при скасуванні або закритті діалогу.
     */
    suspend fun discardPreviewStaging(previewInfo: BackupPreviewInfo) = withContext(ioDispatcher) {
        BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, previewInfo.stagingDir)
    }

    /**
     * Виконує відновлення з уже перевіреного [BackupPreviewInfo] після підтвердження користувача.
     * Повторно перевіряє `restoreInFlight`, `!hasPendingJournal()`, вільне місце та цілісність staging.
     */
    suspend fun restoreFromValidatedStaging(
        previewInfo: BackupPreviewInfo,
        faultInjector: BackupFaultInjector = BackupFaultInjector.NoOp,
        onStageChanged: ((RestoreStage) -> Unit)? = null
    ): Result<BackupRestoreResult> = withContext(ioDispatcher) {
        if (!restoreInFlight.compareAndSet(false, true)) {
            return@withContext Result.failure(
                ConcurrentBackupOperationException(
                    "Інша операція відновлення вже виконується. Дочекайтеся її завершення."
                )
            )
        }

        var keepStagingForRecovery = false
        val stagingDir = previewInfo.stagingDir

        try {
            if (recoveryJournal.hasPendingJournal()) {
                return@withContext Result.failure(
                    IllegalStateException("Виявлено незавершений журнал відновлення. Спершу завершіть аварійне відновлення.")
                )
            }
            if (!BackupRestoreLock.isOwnedOperationDir(noBackupFilesDir, stagingDir) ||
                !stagingDir.exists() || !stagingDir.isDirectory
            ) {
                throw BackupArchiveException.CorruptedArchive("Тимчасові файли попереднього перегляду відсутні або небезпечні")
            }

            val requiredBytes = estimateRestoreNeededBytes(previewInfo.archiveSizeBytes)
            val available = availableBytesProvider(noBackupFilesDir)
            if (available < requiredBytes) {
                return@withContext Result.failure(
                    InsufficientStorageException(requiredBytes = requiredBytes, availableBytes = available)
                )
            }

            // Повторна верифікація БД та контрольних сум файлів перед входом у STAGING_VALIDATED
            onStageChanged?.invoke(RestoreStage.CHECKING_DATABASE)
            val stagedDbFile = File(stagingDir, BackupArchiveManager.ENTRY_DATABASE)
            sqliteManager.verifyAndInspectSnapshot(
                snapshotFile = stagedDbFile,
                minSupportedDbVersion = SqliteSnapshotManager.MIN_SUPPORTED_DB_VERSION,
                maxSupportedDbVersion = SqliteSnapshotManager.SUPPORTED_DB_VERSION
            )
            for ((relPath, expectedHash) in previewInfo.manifest.checksumsSha256) {
                val target = File(stagingDir, relPath)
                if (!target.exists() || !target.isFile ||
                    !BackupChecksum.sha256Hex(target).equals(expectedHash, ignoreCase = true)
                ) {
                    throw BackupArchiveException.ChecksumMismatch("Пошкоджений файл у staging: $relPath")
                }
            }

            val result = executeStagedRestoreLocked(
                operationId = previewInfo.operationId,
                manifest = previewInfo.manifest,
                stagingDir = stagingDir,
                stagedDbFile = stagedDbFile,
                requiredBytes = requiredBytes,
                faultInjector = faultInjector,
                onStageChanged = onStageChanged,
                onKeepStagingForRecovery = { keepStagingForRecovery = true }
            )
            Result.success(result)
        } catch (t: Throwable) {
            handleRestoreException(
                t = t,
                archiveSizeBytes = previewInfo.archiveSizeBytes,
                stagingDirForCleanup = stagingDir,
                keepStagingForRecovery = keepStagingForRecovery
            )
        } finally {
            restoreInFlight.set(false)
        }
    }

    /**
     * Виконує безпечне транзакційне відновлення з [inputStream].
     *
     * Повністю перевіряє архів (пароль, Chunked AES-256-GCM, ZIP-ліміти, SHA-256, цілісність SQLite)
     * ДО будь-якої зміни існуючої БД, фотографій чи налаштувань.
     */
    suspend fun restoreBackup(
        inputStream: InputStream,
        archiveSizeBytes: Long = -1L,
        password: CharArray? = null,
        onProgress: ((processedEntries: Int) -> Unit)? = null,
        faultInjector: BackupFaultInjector = BackupFaultInjector.NoOp,
        onStageChanged: ((RestoreStage) -> Unit)? = null
    ): Result<BackupRestoreResult> = withContext(ioDispatcher) {
        if (!restoreInFlight.compareAndSet(false, true)) {
            return@withContext Result.failure(
                ConcurrentBackupOperationException(
                    "Інша операція відновлення вже виконується. Дочекайтеся її завершення."
                )
            )
        }

        var stagingDirForCleanup: File? = null
        var keepStagingForRecovery = false

        try {
            val operationId = BackupRestoreLock.newOperationId()
            val stagingDir = BackupRestoreLock.allocateRestoreStagingDir(noBackupFilesDir, operationId)
            stagingDirForCleanup = stagingDir

            if (recoveryJournal.hasPendingJournal()) {
                return@withContext Result.failure(
                    IllegalStateException("Виявлено незавершений журнал відновлення. Спершу завершіть аварійне відновлення.")
                )
            }

            val requiredBytes = estimateRestoreNeededBytes(archiveSizeBytes)
            val available = availableBytesProvider(noBackupFilesDir)
            if (available < requiredBytes) {
                return@withContext Result.failure(
                    InsufficientStorageException(requiredBytes = requiredBytes, availableBytes = available)
                )
            }

            val prepared = prepareVerifiedStaging(
                inputStream = inputStream,
                stagingDir = stagingDir,
                requiredBytes = requiredBytes,
                password = password,
                onProgress = onProgress,
                onStageChanged = onStageChanged
            )

            val restoreResult = executeStagedRestoreLocked(
                operationId = operationId,
                manifest = prepared.verifiedArchive.manifest,
                stagingDir = stagingDir,
                stagedDbFile = prepared.stagedDbFile,
                requiredBytes = requiredBytes,
                faultInjector = faultInjector,
                onStageChanged = onStageChanged,
                onKeepStagingForRecovery = { keepStagingForRecovery = true }
            )

            Result.success(restoreResult)
        } catch (t: Throwable) {
            handleRestoreException(
                t = t,
                archiveSizeBytes = archiveSizeBytes,
                stagingDirForCleanup = stagingDirForCleanup,
                keepStagingForRecovery = keepStagingForRecovery
            )
        } finally {
            restoreInFlight.set(false)
        }
    }

    private fun prepareVerifiedStaging(
        inputStream: InputStream,
        stagingDir: File,
        requiredBytes: Long,
        password: CharArray?,
        onProgress: ((processedEntries: Int) -> Unit)?,
        onStageChanged: ((RestoreStage) -> Unit)? = null
    ): PreparedStaging {
        onStageChanged?.invoke(RestoreStage.CHECKING_ARCHIVE)
        val verifiedArchive = resolvedArchiveManager.extractAndVerifyArchive(
            input = inputStream,
            stagingDir = stagingDir,
            password = password,
            maxSupportedDbVersion = SqliteSnapshotManager.SUPPORTED_DB_VERSION,
            onProgress = onProgress
        ).getOrElse { error ->
            if (RecoveryJournal.isInsufficientSpaceError(error)) {
                throw InsufficientStorageException(
                    requiredBytes = requiredBytes,
                    availableBytes = availableBytesProvider(noBackupFilesDir),
                    cause = error
                )
            }
            throw error
        }

        if (verifiedArchive.manifest.dbVersion < SqliteSnapshotManager.MIN_SUPPORTED_DB_VERSION) {
            throw BackupSnapshotException.UnsupportedSchema(
                "Версія бази даних у резервній копії (${verifiedArchive.manifest.dbVersion}) застаріла і не підтримується (потрібна версія ${SqliteSnapshotManager.MIN_SUPPORTED_DB_VERSION})"
            )
        }

        val stagedDbFile = verifiedArchive.unpackedFiles[BackupArchiveManager.ENTRY_DATABASE]
            ?: throw BackupArchiveException.InvalidManifest(
                "У розпакованому архіві відсутній ${BackupArchiveManager.ENTRY_DATABASE}"
            )

        onStageChanged?.invoke(RestoreStage.CHECKING_DATABASE)
        val snapshotInfo = sqliteManager.verifyAndInspectSnapshot(
            snapshotFile = stagedDbFile,
            minSupportedDbVersion = SqliteSnapshotManager.MIN_SUPPORTED_DB_VERSION,
            maxSupportedDbVersion = SqliteSnapshotManager.SUPPORTED_DB_VERSION
        )
        return PreparedStaging(
            verifiedArchive = verifiedArchive,
            stagedDbFile = stagedDbFile,
            snapshotInfo = snapshotInfo
        )
    }

    private suspend fun executeStagedRestoreLocked(
        operationId: String,
        manifest: BackupManifest,
        stagingDir: File,
        stagedDbFile: File,
        requiredBytes: Long,
        faultInjector: BackupFaultInjector,
        onStageChanged: ((RestoreStage) -> Unit)? = null,
        onKeepStagingForRecovery: () -> Unit
    ): BackupRestoreResult {
        val rollbackDir = File(
            noBackupFilesDir,
            "${BackupRestoreLock.ROLLBACK_PHOTOS_PREFIX}$operationId"
        )
        val expectedPhotoChecksums = manifest.checksumsSha256
            .filterKeys { it.startsWith("plants/") || it.startsWith("chat_photos/") }

        return lock.withOperationLock {
            if (recoveryJournal.hasPendingJournal()) {
                throw ConcurrentBackupOperationException(
                    "Під час підготовки відновлення виявлено інший активний журнал відновлення."
                )
            }
            beforeDatabaseRestore()
            var journalEntry = RecoveryJournalEntry(
                operationId = operationId,
                state = RecoveryState.STAGING_VALIDATED,
                stagingDirPath = stagingDir.absolutePath,
                rollbackDirPath = rollbackDir.absolutePath,
                expectedPhotoChecksums = expectedPhotoChecksums
            )
            recoveryJournal.writeEntry(journalEntry)
            faultInjector.onAfterStagingValidated()

            // Етап 2: переміщення поточних фото в ізольований rollback
            onStageChanged?.invoke(RestoreStage.PREPARING_RESTORE)
            journalEntry = journalEntry.copy(state = RecoveryState.PHOTOS_BACKING_UP)
            recoveryJournal.writeEntry(journalEntry)

            val createdRollbackDir = BackupRestoreLock.createRollbackPhotosDir(noBackupFilesDir, operationId)
            photoManager.moveCurrentPhotosToRollback(
                rollbackDir = createdRollbackDir,
                simulateCrashAfterPlantsMove = faultInjector.shouldCrashAfterPlantsRollbackMove()
            )

            journalEntry = journalEntry.copy(state = RecoveryState.PHOTOS_BACKED_UP)
            recoveryJournal.writeEntry(journalEntry)
            faultInjector.onAfterPhotosBackedUp()

            // Етап 3: транзакційне відновлення усіх 6 таблиць у Room v5
            onStageChanged?.invoke(RestoreStage.RESTORING_COLLECTION)
            val restoredCounts = sqliteManager.restoreFromStagingDatabase(
                liveDb = liveDbProvider(),
                stagingDbFile = stagedDbFile,
                resolver = resolver,
                onBeforeCommit = { preDigest, expectedDigest ->
                    journalEntry = journalEntry.copy(
                        state = RecoveryState.DB_COMMITTING,
                        preRestoreDigestSha256 = preDigest,
                        expectedRestoreDigestSha256 = expectedDigest
                    )
                    recoveryJournal.writeEntry(journalEntry)
                    faultInjector.onBeforeDbCommit()
                }
            )
            runCatching { onDatabaseMutated() }

            faultInjector.onAfterDbCommitBeforeJournalUpdate()

            journalEntry = journalEntry.copy(state = RecoveryState.DB_COMMITTED)
            recoveryJournal.writeEntry(journalEntry)

            // Етап 4: відновлення фотографій та налаштувань
            onStageChanged?.invoke(RestoreStage.COPYING_PHOTOS)
            val restoredPhotosCount = try {
                val copied = photoManager.applyRestoredPhotosFromStaging(
                    stagingDir = stagingDir,
                    failAfterCopiedFilesCount = faultInjector.failAfterRestoredPhotosCount()
                )
                RecoveryJournal.applyPreferencesFromStaging(stagingDir, userPreferences)
                applyStagedRecoveryPlans(stagingDir)
                copied
            } catch (t: Throwable) {
                onKeepStagingForRecovery()
                if (RecoveryJournal.isInsufficientSpaceError(t)) {
                    val msg = RecoveryJournal.buildInsufficientSpaceMessage(requiredBytes)
                    recoveryJournal.writeEntry(journalEntry.copy(lastError = msg))
                    lock.enterRecoveryBlockedMode(msg)
                    return@withOperationLock BackupRestoreResult.PausedInsufficientSpace(
                        requiredBytes = requiredBytes,
                        availableBytes = availableBytesProvider(noBackupFilesDir),
                        message = msg
                    )
                }
                throw t
            }

            journalEntry = journalEntry.copy(state = RecoveryState.PHOTOS_APPLIED)
            recoveryJournal.writeEntry(journalEntry)
            faultInjector.onAfterPhotosAppliedBeforeCleanup()

            // Етап 5: фінальне очищення rollback, staging і журналу
            onStageChanged?.invoke(RestoreStage.FINALIZING)
            BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, createdRollbackDir)
            BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, stagingDir)
            recoveryJournal.clear()

            BackupRestoreResult.Success(
                manifest = manifest,
                restoredCounts = restoredCounts,
                restoredPhotosCount = restoredPhotosCount
            )
        }
    }

    private suspend fun handleRestoreException(
        t: Throwable,
        archiveSizeBytes: Long,
        stagingDirForCleanup: File?,
        keepStagingForRecovery: Boolean
    ): Result<BackupRestoreResult> {
        if (t is SimulatedRecoveryCrashException) {
            return Result.failure(t)
        }
        var shouldKeepStaging = keepStagingForRecovery
        if (!shouldKeepStaging && recoveryJournal.hasPendingJournal()) {
            runCatching {
                val current = recoveryJournal.readEntry()
                if (current != null && current.state != RecoveryState.DB_COMMITTED) {
                    val outcome = lock.withOperationLock {
                        recoveryJournal.recoverIfNeeded(
                            liveDb = liveDbProvider(),
                            sqliteManager = sqliteManager,
                            photoManager = photoManager,
                            userPreferences = userPreferences,
                            onApplyStagedExtras = ::applyStagedRecoveryPlans
                        )
                    }
                    if (outcome is RecoveryOutcome.PausedInsufficientSpace) {
                        shouldKeepStaging = true
                        lock.enterRecoveryBlockedMode(outcome.message, isDbReadable = true)
                    } else if (outcome is RecoveryOutcome.Failed) {
                        shouldKeepStaging = true
                        lock.enterRecoveryBlockedMode(outcome.reason, isDbReadable = outcome.isDbReadable)
                    }
                } else if (current?.state == RecoveryState.DB_COMMITTED) {
                    shouldKeepStaging = true
                }
            }.onFailure { err ->
                shouldKeepStaging = true
                lock.enterRecoveryBlockedMode(
                    err.message ?: "Помилка відновлення журналу: застосунок у безпечному режимі",
                    isDbReadable = false
                )
            }
        }
        if (recoveryJournal.hasPendingJournal() && !lock.isRecoveryBlocked()) {
            lock.enterRecoveryBlockedMode(
                t.message ?: "Операція відновлення завершилася з помилкою: запис даних заблоковано",
                isDbReadable = true
            )
        }
        if (!shouldKeepStaging && !recoveryJournal.hasPendingJournal()) {
            stagingDirForCleanup?.let { dir ->
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, dir)
            }
        }
        return if (RecoveryJournal.isInsufficientSpaceError(t) && t !is InsufficientStorageException) {
            Result.failure(
                InsufficientStorageException(
                    requiredBytes = estimateRestoreNeededBytes(archiveSizeBytes),
                    availableBytes = availableBytesProvider(noBackupFilesDir),
                    cause = t
                )
            )
        } else {
            Result.failure(t)
        }
    }

    /**
     * Безпечно прибирає осиротілі тимчасові директорії (`restore_staging_*`, `backup_tmp_*`),
     * лише якщо немає активного журналу відновлення та активних операцій.
     */
    suspend fun cleanupOrphanTempDirsWhenIdle(
        minAgeMs: Long = DEFAULT_ORPHAN_DIR_AGE_MS
    ): Int = withContext(ioDispatcher) {
        if (recoveryJournal.hasPendingJournal() || lock.isOperationInProgress() || lock.isRecoveryBlocked()) {
            return@withContext 0
        }
        lock.withOperationLock {
            if (recoveryJournal.hasPendingJournal() || lock.isRecoveryBlocked()) {
                return@withOperationLock 0
            }
            val now = clock()
            var deleted = 0
            val children = noBackupFilesDir.listFiles().orEmpty()
            for (child in children) {
                val name = child.name
                val isOrphanTarget = child.isDirectory &&
                    (name.startsWith(BackupRestoreLock.RESTORE_STAGING_PREFIX) ||
                        name.startsWith(BackupRestoreLock.BACKUP_TEMP_PREFIX))
                if (isOrphanTarget &&
                    BackupRestoreLock.isOwnedOperationDir(noBackupFilesDir, child) &&
                    now - child.lastModified() >= minAgeMs &&
                    BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, child)
                ) {
                    deleted++
                }
            }
            deleted
        }
    }

    /**
     * Виконує ідемпотентне відновлення або відкат за [RecoveryJournal] під [BackupRestoreLock].
     */
    suspend fun recoverPendingOperationIfNeeded(): RecoveryOutcome = withContext(ioDispatcher) {
        if (!recoveryJournal.hasPendingJournal()) {
            lock.clearRecoveryBlockedMode()
            return@withContext RecoveryOutcome.NothingToRecover
        }
        lock.withOperationLock {
            val outcome = recoveryJournal.recoverIfNeeded(
                liveDb = liveDbProvider(),
                sqliteManager = sqliteManager,
                photoManager = photoManager,
                userPreferences = userPreferences,
                onApplyStagedExtras = ::applyStagedRecoveryPlans,
                onDatabaseIdentityResolved = { alreadyRestored ->
                    if (alreadyRestored) detachUnboundPlansAfterInterruptedRestore() else beforeDatabaseRestore()
                }
            )
            when (outcome) {
                is RecoveryOutcome.NothingToRecover -> lock.clearRecoveryBlockedMode()
                is RecoveryOutcome.RolledBackCleanly,
                is RecoveryOutcome.CompletedForwardRecovery -> {
                    lock.clearRecoveryBlockedMode()
                    runCatching { onDatabaseMutated() }
                }
                is RecoveryOutcome.PausedInsufficientSpace -> lock.enterRecoveryBlockedMode(outcome.message)
                is RecoveryOutcome.Failed -> lock.enterRecoveryBlockedMode(outcome.reason, isDbReadable = outcome.isDbReadable)
            }
            outcome
        }
    }

    private suspend fun applyStagedRecoveryPlans(stagingDir: File) {
        val staged = File(stagingDir, BackupArchiveManager.ENTRY_RECOVERY_PLANS)
        if (staged.isFile) restoreRecoveryPlans(staged)
        val dossier = File(stagingDir, BackupArchiveManager.ENTRY_DOSSIER)
        if (dossier.isFile) restoreDossier(dossier)
    }

    private fun estimateExportNeededBytes(): Long {
        val dbFile = runCatching { liveDbFileProvider() }.getOrNull()
        val dbBytes = dbFile?.takeIf { it.exists() }?.length() ?: 0L
        val walFile = dbFile?.let { File("${it.absolutePath}-wal") }
        val walBytes = walFile?.takeIf { it.exists() }?.length() ?: 0L
        val photosBytes = estimateDirBytes(File(filesDir, "plants")) +
            estimateDirBytes(File(filesDir, "chat_photos"))
        return dbBytes + walBytes + photosBytes + EXPORT_SAFETY_MARGIN_BYTES
    }

    private fun estimateRestoreNeededBytes(archiveSizeBytes: Long): Long {
        val base = if (archiveSizeBytes > 0L) {
            maxOf(archiveSizeBytes * 2L, MIN_RESTORE_ESTIMATE_BYTES)
        } else {
            MIN_RESTORE_ESTIMATE_BYTES
        }
        return base + EXPORT_SAFETY_MARGIN_BYTES
    }

    private fun estimateDirBytes(dir: File): Long {
        if (!dir.exists() || !dir.isDirectory) return 0L
        var total = 0L
        dir.walkTopDown().filter { it.isFile }.forEach { total += it.length() }
        return total
    }

    private data class PhaseASnapshot(
        val snapshotInfo: SqliteSnapshotInfo,
        val stagedPhotos: StagedPhotosResult,
        val archiveFiles: Map<String, File>
    )

    private data class PreparedStaging(
        val verifiedArchive: VerifiedBackupArchive,
        val stagedDbFile: File,
        val snapshotInfo: SqliteSnapshotInfo
    )

    companion object {
        const val DATABASE_FILE_NAME = "flowers_database.db"
        private const val EXPORT_SAFETY_MARGIN_BYTES = 32L * 1024L * 1024L
        private const val MIN_RESTORE_ESTIMATE_BYTES = 64L * 1024L * 1024L
        private const val DEFAULT_ORPHAN_DIR_AGE_MS = 60L * 60L * 1000L
    }
}
