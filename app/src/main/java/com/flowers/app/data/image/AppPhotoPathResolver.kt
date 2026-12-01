package com.flowers.app.data.image

import java.io.File
import java.nio.file.Files
import java.nio.file.Path

/**
 * Дозволені підкаталоги фотографій застосунку всередині `filesDir`.
 */
enum class PhotoScope(val rootDirName: String) {
    PLANT_OR_DIAGNOSIS("plants"),
    CHAT("chat_photos")
}

/**
 * Результат безпечного розв'язання шляху до локального файлу фотографії.
 */
sealed class PhotoPathResolution {
    data class Resolved(
        val file: File,
        val canonicalPath: String,
        val relativePath: String
    ) : PhotoPathResolution()

    data class Missing(
        val requestedPath: String,
        val relativePath: String,
        val reason: String
    ) : PhotoPathResolution()

    data class Invalid(
        val requestedPath: String,
        val reason: String
    ) : PhotoPathResolution()
}

/**
 * Єдиний резолвер шляхів до фотографій рослин, діагностики та AI-чату.
 *
 * Підтримує:
 * - нові відносні шляхи (`plants/species_1.jpg`, `chat_photos/plant_1/chat_1.jpg`);
 * - чинні абсолютні шляхи поточного пристрою;
 * - абсолютні шляхи, перенесені з іншого Android-пристрою або профілю (`/data/user/<id>/<pkg>/files/...`, `/data/data/<pkg>/files/...`).
 *
 * Гарантує захист від Path Traversal (`..`), нульових байтів, символічних посилань і виходу за межі `filesDir`.
 */
class AppPhotoPathResolver(private val filesDir: File) {

    private val canonicalFilesDir: Path by lazy { filesDir.canonicalFile.toPath() }

    /**
     * Розв'язує шлях до локального файлу фотографії з урахуванням області [scope] та (для чату) [expectedPlantId].
     */
    fun resolve(
        rawPath: String?,
        scope: PhotoScope,
        expectedPlantId: Long? = null
    ): PhotoPathResolution {
        if (rawPath.isNullOrBlank()) {
            return PhotoPathResolution.Invalid(rawPath ?: "", "Порожній шлях до фотографії")
        }

        val trimmed = rawPath.trim()
        if (trimmed.contains('\u0000')) {
            return PhotoPathResolution.Invalid(rawPath, "Неприпустимий символ у шляху (null-байт)")
        }

        if (scope == PhotoScope.CHAT && expectedPlantId != null && expectedPlantId <= 0L) {
            return PhotoPathResolution.Invalid(
                rawPath,
                "Некоректний ідентифікатор рослини при перевірці файла: $expectedPlantId"
            )
        }

        val normalizedInput = trimmed.removePrefix("file://").replace('\\', '/')
        if (hasTraversalSegment(normalizedInput)) {
            return PhotoPathResolution.Invalid(
                rawPath,
                "Безпекова помилка: виявлено спробу виходу за межі каталогу (traversal): $rawPath"
            )
        }

        val relativePath = extractRelativePath(normalizedInput, scope)
            ?: return PhotoPathResolution.Invalid(
                rawPath,
                "Безпекова помилка: шлях не належить до дозволеного каталогу ${scope.rootDirName}: $rawPath"
            )

        val scopeValidationError = validateScopeStructure(relativePath, scope, expectedPlantId, rawPath)
        if (scopeValidationError != null) {
            return PhotoPathResolution.Invalid(rawPath, scopeValidationError)
        }

        val scopeRootFile = File(filesDir, scope.rootDirName)
        if (Files.isSymbolicLink(filesDir.toPath()) || Files.isSymbolicLink(scopeRootFile.toPath())) {
            return PhotoPathResolution.Invalid(
                rawPath,
                "Безпекова помилка: кореневий каталог фотографій є символічним посиланням"
            )
        }

        val targetFile = File(filesDir, relativePath)
        val parentFile = targetFile.parentFile
        if (Files.isSymbolicLink(targetFile.toPath()) ||
            (parentFile != null && Files.isSymbolicLink(parentFile.toPath()))
        ) {
            return PhotoPathResolution.Invalid(
                rawPath,
                "Безпекова помилка: цільовий файл або його каталог є символічним посиланням: $rawPath"
            )
        }

        val canonicalScopeRoot = scopeRootFile.canonicalFile.toPath()
        if (!canonicalScopeRoot.startsWith(canonicalFilesDir)) {
            return PhotoPathResolution.Invalid(
                rawPath,
                "Безпекова помилка: каталог ${scope.rootDirName} виходить за межі filesDir"
            )
        }

        val canonicalTarget = try {
            targetFile.canonicalFile.toPath()
        } catch (e: Exception) {
            return PhotoPathResolution.Invalid(rawPath, "Неможливо визначити канонічний шлях: ${e.message}")
        }

        if (canonicalTarget == canonicalFilesDir || canonicalTarget == canonicalScopeRoot) {
            return PhotoPathResolution.Invalid(
                rawPath,
                "Заборонено виконувати файлові операції над кореневим каталогом: $rawPath"
            )
        }

        if (!canonicalTarget.startsWith(canonicalScopeRoot)) {
            return PhotoPathResolution.Invalid(
                rawPath,
                "Безпекова помилка: файл знаходиться за межами ${scope.rootDirName}: $rawPath"
            )
        }

        return if (targetFile.exists() && targetFile.isFile && targetFile.canRead() && targetFile.length() > 0L) {
            PhotoPathResolution.Resolved(
                file = targetFile,
                canonicalPath = canonicalTarget.toString(),
                relativePath = relativePath
            )
        } else {
            PhotoPathResolution.Missing(
                requestedPath = rawPath,
                relativePath = relativePath,
                reason = "Фото недоступне (файл відсутній на пристрої або не входить до резервної копії)"
            )
        }
    }

    /**
     * Перетворює шлях у межах `filesDir` у відносний формат (`plants/...` або `chat_photos/...`),
     * якщо він валідний для вказаної області [scope].
     */
    fun toRelativePath(rawPath: String?, scope: PhotoScope, expectedPlantId: Long? = null): String? {
        return when (val resolution = resolve(rawPath, scope, expectedPlantId)) {
            is PhotoPathResolution.Resolved -> resolution.relativePath
            is PhotoPathResolution.Missing -> resolution.relativePath
            is PhotoPathResolution.Invalid -> null
        }
    }

    private fun hasTraversalSegment(path: String): Boolean {
        return path.split('/').any { segment -> segment == ".." || segment == "." }
    }

    private fun extractRelativePath(normalizedInput: String, scope: PhotoScope): String? {
        val scopePrefix = "${scope.rootDirName}/"
        if (normalizedInput.startsWith(scopePrefix)) {
            return normalizedInput
        }

        val candidate = File(normalizedInput)
        if (!normalizedInput.startsWith("/") && !candidate.isAbsolute) {
            return null
        }

        val canonicalCandidate = runCatching { candidate.canonicalFile.toPath() }.getOrNull()
        if (canonicalCandidate != null && canonicalCandidate.startsWith(canonicalFilesDir)) {
            val rel = canonicalFilesDir.relativize(canonicalCandidate).toString().replace('\\', '/')
            if (rel.startsWith(scopePrefix)) {
                return rel
            }
        }

        val match = ANDROID_FILES_PATH_REGEX.matchEntire(normalizedInput) ?: return null
        val extracted = match.groupValues[1]
        return extracted.takeIf { it.startsWith(scopePrefix) }
    }

    private fun validateScopeStructure(
        relativePath: String,
        scope: PhotoScope,
        expectedPlantId: Long?,
        rawPath: String
    ): String? {
        val segments = relativePath.split('/')
        return when (scope) {
            PhotoScope.PLANT_OR_DIAGNOSIS -> {
                if (segments.size != 2 || segments[0] != scope.rootDirName || segments[1].isBlank()) {
                    "Безпекова помилка: файл має знаходитися безпосередньо в каталозі ${scope.rootDirName}: $rawPath"
                } else {
                    null
                }
            }
            PhotoScope.CHAT -> {
                if (segments.size != 3 || segments[0] != scope.rootDirName || segments[2].isBlank()) {
                    return "Безпекова помилка: файл має знаходитися безпосередньо в підкаталозі рослини plant_<id>: $rawPath"
                }
                val match = PLANT_DIR_REGEX.matchEntire(segments[1])
                    ?: return "Безпекова помилка: некоректна назва каталогу рослини '${segments[1]}' для шляху: $rawPath"
                val actualPlantId = match.groupValues[1].toLongOrNull()
                    ?: return "Безпекова помилка: неможливо визначити ID рослини з каталогу '${segments[1]}'"
                if (expectedPlantId != null && actualPlantId != expectedPlantId) {
                    return "Безпекова помилка: фото належить рослині $actualPlantId, а не $expectedPlantId"
                }
                null
            }
        }
    }

    companion object {
        private val PLANT_DIR_REGEX = Regex("^plant_([1-9][0-9]*)$")
        private val ANDROID_FILES_PATH_REGEX =
            Regex("^(?:/data/user/\\d+/[^/]+/files/|/data/user_de/\\d+/[^/]+/files/|/data/data/[^/]+/files/)((?:plants|chat_photos)/.+)$")
    }
}
