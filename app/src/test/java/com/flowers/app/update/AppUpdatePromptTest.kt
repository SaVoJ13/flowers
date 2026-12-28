package com.flowers.app.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdatePromptTest {
    private val tracker = OpeningTracker()

    @Test
    fun coldStartIsDue() {
        tracker.started(0)
        assertTrue(tracker.isDue)
    }

    @Test
    fun quickReturnAfterDeclineIsNotDueEvenAfterRecreation() {
        tracker.started(0)
        tracker.handled()
        tracker.left(100) // Play's screen covers the app
        tracker.started(200)
        tracker.started(300) // rotation: recreation reports no leaving
        assertFalse(tracker.isDue)
    }

    @Test
    fun returnAfterFiveMinutesIsDueAgain() {
        tracker.started(0)
        tracker.handled()
        tracker.left(1_000)
        tracker.started(1_000 + REOPEN_AFTER_MS)
        assertTrue(tracker.isDue)
    }

    @Test
    fun answerAfterLongStayOnPlayScreenIsNotAskedAgain() {
        tracker.started(0)
        tracker.handled()
        tracker.left(100)
        tracker.started(100 + REOPEN_AFTER_MS)
        tracker.handled() // result arrives right after onStart
        assertFalse(tracker.isDue)
    }
}
