package com.flowers.app.data.backup

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonSyntaxException

/**
 * Статистика об'єктів у резервній копії Flowers 2.0.
 */
data class BackupCounts(
    val catalogPlants: Int = 0,
    val carePods: Int = 0,
    val plants: Int = 0,
    val careEvents: Int = 0,
    val chatMessages: Int = 0,
    val chatAttachments: Int = 0,
    val photoFiles: Int = 0
)

/**
 * Маніфест резервного архіву (`backup_manifest.json`).
 * Містить версійність формату, версію Room БД, лічильники та SHA-256 контрольні суми файлів.
 */
data class BackupManifest(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val appVersionName: String,
    val dbVersion: Int = SUPPORTED_MAX_DB_VERSION,
    val createdAtEpochMs: Long,
    val isEncrypted: Boolean,
    val counts: BackupCounts = BackupCounts(),
    val checksumsSha256: Map<String, String> = emptyMap()
) {
    fun toJson(): String = GSON.toJson(this)

    fun validate(maxSupportedDbVersion: Int = SUPPORTED_MAX_DB_VERSION): Result<Unit> {
        if (formatVersion <= 0) {
            return Result.failure(
                BackupArchiveException.InvalidManifest("Некоректна версія формату архіву: $formatVersion")
            )
        }
        if (formatVersion > CURRENT_FORMAT_VERSION) {
            return Result.failure(
                BackupArchiveException.UnsupportedVersion(
                    "Формат резервної копії ($formatVersion) новіший за встановлену версію Flowers. Оновіть застосунок."
                )
            )
        }
        if (dbVersion < 1) {
            return Result.failure(
                BackupArchiveException.InvalidManifest("Некоректна версія бази даних у копії: $dbVersion")
            )
        }
        if (dbVersion > maxSupportedDbVersion) {
            return Result.failure(
                BackupArchiveException.UnsupportedVersion(
                    "Копію створено в новішій версії бази даних ($dbVersion > $maxSupportedDbVersion). Оновіть застосунок."
                )
            )
        }
        val safeAppVersion: String? = appVersionName
        if (safeAppVersion.isNullOrBlank()) {
            return Result.failure(
                BackupArchiveException.InvalidManifest("Порожня версія застосунку в маніфесті")
            )
        }
        if (createdAtEpochMs <= 0L) {
            return Result.failure(
                BackupArchiveException.InvalidManifest("Некоректна мітка часу створення копії")
            )
        }
        val safeCounts: BackupCounts? = counts
        if (safeCounts == null ||
            safeCounts.catalogPlants < 0 ||
            safeCounts.carePods < 0 ||
            safeCounts.plants < 0 ||
            safeCounts.careEvents < 0 ||
            safeCounts.chatMessages < 0 ||
            safeCounts.chatAttachments < 0 ||
            safeCounts.photoFiles < 0
        ) {
            return Result.failure(
                BackupArchiveException.InvalidManifest("Некоректні або відсутні лічильники в маніфесті")
            )
        }
        val safeChecksums: Map<String, String>? = checksumsSha256
        if (safeChecksums == null) {
            return Result.failure(
                BackupArchiveException.InvalidManifest("Відсутній перелік контрольних сум у маніфесті")
            )
        }
        if (!safeChecksums.containsKey(BackupArchiveManager.ENTRY_DATABASE)) {
            return Result.failure(
                BackupArchiveException.InvalidManifest(
                    "У резервній копії відсутня обов'язкова база даних (${BackupArchiveManager.ENTRY_DATABASE})"
                )
            )
        }
        if (!safeChecksums.containsKey(BackupArchiveManager.ENTRY_PREFERENCES)
        ) {
            return Result.failure(
                BackupArchiveException.InvalidManifest(
                    "У резервній копії відсутній обов'язковий файл налаштувань (${BackupArchiveManager.ENTRY_PREFERENCES})"
                )
            )
        }
        for ((path, hash) in safeChecksums) {
            val safePath: String? = path
            val safeHash: String? = hash
            if (safePath.isNullOrBlank() || !BackupArchiveManager.isAllowedArchiveDataEntry(safePath)) {
                return Result.failure(
                    BackupArchiveException.SecurityViolation("Неприпустимий шлях у маніфесті: $safePath")
                )
            }
            if (safeHash == null || !SHA256_HEX_REGEX.matches(safeHash)) {
                return Result.failure(
                    BackupArchiveException.InvalidManifest("Некоректна контрольна сума SHA-256 для $safePath")
                )
            }
        }
        return Result.success(Unit)
    }

    companion object {
        // 2 = копія містить плани відновлення Лії; копії без планів лишаються форматом 1,
        // щоб їх могли відновити й старіші версії застосунку.
        const val CURRENT_FORMAT_VERSION = 3
        const val PLANS_FORMAT_VERSION = 2
        const val BASE_FORMAT_VERSION = 1
        const val SUPPORTED_MAX_DB_VERSION = SqliteSnapshotManager.SUPPORTED_DB_VERSION
        const val MANIFEST_ENTRY_NAME = "backup_manifest.json"

        private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")
        private val GSON: Gson = GsonBuilder()
            .disableHtmlEscaping()
            .setPrettyPrinting()
            .create()

        fun fromJson(json: String): Result<BackupManifest> {
            return try {
                val parsed = GSON.fromJson(json, BackupManifest::class.java)
                    ?: return Result.failure(BackupArchiveException.InvalidManifest("Порожній маніфест копії"))
                Result.success(parsed)
            } catch (e: JsonSyntaxException) {
                Result.failure(BackupArchiveException.InvalidManifest("Пошкоджений JSON маніфесту", e))
            } catch (e: Exception) {
                Result.failure(BackupArchiveException.InvalidManifest("Помилка читання маніфесту: ${e.message}", e))
            }
        }
    }
}
