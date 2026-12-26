package com.flowers.app.data.image

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Прибирає покинуті оригінали знімків камери (з EXIF/GPS) із кешу: наприклад, коли процес убито до обробки.
 * Свіжі файли не чіпає: система могла вбити застосунок, поки відкрита камера, і знімок ще потрібен.
 */
object CameraCacheCleaner {
    private val DIRECTORIES = listOf("camera", "chat_camera")
    val MAX_AGE_MILLIS: Long = TimeUnit.HOURS.toMillis(6)

    fun sweep(cacheDir: File, nowMillis: Long = System.currentTimeMillis()): Int =
        DIRECTORIES.sumOf { name ->
            File(cacheDir, name).listFiles().orEmpty().count { file ->
                file.isFile && nowMillis - file.lastModified() > MAX_AGE_MILLIS && file.delete()
            }
        }
}
