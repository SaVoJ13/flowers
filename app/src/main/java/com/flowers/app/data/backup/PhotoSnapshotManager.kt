package com.flowers.app.data.backup

import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.image.PhotoPathResolution
import com.flowers.app.data.image.PhotoScope
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Результат підготовки фотографій до пакування в архів (Фаза A).
 */
data class StagedPhotosResult(
    val archiveFiles: Map<String, File>,
    val totalBytes: Long,
    val missingCount: Int,
    val invalidSkippedCount: Int
)

/**
 * Маркерний виняток для детермінованого тестування збоїв на межах станів RecoveryJournal.
 */
class SimulatedRecoveryCrashException(message: String) : RuntimeException(message)

/**
 * Менеджер узгодженого копіювання, ізольованого відкату та безпечного відновлення
 * фотографій рослин (`plants/`), діагностики та AI-чату (`chat_photos/`).
 *
 * Усі шляхи суворо перевіряються через [AppPhotoPathResolver] і allowlist архіву.
 */
class PhotoSnapshotManager(
    private val filesDir: File,
    private val noBackupFilesDir: File,
    private val resolver: AppPhotoPathResolver = AppPhotoPathResolver(filesDir)
) {

    /**
     * Фаза A експорту (викликається під [BackupRestoreLock]):
     * копіює всі доступні фотографії з [references] у [backupTempDir].
     */
    fun stagePhotosForBackup(
        references: List<DbPhotoReference>,
        backupTempDir: File
    ): StagedPhotosResult {
        if (Files.isSymbolicLink(filesDir.toPath()) || Files.isSymbolicLink(backupTempDir.toPath())) {
            throw BackupArchiveException.SecurityViolation(
                "Кореневий каталог фото або backup_tmp є символічним посиланням"
            )
        }

        val stagedMap = LinkedHashMap<String, File>()
        val missingKeys = LinkedHashSet<String>()
        val invalidKeys = LinkedHashSet<String>()
        var totalBytes = 0L

        for (ref in references) {
            when (val resolution = resolver.resolve(ref.rawPath, ref.scope, ref.plantId)) {
                is PhotoPathResolution.Resolved -> {
                    val relPath = resolution.relativePath
                    if (!BackupArchiveManager.isAllowedArchiveDataEntry(relPath)) {
                        invalidKeys.add("rel:$relPath")
                        continue
                    }
                    if (stagedMap.containsKey(relPath)) {
                        continue
                    }
                    val destFile = resolveSafeChild(backupTempDir, relPath)
                    destFile.parentFile?.let { parent ->
                        if (!parent.exists() && !parent.mkdirs()) {
                            throw IOException("Неможливо створити каталог для фото: ${parent.absolutePath}")
                        }
                    }
                    copyFileBuffered(resolution.file, destFile)
                    stagedMap[relPath] = destFile
                    totalBytes += destFile.length()
                }
                is PhotoPathResolution.Missing -> {
                    missingKeys.add(resolution.relativePath)
                }
                is PhotoPathResolution.Invalid -> {
                    invalidKeys.add("raw:${resolution.requestedPath.trim()}")
                }
            }
        }

        return StagedPhotosResult(
            archiveFiles = stagedMap,
            totalBytes = totalBytes,
            missingCount = missingKeys.size,
            invalidSkippedCount = invalidKeys.size
        )
    }

    /**
     * Переміщує поточні `filesDir/plants` та `filesDir/chat_photos` у [rollbackDir]
     * перед транзакційним оновленням Room.
     */
    fun moveCurrentPhotosToRollback(
        rollbackDir: File,
        simulateCrashAfterPlantsMove: Boolean = false
    ) {
        validateRollbackDir(rollbackDir)

        val plantsSrc = File(filesDir, PhotoScope.PLANT_OR_DIAGNOSIS.rootDirName)
        val plantsDst = File(rollbackDir, PhotoScope.PLANT_OR_DIAGNOSIS.rootDirName)
        moveDirectoryContentsIdempotent(plantsSrc, plantsDst)

        if (simulateCrashAfterPlantsMove) {
            throw SimulatedRecoveryCrashException("Симуляція збою після переміщення plants/ у rollback")
        }

        val chatSrc = File(filesDir, PhotoScope.CHAT.rootDirName)
        val chatDst = File(rollbackDir, PhotoScope.CHAT.rootDirName)
        moveDirectoryContentsIdempotent(chatSrc, chatDst)
    }

    /**
     * Ідемпотентно повертає фотографії з [rollbackDir] назад у `filesDir/`.
     * Безпечно працює навіть після часткового переміщення або повторного запуску.
     */
    fun rollbackPhotosIdempotent(rollbackDir: File) {
        if (!rollbackDir.exists()) return
        validateRollbackDir(rollbackDir)

        for (scope in PhotoScope.entries) {
            val rollbackSub = File(rollbackDir, scope.rootDirName)
            val liveSub = File(filesDir, scope.rootDirName)
            if (rollbackSub.exists() && rollbackSub.isDirectory) {
                moveDirectoryContentsIdempotent(rollbackSub, liveSub)
            }
        }

        BackupRestoreLock.deleteOwnedOperationDir(noBackupFilesDir, rollbackDir)
    }

    /**
     * Копіює відновлені фотографії з [stagingDir] у `filesDir/` через атомарний `.tmp` + move.
     * При перериванні або ENOSPC неповний `.tmp` видаляється, а вже скопійовані файли зберігаються.
     */
    fun applyRestoredPhotosFromStaging(
        stagingDir: File,
        failAfterCopiedFilesCount: Int? = null
    ): Int {
        if (Files.isSymbolicLink(stagingDir.toPath()) || Files.isSymbolicLink(filesDir.toPath())) {
            throw BackupArchiveException.SecurityViolation("Staging або filesDir є символічним посиланням")
        }

        val candidates = collectStagedPhotoFiles(stagingDir)
        var copiedCount = 0

        for ((relativePath, srcFile) in candidates) {
            if (failAfterCopiedFilesCount != null && copiedCount >= failAfterCopiedFilesCount) {
                throw SimulatedRecoveryCrashException(
                    "Симуляція збою/ENOSPC під час копіювання фото після $copiedCount файлів"
                )
            }

            if (!BackupArchiveManager.isAllowedArchiveDataEntry(relativePath)) {
                throw BackupArchiveException.SecurityViolation(
                    "Неприпустимий шлях фото у staging: $relativePath"
                )
            }

            val scope = if (relativePath.startsWith("${PhotoScope.PLANT_OR_DIAGNOSIS.rootDirName}/")) {
                PhotoScope.PLANT_OR_DIAGNOSIS
            } else {
                PhotoScope.CHAT
            }
            val expectedPlantId = if (scope == PhotoScope.CHAT) {
                extractChatPlantId(relativePath)
            } else {
                null
            }

            // Перевіряємо через AppPhotoPathResolver (очікуємо Resolved або Missing, але не Invalid)
            val resolution = resolver.resolve(relativePath, scope, expectedPlantId)
            if (resolution is PhotoPathResolution.Invalid) {
                throw BackupArchiveException.SecurityViolation(
                    "Шлях фото не пройшов перевірку AppPhotoPathResolver: ${resolution.reason}"
                )
            }

            val targetFile = resolveSafeChild(filesDir, relativePath)
            val parentDir = targetFile.parentFile
                ?: throw IOException("Відсутній батьківський каталог для $relativePath")
            if (!parentDir.exists() && !parentDir.mkdirs()) {
                throw IOException("Неможливо створити каталог фото: ${parentDir.absolutePath}")
            }

            val tmpFile = File(parentDir, "${targetFile.name}.restore.tmp")
            try {
                copyFileBuffered(srcFile, tmpFile, sync = true)
                moveReplacing(tmpFile, targetFile)
                copiedCount++
            } finally {
                if (tmpFile.exists()) {
                    tmpFile.delete()
                }
            }
        }

        return copiedCount
    }

    private fun collectStagedPhotoFiles(stagingDir: File): List<Pair<String, File>> {
        val result = ArrayList<Pair<String, File>>()
        for (scope in PhotoScope.entries) {
            val scopeDir = File(stagingDir, scope.rootDirName)
            if (!scopeDir.exists() || !scopeDir.isDirectory) continue
            if (Files.isSymbolicLink(scopeDir.toPath())) {
                throw BackupArchiveException.SecurityViolation(
                    "Підкаталог staging є символічним посиланням: ${scopeDir.name}"
                )
            }
            collectRecursive(stagingDir, scopeDir, result)
        }
        return result.sortedBy { it.first }
    }

    private fun collectRecursive(
        rootDir: File,
        currentDir: File,
        out: MutableList<Pair<String, File>>
    ) {
        val rootPath = rootDir.canonicalFile.toPath()
        val children = currentDir.listFiles().orEmpty()
        for (child in children) {
            if (Files.isSymbolicLink(child.toPath())) {
                throw BackupArchiveException.SecurityViolation(
                    "У staging виявлено символічне посилання: ${child.name}"
                )
            }
            if (child.isDirectory) {
                collectRecursive(rootDir, child, out)
            } else if (child.isFile) {
                val rel = rootPath.relativize(child.canonicalFile.toPath())
                    .toString()
                    .replace('\\', '/')
                out.add(rel to child)
            }
        }
    }

    private fun moveDirectoryContentsIdempotent(srcDir: File, dstDir: File) {
        if (!srcDir.exists()) return
        if (Files.isSymbolicLink(srcDir.toPath())) {
            throw BackupArchiveException.SecurityViolation(
                "Каталог фото є символічним посиланням: ${srcDir.absolutePath}"
            )
        }
        if (!srcDir.isDirectory) return
        if (!dstDir.exists() && !dstDir.mkdirs()) {
            throw IOException("Неможливо створити цільовий каталог: ${dstDir.absolutePath}")
        }
        if (Files.isSymbolicLink(dstDir.toPath())) {
            throw BackupArchiveException.SecurityViolation(
                "Цільовий каталог фото є символічним посиланням: ${dstDir.absolutePath}"
            )
        }

        val children = srcDir.listFiles().orEmpty()
        for (child in children) {
            if (Files.isSymbolicLink(child.toPath())) {
                throw BackupArchiveException.SecurityViolation(
                    "Виявлено символічне посилання всередині каталогу фото: ${child.name}"
                )
            }
            val target = File(dstDir, child.name)
            if (child.isDirectory) {
                moveDirectoryContentsIdempotent(child, target)
                child.delete()
            } else if (child.isFile) {
                moveReplacing(child, target)
            }
        }
        srcDir.delete()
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
            try {
                Files.move(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (_: IOException) {
                copyFileBuffered(src, dst, sync = true)
                src.delete()
            }
        } catch (_: IOException) {
            copyFileBuffered(src, dst, sync = true)
            src.delete()
        }
    }

    private fun validateRollbackDir(rollbackDir: File) {
        if (!BackupRestoreLock.isOwnedOperationDir(noBackupFilesDir, rollbackDir)) {
            throw BackupArchiveException.SecurityViolation(
                "Небезпечний каталог rollback поза межами noBackupFilesDir: ${rollbackDir.absolutePath}"
            )
        }
    }

    private fun resolveSafeChild(rootDir: File, relativePath: String): File {
        val candidate = File(rootDir, relativePath)
        val canonicalRoot = rootDir.canonicalFile.toPath()
        val canonicalCandidate = candidate.canonicalFile.toPath()
        if (!canonicalCandidate.startsWith(canonicalRoot) || canonicalCandidate == canonicalRoot) {
            throw BackupArchiveException.SecurityViolation(
                "Шлях виходить за межі цільового каталогу: $relativePath"
            )
        }
        if (Files.isSymbolicLink(candidate.toPath())) {
            throw BackupArchiveException.SecurityViolation(
                "Цільовий файл є символічним посиланням: $relativePath"
            )
        }
        return candidate
    }

    private fun extractChatPlantId(relativePath: String): Long? {
        val match = CHAT_PLANT_ID_REGEX.find(relativePath) ?: return null
        return match.groupValues[1].toLongOrNull()
    }

    private fun copyFileBuffered(src: File, dst: File, sync: Boolean = false) {
        val buffer = ByteArray(COPY_BUFFER_SIZE)
        FileInputStream(src).use { input ->
            FileOutputStream(dst).use { output ->
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                }
                output.flush()
                if (sync) {
                    output.fd.sync()
                }
            }
        }
    }

    companion object {
        private const val COPY_BUFFER_SIZE = 32 * 1024
        private val CHAT_PLANT_ID_REGEX = Regex("^chat_photos/plant_([1-9][0-9]*)/")
    }
}
