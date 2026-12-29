package com.flowers.app.domain.lia

import org.junit.Assert.assertTrue
import org.junit.Test

class LiaPoisonChatTest {
    @Test fun replyInThePoisoningChatAlwaysStartsWithWhereToCall() {
        val reply = LiaPoisoning.guard("Полий трохи пізніше.", "Монстера, два листки", "uk", replaced = false, poisonChat = true)
        assertTrue(reply.startsWith(LiaPoisoning.emergency("uk")))
    }
}
