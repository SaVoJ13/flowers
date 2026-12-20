package com.flowers.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.flowers.app.data.local.entity.CareEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CareEventDao {
    @Query("SELECT * FROM care_events WHERE plantId = :plantId ORDER BY timestamp DESC")
    fun getEventsForPlant(plantId: Long): Flow<List<CareEventEntity>>

    @Query("SELECT * FROM care_events WHERE plantId = :plantId AND eventType = 'WATER' ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastWateringEvent(plantId: Long): CareEventEntity?

    @Query("SELECT * FROM care_events ORDER BY timestamp DESC LIMIT 50")
    fun getRecentEvents(): Flow<List<CareEventEntity>>

    @Query(
        "SELECT * FROM care_events WHERE plantId = :plantId " +
            "AND ((:eventType IS NULL AND eventType NOT IN ('MOMENT', 'PLAN_SUMMARY')) OR eventType = :eventType) " +
            "ORDER BY timestamp DESC, id DESC LIMIT :limit"
    )
    suspend fun getRecentEventsForPlant(plantId: Long, limit: Int = 10, eventType: String? = null): List<CareEventEntity>

    /** Записи щоденника моментів. Лише їх можна виправити чи видалити. */
    @Query(
        "SELECT * FROM care_events WHERE plantId = :plantId AND eventType = 'MOMENT' " +
            "ORDER BY timestamp DESC, id DESC LIMIT :limit"
    )
    suspend fun getMoments(plantId: Long, limit: Int = 50): List<CareEventEntity>

    /** Підсумки завершених планів: окремо, щоб новіші поливи їх не витісняли. */
    @Query(
        "SELECT * FROM care_events WHERE plantId = :plantId AND eventType = 'PLAN_SUMMARY' " +
            "ORDER BY timestamp DESC, id DESC LIMIT :limit"
    )
    suspend fun getPlanSummaries(plantId: Long, limit: Int = 5): List<CareEventEntity>

    @Query("UPDATE care_events SET notes = :text WHERE id = :id AND eventType = 'MOMENT'")
    suspend fun updateMoment(id: Long, text: String): Int

    @Query("DELETE FROM care_events WHERE id = :id AND eventType = 'MOMENT'")
    suspend fun deleteMoment(id: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: CareEventEntity): Long
}
