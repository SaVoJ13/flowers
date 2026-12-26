package com.flowers.app.data.backup

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.image.ChatPhotoManager
import com.flowers.app.data.image.ImageSource
import com.flowers.app.data.local.FlowersDatabase
import com.flowers.app.data.local.RecoveryPlanStore
import com.flowers.app.domain.lia.LiaRecoveryPlanProposal
import com.flowers.app.data.repository.FlowersRepositoryImpl
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.CarePodEntity
import com.flowers.app.data.local.entity.CatalogPlantEntity
import com.flowers.app.data.local.entity.ChatAttachmentEntity
import com.flowers.app.data.local.entity.ChatMessageEntity
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.ui.backup.BackupOperationState
import com.flowers.app.ui.backup.BackupSessionManager
import com.flowers.app.ui.backup.BackupUriGateway
import com.flowers.app.ui.backup.StartupRecoveryCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
        availableBytesProvider: (File) -> Long = { Long.MAX_VALUE },
        beforeDatabaseRestore: suspend () -> Unit = {},
        detachUnboundPlansAfterInterruptedRestore: suspend () -> Unit = {},
        plans: RecoveryPlanStore? = null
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
            availableBytesProvider = availableBytesProvider,
            beforeDatabaseRestore = beforeDatabaseRestore,
            detachUnboundPlansAfterInterruptedRestore = detachUnboundPlansAfterInterruptedRestore,
            exportRecoveryPlans = { plans?.exportForBackup() },
            restoreRecoveryPlans = { plans?.restoreFromBackup(it) }
        )
    }

    private suspend fun seedRichCollection(
        plantId: Long = 11L,
        plantName: String = "Монстера Альба",
        photoBytes: ByteArray = byteArrayOf(1, 2, 3, 4, 5, 6),
        chatPhotoBytes: ByteArray = byteArrayOf(11, 22, 33, 44, 55),
        idOffset: Long = 0L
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
                id = 201L + idOffset,
                plantId = plantId,
                eventType = "HEALTH_CHECK",
                timestamp = 1_700_100_000_000L,
                notes = "Діагностика",
                photoUri = diagPhotoFile.absolutePath
            )
        )

        db.chatMessageDao().insertMessage(
            ChatMessageEntity(
                id = 301L + idOffset,
                plantId = plantId,
                role = MessageRole.USER,
                content = "Перевір листок",
                status = MessageStatus.SENT,
                timestamp = 1_700_200_000_000L
            )
        )

        db.chatAttachmentDao().insertAttachment(
            ChatAttachmentEntity(
                id = 401L + idOffset,
                messageId = 301L + idOffset,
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
        writable.execSQL("DELETE FROM lia_conversation_messages")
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
    fun encryptedExportAndRestore_preservesPlantDataAndGeneralLiaConversation() = runBlocking {
        val plantBytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7)
        val chatBytes = byteArrayOf(9, 8, 7, 6, 5)
        seedRichCollection(plantId = 11L, plantName = "Монстера Альба", photoBytes = plantBytes, chatPhotoBytes = chatBytes)
        val liaDao = db.liaConversationDao()
        val generalMessage = com.flowers.app.data.local.dao.LiaConversationMessage(
            id = "test-lia-message",
            conversationId = "test-lia-conversation",
            role = com.flowers.app.data.local.entity.MessageRole.USER,
            content = "Що росте в тіні?",
            timestamp = 42
        )
        liaDao.insertTurn(listOf(generalMessage))
        db.careEventDao().insertEvent(
            CareEventEntity(plantId = 11L, eventType = "MOMENT", timestamp = 1_700_200_000_000L, notes = "Новий листок")
        )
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
        assertEquals(2, exportResult.manifest.counts.careEvents)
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
        assertEquals(listOf(generalMessage), liaDao.recentMessages(generalMessage.conversationId, 4))
        assertEquals(3, cleanRestore.restoredPhotosCount)

        assertEquals(listOf("Новий листок"), db.careEventDao().getMoments(11L).map { it.notes })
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
        assertEquals(listOf(generalMessage), liaDao.recentMessages(generalMessage.conversationId, 4))
        assertEquals("chat_photos/plant_11/chat_1.jpg", db.chatAttachmentDao().getAttachmentsForMessage(301L).first().filePath)
        assertFalse(RecoveryJournal(noBackupDir).hasPendingJournal())
    }

    @Test
    fun recoveryPlans_travelWithBackupAndSurviveInterruptedRestore() = runBlocking {
        seedRichCollection(plantId = 22L, plantName = "Нова Алоказія")
        val plans = RecoveryPlanStore(File(filesDir, "lia_recovery_plans.json"))
        val coordinator = createCoordinator(plans = plans)

        val withoutPlans = ByteArrayOutputStream()
        assertEquals(1, coordinator.exportBackup(withoutPlans).getOrThrow().manifest.formatVersion)

        val saved = plans.createConfirmedPlan(22L, LiaRecoveryPlanProposal(title = "План із копії"))
        val withPlans = ByteArrayOutputStream()
        assertEquals(2, coordinator.exportBackup(withPlans, "secret".toCharArray()).getOrThrow().manifest.formatVersion)

        plans.deletePlansForPlant(22L)
        plans.createConfirmedPlan(22L, LiaRecoveryPlanProposal(title = "Пізніший план"))

        // Стара копія без планів поточні плани не чіпає.
        coordinator.restoreBackup(ByteArrayInputStream(withoutPlans.toByteArray())).getOrThrow()
        assertEquals("Пізніший план", plans.activePlanForPlant(22L)?.title)

        // Перерване після COMMIT відновлення докачує і плани.
        val interrupted = coordinator.restoreBackup(
            ByteArrayInputStream(withPlans.toByteArray()),
            password = "secret".toCharArray(),
            faultInjector = object : BackupFaultInjector {
                override fun onAfterDbCommitBeforeJournalUpdate() = throw SimulatedRecoveryCrashException("crash")
            }
        )
        assertTrue(interrupted.isFailure)
        assertEquals("Пізніший план", plans.activePlanForPlant(22L)?.title)
        assertTrue(coordinator.recoverPendingOperationIfNeeded() is RecoveryOutcome.CompletedForwardRecovery)
        assertEquals(saved.id, plans.activePlanForPlant(22L)?.id)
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
        val rollbackCoordinator = createCoordinator(
            beforeDatabaseRestore = { assertNotNull(db.plantDao().getPlantById(1L)) },
            detachUnboundPlansAfterInterruptedRestore = { error("Rollback must retain legacy plan bindings") }
        )
        assertTrue(rollbackCoordinator.recoverPendingOperationIfNeeded() is RecoveryOutcome.RolledBackCleanly)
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
        var detached = false
        val forwardCoordinator = createCoordinator(
            beforeDatabaseRestore = { error("Forward recovery must not bind legacy plans to restored rows") },
            detachUnboundPlansAfterInterruptedRestore = { detached = true }
        )
        val outcome5 = forwardCoordinator.recoverPendingOperationIfNeeded()
        assertTrue(detached)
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

    @Test
    fun missingOrCorruptedStagingInDbCommitted_failsSafelyWithoutDeletingRollbackOrJournal() = runBlocking {
        seedRichCollection(plantId = 22L, plantName = "Нова Алоказія", photoBytes = byteArrayOf(7, 7, 7))
        val coordinator = createCoordinator()
        val out = ByteArrayOutputStream()
        coordinator.exportBackup(out).getOrThrow()
        val archiveBytes = out.toByteArray()

        clearAllLiveData()
        seedRichCollection(plantId = 1L, plantName = "Стара Папороть", photoBytes = byteArrayOf(1, 1, 1))

        val crashRes = coordinator.restoreBackup(
            ByteArrayInputStream(archiveBytes),
            faultInjector = object : BackupFaultInjector {
                override fun failAfterRestoredPhotosCount(): Int = 1
            }
        )
        assertTrue(crashRes.getOrNull() is BackupRestoreResult.PausedInsufficientSpace)
        val journal = RecoveryJournal(noBackupDir)
        val entry = journal.readEntry()!!
        assertEquals(RecoveryState.DB_COMMITTED, entry.state)
        assertTrue(entry.expectedPhotoChecksums.isNotEmpty())

        // 1) Пошкоджуємо одне фото в staging -> Failed, rollback і журнал збережені
        val stagedPlantPhoto = File(entry.stagingDirPath, "plants/plant_22.jpg")
        assertTrue(stagedPlantPhoto.exists())
        stagedPlantPhoto.writeBytes(byteArrayOf(99, 99, 99))

        val corruptedOutcome = coordinator.recoverPendingOperationIfNeeded()
        assertTrue(corruptedOutcome is RecoveryOutcome.Failed)
        assertTrue(lock.isRecoveryBlocked())
        assertTrue(journal.hasPendingJournal())
        assertTrue(File(entry.rollbackDirPath, "plants/plant_1.jpg").exists())

        // 2) Повністю видаляємо stagingDir -> теж Failed, rollback і журнал збережені, PHOTOS_APPLIED НЕ виставляється
        File(entry.stagingDirPath).deleteRecursively()
        val missingOutcome = coordinator.recoverPendingOperationIfNeeded()
        assertTrue(missingOutcome is RecoveryOutcome.Failed)
        assertTrue(lock.isRecoveryBlocked())
        assertEquals(RecoveryState.DB_COMMITTED, journal.readEntry()?.state)
        assertTrue(File(entry.rollbackDirPath, "plants/plant_1.jpg").exists())
    }

    @Test
    fun ambiguousDbCommitting_entersSafeModeAndDoesNotOverwriteDbWithOldPhotos() = runBlocking {
        seedRichCollection(plantId = 1L, plantName = "Поточна Рослина", photoBytes = byteArrayOf(1, 2, 3))
        val rollbackDir = BackupRestoreLock.createRollbackPhotosDir(noBackupDir, "ambig-op")
        val stagingDir = BackupRestoreLock.allocateRestoreStagingDir(noBackupDir, "ambig-op").apply { mkdirs() }
        File(rollbackDir, "plants").apply { mkdirs() }
        File(rollbackDir, "plants/old_only.jpg").writeBytes(byteArrayOf(4, 5, 6))

        val journal = RecoveryJournal(noBackupDir)
        journal.writeEntry(
            RecoveryJournalEntry(
                operationId = "ambig-op",
                state = RecoveryState.DB_COMMITTING,
                stagingDirPath = stagingDir.absolutePath,
                rollbackDirPath = rollbackDir.absolutePath,
                preRestoreDigestSha256 = "0000000000000000000000000000000000000000000000000000000000000000",
                expectedRestoreDigestSha256 = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
            )
        )

        val coordinator = createCoordinator()
        val outcome = coordinator.recoverPendingOperationIfNeeded()
        assertTrue(outcome is RecoveryOutcome.Failed)
        assertTrue(lock.isRecoveryBlocked())
        // Старі фото НЕ повернуто в filesDir, rollbackDir і журнал збережені
        assertFalse(File(filesDir, "plants/old_only.jpg").exists())
        assertTrue(File(rollbackDir, "plants/old_only.jpg").exists())
        assertTrue(journal.hasPendingJournal())

        // У безпечному режимі cleanupOrphanChatPhotos не чіпає файли
        val repo = FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context,
            chatMessageDao = db.chatMessageDao(),
            chatAttachmentDao = db.chatAttachmentDao(),
            chatPhotoManager = ChatPhotoManager(filesDir, context),
            backupLock = lock
        )
        val cleanupReport = repo.cleanupOrphanChatPhotos()
        assertEquals(0, cleanupReport.deletedFilesCount)
        assertTrue(File(filesDir, "chat_photos/plant_1/chat_1.jpg").exists())
    }

    @Test
    fun realRepositoryConcurrentMutations_respectBackupRestoreLockAndDoNotDeadlock() = runBlocking {
        seedRichCollection(plantId = 15L, plantName = "Базова Рослина")
        val repo = FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context,
            chatMessageDao = db.chatMessageDao(),
            chatAttachmentDao = db.chatAttachmentDao(),
            chatPhotoManager = ChatPhotoManager(filesDir, context),
            backupLock = lock
        )

        val coordinator = createCoordinator()
        val exportOut = ByteArrayOutputStream()
        val phaseBMutationDone = AtomicBoolean(false)

        val exportJob = async {
            coordinator.exportBackup(
                outputStream = exportOut,
                faultInjector = object : BackupFaultInjector {
                    override suspend fun onPhaseBStarted() {
                        // Реальні операції репозиторію під час Фази B не блокуються й не викликають deadlock
                        val newId = repo.insertPlant(PlantEntity(customName = "Паралельна з Репозиторію"))
                        repo.performWatering(db.plantDao().getPlantById(newId)!!, "Паралельний полив")
                        val userMsgId = repo.insertChatMessage(
                            ChatMessageEntity(
                                plantId = 15L,
                                role = MessageRole.USER,
                                content = "Запит у Фазі B",
                                status = MessageStatus.SENDING
                            )
                        )
                        repo.saveAssistantResponse(
                            userMessageId = userMsgId,
                            modelMessage = ChatMessageEntity(
                                plantId = 15L,
                                role = MessageRole.MODEL,
                                content = "Порада під час Фази B",
                                status = MessageStatus.SENT
                            )
                        )
                        phaseBMutationDone.set(true)
                    }
                }
            )
        }

        val exportResult = exportJob.await().getOrThrow()
        assertTrue(phaseBMutationDone.get())
        // Архів містить консистентний знімок Фази А (1 рослина, 1 повідомлення)
        assertEquals(1, exportResult.manifest.counts.plants)
        assertEquals(1, exportResult.manifest.counts.chatMessages)
        // Жива БД містить усі нові паралельні записи репозиторію
        assertEquals(2, db.plantDao().getAllActivePlants().first().size)
        assertEquals(3, db.chatMessageDao().getMessages(15L).size)
    }

    @Test
    fun legacyContentUris_areSafelyClearedDuringRestoreWithoutRejectingCollection() = runBlocking {
        seedRichCollection(plantId = 44L, plantName = "Рослина з content URI")
        db.plantDao().updatePlant(
            db.plantDao().getPlantById(44L)!!.copy(photoUri = "content://media/external/images/media/999")
        )
        db.careEventDao().insertEvent(
            CareEventEntity(
                id = 244L,
                plantId = 44L,
                eventType = "WATER",
                photoUri = "content://com.android.providers.media.documents/document/image%3A123"
            )
        )
        db.chatMessageDao().insertMessage(
            ChatMessageEntity(
                id = 444L,
                plantId = 44L,
                role = MessageRole.USER,
                content = "Повідомлення з історичним content URI",
                status = MessageStatus.SENT,
                timestamp = 1_700_000_500_000L
            )
        )
        db.chatAttachmentDao().insertAttachment(
            ChatAttachmentEntity(
                id = 446L,
                messageId = 444L,
                filePath = "content://media/external/images/media/777",
                mimeType = "image/jpeg",
                fileSizeBytes = 120L,
                width = 100,
                height = 100,
                createdAt = 1_700_000_500_000L
            )
        )
        db.chatAttachmentDao().insertAttachment(
            ChatAttachmentEntity(
                id = 447L,
                messageId = 444L,
                filePath = "content://com.android.providers.media.documents/document/image%3A888",
                mimeType = "image/jpeg",
                fileSizeBytes = 120L,
                width = 100,
                height = 100,
                createdAt = 1_700_000_500_000L
            )
        )

        val coordinator = createCoordinator()
        val out = ByteArrayOutputStream()
        coordinator.exportBackup(out).getOrThrow()
        val archiveBytes = out.toByteArray()

        clearAllLiveData()
        val restoreResult = coordinator.restoreBackup(
            ByteArrayInputStream(archiveBytes),
            archiveSizeBytes = archiveBytes.size.toLong()
        ).getOrThrow() as BackupRestoreResult.Success

        assertEquals(1, restoreResult.restoredCounts.plants)
        val restored = db.plantDao().getPlantById(44L)!!
        assertEquals("Рослина з content URI", restored.customName)
        assertNull(restored.photoUri)
        val restoredEvents = db.careEventDao().getEventsForPlant(44L).first()
        assertNull(restoredEvents.first { it.id == 244L }.photoUri)
        assertEquals("plants/diag_44.jpg", restoredEvents.first { it.id == 201L }.photoUri)

        val messagesWithAttachments = db.chatMessageDao().getMessagesWithAttachments(44L)
        assertTrue(messagesWithAttachments.any { it.message.id == 444L })
        val restored444 = messagesWithAttachments.first { it.message.id == 444L }
        assertTrue(restored444.attachments.isEmpty())
        val validAttachments = messagesWithAttachments.flatMap { it.attachments }
        assertEquals(1, validAttachments.size)
        assertEquals("chat_photos/plant_44/chat_1.jpg", validAttachments.first().filePath)
    }

    @Test
    fun restoreWithInvalidChatAttachmentPath_stillThrowsSecurityViolation() = runBlocking {
        seedRichCollection(plantId = 45L, plantName = "Перевірка безпеки чату")
        db.chatMessageDao().insertMessage(
            ChatMessageEntity(
                id = 451L,
                plantId = 45L,
                role = MessageRole.USER,
                content = "Повідомлення з чужим plantId",
                status = MessageStatus.SENT,
                timestamp = 1_700_000_600_000L
            )
        )
        db.chatAttachmentDao().insertAttachment(
            ChatAttachmentEntity(
                id = 452L,
                messageId = 451L,
                filePath = "chat_photos/plant_999/foreign.jpg",
                mimeType = "image/jpeg",
                fileSizeBytes = 100L,
                width = 100,
                height = 100,
                createdAt = 1_700_000_600_000L
            )
        )

        val coordinator = createCoordinator()
        val out = ByteArrayOutputStream()
        coordinator.exportBackup(out).getOrThrow()
        val archiveBytes = out.toByteArray()

        clearAllLiveData()
        val restoreResult = coordinator.restoreBackup(
            ByteArrayInputStream(archiveBytes),
            archiveSizeBytes = archiveBytes.size.toLong()
        )
        assertTrue(restoreResult.isFailure)
        assertTrue(restoreResult.exceptionOrNull() is BackupSnapshotException.SecurityViolation)
    }

    @Test
    fun safeMode_blocksAllUserAndAiMutations_allowsReadsAndRecovery_thenUnblocksAfterSuccess() = runBlocking {
        seedRichCollection(plantId = 22L, plantName = "Нова Алоказія", photoBytes = byteArrayOf(7, 7, 7))
        val coordinator = createCoordinator()
        val out = ByteArrayOutputStream()
        coordinator.exportBackup(out).getOrThrow()
        val archiveBytes = out.toByteArray()

        clearAllLiveData()
        seedRichCollection(plantId = 1L, plantName = "Стара Папороть", photoBytes = byteArrayOf(1, 1, 1))

        val simulatedSpace = AtomicLong(100L * 1024L * 1024L)
        val spaceCoord = createCoordinator(availableBytesProvider = { simulatedSpace.get() })
        spaceCoord.restoreBackup(
            ByteArrayInputStream(archiveBytes),
            faultInjector = object : BackupFaultInjector {
                override fun failAfterRestoredPhotosCount(): Int = 1
            }
        )

        // Викликаємо аварійне відновлення за нестачі місця -> PausedInsufficientSpace і вхід у безпечний режим
        simulatedSpace.set(1024L)
        val paused = spaceCoord.recoverPendingOperationIfNeeded()
        assertTrue(paused is RecoveryOutcome.PausedInsufficientSpace)
        assertTrue(lock.isRecoveryBlocked())

        val repo = FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context,
            chatMessageDao = db.chatMessageDao(),
            chatAttachmentDao = db.chatAttachmentDao(),
            chatPhotoManager = ChatPhotoManager(filesDir, context),
            transactionRunner = { block -> block() },
            backupLock = lock
        )

        // Усі користувацькі та ШІ-мутації відхиляються без змін Room і файлів
        val plantCountBefore = db.plantDao().getAllActivePlants().first().size
        val chatCountBefore = db.chatMessageDao().getMessages(22L).size
        val chatFilesDir = File(filesDir, "chat_photos/plant_22")
        val chatFilesCountBefore = chatFilesDir.listFiles()?.size ?: 0

        var insertBlocked = false
        try {
            repo.insertPlant(PlantEntity(customName = "Заблокована"))
        } catch (_: RecoverySafeModeException) {
            insertBlocked = true
        }
        assertTrue(insertBlocked)

        var deleteBlocked = false
        try {
            repo.deletePlant(db.plantDao().getPlantById(22L)!!)
        } catch (_: RecoverySafeModeException) {
            deleteBlocked = true
        }
        assertTrue(deleteBlocked)

        var clearBlocked = false
        try {
            repo.clearChatHistory(22L)
        } catch (_: RecoverySafeModeException) {
            clearBlocked = true
        }
        assertTrue(clearBlocked)

        val dummyPhoto = File(testRoot, "new_chat_photo.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val photoMsgRes = repo.saveUserMessageWithPhoto(
            plantId = 22L,
            content = "Не повинно зберегтися",
            photoSource = ImageSource.FromFile(dummyPhoto)
        )
        assertTrue(photoMsgRes.isFailure)
        assertTrue(photoMsgRes.exceptionOrNull() is RecoverySafeModeException)

        var aiWriteBlocked = false
        try {
            lock.withWriteLock {
                db.catalogDao().insertAll(emptyList())
            }
        } catch (_: RecoverySafeModeException) {
            aiWriteBlocked = true
        }
        assertTrue(aiWriteBlocked)

        // Жодна таблиця чи фото не змінилися, читання працює
        assertEquals(plantCountBefore, db.plantDao().getAllActivePlants().first().size)
        assertEquals(chatCountBefore, db.chatMessageDao().getMessages(22L).size)
        assertEquals(chatFilesCountBefore, chatFilesDir.listFiles()?.size ?: 0)

        // Звільняємо місце й завершуємо відновлення в безпечному режимі -> запис знову дозволений без перезапуску!
        simulatedSpace.set(100L * 1024L * 1024L)
        val resumed = spaceCoord.recoverPendingOperationIfNeeded()
        assertTrue(resumed is RecoveryOutcome.CompletedForwardRecovery)
        assertFalse(lock.isRecoveryBlocked())

        val newId = repo.insertPlant(PlantEntity(customName = "Після відновлення"))
        assertTrue(newId > 0L)
    }

    @Test
    fun concurrentRestoreImports_rejectSecondImportWithoutCorruptingFirst() = runBlocking {
        seedRichCollection(plantId = 10L, plantName = "Колекція А")
        val coordinator = createCoordinator()
        val outA = ByteArrayOutputStream()
        coordinator.exportBackup(outA).getOrThrow()
        val archiveA = outA.toByteArray()

        clearAllLiveData()
        seedRichCollection(plantId = 20L, plantName = "Колекція Б")
        val outB = ByteArrayOutputStream()
        coordinator.exportBackup(outB).getOrThrow()
        val archiveB = outB.toByteArray()

        clearAllLiveData()
        val firstEnteredStage2 = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()

        val firstJob = async {
            coordinator.restoreBackup(
                inputStream = ByteArrayInputStream(archiveA),
                faultInjector = object : BackupFaultInjector {
                    override fun onAfterStagingValidated() {
                        firstEnteredStage2.complete(Unit)
                        while (!releaseFirst.isCompleted) {
                            Thread.sleep(10)
                        }
                    }
                }
            )
        }

        firstEnteredStage2.await()
        val secondResult = coordinator.restoreBackup(ByteArrayInputStream(archiveB))
        assertTrue(secondResult.isFailure)
        assertTrue(secondResult.exceptionOrNull() is ConcurrentBackupOperationException)

        releaseFirst.complete(Unit)
        val firstResult = firstJob.await()
        assertTrue(firstResult.isSuccess)
        assertNotNull(db.plantDao().getPlantById(10L))
        assertNull(db.plantDao().getPlantById(20L))
    }

    @Test
    fun archiveMadeByVersion6_restoresIntoCurrentDatabase() = runBlocking {
        val v6File = File(testRoot, "v6_source.db")
        val v6 = com.flowers.app.data.local.createV6Database(context, v6File.absolutePath)
        val archive = ByteArrayOutputStream()
        try {
            BackupRestoreCoordinator(
                filesDir = filesDir,
                noBackupFilesDir = noBackupDir,
                liveDbProvider = { v6.writableDatabase },
                liveDbFileProvider = { v6File },
                userPreferences = userPrefs,
                appVersionName = "1.0.66",
                lock = lock
            ).exportBackup(archive, password = null).getOrThrow()
        } finally {
            v6.close()
        }

        createCoordinator().restoreBackup(ByteArrayInputStream(archive.toByteArray())).getOrThrow()

        assertEquals("Монстера", db.plantDao().getPlantById(1L)?.customName)
        db.openHelper.writableDatabase
            .query("SELECT content, emotion FROM chat_messages WHERE id = 101")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Перевірте вологість", cursor.getString(0))
                assertTrue(cursor.isNull(1))
            }
    }

    @Test
    fun legacyDbVersion1To4_isRejectedBeforeModifyingLiveCollection() = runBlocking {
        seedRichCollection(plantId = 7L, plantName = "Жива Рослина")
        val coordinator = createCoordinator()

        // Готуємо архів із user_version = 3 у SQLite та dbVersion = 3 у маніфесті
        val workDir = BackupRestoreLock.resolveBackupWorkDir(noBackupDir)
        val archiveManager = BackupArchiveManager(workDir)
        val tmpDb = File(testRoot, "old_v3.db")
        val sqlite = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(tmpDb, null)
        sqlite.use {
            it.execSQL("PRAGMA user_version = 3")
            it.execSQL("CREATE TABLE plants (id INTEGER PRIMARY KEY, customName TEXT)")
        }
        val tmpPrefs = File(testRoot, "old_prefs.json").apply { writeText("{}") }
        val manifest = BackupManifest(
            formatVersion = 1,
            appVersionName = "1.0.0",
            dbVersion = 3,
            createdAtEpochMs = System.currentTimeMillis(),
            isEncrypted = false
        )
        val out = ByteArrayOutputStream()
        archiveManager.writeBackupArchive(
            manifest = manifest,
            archiveFiles = mapOf(
                BackupArchiveManager.ENTRY_DATABASE to tmpDb,
                BackupArchiveManager.ENTRY_PREFERENCES to tmpPrefs
            ),
            output = out
        ).getOrThrow()

        val restoreRes = coordinator.restoreBackup(ByteArrayInputStream(out.toByteArray()))
        assertTrue(restoreRes.isFailure)
        assertTrue(restoreRes.exceptionOrNull() is BackupSnapshotException.UnsupportedSchema)
        // Жива колекція на 100% незмінна
        assertNotNull(db.plantDao().getPlantById(7L))
        assertEquals("Жива Рослина", db.plantDao().getPlantById(7L)?.customName)
    }

    @Test
    fun safeModeActivatesImmediatelyInCurrentSession_onEnospcOrPhotoFailureLeavingJournalActive() = runBlocking {
        seedRichCollection(plantId = 22L, plantName = "Нова Алоказія", photoBytes = byteArrayOf(7, 7, 7))
        val coordinator = createCoordinator()
        val out = ByteArrayOutputStream()
        coordinator.exportBackup(out).getOrThrow()
        val archiveBytes = out.toByteArray()

        clearAllLiveData()
        seedRichCollection(plantId = 1L, plantName = "Стара Папороть", photoBytes = byteArrayOf(1, 1, 1))

        // 1) ENOSPC під час Етапу 4 -> safe mode активується НЕГАЙНО у поточній сесії
        val resEnospc = coordinator.restoreBackup(
            ByteArrayInputStream(archiveBytes),
            faultInjector = object : BackupFaultInjector {
                override fun failAfterRestoredPhotosCount(): Int = 1
            }
        )
        assertTrue(resEnospc.getOrNull() is BackupRestoreResult.PausedInsufficientSpace)
        assertTrue(lock.isRecoveryBlocked())

        val repo = FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context,
            chatMessageDao = db.chatMessageDao(),
            chatAttachmentDao = db.chatAttachmentDao(),
            chatPhotoManager = ChatPhotoManager(filesDir, context),
            backupLock = lock
        )
        var blocked = false
        try {
            repo.insertPlant(PlantEntity(customName = "У тій же сесії"))
        } catch (_: RecoverySafeModeException) {
            blocked = true
        }
        assertTrue(blocked)

        // Завершуємо відновлення і тепер перевіряємо звичайний виняток (не SimulatedRecoveryCrashException) на Етапі 4
        assertTrue(coordinator.recoverPendingOperationIfNeeded() is RecoveryOutcome.CompletedForwardRecovery)
        assertFalse(lock.isRecoveryBlocked())

        clearAllLiveData()
        seedRichCollection(plantId = 1L, plantName = "Стара Папороть", photoBytes = byteArrayOf(1, 1, 1))
        val resRuntimeFailure = coordinator.restoreBackup(
            ByteArrayInputStream(archiveBytes),
            faultInjector = object : BackupFaultInjector {
                override fun failAfterRestoredPhotosCount(): Int = 1
                override fun onAfterPhotosAppliedBeforeCleanup() {}
            }
        )
        // Повторно перевіряємо через реальну RuntimeException у applyRestoredPhotosFromStaging (symlink або IO)
        assertTrue(resRuntimeFailure.getOrNull() is BackupRestoreResult.PausedInsufficientSpace)
        assertTrue(lock.isRecoveryBlocked())
    }

    @Test
    fun corruptedRecoveryJournal_neverReturnsNothingToRecover_activatesSafeModeAndPreservesFiles() = runBlocking {
        seedRichCollection(plantId = 1L, plantName = "Захищена Рослина")
        val rollbackDir = BackupRestoreLock.createRollbackPhotosDir(noBackupDir, "keep-rb")
        val stagingDir = BackupRestoreLock.allocateRestoreStagingDir(noBackupDir, "keep-st").apply { mkdirs() }
        File(rollbackDir, "plants").apply { mkdirs() }
        File(rollbackDir, "plants/keep.jpg").writeBytes(byteArrayOf(1, 2, 3))
        File(stagingDir, "flowers_database.db").writeBytes(byteArrayOf(4, 5, 6))

        val journal = RecoveryJournal(noBackupDir)
        val corruptedPayloads = listOf(
            "null",
            "{}",
            """{"operationId":"op1","state":"UNKNOWN_STATE","stagingDirPath":"${stagingDir.absolutePath.replace("\\", "\\\\")}","rollbackDirPath":"${rollbackDir.absolutePath.replace("\\", "\\\\")}"}""",
            """{"operationId":"op1","state":"DB_COMMITTED","stagingDirPath":"/data/local/tmp/evil","rollbackDirPath":"${rollbackDir.absolutePath.replace("\\", "\\\\")}"}"""
        )

        val coordinator = createCoordinator()
        val repo = FlowersRepositoryImpl(
            plantDao = db.plantDao(),
            careEventDao = db.careEventDao(),
            catalogDao = db.catalogDao(),
            carePodDao = db.carePodDao(),
            context = context,
            chatMessageDao = db.chatMessageDao(),
            chatAttachmentDao = db.chatAttachmentDao(),
            chatPhotoManager = ChatPhotoManager(filesDir, context),
            backupLock = lock
        )

        for (payload in corruptedPayloads) {
            lock.clearRecoveryBlockedMode()
            journal.journalFile.writeText(payload)

            val outcome = coordinator.recoverPendingOperationIfNeeded()
            assertTrue("Expected Failed for payload: $payload", outcome is RecoveryOutcome.Failed)
            assertTrue(lock.isRecoveryBlocked())
            assertTrue(journal.hasPendingJournal())
            assertTrue(File(rollbackDir, "plants/keep.jpg").exists())
            assertTrue(File(stagingDir, "flowers_database.db").exists())

            val cleanup = repo.cleanupOrphanChatPhotos()
            assertEquals(0, cleanup.deletedFilesCount)
        }
    }

    @Test
    fun restoreInFlightIsAlwaysReleased_evenWhenStagingAllocationThrows() = runBlocking {
        seedRichCollection(plantId = 9L, plantName = "Рослина P1")
        val validOut = ByteArrayOutputStream()
        createCoordinator().exportBackup(validOut).getOrThrow()
        val validArchive = validOut.toByteArray()

        // Створюємо координатор із невалідним noBackupFilesDir (звичайний файл замість директорії),
        // щоб allocateRestoreStagingDir кинув виняток одразу після compareAndSet(false, true)
        val brokenNoBackupFile = File(testRoot, "not_a_dir").apply { writeText("occupied") }
        val sharedCoordinator = BackupRestoreCoordinator(
            filesDir = filesDir,
            noBackupFilesDir = brokenNoBackupFile,
            liveDbProvider = { db.openHelper.writableDatabase },
            liveDbFileProvider = { dbFile },
            userPreferences = userPrefs,
            lock = lock,
            archiveManager = BackupArchiveManager(BackupRestoreLock.resolveBackupWorkDir(noBackupDir))
        )

        val failedInit = sharedCoordinator.restoreBackup(ByteArrayInputStream(validArchive))
        assertTrue(failedInit.isFailure)
        assertFalse(failedInit.exceptionOrNull() is ConcurrentBackupOperationException)

        // Другий виклик на тому самому екземплярі НЕ повинен падати з ConcurrentBackupOperationException!
        val secondAttempt = sharedCoordinator.restoreBackup(ByteArrayInputStream(validArchive))
        assertTrue(secondAttempt.isFailure)
        assertFalse(secondAttempt.exceptionOrNull() is ConcurrentBackupOperationException)
    }

    @Test
    fun inspectBackupForPreview_isZeroMutationUntilConfirmed_andDiscardDeletesStaging() = runBlocking {
        seedRichCollection(plantId = 31L, plantName = "Архівна Фіалка")
        val coordinator = createCoordinator()
        val out = ByteArrayOutputStream()
        coordinator.exportBackup(out, password = "PreviewPass".toCharArray()).getOrThrow()
        val archiveBytes = out.toByteArray()

        clearAllLiveData()
        seedRichCollection(plantId = 2L, plantName = "Поточна Бегонія")

        // 1) Попередній перегляд не змінює живу БД/фото і не створює RecoveryJournal
        val previewInfo = coordinator.inspectBackupForPreview(
            inputStream = ByteArrayInputStream(archiveBytes),
            archiveSizeBytes = archiveBytes.size.toLong(),
            password = "PreviewPass".toCharArray()
        ).getOrThrow()

        assertTrue(previewInfo.stagingDir.exists())
        assertFalse(RecoveryJournal(noBackupDir).hasPendingJournal())
        assertNotNull(db.plantDao().getPlantById(2L))
        assertNull(db.plantDao().getPlantById(31L))

        // 2) Скасування видаляє тимчасовий staging без змін живої колекції
        coordinator.discardPreviewStaging(previewInfo)
        assertFalse(previewInfo.stagingDir.exists())
        assertNotNull(db.plantDao().getPlantById(2L))

        // 3) Повторний preview + підтвердження виконує повне відновлення
        val previewConfirmed = coordinator.inspectBackupForPreview(
            inputStream = ByteArrayInputStream(archiveBytes),
            archiveSizeBytes = archiveBytes.size.toLong(),
            password = "PreviewPass".toCharArray()
        ).getOrThrow()
        val restoreRes = coordinator.restoreFromValidatedStaging(previewConfirmed).getOrThrow()
        assertTrue(restoreRes is BackupRestoreResult.Success)
        assertNotNull(db.plantDao().getPlantById(31L))
        assertNull(db.plantDao().getPlantById(2L))
        assertFalse(previewConfirmed.stagingDir.exists())
    }

    @Test
    fun twentyPlantsCollection_fullEndToEndSafExportPreviewRestoreAndReopen() = runBlocking {
        for (i in 1..20) {
            seedRichCollection(
                plantId = 100L + i,
                plantName = "Колекційна Рослина #$i",
                photoBytes = byteArrayOf(i.toByte(), 2, 3, 4, 5),
                chatPhotoBytes = byteArrayOf(9, i.toByte(), 7, 6),
                idOffset = i.toLong()
            )
        }
        userPrefs.isPremium = false
        userPrefs.notificationsEnabled = false

        val coordinator = createCoordinator()
        val unencryptedFile = File(testRoot, "e2e_20_plain.flwbak")
        val encryptedFile = File(testRoot, "e2e_20_enc.flwbak")

        unencryptedFile.outputStream().use { out ->
            val exp = coordinator.exportBackup(out, password = null).getOrThrow()
            assertEquals(20, exp.manifest.counts.plants)
            assertFalse(exp.manifest.isEncrypted)
        }
        encryptedFile.outputStream().use { out ->
            val exp = coordinator.exportBackup(out, password = "PhaseB#2026".toCharArray()).getOrThrow()
            assertEquals(20, exp.manifest.counts.plants)
            assertTrue(exp.manifest.isEncrypted)
        }
        assertTrue(unencryptedFile.length() > 0L)
        assertTrue(encryptedFile.length() > 0L)

        // Симулюємо збій SAF-провайдера під час запису -> має видалити документ і показати Error (не ExportSuccess)
        var deletedSafDoc = false
        val failingSafGateway = object : BackupUriGateway {
            override fun openInputStream(uri: Uri) = null
            override fun openOutputStream(uri: Uri) = object : java.io.OutputStream() {
                override fun write(b: Int) {
                    throw java.io.IOException("SAF provider disconnected")
                }
            }
            override fun deleteDocument(uri: Uri): Boolean {
                deletedSafDoc = true
                return true
            }
            override fun querySizeBytes(uri: Uri): Long = -1L
            override fun queryDisplayName(uri: Uri): String = "fail.flwbak"
        }
        val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val startupCoord = StartupRecoveryCoordinator(sessionScope, lock, { RecoveryOutcome.NothingToRecover })
        val sessionManager = BackupSessionManager(failingSafGateway, sessionScope, { coordinator }, startupCoord)
        sessionManager.startExport(Uri.fromFile(File(testRoot, "saf_fail.flwbak")), password = null)
        val failDeadline = System.currentTimeMillis() + 10_000L
        while (sessionManager.operationState.value is BackupOperationState.Exporting && System.currentTimeMillis() < failDeadline) {
            Thread.sleep(25)
        }
        assertTrue(deletedSafDoc)
        assertTrue(sessionManager.operationState.value is BackupOperationState.Error)

        // Відновлення на порожню базу (незашифрований архів)
        clearAllLiveData()
        userPrefs.isPremium = true
        userPrefs.notificationsEnabled = true
        unencryptedFile.inputStream().use { input ->
            val res = coordinator.restoreBackup(input, unencryptedFile.length(), password = null).getOrThrow()
            assertTrue(res is BackupRestoreResult.Success)
            assertEquals(20, (res as BackupRestoreResult.Success).restoredCounts.plants)
        }
        assertNotNull(db.plantDao().getPlantById(101L))
        assertNotNull(db.plantDao().getPlantById(120L))
        assertFalse(userPrefs.isPremium)
        assertFalse(userPrefs.notificationsEnabled)

        // Відновлення на заповнену базу (зашифрований архів) + видалення зайвої рослини 999
        db.plantDao().insertPlant(PlantEntity(id = 999L, customName = "Тимчасова Зайва"))
        userPrefs.isPremium = true
        val preview = encryptedFile.inputStream().use { input ->
            coordinator.inspectBackupForPreview(input, encryptedFile.length(), "PhaseB#2026".toCharArray()).getOrThrow()
        }
        assertEquals(20, preview.snapshotInfo.counts.plants)
        val encRes = coordinator.restoreFromValidatedStaging(preview).getOrThrow()
        assertTrue(encRes is BackupRestoreResult.Success)
        assertNull(db.plantDao().getPlantById(999L))
        assertNotNull(db.plantDao().getPlantById(101L))
        assertNotNull(db.plantDao().getPlantById(120L))
        assertTrue(File(filesDir, "plants/plant_120.jpg").exists())
        assertTrue(File(filesDir, "chat_photos/plant_120/chat_1.jpg").exists())
        assertFalse(userPrefs.isPremium)

        // Повторне відкриття БД після успішного Restore
        db.close()
        val reopenedDb = Room.databaseBuilder(context, FlowersDatabase::class.java, dbFile.absolutePath).build()
        try {
            assertNotNull(reopenedDb.plantDao().getPlantById(101L))
            assertNotNull(reopenedDb.plantDao().getPlantById(120L))
            assertEquals(20, reopenedDb.plantDao().getAllActivePlants().first().size)
        } finally {
            reopenedDb.close()
        }
    }
}
