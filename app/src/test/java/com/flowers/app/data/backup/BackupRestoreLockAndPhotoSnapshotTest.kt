package com.flowers.app.data.backup

import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.image.PhotoScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class BackupRestoreLockAndPhotoSnapshotTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun lock_supportsReentrantCallsAndSerializesConcurrentOperations() = runTest {
        val lock = BackupRestoreLock()
        val concurrentCounter = AtomicInteger(0)
        val maxConcurrent = AtomicInteger(0)

        val job1 = async {
            lock.withOperationLock {
                val now = concurrentCounter.incrementAndGet()
                maxConcurrent.updateAndGet { maxOf(it, now) }
                assertTrue(lock.isOperationInProgress())
                // Вкладений реентрантний виклик не повинен спричинити deadlock
                val innerResult = lock.withOperationLock {
                    "reentrant-ok"
                }
                assertEquals("reentrant-ok", innerResult)
                delay(40)
                concurrentCounter.decrementAndGet()
            }
        }

        val job2 = async {
            lock.withOperationLock {
                val now = concurrentCounter.incrementAndGet()
                maxConcurrent.updateAndGet { maxOf(it, now) }
                delay(20)
                concurrentCounter.decrementAndGet()
            }
        }

        job1.await()
        job2.await()

        assertEquals(1, maxConcurrent.get())
        assertFalse(lock.isOperationInProgress())
    }

    @Test
    fun ownedOperationDir_neverDeletesUnrelatedDirectories() {
        val root = tempFolder.newFolder("no_backup")
        val plantsDir = File(root, "plants").apply { mkdirs() }
        val secretFile = File(plantsDir, "user_plant.jpg").apply { writeText("photo-bytes") }
        val arbitraryDir = File(root, "custom_data").apply { mkdirs() }
        File(arbitraryDir, "keep.txt").writeText("important")

        assertFalse(BackupRestoreLock.isOwnedOperationDir(root, plantsDir))
        assertFalse(BackupRestoreLock.deleteOwnedOperationDir(root, plantsDir))
        assertFalse(BackupRestoreLock.deleteOwnedOperationDir(root, arbitraryDir))
        assertTrue(secretFile.exists())
        assertTrue(File(arbitraryDir, "keep.txt").exists())

        val ownedTemp = BackupRestoreLock.createBackupTempDir(root, "op-123")
        File(ownedTemp, "temp.db").writeText("db")
        assertTrue(BackupRestoreLock.isOwnedOperationDir(root, ownedTemp))
        assertTrue(BackupRestoreLock.deleteOwnedOperationDir(root, ownedTemp))
        assertFalse(ownedTemp.exists())
    }

    @Test
    fun photoSnapshotManager_stagesDeduplicatedPhotosAndSkipsMissing() {
        val filesDir = tempFolder.newFolder("files")
        val noBackupDir = tempFolder.newFolder("no_backup")
        val backupTempDir = BackupRestoreLock.createBackupTempDir(noBackupDir, "stage-1")

        val plantsDir = File(filesDir, "plants").apply { mkdirs() }
        val chatDir = File(filesDir, "chat_photos/plant_7").apply { mkdirs() }
        val plantPhoto = File(plantsDir, "monstera.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val chatPhoto = File(chatDir, "leaf.jpg").apply { writeBytes(byteArrayOf(5, 6, 7, 8, 9)) }

        val manager = PhotoSnapshotManager(filesDir, noBackupDir, AppPhotoPathResolver(filesDir))
        val refs = listOf(
            DbPhotoReference(plantPhoto.absolutePath, PhotoScope.PLANT_OR_DIAGNOSIS),
            DbPhotoReference("plants/monstera.jpg", PhotoScope.PLANT_OR_DIAGNOSIS), // дублікат
            DbPhotoReference("plants/missing.jpg", PhotoScope.PLANT_OR_DIAGNOSIS),
            DbPhotoReference("chat_photos/plant_7/leaf.jpg", PhotoScope.CHAT, plantId = 7L),
            DbPhotoReference("../escape.jpg", PhotoScope.PLANT_OR_DIAGNOSIS)
        )

        val result = manager.stagePhotosForBackup(refs, backupTempDir)

        assertEquals(2, result.archiveFiles.size)
        assertTrue(result.archiveFiles.containsKey("plants/monstera.jpg"))
        assertTrue(result.archiveFiles.containsKey("chat_photos/plant_7/leaf.jpg"))
        assertEquals(1, result.missingCount)
        assertEquals(1, result.invalidSkippedCount)
        assertEquals(9L, result.totalBytes)
    }

    @Test
    fun photoSnapshotManager_idempotentRollbackAfterPartialMoveRestoresAllFiles() {
        val filesDir = tempFolder.newFolder("files")
        val noBackupDir = tempFolder.newFolder("no_backup")
        val rollbackDir = BackupRestoreLock.createRollbackPhotosDir(noBackupDir, "rb-1")

        val plantsDir = File(filesDir, "plants").apply { mkdirs() }
        val chatDir = File(filesDir, "chat_photos/plant_3").apply { mkdirs() }
        File(plantsDir, "a.jpg").writeBytes(byteArrayOf(10, 20, 30))
        File(chatDir, "b.jpg").writeBytes(byteArrayOf(40, 50, 60))

        val manager = PhotoSnapshotManager(filesDir, noBackupDir)

        // Симулюємо аварію після переміщення plants/, але ДО переміщення chat_photos/
        var crashed = false
        try {
            manager.moveCurrentPhotosToRollback(rollbackDir, simulateCrashAfterPlantsMove = true)
        } catch (_: SimulatedRecoveryCrashException) {
            crashed = true
        }
        assertTrue(crashed)
        assertFalse(File(plantsDir, "a.jpg").exists())
        assertTrue(File(chatDir, "b.jpg").exists())

        // Ідемпотентний відкат повертає plants/ і не втрачає chat_photos/
        manager.rollbackPhotosIdempotent(rollbackDir)
        assertTrue(File(plantsDir, "a.jpg").exists())
        assertTrue(File(chatDir, "b.jpg").exists())
        assertFalse(rollbackDir.exists())
    }

    @Test
    fun photoSnapshotManager_deduplicatesMissingAndInvalidReferences() {
        val filesDir = tempFolder.newFolder("files")
        val noBackupDir = tempFolder.newFolder("no_backup")
        val backupTempDir = BackupRestoreLock.createBackupTempDir(noBackupDir, "dedup-op")
        val manager = PhotoSnapshotManager(filesDir, noBackupDir)

        val refs = listOf(
            DbPhotoReference("plants/missing_1.jpg", PhotoScope.PLANT_OR_DIAGNOSIS, 1L),
            DbPhotoReference("/data/user/0/com.savoj.flowers/files/plants/missing_1.jpg", PhotoScope.PLANT_OR_DIAGNOSIS, 1L),
            DbPhotoReference("plants/missing_2.jpg", PhotoScope.PLANT_OR_DIAGNOSIS, 2L),
            DbPhotoReference("content://media/external/images/1", PhotoScope.CHAT, 1L),
            DbPhotoReference("content://media/external/images/1", PhotoScope.CHAT, 2L),
            DbPhotoReference("../escape.jpg", PhotoScope.PLANT_OR_DIAGNOSIS, 3L)
        )

        val result = manager.stagePhotosForBackup(refs, backupTempDir)

        assertEquals(0, result.archiveFiles.size)
        assertEquals(2, result.missingCount)
        assertEquals(2, result.invalidSkippedCount)
    }
}
