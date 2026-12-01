package com.flowers.app.data.backup

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Результат автентифікованого розшифрування потоку Chunked AES-256-GCM.
 */
data class BackupDecryptResult(
    val chunkCount: Long,
    val totalPlaintextBytes: Long,
    val kdfIterations: Int,
    val chunkSize: Int
)

/**
 * Криптографічний модуль резервного копіювання (PBKDF2WithHmacSHA256 + Chunked AES-256-GCM).
 *
 * Формат файлу:
 * - Заголовок (38 байтів):
 *   `magic(8B="FLWBAK02") || formatVersion(1B=0x02) || headerFlags(1B=0x01) ||
 *    kdfIterations(4B BE) || salt(16B) || baseNoncePrefix(4B) || chunkSize(4B BE)`
 * - Послідовність чанків `i = 0, 1, 2, ...`:
 *   `chunkFlags(1B: 0x00 проміжний або 0x01 фінальний) || payloadLen(4B BE) || ciphertext_and_tag(payloadLen B)`
 *
 * Правила чанків:
 * - Проміжний чанк (`0x00`) зобов'язаний мати `payloadLen == chunkSize + 16` (захист від нескінченних порожніх чанків).
 * - Фінальний чанк (`0x01`) має `payloadLen in 16..(chunkSize + 16)` (для 0 B або розміру кратного `chunkSize` містить 0 B plaintext + 16 B GCM tag).
 * - Nonce(12 B) = `baseNoncePrefix(4B) || chunkIndex(8B BE)`.
 * - AAD(51 B) = `header(38B) || chunkIndex(8B BE) || chunkFlags(1B) || payloadLen(4B BE)`.
 * - Кожен чанк автентифікується через `Cipher.doFinal()` ДО видачі байтів у `output`.
 */
object BackupCrypto {

    val MAGIC_BYTES: ByteArray = "FLWBAK02".toByteArray(StandardCharsets.US_ASCII)
    const val FORMAT_VERSION: Byte = 0x02
    const val HEADER_FLAGS_PBKDF2_AES256_GCM: Byte = 0x01
    const val HEADER_SIZE_BYTES = 38

    const val SALT_BYTES = 16
    const val BASE_NONCE_PREFIX_BYTES = 4
    const val NONCE_BYTES = 12
    const val GCM_TAG_BYTES = 16
    const val GCM_TAG_BITS = 128

    const val DEFAULT_KDF_ITERATIONS = 120_000
    const val MIN_KDF_ITERATIONS = 100_000
    const val MAX_KDF_ITERATIONS = 1_000_000

    const val DEFAULT_CHUNK_SIZE = 64 * 1024
    const val MIN_CHUNK_SIZE = 16 * 1024
    const val MAX_CHUNK_SIZE = 1024 * 1024

    const val MAX_CHUNKS = 16_384L
    const val DEFAULT_MAX_DECRYPTED_BYTES = 500L * 1024L * 1024L

    const val CHUNK_FLAG_INTERMEDIATE: Byte = 0x00
    const val CHUNK_FLAG_FINAL: Byte = 0x01

    private const val AAD_SIZE_BYTES = HEADER_SIZE_BYTES + 8 + 1 + 4
    private const val KEY_BITS = 256
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"

    private val secureRandom = SecureRandom()

    fun isEncryptedMagic(prefix8Bytes: ByteArray): Boolean {
        return prefix8Bytes.size >= MAGIC_BYTES.size &&
            prefix8Bytes.copyOfRange(0, MAGIC_BYTES.size).contentEquals(MAGIC_BYTES)
    }

    /**
     * Шифрує потік [input] у потік [output] із випадковими `salt` та `baseNoncePrefix`.
     * Масив [password] не зберігається; внутрішня копія ключа очищується після завершення.
     */
    fun encryptStream(
        input: InputStream,
        output: OutputStream,
        password: CharArray,
        kdfIterations: Int = DEFAULT_KDF_ITERATIONS,
        chunkSize: Int = DEFAULT_CHUNK_SIZE
    ): Long {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val baseNoncePrefix = ByteArray(BASE_NONCE_PREFIX_BYTES).also { secureRandom.nextBytes(it) }
        return encryptStreamWithParams(
            input = input,
            output = output,
            password = password,
            salt = salt,
            baseNoncePrefix = baseNoncePrefix,
            kdfIterations = kdfIterations,
            chunkSize = chunkSize
        )
    }

    /**
     * Детермінований варіант шифрування із заданими параметрами (для відтворюваних тестових векторів).
     */
    internal fun encryptStreamWithParams(
        input: InputStream,
        output: OutputStream,
        password: CharArray,
        salt: ByteArray,
        baseNoncePrefix: ByteArray,
        kdfIterations: Int = DEFAULT_KDF_ITERATIONS,
        chunkSize: Int = DEFAULT_CHUNK_SIZE
    ): Long {
        require(password.isNotEmpty()) { "Пароль не може бути порожнім" }
        require(salt.size == SALT_BYTES) { "Довжина salt має бути $SALT_BYTES байтів" }
        require(baseNoncePrefix.size == BASE_NONCE_PREFIX_BYTES) {
            "Довжина baseNoncePrefix має бути $BASE_NONCE_PREFIX_BYTES байти"
        }
        require(kdfIterations in MIN_KDF_ITERATIONS..MAX_KDF_ITERATIONS) {
            "kdfIterations поза межами [$MIN_KDF_ITERATIONS..$MAX_KDF_ITERATIONS]: $kdfIterations"
        }
        require(chunkSize in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE) {
            "chunkSize поза межами [$MIN_CHUNK_SIZE..$MAX_CHUNK_SIZE]: $chunkSize"
        }

        val header = buildHeader(kdfIterations, salt, baseNoncePrefix, chunkSize)
        val keyBytes = deriveKeyBytes(password, salt, kdfIterations)
        val keySpec = SecretKeySpec(keyBytes, "AES")
        val plainBuffer = ByteArray(chunkSize)
        val recordHeaderBuffer = ByteBuffer.allocate(5).order(ByteOrder.BIG_ENDIAN)

        try {
            output.write(header)
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            var chunkIndex = 0L
            var totalEncryptedPlaintext = 0L

            while (true) {
                if (chunkIndex >= MAX_CHUNKS) {
                    throw BackupArchiveException.CryptoFailure("Перевищено максимальну кількість блоків ($MAX_CHUNKS)")
                }
                val bytesRead = readUpTo(input, plainBuffer, chunkSize)
                val isFinal = bytesRead < chunkSize
                val chunkFlags = if (isFinal) CHUNK_FLAG_FINAL else CHUNK_FLAG_INTERMEDIATE
                val payloadLen = bytesRead + GCM_TAG_BYTES

                val nonce = buildNonce(baseNoncePrefix, chunkIndex)
                val aad = buildChunkAad(header, chunkIndex, chunkFlags, payloadLen)

                cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, nonce))
                cipher.updateAAD(aad)
                val ciphertextAndTag = cipher.doFinal(plainBuffer, 0, bytesRead)

                recordHeaderBuffer.clear()
                recordHeaderBuffer.put(chunkFlags)
                recordHeaderBuffer.putInt(ciphertextAndTag.size)
                output.write(recordHeaderBuffer.array())
                output.write(ciphertextAndTag)

                totalEncryptedPlaintext += bytesRead
                chunkIndex++
                if (isFinal) {
                    break
                }
            }
            output.flush()
            return totalEncryptedPlaintext
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
            Arrays.fill(plainBuffer, 0.toByte())
        }
    }

    /**
     * Потоково розшифровує та повністю автентифікує кожен блок перед записом у [output].
     * Гарантує відхилення невірного пароля, підміни, перестановки, дублювання, усічення та зайвих байтів після фіналу.
     */
    fun decryptStream(
        input: InputStream,
        output: OutputStream,
        password: CharArray,
        maxPlaintextBytes: Long = DEFAULT_MAX_DECRYPTED_BYTES,
        maxChunks: Long = MAX_CHUNKS
    ): BackupDecryptResult {
        if (password.isEmpty()) {
            throw BackupArchiveException.AuthenticationFailed("Введіть пароль для розшифрування копії")
        }
        require(maxPlaintextBytes >= 0L) { "maxPlaintextBytes не може бути від'ємним" }
        require(maxChunks in 1L..MAX_CHUNKS) { "maxChunks поза межами [1..$MAX_CHUNKS]" }

        val header = ByteArray(HEADER_SIZE_BYTES)
        try {
            readExact(input, header, HEADER_SIZE_BYTES)
        } catch (e: EOFException) {
            throw BackupArchiveException.CorruptedArchive("Пошкоджений або неповний заголовок шифрованої копії", e)
        }

        val parsedHeader = parseAndValidateHeader(header)
        val keyBytes = deriveKeyBytes(password, parsedHeader.salt, parsedHeader.kdfIterations)
        val keySpec = SecretKeySpec(keyBytes, "AES")
        val cipherBuffer = ByteArray(parsedHeader.chunkSize + GCM_TAG_BYTES)

        try {
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            var chunkIndex = 0L
            var totalPlaintextBytes = 0L

            while (true) {
                if (chunkIndex >= maxChunks) {
                    throw BackupArchiveException.CorruptedArchive("Перевищено ліміт кількості блоків ($maxChunks)")
                }

                val flagInt = input.read()
                if (flagInt == -1) {
                    throw BackupArchiveException.AuthenticationFailed(
                        "Архів обірвано до фінального автентифікованого блока (можливе усічення)"
                    )
                }
                val chunkFlags = flagInt.toByte()
                if (chunkFlags != CHUNK_FLAG_INTERMEDIATE && chunkFlags != CHUNK_FLAG_FINAL) {
                    throw BackupArchiveException.CorruptedArchive("Невідомий прапорець блока: $flagInt")
                }

                val lenBytes = ByteArray(4)
                try {
                    readExact(input, lenBytes, 4)
                } catch (e: EOFException) {
                    throw BackupArchiveException.AuthenticationFailed("Неповний заголовок блока $chunkIndex", e)
                }
                val payloadLenLong = ByteBuffer.wrap(lenBytes).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFF_FFFFL

                if (chunkFlags == CHUNK_FLAG_INTERMEDIATE) {
                    val expectedIntermediateLen = (parsedHeader.chunkSize + GCM_TAG_BYTES).toLong()
                    if (payloadLenLong != expectedIntermediateLen) {
                        throw BackupArchiveException.CorruptedArchive(
                            "Неприпустимий розмір проміжного блока #$chunkIndex: $payloadLenLong (очікувалось $expectedIntermediateLen)"
                        )
                    }
                } else {
                    val maxFinalLen = (parsedHeader.chunkSize + GCM_TAG_BYTES).toLong()
                    if (payloadLenLong < GCM_TAG_BYTES || payloadLenLong > maxFinalLen) {
                        throw BackupArchiveException.CorruptedArchive(
                            "Неприпустимий розмір фінального блока #$chunkIndex: $payloadLenLong"
                        )
                    }
                }

                val payloadLen = payloadLenLong.toInt()
                try {
                    readExact(input, cipherBuffer, payloadLen)
                } catch (e: EOFException) {
                    throw BackupArchiveException.AuthenticationFailed(
                        "Потік обірвався всередині блока #$chunkIndex",
                        e
                    )
                }

                val nonce = buildNonce(parsedHeader.baseNoncePrefix, chunkIndex)
                val aad = buildChunkAad(header, chunkIndex, chunkFlags, payloadLen)

                val decrypted = try {
                    cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, nonce))
                    cipher.updateAAD(aad)
                    cipher.doFinal(cipherBuffer, 0, payloadLen)
                } catch (e: AEADBadTagException) {
                    throw BackupArchiveException.AuthenticationFailed(
                        "Невірний пароль або пошкоджений/підмінений архів (блок #$chunkIndex)",
                        e
                    )
                }

                try {
                    if (decrypted.isNotEmpty()) {
                        if (totalPlaintextBytes + decrypted.size > maxPlaintextBytes) {
                            throw BackupArchiveException.ZipBombDetected(
                                "Розмір розшифрованого архіву перевищує дозволений ліміт ($maxPlaintextBytes байтів)"
                            )
                        }
                        output.write(decrypted)
                        totalPlaintextBytes += decrypted.size
                    }
                } finally {
                    Arrays.fill(decrypted, 0.toByte())
                }

                chunkIndex++
                if (chunkFlags == CHUNK_FLAG_FINAL) {
                    val trailing = input.read()
                    if (trailing != -1) {
                        throw BackupArchiveException.AuthenticationFailed(
                            "Виявлено зайві неавтентифіковані дані після фінального блока"
                        )
                    }
                    output.flush()
                    return BackupDecryptResult(
                        chunkCount = chunkIndex,
                        totalPlaintextBytes = totalPlaintextBytes,
                        kdfIterations = parsedHeader.kdfIterations,
                        chunkSize = parsedHeader.chunkSize
                    )
                }
            }
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
            Arrays.fill(cipherBuffer, 0.toByte())
        }
    }

    private data class ParsedHeader(
        val kdfIterations: Int,
        val salt: ByteArray,
        val baseNoncePrefix: ByteArray,
        val chunkSize: Int
    )

    private fun parseAndValidateHeader(header: ByteArray): ParsedHeader {
        val buf = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val magic = ByteArray(MAGIC_BYTES.size)
        buf.get(magic)
        if (!magic.contentEquals(MAGIC_BYTES)) {
            throw BackupArchiveException.CorruptedArchive("Невідомий формат заголовка зашифрованої копії")
        }
        val version = buf.get()
        if (version != FORMAT_VERSION) {
            throw BackupArchiveException.UnsupportedVersion(
                "Непідтримувана версія криптоформату: $version"
            )
        }
        val flags = buf.get()
        if (flags != HEADER_FLAGS_PBKDF2_AES256_GCM) {
            throw BackupArchiveException.CorruptedArchive("Непідтримувані криптопараметри: $flags")
        }
        val kdfIterations = buf.int
        if (kdfIterations < MIN_KDF_ITERATIONS || kdfIterations > MAX_KDF_ITERATIONS) {
            throw BackupArchiveException.CorruptedArchive(
                "Неприпустима кількість ітерацій KDF: $kdfIterations"
            )
        }
        val salt = ByteArray(SALT_BYTES)
        buf.get(salt)
        val baseNoncePrefix = ByteArray(BASE_NONCE_PREFIX_BYTES)
        buf.get(baseNoncePrefix)
        val chunkSize = buf.int
        if (chunkSize < MIN_CHUNK_SIZE || chunkSize > MAX_CHUNK_SIZE) {
            throw BackupArchiveException.CorruptedArchive(
                "Неприпустимий розмір блока шифрування: $chunkSize"
            )
        }
        return ParsedHeader(
            kdfIterations = kdfIterations,
            salt = salt,
            baseNoncePrefix = baseNoncePrefix,
            chunkSize = chunkSize
        )
    }

    private fun buildHeader(
        kdfIterations: Int,
        salt: ByteArray,
        baseNoncePrefix: ByteArray,
        chunkSize: Int
    ): ByteArray {
        return ByteBuffer.allocate(HEADER_SIZE_BYTES)
            .order(ByteOrder.BIG_ENDIAN)
            .put(MAGIC_BYTES)
            .put(FORMAT_VERSION)
            .put(HEADER_FLAGS_PBKDF2_AES256_GCM)
            .putInt(kdfIterations)
            .put(salt)
            .put(baseNoncePrefix)
            .putInt(chunkSize)
            .array()
    }

    private fun buildNonce(baseNoncePrefix: ByteArray, chunkIndex: Long): ByteArray {
        return ByteBuffer.allocate(NONCE_BYTES)
            .order(ByteOrder.BIG_ENDIAN)
            .put(baseNoncePrefix)
            .putLong(chunkIndex)
            .array()
    }

    private fun buildChunkAad(
        header: ByteArray,
        chunkIndex: Long,
        chunkFlags: Byte,
        payloadLen: Int
    ): ByteArray {
        return ByteBuffer.allocate(AAD_SIZE_BYTES)
            .order(ByteOrder.BIG_ENDIAN)
            .put(header)
            .putLong(chunkIndex)
            .put(chunkFlags)
            .putInt(payloadLen)
            .array()
    }

    private fun deriveKeyBytes(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val passwordCopy = password.copyOf()
        val spec = PBEKeySpec(passwordCopy, salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            Arrays.fill(passwordCopy, '\u0000')
        }
    }

    private fun readUpTo(input: InputStream, target: ByteArray, maxBytes: Int): Int {
        var offset = 0
        while (offset < maxBytes) {
            val read = input.read(target, offset, maxBytes - offset)
            if (read == -1) break
            offset += read
        }
        return offset
    }

    private fun readExact(input: InputStream, target: ByteArray, count: Int) {
        var offset = 0
        while (offset < count) {
            val read = input.read(target, offset, count - offset)
            if (read == -1) {
                throw EOFException("Очікувалось $count байтів, прочитано $offset")
            }
            offset += read
        }
    }
}
