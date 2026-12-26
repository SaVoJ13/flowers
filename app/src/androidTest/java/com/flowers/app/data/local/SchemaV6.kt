package com.flowers.app.data.local

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory

/** A real version 6 database (statements copied from app/schemas, 6.json) with one plant and one chat reply. */
fun createV6Database(context: Context, name: String): SupportSQLiteOpenHelper {
    val config = SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(name)
        .callback(object : SupportSQLiteOpenHelper.Callback(6) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                V6_STATEMENTS.forEach(db::execSQL)
                db.execSQL(
                    "INSERT INTO plants (id, customName, roomLocation, lightLevel, checkIntervalDays, nextCheckDate, " +
                        "isArchived, createdAt, isAiGenerated) VALUES (1, 'Монстера', 'Вітальня', 'INDIRECT', 7, 1700600000000, 0, 1690000000000, 0)"
                )
                db.execSQL(
                    "INSERT INTO chat_messages (id, plantId, role, content, status, timestamp) " +
                        "VALUES (101, 1, 'MODEL', 'Перевірте вологість', 'SENT', 1700100000000)"
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        })
        .build()
    return FrameworkSQLiteOpenHelperFactory().create(config)
}

private val V6_STATEMENTS = listOf(
    "CREATE TABLE IF NOT EXISTS `plants` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `customName` TEXT NOT NULL, `speciesId` TEXT, `roomLocation` TEXT NOT NULL, `lightLevel` TEXT NOT NULL, `checkIntervalDays` INTEGER NOT NULL, `lastWateredDate` INTEGER, `nextCheckDate` INTEGER NOT NULL, `photoUri` TEXT, `isArchived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `speciesName` TEXT, `botanicalName` TEXT, `description` TEXT, `wateringAdvice` TEXT, `soilType` TEXT, `toxicityInfo` TEXT, `aiConfidence` TEXT, `isAiGenerated` INTEGER NOT NULL)",
    "CREATE TABLE IF NOT EXISTS `care_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `plantId` INTEGER NOT NULL, `eventType` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `notes` TEXT, `photoUri` TEXT, `daysDelayed` INTEGER, FOREIGN KEY(`plantId`) REFERENCES `plants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_care_events_plantId` ON `care_events` (`plantId`)",
    "CREATE INDEX IF NOT EXISTS `index_care_events_timestamp` ON `care_events` (`timestamp`)",
    "CREATE TABLE IF NOT EXISTS `catalog_plants` (`id` TEXT NOT NULL, `nameUk` TEXT NOT NULL, `nameLatin` TEXT NOT NULL, `popularName` TEXT NOT NULL, `difficulty` TEXT NOT NULL, `light` TEXT NOT NULL, `defaultCheckIntervalDays` INTEGER NOT NULL, `soilType` TEXT NOT NULL, `toxicToPets` INTEGER NOT NULL, `isAiGenerated` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `care_pods` (`id` TEXT NOT NULL, `plantSpeciesId` TEXT NOT NULL, `category` TEXT NOT NULL, `titleUk` TEXT NOT NULL, `contentUk` TEXT NOT NULL, `icon` TEXT NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `chat_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `plantId` INTEGER NOT NULL, `role` TEXT NOT NULL, `content` TEXT NOT NULL, `status` TEXT NOT NULL, `errorMessage` TEXT, `timestamp` INTEGER NOT NULL, FOREIGN KEY(`plantId`) REFERENCES `plants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_chat_messages_plantId_timestamp` ON `chat_messages` (`plantId`, `timestamp`)",
    "CREATE TABLE IF NOT EXISTS `chat_attachments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `messageId` INTEGER NOT NULL, `filePath` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `fileSizeBytes` INTEGER NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`messageId`) REFERENCES `chat_messages`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_chat_attachments_messageId` ON `chat_attachments` (`messageId`)",
    "CREATE TABLE IF NOT EXISTS `lia_conversation_messages` (`id` TEXT NOT NULL, `conversationId` TEXT NOT NULL, `role` TEXT NOT NULL, `content` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE INDEX IF NOT EXISTS `index_lia_conversation_messages_conversationId` ON `lia_conversation_messages` (`conversationId`)",
    "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
    "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'cc0cf9eb637cf9f1cfc0cfbc26579327')",
)
