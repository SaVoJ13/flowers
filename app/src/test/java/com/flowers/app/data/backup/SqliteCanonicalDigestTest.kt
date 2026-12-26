package com.flowers.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.sql.DriverManager

class SqliteCanonicalDigestTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val jdbcReader = object : SqliteSnapshotReader {
        override fun <T> readOnly(dbFile: File, block: (SqliteCursorExecutor) -> T): T {
            DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
                return block(object : SqliteCursorExecutor {
                    override fun rawQuery(sql: String, args: Array<String>): List<List<Any?>> {
                        conn.prepareStatement(sql).use { stmt ->
                            args.forEachIndexed { idx, v -> stmt.setString(idx + 1, v) }
                            stmt.executeQuery().use { rs ->
                                val colCount = rs.metaData.columnCount
                                val rows = ArrayList<List<Any?>>()
                                while (rs.next()) {
                                    val row = ArrayList<Any?>(colCount)
                                    for (i in 1..colCount) {
                                        row.add(rs.getObject(i))
                                    }
                                    rows.add(row)
                                }
                                return rows
                            }
                        }
                    }
                })
            }
        }
    }

    @Test
    fun canonicalDigest_detectsSingleRowChangeInAnyOfSixTables() {
        val dbFile = tempFolder.newFile("room_v5_test.db")
        createSchemaV5AndSeed(dbFile)

        val manager = SqliteSnapshotManager(snapshotReader = jdbcReader)
        val info = manager.verifyAndInspectSnapshot(dbFile)
        assertEquals(5, info.dbVersion)
        assertEquals(1, info.counts.catalogPlants)
        assertEquals(1, info.counts.carePods)
        assertEquals(1, info.counts.plants)
        assertEquals(1, info.counts.careEvents)
        assertEquals(1, info.counts.chatMessages)
        assertEquals(1, info.counts.chatAttachments)

        val digest1 = jdbcReader.readOnly(dbFile) { exec ->
            manager.computeCanonicalDigestFromExecutor(exec)
        }

        // Зміна лише в chat_attachments
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("UPDATE chat_attachments SET fileSizeBytes = 999 WHERE id = 100")
            }
        }
        val digest2 = jdbcReader.readOnly(dbFile) { exec ->
            manager.computeCanonicalDigestFromExecutor(exec)
        }
        assertNotEquals(digest1, digest2)

        // Зміна лише в catalog_plants (isAiGenerated)
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("UPDATE catalog_plants SET isAiGenerated = 1 WHERE id = 'monstera'")
            }
        }
        val digest3 = jdbcReader.readOnly(dbFile) { exec ->
            manager.computeCanonicalDigestFromExecutor(exec)
        }
        assertNotEquals(digest2, digest3)
    }

    @Test
    fun verifyAndInspectSnapshot_rejectsMissingTable() {
        val dbFile = tempFolder.newFile("incomplete.db")
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.execute("PRAGMA user_version = 5")
                st.execute("CREATE TABLE plants (id INTEGER PRIMARY KEY, customName TEXT)")
            }
        }

        val manager = SqliteSnapshotManager(snapshotReader = jdbcReader)
        var failed = false
        try {
            manager.verifyAndInspectSnapshot(dbFile)
        } catch (e: BackupSnapshotException.CorruptedDatabase) {
            failed = true
            assertTrue(e.message!!.contains("відсутня обов'язкова таблиця"))
        }
        assertTrue(failed)
    }

    private fun createSchemaV5AndSeed(dbFile: File) {
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.execute("PRAGMA user_version = 5")
                st.execute(
                    """
                    CREATE TABLE catalog_plants (
                        id TEXT PRIMARY KEY NOT NULL,
                        nameUk TEXT NOT NULL,
                        nameLatin TEXT NOT NULL,
                        popularName TEXT NOT NULL,
                        difficulty TEXT NOT NULL,
                        light TEXT NOT NULL,
                        defaultCheckIntervalDays INTEGER NOT NULL,
                        soilType TEXT NOT NULL,
                        toxicToPets INTEGER NOT NULL,
                        isAiGenerated INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE care_pods (
                        id TEXT PRIMARY KEY NOT NULL,
                        plantSpeciesId TEXT NOT NULL,
                        category TEXT NOT NULL,
                        titleUk TEXT NOT NULL,
                        contentUk TEXT NOT NULL,
                        icon TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE plants (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        customName TEXT NOT NULL,
                        speciesId TEXT,
                        roomLocation TEXT NOT NULL,
                        lightLevel TEXT NOT NULL,
                        checkIntervalDays INTEGER NOT NULL,
                        lastWateredDate INTEGER,
                        nextCheckDate INTEGER NOT NULL,
                        photoUri TEXT,
                        isArchived INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        speciesName TEXT,
                        botanicalName TEXT,
                        description TEXT,
                        wateringAdvice TEXT,
                        soilType TEXT,
                        toxicityInfo TEXT,
                        aiConfidence TEXT,
                        isAiGenerated INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE care_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        plantId INTEGER NOT NULL,
                        eventType TEXT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        notes TEXT,
                        photoUri TEXT,
                        daysDelayed INTEGER
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE chat_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        plantId INTEGER NOT NULL,
                        role TEXT NOT NULL,
                        content TEXT NOT NULL,
                        status TEXT NOT NULL,
                        errorMessage TEXT,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE chat_attachments (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        messageId INTEGER NOT NULL,
                        filePath TEXT NOT NULL,
                        mimeType TEXT NOT NULL,
                        fileSizeBytes INTEGER NOT NULL,
                        width INTEGER NOT NULL,
                        height INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                st.executeUpdate(
                    "INSERT INTO catalog_plants VALUES ('monstera', 'Монстера', 'Monstera deliciosa', 'Монстера', 'EASY', 'INDIRECT', 7, 'Універсальний', 1, 0)"
                )
                st.executeUpdate(
                    "INSERT INTO care_pods VALUES ('pod_1', 'monstera', 'moisture_check', 'Полив', 'Перевірте ґрунт', 'water')"
                )
                st.executeUpdate(
                    "INSERT INTO plants VALUES (10, 'Моя Монстера', 'monstera', 'Вітальня', 'INDIRECT', 7, 1000, 2000, 'plants/p10.jpg', 0, 500, 'Монстера', 'Monstera', 'Опис', 'Помірно', 'Пухкий', NULL, 'HIGH', 1)"
                )
                st.executeUpdate(
                    "INSERT INTO care_events VALUES (20, 10, 'HEALTH_CHECK', 1500, 'Пляма на листку', 'plants/diag20.jpg', NULL)"
                )
                st.executeUpdate(
                    "INSERT INTO chat_messages VALUES (30, 10, 'USER', 'Що з листком?', 'SENT', NULL, 1600)"
                )
                st.executeUpdate(
                    "INSERT INTO chat_attachments VALUES (100, 30, 'chat_photos/plant_10/c1.jpg', 'image/jpeg', 512, 800, 600, 1600)"
                )
            }
        }
    }

    @Test
    fun emptyEmotionColumnsKeepTheDigestAndStoredEmotionChangesIt() {
        val dbFile = tempFolder.newFile("room_v7_test.db")
        createSchemaV5AndSeed(dbFile)
        val manager = SqliteSnapshotManager(snapshotReader = jdbcReader)
        fun digest() = jdbcReader.readOnly(dbFile) { manager.computeCanonicalDigestFromExecutor(it) }
        fun sql(statement: String) = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { it.executeUpdate(statement) }
        }
        val old = digest()
        sql("ALTER TABLE chat_messages ADD COLUMN emotion TEXT")
        sql("ALTER TABLE chat_messages ADD COLUMN confidence TEXT")
        assertEquals(old, digest())
        sql("UPDATE chat_messages SET emotion = 'CONCERNED'")
        assertNotEquals(old, digest())
    }
}
