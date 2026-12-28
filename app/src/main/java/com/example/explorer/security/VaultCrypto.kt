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
    private const val CHUNK_SIZE = 64 * 1024 // 64 KB chunks for safe multi-GB video encryption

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
     * Chunked AES-256-GCM encryption: each 64 KB frame stores [ivLen:1][iv][cipherLen:4][ciphertext+tag].
     * Never buffers whole videos in memory.
     */
    suspend fun encryptStream(
        input: InputStream,
        output: OutputStream,
        onProgress: ((Long) -> Unit)? = null
    ): Long = withContext(Dispatchers.IO) {
        val key = getOrCreateKey()
        val out = DataOutputStream(output)
        val buffer = ByteArray(CHUNK_SIZE)
        var totalPlainBytes = 0L

        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            val plainChunk = if (read == buffer.size) buffer else buffer.copyOf(read)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainChunk)
            out.writeByte(iv.size)
            out.write(iv)
            out.writeInt(encrypted.size)
            out.write(encrypted)
            totalPlainBytes += read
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
        val dataIn = DataInputStream(input)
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
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(enc)
            output.write(plain)
            totalOut += plain.size
            onProgress?.invoke(totalOut)
        }
        output.flush()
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
                val junk = ByteArray(64 * 1024)
                java.io.RandomAccessFile(file, "rws").use { raf ->
                    var remaining = length
                    while (remaining > 0L) {
                        random.nextBytes(junk)
                        val writeCount = minOf(remaining, junk.size.toLong()).toInt()
                        raf.write(junk, 0, writeCount)
                        remaining -= writeCount
                    }
                    raf.fd.sync()
                }
            }
            file.delete()
        }.getOrDefault(false)
    }
}
