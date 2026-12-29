package com.example.explorer.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object VaultCrypto {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "kryptic_explorer_vault_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val CHUNK_SIZE = 1024 * 1024 // 1 MB frames: ~16x fewer Keystore inits, 100% backward compatible

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun hashPin(pin: String, saltBase64: String? = null): Pair<String, String> {
        val salt = if (saltBase64.isNullOrBlank()) {
            ByteArray(16).also { SecureRandom().nextBytes(it) }
        } else {
            Base64.decode(saltBase64, Base64.NO_WRAP)
        }
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        val hash = digest.digest(pin.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(hash, Base64.NO_WRAP) to Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun verifyPin(pin: String, storedHash: String, storedSalt: String): Boolean {
        if (storedHash.isBlank() || storedSalt.isBlank()) return false
        val (computed, _) = hashPin(pin, storedSalt)
        return MessageDigest.isEqual(computed.toByteArray(Charsets.UTF_8), storedHash.toByteArray(Charsets.UTF_8))
    }

    fun encryptString(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + ct.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(ct, 0, combined, 1 + iv.size, ct.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun decryptString(encoded: String): String {
        if (encoded.isBlank()) return ""
        return runCatching {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLen = raw[0].toInt() and 0xFF
            val iv = raw.copyOfRange(1, 1 + ivLen)
            val ct = raw.copyOfRange(1 + ivLen, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
    }

    /**
     * Chunked AES-256-GCM encryption: each 1 MB frame stores [ivLen:1][iv][cipherLen:4][ciphertext+tag].
     * Backward compatible with older 64 KB frames because every frame encodes its own length.
     */
    suspend fun encryptStream(
        input: InputStream,
        output: OutputStream,
        onProgress: ((Long) -> Unit)? = null
    ): Long = withContext(Dispatchers.IO) {
        val key = getOrCreateKey()
        val bufIn = java.io.BufferedInputStream(input, CHUNK_SIZE)
        val out = DataOutputStream(java.io.BufferedOutputStream(output, CHUNK_SIZE))
        val buffer = ByteArray(CHUNK_SIZE)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        var totalPlainBytes = 0L

        while (true) {
            var filled = 0
            while (filled < buffer.size) {
                val read = bufIn.read(buffer, filled, buffer.size - filled)
                if (read <= 0) break
                filled += read
            }
            if (filled <= 0) break
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(buffer, 0, filled)
            out.writeByte(iv.size)
            out.write(iv)
            out.writeInt(encrypted.size)
            out.write(encrypted)
            totalPlainBytes += filled
            onProgress?.invoke(totalPlainBytes)
        }
        out.flush()
        totalPlainBytes
    }

    suspend fun decryptStream(
        input: InputStream,
        output: OutputStream,
        onProgress: ((Long) -> Unit)? = null
    ): Long = withContext(Dispatchers.IO) {
        val key = getOrCreateKey()
        val dataIn = DataInputStream(java.io.BufferedInputStream(input, CHUNK_SIZE))
        val bufOut = java.io.BufferedOutputStream(output, CHUNK_SIZE)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        var totalOut = 0L

        while (true) {
            val ivLen = try {
                dataIn.readUnsignedByte()
            } catch (_: java.io.EOFException) {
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
        totalOut
    }

    /**
     * Best-effort secure delete: overwrites file bytes with random data before unlinking.
     */
    suspend fun secureDelete(file: File): Boolean = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext false
        runCatching {
            val length = file.length()
            if (length > 0L) {
                val random = SecureRandom()
                val bufSize = minOf(length, 1024L * 1024L).toInt()
                val junk = ByteArray(bufSize)
                random.nextBytes(junk)
                java.io.RandomAccessFile(file, "rw").use { raf ->
                    if (length <= 5L * 1024L * 1024L) {
                        var remaining = length
                        while (remaining > 0L) {
                            val writeCount = minOf(remaining, junk.size.toLong()).toInt()
                            raf.write(junk, 0, writeCount)
                            remaining -= writeCount
                        }
                    } else {
                        // Encrypted blobs are AES-256-GCM framed; overwrite header + tail to destroy framing rapidly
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
