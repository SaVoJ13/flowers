package com.flowers.app.data.backup

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Виняток, який виникає при спробі змінити користувацькі або сервісні дані,
 * коли застосунок перебуває в безпечному режимі після невдалого або призупиненого відновлення.
 */
class RecoverySafeModeException(message: String) : IllegalStateException(message)

/**
 * Єдина координація операцій із Room, фотографіями, AI-чатом, автозаповненням
 * та очищенням тимчасових файлів для запобігання станам гонки.
 *
 * Підтримує безпечну реентрантність у межах однієї корутини через [LockContextElement]
 * (аналогічно до `RoomDatabase.withTransaction`), що виключає deadlock-и при вкладених викликах.
 *
 * Також забезпечує створення і безпечне видалення виключно контрольованих приватних
 * операційних директорій усередині `noBackupFilesDir`.
 */
class BackupRestoreLock {

    private val mutex = Mutex()
    private val activeOperations = AtomicInteger(0)
    private val recoveryBlocked = AtomicBoolean(false)
    private val recoveryBlockReason = AtomicReference<String?>(null)
    private val recoveryDbReadable = AtomicBoolean(true)

    private class LockContextElement(val owner: BackupRestoreLock) :
        AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<LockContextElement>
    }

    /** Повертає `true`, якщо зараз виконується операція під цим блокуванням. */
    fun isOperationInProgress(): Boolean = activeOperations.get() > 0

    /**
     * Повертає `true`, якщо попереднє аварійне відновлення завершилося з помилкою чи нестачею місця
     * і застосунок перебуває в безпечному режимі (фонові мутації/автозаповнення/очищення заблоковані).
     */
    fun isRecoveryBlocked(): Boolean = recoveryBlocked.get()

    fun getRecoveryBlockReason(): String? = recoveryBlockReason.get()

    fun isRecoveryDbReadable(): Boolean = recoveryDbReadable.get()

    fun enterRecoveryBlockedMode(reason: String, isDbReadable: Boolean = true) {
        recoveryBlockReason.set(reason)
        recoveryDbReadable.set(isDbReadable)
        recoveryBlocked.set(true)
    }

    fun clearRecoveryBlockedMode() {
        recoveryBlocked.set(false)
        recoveryDbReadable.set(true)
        recoveryBlockReason.set(null)
    }

    /**
     * Виконує [block] під ексклюзивним блокуванням запису, попередньо перевіряючи,
     * що застосунок НЕ перебуває в безпечному режимі ([isRecoveryBlocked]).
     * Якщо безпечний режим активний — кидає [RecoverySafeModeException] до виконання будь-яких змін.
     */
    suspend fun <T> withWriteLock(block: suspend () -> T): T {
        return withOperationLock {
            if (isRecoveryBlocked()) {
                throw RecoverySafeModeException(
                    getRecoveryBlockReason()
                        ?: "Застосунок перебуває в безпечному режимі відновлення: зміна даних тимчасово заблокована."
                )
            }
            block()
        }
    }

    /**
     * Виконує [block] під ексклюзивним блокуванням резервного копіювання/відновлення.
     * Якщо поточна корутина вже утримує це блокування, повторне захоплення не блокується.
     */
    suspend fun <T> withOperationLock(block: suspend () -> T): T {
        val existing = currentCoroutineContext()[LockContextElement]
        if (existing?.owner === this) {
            return block()
        }
        return mutex.withLock {
            activeOperations.incrementAndGet()
            try {
                withContext(LockContextElement(this)) {
                    block()
                }
            } finally {
                activeOperations.decrementAndGet()
            }
        }
    }

    companion object {
        const val BACKUP_TEMP_PREFIX = "backup_tmp_"
        const val RESTORE_STAGING_PREFIX = BackupArchiveManager.STAGING_DIR_PREFIX
        const val ROLLBACK_PHOTOS_PREFIX = "rollback_photos_"
        const val BACKUP_WORK_DIR_NAME = "backup_work"

        private val OWNED_PREFIXES = listOf(
            BACKUP_TEMP_PREFIX,
            RESTORE_STAGING_PREFIX,
            ROLLBACK_PHOTOS_PREFIX
        )

        private val RESERVED_DIR_NAMES = setOf(
            "files",
            "databases",
            "shared_prefs",
            "plants",
            "chat_photos",
            "cache",
            "no_backup"
        )

        /** Глобальний координатор для синхронізації застосунку, Room, фото та бекапу. */
        val global: BackupRestoreLock = BackupRestoreLock()

        /** Генерує унікальний ідентифікатор операції для ізоляції директорій. */
        fun newOperationId(): String = UUID.randomUUID().toString()

        /**
         * Повертає приватний робочий каталог `noBackupFilesDir/backup_work/` для тимчасових ZIP-архівів PR-A.
         */
        fun resolveBackupWorkDir(noBackupFilesDir: File): File {
            validateNoBackupRoot(noBackupFilesDir)
            val workDir = File(noBackupFilesDir, BACKUP_WORK_DIR_NAME)
            ensureSafeDirectory(noBackupFilesDir, workDir)
            return workDir
        }

        /**
         * Створює унікальну тимчасову директорію експорту `noBackupFilesDir/backup_tmp_<operationId>/`.
         */
        fun createBackupTempDir(
            noBackupFilesDir: File,
            operationId: String = newOperationId()
        ): File = createUniqueOwnedDir(noBackupFilesDir, BACKUP_TEMP_PREFIX, operationId)

        /**
         * Повертає шлях для унікальної staging-директорії відновлення `noBackupFilesDir/restore_staging_<operationId>/`.
         * Директорія ще не створюється на диску, щоб `BackupArchiveManager` міг самостійно її провалідувати.
         */
        fun allocateRestoreStagingDir(
            noBackupFilesDir: File,
            operationId: String = newOperationId()
        ): File = resolveUniqueOwnedDir(noBackupFilesDir, RESTORE_STAGING_PREFIX, operationId)

        /**
         * Створює унікальну rollback-директорію `noBackupFilesDir/rollback_photos_<operationId>/`.
         */
        fun createRollbackPhotosDir(
            noBackupFilesDir: File,
            operationId: String = newOperationId()
        ): File = createUniqueOwnedDir(noBackupFilesDir, ROLLBACK_PHOTOS_PREFIX, operationId)

        /**
         * Перевіряє, що [dir] є безпечною операційною директорією, яка належить системі бекапу
         * (знаходиться строго всередині [noBackupFilesDir], має дозволений префікс і не є symlink).
         */
        fun isOwnedOperationDir(noBackupFilesDir: File, dir: File): Boolean {
            if (Files.isSymbolicLink(noBackupFilesDir.toPath()) || Files.isSymbolicLink(dir.toPath())) {
                return false
            }
            val name = dir.name
            if (RESERVED_DIR_NAMES.contains(name)) return false
            if (OWNED_PREFIXES.none { prefix -> name.startsWith(prefix) && name.length > prefix.length }) {
                return false
            }
            val canonicalRoot = runCatching { noBackupFilesDir.canonicalFile.toPath() }.getOrNull() ?: return false
            val canonicalDir = runCatching { dir.canonicalFile.toPath() }.getOrNull() ?: return false
            return canonicalDir != canonicalRoot && canonicalDir.parent == canonicalRoot
        }

        /**
         * Безпечно видаляє лише власну операційну директорію всередині [noBackupFilesDir].
         * Ніколи не видаляє сторонні каталоги, кореневий `filesDir`, `databases` чи каталоги з фотографіями.
         */
        fun deleteOwnedOperationDir(noBackupFilesDir: File, dir: File): Boolean {
            if (!isOwnedOperationDir(noBackupFilesDir, dir)) {
                return false
            }
            if (!dir.exists()) return true
            return dir.deleteRecursively()
        }

        private fun validateNoBackupRoot(noBackupFilesDir: File) {
            if (Files.isSymbolicLink(noBackupFilesDir.toPath())) {
                throw BackupArchiveException.SecurityViolation(
                    "Кореневий каталог noBackupFilesDir є символічним посиланням"
                )
            }
            if (!noBackupFilesDir.exists() && !noBackupFilesDir.mkdirs()) {
                throw BackupArchiveException.CorruptedArchive(
                    "Неможливо створити noBackupFilesDir: ${noBackupFilesDir.absolutePath}"
                )
            }
        }

        private fun resolveUniqueOwnedDir(
            noBackupFilesDir: File,
            prefix: String,
            operationId: String
        ): File {
            validateNoBackupRoot(noBackupFilesDir)
            val safeId = operationId.trim()
            if (safeId.isEmpty() || safeId.contains('/') || safeId.contains('\\') || safeId.contains("..")) {
                throw BackupArchiveException.SecurityViolation("Некоректний ідентифікатор операції: $operationId")
            }
            val dir = File(noBackupFilesDir, "$prefix$safeId")
            if (!isOwnedOperationDir(noBackupFilesDir, dir)) {
                throw BackupArchiveException.SecurityViolation(
                    "Директорія не пройшла перевірку власності: ${dir.absolutePath}"
                )
            }
            return dir
        }

        private fun createUniqueOwnedDir(
            noBackupFilesDir: File,
            prefix: String,
            operationId: String
        ): File {
            val dir = resolveUniqueOwnedDir(noBackupFilesDir, prefix, operationId)
            if (dir.exists()) {
                throw BackupArchiveException.SecurityViolation(
                    "Операційна директорія вже існує (повторне використання заборонено): ${dir.name}"
                )
            }
            ensureSafeDirectory(noBackupFilesDir, dir)
            return dir
        }

        private fun ensureSafeDirectory(noBackupFilesDir: File, dir: File) {
            if (Files.isSymbolicLink(dir.toPath())) {
                throw BackupArchiveException.SecurityViolation(
                    "Операційна директорія є символічним посиланням: ${dir.absolutePath}"
                )
            }
            val canonicalRoot = noBackupFilesDir.canonicalFile.toPath()
            val canonicalDir = dir.canonicalFile.toPath()
            if (!canonicalDir.startsWith(canonicalRoot) || canonicalDir == canonicalRoot) {
                throw BackupArchiveException.SecurityViolation(
                    "Операційна директорія виходить за межі noBackupFilesDir: ${dir.absolutePath}"
                )
            }
            if (!dir.exists() && !dir.mkdirs()) {
                throw BackupArchiveException.CorruptedArchive(
                    "Неможливо створити операційну директорію: ${dir.absolutePath}"
                )
            }
        }
    }
}
