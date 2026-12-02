package com.flowers.app.data.backup

import android.content.Context
import android.os.StatFs
import androidx.sqlite.db.SupportSQLiteDatabase
import com.flowers.app.BuildConfig
import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.preferences.UserPreferences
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
    val missingPhotosSkipped: Int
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
    private val archiveManager: BackupArchiveManager = BackupArchiveManager(
        workDir = BackupRestoreLock.resolveBackupWorkDir(noBackupFilesDir)
    ),
    private val recoveryJournal: RecoveryJournal = RecoveryJournal(noBackupFilesDir),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val availableBytesProvider: (File) -> Long = { dir ->
        val target = if (dir.exists()) dir else (dir.parentFile ?: dir)
        runCatching { StatFs(target.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
    }
) {
    private val restoreInFlight = AtomicBoolean(false)

    constructor(
        context: Context,
        liveDbProvider: () -> SupportSQLiteDatabase,
        liveDbFileProvider: () -> File = { context.applicationContext.getDatabasePath(DATABASE_FILE_NAME) },
        userPreferences: UserPreferences = UserPreferences(context.applicationContext),
        lock: BackupRestoreLock = BackupRestoreLock.global
    ) : this(
        filesDir = context.applicationContext.filesDir,
        noBackupFilesDir = context.applicationContext.noBackupFilesDir,
        liveDbProvider = liveDbProvider,
        liveDbFileProvider = liveDbFileProvider,
        userPreferences = userPreferences,
        lock = lock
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
                formatVersion = BackupManifest.CURRENT_FORMAT_VERSION,
                appVersionName = appVersionName,
                dbVersion = phaseAResult.snapshotInfo.dbVersion,
                createdAtEpochMs = clock(),
                isEncrypted = useEncryption,
                counts = phaseAResult.snapshotInfo.counts.copy(
                    photoFiles = phaseAResult.stagedPhotos.archiveFiles.size
                )
            )

            val writtenManifest = archiveManager.writeBackupArchive(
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
                    missingPhotosSkipped = phaseAResult.stagedPhotos.missingCount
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
        faultInjector: BackupFaultInjector = BackupFaultInjector.NoOp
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
            val rollbackDir = File(
                noBackupFilesDir,
                "${BackupRestoreLock.ROLLBACK_PHOTOS_PREFIX}$operationId"
            )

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

            // Етап 1 (до будь-яких змін живої БД/фото): розпакування і повна верифікація архіву
            val verifiedArchive = archiveManager.extractAndVerifyArchive(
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

            // Перевірка цілісності staging БД до захоплення журналу і до зміни робочих файлів
            sqliteManager.verifyAndInspectSnapshot(
                snapshotFile = stagedDbFile,
                minSupportedDbVersion = SqliteSnapshotManager.MIN_SUPPORTED_DB_VERSION,
                maxSupportedDbVersion = SqliteSnapshotManager.SUPPORTED_DB_VERSION
            )

            // Етапи 2-5 під єдиним BackupRestoreLock
            val expectedPhotoChecksums = verifiedArchive.manifest.checksumsSha256
                .filterKeys { it.startsWith("plants/") || it.startsWith("chat_photos/") }

            val restoreResult = lock.withOperationLock {
                if (recoveryJournal.hasPendingJournal()) {
                    throw ConcurrentBackupOperationException(
                        "Під час підготовки відновлення виявлено інший активний журнал відновлення."
                    )
                }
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

                faultInjector.onAfterDbCommitBeforeJournalUpdate()

                journalEntry = journalEntry.copy(state = RecoveryState.DB_COMMITTED)
                recoveryJournal.writeEntry(journalEntry)

                // Етап 4: відновлення фотографій та налаштувань
                val restoredPhotosCount = try {
                    val copied = photoManager.applyRestoredPhotosFromStaging(
                        stagingDir = stagingDir,
                        failAfterCopiedFilesCount = faultInjector.failAfterRestoredPhotosCount()
                    )
                    RecoveryJournal.applyPreferencesFromStaging(stagingDir, userPreferences)
                    copied
                } catch (t: Throwable) {
                    if (RecoveryJournal.isInsufficientSpaceError(t)) {
                        keepStagingForRecovery = true
                        val msg = RecoveryJournal.buildInsufficientSpaceMessage(requiredBytes)
                        recoveryJournal.writeEntry(journalEntry.copy(lastError = msg))
                        lock.enterRecoveryBlockedMode(msg)
                        return@withOperationLock BackupRestoreResult.PausedInsufficientSpace(
                            requiredBytes = requiredBytes,
                            availableBytes = availableBytesProvider(noBackupFilesDir),
                            message = msg
                        )
                    }
                    keepStagingForRecovery = true
                    throw t
                }

                journalEntry = journalEntry.copy(state = RecoveryState.PHOTOS_APPLIED)
                recoveryJournal.writeEntry(journalEntry)
                faultInjector.onAfterPhotosAppliedBeforeCleanup()

                // Етап 5: фінальне очищення rollback, staging і журналу
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, createdRollbackDir)
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, stagingDir)
                recoveryJournal.clear()

                BackupRestoreResult.Success(
                    manifest = verifiedArchive.manifest,
                    restoredCounts = restoredCounts,
                    restoredPhotosCount = restoredPhotosCount
                )
            }

            Result.success(restoreResult)
        } catch (t: Throwable) {
            if (t is SimulatedRecoveryCrashException) {
                return@withContext Result.failure(t)
            }
            if (!keepStagingForRecovery && recoveryJournal.hasPendingJournal()) {
                // Якщо ми впали до DB_COMMITTED (або під час rollback-фази), одразу пробуємо безпечно відкотити
                runCatching {
                    val current = recoveryJournal.readEntry()
                    if (current != null && current.state != RecoveryState.DB_COMMITTED) {
                        val outcome = lock.withOperationLock {
                            recoveryJournal.recoverIfNeeded(
                                liveDb = liveDbProvider(),
                                sqliteManager = sqliteManager,
                                photoManager = photoManager,
                                userPreferences = userPreferences
                            )
                        }
                        if (outcome is RecoveryOutcome.PausedInsufficientSpace) {
                            keepStagingForRecovery = true
                            lock.enterRecoveryBlockedMode(outcome.message)
                        } else if (outcome is RecoveryOutcome.Failed) {
                            keepStagingForRecovery = true
                            lock.enterRecoveryBlockedMode(outcome.reason)
                        }
                    } else if (current?.state == RecoveryState.DB_COMMITTED) {
                        keepStagingForRecovery = true
                    }
                }.onFailure { err ->
                    keepStagingForRecovery = true
                    lock.enterRecoveryBlockedMode(
                        err.message ?: "Помилка відновлення журналу: застосунок у безпечному режимі"
                    )
                }
            }
            if (recoveryJournal.hasPendingJournal()) {
                lock.enterRecoveryBlockedMode(
                    t.message ?: "Операція відновлення завершилася з помилкою: запис даних заблоковано"
                )
            }
            if (!keepStagingForRecovery && !recoveryJournal.hasPendingJournal()) {
                stagingDirForCleanup?.let { dir ->
                    BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, dir)
                }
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
        } finally {
            restoreInFlight.set(false)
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
                userPreferences = userPreferences
            )
            when (outcome) {
                is RecoveryOutcome.NothingToRecover,
                is RecoveryOutcome.RolledBackCleanly,
                is RecoveryOutcome.CompletedForwardRecovery -> lock.clearRecoveryBlockedMode()
                is RecoveryOutcome.PausedInsufficientSpace -> lock.enterRecoveryBlockedMode(outcome.message)
                is RecoveryOutcome.Failed -> lock.enterRecoveryBlockedMode(outcome.reason)
            }
            outcome
        }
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

    companion object {
        const val DATABASE_FILE_NAME = "flowers_database.db"
        private const val EXPORT_SAFETY_MARGIN_BYTES = 32L * 1024L * 1024L
        private const val MIN_RESTORE_ESTIMATE_BYTES = 64L * 1024L * 1024L
    }
}
