package com.flowers.app.data.backup

import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

/**
 * Потокове обчислення та перевірка контрольних сум SHA-256 із фіксованим буфером 32 KiB.
 */
object BackupChecksum {

    private const val BUFFER_SIZE = 32 * 1024

    fun sha256Hex(file: File): String {
        file.inputStream().buffered(BUFFER_SIZE).use { input ->
            return sha256Hex(input)
        }
    }

    fun sha256Hex(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            if (read > 0) {
                digest.update(buffer, 0, read)
            }
        }
        return toHex(digest.digest())
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return toHex(digest)
    }

    fun verifySha256(file: File, expectedHex: String): Boolean {
        val actual = sha256Hex(file)
        val expectedNormalized = expectedHex.lowercase(Locale.ROOT)
        return MessageDigest.isEqual(
            actual.toByteArray(StandardCharsets.US_ASCII),
            expectedNormalized.toByteArray(StandardCharsets.US_ASCII)
        )
    }

    private fun toHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        val hexDigits = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = hexDigits[v ushr 4]
            chars[i * 2 + 1] = hexDigits[v and 0x0F]
        }
        return String(chars)
    }
}
