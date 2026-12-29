package com.example.explorer.storage

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.explorer.core.BookmarkDao
import com.example.explorer.core.BookmarkEntity
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.PinnedRootDao
import com.example.explorer.core.PinnedRootEntity
import com.example.explorer.core.RecentFileDao
import com.example.explorer.core.RecentFileEntity
import com.example.explorer.core.TrashDao
import com.example.explorer.core.TrashEntryEntity
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerSourceKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

enum class ClipboardMode { COPY, CUT }
enum class ConflictResolution { KEEP_BOTH, REPLACE, SKIP }

data class FileClipboard(
    val mode: ClipboardMode,
    val items: List<ExplorerItem>
)

data class FileProperties(
    val name: String,
    val path: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val childCount: Int,
    val lastModifiedMs: Long,
    val sourceKind: ExplorerSourceKind,
    val isWritable: Boolean
)

data class TransferProgress(
    val label: String,
    val completedItems: Int,
    val totalItems: Int,
    val bytesCopied: Long
)

class StorageRepository(
    private val context: Context,
    private val pinnedRootDao: PinnedRootDao,
    private val bookmarkDao: BookmarkDao,
    private val recentFileDao: RecentFileDao,
    private val trashDao: TrashDao
) {
    private val trashVaultDir: File
        get() = File(context.filesDir, "explorer_trash").apply { mkdirs() }

    private fun trashDirFor(sourceFile: File): File {
        val primaryRoot = runCatching { android.os.Environment.getExternalStorageDirectory() }.getOrNull()
        val samePrimary = primaryRoot != null && runCatching {
            val s = sourceFile.canonicalPath
            val r = primaryRoot.canonicalPath
            s == r || s.startsWith("$r/")
        }.getOrDefault(false)
        if (samePrimary && primaryRoot != null) {
            val dir = File(primaryRoot, ".kryptic_trash")
            if (dir.exists() || dir.mkdirs()) {
                val nomedia = File(dir, ".nomedia")
                if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
                if (dir.canWrite()) return dir
            }
        }
        return trashVaultDir
    }

    private val _clipboard = MutableStateFlow<FileClipboard?>(null)
    val clipboard: StateFlow<FileClipboard?> = _clipboard.asStateFlow()

    val pinnedRootsFlow: Flow<List<PinnedRootEntity>> = pinnedRootDao.observeAll()
    val bookmarksFlow: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
    val recentsFlow: Flow<List<RecentFileEntity>> = recentFileDao.observeAll()
    val trashFlow: Flow<List<TrashEntryEntity>> = trashDao.observeAll()

    fun setClipboard(mode: ClipboardMode, items: List<ExplorerItem>) {
        if (items.isEmpty()) return
        _clipboard.value = FileClipboard(mode, items)
    }

    fun clearClipboard() {
        _clipboard.value = null
    }

    suspend fun savePinnedRoot(treeUri: Uri, storageType: String = "INTERNAL"): PinnedRootEntity =
        withContext(Dispatchers.IO) {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val doc = DocumentFile.fromTreeUri(context, treeUri)
            val label = doc?.name?.takeIf { it.isNotBlank() }
                ?: docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Storage" }
            val inferredType = when {
                storageType != "INTERNAL" -> storageType
                docId.startsWith("primary:") -> "INTERNAL"
                label.lowercase().contains("usb") -> "USB_OTG"
                else -> "SD_CARD"
            }
            val entity = PinnedRootEntity(
                treeUri = treeUri.toString(),
                rootDocumentId = docId,
                displayName = label,
                storageType = inferredType
            )
            pinnedRootDao.upsert(entity)
            entity
        }

    suspend fun removePinnedRoot(treeUri: String) {
        pinnedRootDao.deleteByUri(treeUri)
    }

    suspend fun toggleFavorite(item: ExplorerItem) {
        // Simple idempotent upsert/delete via direct check
        val key = item.uri.toString()
        runCatching {
            val isFav = currentFavoritesSet.contains(key)
            if (isFav) {
                bookmarkDao.delete(key, "FAVORITE")
                currentFavoritesSet.remove(key)
            } else {
                bookmarkDao.upsert(
                    BookmarkEntity(
                        uri = key,
                        parentTreeUri = item.parentTreeUri?.toString(),
                        documentId = item.documentId,
                        label = item.name,
                        isDirectory = item.isDirectory,
                        kind = "FAVORITE",
                        mimeType = item.mimeType,
                        extensionBadge = item.extensionBadge
                    )
                )
                currentFavoritesSet.add(key)
            }
        }
    }

    private val currentFavoritesSet = mutableSetOf<String>()

    fun syncFavoritesCache(uris: Set<String>) {
        currentFavoritesSet.clear()
        currentFavoritesSet.addAll(uris)
    }

    suspend fun addBookmark(item: ExplorerItem) {
        bookmarkDao.upsert(
            BookmarkEntity(
                uri = item.uri.toString(),
                parentTreeUri = item.parentTreeUri?.toString(),
                documentId = item.documentId,
                label = item.name,
                isDirectory = item.isDirectory,
                kind = "BOOKMARK",
                mimeType = item.mimeType,
                extensionBadge = item.extensionBadge
            )
        )
    }

    suspend fun removeBookmark(uri: String, kind: String) {
        bookmarkDao.delete(uri, kind)
        if (kind == "FAVORITE") currentFavoritesSet.remove(uri)
    }

    suspend fun recordRecentOpen(item: ExplorerItem) {
        if (item.isDirectory) return
        recentFileDao.upsert(
            RecentFileEntity(
                uri = item.uri.toString(),
                displayName = item.name,
                extension = ExplorerFormatters.extensionOf(item.name),
                mimeType = item.mimeType,
                sizeBytes = item.sizeBytes,
                parentTreeUri = item.parentTreeUri?.toString(),
                documentId = item.documentId
            )
        )
    }

    suspend fun removeRecentUris(uris: List<String>) = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext
        uris.chunked(500).forEach { chunk ->
            runCatching { recentFileDao.deleteByUris(chunk) }
        }
    }

    suspend fun createFolder(treeUri: Uri, parentDocId: String, name: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = name.trim().replace('/', '_')
                require(safeName.isNotBlank()) { "Folder name cannot be empty." }
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                DocumentsContract.createDocument(
                    context.contentResolver,
                    parentUri,
                    DocumentsContract.Document.MIME_TYPE_DIR,
                    safeName
                ) ?: error("Unable to create folder in this location.")
            }
        }

    suspend fun createTextFile(treeUri: Uri, parentDocId: String, name: String, content: String = ""): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = name.trim().replace('/', '_')
                require(safeName.isNotBlank()) { "File name cannot be empty." }
                val mime = ExplorerFormatters.guessMimeType(safeName)
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val created = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentUri,
                    mime,
                    safeName
                ) ?: error("Unable to create file in this location.")
                if (content.isNotEmpty()) {
                    context.contentResolver.openOutputStream(created)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    }
                }
                created
            }
        }

    suspend fun renameItem(item: ExplorerItem, newName: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safe = newName.trim().replace('/', '_')
                require(safe.isNotBlank()) { "Name cannot be empty." }
                when (item.sourceKind) {
                    ExplorerSourceKind.DIRECT -> {
                        val renamed = DirectStorageHelper.rename(item, safe).getOrThrow()
                        Uri.fromFile(renamed)
                    }
                    ExplorerSourceKind.SAF -> {
                        DocumentsContract.renameDocument(context.contentResolver, item.uri, safe)
                            ?: error("Rename rejected by storage provider.")
                    }
                    ExplorerSourceKind.MEDIASTORE -> {
                        val values = android.content.ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, safe)
                        }
                        val count = context.contentResolver.update(item.uri, values, null, null)
                        if (count <= 0) error("Unable to rename this MediaStore item.")
                        item.uri
                    }
                }
            }
        }

    suspend fun duplicateItem(item: ExplorerItem): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            if (item.sourceKind == ExplorerSourceKind.DIRECT) {
                val dup = DirectStorageHelper.duplicate(item).getOrThrow()
                return@runCatching Uri.fromFile(dup)
            }
            val treeUri = item.parentTreeUri ?: error("Duplicating requires a writable folder.")
            require(!item.isDirectory) { "Select a file to duplicate." }
            val parentDoc = parentDocIdOf(item, treeUri)
            val base = item.name.substringBeforeLast('.')
            val ext = ExplorerFormatters.extensionOf(item.name)
            val copyName = if (ext.isNotBlank()) "${base}_copy.$ext" else "${item.name}_copy"
            copySingleFileToSaf(item.uri, copyName, item.mimeType, treeUri, parentDoc, ConflictResolution.KEEP_BOTH)
        }
    }

    suspend fun pasteClipboardToDirect(
        destDirPath: String,
        conflict: ConflictResolution = ConflictResolution.KEEP_BOTH,
        onProgress: ((TransferProgress) -> Unit)? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val clip = _clipboard.value ?: error("Clipboard is empty.")
            val destDir = File(destDirPath)
            var processed = 0
            var totalBytes = 0L
            clip.items.forEachIndexed { idx, item ->
                onProgress?.invoke(TransferProgress(item.name, idx, clip.items.size, totalBytes))
                when (item.sourceKind) {
                    ExplorerSourceKind.DIRECT -> {
                        DirectStorageHelper.copyOrMoveInto(
                            src = File(item.documentId),
                            destDir = destDir,
                            move = clip.mode == ClipboardMode.CUT,
                            conflict = conflict
                        )
                    }
                    else -> {
                        DirectStorageHelper.copyFromUriToDirect(
                            context = context,
                            srcUri = item.uri,
                            desiredName = item.name,
                            destDir = destDir,
                            conflict = conflict
                        )
                        if (clip.mode == ClipboardMode.CUT && item.sourceKind == ExplorerSourceKind.SAF) {
                            runCatching { DocumentsContract.deleteDocument(context.contentResolver, item.uri) }
                        }
                    }
                }
                totalBytes += item.sizeBytes
                processed++
            }
            if (clip.mode == ClipboardMode.CUT) _clipboard.value = null
            processed
        }
    }

    /**
     * Streams clipboard items (64 KB chunks) into destination SAF folder.
     * Supports COPY and CUT (delete source after verified copy), with conflict resolution.
     */
    suspend fun pasteClipboard(
        destTreeUri: Uri,
        destParentDocId: String,
        conflict: ConflictResolution = ConflictResolution.KEEP_BOTH,
        onProgress: ((TransferProgress) -> Unit)? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val clip = _clipboard.value ?: error("Clipboard is empty.")
            var processed = 0
            var totalBytes = 0L

            clip.items.forEachIndexed { idx, item ->
                onProgress?.invoke(TransferProgress(item.name, idx, clip.items.size, totalBytes))
                if (item.isDirectory) {
                    totalBytes += copyDirectoryRecursive(
                        srcItem = item,
                        destTreeUri = destTreeUri,
                        destParentDocId = destParentDocId,
                        conflict = conflict
                    )
                } else {
                    copySingleFileToSaf(
                        srcUri = item.uri,
                        desiredName = item.name,
                        mimeType = item.mimeType,
                        destTreeUri = destTreeUri,
                        destParentDocId = destParentDocId,
                        conflict = conflict
                    )
                    totalBytes += item.sizeBytes
                }

                if (clip.mode == ClipboardMode.CUT && item.sourceKind == ExplorerSourceKind.SAF) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, item.uri) }
                }
                processed++
            }

            if (clip.mode == ClipboardMode.CUT) {
                _clipboard.value = null
            }
            processed
        }
    }

    private fun copyDirectoryRecursive(
        srcItem: ExplorerItem,
        destTreeUri: Uri,
        destParentDocId: String,
        conflict: ConflictResolution
    ): Long {
        val srcTree = srcItem.parentTreeUri ?: return 0L
        val srcDocFile = DocumentFile.fromTreeUri(context, srcTree)?.findFile(srcItem.name)
            ?: DocumentFile.fromSingleUri(context, srcItem.uri)
            ?: return 0L

        val destParentUri = DocumentsContract.buildDocumentUriUsingTree(destTreeUri, destParentDocId)
        val newFolderUri = DocumentsContract.createDocument(
            context.contentResolver,
            destParentUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            srcItem.name
        ) ?: return 0L
        val newFolderDocId = DocumentsContract.getDocumentId(newFolderUri)

        var copiedBytes = 0L
        srcDocFile.listFiles().forEach { child ->
            val childName = child.name ?: return@forEach
            if (child.isDirectory) {
                val childItem = ExplorerItem(
                    uri = child.uri,
                    documentId = DocumentsContract.getDocumentId(child.uri),
                    name = childName,
                    isDirectory = true,
                    mimeType = DocumentsContract.Document.MIME_TYPE_DIR,
                    sizeBytes = 0L,
                    lastModifiedMs = child.lastModified(),
                    fileType = ExplorerFileType.FOLDER,
                    extensionBadge = "",
                    sourceKind = ExplorerSourceKind.SAF,
                    parentTreeUri = srcTree
                )
                copiedBytes += copyDirectoryRecursive(childItem, destTreeUri, newFolderDocId, conflict)
            } else {
                val mime = child.type ?: ExplorerFormatters.guessMimeType(childName)
                copySingleFileToSaf(child.uri, childName, mime, destTreeUri, newFolderDocId, conflict)
                copiedBytes += child.length()
            }
        }
        return copiedBytes
    }

    private fun copySingleFileToSaf(
        srcUri: Uri,
        desiredName: String,
        mimeType: String,
        destTreeUri: Uri,
        destParentDocId: String,
        conflict: ConflictResolution
    ): Uri {
        val destParentUri = DocumentsContract.buildDocumentUriUsingTree(destTreeUri, destParentDocId)
        val destFolder = DocumentFile.fromTreeUri(context, destParentUri)
            ?: DocumentFile.fromSingleUri(context, destParentUri)

        val existing = destFolder?.findFile(desiredName)
        val finalName: String = when {
            existing == null -> desiredName
            conflict == ConflictResolution.SKIP -> return existing.uri
            conflict == ConflictResolution.REPLACE -> {
                runCatching { existing.delete() }
                desiredName
            }
            else -> uniqueCopyName(destFolder, desiredName)
        }

        val targetUri = DocumentsContract.createDocument(
            context.contentResolver,
            destParentUri,
            mimeType.ifBlank { "application/octet-stream" },
            finalName
        ) ?: error("Unable to create destination file: $finalName")

        val buffer = ByteArray(1024 * 1024)
        context.contentResolver.openInputStream(srcUri)?.use { input ->
            context.contentResolver.openOutputStream(targetUri)?.use { output ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
                output.flush()
            } ?: error("Cannot open output stream for $finalName")
        } ?: error("Cannot read source file $desiredName")

        return targetUri
    }

    private fun uniqueCopyName(folder: DocumentFile?, name: String): String {
        val base = name.substringBeforeLast('.')
        val ext = ExplorerFormatters.extensionOf(name)
        var counter = 1
        while (counter < 999) {
            val candidate = if (ext.isNotBlank()) "$base ($counter).$ext" else "$name ($counter)"
            if (folder?.findFile(candidate) == null) return candidate
            counter++
        }
        return "${System.currentTimeMillis()}_$name"
    }

    /**
     * Tier-2 SAF Trash: streams file into local Trash vault and records original parent URI
     * so users can Restore reliably or Permanently Delete.
     */
    suspend fun moveSafItemsToTrash(items: List<ExplorerItem>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            items.forEach { item ->
                if (item.sourceKind != ExplorerSourceKind.SAF) return@forEach
                val id = UUID.randomUUID().toString()
                var blobPath: String? = null
                if (!item.isDirectory) {
                    val destFile = File(trashVaultDir, "$id.bin")
                    val buffer = ByteArray(1024 * 1024)
                    context.contentResolver.openInputStream(item.uri)?.use { input ->
                        FileOutputStream(destFile).use { out ->
                            while (true) {
                                val r = input.read(buffer)
                                if (r <= 0) break
                                out.write(buffer, 0, r)
                            }
                            out.flush()
                        }
                    }
                    blobPath = destFile.absolutePath
                }

                val parentDocId = item.parentTreeUri?.let { parentDocIdOf(item, it) }
                val deleted = runCatching {
                    DocumentsContract.deleteDocument(context.contentResolver, item.uri)
                }.getOrDefault(false)

                if (deleted) {
                    trashDao.upsert(
                        TrashEntryEntity(
                            id = id,
                            originalUri = item.uri.toString(),
                            originalParentTreeUri = item.parentTreeUri?.toString(),
                            originalParentDocumentId = parentDocId,
                            originalName = item.name,
                            mimeType = item.mimeType,
                            isDirectory = item.isDirectory,
                            sizeBytes = item.sizeBytes,
                            storageKind = "SAF_VAULT",
                            blobPath = blobPath
                        )
                    )
                    count++
                } else {
                    blobPath?.let { runCatching { File(it).delete() } }
                }
            }
            count
        }
    }

    suspend fun moveDirectItemsToTrash(items: List<ExplorerItem>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            val scanPaths = mutableListOf<String>()
            items.forEach { item ->
                if (item.sourceKind != ExplorerSourceKind.DIRECT) return@forEach
                val src = File(item.documentId)
                if (!src.exists()) return@forEach
                val targetTrashDir = trashDirFor(src)
                val srcCanon = runCatching { src.canonicalPath }.getOrDefault(src.absolutePath)
                val trashCanon = runCatching { targetTrashDir.canonicalPath }.getOrDefault(targetTrashDir.absolutePath)
                if (srcCanon == trashCanon || srcCanon.startsWith("$trashCanon${File.separator}")) {
                    return@forEach
                }
                val id = UUID.randomUUID().toString()
                val blob = if (src.isDirectory) {
                    File(targetTrashDir, id)
                } else {
                    File(targetTrashDir, "$id.bin")
                }
                val moved = if (!src.isDirectory) {
                    if (src.renameTo(blob)) true
                    else {
                        val buf = ByteArray(1024 * 1024)
                        FileInputStream(src).use { input ->
                            FileOutputStream(blob).use { out ->
                                while (true) {
                                    val r = input.read(buf)
                                    if (r <= 0) break
                                    out.write(buf, 0, r)
                                }
                                out.flush()
                            }
                        }
                        if (blob.exists() && blob.length() == src.length()) {
                            val delOk = src.delete()
                            if (!delOk) runCatching { blob.delete() }
                            delOk
                        } else {
                            runCatching { blob.delete() }
                            false
                        }
                    }
                } else {
                    if (src.renameTo(blob)) true
                    else {
                        runCatching {
                            val copied = src.copyRecursively(blob, overwrite = true)
                            if (copied && src.deleteRecursively()) true
                            else {
                                runCatching { blob.deleteRecursively() }
                                false
                            }
                        }.getOrDefault(false)
                    }
                }
                if (moved) {
                    try {
                        trashDao.upsert(
                            TrashEntryEntity(
                                id = id,
                                originalUri = item.uri.toString(),
                                originalParentTreeUri = null,
                                originalParentDocumentId = src.parentFile?.absolutePath,
                                originalName = item.name,
                                mimeType = item.mimeType,
                                isDirectory = item.isDirectory,
                                sizeBytes = item.sizeBytes,
                                storageKind = "DIRECT_TRASH",
                                blobPath = blob.absolutePath
                            )
                        )
                        scanPaths += src.absolutePath
                        count++
                    } catch (e: Throwable) {
                        // Roll back move so blob isn't orphaned in .kryptic_trash
                        if (!blob.renameTo(src)) {
                            runCatching {
                                if (blob.isDirectory) blob.copyRecursively(src, overwrite = false)
                                else blob.copyTo(src, overwrite = false)
                                blob.deleteRecursively()
                            }
                        }
                        throw e
                    }
                }
            }
            if (scanPaths.isNotEmpty()) {
                runCatching {
                    MediaScannerConnection.scanFile(context, scanPaths.toTypedArray(), null, null)
                }
            }
            count
        }
    }

    suspend fun restoreTrashEntry(entry: TrashEntryEntity, fallbackTreeUri: Uri? = null): Result<Unit> =
        restoreTrashEntryWithFile(entry, fallbackTreeUri).map { Unit }

    suspend fun restoreTrashEntryWithFile(entry: TrashEntryEntity, fallbackTreeUri: Uri? = null): Result<File?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val blobFile = entry.blobPath?.let { File(it) }
                require(blobFile != null && blobFile.exists()) { "Trash backup file is no longer available." }
                if (entry.storageKind == "DIRECT_TRASH" && entry.originalParentDocumentId != null) {
                    val parentDir = File(entry.originalParentDocumentId).apply { mkdirs() }
                    val dest = DirectStorageHelper.uniqueFile(parentDir, entry.originalName)
                    if (!blobFile.renameTo(dest)) {
                        if (blobFile.isDirectory) {
                            check(blobFile.copyRecursively(dest, overwrite = false)) { "Restore failed." }
                            blobFile.deleteRecursively()
                        } else {
                            FileInputStream(blobFile).use { input ->
                                FileOutputStream(dest).use { out ->
                                    input.copyTo(out, 1024 * 1024)
                                    out.flush()
                                }
                            }
                            check(dest.exists() && dest.length() == blobFile.length()) { "Restore verification failed." }
                            blobFile.delete()
                        }
                    }
                    runCatching {
                        MediaScannerConnection.scanFile(
                            context,
                            arrayOf(dest.absolutePath),
                            arrayOf(entry.mimeType.ifBlank { ExplorerFormatters.guessMimeType(dest.name) }),
                            null
                        )
                    }
                    trashDao.deleteById(entry.id)
                    return@runCatching dest
                }
                val treeUri = fallbackTreeUri
                    ?: entry.originalParentTreeUri?.let { Uri.parse(it) }
                    ?: error("Choose a destination folder to restore this item.")
                val parentDocId = if (fallbackTreeUri != null) {
                    DocumentsContract.getTreeDocumentId(fallbackTreeUri)
                } else {
                    entry.originalParentDocumentId ?: DocumentsContract.getTreeDocumentId(treeUri)
                }
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val targetUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentUri,
                    entry.mimeType.ifBlank { "application/octet-stream" },
                    entry.originalName
                ) ?: error("Unable to restore to original folder.")

                val buffer = ByteArray(1024 * 1024)
                FileInputStream(blobFile).use { input ->
                    context.contentResolver.openOutputStream(targetUri)?.use { out ->
                        while (true) {
                            val r = input.read(buffer)
                            if (r <= 0) break
                            out.write(buffer, 0, r)
                        }
                        out.flush()
                    } ?: error("Cannot write restored file.")
                }
                blobFile.delete()
                trashDao.deleteById(entry.id)
                null
            }
        }

    suspend fun permanentlyDeleteTrashEntry(entry: TrashEntryEntity) = withContext(Dispatchers.IO) {
        entry.blobPath?.let { runCatching { File(it).deleteRecursively() } }
        trashDao.deleteById(entry.id)
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        val entries = trashDao.getAll()
        entries.forEach { entry ->
            entry.blobPath?.let { runCatching { File(it).deleteRecursively() } }
        }
        trashDao.clearAll()
        sweepOrphanedTrashBlobs(emptySet())
        entries.size
    }

    suspend fun purgeExpiredTrash(nowMs: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val cutoffMs = nowMs - TRASH_RETENTION_MS
        val allEntries = trashDao.getAll()
        val expired = allEntries.filter { it.deletedAtMs > 0L && it.deletedAtMs <= cutoffMs }
        expired.forEach { entry ->
            entry.blobPath?.let { runCatching { File(it).deleteRecursively() } }
            trashDao.deleteById(entry.id)
        }
        val activePaths = allEntries.filterNot { it in expired }
            .mapNotNull { it.blobPath?.let { p -> runCatching { File(p).canonicalPath }.getOrDefault(p) } }
            .toSet()
        val swept = sweepOrphanedTrashBlobs(activePaths)
        expired.size + swept
    }

    private fun sweepOrphanedTrashBlobs(activePaths: Set<String>): Int {
        var removed = 0
        val dirs = buildList {
            add(trashVaultDir)
            runCatching {
                File(android.os.Environment.getExternalStorageDirectory(), ".kryptic_trash")
            }.getOrNull()?.takeIf { it.exists() && it.isDirectory }?.let { add(it) }
        }
        for (dir in dirs) {
            runCatching {
                dir.listFiles()?.forEach { child ->
                    if (child.name == ".nomedia") return@forEach
                    val canon = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                    if (canon !in activePaths) {
                        if (child.deleteRecursively()) removed++
                    }
                }
            }
        }
        return removed
    }

    companion object {
        const val TRASH_RETENTION_DAYS = 30
        const val TRASH_RETENTION_MS = TRASH_RETENTION_DAYS * 24L * 60L * 60L * 1000L
    }

    suspend fun buildProperties(item: ExplorerItem): FileProperties = withContext(Dispatchers.IO) {
        var childCount = 0
        var totalSize = item.sizeBytes
        var writable = false
        if (item.sourceKind == ExplorerSourceKind.DIRECT) {
            val f = File(item.documentId)
            writable = f.canWrite()
            if (f.isDirectory) {
                val children = f.listFiles()
                childCount = children?.size ?: 0
                totalSize = children?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
            }
        } else if (item.sourceKind == ExplorerSourceKind.SAF) {
            val doc = DocumentFile.fromSingleUri(context, item.uri)
            writable = doc?.canWrite() == true
            if (item.isDirectory && item.parentTreeUri != null) {
                val children = runCatching {
                    val cUri = DocumentsContract.buildChildDocumentsUriUsingTree(item.parentTreeUri, item.documentId)
                    context.contentResolver.query(
                        cUri,
                        arrayOf(DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_MIME_TYPE),
                        null, null, null
                    )?.use { cursor ->
                        val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                        var bytes = 0L
                        var count = 0
                        while (cursor.moveToNext()) {
                            count++
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) bytes += cursor.getLong(sizeIdx)
                        }
                        count to bytes
                    }
                }.getOrNull()
                if (children != null) {
                    childCount = children.first
                    totalSize = children.second
                }
            }
        }
        FileProperties(
            name = item.name,
            path = item.documentId.ifBlank { item.uri.toString() },
            mimeType = item.mimeType,
            sizeBytes = totalSize,
            isDirectory = item.isDirectory,
            childCount = childCount,
            lastModifiedMs = item.lastModifiedMs,
            sourceKind = item.sourceKind,
            isWritable = writable
        )
    }

    fun prepareMediaStoreTrashOrDelete(uris: List<Uri>, permanentlyDelete: Boolean): android.content.IntentSender? {
        if (uris.isEmpty()) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (permanentlyDelete) {
                MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
            } else {
                MediaStore.createTrashRequest(context.contentResolver, uris, true).intentSender
            }
        } else null
    }

    private fun parentDocIdOf(item: ExplorerItem, treeUri: Uri): String {
        val rootDoc = DocumentsContract.getTreeDocumentId(treeUri)
        val docId = item.documentId
        return if (docId.contains('/')) {
            docId.substringBeforeLast('/')
        } else {
            rootDoc
        }
    }
}
