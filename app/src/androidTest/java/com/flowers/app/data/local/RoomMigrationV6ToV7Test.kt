package com.flowers.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Room v6 -> v7 adds the saved emotion and confidence of Lia's replies; old rows must survive. */
@RunWith(AndroidJUnit4::class)
class RoomMigrationV6ToV7Test {

    private val dbName = "test_migration_v6_to_v7.db"
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun migration_6_to_7_keepsOldMessages_withEmptyNewColumns() {
        createV6Database(context, dbName).apply { writableDatabase; close() }
        val db = Room.databaseBuilder(context, FlowersDatabase::class.java, dbName)
            .addMigrations(Migrations.MIGRATION_6_7)
            .build()
        try {
            // Opening runs the migration and Room validates the resulting schema.
            db.openHelper.writableDatabase
                .query("SELECT content, emotion, confidence FROM chat_messages WHERE id = 101")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("Перевірте вологість", cursor.getString(0))
                    assertTrue(cursor.isNull(1))
                    assertTrue(cursor.isNull(2))
                }
        } finally {
            db.close()
        }
    }
}
