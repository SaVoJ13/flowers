package com.flowers.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.repository.MomentJournal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MomentJournalTest {

    private lateinit var db: FlowersDatabase
    private lateinit var journal: MomentJournal

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, FlowersDatabase::class.java).build()
        journal = MomentJournal(db.careEventDao(), db.plantDao(), BackupRestoreLock())
    }

    @After
    fun tearDown() = db.close()

    private suspend fun newPlant(): Long =
        db.plantDao().insertPlant(PlantEntity(customName = "Тест", checkIntervalDays = 7, nextCheckDate = 1000L))

    private suspend fun all(plantId: Long) = db.careEventDao().getEventsForPlant(plantId).first()

    @Test
    fun saveEditDelete_andNoDuplicate() = runBlocking {
        val plant = newPlant()
        val id = journal.save(plant, " Новий  листок ")
        assertNotNull(id)
        assertEquals(id, journal.save(plant, "новий листок"))
        assertEquals(listOf("Новий листок"), all(plant).map { it.notes })

        assertTrue(journal.edit(id!!, "Два листки"))
        assertFalse(journal.edit(id, "   "))
        assertEquals(listOf("Два листки"), all(plant).map { it.notes })

        assertTrue(journal.delete(id))
        assertTrue(all(plant).isEmpty())
        assertNull(journal.save(plant + 100, "Нема рослини"))
    }

    @Test
    fun otherEventsCannotBeEditedOrDeleted_andMomentsStayOutOfRecentEvents() = runBlocking {
        val plant = newPlant()
        val water = db.careEventDao().insertEvent(CareEventEntity(plantId = plant, eventType = "WATER", notes = "n"))
        journal.save(plant, "Новий листок")

        assertFalse(journal.edit(water, "Інше"))
        assertFalse(journal.delete(water))
        assertEquals(listOf("WATER"), db.careEventDao().getRecentEventsForPlant(plant).map { it.eventType })
        assertEquals(1, db.careEventDao().getMoments(plant).size)
        assertEquals(2, all(plant).size)
    }

    @Test
    fun deletingPlantRemovesItsMoments() = runBlocking {
        val plant = newPlant()
        journal.save(plant, "Новий листок")
        db.plantDao().deletePlant(db.plantDao().getPlantById(plant)!!)
        assertTrue(db.careEventDao().getMoments(plant).isEmpty())
    }
}
