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

    data class Failed(val state: RecoveryState, val reason: String) : RecoveryOutcome()
}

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

    fun hasPendingJournal(): Boolean = journalFile.exists() && journalFile.isFile

    fun readEntry(): RecoveryJournalEntry? {
        val file = journalFile
        if (!file.exists() || !file.isFile) return null
        if (Files.isSymbolicLink(file.toPath())) {
            throw BackupArchiveException.SecurityViolation("Файл журналу відновлення є символічним посиланням")
        }
        val json = file.readText(StandardCharsets.UTF_8)
        return GSON.fromJson(json, RecoveryJournalEntry::class.java)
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
    fun recoverIfNeeded(
        liveDb: SupportSQLiteDatabase,
        sqliteManager: SqliteSnapshotManager,
        photoManager: PhotoSnapshotManager,
        userPreferences: UserPreferences? = null
    ): RecoveryOutcome {
        val entry = readEntry() ?: return RecoveryOutcome.NothingToRecover
        val stagingDir = File(entry.stagingDirPath)
        val rollbackDir = File(entry.rollbackDirPath)

        return when (entry.state) {
            RecoveryState.STAGING_VALIDATED -> {
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, stagingDir)
                clear()
                RecoveryOutcome.RolledBackCleanly(entry.state)
            }

            RecoveryState.PHOTOS_BACKING_UP,
            RecoveryState.PHOTOS_BACKED_UP -> {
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
                        // COMMIT у SQLite вже завершився успішно — переходимо в DB_COMMITTED і завершуємо Етап 4
                        val committedEntry = entry.copy(state = RecoveryState.DB_COMMITTED)
                        writeEntry(committedEntry)
                        finishStage4FromDbCommitted(
                            entry = committedEntry,
                            fromState = RecoveryState.DB_COMMITTING,
                            stagingDir = stagingDir,
                            rollbackDir = rollbackDir,
                            photoManager = photoManager,
                            userPreferences = userPreferences
                        )
                    }

                    !entry.preRestoreDigestSha256.isNullOrBlank() &&
                        actualDigest == entry.preRestoreDigestSha256 -> {
                        // SQLite відкотив транзакцію — повертаємо фото з rollback
                        photoManager.rollbackPhotosIdempotent(rollbackDir)
                        BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, stagingDir)
                        clear()
                        RecoveryOutcome.RolledBackCleanly(RecoveryState.DB_COMMITTING)
                    }

                    else -> {
                        // Захисний сценарій: перевіряємо цілісність БД і не видаляємо потенційно цінні резервні файли
                        val integrityOk = liveDb.query("PRAGMA integrity_check").use { c ->
                            c.moveToFirst() && c.getString(0) == "ok"
                        }
                        if (integrityOk && rollbackDir.exists()) {
                            photoManager.rollbackPhotosIdempotent(rollbackDir)
                        }
                        RecoveryOutcome.Failed(
                            state = RecoveryState.DB_COMMITTING,
                            reason = "Неоднозначний стан бази даних після збою в DB_COMMITTING (integrityOk=$integrityOk)"
                        )
                    }
                }
            }

            RecoveryState.DB_COMMITTED -> {
                finishStage4FromDbCommitted(
                    entry = entry,
                    fromState = RecoveryState.DB_COMMITTED,
                    stagingDir = stagingDir,
                    rollbackDir = rollbackDir,
                    photoManager = photoManager,
                    userPreferences = userPreferences
                )
            }

            RecoveryState.PHOTOS_APPLIED -> {
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, rollbackDir)
                BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, stagingDir)
                clear()
                RecoveryOutcome.CompletedForwardRecovery(RecoveryState.PHOTOS_APPLIED)
            }
        }
    }

    private fun finishStage4FromDbCommitted(
        entry: RecoveryJournalEntry,
        fromState: RecoveryState,
        stagingDir: File,
        rollbackDir: File,
        photoManager: PhotoSnapshotManager,
        userPreferences: UserPreferences?
    ): RecoveryOutcome {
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
            val copiedCount = if (stagingDir.exists()) {
                photoManager.applyRestoredPhotosFromStaging(stagingDir)
            } else {
                0
            }
            if (userPreferences != null && stagingDir.exists()) {
                applyPreferencesFromStaging(stagingDir, userPreferences)
            }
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
                throw t
            }
        }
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
