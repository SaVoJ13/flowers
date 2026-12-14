package com.flowers.app.data.backup

import android.os.StatFs
import android.system.ErrnoException
import android.system.OsConstants
import androidx.sqlite.db.SupportSQLiteDatabase
import com.flowers.app.data.preferences.UserPreferences
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption

enum class RecoveryState {
    STAGING_VALIDATED,
    PHOTOS_BACKING_UP,
    PHOTOS_BACKED_UP,
    DB_COMMITTING,
    DB_COMMITTED,
    PHOTOS_APPLIED
}

data class RecoveryJournalEntry(
    val operationId: String,
    val state: RecoveryState,
    val stagingDirPath: String,
    val rollbackDirPath: String,
    val preRestoreDigestSha256: String? = null,
    val expectedRestoreDigestSha256: String? = null,
    val expectedPhotoChecksums: Map<String, String> = emptyMap(),
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val lastError: String? = null
)

data class BackupPreferencesPayload(
    val isPremium: Boolean = true,
    val notificationsEnabled: Boolean = true
)

sealed class RecoveryOutcome {
    data object NothingToRecover : RecoveryOutcome()
    data class RolledBackCleanly(val fromState: RecoveryState) : RecoveryOutcome()
    data class CompletedForwardRecovery(val fromState: RecoveryState, val restoredPhotosCount: Int = 0) :
        RecoveryOutcome()

    data class PausedInsufficientSpace(
        val requiredBytes: Long,
        val availableBytes: Long,
        val message: String
    ) : RecoveryOutcome()

    data class Failed(
        val state: RecoveryState,
        val reason: String,
        val isDbReadable: Boolean = false
    ) : RecoveryOutcome()
}

/**
 * Виняток при виявленні пошкодженого або невалідного файлу журналу відновлення.
 */
class CorruptedRecoveryJournalException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

/**
 * Постійний журнал станів відновлення (`noBackupFilesDir/backup_recovery_journal.json`).
 *
 * Забезпечує:
 * - атомарний запис стану через `.tmp` + `fsync` + `ATOMIC_MOVE`;
 * - ідемпотентне аварійне відновлення або безпечний відкат на кожній межі станів;
 * - коректну обробку `ENOSPC` без втрати даних попередньої колекції або етапу `DB_COMMITTED`.
 */
class RecoveryJournal(
    private val noBackupFilesDir: File,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val availableBytesProvider: (File) -> Long = { dir ->
        val target = if (dir.exists()) dir else (dir.parentFile ?: dir)
        runCatching { StatFs(target.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
    }
) {
    val journalFile: File
        get() = File(noBackupFilesDir, JOURNAL_FILE_NAME)

    /**
     * Fail-closed перевірка наявності будь-якого об'єкта за шляхом журналу
     * (звичайний файл, каталог, символічне або зламане посилання тощо).
     */
    fun hasPendingJournal(): Boolean =
        Files.exists(journalFile.toPath(), LinkOption.NOFOLLOW_LINKS)

    fun readEntry(): RecoveryJournalEntry? {
        val file = journalFile
        val path = file.toPath()
        if (Files.isSymbolicLink(path)) {
            throw BackupArchiveException.SecurityViolation("Файл журналу відновлення є символічним посиланням")
        }
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return null
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw CorruptedRecoveryJournalException("Шлях журналу відновлення не є файлом")
        }
        val json = try {
            file.readText(StandardCharsets.UTF_8)
        } catch (e: Exception) {
            throw CorruptedRecoveryJournalException("Неможливо прочитати журнал відновлення: ${e.message}", e)
        }
        val parsed: RecoveryJournalEntry = try {
            GSON.fromJson(json, RecoveryJournalEntry::class.java)
        } catch (e: Exception) {
            throw CorruptedRecoveryJournalException("Пошкоджений JSON журналу відновлення: ${e.message}", e)
        } ?: throw CorruptedRecoveryJournalException("Журнал відновлення порожній або містить null")

        validateEntry(parsed)
        return parsed
    }

    private fun validateEntry(entry: RecoveryJournalEntry) {
        val opId: String? = entry.operationId
        if (opId.isNullOrBlank()) {
            throw CorruptedRecoveryJournalException("У журналі відновлення відсутній operationId")
        }
        val st: RecoveryState? = entry.state
        if (st == null) {
            throw CorruptedRecoveryJournalException("У журналі відновлення невідомий або відсутній state")
        }
        val stagingPath: String? = entry.stagingDirPath
        val rollbackPath: String? = entry.rollbackDirPath
        if (stagingPath.isNullOrBlank() || rollbackPath.isNullOrBlank()) {
            throw CorruptedRecoveryJournalException("У журналі відновлення відсутні шляхи staging або rollback")
        }
        val stagingDir = File(stagingPath)
        val rollbackDir = File(rollbackPath)
        if (!stagingDir.name.startsWith(BackupRestoreLock.RESTORE_STAGING_PREFIX) ||
            !BackupRestoreLock.isOwnedOperationDir(noBackupFilesDir, stagingDir)
        ) {
            throw CorruptedRecoveryJournalException(
                "Некоректний або небезпечний stagingDirPath у журналі: $stagingPath"
            )
        }
        if (!rollbackDir.name.startsWith(BackupRestoreLock.ROLLBACK_PHOTOS_PREFIX) ||
            !BackupRestoreLock.isOwnedOperationDir(noBackupFilesDir, rollbackDir)
        ) {
            throw CorruptedRecoveryJournalException(
                "Некоректний або небезпечний rollbackDirPath у журналі: $rollbackPath"
            )
        }
        val checksums: Map<String, String>? = entry.expectedPhotoChecksums
        if (checksums == null) {
            throw CorruptedRecoveryJournalException("У журналі відновлення відсутнє поле expectedPhotoChecksums")
        }
    }

    fun writeEntry(entry: RecoveryJournalEntry) {
        if (Files.isSymbolicLink(noBackupFilesDir.toPath())) {
            throw BackupArchiveException.SecurityViolation("noBackupFilesDir є символічним посиланням")
        }
        if (!noBackupFilesDir.exists() && !noBackupFilesDir.mkdirs()) {
            throw IllegalStateException("Неможливо створити noBackupFilesDir для журналу")
        }

        val updated = entry.copy(updatedAtEpochMs = clock())
        val jsonBytes = GSON.toJson(updated).toByteArray(StandardCharsets.UTF_8)
        val tmpFile = File(noBackupFilesDir, "$JOURNAL_FILE_NAME.tmp")
        try {
            FileOutputStream(tmpFile).use { out ->
                out.write(jsonBytes)
                out.flush()
                out.fd.sync()
            }
            moveReplacing(tmpFile, journalFile)
        } finally {
            if (tmpFile.exists()) {
                tmpFile.delete()
            }
        }
    }

    fun clear() {
        val file = journalFile
        if (file.exists() && !Files.isSymbolicLink(file.toPath())) {
            file.delete()
        }
    }

    /**
     * Виконує автоматичне ідемпотентне відновлення або відкат, якщо попередня операція
     * завершилася аварійно (або була призупинена через нестачу місця).
     *
     * Має викликатися під [BackupRestoreLock] до фонового автозаповнення Room та очищення фото.
     */
    suspend fun recoverIfNeeded(
        liveDb: SupportSQLiteDatabase,
        sqliteManager: SqliteSnapshotManager,
        photoManager: PhotoSnapshotManager,
        userPreferences: UserPreferences? = null,
        onDatabaseIdentityResolved: suspend (alreadyRestored: Boolean) -> Unit = {},
        onApplyStagedExtras: suspend (stagingDir: File) -> Unit = {}
    ): RecoveryOutcome {
        if (!hasPendingJournal()) return RecoveryOutcome.NothingToRecover
        val entry = try {
            readEntry() ?: return RecoveryOutcome.Failed(
                RecoveryState.STAGING_VALIDATED,
                "Журнал відновлення пошкоджений або порожній"
            )
        } catch (t: Throwable) {
            // При пошкодженому журналі суворо заборонено повертати NothingToRecover або видаляти staging/rollback
            return RecoveryOutcome.Failed(
                RecoveryState.STAGING_VALIDATED,
                t.message ?: "Журнал відновлення пошкоджений"
            )
        }
        val stagingDir = File(entry.stagingDirPath)
        val rollbackDir = File(entry.rollbackDirPath)

        fun restoredDatabaseHasDifferentIdentity(): Boolean {
            val previousDigest = entry.preRestoreDigestSha256 ?: return true
            return previousDigest != entry.expectedRestoreDigestSha256 ||
                sqliteManager.computeLiveCanonicalDigestSha256(liveDb) != previousDigest
        }

        return when (entry.state) {
            RecoveryState.STAGING_VALIDATED -> {
                onDatabaseIdentityResolved(false)
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, stagingDir)
                clear()
                RecoveryOutcome.RolledBackCleanly(entry.state)
            }

            RecoveryState.PHOTOS_BACKING_UP,
            RecoveryState.PHOTOS_BACKED_UP -> {
                onDatabaseIdentityResolved(false)
                photoManager.rollbackPhotosIdempotent(rollbackDir)
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, stagingDir)
                clear()
                RecoveryOutcome.RolledBackCleanly(entry.state)
            }

            RecoveryState.DB_COMMITTING -> {
                val actualDigest = sqliteManager.computeLiveCanonicalDigestSha256(liveDb)
                when {
                    !entry.expectedRestoreDigestSha256.isNullOrBlank() &&
                        actualDigest == entry.expectedRestoreDigestSha256 -> {
                        onDatabaseIdentityResolved(actualDigest != entry.preRestoreDigestSha256)
                        // COMMIT у SQLite вже завершився успішно — переходимо в DB_COMMITTED і завершуємо Етап 4
                        val committedEntry = entry.copy(state = RecoveryState.DB_COMMITTED)
                        writeEntry(committedEntry)
                        finishStage4FromDbCommitted(
                            entry = committedEntry,
                            fromState = RecoveryState.DB_COMMITTING,
                            stagingDir = stagingDir,
                            rollbackDir = rollbackDir,
                            photoManager = photoManager,
                            userPreferences = userPreferences,
                            onApplyStagedExtras = onApplyStagedExtras
                        )
                    }

                    !entry.preRestoreDigestSha256.isNullOrBlank() &&
                        actualDigest == entry.preRestoreDigestSha256 -> {
                        onDatabaseIdentityResolved(false)
                        // SQLite відкотив транзакцію — повертаємо фото з rollback
                        photoManager.rollbackPhotosIdempotent(rollbackDir)
                        BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, stagingDir)
                        clear()
                        RecoveryOutcome.RolledBackCleanly(RecoveryState.DB_COMMITTING)
                    }

                    else -> {
                        // Неоднозначний стан БД: суворо заборонено повертати старі фото або видаляти rollback/staging
                        val integrityOk = runCatching {
                            liveDb.query("PRAGMA integrity_check").use { c ->
                                c.moveToFirst() && c.getString(0) == "ok"
                            }
                        }.getOrDefault(false)
                        val reason = "Неоднозначний стан бази даних після збою в DB_COMMITTING (integrityOk=$integrityOk)"
                        runCatching { writeEntry(entry.copy(lastError = reason)) }
                        RecoveryOutcome.Failed(
                            state = RecoveryState.DB_COMMITTING,
                            reason = reason,
                            isDbReadable = integrityOk
                        )
                    }
                }
            }

            RecoveryState.DB_COMMITTED -> {
                onDatabaseIdentityResolved(restoredDatabaseHasDifferentIdentity())
                finishStage4FromDbCommitted(
                    entry = entry,
                    fromState = RecoveryState.DB_COMMITTED,
                    stagingDir = stagingDir,
                    rollbackDir = rollbackDir,
                    photoManager = photoManager,
                    userPreferences = userPreferences,
                    onApplyStagedExtras = onApplyStagedExtras
                )
            }

            RecoveryState.PHOTOS_APPLIED -> {
                onDatabaseIdentityResolved(restoredDatabaseHasDifferentIdentity())
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, rollbackDir)
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, stagingDir)
                clear()
                RecoveryOutcome.CompletedForwardRecovery(RecoveryState.PHOTOS_APPLIED)
            }
        }
    }

    private suspend fun finishStage4FromDbCommitted(
        entry: RecoveryJournalEntry,
        fromState: RecoveryState,
        stagingDir: File,
        rollbackDir: File,
        photoManager: PhotoSnapshotManager,
        userPreferences: UserPreferences?,
        onApplyStagedExtras: suspend (stagingDir: File) -> Unit
    ): RecoveryOutcome {
        val stagingValidationError = validateStagingBeforeStage4(stagingDir, entry.expectedPhotoChecksums.orEmpty())
        if (stagingValidationError != null) {
            runCatching { writeEntry(entry.copy(lastError = stagingValidationError)) }
            return RecoveryOutcome.Failed(
                state = fromState,
                reason = stagingValidationError,
                isDbReadable = true
            )
        }

        val stagedPhotosBytes = estimateStagedPhotosSize(stagingDir)
        val requiredBytes = stagedPhotosBytes + STAGE4_SAFETY_MARGIN_BYTES
        val availableBytes = availableBytesProvider(noBackupFilesDir)

        if (availableBytes < requiredBytes) {
            val message = buildInsufficientSpaceMessage(requiredBytes)
            runCatching { writeEntry(entry.copy(lastError = message)) }
            return RecoveryOutcome.PausedInsufficientSpace(
                requiredBytes = requiredBytes,
                availableBytes = availableBytes,
                message = message
            )
        }

        return try {
            val copiedCount = photoManager.applyRestoredPhotosFromStaging(stagingDir)
            if (userPreferences != null) {
                applyPreferencesFromStaging(stagingDir, userPreferences)
            }
            onApplyStagedExtras(stagingDir)
            writeEntry(entry.copy(state = RecoveryState.PHOTOS_APPLIED, lastError = null))
            BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, rollbackDir)
            BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, stagingDir)
            clear()
            RecoveryOutcome.CompletedForwardRecovery(fromState, restoredPhotosCount = copiedCount)
        } catch (t: Throwable) {
            if (isInsufficientSpaceError(t)) {
                val msg = buildInsufficientSpaceMessage(requiredBytes)
                runCatching { writeEntry(entry.copy(lastError = msg)) }
                RecoveryOutcome.PausedInsufficientSpace(
                    requiredBytes = requiredBytes,
                    availableBytes = availableBytesProvider(noBackupFilesDir),
                    message = msg
                )
            } else {
                val msg = t.message ?: "Помилка завершення Етапу 4"
                runCatching { writeEntry(entry.copy(lastError = msg)) }
                RecoveryOutcome.Failed(state = fromState, reason = msg, isDbReadable = true)
            }
        }
    }

    private fun validateStagingBeforeStage4(
        stagingDir: File,
        expectedPhotoChecksums: Map<String, String>
    ): String? {
        if (!stagingDir.exists() || !stagingDir.isDirectory || Files.isSymbolicLink(stagingDir.toPath())) {
            return "Каталог тимчасового відновлення (staging) відсутній або пошкоджений: ${stagingDir.name}"
        }
        val dbFile = File(stagingDir, BackupArchiveManager.ENTRY_DATABASE)
        if (!dbFile.exists() || !dbFile.isFile || dbFile.length() == 0L) {
            return "У каталозі staging відсутня або пошкоджена база даних (${BackupArchiveManager.ENTRY_DATABASE})"
        }
        val canonicalStaging = runCatching { stagingDir.canonicalFile.toPath() }.getOrNull()
            ?: return "Неможливо перевірити канонічний шлях staging"
        for ((relPath, expectedSha256) in expectedPhotoChecksums) {
            if (!BackupArchiveManager.isAllowedArchiveDataEntry(relPath)) {
                return "Неприпустимий шлях у журналі staging: $relPath"
            }
            val file = File(stagingDir, relPath)
            if (!file.exists() || !file.isFile || Files.isSymbolicLink(file.toPath())) {
                return "У каталозі staging відсутнє очікуване фото: $relPath"
            }
            val canonicalFile = runCatching { file.canonicalFile.toPath() }.getOrNull()
                ?: return "Неможливо визначити канонічний шлях фото в staging: $relPath"
            if (!canonicalFile.startsWith(canonicalStaging)) {
                return "Шлях фото виходить за межі staging: $relPath"
            }
            val actualSha256 = runCatching { BackupChecksum.sha256Hex(file) }.getOrNull()
            if (actualSha256 == null || !actualSha256.equals(expectedSha256, ignoreCase = true)) {
                return "Контрольна сума фото в staging не збігається: $relPath"
            }
        }
        return null
    }

    private fun estimateStagedPhotosSize(stagingDir: File): Long {
        if (!stagingDir.exists()) return 0L
        var total = 0L
        for (sub in listOf("plants", "chat_photos")) {
            val dir = File(stagingDir, sub)
            if (dir.exists()) {
                dir.walkTopDown().filter { it.isFile }.forEach { total += it.length() }
            }
        }
        return total
    }

    private fun moveReplacing(src: File, dst: File) {
        try {
            Files.move(
                src.toPath(),
                dst.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        const val JOURNAL_FILE_NAME = "backup_recovery_journal.json"
        const val STAGE4_SAFETY_MARGIN_BYTES = 8L * 1024L * 1024L

        private val GSON: Gson = GsonBuilder()
            .disableHtmlEscaping()
            .setPrettyPrinting()
            .create()

        fun isInsufficientSpaceError(throwable: Throwable): Boolean {
            var current: Throwable? = throwable
            while (current != null) {
                if (current is ErrnoException && current.errno == OsConstants.ENOSPC) {
                    return true
                }
                val msg = current.message.orEmpty()
                if (msg.contains("ENOSPC", ignoreCase = true) ||
                    msg.contains("No space left on device", ignoreCase = true)
                ) {
                    return true
                }
                current = current.cause
            }
            return false
        }

        fun buildInsufficientSpaceMessage(requiredBytes: Long): String {
            val requiredMb = ((requiredBytes + (1024L * 1024L - 1L)) / (1024L * 1024L)).coerceAtLeast(1L)
            return "Недостатньо вільної пам'яті на пристрої (потрібно щонайменше $requiredMb МБ)"
        }

        fun writePreferencesJson(targetFile: File, prefs: BackupPreferencesPayload) {
            val bytes = GSON.toJson(prefs).toByteArray(StandardCharsets.UTF_8)
            FileOutputStream(targetFile).use { out ->
                out.write(bytes)
                out.flush()
            }
        }

        fun applyPreferencesFromStaging(stagingDir: File, userPreferences: UserPreferences) {
            val prefsFile = File(stagingDir, BackupArchiveManager.ENTRY_PREFERENCES)
            if (!prefsFile.exists() || !prefsFile.isFile) return
            val json = prefsFile.readText(StandardCharsets.UTF_8)
            val payload = GSON.fromJson(json, BackupPreferencesPayload::class.java) ?: return
            userPreferences.isPremium = payload.isPremium
            userPreferences.notificationsEnabled = payload.notificationsEnabled
        }
    }
}
