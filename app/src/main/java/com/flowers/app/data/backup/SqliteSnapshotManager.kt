package com.flowers.app.data.backup

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import androidx.sqlite.db.SupportSQLiteDatabase
import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.image.PhotoScope
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest

/**
 * Посилання на фотографію, витягнуте зі знімка бази даних.
 */
data class DbPhotoReference(
    val rawPath: String,
    val scope: PhotoScope,
    val plantId: Long? = null
)

/**
 * Результат зняття або перевірки SQLite snapshot Room v5.
 */
data class SqliteSnapshotInfo(
    val snapshotFile: File,
    val dbVersion: Int,
    val counts: BackupCounts,
    val photoReferences: List<DbPhotoReference>
)

/**
 * Типізовані помилки зняття, перевірки та відновлення SQLite snapshot.
 */
sealed class BackupSnapshotException(message: String, cause: Throwable? = null) :
    Exception(message, cause) {
    class ConsistencyFailure(message: String, cause: Throwable? = null) :
        BackupSnapshotException(message, cause)

    class CorruptedDatabase(message: String, cause: Throwable? = null) :
        BackupSnapshotException(message, cause)

    class UnsupportedSchema(message: String) :
        BackupSnapshotException(message)

    class SecurityViolation(message: String) :
        BackupSnapshotException(message)
}

/**
 * Абстракція read-only доступу до окремого файлу SQLite-знімка для можливості
 * як реальної Android-перевірки (`SQLiteDatabase.OPEN_READONLY`), так і JVM-тестування.
 */
interface SqliteSnapshotReader {
    fun <T> readOnly(dbFile: File, block: (SqliteCursorExecutor) -> T): T
}

interface SqliteCursorExecutor {
    fun rawQuery(sql: String, args: Array<String> = emptyArray()): List<List<Any?>>
}

object AndroidSqliteSnapshotReader : SqliteSnapshotReader {
    override fun <T> readOnly(dbFile: File, block: (SqliteCursorExecutor) -> T): T {
        val db = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        return try {
            block(object : SqliteCursorExecutor {
                override fun rawQuery(sql: String, args: Array<String>): List<List<Any?>> {
                    val rows = ArrayList<List<Any?>>()
                    db.rawQuery(sql, args).use { cursor ->
                        val colCount = cursor.columnCount
                        while (cursor.moveToNext()) {
                            val row = ArrayList<Any?>(colCount)
                            for (i in 0 until colCount) {
                                row.add(readCursorValue(cursor, i))
                            }
                            rows.add(row)
                        }
                    }
                    return rows
                }
            })
        } finally {
            db.close()
        }
    }

    private fun readCursorValue(cursor: Cursor, index: Int): Any? {
        return when (cursor.getType(index)) {
            Cursor.FIELD_TYPE_NULL -> null
            Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
            Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index)
            Cursor.FIELD_TYPE_STRING -> cursor.getString(index)
            Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(index)
            else -> cursor.getString(index)
        }
    }
}

/**
 * Менеджер узгоджених знімків і транзакційного відновлення Room v5 (усі 6 таблиць).
 *
 * Реалізує API-адаптивний протокол (Architecture v1.2, P1-1):
 * - Android API 30+ (SQLite >= 3.27): `VACUUM INTO '<snapshotPath>'` без зупинки Flow-читачів.
 * - Android API 26–29 (SQLite < 3.27): позатранзакційний `PRAGMA wal_checkpoint(TRUNCATE)` (`busy == 0`)
 *   + `BEGIN EXCLUSIVE` + перевірка порожнього `-wal` + потокове копіювання з `fsync`.
 * - Обов'язкова пост-перевірка `PRAGMA integrity_check == "ok"`, версії схеми та всіх 6 таблиць.
 * - Канонічний SHA-256 зріз усіх 6 таблиць (`computeCanonicalDigestSha256`) для однозначного
 *   розпізнавання стану `COMMIT` у `RecoveryJournal` (`DB_COMMITTING`).
 */
class SqliteSnapshotManager(
    private val snapshotReader: SqliteSnapshotReader = AndroidSqliteSnapshotReader,
    private val apiLevel: Int = Build.VERSION.SDK_INT
) {

    /**
     * Знімає консистентний snapshot живої бази [liveDb] у [snapshotFile].
     * Має викликатися під `BackupRestoreLock`.
     */
    suspend fun createConsistentSnapshot(
        liveDb: SupportSQLiteDatabase,
        liveDbFile: File,
        snapshotFile: File
    ): SqliteSnapshotInfo {
        validateSnapshotDestination(snapshotFile)

        if (apiLevel >= Build.VERSION_CODES.R) {
            val escapedPath = snapshotFile.absolutePath.replace("'", "''")
            liveDb.execSQL("VACUUM INTO '$escapedPath'")
        } else {
            createSnapshotPreApi30(liveDb, liveDbFile, snapshotFile)
        }

        return verifyAndInspectSnapshot(snapshotFile, maxSupportedDbVersion = SUPPORTED_DB_VERSION)
    }

    private suspend fun createSnapshotPreApi30(
        liveDb: SupportSQLiteDatabase,
        liveDbFile: File,
        snapshotFile: File
    ) {
        val walFile = File("${liveDbFile.absolutePath}-wal")
        var copied = false

        for (attempt in 1..MAX_CHECKPOINT_ATTEMPTS) {
            val busy = queryCheckpointBusy(liveDb)
            if (busy != 0) {
                if (attempt < MAX_CHECKPOINT_ATTEMPTS) {
                    delay(CHECKPOINT_RETRY_DELAY_MS)
                    continue
                }
                throw BackupSnapshotException.ConsistencyFailure(
                    "Не вдалося виконати PRAGMA wal_checkpoint(TRUNCATE): SQLite busy=$busy"
                )
            }

            liveDb.beginTransaction()
            try {
                val walLen = if (walFile.exists()) walFile.length() else 0L
                if (walLen > 0L) {
                    // Між checkpoint та BEGIN EXCLUSIVE встиг вклинитися запис — повторюємо
                    continue
                }
                if (!liveDbFile.exists() || !liveDbFile.isFile) {
                    throw BackupSnapshotException.CorruptedDatabase(
                        "Файл живої бази даних не знайдено: ${liveDbFile.absolutePath}"
                    )
                }
                copyFileWithSync(liveDbFile, snapshotFile)
                copied = true
                break
            } finally {
                liveDb.endTransaction()
            }
        }

        if (!copied) {
            throw BackupSnapshotException.ConsistencyFailure(
                "Не вдалося зафіксувати порожній WAL після $MAX_CHECKPOINT_ATTEMPTS спроб"
            )
        }
    }

    private fun queryCheckpointBusy(liveDb: SupportSQLiteDatabase): Int {
        return liveDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 1
        }
    }

    /**
     * Перевіряє цілісність [snapshotFile], версію схеми, наявність усіх 6 таблиць
     * та збирає лічильники й посилання на фотографії.
     */
    fun verifyAndInspectSnapshot(
        snapshotFile: File,
        minSupportedDbVersion: Int = MIN_SUPPORTED_DB_VERSION,
        maxSupportedDbVersion: Int = SUPPORTED_DB_VERSION
    ): SqliteSnapshotInfo {
        if (!snapshotFile.exists() || !snapshotFile.isFile || snapshotFile.length() == 0L) {
            throw BackupSnapshotException.CorruptedDatabase(
                "Файл snapshot бази даних відсутній або порожній: ${snapshotFile.name}"
            )
        }
        if (Files.isSymbolicLink(snapshotFile.toPath())) {
            throw BackupSnapshotException.SecurityViolation(
                "Файл snapshot бази даних є символічним посиланням"
            )
        }

        return snapshotReader.readOnly(snapshotFile) { exec ->
            val integrityRows = exec.rawQuery("PRAGMA integrity_check")
            val integrityResult = integrityRows.firstOrNull()?.firstOrNull()?.toString()
            if (integrityResult != "ok") {
                throw BackupSnapshotException.CorruptedDatabase(
                    "Перевірка цілісності SQLite не пройдена: $integrityResult"
                )
            }

            val versionRows = exec.rawQuery("PRAGMA user_version")
            val dbVersion = (versionRows.firstOrNull()?.firstOrNull() as? Number)?.toInt() ?: 0
            if (dbVersion < 1) {
                throw BackupSnapshotException.CorruptedDatabase("Некоректна версія бази даних: $dbVersion")
            }
            if (dbVersion < minSupportedDbVersion) {
                throw BackupSnapshotException.UnsupportedSchema(
                    "Версія бази даних у копії ($dbVersion) застаріла і не підтримується (потрібна версія $minSupportedDbVersion)"
                )
            }
            if (dbVersion > maxSupportedDbVersion) {
                throw BackupSnapshotException.UnsupportedSchema(
                    "Версія бази даних у копії ($dbVersion) новіша за підтримувану ($maxSupportedDbVersion)"
                )
            }

            val existingTables = exec.rawQuery(
                "SELECT name FROM sqlite_master WHERE type = 'table'"
            ).mapNotNull { it.firstOrNull()?.toString() }.toSet()

            val requiredTables = if (dbVersion >= 6) ALL_TABLES + TABLE_LIA_CONVERSATION_MESSAGES else ALL_TABLES
            for (requiredTable in requiredTables) {
                if (!existingTables.contains(requiredTable)) {
                    throw BackupSnapshotException.CorruptedDatabase(
                        "У знімку бази даних відсутня обов'язкова таблиця: $requiredTable"
                    )
                }
            }

            val counts = BackupCounts(
                catalogPlants = countTable(exec, TABLE_CATALOG_PLANTS),
                carePods = countTable(exec, TABLE_CARE_PODS),
                plants = countTable(exec, TABLE_PLANTS),
                careEvents = countTable(exec, TABLE_CARE_EVENTS),
                chatMessages = countTable(exec, TABLE_CHAT_MESSAGES),
                chatAttachments = countTable(exec, TABLE_CHAT_ATTACHMENTS)
            )

            val photoRefs = collectPhotoReferences(exec)
            SqliteSnapshotInfo(
                snapshotFile = snapshotFile,
                dbVersion = dbVersion,
                counts = counts,
                photoReferences = photoRefs
            )
        }
    }

    private fun countTable(exec: SqliteCursorExecutor, tableName: String): Int {
        val rows = exec.rawQuery("SELECT COUNT(*) FROM $tableName")
        return (rows.firstOrNull()?.firstOrNull() as? Number)?.toInt() ?: 0
    }

    private fun collectPhotoReferences(exec: SqliteCursorExecutor): List<DbPhotoReference> {
        val refs = ArrayList<DbPhotoReference>()

        exec.rawQuery("SELECT photoUri FROM plants WHERE photoUri IS NOT NULL AND photoUri != ''")
            .forEach { row ->
                row.firstOrNull()?.toString()?.let { path ->
                    refs.add(DbPhotoReference(rawPath = path, scope = PhotoScope.PLANT_OR_DIAGNOSIS))
                }
            }

        exec.rawQuery("SELECT photoUri FROM care_events WHERE photoUri IS NOT NULL AND photoUri != ''")
            .forEach { row ->
                row.firstOrNull()?.toString()?.let { path ->
                    refs.add(DbPhotoReference(rawPath = path, scope = PhotoScope.PLANT_OR_DIAGNOSIS))
                }
            }

        exec.rawQuery(
            """
            SELECT ca.filePath, cm.plantId
            FROM chat_attachments ca
            INNER JOIN chat_messages cm ON ca.messageId = cm.id
            WHERE ca.filePath IS NOT NULL AND ca.filePath != ''
            """.trimIndent()
        ).forEach { row ->
            val path = row.getOrNull(0)?.toString()
            val plantId = (row.getOrNull(1) as? Number)?.toLong()
            if (path != null && plantId != null) {
                refs.add(
                    DbPhotoReference(
                        rawPath = path,
                        scope = PhotoScope.CHAT,
                        plantId = plantId
                    )
                )
            }
        }

        return refs
    }

    /**
     * Обчислює детермінований канонічний SHA-256 зріз усіх 6 таблиць живої бази даних [liveDb].
     */
    fun computeLiveCanonicalDigestSha256(liveDb: SupportSQLiteDatabase): String {
        val exec = object : SqliteCursorExecutor {
            override fun rawQuery(sql: String, args: Array<String>): List<List<Any?>> {
                val rows = ArrayList<List<Any?>>()
                liveDb.query(sql, args).use { cursor ->
                    val colCount = cursor.columnCount
                    while (cursor.moveToNext()) {
                        val row = ArrayList<Any?>(colCount)
                        for (i in 0 until colCount) {
                            val value = when (cursor.getType(i)) {
                                Cursor.FIELD_TYPE_NULL -> null
                                Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                                Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(i)
                                Cursor.FIELD_TYPE_STRING -> cursor.getString(i)
                                Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(i)
                                else -> cursor.getString(i)
                            }
                            row.add(value)
                        }
                        rows.add(row)
                    }
                }
                return rows
            }
        }
        return computeCanonicalDigestFromExecutor(exec)
    }

    /**
     * Обчислює канонічний SHA-256 зріз усіх 6 таблиць безпосередньо з довільного [SqliteCursorExecutor].
     */
    fun computeCanonicalDigestFromExecutor(exec: SqliteCursorExecutor): String {
        val data = readAllTables(exec)
        return computeCanonicalDigestFromData(data)
    }

    /**
     * Транзакційно відновлює всі 6 таблиць зі [stagingDbFile] у живу [liveDb] зі збереженням ID та зв'язків.
     *
     * @param resolver використовується для нормалізації шляхів фотографій у відносний формат і блокування Traversal.
     * @param onBeforeCommit викликається після обчислення `preRestoreDigestSha256` та `expectedRestoreDigestSha256`,
     *   але ДО входу в транзакцію, щоб записати `DB_COMMITTING` у `RecoveryJournal`.
     */
    fun restoreFromStagingDatabase(
        liveDb: SupportSQLiteDatabase,
        stagingDbFile: File,
        resolver: AppPhotoPathResolver,
        onBeforeCommit: (preRestoreDigestSha256: String, expectedRestoreDigestSha256: String) -> Unit
    ): BackupCounts {
        verifyAndInspectSnapshot(stagingDbFile, maxSupportedDbVersion = SUPPORTED_DB_VERSION)

        val rawStaged = snapshotReader.readOnly(stagingDbFile) { exec ->
            readAllTables(exec)
        }
        val normalizedStaged = normalizeStagedPhotoPaths(rawStaged, resolver)

        val preRestoreDigest = computeLiveCanonicalDigestSha256(liveDb)
        val expectedRestoreDigest = computeCanonicalDigestFromData(normalizedStaged)

        onBeforeCommit(preRestoreDigest, expectedRestoreDigest)

        liveDb.beginTransaction()
        try {
            val hasLiaMessages = liveDb.query(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = '$TABLE_LIA_CONVERSATION_MESSAGES'"
            ).use { it.moveToFirst() }
            if (hasLiaMessages) {
                liveDb.execSQL("DELETE FROM $TABLE_LIA_CONVERSATION_MESSAGES")
                for (row in normalizedStaged.liaConversationMessages) {
                    liveDb.execSQL(
                        "INSERT INTO $TABLE_LIA_CONVERSATION_MESSAGES (id, conversationId, role, content, timestamp) VALUES (?, ?, ?, ?, ?)",
                        row.toTypedArray()
                    )
                }
            } else {
                check(normalizedStaged.liaConversationMessages.isEmpty())
            }
            // Видалення в зворотному FK-порядку
            liveDb.execSQL("DELETE FROM $TABLE_CHAT_ATTACHMENTS")
            liveDb.execSQL("DELETE FROM $TABLE_CHAT_MESSAGES")
            liveDb.execSQL("DELETE FROM $TABLE_CARE_EVENTS")
            liveDb.execSQL("DELETE FROM $TABLE_PLANTS")
            liveDb.execSQL("DELETE FROM $TABLE_CARE_PODS")
            liveDb.execSQL("DELETE FROM $TABLE_CATALOG_PLANTS")

            // Вставка в прямому FK-порядку зі збереженням оригінальних ID
            insertCatalogPlants(liveDb, normalizedStaged.catalogPlants)
            insertCarePods(liveDb, normalizedStaged.carePods)
            insertPlants(liveDb, normalizedStaged.plants)
            insertCareEvents(liveDb, normalizedStaged.careEvents)
            insertChatMessages(liveDb, normalizedStaged.chatMessages)
            insertChatAttachments(liveDb, normalizedStaged.chatAttachments)

            // Оновлення sqlite_sequence для AUTOINCREMENT таблиць
            updateSqliteSequence(liveDb, normalizedStaged)

            // Перевірка зовнішніх ключів перед COMMIT
            liveDb.query("PRAGMA foreign_key_check").use { fkCursor ->
                if (fkCursor.moveToFirst()) {
                    throw BackupSnapshotException.CorruptedDatabase(
                        "Порушення цілісності зовнішніх ключів (PRAGMA foreign_key_check) після відновлення"
                    )
                }
            }

            liveDb.setTransactionSuccessful()
        } finally {
            liveDb.endTransaction()
        }

        return BackupCounts(
            catalogPlants = normalizedStaged.catalogPlants.size,
            carePods = normalizedStaged.carePods.size,
            plants = normalizedStaged.plants.size,
            careEvents = normalizedStaged.careEvents.size,
            chatMessages = normalizedStaged.chatMessages.size,
            chatAttachments = normalizedStaged.chatAttachments.size
        )
    }

    private fun readAllTables(exec: SqliteCursorExecutor): StagedDatabaseData {
        val catalogPlants = exec.rawQuery(
            """
            SELECT id, nameUk, nameLatin, popularName, difficulty, light,
                   defaultCheckIntervalDays, soilType, toxicToPets, isAiGenerated
            FROM catalog_plants
            ORDER BY id ASC
            """.trimIndent()
        )
        val carePods = exec.rawQuery(
            """
            SELECT id, plantSpeciesId, category, titleUk, contentUk, icon
            FROM care_pods
            ORDER BY id ASC
            """.trimIndent()
        )
        val plants = exec.rawQuery(
            """
            SELECT id, customName, speciesId, roomLocation, lightLevel, checkIntervalDays,
                   lastWateredDate, nextCheckDate, photoUri, isArchived, createdAt,
                   speciesName, botanicalName, description, wateringAdvice, soilType,
                   toxicityInfo, aiConfidence, isAiGenerated
            FROM plants
            ORDER BY id ASC
            """.trimIndent()
        )
        val careEvents = exec.rawQuery(
            """
            SELECT id, plantId, eventType, timestamp, notes, photoUri, daysDelayed
            FROM care_events
            ORDER BY id ASC
            """.trimIndent()
        )
        // Копії версій 5–6 не мають емоції: читаємо їх як NULL.
        val emotionColumns = if (exec.rawQuery("PRAGMA table_info($TABLE_CHAT_MESSAGES)").any { it.getOrNull(1) == "emotion" }) {
            "emotion, confidence"
        } else {
            "NULL AS emotion, NULL AS confidence"
        }
        val chatMessages = exec.rawQuery(
            """
            SELECT id, plantId, role, content, status, errorMessage, timestamp, $emotionColumns
            FROM chat_messages
            ORDER BY id ASC
            """.trimIndent()
        )
        val chatAttachments = exec.rawQuery(
            """
            SELECT id, messageId, filePath, mimeType, fileSizeBytes, width, height, createdAt
            FROM chat_attachments
            ORDER BY id ASC
            """.trimIndent()
        )
        return StagedDatabaseData(
            catalogPlants = catalogPlants,
            carePods = carePods,
            plants = plants,
            careEvents = careEvents,
            chatMessages = chatMessages,
            chatAttachments = chatAttachments,
            liaConversationMessages = if (exec.rawQuery(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = '$TABLE_LIA_CONVERSATION_MESSAGES'"
                ).isNotEmpty()
            ) {
                exec.rawQuery(
                    "SELECT id, conversationId, role, content, timestamp FROM $TABLE_LIA_CONVERSATION_MESSAGES ORDER BY id"
                )
            } else emptyList()
        )
    }

    private fun normalizeStagedPhotoPaths(
        data: StagedDatabaseData,
        resolver: AppPhotoPathResolver
    ): StagedDatabaseData {
        val messageIdToPlantId = HashMap<Long, Long>(data.chatMessages.size)
        for (msg in data.chatMessages) {
            val id = (msg[0] as Number).toLong()
            val plantId = (msg[1] as Number).toLong()
            messageIdToPlantId[id] = plantId
        }

        val normalizedPlants = data.plants.map { row ->
            val mutable = row.toMutableList()
            val rawPhoto = mutable[8]?.toString()
            if (!rawPhoto.isNullOrBlank()) {
                if (rawPhoto.trim().startsWith("content://", ignoreCase = true)) {
                    // Історичні content:// URI не належать до локального сховища й не можуть бути перенесені;
                    // безпечно очищуємо в null, щоб не блокувати відновлення решти колекції.
                    mutable[8] = null
                } else {
                    val rel = resolver.toRelativePath(rawPhoto, PhotoScope.PLANT_OR_DIAGNOSIS)
                        ?: throw BackupSnapshotException.SecurityViolation(
                            "Неприпустимий шлях фото рослини у резервній копії: $rawPhoto"
                        )
                    mutable[8] = rel
                }
            } else {
                mutable[8] = null
            }
            mutable
        }

        val normalizedCareEvents = data.careEvents.map { row ->
            val mutable = row.toMutableList()
            val rawPhoto = mutable[5]?.toString()
            if (!rawPhoto.isNullOrBlank()) {
                if (rawPhoto.trim().startsWith("content://", ignoreCase = true)) {
                    mutable[5] = null
                } else {
                    val rel = resolver.toRelativePath(rawPhoto, PhotoScope.PLANT_OR_DIAGNOSIS)
                        ?: throw BackupSnapshotException.SecurityViolation(
                            "Неприпустимий шлях фото події догляду у резервній копії: $rawPhoto"
                        )
                    mutable[5] = rel
                }
            } else {
                mutable[5] = null
            }
            mutable
        }

        val normalizedAttachments = data.chatAttachments.mapNotNull { row ->
            val mutable = row.toMutableList()
            val messageId = (mutable[1] as Number).toLong()
            val plantId = messageIdToPlantId[messageId]
                ?: throw BackupSnapshotException.CorruptedDatabase(
                    "Вкладення чату посилається на неіснуюче повідомлення messageId=$messageId"
                )
            val rawPath = mutable[2]?.toString().orEmpty()
            if (rawPath.trim().startsWith("content://", ignoreCase = true)) {
                // Історичні content:// URI не належать до локального сховища й не можуть бути перенесені;
                // оскільки filePath NOT NULL у Room v5, безпечно пропускаємо рядок без блокування Restore.
                null
            } else {
                val rel = resolver.toRelativePath(rawPath, PhotoScope.CHAT, expectedPlantId = plantId)
                    ?: throw BackupSnapshotException.SecurityViolation(
                        "Неприпустимий шлях вкладення чату у резервній копії: $rawPath"
                    )
                mutable[2] = rel
                mutable
            }
        }

        return data.copy(
            plants = normalizedPlants,
            careEvents = normalizedCareEvents,
            chatAttachments = normalizedAttachments
        )
    }

    internal fun computeCanonicalDigestFromData(data: StagedDatabaseData): String {
        val digest = MessageDigest.getInstance("SHA-256")
        hashTable(digest, TABLE_CATALOG_PLANTS, data.catalogPlants)
        hashTable(digest, TABLE_CARE_PODS, data.carePods)
        hashTable(digest, TABLE_PLANTS, data.plants)
        hashTable(digest, TABLE_CARE_EVENTS, data.careEvents)
        // Порожні нові стовпці не входять у зріз: журнал відновлення, записаний до v7, лишається чинним.
        hashTable(digest, TABLE_CHAT_MESSAGES, data.chatMessages.map { row ->
            if (row.drop(CHAT_MESSAGE_V6_COLUMNS).all { it == null }) row.take(CHAT_MESSAGE_V6_COLUMNS) else row
        })
        hashTable(digest, TABLE_CHAT_ATTACHMENTS, data.chatAttachments)
        if (data.liaConversationMessages.isNotEmpty()) {
            hashTable(digest, TABLE_LIA_CONVERSATION_MESSAGES, data.liaConversationMessages)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun hashTable(
        digest: MessageDigest,
        tableName: String,
        rows: List<List<Any?>>
    ) {
        updateUtf8(digest, tableName)
        updateInt(digest, rows.size)
        for (row in rows) {
            digest.update(0x1E) // record separator
            for (col in row) {
                if (col == null) {
                    digest.update(0x00)
                } else {
                    digest.update(0x01)
                    when (col) {
                        is ByteArray -> {
                            updateInt(digest, col.size)
                            digest.update(col)
                        }
                        is Number -> updateUtf8(digest, col.toString())
                        else -> updateUtf8(digest, col.toString())
                    }
                }
            }
        }
    }

    private fun updateUtf8(digest: MessageDigest, text: String) {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        updateInt(digest, bytes.size)
        digest.update(bytes)
    }

    private fun updateInt(digest: MessageDigest, value: Int) {
        val buf = ByteBuffer.allocate(4).putInt(value).array()
        digest.update(buf)
    }

    private fun insertCatalogPlants(db: SupportSQLiteDatabase, rows: List<List<Any?>>) {
        for (r in rows) {
            val cv = ContentValues().apply {
                put("id", r[0].toString())
                put("nameUk", r[1].toString())
                put("nameLatin", r[2].toString())
                put("popularName", r[3].toString())
                put("difficulty", r[4].toString())
                put("light", r[5].toString())
                put("defaultCheckIntervalDays", (r[6] as Number).toInt())
                put("soilType", r[7].toString())
                put("toxicToPets", (r[8] as Number).toInt())
                put("isAiGenerated", (r[9] as Number).toInt())
            }
            db.insert(TABLE_CATALOG_PLANTS, SQLiteDatabase.CONFLICT_ABORT, cv)
        }
    }

    private fun insertCarePods(db: SupportSQLiteDatabase, rows: List<List<Any?>>) {
        for (r in rows) {
            val cv = ContentValues().apply {
                put("id", r[0].toString())
                put("plantSpeciesId", r[1].toString())
                put("category", r[2].toString())
                put("titleUk", r[3].toString())
                put("contentUk", r[4].toString())
                put("icon", r[5].toString())
            }
            db.insert(TABLE_CARE_PODS, SQLiteDatabase.CONFLICT_ABORT, cv)
        }
    }

    private fun insertPlants(db: SupportSQLiteDatabase, rows: List<List<Any?>>) {
        for (r in rows) {
            val cv = ContentValues().apply {
                put("id", (r[0] as Number).toLong())
                put("customName", r[1].toString())
                putNullableString(this, "speciesId", r[2])
                put("roomLocation", r[3].toString())
                put("lightLevel", r[4].toString())
                put("checkIntervalDays", (r[5] as Number).toInt())
                putNullableLong(this, "lastWateredDate", r[6])
                put("nextCheckDate", (r[7] as Number).toLong())
                putNullableString(this, "photoUri", r[8])
                put("isArchived", (r[9] as Number).toInt())
                put("createdAt", (r[10] as Number).toLong())
                putNullableString(this, "speciesName", r[11])
                putNullableString(this, "botanicalName", r[12])
                putNullableString(this, "description", r[13])
                putNullableString(this, "wateringAdvice", r[14])
                putNullableString(this, "soilType", r[15])
                putNullableString(this, "toxicityInfo", r[16])
                putNullableString(this, "aiConfidence", r[17])
                put("isAiGenerated", (r[18] as Number).toInt())
            }
            db.insert(TABLE_PLANTS, SQLiteDatabase.CONFLICT_ABORT, cv)
        }
    }

    private fun insertCareEvents(db: SupportSQLiteDatabase, rows: List<List<Any?>>) {
        for (r in rows) {
            val cv = ContentValues().apply {
                put("id", (r[0] as Number).toLong())
                put("plantId", (r[1] as Number).toLong())
                put("eventType", r[2].toString())
                put("timestamp", (r[3] as Number).toLong())
                putNullableString(this, "notes", r[4])
                putNullableString(this, "photoUri", r[5])
                putNullableInt(this, "daysDelayed", r[6])
            }
            db.insert(TABLE_CARE_EVENTS, SQLiteDatabase.CONFLICT_ABORT, cv)
        }
    }

    private fun insertChatMessages(db: SupportSQLiteDatabase, rows: List<List<Any?>>) {
        for (r in rows) {
            val cv = ContentValues().apply {
                put("id", (r[0] as Number).toLong())
                put("plantId", (r[1] as Number).toLong())
                put("role", r[2].toString())
                put("content", r[3].toString())
                put("status", r[4].toString())
                putNullableString(this, "errorMessage", r[5])
                put("timestamp", (r[6] as Number).toLong())
                putNullableString(this, "emotion", r.getOrNull(7))
                putNullableString(this, "confidence", r.getOrNull(8))
            }
            db.insert(TABLE_CHAT_MESSAGES, SQLiteDatabase.CONFLICT_ABORT, cv)
        }
    }

    private fun insertChatAttachments(db: SupportSQLiteDatabase, rows: List<List<Any?>>) {
        for (r in rows) {
            val cv = ContentValues().apply {
                put("id", (r[0] as Number).toLong())
                put("messageId", (r[1] as Number).toLong())
                put("filePath", r[2].toString())
                put("mimeType", r[3].toString())
                put("fileSizeBytes", (r[4] as Number).toLong())
                put("width", (r[5] as Number).toInt())
                put("height", (r[6] as Number).toInt())
                put("createdAt", (r[7] as Number).toLong())
            }
            db.insert(TABLE_CHAT_ATTACHMENTS, SQLiteDatabase.CONFLICT_ABORT, cv)
        }
    }

    private fun updateSqliteSequence(db: SupportSQLiteDatabase, data: StagedDatabaseData) {
        val hasSeqTable = db.query(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'sqlite_sequence'"
        ).use { it.moveToFirst() }
        if (!hasSeqTable) return

        val maxIds = listOf(
            TABLE_PLANTS to data.plants.maxOfOrNull { (it[0] as Number).toLong() },
            TABLE_CARE_EVENTS to data.careEvents.maxOfOrNull { (it[0] as Number).toLong() },
            TABLE_CHAT_MESSAGES to data.chatMessages.maxOfOrNull { (it[0] as Number).toLong() },
            TABLE_CHAT_ATTACHMENTS to data.chatAttachments.maxOfOrNull { (it[0] as Number).toLong() }
        )

        for ((table, maxId) in maxIds) {
            db.execSQL("DELETE FROM sqlite_sequence WHERE name = ?", arrayOf(table))
            if (maxId != null && maxId > 0L) {
                db.execSQL(
                    "INSERT INTO sqlite_sequence(name, seq) VALUES (?, ?)",
                    arrayOf(table, maxId)
                )
            }
        }
    }

    private fun putNullableString(cv: ContentValues, key: String, value: Any?) {
        if (value == null) cv.putNull(key) else cv.put(key, value.toString())
    }

    private fun putNullableLong(cv: ContentValues, key: String, value: Any?) {
        if (value == null) cv.putNull(key) else cv.put(key, (value as Number).toLong())
    }

    private fun putNullableInt(cv: ContentValues, key: String, value: Any?) {
        if (value == null) cv.putNull(key) else cv.put(key, (value as Number).toInt())
    }

    private fun validateSnapshotDestination(snapshotFile: File) {
        val path = snapshotFile.absolutePath
        if (path.contains('\u0000')) {
            throw BackupSnapshotException.SecurityViolation("Шлях snapshot містить null-байт")
        }
        if (Files.isSymbolicLink(snapshotFile.toPath())) {
            throw BackupSnapshotException.SecurityViolation("Цільовий файл snapshot є символічним посиланням")
        }
        val parent = snapshotFile.parentFile
        if (parent == null || Files.isSymbolicLink(parent.toPath())) {
            throw BackupSnapshotException.SecurityViolation("Батьківський каталог snapshot некоректний або symlink")
        }
        if (!parent.exists() && !parent.mkdirs()) {
            throw BackupSnapshotException.ConsistencyFailure("Неможливо створити каталог для snapshot")
        }
        if (snapshotFile.exists()) {
            throw BackupSnapshotException.SecurityViolation(
                "Файл snapshot вже існує (повторне використання заборонено): ${snapshotFile.name}"
            )
        }
    }

    private fun copyFileWithSync(src: File, dst: File) {
        val buffer = ByteArray(COPY_BUFFER_SIZE)
        FileInputStream(src).use { input ->
            FileOutputStream(dst).use { output ->
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                }
                output.flush()
                output.fd.sync()
            }
        }
    }

    internal data class StagedDatabaseData(
        val catalogPlants: List<List<Any?>>,
        val carePods: List<List<Any?>>,
        val plants: List<List<Any?>>,
        val careEvents: List<List<Any?>>,
        val chatMessages: List<List<Any?>>,
        val chatAttachments: List<List<Any?>>,
        val liaConversationMessages: List<List<Any?>> = emptyList()
    )

    companion object {
        const val MIN_SUPPORTED_DB_VERSION = 5
        const val SUPPORTED_DB_VERSION = 7
        private const val CHAT_MESSAGE_V6_COLUMNS = 7
        private const val COPY_BUFFER_SIZE = 32 * 1024
        private const val MAX_CHECKPOINT_ATTEMPTS = 5
        private const val CHECKPOINT_RETRY_DELAY_MS = 50L

        const val TABLE_CATALOG_PLANTS = "catalog_plants"
        const val TABLE_CARE_PODS = "care_pods"
        const val TABLE_PLANTS = "plants"
        const val TABLE_CARE_EVENTS = "care_events"
        const val TABLE_CHAT_MESSAGES = "chat_messages"
        const val TABLE_CHAT_ATTACHMENTS = "chat_attachments"
        private const val TABLE_LIA_CONVERSATION_MESSAGES = "lia_conversation_messages"

        val ALL_TABLES = listOf(
            TABLE_CATALOG_PLANTS,
            TABLE_CARE_PODS,
            TABLE_PLANTS,
            TABLE_CARE_EVENTS,
            TABLE_CHAT_MESSAGES,
            TABLE_CHAT_ATTACHMENTS
        )
    }
}
