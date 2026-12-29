package com.flowers.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiaGatewayTest {

    @Test
    fun payloadCarriesServerFields() {
        val call = LiaCall(
            LiaCall.Kind.CHAT, "action-12345", "uk", systemInstruction = "s", userPrompt = "u",
            unverifiedMeasures = List(7) { "$it см" }, safetyRetry = true
        )
        val payload = ServerLiaGateway.payload(call, "")

        assertEquals("chat", payload["kind"])
        assertEquals("u", payload["userPrompt"])
        assertEquals(5, (payload["unverifiedMeasures"] as List<*>).size)
        assertEquals(true, payload["safetyRetry"])
    }

    @Test
    fun parsesReplyAndTokens() {
        val reply = ServerLiaGateway.parse(
            mapOf("text" to "ok", "tokens" to mapOf("promptTokenCount" to 10, "candidatesTokenCount" to 4))
        )
        assertEquals("ok", reply.text)
        assertEquals(10, reply.billableTokens?.input)
        assertEquals(4, reply.billableTokens?.output)
        assertNull(ServerLiaGateway.parse(mapOf("text" to "ok", "tokens" to null)).billableTokens)
    }

    @Test(expected = LiaServerException::class)
    fun replyWithoutTextIsAnError() {
        ServerLiaGateway.parse(mapOf("balance" to 1))
    }

    @Test
    fun serverCodesMapToExistingMessages() {
        fun map(code: String) = AiErrorMapper.map(LiaServerException(code, null))
        assertEquals(AiErrorMapper.MSG_RATE_LIMIT, map("RESOURCE_EXHAUSTED"))
        assertEquals(AiErrorMapper.MSG_APP_CHECK, map("FAILED_PRECONDITION"))
        assertEquals(AiErrorMapper.MSG_TIMEOUT, map("DEADLINE_EXCEEDED"))
        assertEquals(AiErrorMapper.MSG_SERVER, map("UNAVAILABLE"))
        val sdkTimeout = LiaServerException("DEADLINE_EXCEEDED", null, java.io.InterruptedIOException("timeout"))
        assertEquals(AiErrorMapper.MSG_TIMEOUT, AiErrorMapper.map(sdkTimeout))
    }
}
