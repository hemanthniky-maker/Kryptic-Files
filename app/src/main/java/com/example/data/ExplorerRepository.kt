package com.example.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerSourceKind
import com.example.model.PinnedFolder
import com.example.util.FileHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object ExplorerRepository {

    private const val PREFS_NAME = "kryptic_explorer_prefs"
    private const val KEY_PINNED_FOLDERS = "pinned_saf_folders_v1"

    // Lightweight in-memory thumbnail cache (~12 MB cap) for smooth scrolling
    private val thumbnailCache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun loadPinnedFolders(context: Context): List<PinnedFolder> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PINNED_FOLDERS, null) ?: return emptyList()
        val persistedUris = context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri.toString() }
            .toSet()

        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val uriStr = obj.optString("treeUri")
                    if (uriStr.isBlank() || uriStr !in persistedUris) continue
                    val treeUri = Uri.parse(uriStr)
                    val docId = obj.optString("rootDocumentId")
                        .ifBlank { DocumentsContract.getTreeDocumentId(treeUri) }
                    val label = obj.optString("displayName").ifBlank { formatTreeLabel(docId) }
                    add(
                        PinnedFolder(
                            treeUri = treeUri,
                            rootDocumentId = docId,
                            displayName = label,
                            addedAtMs = obj.optLong("addedAtMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun savePinnedFolder(context: Context, treeUri: Uri): PinnedFolder {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val label = queryTreeDisplayName(context, treeUri, rootDocId)
        val existing = loadPinnedFolders(context).filterNot { it.treeUri == treeUri }
        val newEntry = PinnedFolder(
            treeUri = treeUri,
            rootDocumentId = rootDocId,
            displayName = label,
            addedAtMs = System.currentTimeMillis()
        )
        persistFolders(context, listOf(newEntry) + existing)
        return newEntry
    }

    fun removePinnedFolder(context: Context, treeUri: Uri): List<PinnedFolder> {
        val remaining = loadPinnedFolders(context).filterNot { it.treeUri == treeUri }
        persistFolders(context, remaining)
        return remaining
    }

    private fun persistFolders(context: Context, folders: List<PinnedFolder>) {
        val arr = JSONArray()
        folders.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("treeUri", f.treeUri.toString())
                    put("rootDocumentId", f.rootDocumentId)
                    put("displayName", f.displayName)
                    put("addedAtMs", f.addedAtMs)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PINNED_FOLDERS, arr.toString())
            .apply()
    }

    suspend fun countCleanedVideos(context: Context): Int = withContext(Dispatchers.IO) {
        loadCleanedVideos(context).size
    }

    /**
     * Queries app-owned cleaned videos inside Movies/Kryptic Dysmantle with zero
     * broad storage permissions on Android 10+.
     */
    suspend fun loadCleanedVideos(context: Context): List<ExplorerItem> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext emptyList()
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.RELATIVE_PATH
        )
        val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("%Kryptic Dysmantle%")

        runCatching {
            buildList {
                context.contentResolver.query(
                    collection,
                    projection,
                    selection,
                    args,
                    "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val modCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol) ?: "video.mp4"
                        val mime = cursor.getString(mimeCol) ?: "video/mp4"
                        val size = cursor.getLong(sizeCol)
                        val modifiedMs = cursor.getLong(modCol) * 1000L
                        val durationMs = cursor.getLong(durCol)
                        val uri = ContentUris.withAppendedId(collection, id)
                        val type = ExplorerFileType.resolve(false, name, mime)
                        add(
                            ExplorerItem(
                                uri = uri,
                                documentId = id.toString(),
                                name = name,
                                isDirectory = false,
                                mimeType = mime,
                                sizeBytes = size,
                                lastModifiedMs = modifiedMs,
                                fileType = type,
                                extensionBadge = ExplorerFileType.resolveBadge(false, name, type),
                                sourceKind = ExplorerSourceKind.MEDIASTORE,
                                durationMs = durationMs
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun listSafFolder(
        context: Context,
        treeUri: Uri,
        parentDocumentId: String
    ): Result<List<ExplorerItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )

            val result = mutableListOf<ExplorerItem>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idCol) ?: continue
                    val name = cursor.getString(nameCol) ?: continue
                    if (name.startsWith(".")) continue // Hide system dotfiles for a clean explorer
                    val mime = cursor.getString(mimeCol) ?: "application/octet-stream"
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val size = if (cursor.isNull(sizeCol) || isDir) 0L else cursor.getLong(sizeCol)
                    val modified = if (cursor.isNull(modCol)) 0L else cursor.getLong(modCol)
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val type = ExplorerFileType.resolve(isDir, name, mime)

                    result += ExplorerItem(
                        uri = docUri,
                        documentId = docId,
                        name = name,
                        isDirectory = isDir,
                        mimeType = mime,
                        sizeBytes = size,
                        lastModifiedMs = modified,
                        fileType = type,
                        extensionBadge = ExplorerFileType.resolveBadge(isDir, name, type),
                        sourceKind = ExplorerSourceKind.SAF,
                        parentTreeUri = treeUri
                    )
                }
            } ?: error("Unable to read folder contents. Reconnect folder access if needed.")

            result
        }
    }

    suspend fun deleteSafItems(
        context: Context,
        items: List<ExplorerItem>
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        var deleted = 0
        var failed = 0
        items.forEach { item ->
            val ok = runCatching {
                DocumentsContract.deleteDocument(context.contentResolver, item.uri)
            }.getOrDefault(false)
            if (ok) {
                thumbnailCache.remove(item.key)
                deleted++
            } else {
                failed++
            }
        }
        deleted to failed
    }

    suspend fun renameSafItem(
        context: Context,
        item: ExplorerItem,
        newName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = newName.trim()
            require(cleaned.isNotEmpty()) { "Name cannot be empty." }
            require(!cleaned.contains('/') && !cleaned.contains('\\')) { "Name cannot contain slashes." }
            val renamed = DocumentsContract.renameDocument(context.contentResolver, item.uri, cleaned)
            if (renamed == null) error("Folder provider refused to rename this item.")
            thumbnailCache.remove(item.key)
            Unit
        }
    }

    suspend fun createSafFolder(
        context: Context,
        treeUri: Uri,
        parentDocumentId: String,
        folderName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = folderName.trim()
            require(cleaned.isNotEmpty()) { "Folder name cannot be empty." }
            require(!cleaned.contains('/') && !cleaned.contains('\\')) { "Folder name cannot contain slashes." }
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocumentId)
            val created = DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                cleaned
            )
            if (created == null) error("Unable to create folder here.")
        }
    }

    fun prepareMediaStoreDelete(
        context: Context,
        items: List<ExplorerItem>
    ): FileHelper.DeleteOutcome {
        val triples = items.map { item ->
            Triple(item.key, item.uri, item.name to item.sizeBytes)
        }
        return FileHelper.prepareDeleteOriginals(context, triples)
    }

    suspend fun loadThumbnail(context: Context, item: ExplorerItem): Bitmap? =
        withContext(Dispatchers.IO) {
            if (!item.isVideo && !item.isImage) return@withContext null
            val cacheKey = item.key
            thumbnailCache.get(cacheKey)?.let { return@withContext it }

            val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    context.contentResolver.loadThumbnail(item.uri, Size(240, 240), null)
                }.getOrNull()
            } else null

            val fallback = bmp ?: if (item.sourceKind == ExplorerSourceKind.SAF) {
                runCatching {
                    DocumentsContract.getDocumentThumbnail(
                        context.contentResolver,
                        item.uri,
                        android.graphics.Point(240, 240),
                        null
                    )
                }.getOrNull()
            } else {
                null
            } ?: if (item.isVideo) {
                extractVideoFrameFallback(context, item.uri)
            } else null

            if (fallback != null) {
                thumbnailCache.put(cacheKey, fallback)
            }
            fallback
        }

    private fun extractVideoFrameFallback(context: Context, uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 240, 240)
            } else {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun queryTreeDisplayName(context: Context, treeUri: Uri, docId: String): String {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val queried = runCatching {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()
        return queried ?: formatTreeLabel(docId)
    }

    private fun formatTreeLabel(docId: String): String {
        val tail = docId.substringAfter(':', docId)
            .substringAfterLast(File.separatorChar)
            .ifBlank { "Storage" }
        return if (tail.equals("primary", ignoreCase = true)) "Internal Storage" else tail
    }
}
