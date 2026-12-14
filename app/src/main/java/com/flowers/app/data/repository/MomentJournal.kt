package com.flowers.app.data.repository

import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.local.dao.CareEventDao
import com.flowers.app.data.local.dao.PlantDao
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.domain.lia.LiaMoment

/**
 * Єдине місце, де створюються, виправляються й видаляються записи щоденника моментів.
 * Викликати лише за прямою дією людини.
 */
class MomentJournal(
    private val careEventDao: CareEventDao,
    private val plantDao: PlantDao,
    private val backupLock: BackupRestoreLock,
    private val now: () -> Long = System::currentTimeMillis
) {
    /** Повертає id запису; такий самий текст для тієї ж рослини не дублюється. */
    suspend fun save(plantId: Long, text: String): Long? {
        val clean = LiaMoment.normalize(text) ?: return null
        return backupLock.withWriteLock {
            if (plantDao.getPlantById(plantId) == null) return@withWriteLock null
            careEventDao.getMoments(plantId, limit = Int.MAX_VALUE).firstOrNull { it.notes.equals(clean, ignoreCase = true) }?.id
                ?: careEventDao.insertEvent(
                    CareEventEntity(plantId = plantId, eventType = LiaMoment.EVENT_TYPE, timestamp = now(), notes = clean)
                )
        }
    }

    suspend fun edit(momentId: Long, text: String): Boolean {
        val clean = LiaMoment.normalize(text) ?: return false
        return backupLock.withWriteLock { careEventDao.updateMoment(momentId, clean) == 1 }
    }

    suspend fun delete(momentId: Long): Boolean =
        backupLock.withWriteLock { careEventDao.deleteMoment(momentId) == 1 }
}
