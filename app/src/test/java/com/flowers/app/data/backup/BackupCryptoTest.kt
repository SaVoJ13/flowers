package com.flowers.app.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class BackupCryptoTest {

    private val fixedSalt = ByteArray(16) { (it + 1).toByte() }
    private val fixedNoncePrefix = byteArrayOf(0x0A, 0x0B, 0x0C, 0x0D)
    private val testPassword = "Flowers-Test-Password-2026!".toCharArray()

    @Test
    fun vectorV1_emptyPlaintext_producesDeterministic59ByteArchiveAndRoundTrips() {
        val encrypted = ByteArrayOutputStream()
        val encryptedBytesCount = BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream(ByteArray(0)),
            output = encrypted,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = BackupCrypto.DEFAULT_CHUNK_SIZE
        )
        assertEquals(0L, encryptedBytesCount)

        val raw = encrypted.toByteArray()
        assertEquals(38 + 1 + 4 + 16, raw.size) // 59 bytes
        assertEquals(BackupCrypto.CHUNK_FLAG_FINAL, raw[38])
        val payloadLen = ByteBuffer.wrap(raw, 39, 4).order(ByteOrder.BIG_ENDIAN).int
        assertEquals(16, payloadLen)

        // Verify deterministic reproducibility with identical parameters
        val encryptedAgain = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream(ByteArray(0)),
            output = encryptedAgain,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = BackupCrypto.DEFAULT_CHUNK_SIZE
        )
        assertArrayEquals(raw, encryptedAgain.toByteArray())

        val decrypted = ByteArrayOutputStream()
        val result = BackupCrypto.decryptStream(
            input = ByteArrayInputStream(raw),
            output = decrypted,
            password = testPassword
        )
        assertEquals(1L, result.chunkCount)
        assertEquals(0L, result.totalPlaintextBytes)
        assertEquals(0, decrypted.toByteArray().size)
    }

    @Test
    fun vectorV2_exact64KiB_emitsIntermediatePlusFinalEmptyChunk() {
        val plain = ByteArray(BackupCrypto.DEFAULT_CHUNK_SIZE) { (it % 251).toByte() }
        val encrypted = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream(plain),
            output = encrypted,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = BackupCrypto.DEFAULT_CHUNK_SIZE
        )
        val raw = encrypted.toByteArray()
        val expectedChunk0Size = 1 + 4 + BackupCrypto.DEFAULT_CHUNK_SIZE + BackupCrypto.GCM_TAG_BYTES
        val expectedChunk1Size = 1 + 4 + BackupCrypto.GCM_TAG_BYTES
        assertEquals(38 + expectedChunk0Size + expectedChunk1Size, raw.size)
        assertEquals(BackupCrypto.CHUNK_FLAG_INTERMEDIATE, raw[38])
        assertEquals(BackupCrypto.CHUNK_FLAG_FINAL, raw[38 + expectedChunk0Size])

        val decrypted = ByteArrayOutputStream()
        val res = BackupCrypto.decryptStream(ByteArrayInputStream(raw), decrypted, testPassword)
        assertEquals(2L, res.chunkCount)
        assertEquals(plain.size.toLong(), res.totalPlaintextBytes)
        assertArrayEquals(plain, decrypted.toByteArray())
    }

    @Test
    fun vectorV3_64KiBPlusOneByte_roundTripsAcrossCustomValidHeaderParams() {
        val plain = ByteArray(16 * 1024 + 1) { (it * 7).toByte() }
        val encrypted = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream(plain),
            output = encrypted,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = BackupCrypto.MIN_CHUNK_SIZE
        )

        val decrypted = ByteArrayOutputStream()
        val res = BackupCrypto.decryptStream(ByteArrayInputStream(encrypted.toByteArray()), decrypted, testPassword)
        assertEquals(2L, res.chunkCount)
        assertEquals(BackupCrypto.MIN_CHUNK_SIZE, res.chunkSize)
        assertEquals(BackupCrypto.MIN_KDF_ITERATIONS, res.kdfIterations)
        assertArrayEquals(plain, decrypted.toByteArray())
    }

    @Test(expected = BackupArchiveException.AuthenticationFailed::class)
    fun vectorV4_tamperedChunkFlags_rejectedImmediately() {
        val plain = ByteArray(BackupCrypto.DEFAULT_CHUNK_SIZE) { 0x42 }
        val encrypted = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream(plain),
            output = encrypted,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = BackupCrypto.DEFAULT_CHUNK_SIZE
        )
        val tampered = encrypted.toByteArray()
        tampered[38] = BackupCrypto.CHUNK_FLAG_FINAL // Flip 0x00 -> 0x01 on chunk 0
        BackupCrypto.decryptStream(ByteArrayInputStream(tampered), ByteArrayOutputStream(), testPassword)
    }

    @Test(expected = BackupArchiveException.AuthenticationFailed::class)
    fun vectorV5_truncatedBeforeFinalChunk_rejected() {
        val plain = ByteArray(BackupCrypto.DEFAULT_CHUNK_SIZE) { 0x11 }
        val encrypted = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream(plain),
            output = encrypted,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = BackupCrypto.DEFAULT_CHUNK_SIZE
        )
        val raw = encrypted.toByteArray()
        // Drop the final empty chunk (21 bytes)
        val truncated = raw.copyOf(raw.size - (1 + 4 + BackupCrypto.GCM_TAG_BYTES))
        BackupCrypto.decryptStream(ByteArrayInputStream(truncated), ByteArrayOutputStream(), testPassword)
    }

    @Test(expected = BackupArchiveException.AuthenticationFailed::class)
    fun vectorV6_trailingBytesAfterFinalChunk_rejected() {
        val encrypted = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream("hello".toByteArray()),
            output = encrypted,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = BackupCrypto.DEFAULT_CHUNK_SIZE
        )
        val withTrailing = encrypted.toByteArray() + byteArrayOf(0x01, 0x00, 0x00, 0x00, 0x10)
        BackupCrypto.decryptStream(ByteArrayInputStream(withTrailing), ByteArrayOutputStream(), testPassword)
    }

    @Test(expected = BackupArchiveException.AuthenticationFailed::class)
    fun chunkReorderingOrDuplication_rejected() {
        val chunkSize = BackupCrypto.MIN_CHUNK_SIZE
        val plain = ByteArray(chunkSize * 2) { (it / chunkSize + 1).toByte() }
        val encrypted = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream(plain),
            output = encrypted,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = chunkSize
        )
        val raw = encrypted.toByteArray()
        val chunkRecordLen = 1 + 4 + chunkSize + BackupCrypto.GCM_TAG_BYTES
        val chunk0 = raw.copyOfRange(38, 38 + chunkRecordLen)
        val chunk1 = raw.copyOfRange(38 + chunkRecordLen, 38 + chunkRecordLen * 2)
        val tail = raw.copyOfRange(38 + chunkRecordLen * 2, raw.size)

        // Swap chunk0 and chunk1
        val reordered = raw.copyOfRange(0, 38) + chunk1 + chunk0 + tail
        BackupCrypto.decryptStream(ByteArrayInputStream(reordered), ByteArrayOutputStream(), testPassword)
    }

    @Test(expected = BackupArchiveException.AuthenticationFailed::class)
    fun wrongPassword_rejectedOnFirstChunk() {
        val encrypted = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream("secret-plant-notes".toByteArray()),
            output = encrypted,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = BackupCrypto.DEFAULT_CHUNK_SIZE
        )
        BackupCrypto.decryptStream(
            ByteArrayInputStream(encrypted.toByteArray()),
            ByteArrayOutputStream(),
            "Wrong-Password".toCharArray()
        )
    }

    @Test(expected = BackupArchiveException.CorruptedArchive::class)
    fun emptyIntermediateChunkAttack_rejectedImmediately() {
        val encrypted = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream(ByteArray(0)),
            output = encrypted,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = BackupCrypto.DEFAULT_CHUNK_SIZE
        )
        val header = encrypted.toByteArray().copyOfRange(0, 38)
        // Craft an intermediate 0x00 chunk with payloadLen=16 (smaller than chunkSize+16)
        val crafted = ByteBuffer.allocate(38 + 5 + 16)
            .order(ByteOrder.BIG_ENDIAN)
            .put(header)
            .put(BackupCrypto.CHUNK_FLAG_INTERMEDIATE)
            .putInt(16)
            .put(ByteArray(16))
            .array()

        BackupCrypto.decryptStream(ByteArrayInputStream(crafted), ByteArrayOutputStream(), testPassword)
    }

    @Test
    fun outOfBoundsHeaderParameters_rejectedBeforeAllocatingBuffers() {
        val encrypted = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream(ByteArray(0)),
            output = encrypted,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = BackupCrypto.DEFAULT_CHUNK_SIZE
        )
        val badChunkHeader = encrypted.toByteArray().copyOf()
        // Set chunkSize = 512 MiB in header (bytes 34..37)
        ByteBuffer.wrap(badChunkHeader, 34, 4).order(ByteOrder.BIG_ENDIAN).putInt(512 * 1024 * 1024)

        val ex = runCatching {
            BackupCrypto.decryptStream(ByteArrayInputStream(badChunkHeader), ByteArrayOutputStream(), testPassword)
        }.exceptionOrNull()
        assertTrue(ex is BackupArchiveException.CorruptedArchive)
    }
}
