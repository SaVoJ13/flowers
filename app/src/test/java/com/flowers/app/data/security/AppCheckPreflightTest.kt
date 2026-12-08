package com.flowers.app.data.security

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCheckPreflightTest {

    @Test
    fun `preflight returns success without exposing token`() = runBlocking {
        val result = AppCheckPreflight.check { "eyJ_secret_appcheck_token" }
        assertTrue(result.success)
        assertNull(result.exceptionClass)
        assertNull(result.sanitizedCode)
        assertFalse(result.toString().contains("eyJ_secret"))
    }

    @Test
    fun `preflight returns failure when token is blank`() = runBlocking {
        val result = AppCheckPreflight.check { "   " }
        assertFalse(result.success)
        assertEquals("EmptyToken", result.exceptionClass)
    }

    @Test
    fun `preflight extracts sanitized code and hides body on exception`() = runBlocking {
        val cause = IllegalStateException("Error returned from API. code: 403 body: Permission denied on the service.")
        val result = AppCheckPreflight.check { throw RuntimeException("Error obtaining AppCheck token", cause) }
        assertFalse(result.success)
        assertEquals("RuntimeException", result.exceptionClass)
        assertEquals("403", result.sanitizedCode)
        assertFalse(result.toString().contains("Permission denied"))
    }
}
