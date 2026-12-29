package com.example.explorer.security

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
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

    private val tempThumbDir: File
        get() = File(context.cacheDir, "vault_thumbs").apply { mkdirs() }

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

    /**
     * Moves a file into Vault by default (encrypts, verifies output, then deletes the original
     * so no duplicate stays in public storage).
     */
    suspend fun importAndEncrypt(
        sourceUri: Uri,
        deleteOriginalSaf: Boolean = true
    ): Result<VaultEntryEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val isDirectFile = sourceUri.scheme == "file" && !sourceUri.path.isNullOrBlank()
            val directFile = if (isDirectFile) File(sourceUri.path!!) else null
            val doc = if (!isDirectFile) DocumentFile.fromSingleUri(context, sourceUri) else null
            val name = directFile?.name?.takeIf { it.isNotBlank() }
                ?: doc?.name?.takeIf { it.isNotBlank() }
                ?: "vault_${System.currentTimeMillis()}"
            val mime = doc?.type?.takeIf { it.isNotBlank() } ?: ExplorerFormatters.guessMimeType(name)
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

            check(blobFile.exists() && (plainSize == 0L || blobFile.length() > 0L)) {
                "Encryption verification failed."
            }

            // Pre-generate cached thumbnail for images before deleting original (fast!)
            if (directFile != null && directFile.exists()) {
                generateThumbnailFromSource(id, directFile, mime)
            }

            val entry = VaultEntryEntity(
                id = id,
                originalName = name,
                extension = ExplorerFormatters.extensionOf(name),
                mimeType = mime,
                sizeBytes = plainSize,
                originalUri = sourceUri.toString(),
                originalParentTreeUri = null,
                originalParentDocumentId = directFile?.parentFile?.absolutePath,
                encryptedBlobPath = blobFile.absolutePath
            )
            vaultDao.upsert(entry)

            if (deleteOriginalSaf) {
                val originalDeleted = if (directFile != null) {
                    val path = directFile.absolutePath
                    val deleted = runCatching { directFile.delete() }.getOrDefault(false)
                    if (deleted) {
                        runCatching {
                            MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
                        }
                    }
                    deleted
                } else {
                    val deletedDoc = runCatching {
                        DocumentsContract.deleteDocument(context.contentResolver, sourceUri)
                    }.getOrDefault(false)
                    if (deletedDoc) true
                    else {
                        runCatching { context.contentResolver.delete(sourceUri, null, null) > 0 }.getOrDefault(false)
                    }
                }
                if (!originalDeleted) {
                    // Roll back so moving to Vault never leaves an unencrypted duplicate behind
                    vaultDao.deleteById(entry.id)
                    runCatching { blobFile.delete() }
                    runCatching { File(tempThumbDir, "${entry.id}.jpg").delete() }
                    error("Could not remove original file. Check storage permission.")
                }
            }
            entry
        }
    }

    suspend fun importAndEncryptFile(file: File, moveToVault: Boolean = true): Result<VaultEntryEntity> =
        importAndEncrypt(Uri.fromFile(file), deleteOriginalSaf = moveToVault)

    private fun generateThumbnailFromSource(id: String, sourceFile: File, mime: String) {
        runCatching {
            val outThumb = File(tempThumbDir, "$id.jpg")
            if (outThumb.exists()) return
            val bmp = extractThumbnailBitmap(sourceFile, mime) ?: return
            FileOutputStream(outThumb).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            bmp.recycle()
        }
    }

    private fun extractThumbnailBitmap(file: File, mime: String): Bitmap? {
        val lowerMime = mime.lowercase()
        val ext = ExplorerFormatters.extensionOf(file.name)
        return when {
            lowerMime.startsWith("image/") || ext in ExplorerFormatters.imageExts -> {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                var sample = 1
                while (opts.outWidth / sample > 480 || opts.outHeight / sample > 480) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            }
            lowerMime.startsWith("video/") || ext in ExplorerFormatters.videoExts -> {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(file.absolutePath)
                    mmr.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: mmr.frameAtTime
                } catch (_: Throwable) {
                    null
                } finally {
                    runCatching { mmr.release() }
                }
            }
            lowerMime == "application/pdf" || ext == "pdf" -> {
                runCatching {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            if (renderer.pageCount <= 0) return@runCatching null
                            renderer.openPage(0).use { page ->
                                val w = 320
                                val h = (page.height * (w.toFloat() / page.width.coerceAtLeast(1))).toInt().coerceIn(200, 460)
                                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                out.eraseColor(AndroidColor.WHITE)
                                page.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                out
                            }
                        }
                    }
                }.getOrNull()
            }
            else -> null
        }
    }

    suspend fun getOrLoadThumbnail(entry: VaultEntryEntity): Bitmap? = withContext(Dispatchers.IO) {
        val cached = File(tempThumbDir, "${entry.id}.jpg")
        if (cached.exists() && cached.length() > 0L) {
            return@withContext runCatching { BitmapFactory.decodeFile(cached.absolutePath) }.getOrNull()
        }
        val mime = entry.mimeType.ifBlank { ExplorerFormatters.guessMimeType(entry.originalName) }
        val ext = ExplorerFormatters.extensionOf(entry.originalName)
        val supportsThumb = mime.startsWith("image/") || mime.startsWith("video/") || mime == "application/pdf" ||
            ext in ExplorerFormatters.imageExts || ext in ExplorerFormatters.videoExts || ext == "pdf"
        if (!supportsThumb) return@withContext null

        val safeName = entry.originalName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val hadPreviewBefore = File(tempPreviewDir, "${entry.id}_$safeName").exists()
        val previewFile = decryptToTempPreview(entry).getOrNull() ?: return@withContext null
        val bmp = extractThumbnailBitmap(previewFile, mime)
        if (bmp != null) {
            runCatching {
                FileOutputStream(cached).use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos) }
            }
        }
        // Don't leave large decrypted videos/files sitting in cache just from thumbnail loading
        if (!hadPreviewBefore) {
            runCatching { previewFile.delete() }
        }
        bmp
    }

    suspend fun decryptToTempPreview(entry: VaultEntryEntity): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val blob = File(entry.encryptedBlobPath)
            require(blob.exists()) { "Encrypted file not found." }
            val safeName = entry.originalName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val outFile = File(tempPreviewDir, "${entry.id}_$safeName")
            if (outFile.exists() && outFile.length() == entry.sizeBytes && entry.sizeBytes > 0L) {
                return@runCatching outFile
            }
            FileInputStream(blob).use { input ->
                FileOutputStream(outFile).use { out ->
                    VaultCrypto.decryptStream(input, out)
                }
            }
            outFile
        }
    }

    suspend fun restoreToDirectory(
        entry: VaultEntryEntity,
        targetDir: File,
        removeFromVault: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val blob = File(entry.encryptedBlobPath)
            require(blob.exists()) { "Encrypted file not found." }
            if (!targetDir.exists()) targetDir.mkdirs()
            val outFile = uniqueTargetFile(targetDir, entry.originalName)
            FileInputStream(blob).use { input ->
                FileOutputStream(outFile).use { out ->
                    VaultCrypto.decryptStream(input, out)
                }
            }
            check(outFile.exists() && (entry.sizeBytes == 0L || outFile.length() > 0L)) {
                "Restore verification failed."
            }
            runCatching {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(outFile.absolutePath),
                    arrayOf(entry.mimeType.ifBlank { ExplorerFormatters.guessMimeType(entry.originalName) }),
                    null
                )
            }
            if (removeFromVault) {
                VaultCrypto.secureDelete(blob)
                runCatching { File(tempThumbDir, "${entry.id}.jpg").delete() }
                vaultDao.deleteById(entry.id)
            }
            outFile
        }
    }

    suspend fun restoreToOriginalFolder(entry: VaultEntryEntity): Result<File> {
        val originalDir = entry.originalParentDocumentId?.let { File(it) }
            ?.takeIf { (it.exists() && it.canWrite()) || (!it.exists() && it.mkdirs()) }
        @Suppress("DEPRECATION")
        val fallback = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Restored")
        val target = originalDir ?: fallback
        return restoreToDirectory(entry, target, removeFromVault = true)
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
        runCatching { File(tempThumbDir, "${entry.id}.jpg").delete() }
        vaultDao.deleteById(entry.id)
        ok
    }

    fun wipePreviewCache() {
        runCatching { tempPreviewDir.deleteRecursively() }
        runCatching { tempThumbDir.deleteRecursively() }
    }

    private fun uniqueTargetFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($i)$ext")
            i++
        }
        return candidate
    }
}
