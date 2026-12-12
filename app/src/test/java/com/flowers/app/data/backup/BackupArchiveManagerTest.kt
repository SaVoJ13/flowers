package com.flowers.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupArchiveManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var workDir: File
    private lateinit var sourceDir: File
    private lateinit var stagingDir: File
    private lateinit var manager: BackupArchiveManager

    @Before
    fun setUp() {
        workDir = tempFolder.newFolder("work")
        sourceDir = tempFolder.newFolder("source")
        stagingDir = File(tempFolder.root, "${BackupArchiveManager.STAGING_DIR_PREFIX}test")
        manager = BackupArchiveManager(workDir)
    }

    private fun createSampleArchiveFiles(): Pair<BackupManifest, Map<String, File>> {
        val dbFile = File(sourceDir, "flowers_database.db").apply { writeText("sqlite-dummy-db-v5") }
        val prefsFile = File(sourceDir, "flowers_user_preferences.json").apply { writeText("{\"notificationsEnabled\":true}") }
        val plantPhoto = File(sourceDir, "species_1.jpg").apply { writeText("plant-jpeg-bytes") }
        val chatPhoto = File(sourceDir, "chat_2.jpg").apply { writeText("chat-jpeg-bytes") }

        val files = mapOf(
            "flowers_database.db" to dbFile,
            "flowers_user_preferences.json" to prefsFile,
            "plants/species_1.jpg" to plantPhoto,
            "chat_photos/plant_1/chat_2.jpg" to chatPhoto
        )
        val manifest = BackupManifest(
            formatVersion = 1,
            appVersionName = "1.0.0",
            dbVersion = 5,
            createdAtEpochMs = 1_796_150_000_000L,
            isEncrypted = false,
            counts = BackupCounts(plants = 1, chatAttachments = 1, photoFiles = 2)
        )
        return manifest to files
    }

    @Test
    fun plainZipRoundTrip_verifiesManifestAndAllChecksums() {
        val (manifest, files) = createSampleArchiveFiles()
        val archiveOut = ByteArrayOutputStream()

        val writeResult = manager.writeBackupArchive(manifest, files, archiveOut)
        assertTrue(writeResult.isSuccess)

        val extractResult = manager.extractAndVerifyArchive(
            input = ByteArrayInputStream(archiveOut.toByteArray()),
            stagingDir = stagingDir
        )
        assertTrue(extractResult.isSuccess)
        val verified = extractResult.getOrThrow()
        assertFalse(verified.wasEncrypted)
        assertEquals(4, verified.unpackedFiles.size)
        assertEquals("sqlite-dummy-db-v5", verified.unpackedFiles["flowers_database.db"]?.readText())
        assertEquals("chat-jpeg-bytes", verified.unpackedFiles["chat_photos/plant_1/chat_2.jpg"]?.readText())
    }

    @Test
    fun encryptedArchiveRoundTrip_andWrongPasswordCleansStaging() {
        val (manifest, files) = createSampleArchiveFiles()
        val password = "Strong-Backup-Password-99".toCharArray()
        val archiveOut = ByteArrayOutputStream()

        val writeResult = manager.writeBackupArchive(
            manifest = manifest.copy(isEncrypted = true),
            archiveFiles = files,
            output = archiveOut,
            password = password
        )
        assertTrue(writeResult.isSuccess)
        val archiveBytes = archiveOut.toByteArray()

        // Missing password -> PasswordRequired
        val noPass = manager.extractAndVerifyArchive(ByteArrayInputStream(archiveBytes), stagingDir)
        assertTrue(noPass.exceptionOrNull() is BackupArchiveException.PasswordRequired)
        assertFalse(stagingDir.exists())

        // Wrong password -> AuthenticationFailed
        val wrongPass = manager.extractAndVerifyArchive(
            ByteArrayInputStream(archiveBytes),
            stagingDir,
            password = "Wrong".toCharArray()
        )
        assertTrue(wrongPass.exceptionOrNull() is BackupArchiveException.AuthenticationFailed)
        assertFalse(stagingDir.exists())

        // Correct password -> Success
        val ok = manager.extractAndVerifyArchive(
            ByteArrayInputStream(archiveBytes),
            stagingDir,
            password = password
        )
        assertTrue(ok.isSuccess)
        val verified = ok.getOrThrow()
        assertTrue(verified.wasEncrypted)
        assertEquals("plant-jpeg-bytes", verified.unpackedFiles["plants/species_1.jpg"]?.readText())
    }

    @Test
    fun zipSlipAttack_isBlockedAndNothingWrittenOutsideStaging() {
        val outsideTarget = File(tempFolder.root, "evil_outside.txt")
        val evilZip = ByteArrayOutputStream()
        ZipOutputStream(evilZip).use { zos ->
            zos.putNextEntry(ZipEntry("../../evil_outside.txt"))
            zos.write("pwned".toByteArray())
            zos.closeEntry()
        }

        val res = manager.extractAndVerifyArchive(ByteArrayInputStream(evilZip.toByteArray()), stagingDir)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is BackupArchiveException.SecurityViolation)
        assertFalse("Zip Slip must never write outside staging", outsideTarget.exists())
        assertFalse(stagingDir.exists())
    }

    @Test
    fun checksumMismatch_rejectsCorruptedArchiveAndCleansStaging() {
        val (manifest, files) = createSampleArchiveFiles()
        val writtenManifest = manager.writeBackupArchive(manifest, files, ByteArrayOutputStream()).getOrThrow()

        // Build ZIP where file content doesn't match manifest SHA-256
        val tamperedZip = ByteArrayOutputStream()
        ZipOutputStream(tamperedZip).use { zos ->
            zos.putNextEntry(ZipEntry(BackupManifest.MANIFEST_ENTRY_NAME))
            zos.write(writtenManifest.toJson().toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()

            for ((name, file) in files) {
                zos.putNextEntry(ZipEntry(name))
                if (name == "plants/species_1.jpg") {
                    zos.write("CORRUPTED_BYTES".toByteArray())
                } else {
                    zos.write(file.readBytes())
                }
                zos.closeEntry()
            }
        }

        val res = manager.extractAndVerifyArchive(ByteArrayInputStream(tamperedZip.toByteArray()), stagingDir)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is BackupArchiveException.ChecksumMismatch)
        assertFalse(stagingDir.exists())
    }

    @Test
    fun unsupportedFutureVersion_isRejectedBeforeRestore() {
        val futureManifest = BackupManifest(
            formatVersion = BackupManifest.CURRENT_FORMAT_VERSION,
            appVersionName = "2.0.0",
            dbVersion = BackupManifest.SUPPORTED_MAX_DB_VERSION + 1,
            createdAtEpochMs = 1_796_150_000_000L,
            isEncrypted = false
        )
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zos ->
            zos.putNextEntry(ZipEntry(BackupManifest.MANIFEST_ENTRY_NAME))
            zos.write(futureManifest.toJson().toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }

        val res = manager.extractAndVerifyArchive(ByteArrayInputStream(zipOut.toByteArray()), stagingDir)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is BackupArchiveException.UnsupportedVersion)
    }

    @Test
    fun olderDbVersionWithinFormatV1_isAcceptedForBackwardCompatibility() {
        val dbFile = File(sourceDir, "flowers_database.db").apply { writeText("sqlite-v3") }
        val prefsFile = File(sourceDir, "flowers_user_preferences.json").apply { writeText("{\"notificationsEnabled\":true}") }
        val manifestV3 = BackupManifest(
            formatVersion = 1,
            appVersionName = "1.0.0",
            dbVersion = 3,
            createdAtEpochMs = 1_796_150_000_000L,
            isEncrypted = false
        )
        val archiveOut = ByteArrayOutputStream()
        val writeRes = manager.writeBackupArchive(
            manifestV3,
            mapOf(
                "flowers_database.db" to dbFile,
                "flowers_user_preferences.json" to prefsFile
            ),
            archiveOut
        )
        assertTrue(writeRes.isSuccess)

        val extractRes = manager.extractAndVerifyArchive(ByteArrayInputStream(archiveOut.toByteArray()), stagingDir)
        assertTrue(extractRes.isSuccess)
        assertEquals(3, extractRes.getOrThrow().manifest.dbVersion)
    }

    @Test
    fun encryptedArchiveExceedingDecryptedLimit_abortsDuringDecryptionAndCleansUp() {
        val (manifest, files) = createSampleArchiveFiles()
        val password = "Limit-Password-123".toCharArray()
        val archiveOut = ByteArrayOutputStream()
        val writeRes = manager.writeBackupArchive(
            manifest = manifest.copy(isEncrypted = true),
            archiveFiles = files,
            output = archiveOut,
            password = password
        )
        assertTrue(writeRes.isSuccess)

        val tightManager = BackupArchiveManager(workDir, maxDecryptedZipBytes = 100L)
        val extractRes = tightManager.extractAndVerifyArchive(
            input = ByteArrayInputStream(archiveOut.toByteArray()),
            stagingDir = stagingDir,
            password = password
        )
        assertTrue(extractRes.exceptionOrNull() is BackupArchiveException.ZipBombDetected)
        assertFalse(stagingDir.exists())
        assertEquals(0, workDir.listFiles().orEmpty().size)
    }

    @Test
    fun incompleteArchiveMissingDatabaseOrPreferences_isRejected() {
        val prefsFile = File(sourceDir, "flowers_user_preferences.json").apply { writeText("{}") }
        val manifestNoDb = BackupManifest(
            formatVersion = 1,
            appVersionName = "1.0.0",
            dbVersion = 5,
            createdAtEpochMs = 1_796_150_000_000L,
            isEncrypted = false
        )
        val noDbRes = manager.writeBackupArchive(
            manifestNoDb,
            mapOf("flowers_user_preferences.json" to prefsFile),
            ByteArrayOutputStream()
        )
        assertTrue(noDbRes.exceptionOrNull() is BackupArchiveException.InvalidManifest)

        val dbFile = File(sourceDir, "flowers_database.db").apply { writeText("db") }
        val noPrefsRes = manager.writeBackupArchive(
            manifestNoDb,
            mapOf("flowers_database.db" to dbFile),
            ByteArrayOutputStream()
        )
        assertTrue(noPrefsRes.exceptionOrNull() is BackupArchiveException.InvalidManifest)
    }

    @Test
    fun largeManifestWithUkrainianCharsAcross32KiBBoundary_decodesLosslessly() {
        val dbFile = File(sourceDir, "flowers_database.db").apply { writeText("db-v5") }
        val prefsFile = File(sourceDir, "flowers_user_preferences.json").apply { writeText("{}") }
        val files = LinkedHashMap<String, File>().apply {
            put("flowers_database.db", dbFile)
            put("flowers_user_preferences.json", prefsFile)
        }
        // ~400 entries push backup_manifest.json > 40 KiB, crossing the 32 KiB buffer boundary
        val sharedPhoto = File(sourceDir, "shared.jpg").apply { writeText("jpg") }
        for (i in 1..450) {
            files["plants/plant_$i.jpg"] = sharedPhoto
        }
        val ukAppVersion = "1.0.0-Орхідея-Фікус-Монстера-Їжачок-Ґрунт"
        val manifest = BackupManifest(
            formatVersion = 1,
            appVersionName = ukAppVersion,
            dbVersion = 5,
            createdAtEpochMs = 1_796_150_000_000L,
            isEncrypted = false,
            counts = BackupCounts(photoFiles = 450)
        )

        val archiveOut = ByteArrayOutputStream()
        val writeRes = manager.writeBackupArchive(manifest, files, archiveOut)
        assertTrue(writeRes.isSuccess)
        assertTrue(writeRes.getOrThrow().toJson().toByteArray(StandardCharsets.UTF_8).size > 32 * 1024)

        val extractRes = manager.extractAndVerifyArchive(ByteArrayInputStream(archiveOut.toByteArray()), stagingDir)
        assertTrue(extractRes.isSuccess)
        assertEquals(ukAppVersion, extractRes.getOrThrow().manifest.appVersionName)
    }

    @Test
    fun staleTempFilesInWorkDir_areCleanedUpAutomaticallyWithoutTouchingOtherFiles() {
        val twoHoursAgo = System.currentTimeMillis() - 2L * 60L * 60L * 1000L
        val stalePlain = File(workDir, "${BackupArchiveManager.TEMP_PLAIN_PREFIX}crash1${BackupArchiveManager.TEMP_SUFFIX}")
            .apply {
                writeText("stale-plain")
                setLastModified(twoHoursAgo)
            }
        val staleDec = File(workDir, "${BackupArchiveManager.TEMP_DECRYPTED_PREFIX}crash2${BackupArchiveManager.TEMP_SUFFIX}")
            .apply {
                writeText("stale-dec")
                setLastModified(twoHoursAgo)
            }
        val unrelatedFile = File(workDir, "keep_me.txt").apply { writeText("keep") }

        val (manifest, files) = createSampleArchiveFiles()
        val res = manager.writeBackupArchive(manifest, files, ByteArrayOutputStream())
        assertTrue(res.isSuccess)

        assertFalse(stalePlain.exists())
        assertFalse(staleDec.exists())
        assertTrue(unrelatedFile.exists())
    }

    @Test
    fun stagingDirProtection_rejectsDisallowedAndNonEmptyDirsWithoutDeletingFiles() {
        val plantsDir = tempFolder.newFolder("plants")
        val preciousPhoto = File(plantsDir, "precious_plant.jpg").apply { writeText("keep-me") }

        val (manifest, files) = createSampleArchiveFiles()
        val archiveOut = ByteArrayOutputStream()
        assertTrue(manager.writeBackupArchive(manifest, files, archiveOut).isSuccess)

        // 1. Disallowed directory name (e.g. plants/ or filesDir)
        val resDisallowed = manager.extractAndVerifyArchive(
            ByteArrayInputStream(archiveOut.toByteArray()),
            plantsDir
        )
        assertTrue(resDisallowed.exceptionOrNull() is BackupArchiveException.SecurityViolation)
        assertTrue("Existing plant photo must NEVER be deleted", preciousPhoto.exists())

        // 2. Non-empty restore_staging_* directory with unknown content
        val nonEmptyStaging = File(tempFolder.root, "${BackupArchiveManager.STAGING_DIR_PREFIX}existing").apply {
            mkdirs()
        }
        val unknownFile = File(nonEmptyStaging, "unknown_user_data.txt").apply { writeText("important") }
        val resNonEmpty = manager.extractAndVerifyArchive(
            ByteArrayInputStream(archiveOut.toByteArray()),
            nonEmptyStaging
        )
        assertTrue(resNonEmpty.exceptionOrNull() is BackupArchiveException.SecurityViolation)
        assertTrue("Unknown file inside existing staging must NEVER be deleted", unknownFile.exists())

        // 3. Wrong password on valid staging cleans ONLY own staging, leaving sibling files intact
        val encOut = ByteArrayOutputStream()
        assertTrue(
            manager.writeBackupArchive(
                manifest.copy(isEncrypted = true),
                files,
                encOut,
                password = "Correct".toCharArray()
            ).isSuccess
        )
        val ownStaging = File(tempFolder.root, "${BackupArchiveManager.STAGING_DIR_PREFIX}wrong_pw")
        val wrongPwRes = manager.extractAndVerifyArchive(
            ByteArrayInputStream(encOut.toByteArray()),
            ownStaging,
            password = "Wrong".toCharArray()
        )
        assertTrue(wrongPwRes.exceptionOrNull() is BackupArchiveException.AuthenticationFailed)
        assertFalse(ownStaging.exists())
        assertTrue(preciousPhoto.exists())

        // 4. Symlink stagingDir is rejected without deleting target
        val symlinkTarget = tempFolder.newFolder("symlink_target_dir")
        val targetFile = File(symlinkTarget, "do_not_delete.txt").apply { writeText("safe") }
        val symlinkStaging = File(tempFolder.root, "${BackupArchiveManager.STAGING_DIR_PREFIX}sym")
        val created = runCatching {
            Files.createSymbolicLink(symlinkStaging.toPath(), symlinkTarget.toPath())
            true
        }.getOrDefault(false)
        if (created) {
            val symRes = manager.extractAndVerifyArchive(
                ByteArrayInputStream(archiveOut.toByteArray()),
                symlinkStaging
            )
            assertTrue(symRes.exceptionOrNull() is BackupArchiveException.SecurityViolation)
            assertTrue(targetFile.exists())
            Files.deleteIfExists(symlinkStaging.toPath())
        }
    }

    @Test
    fun parallelOperations_cleanupDoesNotDeleteActiveTempZipFile() {
        val (manifest, files) = createSampleArchiveFiles()
        val staleLeftover = File(workDir, "${BackupArchiveManager.TEMP_PLAIN_PREFIX}old_crash${BackupArchiveManager.TEMP_SUFFIX}")
            .apply { writeText("old-crash") }

        val enteredEncryptOutput = CountDownLatch(1)
        val allowFinish = CountDownLatch(1)
        val blockingOutput = object : OutputStream() {
            private val delegate = ByteArrayOutputStream()
            private var signaled = false
            override fun write(b: Int) {
                signalOnce()
                delegate.write(b)
            }
            override fun write(b: ByteArray, off: Int, len: Int) {
                signalOnce()
                delegate.write(b, off, len)
            }
            private fun signalOnce() {
                if (!signaled) {
                    signaled = true
                    enteredEncryptOutput.countDown()
                    assertTrue(allowFinish.await(5, TimeUnit.SECONDS))
                }
            }
            fun bytes(): ByteArray = delegate.toByteArray()
        }

        val executor = Executors.newSingleThreadExecutor()
        val futureA = executor.submit<Result<BackupManifest>> {
            manager.writeBackupArchive(
                manifest = manifest.copy(isEncrypted = true),
                archiveFiles = files,
                output = blockingOutput,
                password = "Parallel-Password-1".toCharArray()
            )
        }

        assertTrue("Operation A must reach active temp-file phase", enteredEncryptOutput.await(5, TimeUnit.SECONDS))

        // While Operation A holds an active temp file, Operation B runs cleanupStaleTempFiles(0L) & another export
        val deletedByB = manager.cleanupStaleTempFiles(minAgeMs = 0L)
        assertEquals("Only the genuine stale leftover must be deleted, NOT active file", 1, deletedByB)
        assertFalse(staleLeftover.exists())

        val activeTempStillPresent = workDir.listFiles().orEmpty().any {
            it.name.startsWith(BackupArchiveManager.TEMP_PLAIN_PREFIX) && it.name.endsWith(BackupArchiveManager.TEMP_SUFFIX)
        }
        assertTrue("Active temp file of Operation A must remain intact", activeTempStillPresent)

        // Concurrent Operation B export succeeds too
        val resB = manager.writeBackupArchive(
            manifest = manifest.copy(isEncrypted = true),
            archiveFiles = files,
            output = ByteArrayOutputStream(),
            password = "Parallel-Password-2".toCharArray()
        )
        assertTrue(resB.isSuccess)

        allowFinish.countDown()
        val resA = futureA.get(5, TimeUnit.SECONDS)
        executor.shutdown()
        assertTrue("Operation A must complete without losing its temp file", resA.isSuccess)
        assertTrue(blockingOutput.bytes().isNotEmpty())
    }

    @Test
    fun corruptedAndIncompleteManifestJson_returnsInvalidManifestWithoutCrashing() {
        assertTrue(BackupManifest.fromJson("{bad-json").exceptionOrNull() is BackupArchiveException.InvalidManifest)
        assertTrue(BackupManifest.fromJson("").exceptionOrNull() is BackupArchiveException.InvalidManifest)
        assertTrue(BackupManifest.fromJson("null").exceptionOrNull() is BackupArchiveException.InvalidManifest)

        val incomplete = BackupManifest.fromJson("""{"formatVersion":1,"dbVersion":5,"createdAtEpochMs":100}""").getOrThrow()
        assertTrue(incomplete.validate().exceptionOrNull() is BackupArchiveException.InvalidManifest)
    }

    @Test
    fun zipBombOversizedPrefs_isRejectedByActualByteCounter() {
        val bombZip = ByteArrayOutputStream()
        ZipOutputStream(bombZip).use { zos ->
            zos.putNextEntry(ZipEntry(BackupArchiveManager.ENTRY_PREFERENCES))
            val block = ByteArray(64 * 1024) { 'A'.code.toByte() }
            // Write > 1 MiB (MAX_PREFS_BYTES = 1 MiB)
            repeat(18) {
                zos.write(block)
            }
            zos.closeEntry()
        }

        val res = manager.extractAndVerifyArchive(ByteArrayInputStream(bombZip.toByteArray()), stagingDir)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is BackupArchiveException.ZipBombDetected)
        assertFalse(stagingDir.exists())
    }
}
