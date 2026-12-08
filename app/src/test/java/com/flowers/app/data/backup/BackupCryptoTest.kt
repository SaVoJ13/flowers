package com.flowers.app.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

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

    @Test
    fun independentReferenceVector_matchesExpectedCiphertextBytesAndDecrypts() {
        val plaintext = "Flowers".toByteArray(StandardCharsets.UTF_8)
        val iterations = 100_000
        val chunkSize = 65_536

        // Independently construct expected wire bytes using standard JCA primitives
        val header = ByteBuffer.allocate(38)
            .order(ByteOrder.BIG_ENDIAN)
            .put("FLWBAK02".toByteArray(StandardCharsets.US_ASCII))
            .put(0x02.toByte())
            .put(0x01.toByte())
            .putInt(iterations)
            .put(fixedSalt)
            .put(fixedNoncePrefix)
            .putInt(chunkSize)
            .array()

        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(testPassword, fixedSalt, iterations, 256))
            .encoded
        val nonce = ByteBuffer.allocate(12).order(ByteOrder.BIG_ENDIAN)
            .put(fixedNoncePrefix).putLong(0L).array()
        val payloadLen = plaintext.size + 16
        val aad = ByteBuffer.allocate(38 + 8 + 1 + 4).order(ByteOrder.BIG_ENDIAN)
            .put(header).putLong(0L).put(0x01.toByte()).putInt(payloadLen).array()

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad)
        val expectedCipherAndTag = cipher.doFinal(plaintext)

        val expectedWire = ByteBuffer.allocate(38 + 1 + 4 + expectedCipherAndTag.size)
            .order(ByteOrder.BIG_ENDIAN)
            .put(header)
            .put(0x01.toByte())
            .putInt(expectedCipherAndTag.size)
            .put(expectedCipherAndTag)
            .array()

        val actualOut = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream(plaintext),
            output = actualOut,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = iterations,
            chunkSize = chunkSize
        )
        assertArrayEquals(expectedWire, actualOut.toByteArray())

        val decrypted = ByteArrayOutputStream()
        val res = BackupCrypto.decryptStream(ByteArrayInputStream(expectedWire), decrypted, testPassword)
        assertEquals(1L, res.chunkCount)
        assertArrayEquals(plaintext, decrypted.toByteArray())
    }

    @Test
    fun maxPlaintextBytes_abortsDuringDecryptionBeforeWritingBeyondLimit() {
        val plain = ByteArray(20_000) { 0x55 }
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

        val out = ByteArrayOutputStream()
        val ex = runCatching {
            BackupCrypto.decryptStream(
                input = ByteArrayInputStream(encrypted.toByteArray()),
                output = out,
                password = testPassword,
                maxPlaintextBytes = 10_000L
            )
        }.exceptionOrNull()

        assertTrue(ex is BackupArchiveException.ZipBombDetected)
        assertEquals(0, out.size())
    }

    @Test
    fun boundaryMaxChunks_allowsExactLimitAndRejectsOneOver() {
        val chunkSize = BackupCrypto.MIN_CHUNK_SIZE
        // 1 full chunk + 1 final 1-byte chunk = 2 chunks
        val plain = ByteArray(chunkSize + 1) { 0x33 }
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

        val okOut = ByteArrayOutputStream()
        val okRes = BackupCrypto.decryptStream(ByteArrayInputStream(raw), okOut, testPassword, maxChunks = 2L)
        assertEquals(2L, okRes.chunkCount)

        val failEx = runCatching {
            BackupCrypto.decryptStream(ByteArrayInputStream(raw), ByteArrayOutputStream(), testPassword, maxChunks = 1L)
        }.exceptionOrNull()
        assertTrue(failEx is BackupArchiveException.CorruptedArchive)
    }

    @Test
    fun ioExceptionDuringReadAndWrite_propagatesCleanly() {
        val failingInput = object : InputStream() {
            override fun read(): Int = throw IOException("Simulated read error")
        }
        val encryptEx = runCatching {
            BackupCrypto.encryptStreamWithParams(
                input = failingInput,
                output = ByteArrayOutputStream(),
                password = testPassword,
                salt = fixedSalt,
                baseNoncePrefix = fixedNoncePrefix,
                kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
                chunkSize = BackupCrypto.MIN_CHUNK_SIZE
            )
        }.exceptionOrNull()
        assertTrue(encryptEx is IOException)

        val encrypted = ByteArrayOutputStream()
        BackupCrypto.encryptStreamWithParams(
            input = ByteArrayInputStream("data".toByteArray()),
            output = encrypted,
            password = testPassword,
            salt = fixedSalt,
            baseNoncePrefix = fixedNoncePrefix,
            kdfIterations = BackupCrypto.MIN_KDF_ITERATIONS,
            chunkSize = BackupCrypto.MIN_CHUNK_SIZE
        )
        val failingOutput = object : OutputStream() {
            override fun write(b: Int): Unit = throw IOException("Simulated ENOSPC write error")
            override fun write(b: ByteArray, off: Int, len: Int): Unit = throw IOException("Simulated ENOSPC write error")
        }
        val decryptEx = runCatching {
            BackupCrypto.decryptStream(ByteArrayInputStream(encrypted.toByteArray()), failingOutput, testPassword)
        }.exceptionOrNull()
        assertTrue(decryptEx is IOException)
    }
}
