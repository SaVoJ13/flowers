package com.flowers.app.data.backup

import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.CarePodEntity
import com.flowers.app.data.local.entity.CatalogPlantEntity
import com.flowers.app.data.local.entity.ChatAttachmentEntity
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.preferences.UserPreferences
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@RunWith(AndroidJUnit4::class)
class RoomBackupRestoreInstrumentedTest {

    private lateinit var context: Context
    private lateinit var testRoot: File
    private lateinit var filesDir: File
    private lateinit var noBackupDir: File
    private lateinit var dbFile: File
    private lateinit var db: FlowersDatabase
    private lateinit var prefsName: String
    private lateinit var userPrefs: UserPreferences
    private lateinit var lock: BackupRestoreLock

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val id = UUID.randomUUID().toString()
        testRoot = File(context.cacheDir, "backup_instr_test_$id").apply { mkdirs() }
        filesDir = File(testRoot, "files").apply { mkdirs() }
        noBackupDir = File(testRoot, "no_backup").apply { mkdirs() }
        dbFile = File(testRoot, "flowers_database.db")
        prefsName = "test_backup_prefs_$id"
        userPrefs = UserPreferences.createForTesting(
            context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        )
        lock = BackupRestoreLock()
        db = Room.databaseBuilder(context, FlowersDatabase::class.java, dbFile.absolutePath).build()
    }

    @After
    fun tearDown() {
        runCatching { db.close() }
        context.deleteSharedPreferences(prefsName)
        testRoot.deleteRecursively()
    }

    private fun createCoordinator(
        apiLevel: Int = Build.VERSION.SDK_INT,
        availableBytesProvider: (File) -> Long = { Long.MAX_VALUE }
    ): BackupRestoreCoordinator {
        return BackupRestoreCoordinator(
            filesDir = filesDir,
            noBackupFilesDir = noBackupDir,
            liveDbProvider = { db.openHelper.writableDatabase },
            liveDbFileProvider = { dbFile },
            userPreferences = userPrefs,
            appVersionName = "2.0.0-test",
            lock = lock,
            sqliteManager = SqliteSnapshotManager(apiLevel = apiLevel),
            recoveryJournal = RecoveryJournal(
                noBackupFilesDir = noBackupDir,
                availableBytesProvider = availableBytesProvider
            ),
            availableBytesProvider = availableBytesProvider
        )
    }

    private suspend fun seedRichCollection(
        plantId: Long = 11L,
        plantName: String = "Монстера Альба",
        photoBytes: ByteArray = byteArrayOf(1, 2, 3, 4, 5, 6),
        chatPhotoBytes: ByteArray = byteArrayOf(11, 22, 33, 44, 55)
    ) {
        val plantsDir = File(filesDir, "plants").apply { mkdirs() }
        val plantPhotoFile = File(plantsDir, "plant_${plantId}.jpg").apply { writeBytes(photoBytes) }
        val diagPhotoFile = File(plantsDir, "diag_${plantId}.jpg").apply { writeBytes(photoBytes.reversedArray()) }

        val chatDir = File(filesDir, "chat_photos/plant_$plantId").apply { mkdirs() }
        val chatPhotoFile = File(chatDir, "chat_1.jpg").apply { writeBytes(chatPhotoBytes) }

        db.catalogDao().insertAll(
            listOf(
                CatalogPlantEntity(
                    id = "monstera_deliciosa",
                    nameUk = "Монстера",
                    nameLatin = "Monstera deliciosa",
                    popularName = "Монстера",
                    difficulty = "EASY",
                    light = "INDIRECT",
                    defaultCheckIntervalDays = 7,
                    soilType = "Пухкий",
                    toxicToPets = true,
                    isAiGenerated = false
                ),
                CatalogPlantEntity(
                    id = "ai_custom_species",
                    nameUk = "ШІ Філодендрон",
                    nameLatin = "Philodendron sp.",
                    popularName = "Філодендрон",
                    difficulty = "MEDIUM",
                    light = "INDIRECT",
                    defaultCheckIntervalDays = 5,
                    soilType = "Для ароїдних",
                    toxicToPets = false,
                    isAiGenerated = true
                )
            )
        )

        db.carePodDao().insertAll(
            listOf(
                CarePodEntity(
                    id = "pod_m1",
                    plantSpeciesId = "monstera_deliciosa",
                    category = "moisture_check",
                    titleUk = "Перевірка ґрунту",
                    contentUk = "На 3-4 см",
                    icon = "water"
                )
            )
        )

        // Вставка з явним id і абсолютним шляхом для перевірки нормалізації
        db.plantDao().insertPlant(
            PlantEntity(
                id = plantId,
                customName = plantName,
                speciesId = "ai_custom_species",
                roomLocation = "Спальня",
                lightLevel = "INDIRECT",
                checkIntervalDays = 6,
                lastWateredDate = 1_700_000_000_000L,
                nextCheckDate = 1_700_500_000_000L,
                photoUri = plantPhotoFile.absolutePath,
                isArchived = false,
                createdAt = 1_699_000_000_000L,
                speciesName = "Філодендрон",
                botanicalName = "Philodendron",
                description = "ШІ-опис",
                wateringAdvice = "Помірно",
                soilType = "Для ароїдних",
                toxicityInfo = null,
                aiConfidence = "HIGH",
                isAiGenerated = true
            )
        )

        db.careEventDao().insertEvent(
            CareEventEntity(
                id = 201L,
                plantId = plantId,
                eventType = "HEALTH_CHECK",
                timestamp = 1_700_100_000_000L,
                notes = "Діагностика",
                photoUri = diagPhotoFile.absolutePath
            )
        )

        db.chatMessageDao().insertMessage(
            ChatMessageEntity(
                id = 301L,
                plantId = plantId,
                role = MessageRole.USER,
                content = "Перевір листок",
                status = MessageStatus.SENT,
                timestamp = 1_700_200_000_000L
            )
        )

        db.chatAttachmentDao().insertAttachment(
            ChatAttachmentEntity(
                id = 401L,
                messageId = 301L,
                filePath = chatPhotoFile.absolutePath,
                mimeType = "image/jpeg",
                fileSizeBytes = chatPhotoBytes.size.toLong(),
                width = 640,
                height = 480,
                createdAt = 1_700_200_000_000L
            )
        )
    }

    private suspend fun clearAllLiveData() {
        val writable = db.openHelper.writableDatabase
        writable.execSQL("DELETE FROM chat_attachments")
        writable.execSQL("DELETE FROM chat_messages")
        writable.execSQL("DELETE FROM care_events")
        writable.execSQL("DELETE FROM plants")
        writable.execSQL("DELETE FROM care_pods")
        writable.execSQL("DELETE FROM catalog_plants")
        File(filesDir, "plants").deleteRecursively()
        File(filesDir, "chat_photos").deleteRecursively()
    }

    @Test
    fun encryptedExportAndRestore_onCleanAndPopulatedDb_preservesAllSixTablesIdsPhotosAndPrefs() = runBlocking {
        val plantBytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7)
        val chatBytes = byteArrayOf(9, 8, 7, 6, 5)
        seedRichCollection(plantId = 11L, plantName = "Монстера Альба", photoBytes = plantBytes, chatPhotoBytes = chatBytes)
        userPrefs.isPremium = false
        userPrefs.notificationsEnabled = false

        val coordinator = createCoordinator()
        val out = ByteArrayOutputStream()
        val password = "StrongPassword!2026".toCharArray()
        val exportResult = coordinator.exportBackup(out, password = password).getOrThrow()

        assertTrue(exportResult.manifest.isEncrypted)
        assertEquals(2, exportResult.manifest.counts.catalogPlants)
        assertEquals(1, exportResult.manifest.counts.carePods)
        assertEquals(1, exportResult.manifest.counts.plants)
        assertEquals(1, exportResult.manifest.counts.careEvents)
        assertEquals(1, exportResult.manifest.counts.chatMessages)
        assertEquals(1, exportResult.manifest.counts.chatAttachments)
        assertEquals(3, exportResult.stagedPhotosCount)

        val archiveBytes = out.toByteArray()

        // 1) Відновлення на ЧИСТІЙ базі
        clearAllLiveData()
        userPrefs.isPremium = true
        userPrefs.notificationsEnabled = true

        val cleanRestore = coordinator.restoreBackup(
            inputStream = ByteArrayInputStream(archiveBytes),
            archiveSizeBytes = archiveBytes.size.toLong(),
            password = "StrongPassword!2026".toCharArray()
        ).getOrThrow() as BackupRestoreResult.Success

        assertEquals(2, cleanRestore.restoredCounts.catalogPlants)
        assertEquals(1, cleanRestore.restoredCounts.plants)
        assertEquals(3, cleanRestore.restoredPhotosCount)

        val restoredPlant = db.plantDao().getPlantById(11L)!!
        assertEquals("Монстера Альба", restoredPlant.customName)
        assertTrue(restoredPlant.isAiGenerated)
        assertEquals("plants/plant_11.jpg", restoredPlant.photoUri)
        assertArrayEquals(plantBytes, File(filesDir, "plants/plant_11.jpg").readBytes())
        assertArrayEquals(chatBytes, File(filesDir, "chat_photos/plant_11/chat_1.jpg").readBytes())
        assertFalse(userPrefs.isPremium)
        assertFalse(userPrefs.notificationsEnabled)

        // Перевірка sqlite_sequence: нова рослина отримує id > 11
        val nextId = db.plantDao().insertPlant(PlantEntity(customName = "Нова після відновлення"))
        assertTrue(nextId > 11L)

        // 2) Відновлення на ЗАПОВНЕНІЙ базі (інша рослина id=99)
        clearAllLiveData()
        seedRichCollection(plantId = 99L, plantName = "Старий Кактус")

        coordinator.restoreBackup(
            inputStream = ByteArrayInputStream(archiveBytes),
            archiveSizeBytes = archiveBytes.size.toLong(),
            password = "StrongPassword!2026".toCharArray()
        ).getOrThrow()

        assertNull(db.plantDao().getPlantById(99L))
        assertFalse(File(filesDir, "plants/plant_99.jpg").exists())
        assertNotNull(db.plantDao().getPlantById(11L))
        assertEquals(1, db.chatAttachmentDao().getAttachmentsForMessage(301L).size)
        assertEquals("chat_photos/plant_11/chat_1.jpg", db.chatAttachmentDao().getAttachmentsForMessage(301L).first().filePath)
        assertFalse(RecoveryJournal(noBackupDir).hasPendingJournal())
    }

    @Test
    fun restoreWithWrongPasswordOrCorruptedArchive_neverModifiesExistingCollection() = runBlocking {
        seedRichCollection(plantId = 5L, plantName = "Захищена Орхідея")
        val coordinator = createCoordinator()
        val out = ByteArrayOutputStream()
        coordinator.exportBackup(out, password = "CorrectPass".toCharArray()).getOrThrow()
        val validBytes = out.toByteArray()

        // Змінюємо живі дані після експорту
        clearAllLiveData()
        seedRichCollection(plantId = 77L, plantName = "Поточна Колекція")

        val wrongPwResult = coordinator.restoreBackup(
            inputStream = ByteArrayInputStream(validBytes),
            password = "WrongPassword".toCharArray()
        )
        assertTrue(wrongPwResult.isFailure)

        val corrupted = validBytes.copyOf().apply { this[size - 10] = (this[size - 10].toInt() xor 0xFF).toByte() }
        val corruptResult = coordinator.restoreBackup(
            inputStream = ByteArrayInputStream(corrupted),
            password = "CorrectPass".toCharArray()
        )
        assertTrue(corruptResult.isFailure)

        // Існуюча колекція повністю збережена
        assertNotNull(db.plantDao().getPlantById(77L))
        assertEquals("Поточна Колекція", db.plantDao().getPlantById(77L)?.customName)
        assertTrue(File(filesDir, "plants/plant_77.jpg").exists())
        assertFalse(RecoveryJournal(noBackupDir).hasPendingJournal())
    }

    @Test
    fun recoveryJournal_handlesCrashAtEveryBoundaryDeterministically() = runBlocking {
        // Підготуємо архів нової колекції (id=22)
        seedRichCollection(plantId = 22L, plantName = "Нова Алоказія", photoBytes = byteArrayOf(7, 7, 7))
        val coordinator = createCoordinator()
        val out = ByteArrayOutputStream()
        coordinator.exportBackup(out).getOrThrow()
        val newArchiveBytes = out.toByteArray()

        // Допоміжна функція скидає живу колекцію до "старої" (id=1)
        suspend fun resetToOldCollection() {
            clearAllLiveData()
            RecoveryJournal(noBackupDir).clear()
            seedRichCollection(plantId = 1L, plantName = "Стара Папороть", photoBytes = byteArrayOf(1, 1, 1))
        }

        // Межа 1: Crash після STAGING_VALIDATED -> чистий відкат, стара колекція ціла
        resetToOldCollection()
        val r1 = coordinator.restoreBackup(
            ByteArrayInputStream(newArchiveBytes),
            faultInjector = object : BackupFaultInjector {
                override fun onAfterStagingValidated() = throw SimulatedRecoveryCrashException("crash-1")
            }
        )
        assertTrue(r1.isFailure)
        assertTrue(coordinator.recoverPendingOperationIfNeeded() is RecoveryOutcome.RolledBackCleanly)
        assertEquals("Стара Папороть", db.plantDao().getPlantById(1L)?.customName)
        assertTrue(File(filesDir, "plants/plant_1.jpg").exists())
        assertFalse(RecoveryJournal(noBackupDir).hasPendingJournal())

        // Межа 2: Crash усередині PHOTOS_BACKING_UP (після переміщення plants/)
        resetToOldCollection()
        val r2 = coordinator.restoreBackup(
            ByteArrayInputStream(newArchiveBytes),
            faultInjector = object : BackupFaultInjector {
                override fun shouldCrashAfterPlantsRollbackMove(): Boolean = true
            }
        )
        assertTrue(r2.isFailure)
        assertTrue(coordinator.recoverPendingOperationIfNeeded() is RecoveryOutcome.RolledBackCleanly)
        assertEquals("Стара Папороть", db.plantDao().getPlantById(1L)?.customName)
        assertTrue(File(filesDir, "plants/plant_1.jpg").exists())
        assertTrue(File(filesDir, "chat_photos/plant_1/chat_1.jpg").exists())

        // Межа 3: Crash у PHOTOS_BACKED_UP
        resetToOldCollection()
        val r3 = coordinator.restoreBackup(
            ByteArrayInputStream(newArchiveBytes),
            faultInjector = object : BackupFaultInjector {
                override fun onAfterPhotosBackedUp() = throw SimulatedRecoveryCrashException("crash-3")
            }
        )
        assertTrue(r3.isFailure)
        assertTrue(coordinator.recoverPendingOperationIfNeeded() is RecoveryOutcome.RolledBackCleanly)
        assertTrue(File(filesDir, "plants/plant_1.jpg").exists())
        assertTrue(File(filesDir, "chat_photos/plant_1/chat_1.jpg").exists())

        // Межа 4: Crash у DB_COMMITTING ДО SQLite COMMIT -> відкат
        resetToOldCollection()
        val r4 = coordinator.restoreBackup(
            ByteArrayInputStream(newArchiveBytes),
            faultInjector = object : BackupFaultInjector {
                override fun onBeforeDbCommit() = throw SimulatedRecoveryCrashException("crash-4")
            }
        )
        assertTrue(r4.isFailure)
        assertTrue(coordinator.recoverPendingOperationIfNeeded() is RecoveryOutcome.RolledBackCleanly)
        assertNotNull(db.plantDao().getPlantById(1L))
        assertNull(db.plantDao().getPlantById(22L))
        assertTrue(File(filesDir, "plants/plant_1.jpg").exists())

        // Межа 5: Crash у DB_COMMITTING ПІСЛЯ SQLite COMMIT до запису DB_COMMITTED -> forward recovery!
        resetToOldCollection()
        val r5 = coordinator.restoreBackup(
            ByteArrayInputStream(newArchiveBytes),
            faultInjector = object : BackupFaultInjector {
                override fun onAfterDbCommitBeforeJournalUpdate() =
                    throw SimulatedRecoveryCrashException("crash-5-after-commit")
            }
        )
        assertTrue(r5.isFailure)
        assertEquals(RecoveryState.DB_COMMITTING, RecoveryJournal(noBackupDir).readEntry()?.state)
        // Автоматичне відновлення при старті (RecoveryJournal) розпізнає COMMIT за дайджестом 6 таблиць і докачує фото!
        val outcome5 = coordinator.recoverPendingOperationIfNeeded()
        assertTrue(outcome5 is RecoveryOutcome.CompletedForwardRecovery)
        assertNotNull(db.plantDao().getPlantById(22L))
        assertTrue(File(filesDir, "plants/plant_22.jpg").exists())
        assertTrue(File(filesDir, "chat_photos/plant_22/chat_1.jpg").exists())
        assertFalse(RecoveryJournal(noBackupDir).hasPendingJournal())

        // Межа 6: ENOSPC / Crash у DB_COMMITTED на половині копіювання фото -> докачування після звільнення місця!
        resetToOldCollection()
        val simulatedAvailable = AtomicLong(100L * 1024L * 1024L)
        val coordWithSpace = createCoordinator(availableBytesProvider = { simulatedAvailable.get() })
        val r6 = coordWithSpace.restoreBackup(
            ByteArrayInputStream(newArchiveBytes),
            faultInjector = object : BackupFaultInjector {
                override fun failAfterRestoredPhotosCount(): Int = 1
            }
        )
        assertTrue(r6.getOrNull() is BackupRestoreResult.PausedInsufficientSpace)
        assertEquals(RecoveryState.DB_COMMITTED, RecoveryJournal(noBackupDir).readEntry()?.state)

        // Поки місця недостатньо — повертає PausedInsufficientSpace і НЕ видаляє staging/rollback
        simulatedAvailable.set(1024L)
        val paused = coordWithSpace.recoverPendingOperationIfNeeded()
        assertTrue(paused is RecoveryOutcome.PausedInsufficientSpace)
        assertTrue(RecoveryJournal(noBackupDir).hasPendingJournal())

        // Місце звільнено — докачує решту фото і завершує відновлення
        simulatedAvailable.set(100L * 1024L * 1024L)
        val resumed = coordWithSpace.recoverPendingOperationIfNeeded()
        assertTrue(resumed is RecoveryOutcome.CompletedForwardRecovery)
        assertTrue(File(filesDir, "plants/plant_22.jpg").exists())
        assertTrue(File(filesDir, "chat_photos/plant_22/chat_1.jpg").exists())
        assertFalse(RecoveryJournal(noBackupDir).hasPendingJournal())

        // Межа 7: Crash після PHOTOS_APPLIED до фінального очищення -> чистить rollback/staging/journal
        resetToOldCollection()
        val r7 = coordinator.restoreBackup(
            ByteArrayInputStream(newArchiveBytes),
            faultInjector = object : BackupFaultInjector {
                override fun onAfterPhotosAppliedBeforeCleanup() = throw SimulatedRecoveryCrashException("crash-7")
            }
        )
        assertTrue(r7.isFailure)
        assertEquals(RecoveryState.PHOTOS_APPLIED, RecoveryJournal(noBackupDir).readEntry()?.state)
        val outcome7 = coordinator.recoverPendingOperationIfNeeded()
        assertTrue(outcome7 is RecoveryOutcome.CompletedForwardRecovery)
        assertFalse(RecoveryJournal(noBackupDir).hasPendingJournal())
    }

    @Test
    fun exportWithActiveFlowAndParallelMutationDuringPhaseB_isConsistentAndNonBlocking() = runBlocking {
        seedRichCollection(plantId = 11L, plantName = "Рослина Фази А")

        // Активний Flow-колектор не заважає зняттю snapshot
        val flowJob = launch {
            db.plantDao().getAllActivePlants().collect { }
        }

        try {
            // Перевірка також pre-API 30 шляху (wal_checkpoint + BEGIN EXCLUSIVE)
            val preApi30Coord = createCoordinator(apiLevel = 28)
            val pre30Out = ByteArrayOutputStream()
            val pre30Res = preApi30Coord.exportBackup(pre30Out)
            assertTrue(pre30Res.isSuccess)

            // Перевірка двофазності: під час затримки Фази B паралельна мутація не блокується!
            val coordinator = createCoordinator()
            val phaseBOut = ByteArrayOutputStream()
            val mutatedDuringPhaseB = AtomicBoolean(false)

            val exportJob = async {
                coordinator.exportBackup(
                    outputStream = phaseBOut,
                    faultInjector = object : BackupFaultInjector {
                        override suspend fun onPhaseBStarted() {
                            // Паралельна операція під lock під час Фази B має пройти миттєво!
                            lock.withOperationLock {
                                db.plantDao().insertPlant(PlantEntity(id = 88L, customName = "Додано у Фазі B"))
                                mutatedDuringPhaseB.set(true)
                            }
                            delay(50)
                        }
                    }
                )
            }

            val result = exportJob.await().getOrThrow()
            assertTrue(mutatedDuringPhaseB.get())
            assertEquals(1, result.manifest.counts.plants) // Архів містить лише знімок Фази А!
            assertNotNull(db.plantDao().getPlantById(88L)) // А жива БД вже має нову рослину
        } finally {
            flowJob.cancel()
        }
    }

    @Test
    fun preflightInsufficientStorage_rejectsExportAndRestoreCleanly() = runBlocking {
        seedRichCollection(plantId = 3L, plantName = "Тест Місця")
        val lowSpaceCoordinator = createCoordinator(availableBytesProvider = { 1024L })

        val exportRes = lowSpaceCoordinator.exportBackup(ByteArrayOutputStream())
        assertTrue(exportRes.isFailure)
        assertTrue(exportRes.exceptionOrNull() is InsufficientStorageException)

        val restoreRes = lowSpaceCoordinator.restoreBackup(ByteArrayInputStream(byteArrayOf(1, 2, 3)))
        assertTrue(restoreRes.isFailure)
        assertTrue(restoreRes.exceptionOrNull() is InsufficientStorageException)
        assertNotNull(db.plantDao().getPlantById(3L))
    }
}
