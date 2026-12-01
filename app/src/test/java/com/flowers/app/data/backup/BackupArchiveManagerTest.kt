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
import java.nio.charset.StandardCharsets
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
        stagingDir = tempFolder.newFolder("staging")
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
            formatVersion = 2,
            appVersionName = "2.0.0",
            dbVersion = 6,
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
        val manifestV3 = BackupManifest(
            formatVersion = 1,
            appVersionName = "1.0.0",
            dbVersion = 3,
            createdAtEpochMs = 1_796_150_000_000L,
            isEncrypted = false
        )
        val archiveOut = ByteArrayOutputStream()
        val writeRes = manager.writeBackupArchive(manifestV3, mapOf("flowers_database.db" to dbFile), archiveOut)
        assertTrue(writeRes.isSuccess)

        val extractRes = manager.extractAndVerifyArchive(ByteArrayInputStream(archiveOut.toByteArray()), stagingDir)
        assertTrue(extractRes.isSuccess)
        assertEquals(3, extractRes.getOrThrow().manifest.dbVersion)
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
