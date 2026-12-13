package com.flowers.app.ui.lia

import com.flowers.app.ui.components.LiaPresenceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaChatMotionTest {

    @Test
    fun history_present_when_chat_opens_never_animates() {
        val tracker = LiaMessageEntranceTracker()
        tracker.prime(listOf(1L, 2L, 3L))
        assertFalse(tracker.shouldAnimate(1L))
        assertFalse(tracker.shouldAnimate(3L))
    }

    @Test
    fun new_message_animates_exactly_once() {
        val tracker = LiaMessageEntranceTracker()
        tracker.prime(listOf(1L))
        assertTrue(tracker.shouldAnimate(2L))
        // Scrolling the same item back into view must not replay the entrance.
        assertFalse(tracker.shouldAnimate(2L))
    }

    @Test
    fun nothing_animates_before_priming_and_priming_happens_once() {
        val tracker = LiaMessageEntranceTracker()
        assertFalse(tracker.shouldAnimate(5L))
        tracker.prime(emptyList())
        tracker.prime(listOf(9L))
        assertTrue(tracker.primed)
        // The second prime is ignored, so 9 counts as a new message.
        assertTrue(tracker.shouldAnimate(9L))
    }

    @Test
    fun late_loading_history_is_not_treated_as_new() {
        val tracker = LiaMessageEntranceTracker()
        tracker.prime(emptyList())
        val now = 1_000_000L
        val oldTimestamp = now - LiaMessageEntranceTracker.RECENT_MESSAGE_MS - 1
        assertFalse(tracker.shouldAnimate("old", oldTimestamp, now))
        assertTrue(tracker.shouldAnimate("fresh", now - 500, now))
        assertFalse(tracker.shouldAnimate("fresh", now - 500, now))
    }

    @Test
    fun message_from_the_future_does_not_animate() {
        val tracker = LiaMessageEntranceTracker()
        tracker.prime(emptyList())
        assertFalse(tracker.shouldAnimate(7L, timestampMillis = 2_000L, nowMillis = 1_000L))
    }

    @Test
    fun thinking_and_offline_from_view_model_win_over_reactions() {
        assertEquals(
            LiaPresenceState.Thinking,
            resolveLiaHeaderState(LiaPresenceState.Thinking, LiaChatReaction.Pleased, isTyping = true)
        )
        assertEquals(
            LiaPresenceState.Offline,
            resolveLiaHeaderState(LiaPresenceState.Offline, LiaChatReaction.Interested, isTyping = false)
        )
    }

    @Test
    fun reaction_wins_over_typing_and_typing_wins_over_base() {
        assertEquals(
            LiaPresenceState.Encouraged,
            resolveLiaHeaderState(LiaPresenceState.Idle, LiaChatReaction.Pleased, isTyping = true)
        )
        assertEquals(
            LiaPresenceState.Curious,
            resolveLiaHeaderState(LiaPresenceState.Concerned, null, isTyping = true)
        )
        assertEquals(
            LiaPresenceState.Concerned,
            resolveLiaHeaderState(LiaPresenceState.Concerned, null, isTyping = false)
        )
    }

    @Test
    fun every_reaction_is_short_and_maps_to_a_matching_state() {
        assertEquals(LiaPresenceState.Encouraged, LiaChatReaction.Pleased.state)
        assertTrue(LiaChatReaction.entries.none { it.state == LiaPresenceState.Delighted })
        assertEquals(LiaPresenceState.Thoughtful, LiaChatReaction.Reconsidering.state)
        assertEquals(LiaPresenceState.Curious, LiaChatReaction.Interested.state)
        assertEquals(LiaPresenceState.Encouraged, LiaChatReaction.Encouraged.state)
        LiaChatReaction.entries.forEach { assertTrue(it.durationMs in 1_000L..3_000L) }
    }
}
