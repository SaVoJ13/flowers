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
        if (appVersionName.isBlank()) {
            return Result.failure(
                BackupArchiveException.InvalidManifest("Порожня версія застосунку в маніфесті")
            )
        }
        if (createdAtEpochMs <= 0L) {
            return Result.failure(
                BackupArchiveException.InvalidManifest("Некоректна мітка часу створення копії")
            )
        }
        if (counts.catalogPlants < 0 ||
            counts.carePods < 0 ||
            counts.plants < 0 ||
            counts.careEvents < 0 ||
            counts.chatMessages < 0 ||
            counts.chatAttachments < 0 ||
            counts.photoFiles < 0
        ) {
            return Result.failure(
                BackupArchiveException.InvalidManifest("Некоректні від'ємні лічильники в маніфесті")
            )
        }
        for ((path, hash) in checksumsSha256) {
            if (!BackupArchiveManager.isAllowedArchiveDataEntry(path)) {
                return Result.failure(
                    BackupArchiveException.SecurityViolation("Неприпустимий шлях у маніфесті: $path")
                )
            }
            if (!SHA256_HEX_REGEX.matches(hash)) {
                return Result.failure(
                    BackupArchiveException.InvalidManifest("Некоректна контрольна сума SHA-256 для $path")
                )
            }
        }
        return Result.success(Unit)
    }

    companion object {
        const val CURRENT_FORMAT_VERSION = 1
        const val SUPPORTED_MAX_DB_VERSION = 5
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
