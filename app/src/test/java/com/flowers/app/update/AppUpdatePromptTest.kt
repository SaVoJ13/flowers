package com.flowers.app.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdatePromptTest {
    @Test
    fun coldStartCountsAsOpening() {
        assertTrue(countsAsOpening(null, 0))
    }

    @Test
    fun quickReturnFromCameraDoesNot() {
        assertFalse(countsAsOpening(1_000, 1_000 + REOPEN_AFTER_MS - 1))
    }

    @Test
    fun returnAfterFiveMinutesDoes() {
        assertTrue(countsAsOpening(1_000, 1_000 + REOPEN_AFTER_MS))
    }
}
