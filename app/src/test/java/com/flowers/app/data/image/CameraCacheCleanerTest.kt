package com.flowers.app.data.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CameraCacheCleanerTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val now = 1_800_000_000_000L

    private fun file(path: String, ageMillis: Long) = File(temp.root, path).apply {
        parentFile!!.mkdirs()
        writeText("jpeg")
        assertTrue(setLastModified(now - ageMillis))
    }

    @Test
    fun `sweep deletes only old camera originals`() {
        val old = file("camera/old.jpg", CameraCacheCleaner.MAX_AGE_MILLIS + 60_000)
        val oldChat = file("chat_camera/old.jpg", CameraCacheCleaner.MAX_AGE_MILLIS + 60_000)
        val inProgress = file("camera/fresh.jpg", 60_000)
        val foreign = file("image_cache/old.jpg", CameraCacheCleaner.MAX_AGE_MILLIS + 60_000)

        assertEquals(2, CameraCacheCleaner.sweep(temp.root, now))

        assertFalse(old.exists())
        assertFalse(oldChat.exists())
        assertTrue(inProgress.exists())
        assertTrue(foreign.exists())
    }

    @Test
    fun `sweep without camera folders does nothing`() {
        assertEquals(0, CameraCacheCleaner.sweep(temp.root, now))
    }
}
