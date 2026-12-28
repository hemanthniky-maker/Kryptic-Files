package com.example.explorer.security

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.VaultDao
import com.example.explorer.core.VaultEntryEntity
import com.example.explorer.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

class VaultRepository(
    private val context: Context,
    private val vaultDao: VaultDao,
    private val settingsRepository: SettingsRepository
) {
    val entriesFlow: Flow<List<VaultEntryEntity>> = vaultDao.observeAll()

    private val vaultDir: File
        get() = File(context.filesDir, "private_vault").apply { mkdirs() }

    private val tempPreviewDir: File
        get() = File(context.cacheDir, "vault_preview").apply { mkdirs() }

    var lastUnlockedAtMs: Long = 0L

    suspend fun hasPin(): Boolean {
        val s = settingsRepository.current()
        return s.vaultPinHash.isNotBlank() && s.vaultPinSalt.isNotBlank()
    }

    suspend fun setupPin(pin: String) {
        val (hash, salt) = VaultCrypto.hashPin(pin)
        settingsRepository.setVaultPin(hash, salt)
        lastUnlockedAtMs = System.currentTimeMillis()
    }

    suspend fun verifyPin(pin: String): Boolean {
        val s = settingsRepository.current()
        val ok = VaultCrypto.verifyPin(pin, s.vaultPinHash, s.vaultPinSalt)
        if (ok) lastUnlockedAtMs = System.currentTimeMillis()
        return ok
    }

    suspend fun shouldAutoLock(): Boolean {
        val s = settingsRepository.current()
        if (lastUnlockedAtMs <= 0L) return true
        val elapsedMin = (System.currentTimeMillis() - lastUnlockedAtMs) / 60_000L
        return elapsedMin >= s.vaultAutoLockMinutes
    }

    suspend fun importAndEncrypt(
        sourceUri: Uri,
        deleteOriginalSaf: Boolean = false
    ): Result<VaultEntryEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val isDirectFile = sourceUri.scheme == "file" && !sourceUri.path.isNullOrBlank()
            val directFile = if (isDirectFile) File(sourceUri.path!!) else null
            val doc = if (!isDirectFile) DocumentFile.fromSingleUri(context, sourceUri) else null
            val name = directFile?.name?.takeIf { it.isNotBlank() }
                ?: doc?.name?.takeIf { it.isNotBlank() }
                ?: "vault_${System.currentTimeMillis()}"
            val mime = doc?.type ?: ExplorerFormatters.guessMimeType(name)
            val id = UUID.randomUUID().toString()
            val blobFile = File(vaultDir, "$id.enc")

            val plainSize = if (directFile != null && directFile.exists()) {
                FileInputStream(directFile).use { input ->
                    FileOutputStream(blobFile).use { out ->
                        VaultCrypto.encryptStream(input, out)
                    }
                }
            } else {
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(blobFile).use { out ->
                        VaultCrypto.encryptStream(input, out)
                    }
                } ?: error("Cannot read selected file.")
            }

            val entry = VaultEntryEntity(
                id = id,
                originalName = name,
                extension = ExplorerFormatters.extensionOf(name),
                mimeType = mime,
                sizeBytes = plainSize,
                originalUri = sourceUri.toString(),
                originalParentTreeUri = null,
                originalParentDocumentId = null,
                encryptedBlobPath = blobFile.absolutePath
            )
            vaultDao.upsert(entry)

            if (deleteOriginalSaf) {
                if (directFile != null) {
                    runCatching { directFile.delete() }
                } else {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, sourceUri) }
                }
            }
            entry
        }
    }

    suspend fun importAndEncryptFile(file: File): Result<VaultEntryEntity> =
        importAndEncrypt(Uri.fromFile(file), deleteOriginalSaf = false)

    suspend fun decryptToTempPreview(entry: VaultEntryEntity): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val blob = File(entry.encryptedBlobPath)
            require(blob.exists()) { "Encrypted file not found." }
            val safeName = entry.originalName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val outFile = File(tempPreviewDir, "${entry.id}_$safeName")
            FileInputStream(blob).use { input ->
                FileOutputStream(outFile).use { out ->
                    VaultCrypto.decryptStream(input, out)
                }
            }
            outFile
        }
    }

    suspend fun exportToSafUri(entry: VaultEntryEntity, targetUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val blob = File(entry.encryptedBlobPath)
                require(blob.exists()) { "Encrypted file not found." }
                FileInputStream(blob).use { input ->
                    context.contentResolver.openOutputStream(targetUri)?.use { out ->
                        VaultCrypto.decryptStream(input, out)
                    } ?: error("Cannot write destination file.")
                }
                Unit
            }
        }

    suspend fun secureDeleteEntry(entry: VaultEntryEntity): Boolean = withContext(Dispatchers.IO) {
        val blob = File(entry.encryptedBlobPath)
        val ok = VaultCrypto.secureDelete(blob)
        vaultDao.deleteById(entry.id)
        ok
    }

    fun wipePreviewCache() {
        runCatching { tempPreviewDir.deleteRecursively() }
    }
}
