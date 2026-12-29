package com.example.explorer.security

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Base64
import android.util.LruCache
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.VaultDao
import com.example.explorer.core.VaultEntryEntity
import com.example.explorer.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.SecretKey

data class VaultRestoreOutcome(
    val restoredFile: File?,
    val folderLabel: String,
    val usedFallbackFolder: Boolean
)

data class VaultBatchResult(
    val succeededCount: Int,
    val failedCount: Int,
    val removedSourceUris: List<Uri>,
    val lastError: String?
)

class VaultRepository(
    private val context: Context,
    private val vaultDao: VaultDao,
    private val settingsRepository: SettingsRepository
) {
    val entriesFlow: Flow<List<VaultEntryEntity>> = vaultDao.observeAll()

    private val vaultDir: File
        get() = File(context.filesDir, "private_vault").apply { mkdirs() }

    private val privateThumbDir: File
        get() = File(context.filesDir, "private_vault_thumbs").apply { mkdirs() }

    private val tempPreviewDir: File
        get() = File(context.cacheDir, "vault_preview").apply { mkdirs() }

    private val legacyTempThumbDir: File
        get() = File(context.cacheDir, "vault_thumbs")

    private val keyCacheFile: File
        get() = File(vaultDir, "pmk_ks.bin")

    private val portableRootDir: File
        @Suppress("DEPRECATION")
        get() = File(Environment.getExternalStorageDirectory(), ".KrypticVault")

    private val portableBlobsDir: File
        get() = File(portableRootDir, "blobs")

    private val portableThumbsDir: File
        get() = File(portableRootDir, "thumbs")

    private val portableKeyBundleFile: File
        get() = File(portableRootDir, "vault_key.json")

    private val portableManifestFile: File
        get() = File(portableRootDir, "vault_manifest.json.enc")

    private val manifestMutex = Mutex()

    @Volatile
    private var activePortableMasterKey: SecretKey? = null

    private val thumbMemoryCache = object : LruCache<String, Bitmap>(28 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    var lastUnlockedAtMs: Long = 0L

    private fun canWritePortableRoot(): Boolean {
        val dir = portableRootDir
        if (!dir.exists() && !dir.mkdirs()) return false
        if (!dir.isDirectory || !dir.canWrite()) return false
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        portableBlobsDir.mkdirs()
        portableThumbsDir.mkdirs()
        return portableBlobsDir.exists() && portableThumbsDir.exists()
    }

    fun hasPortableBackupOnStorage(): Boolean =
        portableKeyBundleFile.exists() && portableManifestFile.exists()

    suspend fun getPortableBackupEntryCount(): Int = withContext(Dispatchers.IO) {
        if (!hasPortableBackupOnStorage()) return@withContext 0
        // If we already have PMK, return exact count; otherwise report blob count hint
        val pmk = getOrLoadPortableMasterKey()
        if (pmk != null) {
            runCatching { readPortableManifest(pmk).size }.getOrDefault(0)
        } else {
            portableBlobsDir.listFiles { f -> f.isFile && f.name.endsWith(".enc") }?.size ?: 0
        }
    }

    private fun getOrLoadPortableMasterKey(): SecretKey? {
        activePortableMasterKey?.let { return it }
        if (!keyCacheFile.exists()) return null
        return runCatching {
            val raw = VaultCrypto.decryptBytesKeystore(keyCacheFile.readBytes())
            VaultCrypto.keyFromBytes(raw).also { activePortableMasterKey = it }
        }.getOrNull()
    }

    private fun saveKeystoreWrappedMasterKey(pmk: SecretKey) {
        runCatching {
            vaultDir.mkdirs()
            keyCacheFile.writeBytes(VaultCrypto.encryptBytesKeystore(pmk.encoded))
        }
        activePortableMasterKey = pmk
    }

    suspend fun hasPin(): Boolean {
        val s = settingsRepository.current()
        return s.vaultPinHash.isNotBlank() && s.vaultPinSalt.isNotBlank()
    }

    suspend fun setupPin(pin: String) {
        val (hash, salt) = VaultCrypto.hashPin(pin)
        settingsRepository.setVaultPin(hash, salt)
        lastUnlockedAtMs = System.currentTimeMillis()
        // If portable mode is already enabled or backup exists, ensure key bundle exists
        if (settingsRepository.current().vaultPortableEnabled && canWritePortableRoot()) {
            ensurePortableBundleInitialized(pin)
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val s = settingsRepository.current()
        val ok = VaultCrypto.verifyPin(pin, s.vaultPinHash, s.vaultPinSalt)
        if (ok) {
            lastUnlockedAtMs = System.currentTimeMillis()
            if (VaultCrypto.isLegacyPinHash(s.vaultPinHash)) {
                val (upgradedHash, newSalt) = VaultCrypto.hashPin(pin)
                settingsRepository.setVaultPin(upgradedHash, newSalt)
            }
            if (portableKeyBundleFile.exists() && activePortableMasterKey == null) {
                unwrapPortableKeyWithPin(pin)?.let { saveKeystoreWrappedMasterKey(it) }
            }
        }
        return ok
    }

    suspend fun verifyRecoveryCode(code: String): Boolean {
        val normalized = code.trim().uppercase()
        if (normalized.isBlank()) return false
        if (portableKeyBundleFile.exists()) {
            val unwrapped = unwrapPortableKeyWithRecoveryCode(normalized)
            if (unwrapped != null) {
                saveKeystoreWrappedMasterKey(unwrapped)
                lastUnlockedAtMs = System.currentTimeMillis()
                return true
            }
        }
        val stored = settingsRepository.current().vaultRecoveryCode.trim().uppercase()
        if (stored.isNotBlank() && stored == normalized) {
            lastUnlockedAtMs = System.currentTimeMillis()
            return true
        }
        return false
    }

    suspend fun recoverPortableVaultAfterReinstall(secret: String, useRecoveryCode: Boolean): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(hasPortableBackupOnStorage()) { "No portable Vault backup found on storage." }
                val pmk = if (useRecoveryCode) {
                    unwrapPortableKeyWithRecoveryCode(secret.trim().uppercase())
                } else {
                    unwrapPortableKeyWithPin(secret.trim())
                } ?: error(if (useRecoveryCode) "Invalid recovery key." else "Incorrect Vault PIN.")

                saveKeystoreWrappedMasterKey(pmk)
                if (!useRecoveryCode) {
                    val (hash, salt) = VaultCrypto.hashPin(secret.trim())
                    settingsRepository.setVaultPin(hash, salt)
                } else {
                    if (!hasPin()) {
                        val (hash, salt) = VaultCrypto.hashPin("0000")
                        settingsRepository.setVaultPin(hash, salt)
                    }
                    settingsRepository.setVaultRecoveryCode(secret.trim().uppercase())
                }
                settingsRepository.setVaultPortableEnabled(true)

                val recovered = readPortableManifest(pmk)
                recovered.forEach { entry ->
                    vaultDao.upsert(entry)
                }
                lastUnlockedAtMs = System.currentTimeMillis()
                recovered.size
            }
        }

    suspend fun resetPinWithRecoveryCode(recoveryCode: String, newPin: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ok = verifyRecoveryCode(recoveryCode)
                require(ok) { "Invalid recovery key." }
                val (hash, salt) = VaultCrypto.hashPin(newPin)
                settingsRepository.setVaultPin(hash, salt)
                val pmk = getOrLoadPortableMasterKey()
                if (pmk != null && canWritePortableRoot()) {
                    writePortableKeyBundle(pmk, newPin, settingsRepository.current().vaultRecoveryCode.ifBlank { recoveryCode.trim().uppercase() })
                }
                lastUnlockedAtMs = System.currentTimeMillis()
            }
        }

    private fun unwrapPortableKeyWithPin(pin: String): SecretKey? = runCatching {
        val json = JSONObject(portableKeyBundleFile.readText(Charsets.UTF_8))
        val salt = Base64.decode(json.getString("pinSalt"), Base64.NO_WRAP)
        val iters = json.optInt("pinIterations", 100_000)
        val wrapped = Base64.decode(json.getString("pinWrappedMasterKey"), Base64.NO_WRAP)
        val kek = VaultCrypto.deriveAesKeyFromSecret(pin, salt, iters)
        val raw = VaultCrypto.decryptBytesWithKey(wrapped, kek)
        VaultCrypto.keyFromBytes(raw)
    }.getOrNull()

    private fun unwrapPortableKeyWithRecoveryCode(code: String): SecretKey? = runCatching {
        val json = JSONObject(portableKeyBundleFile.readText(Charsets.UTF_8))
        val salt = Base64.decode(json.getString("recSalt"), Base64.NO_WRAP)
        val iters = json.optInt("recIterations", 100_000)
        val wrapped = Base64.decode(json.getString("recWrappedMasterKey"), Base64.NO_WRAP)
        val kek = VaultCrypto.deriveAesKeyFromSecret(code.trim().uppercase(), salt, iters)
        val raw = VaultCrypto.decryptBytesWithKey(wrapped, kek)
        VaultCrypto.keyFromBytes(raw)
    }.getOrNull()

    private fun writePortableKeyBundle(pmk: SecretKey, pin: String, recoveryCode: String) {
        canWritePortableRoot()
        val pinSalt = VaultCrypto.generateSalt(16)
        val pinKek = VaultCrypto.deriveAesKeyFromSecret(pin, pinSalt, 100_000)
        val pinWrapped = VaultCrypto.encryptBytesWithKey(pmk.encoded, pinKek)

        val recSalt = VaultCrypto.generateSalt(16)
        val recKek = VaultCrypto.deriveAesKeyFromSecret(recoveryCode.trim().uppercase(), recSalt, 100_000)
        val recWrapped = VaultCrypto.encryptBytesWithKey(pmk.encoded, recKek)

        val json = JSONObject().apply {
            put("version", 1)
            put("pinSalt", Base64.encodeToString(pinSalt, Base64.NO_WRAP))
            put("pinIterations", 100_000)
            put("pinWrappedMasterKey", Base64.encodeToString(pinWrapped, Base64.NO_WRAP))
            put("recSalt", Base64.encodeToString(recSalt, Base64.NO_WRAP))
            put("recIterations", 100_000)
            put("recWrappedMasterKey", Base64.encodeToString(recWrapped, Base64.NO_WRAP))
        }
        portableKeyBundleFile.writeText(json.toString(2), Charsets.UTF_8)
    }

    private suspend fun ensurePortableBundleInitialized(pin: String): Pair<SecretKey, String> {
        val existingPmk = getOrLoadPortableMasterKey()
        val existingRec = settingsRepository.current().vaultRecoveryCode.ifBlank {
            VaultCrypto.generateRecoveryCode().also { settingsRepository.setVaultRecoveryCode(it) }
        }
        val pmk = existingPmk ?: VaultCrypto.generateRandomAesKey().also { saveKeystoreWrappedMasterKey(it) }
        writePortableKeyBundle(pmk, pin, existingRec)
        return pmk to existingRec
    }

    suspend fun enablePortableMode(pin: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(verifyPin(pin)) { "Incorrect Vault PIN." }
            require(canWritePortableRoot()) {
                "Grant All Files Access in Settings so Portable Vault can survive app uninstall."
            }
            val (pmk, recCode) = ensurePortableBundleInitialized(pin)
            settingsRepository.setVaultPortableEnabled(true)

            // Migrate existing private Vault blobs & thumbnails into Portable Vault so every file is protected
            val entries = vaultDao.getAll()
            val updated = mutableListOf<VaultEntryEntity>()
            for (entry in entries) {
                val srcBlob = File(entry.encryptedBlobPath)
                val dstBlob = File(portableBlobsDir, "${entry.id}.enc")
                val migEntry = if (srcBlob.exists() && srcBlob.canonicalPath != dstBlob.canonicalPath) {
                    val tmpPlain = File(tempPreviewDir, "mig_${entry.id}")
                    try {
                        FileInputStream(srcBlob).use { inp ->
                            FileOutputStream(tmpPlain).use { out ->
                                VaultCrypto.decryptStream(inp, out, pmk)
                            }
                        }
                        FileInputStream(tmpPlain).use { inp ->
                            FileOutputStream(dstBlob).use { out ->
                                VaultCrypto.encryptStream(inp, out, wrappingKey = pmk)
                            }
                        }
                        VaultCrypto.secureDelete(srcBlob)
                        entry.copy(encryptedBlobPath = dstBlob.absolutePath)
                    } finally {
                        runCatching { tmpPlain.delete() }
                    }
                } else entry

                // Migrate thumbnail too
                val privThumb = File(privateThumbDir, "${entry.id}.tenc")
                val portThumb = File(portableThumbsDir, "${entry.id}.tenc")
                if (privThumb.exists() && !portThumb.exists()) {
                    runCatching {
                        val plainThumb = VaultCrypto.decryptBytesKeystore(privThumb.readBytes())
                        portThumb.writeBytes(VaultCrypto.encryptBytesWithKey(plainThumb, pmk))
                        privThumb.delete()
                    }
                }
                vaultDao.upsert(migEntry)
                updated += migEntry
            }
            syncPortableManifest(pmk)
            recCode
        }
    }

    suspend fun disablePortableMode(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val pmk = getOrLoadPortableMasterKey()
            val entries = vaultDao.getAll()
            var moved = 0
            for (entry in entries) {
                val srcBlob = File(entry.encryptedBlobPath)
                val dstBlob = File(vaultDir, "${entry.id}.enc")
                if (srcBlob.exists() && srcBlob.canonicalPath != dstBlob.canonicalPath) {
                    val tmpPlain = File(tempPreviewDir, "mig_priv_${entry.id}")
                    try {
                        FileInputStream(srcBlob).use { inp ->
                            FileOutputStream(tmpPlain).use { out ->
                                VaultCrypto.decryptStream(inp, out, pmk)
                            }
                        }
                        FileInputStream(tmpPlain).use { inp ->
                            FileOutputStream(dstBlob).use { out ->
                                VaultCrypto.encryptStream(inp, out, wrappingKey = null)
                            }
                        }
                        VaultCrypto.secureDelete(srcBlob)
                        vaultDao.upsert(entry.copy(encryptedBlobPath = dstBlob.absolutePath))
                        moved++
                    } finally {
                        runCatching { tmpPlain.delete() }
                    }
                }
                val portThumb = File(portableThumbsDir, "${entry.id}.tenc")
                val privThumb = File(privateThumbDir, "${entry.id}.tenc")
                if (portThumb.exists() && pmk != null) {
                    runCatching {
                        val plainThumb = VaultCrypto.decryptBytesWithKey(portThumb.readBytes(), pmk)
                        privThumb.writeBytes(VaultCrypto.encryptBytesKeystore(plainThumb))
                        portThumb.delete()
                    }
                }
            }
            settingsRepository.setVaultPortableEnabled(false)
            runCatching { portableManifestFile.delete() }
            runCatching { portableKeyBundleFile.delete() }
            moved
        }
    }

    suspend fun refreshPortableManifest() {
        syncPortableManifest()
    }

    private suspend fun syncPortableManifest(pmk: SecretKey? = getOrLoadPortableMasterKey()) {
        val key = pmk ?: return
        if (!settingsRepository.current().vaultPortableEnabled) return
        if (!canWritePortableRoot()) return
        manifestMutex.withLock {
            val entries = vaultDao.getAll()
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("originalName", e.originalName)
                        put("extension", e.extension)
                        put("mimeType", e.mimeType)
                        put("sizeBytes", e.sizeBytes)
                        put("originalUri", e.originalUri ?: "")
                        put("originalParentTreeUri", e.originalParentTreeUri ?: "")
                        put("originalParentDocumentId", e.originalParentDocumentId ?: "")
                        put("encryptedBlobPath", e.encryptedBlobPath)
                        put("addedAtMs", e.addedAtMs)
                    }
                )
            }
            val encrypted = VaultCrypto.encryptBytesWithKey(arr.toString().toByteArray(Charsets.UTF_8), key)
            val tmp = File(portableRootDir, "vault_manifest.json.enc.tmp")
            tmp.writeBytes(encrypted)
            if (!tmp.renameTo(portableManifestFile)) {
                portableManifestFile.writeBytes(encrypted)
                runCatching { tmp.delete() }
            }
        }
    }

    private fun readPortableManifest(pmk: SecretKey): List<VaultEntryEntity> {
        if (!portableManifestFile.exists()) return emptyList()
        val raw = VaultCrypto.decryptBytesWithKey(portableManifestFile.readBytes(), pmk)
        val arr = JSONArray(String(raw, Charsets.UTF_8))
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.getString("id")
                val blobCandidate = o.optString("encryptedBlobPath")
                    .takeIf { it.isNotBlank() && File(it).exists() }
                    ?: File(portableBlobsDir, "$id.enc").absolutePath
                if (File(blobCandidate).exists()) {
                    add(
                        VaultEntryEntity(
                            id = id,
                            originalName = o.getString("originalName"),
                            extension = o.optString("extension"),
                            mimeType = o.optString("mimeType"),
                            sizeBytes = o.optLong("sizeBytes"),
                            originalUri = o.optString("originalUri").ifBlank { null },
                            originalParentTreeUri = o.optString("originalParentTreeUri").ifBlank { null },
                            originalParentDocumentId = o.optString("originalParentDocumentId").ifBlank { null },
                            encryptedBlobPath = blobCandidate,
                            addedAtMs = o.optLong("addedAtMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }
    }

    suspend fun shouldAutoLock(): Boolean {
        val s = settingsRepository.current()
        if (lastUnlockedAtMs <= 0L) return true
        if (s.vaultAutoLockMinutes <= 0) return true
        val elapsedMin = (System.currentTimeMillis() - lastUnlockedAtMs) / 60_000L
        return elapsedMin >= s.vaultAutoLockMinutes
    }

    private fun resolveOriginalParent(
        sourceUri: Uri,
        explicitParentTreeUri: Uri? = null,
        explicitParentDocId: String? = null
    ): Pair<String?, String?> {
        if (explicitParentTreeUri != null) {
            val docId = explicitParentDocId ?: runCatching {
                val d = DocumentsContract.getDocumentId(sourceUri)
                if (d.contains('/')) d.substringBeforeLast('/') else DocumentsContract.getTreeDocumentId(explicitParentTreeUri)
            }.getOrNull()
            return explicitParentTreeUri.toString() to docId
        }
        if (sourceUri.scheme == "file" && !sourceUri.path.isNullOrBlank()) {
            return null to File(sourceUri.path!!).parentFile?.absolutePath
        }
        if (sourceUri.scheme == "content") {
            val resolvedPath = runCatching {
                @Suppress("DEPRECATION")
                val cols = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    arrayOf(MediaStore.MediaColumns.DATA)
                }
                context.contentResolver.query(sourceUri, cols, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val dataIdx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                        val dataPath = if (dataIdx >= 0 && !c.isNull(dataIdx)) c.getString(dataIdx) else null
                        if (!dataPath.isNullOrBlank()) {
                            File(dataPath).parentFile?.absolutePath
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val relIdx = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                            val rel = if (relIdx >= 0 && !c.isNull(relIdx)) c.getString(relIdx) else null
                            rel?.trimEnd('/')?.takeIf { it.isNotBlank() }?.let {
                                @Suppress("DEPRECATION")
                                File(Environment.getExternalStorageDirectory(), it).absolutePath
                            }
                        } else null
                    } else null
                }
            }.getOrNull()
            if (!resolvedPath.isNullOrBlank()) {
                return null to resolvedPath
            }
        }
        return null to null
    }

    /**
     * Moves a file into Vault using fast v2 envelope AES-256-GCM encryption.
     * Supports Portable Uninstall-Safe mode when enabled, persists encrypted thumbnails
     * outside cacheDir, and captures exact original folder path across file/MediaStore/SAF URIs.
     */
    suspend fun importAndEncrypt(
        sourceUri: Uri,
        deleteOriginalSaf: Boolean = true,
        originalParentTreeUri: Uri? = null,
        originalParentDocId: String? = null,
        deferManifestSync: Boolean = false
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

            val settings = settingsRepository.current()
            val portablePmk = if (settings.vaultPortableEnabled && canWritePortableRoot()) {
                getOrLoadPortableMasterKey()
            } else null

            val blobFile = if (portablePmk != null) {
                File(portableBlobsDir, "$id.enc")
            } else {
                File(vaultDir, "$id.enc")
            }

            val plainSize = if (directFile != null && directFile.exists()) {
                FileInputStream(directFile).use { input ->
                    FileOutputStream(blobFile).use { out ->
                        VaultCrypto.encryptStream(input, out, wrappingKey = portablePmk)
                    }
                }
            } else {
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(blobFile).use { out ->
                        VaultCrypto.encryptStream(input, out, wrappingKey = portablePmk)
                    }
                } ?: error("Cannot read selected file.")
            }

            check(blobFile.exists() && blobFile.length() > 0L) {
                "Encryption verification failed."
            }

            // Generate encrypted thumbnail before deleting original (fast, supports both file:// and content://)
            saveEncryptedThumbnail(id, sourceUri, directFile, name, mime, portablePmk)

            val (resolvedTreeUri, resolvedParentDocId) = resolveOriginalParent(
                sourceUri = sourceUri,
                explicitParentTreeUri = originalParentTreeUri,
                explicitParentDocId = originalParentDocId
            )

            val entry = VaultEntryEntity(
                id = id,
                originalName = name,
                extension = ExplorerFormatters.extensionOf(name),
                mimeType = mime,
                sizeBytes = plainSize,
                originalUri = sourceUri.toString(),
                originalParentTreeUri = resolvedTreeUri,
                originalParentDocumentId = resolvedParentDocId,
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
                    vaultDao.deleteById(entry.id)
                    runCatching { blobFile.delete() }
                    deleteEncryptedThumbFile(entry.id)
                    thumbMemoryCache.remove(entry.id)
                    error("Could not remove original file. Check storage permission.")
                }
            }
            if (!deferManifestSync && portablePmk != null) {
                syncPortableManifest(portablePmk)
            }
            entry
        }
    }

    suspend fun importAndEncryptFile(
        file: File,
        moveToVault: Boolean = true,
        deferManifestSync: Boolean = false
    ): Result<VaultEntryEntity> = importAndEncrypt(
        sourceUri = Uri.fromFile(file),
        deleteOriginalSaf = moveToVault,
        deferManifestSync = deferManifestSync
    )

    suspend fun importBatchToVault(
        sources: List<Triple<Uri, Uri?, String>>, // (uri, parentTreeUri, displayName)
        onProgress: ((completed: Int, total: Int, currentName: String) -> Unit)? = null
    ): VaultBatchResult = coroutineScope {
        if (sources.isEmpty()) {
            return@coroutineScope VaultBatchResult(0, 0, emptyList(), null)
        }
        val total = sources.size
        val semaphore = Semaphore(3)
        val completedCount = AtomicInteger(0)
        val succeededCount = AtomicInteger(0)
        val failedCount = AtomicInteger(0)
        val removedUris = java.util.Collections.synchronizedList(mutableListOf<Uri>())
        val lastError = java.util.concurrent.atomic.AtomicReference<String?>(null)

        sources.map { (uri, parentTreeUri, displayName) ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    onProgress?.invoke(completedCount.get() + 1, total, displayName)
                    val res = importAndEncrypt(
                        sourceUri = uri,
                        deleteOriginalSaf = true,
                        originalParentTreeUri = parentTreeUri,
                        deferManifestSync = true
                    )
                    res.onSuccess {
                        succeededCount.incrementAndGet()
                        removedUris.add(uri)
                    }.onFailure {
                        failedCount.incrementAndGet()
                        lastError.set(it.message)
                    }
                    completedCount.incrementAndGet()
                }
            }
        }.awaitAll()

        syncPortableManifest()
        VaultBatchResult(
            succeededCount = succeededCount.get(),
            failedCount = failedCount.get(),
            removedSourceUris = removedUris.toList(),
            lastError = lastError.get()
        )
    }

    private fun thumbFileFor(entryId: String, portable: Boolean): File =
        if (portable) File(portableThumbsDir, "$entryId.tenc") else File(privateThumbDir, "$entryId.tenc")

    private fun deleteEncryptedThumbFile(entryId: String) {
        runCatching { File(privateThumbDir, "$entryId.tenc").delete() }
        runCatching { File(portableThumbsDir, "$entryId.tenc").delete() }
        runCatching { File(legacyTempThumbDir, "$entryId.jpg").delete() }
    }

    private fun saveEncryptedThumbnail(
        id: String,
        sourceUri: Uri,
        directFile: File?,
        fileName: String,
        mime: String,
        portablePmk: SecretKey?
    ) {
        runCatching {
            val bmp = extractThumbnailBitmap(sourceUri, directFile, fileName, mime) ?: return
            thumbMemoryCache.put(id, bmp)
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            val rawJpg = baos.toByteArray()
            val outFile = thumbFileFor(id, portable = portablePmk != null)
            outFile.parentFile?.mkdirs()
            val encrypted = if (portablePmk != null) {
                VaultCrypto.encryptBytesWithKey(rawJpg, portablePmk)
            } else {
                VaultCrypto.encryptBytesKeystore(rawJpg)
            }
            outFile.writeBytes(encrypted)
        }
    }

    private fun applyExifRotation(bmp: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bmp
        }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        if (rotated !== bmp) bmp.recycle()
        return rotated
    }

    private fun extractThumbnailBitmap(
        sourceUri: Uri,
        directFile: File?,
        fileName: String,
        mime: String
    ): Bitmap? {
        val lowerMime = mime.lowercase()
        val ext = ExplorerFormatters.extensionOf(fileName)
        return when {
            lowerMime.startsWith("image/") || ext in ExplorerFormatters.imageExts -> {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (directFile != null && directFile.exists()) {
                    BitmapFactory.decodeFile(directFile.absolutePath, opts)
                } else {
                    context.contentResolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                }
                var sample = 1
                while (opts.outWidth / sample > 480 || opts.outHeight / sample > 480) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val rawBmp = if (directFile != null && directFile.exists()) {
                    BitmapFactory.decodeFile(directFile.absolutePath, decodeOpts)
                } else {
                    context.contentResolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                } ?: return null

                val orientation = runCatching {
                    if (directFile != null && directFile.exists()) {
                        ExifInterface(directFile).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    } else {
                        context.contentResolver.openInputStream(sourceUri)?.use {
                            ExifInterface(it).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )
                        } ?: ExifInterface.ORIENTATION_NORMAL
                    }
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                applyExifRotation(rawBmp, orientation)
            }

            lowerMime.startsWith("video/") || ext in ExplorerFormatters.videoExts -> {
                val mmr = MediaMetadataRetriever()
                try {
                    if (directFile != null && directFile.exists()) {
                        mmr.setDataSource(directFile.absolutePath)
                    } else {
                        mmr.setDataSource(context, sourceUri)
                    }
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
                    val pfd = if (directFile != null && directFile.exists()) {
                        ParcelFileDescriptor.open(directFile, ParcelFileDescriptor.MODE_READ_ONLY)
                    } else {
                        context.contentResolver.openFileDescriptor(sourceUri, "r")
                    }
                    pfd?.use { descriptor ->
                        PdfRenderer(descriptor).use { renderer ->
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

    suspend fun getOrLoadThumbnail(entry: VaultEntryEntity): Bitmap? {
        thumbMemoryCache.get(entry.id)?.let { if (!it.isRecycled) return it }
        return withContext(Dispatchers.IO) {
            thumbMemoryCache.get(entry.id)?.let { if (!it.isRecycled) return@withContext it }
            val pmk = getOrLoadPortableMasterKey()

            // 1. Try fast persistent encrypted thumbnail first (Portable or Private)
            val portThumb = thumbFileFor(entry.id, portable = true)
            if (portThumb.exists() && pmk != null) {
                val decoded = runCatching {
                    val bytes = VaultCrypto.decryptBytesWithKey(portThumb.readBytes(), pmk)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
                if (decoded != null) {
                    thumbMemoryCache.put(entry.id, decoded)
                    return@withContext decoded
                }
            }
            val privThumb = thumbFileFor(entry.id, portable = false)
            if (privThumb.exists()) {
                val decoded = runCatching {
                    val bytes = VaultCrypto.decryptBytesKeystore(privThumb.readBytes())
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
                if (decoded != null) {
                    thumbMemoryCache.put(entry.id, decoded)
                    return@withContext decoded
                }
            }

            // 2. Migrate any legacy unencrypted cache thumbnail if still present
            val legacyJpg = File(legacyTempThumbDir, "${entry.id}.jpg")
            if (legacyJpg.exists() && legacyJpg.length() > 0L) {
                val bmp = runCatching { BitmapFactory.decodeFile(legacyJpg.absolutePath) }.getOrNull()
                if (bmp != null) {
                    thumbMemoryCache.put(entry.id, bmp)
                    runCatching {
                        val rawJpg = legacyJpg.readBytes()
                        val usePort = pmk != null && settingsRepository.current().vaultPortableEnabled
                        val target = thumbFileFor(entry.id, usePort)
                        target.parentFile?.mkdirs()
                        target.writeBytes(
                            if (usePort && pmk != null) VaultCrypto.encryptBytesWithKey(rawJpg, pmk)
                            else VaultCrypto.encryptBytesKeystore(rawJpg)
                        )
                        legacyJpg.delete()
                    }
                    return@withContext bmp
                }
            }

            // 3. Fallback: decrypt once, extract thumbnail, save persistently encrypted (.tenc), wipe temp preview
            val mime = entry.mimeType.ifBlank { ExplorerFormatters.guessMimeType(entry.originalName) }
            val ext = ExplorerFormatters.extensionOf(entry.originalName)
            val supportsThumb = mime.startsWith("image/") || mime.startsWith("video/") || mime == "application/pdf" ||
                ext in ExplorerFormatters.imageExts || ext in ExplorerFormatters.videoExts || ext == "pdf"
            if (!supportsThumb) return@withContext null

            val safeName = entry.originalName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val expectedTemp = File(tempPreviewDir, "${entry.id}_$safeName")
            val hadPreviewBefore = expectedTemp.exists()
            val previewFile = decryptToTempPreview(entry).getOrNull() ?: return@withContext null
            val bmp = extractThumbnailBitmap(Uri.fromFile(previewFile), previewFile, entry.originalName, mime)
            if (bmp != null) {
                thumbMemoryCache.put(entry.id, bmp)
                runCatching {
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                    val rawJpg = baos.toByteArray()
                    val usePort = pmk != null && settingsRepository.current().vaultPortableEnabled
                    val target = thumbFileFor(entry.id, usePort)
                    target.parentFile?.mkdirs()
                    target.writeBytes(
                        if (usePort && pmk != null) VaultCrypto.encryptBytesWithKey(rawJpg, pmk)
                        else VaultCrypto.encryptBytesKeystore(rawJpg)
                    )
                }
            }
            if (!hadPreviewBefore) {
                runCatching { previewFile.delete() }
            }
            bmp
        }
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
            val pmk = getOrLoadPortableMasterKey()
            FileInputStream(blob).use { input ->
                FileOutputStream(outFile).use { out ->
                    VaultCrypto.decryptStream(input, out, wrappingKey = pmk)
                }
            }
            outFile
        }
    }

    suspend fun restoreToDirectory(
        entry: VaultEntryEntity,
        targetDir: File,
        removeFromVault: Boolean = true,
        deferManifestSync: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val blob = File(entry.encryptedBlobPath)
            require(blob.exists()) { "Encrypted file not found." }
            if (!targetDir.exists()) targetDir.mkdirs()
            val outFile = uniqueTargetFile(targetDir, entry.originalName)
            val pmk = getOrLoadPortableMasterKey()
            FileInputStream(blob).use { input ->
                FileOutputStream(outFile).use { out ->
                    VaultCrypto.decryptStream(input, out, wrappingKey = pmk)
                }
            }
            check(outFile.exists() && (entry.sizeBytes == 0L || outFile.length() == entry.sizeBytes)) {
                runCatching { outFile.delete() }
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
                deleteEncryptedThumbFile(entry.id)
                thumbMemoryCache.remove(entry.id)
                vaultDao.deleteById(entry.id)
                if (!deferManifestSync) syncPortableManifest(pmk)
            }
            outFile
        }
    }

    suspend fun restoreToOriginalFolder(
        entry: VaultEntryEntity,
        deferManifestSync: Boolean = false
    ): Result<VaultRestoreOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val blob = File(entry.encryptedBlobPath)
            require(blob.exists()) { "Encrypted file not found." }
            val pmk = getOrLoadPortableMasterKey()

            // 1. Direct File path original folder (including recreated folder if needed)
            val directPath = entry.originalParentDocumentId?.takeIf {
                entry.originalParentTreeUri.isNullOrBlank() && it.startsWith("/")
            }
            val originalDir = directPath?.let { File(it) }
                ?.takeIf { (it.exists() && it.isDirectory && it.canWrite()) || (!it.exists() && it.mkdirs() && it.canWrite()) }
            if (originalDir != null) {
                val restored = restoreToDirectory(
                    entry = entry,
                    targetDir = originalDir,
                    removeFromVault = true,
                    deferManifestSync = deferManifestSync
                ).getOrThrow()
                return@runCatching VaultRestoreOutcome(restored, originalDir.name, usedFallbackFolder = false)
            }

            // 2. Original SAF parent folder if tree permission still holds
            val safTreeStr = entry.originalParentTreeUri
            if (!safTreeStr.isNullOrBlank()) {
                val safTree = Uri.parse(safTreeStr)
                val parentDocId = entry.originalParentDocumentId
                    ?: DocumentsContract.getTreeDocumentId(safTree)
                val safRes = runCatching {
                    val parentUri = DocumentsContract.buildDocumentUriUsingTree(safTree, parentDocId)
                    val targetUri = DocumentsContract.createDocument(
                        context.contentResolver,
                        parentUri,
                        entry.mimeType.ifBlank { ExplorerFormatters.guessMimeType(entry.originalName) },
                        entry.originalName
                    ) ?: error("SAF createDocument failed")
                    FileInputStream(blob).use { inp ->
                        context.contentResolver.openOutputStream(targetUri)?.use { out ->
                            VaultCrypto.decryptStream(inp, out, wrappingKey = pmk)
                        } ?: error("Cannot open SAF output stream")
                    }
                    VaultCrypto.secureDelete(blob)
                    deleteEncryptedThumbFile(entry.id)
                    thumbMemoryCache.remove(entry.id)
                    vaultDao.deleteById(entry.id)
                    if (!deferManifestSync) syncPortableManifest(pmk)
                }
                if (safRes.isSuccess) {
                    val label = DocumentFile.fromTreeUri(context, safTree)?.name ?: "Original folder"
                    return@runCatching VaultRestoreOutcome(null, label, usedFallbackFolder = false)
                }
            }

            // 3. Fallback to Downloads/Restored when original folder isn't writable/known
            @Suppress("DEPRECATION")
            val fallback = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Restored")
            val restored = restoreToDirectory(
                entry = entry,
                targetDir = fallback,
                removeFromVault = true,
                deferManifestSync = deferManifestSync
            ).getOrThrow()
            VaultRestoreOutcome(restored, "Downloads/Restored", usedFallbackFolder = true)
        }
    }

    suspend fun restoreAllToOriginalFolders(
        onProgress: ((done: Int, total: Int, name: String) -> Unit)? = null
    ): Triple<Int, Int, Int> { // (restored, fallbackCount, failed)
        val all = vaultDao.getAll()
        if (all.isEmpty()) return Triple(0, 0, 0)
        var restored = 0
        var fallbackCount = 0
        var failed = 0
        all.forEachIndexed { idx, entry ->
            onProgress?.invoke(idx + 1, all.size, entry.originalName)
            restoreToOriginalFolder(entry, deferManifestSync = true)
                .onSuccess {
                    restored++
                    if (it.usedFallbackFolder) fallbackCount++
                }
                .onFailure { failed++ }
        }
        syncPortableManifest()
        return Triple(restored, fallbackCount, failed)
    }

    suspend fun exportToSafUri(entry: VaultEntryEntity, targetUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val blob = File(entry.encryptedBlobPath)
                require(blob.exists()) { "Encrypted file not found." }
                val pmk = getOrLoadPortableMasterKey()
                FileInputStream(blob).use { input ->
                    context.contentResolver.openOutputStream(targetUri)?.use { out ->
                        VaultCrypto.decryptStream(input, out, wrappingKey = pmk)
                    } ?: error("Cannot write destination file.")
                }
                Unit
            }
        }

    suspend fun secureDeleteEntry(entry: VaultEntryEntity, deferManifestSync: Boolean = false): Boolean =
        withContext(Dispatchers.IO) {
            val blob = File(entry.encryptedBlobPath)
            val ok = VaultCrypto.secureDelete(blob)
            deleteEncryptedThumbFile(entry.id)
            thumbMemoryCache.remove(entry.id)
            vaultDao.deleteById(entry.id)
            if (!deferManifestSync) syncPortableManifest()
            ok
        }

    /**
     * Wipes ONLY plaintext temporary preview files and clears in-memory thumbnail bitmaps.
     * NEVER deletes persistent encrypted thumbnails (.tenc) so Vault grid remains instant on reopen.
     */
    fun wipePreviewCache() {
        runCatching { tempPreviewDir.deleteRecursively() }
        thumbMemoryCache.evictAll()
    }

    /**
     * Purges plaintext Vault preview leftovers and stale tool temp directories older than 2 hours
     * on cold startup so force-closes or crashes cannot accumulate unencrypted temp files.
     */
    fun purgeColdStartTempFiles() {
        runCatching { tempPreviewDir.deleteRecursively() }
        val cutoff = System.currentTimeMillis() - 2L * 60L * 60L * 1000L
        listOf("explorer_media_tools", "explorer_img_tools", "explorer_archives").forEach { dirName ->
            val dir = File(context.cacheDir, dirName)
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { child ->
                    if (child.lastModified() < cutoff) {
                        runCatching { child.deleteRecursively() }
                    }
                }
            }
        }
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
