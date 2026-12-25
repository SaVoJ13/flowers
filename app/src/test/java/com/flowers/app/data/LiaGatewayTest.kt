package com.flowers.app.data

import com.flowers.app.data.remote.LiaGateway
import com.flowers.app.domain.lia.UngroundedFacts
import org.junit.Assert.assertEquals
import org.junit.Test

class LiaGatewayTest {
    @Test
    fun `без поправки текст людини не змінюється`() {
        assertEquals("Як полити?", LiaGateway.chatUserText("Як полити?", emptyList()))
    }

    @Test
    fun `поправка дописується після тексту людини`() {
        val measures = listOf("1–2 см")
        assertEquals("Як полити?" + UngroundedFacts.correctionNote(measures),
            LiaGateway.chatUserText("Як полити?", measures))
    }
}
