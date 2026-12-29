package com.example.explorer.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object VaultCrypto {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "kryptic_explorer_vault_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    // V2 envelope stream: 2 MB frames encrypted with pure CPU AES-GCM (only 1 Keystore unwrap per file)
    private val MAGIC_V2 = byteArrayOf('K'.code.toByte(), 'V'.code.toByte(), '2'.code.toByte(), 0x00)
    private const val MODE_KEYSTORE_ENVELOPE = 0
    private const val MODE_DIRECT_KEY_ENVELOPE = 1
    private const val CHUNK_SIZE_V2 = 2 * 1024 * 1024

    private const val PIN_KDF_PREFIX = "pbkdf2v1"
    private const val PIN_KDF_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256

    private val secureRandom = SecureRandom()

    @Volatile
    private var cachedKeystoreKey: SecretKey? = null

    private fun getOrCreateKey(): SecretKey {
        cachedKeystoreKey?.let { return it }
        synchronized(this) {
            cachedKeystoreKey?.let { return it }
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                cachedKeystoreKey = existing
                return existing
            }

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_LENGTH_BITS)
                .build()
            generator.init(spec)
            return generator.generateKey().also { cachedKeystoreKey = it }
        }
    }

    fun generateRandomAesKey(): SecretKey {
        val raw = ByteArray(32)
        secureRandom.nextBytes(raw)
        return SecretKeySpec(raw, "AES")
    }

    fun keyFromBytes(raw: ByteArray): SecretKey {
        require(raw.size == 32) { "Expected 256-bit AES key" }
        return SecretKeySpec(raw, "AES")
    }

    fun generateSalt(bytes: Int = 16): ByteArray = ByteArray(bytes).also { secureRandom.nextBytes(it) }

    fun generateRecoveryCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val groups = (0 until 4).map {
            buildString(4) {
                repeat(4) {
                    append(alphabet[secureRandom.nextInt(alphabet.length)])
                }
            }
        }
        return groups.joinToString("-")
    }

    fun deriveAesKeyFromSecret(
        secret: String,
        salt: ByteArray,
        iterations: Int = PIN_KDF_ITERATIONS
    ): SecretKey {
        val normalized = secret.trim()
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(normalized.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        return try {
            val bytes = factory.generateSecret(spec).encoded
            SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    fun hashPin(pin: String, saltBase64: String? = null): Pair<String, String> {
        val salt = if (saltBase64.isNullOrBlank()) {
            generateSalt(16)
        } else {
            Base64.decode(saltBase64, Base64.NO_WRAP)
        }
        val derived = deriveAesKeyFromSecret(pin, salt, PIN_KDF_ITERATIONS).encoded
        val encodedHash = "$PIN_KDF_PREFIX$$PIN_KDF_ITERATIONS$${Base64.encodeToString(derived, Base64.NO_WRAP)}"
        return encodedHash to Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun verifyPin(pin: String, storedHash: String, storedSalt: String): Boolean {
        if (storedHash.isBlank() || storedSalt.isBlank()) return false
        val salt = runCatching { Base64.decode(storedSalt, Base64.NO_WRAP) }.getOrNull() ?: return false
        if (storedHash.startsWith("$PIN_KDF_PREFIX$")) {
            val parts = storedHash.split('$')
            if (parts.size != 3) return false
            val iters = parts[1].toIntOrNull()?.coerceIn(10_000, 1_000_000) ?: return false
            val expected = runCatching { Base64.decode(parts[2], Base64.NO_WRAP) }.getOrNull() ?: return false
            val actual = deriveAesKeyFromSecret(pin, salt, iters).encoded
            return MessageDigest.isEqual(actual, expected)
        }
        // Backward compatibility for legacy single-round SHA-256 PINs
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        val legacyActual = Base64.encodeToString(digest.digest(pin.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        return MessageDigest.isEqual(
            legacyActual.toByteArray(Charsets.UTF_8),
            storedHash.toByteArray(Charsets.UTF_8)
        )
    }

    fun isLegacyPinHash(storedHash: String): Boolean =
        storedHash.isNotBlank() && !storedHash.startsWith("$PIN_KDF_PREFIX$")

    fun encryptBytesWithKey(plain: ByteArray, key: SecretKey): ByteArray {
        val iv = generateSalt(12)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plain)
        return ByteArray(1 + iv.size + ct.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(ct, 0, this, 1 + iv.size, ct.size)
        }
    }

    fun decryptBytesWithKey(blob: ByteArray, key: SecretKey): ByteArray {
        require(blob.size > 2) { "Corrupt encrypted payload." }
        val ivLen = blob[0].toInt() and 0xFF
        require(ivLen in 8..32 && blob.size > 1 + ivLen) { "Invalid IV header." }
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val ct = blob.copyOfRange(1 + ivLen, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }

    fun encryptStringWithKey(plaintext: String, key: SecretKey): String {
        if (plaintext.isEmpty()) return ""
        return Base64.encodeToString(
            encryptBytesWithKey(plaintext.toByteArray(Charsets.UTF_8), key),
            Base64.NO_WRAP
        )
    }

    fun decryptStringWithKey(encoded: String, key: SecretKey): String? {
        if (encoded.isBlank()) return null
        return runCatching {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            String(decryptBytesWithKey(raw, key), Charsets.UTF_8)
        }.getOrNull()
    }

    fun encryptBytesKeystore(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain)
        return ByteArray(1 + iv.size + ct.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(ct, 0, this, 1 + iv.size, ct.size)
        }
    }

    fun decryptBytesKeystore(blob: ByteArray): ByteArray {
        require(blob.size > 2) { "Corrupt encrypted payload." }
        val ivLen = blob[0].toInt() and 0xFF
        require(ivLen in 8..32 && blob.size > 1 + ivLen) { "Invalid IV header." }
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val ct = blob.copyOfRange(1 + ivLen, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }

    fun encryptString(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        return runCatching {
            Base64.encodeToString(encryptBytesKeystore(plaintext.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun decryptString(encoded: String): String {
        if (encoded.isBlank()) return ""
        return runCatching {
            String(decryptBytesKeystore(Base64.decode(encoded, Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun frameAad(chunkIndex: Long, isFinal: Boolean): ByteArray =
        ByteBuffer.allocate(9)
            .putLong(chunkIndex)
            .put(if (isFinal) 1.toByte() else 0.toByte())
            .array()

    /**
     * Envelope AES-256-GCM v2 stream encryption:
     * - Wraps a random 256-bit DEK once with either AndroidKeyStore OR caller-supplied Portable Master Key
     * - Encrypts 2 MB chunks in CPU RAM with AAD(chunkIndex, isFinal) to prevent truncation or reordering.
     */
    suspend fun encryptStream(
        input: InputStream,
        output: OutputStream,
        wrappingKey: SecretKey? = null,
        onProgress: ((Long) -> Unit)? = null
    ): Long = withContext(Dispatchers.IO) {
        val dek = generateRandomAesKey()
        val wrappedDek = if (wrappingKey != null) {
            encryptBytesWithKey(dek.encoded, wrappingKey)
        } else {
            encryptBytesKeystore(dek.encoded)
        }

        val bufIn = BufferedInputStream(input, CHUNK_SIZE_V2)
        val out = DataOutputStream(BufferedOutputStream(output, CHUNK_SIZE_V2))
        out.write(MAGIC_V2)
        out.writeByte(if (wrappingKey != null) MODE_DIRECT_KEY_ENVELOPE else MODE_KEYSTORE_ENVELOPE)
        out.writeInt(wrappedDek.size)
        out.write(wrappedDek)

        val currentBuf = ByteArray(CHUNK_SIZE_V2)
        val nextBuf = ByteArray(CHUNK_SIZE_V2)

        fun readChunk(dst: ByteArray): Int {
            var filled = 0
            while (filled < dst.size) {
                val read = bufIn.read(dst, filled, dst.size - filled)
                if (read <= 0) break
                filled += read
            }
            return filled
        }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        var currentLen = readChunk(currentBuf)
        var totalPlainBytes = 0L
        var chunkIndex = 0L

        if (currentLen == 0) {
            // Empty 0-byte file: still emit a signed empty final frame so integrity is authenticated
            val iv = generateSalt(12)
            cipher.init(Cipher.ENCRYPT_MODE, dek, GCMParameterSpec(128, iv))
            cipher.updateAAD(frameAad(0L, true))
            val encrypted = cipher.doFinal(ByteArray(0))
            out.writeByte(1) // isFinal = 1
            out.writeByte(iv.size)
            out.write(iv)
            out.writeInt(encrypted.size)
            out.write(encrypted)
        } else {
            while (currentLen > 0) {
                val nextLen = readChunk(nextBuf)
                val isFinal = nextLen <= 0
                val iv = generateSalt(12)
                cipher.init(Cipher.ENCRYPT_MODE, dek, GCMParameterSpec(128, iv))
                cipher.updateAAD(frameAad(chunkIndex, isFinal))
                val encrypted = cipher.doFinal(currentBuf, 0, currentLen)

                out.writeByte(if (isFinal) 1 else 0)
                out.writeByte(iv.size)
                out.write(iv)
                out.writeInt(encrypted.size)
                out.write(encrypted)

                totalPlainBytes += currentLen
                onProgress?.invoke(totalPlainBytes)
                chunkIndex++

                if (isFinal) break
                System.arraycopy(nextBuf, 0, currentBuf, 0, nextLen)
                currentLen = nextLen
            }
        }
        out.flush()
        totalPlainBytes
    }

    /**
     * Backward-compatible stream decryption supporting both KV2 envelope streams and legacy v1 streams.
     */
    suspend fun decryptStream(
        input: InputStream,
        output: OutputStream,
        wrappingKey: SecretKey? = null,
        onProgress: ((Long) -> Unit)? = null
    ): Long = withContext(Dispatchers.IO) {
        val pushback = PushbackInputStream(BufferedInputStream(input, CHUNK_SIZE_V2), MAGIC_V2.size)
        val header = ByteArray(MAGIC_V2.size)
        var headerRead = 0
        while (headerRead < MAGIC_V2.size) {
            val r = pushback.read(header, headerRead, MAGIC_V2.size - headerRead)
            if (r <= 0) break
            headerRead += r
        }

        if (headerRead == MAGIC_V2.size && header.contentEquals(MAGIC_V2)) {
            decryptStreamV2(pushback, output, wrappingKey, onProgress)
        } else {
            if (headerRead > 0) {
                pushback.unread(header, 0, headerRead)
            }
            decryptStreamLegacyV1(pushback, output, onProgress)
        }
    }

    private fun decryptStreamV2(
        input: InputStream,
        output: OutputStream,
        wrappingKey: SecretKey?,
        onProgress: ((Long) -> Unit)?
    ): Long {
        val dataIn = DataInputStream(input)
        val bufOut = BufferedOutputStream(output, CHUNK_SIZE_V2)

        val mode = dataIn.readUnsignedByte()
        val wrappedLen = dataIn.readInt()
        require(wrappedLen in 16..4096) { "Invalid Vault envelope header." }
        val wrappedDek = ByteArray(wrappedLen)
        dataIn.readFully(wrappedDek)

        val dekBytes = when (mode) {
            MODE_KEYSTORE_ENVELOPE -> decryptBytesKeystore(wrappedDek)
            MODE_DIRECT_KEY_ENVELOPE -> {
                val wk = wrappingKey ?: error("Vault key required to decrypt portable file.")
                decryptBytesWithKey(wrappedDek, wk)
            }
            else -> error("Unsupported Vault format mode: $mode")
        }
        val dek = SecretKeySpec(dekBytes, "AES")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        var totalOut = 0L
        var chunkIndex = 0L
        var sawFinal = false

        while (!sawFinal) {
            val isFinal = dataIn.readUnsignedByte() == 1
            val ivLen = dataIn.readUnsignedByte()
            require(ivLen in 8..32) { "Corrupt frame IV." }
            val iv = ByteArray(ivLen)
            dataIn.readFully(iv)
            val encLen = dataIn.readInt()
            require(encLen in 16..(CHUNK_SIZE_V2 + 1024)) { "Corrupt frame length." }
            val enc = ByteArray(encLen)
            dataIn.readFully(enc)

            cipher.init(Cipher.DECRYPT_MODE, dek, GCMParameterSpec(128, iv))
            cipher.updateAAD(frameAad(chunkIndex, isFinal))
            val plain = cipher.doFinal(enc)
            if (plain.isNotEmpty()) {
                bufOut.write(plain)
                totalOut += plain.size
                onProgress?.invoke(totalOut)
            }
            chunkIndex++
            if (isFinal) sawFinal = true
        }
        bufOut.flush()
        check(sawFinal) { "Encrypted Vault file appears truncated." }
        return totalOut
    }

    private fun decryptStreamLegacyV1(
        input: InputStream,
        output: OutputStream,
        onProgress: ((Long) -> Unit)?
    ): Long {
        val key = getOrCreateKey()
        val dataIn = DataInputStream(input)
        val bufOut = BufferedOutputStream(output, 1024 * 1024)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        var totalOut = 0L

        while (true) {
            val ivLen = try {
                dataIn.readUnsignedByte()
            } catch (_: EOFException) {
                break
            }
            val iv = ByteArray(ivLen)
            dataIn.readFully(iv)
            val encLen = dataIn.readInt()
            val enc = ByteArray(encLen)
            dataIn.readFully(enc)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(enc)
            bufOut.write(plain)
            totalOut += plain.size
            onProgress?.invoke(totalOut)
        }
        bufOut.flush()
        return totalOut
    }

    /**
     * Best-effort secure delete: overwrites file bytes with random data before unlinking.
     */
    suspend fun secureDelete(file: File): Boolean = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext false
        runCatching {
            val length = file.length()
            if (length > 0L) {
                val bufSize = minOf(length, 1024L * 1024L).toInt()
                val junk = ByteArray(bufSize)
                secureRandom.nextBytes(junk)
                java.io.RandomAccessFile(file, "rw").use { raf ->
                    if (length <= 5L * 1024L * 1024L) {
                        var remaining = length
                        while (remaining > 0L) {
                            val writeCount = minOf(remaining, junk.size.toLong()).toInt()
                            raf.write(junk, 0, writeCount)
                            remaining -= writeCount
                        }
                    } else {
                        val headBytes = minOf(length, 4L * 1024L * 1024L)
                        var remHead = headBytes
                        while (remHead > 0L) {
                            val writeCount = minOf(remHead, junk.size.toLong()).toInt()
                            raf.write(junk, 0, writeCount)
                            remHead -= writeCount
                        }
                        val tailLen = minOf(length, 1024L * 1024L)
                        val tailStart = (length - tailLen).coerceAtLeast(0L)
                        if (tailStart >= headBytes) {
                            raf.seek(tailStart)
                            raf.write(junk, 0, tailLen.toInt())
                        }
                    }
                    raf.fd.sync()
                }
            }
            file.delete()
        }.getOrDefault(false)
    }
}
