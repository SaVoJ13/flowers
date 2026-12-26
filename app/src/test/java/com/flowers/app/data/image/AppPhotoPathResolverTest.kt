package com.flowers.app.data.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class AppPhotoPathResolverTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var filesDir: File
    private lateinit var plantsDir: File
    private lateinit var chatPlant1Dir: File
    private lateinit var resolver: AppPhotoPathResolver

    @Before
    fun setUp() {
        filesDir = tempFolder.newFolder("files")
        plantsDir = File(filesDir, "plants").apply { mkdirs() }
        chatPlant1Dir = File(filesDir, "chat_photos/plant_1").apply { mkdirs() }
        resolver = AppPhotoPathResolver(filesDir)
    }

    @Test
    fun resolve_legacyAbsolutePathInCurrentFilesDir_resolvesSuccessfully() {
        val plantPhoto = File(plantsDir, "species_123.jpg").apply { writeText("jpeg-bytes") }
        val chatPhoto = File(chatPlant1Dir, "chat_456.jpg").apply { writeText("chat-jpeg") }

        val plantRes = resolver.resolve(plantPhoto.absolutePath, PhotoScope.PLANT_OR_DIAGNOSIS)
        assertTrue(plantRes is PhotoPathResolution.Resolved)
        assertEquals("plants/species_123.jpg", (plantRes as PhotoPathResolution.Resolved).relativePath)
        assertEquals(plantPhoto.canonicalPath, plantRes.canonicalPath)

        val chatRes = resolver.resolve(chatPhoto.absolutePath, PhotoScope.CHAT, expectedPlantId = 1L)
        assertTrue(chatRes is PhotoPathResolution.Resolved)
        assertEquals("chat_photos/plant_1/chat_456.jpg", (chatRes as PhotoPathResolution.Resolved).relativePath)
        assertEquals(chatPhoto.canonicalPath, chatRes.canonicalPath)
    }

    @Test
    fun resolve_newRelativePath_resolvesSuccessfully() {
        val plantPhoto = File(plantsDir, "diagnosis_789.jpg").apply { writeText("diag-bytes") }
        val chatPhoto = File(chatPlant1Dir, "chat_999.jpg").apply { writeText("chat-bytes") }

        val plantRes = resolver.resolve("plants/diagnosis_789.jpg", PhotoScope.PLANT_OR_DIAGNOSIS)
        assertTrue(plantRes is PhotoPathResolution.Resolved)
        assertEquals(plantPhoto.canonicalPath, (plantRes as PhotoPathResolution.Resolved).canonicalPath)

        val chatRes = resolver.resolve("chat_photos/plant_1/chat_999.jpg", PhotoScope.CHAT, expectedPlantId = 1L)
        assertTrue(chatRes is PhotoPathResolution.Resolved)
        assertEquals(chatPhoto.canonicalPath, (chatRes as PhotoPathResolution.Resolved).canonicalPath)
    }

    @Test
    fun resolve_crossProfileOrRestoredAbsolutePath_reanchorsToCurrentFilesDir() {
        val plantPhoto = File(plantsDir, "species_restored.jpg").apply { writeText("restored-plant") }
        val chatPhoto = File(chatPlant1Dir, "chat_restored.jpg").apply { writeText("restored-chat") }

        val otherUserPlantPath = "/data/user/10/com.savoj.flowers/files/plants/species_restored.jpg"
        val legacyDataChatPath = "/data/data/com.savoj.flowers/files/chat_photos/plant_1/chat_restored.jpg"

        val plantRes = resolver.resolve(otherUserPlantPath, PhotoScope.PLANT_OR_DIAGNOSIS)
        assertTrue(plantRes is PhotoPathResolution.Resolved)
        assertEquals(plantPhoto.canonicalPath, (plantRes as PhotoPathResolution.Resolved).canonicalPath)
        assertEquals("plants/species_restored.jpg", plantRes.relativePath)

        val chatRes = resolver.resolve(legacyDataChatPath, PhotoScope.CHAT, expectedPlantId = 1L)
        assertTrue(chatRes is PhotoPathResolution.Resolved)
        assertEquals(chatPhoto.canonicalPath, (chatRes as PhotoPathResolution.Resolved).canonicalPath)
        assertEquals("chat_photos/plant_1/chat_restored.jpg", chatRes.relativePath)
    }

    @Test
    fun resolve_missingFileAfterBackupRestore_returnsMissingWithoutCrash() {
        val missingPlant = resolver.resolve(
            "/data/user/0/com.savoj.flowers/files/plants/missing_photo.jpg",
            PhotoScope.PLANT_OR_DIAGNOSIS
        )
        assertTrue(missingPlant is PhotoPathResolution.Missing)
        assertEquals("plants/missing_photo.jpg", (missingPlant as PhotoPathResolution.Missing).relativePath)

        val missingChat = resolver.resolve(
            "chat_photos/plant_1/missing_chat.jpg",
            PhotoScope.CHAT,
            expectedPlantId = 1L
        )
        assertTrue(missingChat is PhotoPathResolution.Missing)
        assertEquals("chat_photos/plant_1/missing_chat.jpg", (missingChat as PhotoPathResolution.Missing).relativePath)
    }

    @Test
    fun resolve_unsafePaths_areStrictlyBlocked() {
        File(plantsDir, "secret_plant.jpg").writeText("secret")

        val traversal = resolver.resolve(
            "${filesDir.absolutePath}/chat_photos/plant_1/../../plants/secret_plant.jpg",
            PhotoScope.CHAT,
            expectedPlantId = 1L
        )
        assertTrue(traversal is PhotoPathResolution.Invalid)

        val relativeTraversal = resolver.resolve(
            "plants/../chat_photos/plant_1/secret.jpg",
            PhotoScope.PLANT_OR_DIAGNOSIS
        )
        assertTrue(relativeTraversal is PhotoPathResolution.Invalid)

        val nullByte = resolver.resolve("plants/ok.jpg\u0000.png", PhotoScope.PLANT_OR_DIAGNOSIS)
        assertTrue(nullByte is PhotoPathResolution.Invalid)

        val externalPath = resolver.resolve("/etc/passwd", PhotoScope.PLANT_OR_DIAGNOSIS)
        assertTrue(externalPath is PhotoPathResolution.Invalid)

        val wrongScope = resolver.resolve("plants/secret_plant.jpg", PhotoScope.CHAT, expectedPlantId = 1L)
        assertTrue(wrongScope is PhotoPathResolution.Invalid)

        val crossPlant = resolver.resolve(
            "chat_photos/plant_2/chat_1.jpg",
            PhotoScope.CHAT,
            expectedPlantId = 1L
        )
        assertTrue(crossPlant is PhotoPathResolution.Invalid)

        val rootDir = resolver.resolve(filesDir.absolutePath, PhotoScope.CHAT, expectedPlantId = 1L)
        assertTrue(rootDir is PhotoPathResolution.Invalid)
    }

    @Test
    fun resolve_symlinkAttack_isBlocked() {
        val target = File(plantsDir, "monstera.jpg").apply { writeText("plant-bytes") }
        val symlink = File(chatPlant1Dir, "symlink.jpg")
        val created = runCatching {
            Files.createSymbolicLink(symlink.toPath(), target.toPath())
            true
        }.getOrDefault(false)

        if (created) {
            val res = resolver.resolve(symlink.absolutePath, PhotoScope.CHAT, expectedPlantId = 1L)
            assertTrue(res is PhotoPathResolution.Invalid)
            Files.deleteIfExists(symlink.toPath())
        }
    }

    @Test
    fun toRelativePath_convertsValidPathsAndRejectsUnsafePaths() {
        assertEquals(
            "plants/species_1.jpg",
            resolver.toRelativePath("/data/user/10/com.savoj.flowers/files/plants/species_1.jpg", PhotoScope.PLANT_OR_DIAGNOSIS)
        )
        assertEquals(
            "chat_photos/plant_5/chat_2.jpg",
            resolver.toRelativePath("chat_photos/plant_5/chat_2.jpg", PhotoScope.CHAT, expectedPlantId = 5L)
        )
        assertNull(resolver.toRelativePath("../secret.jpg", PhotoScope.PLANT_OR_DIAGNOSIS))
    }

    @Test
    fun chatPhotoManager_acceptsRelativeAndCrossProfilePaths() {
        val chatPhoto = File(chatPlant1Dir, "chat_cross.jpg").apply { writeText("valid-jpeg-bytes") }
        val manager = ChatPhotoManager(filesDir = filesDir)

        val relAvail = manager.checkPhotoAvailability("chat_photos/plant_1/chat_cross.jpg", expectedPlantId = 1L)
        assertTrue(relAvail is ChatPhotoAvailability.Available)
        assertEquals(chatPhoto.canonicalPath, (relAvail as ChatPhotoAvailability.Available).canonicalPath)

        val crossAvail = manager.checkPhotoAvailability(
            "/data/user/12/com.savoj.flowers/files/chat_photos/plant_1/chat_cross.jpg",
            expectedPlantId = 1L
        )
        assertTrue(crossAvail is ChatPhotoAvailability.Available)
        assertEquals(chatPhoto.canonicalPath, (crossAvail as ChatPhotoAvailability.Available).canonicalPath)
    }

    @Test
    fun chatPhotoManager_cleanupOrphanFiles_preservesRestoredCrossProfileAndRelativePhotos() {
        val now = 2_000_000_000_000L
        val oldModified = now - ChatPhotoManager.ORPHAN_MIN_AGE_MS - 60_000L

        val crossProfileFile = File(chatPlant1Dir, "chat_cross_old.jpg").apply {
            writeText("cross-profile-bytes")
            setLastModified(oldModified)
        }
        val relativeFile = File(chatPlant1Dir, "chat_rel_old.jpg").apply {
            writeText("relative-bytes")
            setLastModified(oldModified)
        }
        val trueOrphanFile = File(chatPlant1Dir, "chat_true_orphan.jpg").apply {
            writeText("orphan-bytes")
            setLastModified(oldModified)
        }

        val manager = ChatPhotoManager(
            filesDir = filesDir,
            clock = { now }
        )
        val storedPaths = setOf(
            "/data/user/10/com.savoj.flowers/files/chat_photos/plant_1/chat_cross_old.jpg",
            "chat_photos/plant_1/chat_rel_old.jpg"
        )

        val report = kotlinx.coroutines.runBlocking {
            manager.cleanupOrphanFiles(fetchStoredPaths = { storedPaths })
        }

        assertEquals(1, report.deletedFilesCount)
        assertTrue("Cross-profile restored photo must NOT be deleted as orphan", crossProfileFile.exists())
        assertTrue("Relative-path photo must NOT be deleted as orphan", relativeFile.exists())
        assertTrue("True orphan older than 24h must be deleted", !trueOrphanFile.exists())
    }

    @Test
    fun backupRulesXml_enforcesCloudLimitAndDeviceTransferPhotos() {
        val extractionRules = File("src/main/res/xml/data_extraction_rules.xml").let {
            if (it.exists()) it else File("app/src/main/res/xml/data_extraction_rules.xml")
        }
        val backupRules = File("src/main/res/xml/backup_rules.xml").let {
            if (it.exists()) it else File("app/src/main/res/xml/backup_rules.xml")
        }
        assertTrue("data_extraction_rules.xml must exist", extractionRules.exists())
        assertTrue("backup_rules.xml must exist", backupRules.exists())

        val extractionText = extractionRules.readText()
        val cloudSection = extractionText.substringAfter("<cloud-backup>").substringBefore("</cloud-backup>")
        val transferSection = extractionText.substringAfter("<device-transfer>").substringBefore("</device-transfer>")

        assertTrue(cloudSection.contains("flowers_database.db"))
        assertTrue(cloudSection.contains("flowers_user_preferences.xml"))
        assertTrue("Cloud backup must exclude plants/ due to 25MB quota", !cloudSection.contains("plants/"))
        assertTrue("Cloud backup must exclude chat_photos/ due to 25MB quota", !cloudSection.contains("chat_photos/"))

        assertTrue(transferSection.contains("flowers_database.db"))
        assertTrue(transferSection.contains("flowers_user_preferences.xml"))
        assertTrue(transferSection.contains("path=\"plants/\""))
        assertTrue(transferSection.contains("path=\"chat_photos/\""))

        val legacyText = backupRules.readText()
        listOf("lia_dossier.json", "lia_recovery_plans.json").forEach { file ->
            assertTrue(transferSection.contains("domain=\"file\" path=\"$file\""))
            assertTrue("$file must stay out of cloud backup", !cloudSection.contains(file) && !legacyText.contains(file))
        }
        assertTrue(legacyText.contains("flowers_database.db"))
        assertTrue(legacyText.contains("flowers_user_preferences.xml"))
        assertTrue(!legacyText.contains("plants/"))
        assertTrue(!legacyText.contains("chat_photos/"))
    }
}
