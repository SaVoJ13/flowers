package com.flowers.app.data.backup

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Типізовані помилки ядра резервного архівування та шифрування (PR-A).
 */
sealed class BackupArchiveException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class PasswordRequired(message: String = "Для відкриття цієї резервної копії потрібен пароль") :
        BackupArchiveException(message)

    class AuthenticationFailed(message: String, cause: Throwable? = null) :
        BackupArchiveException(message, cause)

    class CorruptedArchive(message: String, cause: Throwable? = null) :
        BackupArchiveException(message, cause)

    class InvalidManifest(message: String, cause: Throwable? = null) :
        BackupArchiveException(message, cause)

    class UnsupportedVersion(message: String) :
        BackupArchiveException(message)

    class SecurityViolation(message: String) :
        BackupArchiveException(message)

    class ZipBombDetected(message: String) :
        BackupArchiveException(message)

    class ChecksumMismatch(message: String) :
        BackupArchiveException(message)

    class CryptoFailure(message: String, cause: Throwable? = null) :
        BackupArchiveException(message, cause)
}

/**
 * Результат успішного розпакування та повної перевірки резервного архіву у staging.
 */
data class VerifiedBackupArchive(
    val manifest: BackupManifest,
    val stagingDir: File,
    val wasEncrypted: Boolean,
    val totalUnpackedBytes: Long,
    val unpackedFiles: Map<String, File>
)

/**
 * Менеджер потокового створення, розпакування та верифікації резервних архівів Flowers 2.0.
 *
 * Гарантує:
 * - потоковий буфер 32 KiB без завантаження всього архіву в RAM;
 * - повну автентифікацію Chunked AES-256-GCM перед розпакуванням (для зашифрованих копій);
 * - суворий allowlist імен записів і canonical-path перевірку проти Zip Slip / Path Traversal;
 * - підрахунок фактично розпакованих байтів і кількості записів проти Zip Bomb;
 * - перевірку SHA-256 контрольних сум усіх файлів проти `backup_manifest.json`.
 */
class BackupArchiveManager(
    private val workDir: File,
    private val maxDecryptedZipBytes: Long = MAX_TOTAL_UNPACKED_BYTES,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    /**
     * Безпечно видаляє залишкові тимчасові ZIP-файли у приватному [workDir], що залишились після аварійного завершення процесу.
     * Ніколи не видаляє файли, які належать активним операціям ([activeTempFiles]) або молодші за [minAgeMs].
     */
    fun cleanupStaleTempFiles(minAgeMs: Long = DEFAULT_STALE_TEMP_MIN_AGE_MS): Int {
        if (!workDir.exists() || !workDir.isDirectory || Files.isSymbolicLink(workDir.toPath())) {
            return 0
        }
        val now = clock()
        var deleted = 0
        val files = workDir.listFiles().orEmpty()
        for (file in files) {
            val name = file.name
            if (file.isFile &&
                !Files.isSymbolicLink(file.toPath()) &&
                name.endsWith(TEMP_SUFFIX) &&
                (name.startsWith(TEMP_PLAIN_PREFIX) || name.startsWith(TEMP_DECRYPTED_PREFIX))
            ) {
                val canonical = runCatching { file.canonicalPath }.getOrNull() ?: continue
                if (activeTempFiles.contains(canonical)) {
                    continue
                }
                val ageMs = now - file.lastModified()
                if (ageMs >= minAgeMs && runCatching { file.delete() }.getOrDefault(false)) {
                    deleted++
                }
            }
        }
        return deleted
    }

    private fun preparePrivateWorkDir(): File {
        if (Files.isSymbolicLink(workDir.toPath())) {
            throw BackupArchiveException.SecurityViolation("Робочий каталог резервного копіювання є символічним посиланням")
        }
        if (!workDir.exists() && !workDir.mkdirs()) {
            throw BackupArchiveException.CorruptedArchive("Неможливо створити приватний робочий каталог: ${workDir.absolutePath}")
        }
        return workDir
    }

    /**
     * Створює потоковий ZIP-архів (звичайний або зашифрований Chunked AES-256-GCM) у [output].
     *
     * Усі записи з [archiveFiles] проходять allowlist-перевірку.
     * Для обчислення SHA-256 контрольні суми мають відповідати фактичним файлам (перераховуються або звіряються).
     */
    fun writeBackupArchive(
        manifest: BackupManifest,
        archiveFiles: Map<String, File>,
        output: OutputStream,
        password: CharArray? = null,
        onProgress: ((processedEntries: Int, totalEntries: Int) -> Unit)? = null
    ): Result<BackupManifest> {
        var tempZipFile: File? = null
        var tempCanonicalPath: String? = null
        return try {
            cleanupStaleTempFiles()
            val useEncryption = password != null && password.isNotEmpty()
            if (manifest.isEncrypted != useEncryption) {
                return Result.failure(
                    BackupArchiveException.InvalidManifest(
                        "Прапорець isEncrypted у маніфесті (${manifest.isEncrypted}) не збігається з режимом шифрування ($useEncryption)"
                    )
                )
            }

            val checksums = LinkedHashMap<String, String>(archiveFiles.size)
            val sortedEntries = archiveFiles.entries.sortedBy { it.key }
            for ((entryName, file) in sortedEntries) {
                if (!isAllowedArchiveDataEntry(entryName)) {
                    return Result.failure(
                        BackupArchiveException.SecurityViolation("Неприпустиме ім'я запису архіву: $entryName")
                    )
                }
                if (!file.exists() || !file.isFile || !file.canRead()) {
                    return Result.failure(
                        BackupArchiveException.CorruptedArchive("Файл для архівування недоступний: $entryName")
                    )
                }
                checksums[entryName] = BackupChecksum.sha256Hex(file)
            }

            val finalManifest = manifest.copy(checksumsSha256 = checksums)
            finalManifest.validate().getOrElse { return Result.failure(it) }

            val totalEntries = sortedEntries.size + 1
            if (!useEncryption) {
                writeZipEntries(
                    manifest = finalManifest,
                    sortedEntries = sortedEntries,
                    targetOutput = output,
                    totalEntries = totalEntries,
                    onProgress = onProgress
                )
            } else {
                val safeWorkDir = preparePrivateWorkDir()
                tempZipFile = File(safeWorkDir, "$TEMP_PLAIN_PREFIX${UUID.randomUUID()}$TEMP_SUFFIX")
                tempCanonicalPath = tempZipFile.canonicalPath.also { activeTempFiles.add(it) }
                tempZipFile.outputStream().buffered(BUFFER_SIZE).use { zipOut ->
                    writeZipEntries(
                        manifest = finalManifest,
                        sortedEntries = sortedEntries,
                        targetOutput = zipOut,
                        totalEntries = totalEntries,
                        onProgress = onProgress
                    )
                }
                tempZipFile.inputStream().buffered(BUFFER_SIZE).use { zipIn ->
                    BackupCrypto.encryptStream(
                        input = zipIn,
                        output = output,
                        password = password!!
                    )
                }
            }
            Result.success(finalManifest)
        } catch (e: BackupArchiveException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(BackupArchiveException.CorruptedArchive("Помилка створення архіву: ${e.message}", e))
        } finally {
            runCatching { tempZipFile?.delete() }
            tempCanonicalPath?.let { activeTempFiles.remove(it) }
        }
    }

    /**
     * Перевіряє, що [stagingDir] є безпечним ізольованим staging-каталогом (`restore_staging_*`),
     * не є симлінком, не збігається з робочими каталогами та не містить невідомих файлів.
     */
    private fun validateAndPrepareStagingDir(stagingDir: File): Boolean {
        if (Files.isSymbolicLink(stagingDir.toPath())) {
            throw BackupArchiveException.SecurityViolation(
                "Staging-каталог є символічним посиланням: ${stagingDir.name}"
            )
        }
        val parentDir = stagingDir.parentFile
        if (parentDir != null && Files.isSymbolicLink(parentDir.toPath())) {
            throw BackupArchiveException.SecurityViolation(
                "Батьківський каталог staging є символічним посиланням"
            )
        }

        val dirName = stagingDir.name
        if (!dirName.startsWith(STAGING_DIR_PREFIX) ||
            dirName.length <= STAGING_DIR_PREFIX.length ||
            RESERVED_DIR_NAMES.contains(dirName)
        ) {
            throw BackupArchiveException.SecurityViolation(
                "Неприпустимий каталог для staging (очікується $STAGING_DIR_PREFIX*): $dirName"
            )
        }

        val workCanonical = runCatching { workDir.canonicalFile.toPath() }.getOrNull()
        val stagingCanonical = runCatching { stagingDir.canonicalFile.toPath() }.getOrNull()
            ?: throw BackupArchiveException.SecurityViolation("Неможливо визначити канонічний шлях staging")
        if (workCanonical != null &&
            (stagingCanonical == workCanonical || workCanonical.startsWith(stagingCanonical))
        ) {
            throw BackupArchiveException.SecurityViolation(
                "Staging-каталог не може збігатися з workDir або містити його"
            )
        }

        if (stagingDir.exists()) {
            if (!stagingDir.isDirectory) {
                throw BackupArchiveException.SecurityViolation("Staging-шлях не є каталогом: $dirName")
            }
            val existing = stagingDir.listFiles()
            if (existing == null || existing.isNotEmpty()) {
                throw BackupArchiveException.SecurityViolation(
                    "Staging-каталог вже існує та містить сторонні дані; операцію відхилено без видалення"
                )
            }
            return false
        }

        if (!stagingDir.mkdirs()) {
            throw BackupArchiveException.CorruptedArchive(
                "Неможливо створити staging-каталог: ${stagingDir.absolutePath}"
            )
        }
        return true
    }

    /**
     * Читає, автентифікує, розпаковує в ізольований [stagingDir] і перевіряє цілісність архіву.
     * Ніколи не видаляє невідомі каталоги; при помилці очищує лише власний валідований staging.
     */
    fun extractAndVerifyArchive(
        input: InputStream,
        stagingDir: File,
        password: CharArray? = null,
        maxSupportedDbVersion: Int = BackupManifest.SUPPORTED_MAX_DB_VERSION,
        onProgress: ((processedEntries: Int) -> Unit)? = null
    ): Result<VerifiedBackupArchive> {
        var tempDecryptedZip: File? = null
        var tempDecryptedCanonical: String? = null
        var ownStagingValidated = false
        return try {
            cleanupStaleTempFiles()
            validateAndPrepareStagingDir(stagingDir)
            ownStagingValidated = true

            val result = extractAndVerifyInternal(
                input = input,
                stagingDir = stagingDir,
                password = password,
                maxSupportedDbVersion = maxSupportedDbVersion,
                onProgress = onProgress,
                onCreateDecryptedTemp = { file ->
                    tempDecryptedZip = file
                    tempDecryptedCanonical = file.canonicalPath.also { activeTempFiles.add(it) }
                }
            )
            if (result.isFailure && ownStagingValidated) {
                stagingDir.deleteRecursively()
            }
            result
        } catch (e: BackupArchiveException) {
            if (ownStagingValidated) {
                stagingDir.deleteRecursively()
            }
            Result.failure(e)
        } catch (e: Exception) {
            if (ownStagingValidated) {
                stagingDir.deleteRecursively()
            }
            Result.failure(BackupArchiveException.CorruptedArchive("Помилка розпакування архіву: ${e.message}", e))
        } finally {
            runCatching { tempDecryptedZip?.delete() }
            tempDecryptedCanonical?.let { activeTempFiles.remove(it) }
        }
    }

    private fun extractAndVerifyInternal(
        input: InputStream,
        stagingDir: File,
        password: CharArray?,
        maxSupportedDbVersion: Int,
        onProgress: ((processedEntries: Int) -> Unit)?,
        onCreateDecryptedTemp: (File) -> Unit
    ): Result<VerifiedBackupArchive> {
        val pushback = PushbackInputStream(BufferedInputStream(input, BUFFER_SIZE), BackupCrypto.MAGIC_BYTES.size)
        val prefix = ByteArray(BackupCrypto.MAGIC_BYTES.size)
        val prefixRead = readUpTo(pushback, prefix)
        if (prefixRead < 4) {
            return Result.failure(
                BackupArchiveException.CorruptedArchive("Файл надто малий і не є резервною копією Flowers")
            )
        }
        pushback.unread(prefix, 0, prefixRead)

        val isEncrypted = BackupCrypto.isEncryptedMagic(prefix.copyOf(prefixRead))
        val zipInputStream: InputStream = if (isEncrypted) {
            if (password == null || password.isEmpty()) {
                return Result.failure(BackupArchiveException.PasswordRequired())
            }
            val safeWorkDir = preparePrivateWorkDir()
            val tempDecryptedZip = File(safeWorkDir, "$TEMP_DECRYPTED_PREFIX${UUID.randomUUID()}$TEMP_SUFFIX")
            onCreateDecryptedTemp(tempDecryptedZip)
            tempDecryptedZip.outputStream().buffered(BUFFER_SIZE).use { decOut ->
                BackupCrypto.decryptStream(
                    input = pushback,
                    output = decOut,
                    password = password,
                    maxPlaintextBytes = maxDecryptedZipBytes
                )
            }
            tempDecryptedZip.inputStream().buffered(BUFFER_SIZE)
        } else {
            if (!isZipMagic(prefix)) {
                return Result.failure(
                    BackupArchiveException.CorruptedArchive("Файл не є валідним архівом Flowers (.flowers / .zip)")
                )
            }
            pushback
        }

        return zipInputStream.use { zStream ->
            unpackAndVerifyZip(
                zipSource = zStream,
                stagingDir = stagingDir,
                wasEncrypted = isEncrypted,
                maxSupportedDbVersion = maxSupportedDbVersion,
                onProgress = onProgress
            )
        }
    }

    private fun writeZipEntries(
        manifest: BackupManifest,
        sortedEntries: List<Map.Entry<String, File>>,
        targetOutput: OutputStream,
        totalEntries: Int,
        onProgress: ((Int, Int) -> Unit)?
    ) {
        val zos = ZipOutputStream(BufferedOutputStream(targetOutput, BUFFER_SIZE))
        val buffer = ByteArray(BUFFER_SIZE)
        var processed = 0

        val manifestBytes = manifest.toJson().toByteArray(StandardCharsets.UTF_8)
        zos.putNextEntry(ZipEntry(BackupManifest.MANIFEST_ENTRY_NAME))
        zos.write(manifestBytes)
        zos.closeEntry()
        processed++
        onProgress?.invoke(processed, totalEntries)

        for ((entryName, file) in sortedEntries) {
            zos.putNextEntry(ZipEntry(entryName))
            file.inputStream().buffered(BUFFER_SIZE).use { fileIn ->
                while (true) {
                    val read = fileIn.read(buffer)
                    if (read == -1) break
                    if (read > 0) {
                        zos.write(buffer, 0, read)
                    }
                }
            }
            zos.closeEntry()
            processed++
            onProgress?.invoke(processed, totalEntries)
        }
        zos.finish()
        zos.flush()
    }

    private fun unpackAndVerifyZip(
        zipSource: InputStream,
        stagingDir: File,
        wasEncrypted: Boolean,
        maxSupportedDbVersion: Int,
        onProgress: ((Int) -> Unit)?
    ): Result<VerifiedBackupArchive> {
        val canonicalStaging = stagingDir.canonicalFile.toPath()
        if (Files.isSymbolicLink(stagingDir.toPath())) {
            return Result.failure(BackupArchiveException.SecurityViolation("Staging каталог є символічним посиланням"))
        }

        val seenEntries = HashSet<String>()
        val unpackedFiles = LinkedHashMap<String, File>()
        var manifestJson: String? = null
        var entryCount = 0
        var totalUnpackedBytes = 0L
        val buffer = ByteArray(BUFFER_SIZE)

        ZipInputStream(zipSource).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ENTRIES) {
                    return Result.failure(
                        BackupArchiveException.ZipBombDetected("Перевищено ліміт кількості файлів в архіві ($MAX_ENTRIES)")
                    )
                }

                val entryName = entry.name
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }

                if (!isAllowedArchiveEntry(entryName)) {
                    return Result.failure(
                        BackupArchiveException.SecurityViolation("Неприпустимий або небезпечний запис в архіві: $entryName")
                    )
                }
                if (!seenEntries.add(entryName)) {
                    return Result.failure(
                        BackupArchiveException.CorruptedArchive("Дубльований запис в архіві: $entryName")
                    )
                }

                val maxEntryBytes = maxAllowedBytesForEntry(entryName)
                var entryBytes = 0L

                if (entryName == BackupManifest.MANIFEST_ENTRY_NAME) {
                    val manifestOut = ByteArrayOutputStream()
                    while (true) {
                        val read = zis.read(buffer)
                        if (read == -1) break
                        entryBytes += read
                        totalUnpackedBytes += read
                        checkSizeLimits(entryName, entryBytes, maxEntryBytes, totalUnpackedBytes)?.let {
                            return Result.failure(it)
                        }
                        manifestOut.write(buffer, 0, read)
                    }
                    manifestJson = String(manifestOut.toByteArray(), StandardCharsets.UTF_8)
                } else {
                    val outFile = File(stagingDir, entryName)
                    val parent = outFile.parentFile
                    if (parent != null && !parent.exists() && !parent.mkdirs()) {
                        return Result.failure(
                            BackupArchiveException.CorruptedArchive("Неможливо створити каталог у staging: ${parent.name}")
                        )
                    }
                    val canonicalOut = outFile.canonicalFile.toPath()
                    if (!canonicalOut.startsWith(canonicalStaging) || canonicalOut == canonicalStaging) {
                        return Result.failure(
                            BackupArchiveException.SecurityViolation("Виявлено спробу Zip Slip для: $entryName")
                        )
                    }
                    if (Files.isSymbolicLink(outFile.toPath()) ||
                        (parent != null && Files.isSymbolicLink(parent.toPath()))
                    ) {
                        return Result.failure(
                            BackupArchiveException.SecurityViolation("Виявлено символічне посилання в staging: $entryName")
                        )
                    }

                    outFile.outputStream().buffered(BUFFER_SIZE).use { fos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read == -1) break
                            entryBytes += read
                            totalUnpackedBytes += read
                            checkSizeLimits(entryName, entryBytes, maxEntryBytes, totalUnpackedBytes)?.let {
                                return Result.failure(it)
                            }
                            fos.write(buffer, 0, read)
                        }
                    }
                    unpackedFiles[entryName] = outFile
                }

                zis.closeEntry()
                onProgress?.invoke(entryCount)
            }
        }

        val rawManifest = manifestJson
            ?: return Result.failure(
                BackupArchiveException.InvalidManifest("У резервній копії відсутній ${BackupManifest.MANIFEST_ENTRY_NAME}")
            )

        val manifest = BackupManifest.fromJson(rawManifest).getOrElse { return Result.failure(it) }
        manifest.validate(maxSupportedDbVersion).getOrElse { return Result.failure(it) }

        if (manifest.isEncrypted != wasEncrypted) {
            return Result.failure(
                BackupArchiveException.CorruptedArchive(
                    "Невідповідність статусу шифрування в маніфесті (${manifest.isEncrypted} vs $wasEncrypted)"
                )
            )
        }

        if (unpackedFiles.keys != manifest.checksumsSha256.keys) {
            return Result.failure(
                BackupArchiveException.ChecksumMismatch(
                    "Перелік файлів в архіві не збігається з маніфестом (очікувалось ${manifest.checksumsSha256.size}, знайдено ${unpackedFiles.size})"
                )
            )
        }

        for ((entryName, expectedHash) in manifest.checksumsSha256) {
            val file = unpackedFiles[entryName]
                ?: return Result.failure(BackupArchiveException.ChecksumMismatch("Відсутній файл із маніфесту: $entryName"))
            if (!BackupChecksum.verifySha256(file, expectedHash)) {
                return Result.failure(
                    BackupArchiveException.ChecksumMismatch("Контрольна сума SHA-256 не збігається для $entryName")
                )
            }
        }

        return Result.success(
            VerifiedBackupArchive(
                manifest = manifest,
                stagingDir = stagingDir,
                wasEncrypted = wasEncrypted,
                totalUnpackedBytes = totalUnpackedBytes,
                unpackedFiles = unpackedFiles
            )
        )
    }

    private fun checkSizeLimits(
        entryName: String,
        entryBytes: Long,
        maxEntryBytes: Long,
        totalBytes: Long
    ): BackupArchiveException? {
        if (entryBytes > maxEntryBytes) {
            return BackupArchiveException.ZipBombDetected(
                "Файл $entryName перевищує дозволений ліміт ($maxEntryBytes байтів)"
            )
        }
        if (totalBytes > MAX_TOTAL_UNPACKED_BYTES) {
            return BackupArchiveException.ZipBombDetected(
                "Сумарний розмір архіву перевищує ліміт ($MAX_TOTAL_UNPACKED_BYTES байтів)"
            )
        }
        return null
    }

    private fun maxAllowedBytesForEntry(entryName: String): Long = when (entryName) {
        BackupManifest.MANIFEST_ENTRY_NAME -> MAX_MANIFEST_BYTES
        ENTRY_DATABASE -> MAX_DB_BYTES
        ENTRY_PREFERENCES -> MAX_PREFS_BYTES
        ENTRY_RECOVERY_PLANS -> MAX_RECOVERY_PLANS_BYTES
        ENTRY_DOSSIER -> MAX_DOSSIER_BYTES
        else -> MAX_PHOTO_BYTES
    }

    private fun isZipMagic(prefix: ByteArray): Boolean {
        return prefix.size >= 4 &&
            prefix[0] == 0x50.toByte() &&
            prefix[1] == 0x4B.toByte() &&
            (prefix[2] == 0x03.toByte() || prefix[2] == 0x05.toByte()) &&
            (prefix[3] == 0x04.toByte() || prefix[3] == 0x06.toByte())
    }

    private fun readUpTo(input: InputStream, target: ByteArray): Int {
        var offset = 0
        while (offset < target.size) {
            val read = input.read(target, offset, target.size - offset)
            if (read == -1) break
            offset += read
        }
        return offset
    }

    companion object {
        const val BUFFER_SIZE = 32 * 1024
        const val ENTRY_DATABASE = "flowers_database.db"
        const val ENTRY_PREFERENCES = "flowers_user_preferences.json"
        const val ENTRY_RECOVERY_PLANS = "lia_recovery_plans.json"
        const val ENTRY_DOSSIER = "lia_dossier.json"
        const val TEMP_PLAIN_PREFIX = "backup_plain_"
        const val TEMP_DECRYPTED_PREFIX = "restore_dec_"
        const val TEMP_SUFFIX = ".zip.tmp"
        const val STAGING_DIR_PREFIX = "restore_staging_"
        const val DEFAULT_STALE_TEMP_MIN_AGE_MS = 60L * 60L * 1000L

        private val RESERVED_DIR_NAMES = setOf(
            "files", "databases", "shared_prefs", "plants", "chat_photos", "cache", "no_backup"
        )
        private val activeTempFiles = ConcurrentHashMap.newKeySet<String>()

        const val MAX_ENTRIES = 5_000
        const val MAX_MANIFEST_BYTES = 1L * 1024L * 1024L
        const val MAX_DB_BYTES = 50L * 1024L * 1024L
        const val MAX_PREFS_BYTES = 1L * 1024L * 1024L
        const val MAX_RECOVERY_PLANS_BYTES = 1L * 1024L * 1024L
        const val MAX_DOSSIER_BYTES = 16L * 1024L * 1024L
        const val MAX_PHOTO_BYTES = 20L * 1024L * 1024L
        const val MAX_TOTAL_UNPACKED_BYTES = 500L * 1024L * 1024L

        private val PLANT_FILE_REGEX = Regex("^plants/[^/\\\\]+$")
        private val CHAT_FILE_REGEX = Regex("^chat_photos/plant_[1-9][0-9]*/[^/\\\\]+$")

        fun isAllowedArchiveEntry(entryName: String): Boolean {
            return entryName == BackupManifest.MANIFEST_ENTRY_NAME || isAllowedArchiveDataEntry(entryName)
        }

        fun isAllowedArchiveDataEntry(entryName: String): Boolean {
            if (entryName.isBlank() ||
                entryName.contains('\u0000') ||
                entryName.contains('\\') ||
                entryName.startsWith("/")
            ) {
                return false
            }
            val segments = entryName.split('/')
            if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
                return false
            }
            return entryName == ENTRY_DATABASE ||
                entryName == ENTRY_PREFERENCES ||
                entryName == ENTRY_RECOVERY_PLANS ||
                entryName == ENTRY_DOSSIER ||
                PLANT_FILE_REGEX.matches(entryName) ||
                CHAT_FILE_REGEX.matches(entryName)
        }
    }
}
