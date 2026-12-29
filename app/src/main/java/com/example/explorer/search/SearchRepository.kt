package com.example.explorer.search

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.room.withTransaction
import com.example.explorer.core.ExplorerDatabase
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.IndexedFileDao
import com.example.explorer.core.IndexedFileEntity
import com.example.explorer.core.PinnedRootDao
import com.example.explorer.core.SearchHistoryDao
import com.example.explorer.core.SearchHistoryEntity
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerSortField
import com.example.model.ExplorerSourceKind
import com.example.explorer.storage.DirectStorageHelper
import com.example.util.FileHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class SearchHiddenFilter { EXCLUDE, INCLUDE, ONLY_HIDDEN }

data class SearchFilter(
    val fileType: ExplorerFileType? = null,
    val extension: String = "",
    val locationPrefix: String = "",
    val minSizeBytes: Long? = null,
    val maxSizeBytes: Long? = null,
    val modifiedAfterMs: Long? = null,
    val modifiedBeforeMs: Long? = null,
    val createdAfterMs: Long? = null,
    val hiddenFilter: SearchHiddenFilter = SearchHiddenFilter.EXCLUDE,
    val searchInsideText: Boolean = false,
    val sortField: ExplorerSortField = ExplorerSortField.DATE,
    val sortAscending: Boolean = false
) {
    val activeCount: Int
        get() = listOfNotNull(
            fileType,
            extension.takeIf { it.isNotBlank() },
            locationPrefix.takeIf { it.isNotBlank() },
            minSizeBytes,
            maxSizeBytes,
            modifiedAfterMs,
            modifiedBeforeMs,
            createdAfterMs,
            if (hiddenFilter != SearchHiddenFilter.EXCLUDE) hiddenFilter else null,
            if (searchInsideText) true else null
        ).size

    fun summary(): String = buildList {
        fileType?.let { add(it.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }
        if (extension.isNotBlank()) add(".$extension")
        if (locationPrefix.isNotBlank()) add(locationPrefix)
        minSizeBytes?.let { add(">=${it / (1024 * 1024)}MB") }
        if (searchInsideText) add("Content")
    }.joinToString(" · ")
}

enum class ExplorerCategory(val key: String, val label: String) {
    IMAGES("IMAGES", "Images"),
    VIDEOS("VIDEOS", "Videos"),
    AUDIO("AUDIO", "Audio"),
    DOCUMENTS("DOCUMENTS", "Docs"),
    DOWNLOADS("DOWNLOADS", "Downloads"),
    APKS("APKS", "APKs"),
    ARCHIVES("ARCHIVES", "Archives"),
    PDF("PDF", "PDF"),
    TEXT("TEXT", "Text"),
    SCREENSHOTS("SCREENSHOTS", "Shots"),
    CAMERA("CAMERA", "Camera"),
    SCREEN_REC("SCREEN_REC", "Recs"),
    WHATSAPP("WHATSAPP", "WhatsApp"),
    TELEGRAM("TELEGRAM", "Telegram"),
    BLUETOOTH("BLUETOOTH", "BT"),
    LARGE("LARGE", "Large"),
    RECENT_MOD("RECENT_MOD", "Recent"),
    UNKNOWN("UNKNOWN", "Unknown")
}

data class CategoryTotals(
    val downloadsBytes: Long = 0L,
    val imagesBytes: Long = 0L,
    val videosBytes: Long = 0L,
    val audioBytes: Long = 0L,
    val documentsBytes: Long = 0L,
    val appsBytes: Long = 0L
)

class SearchRepository(
    private val context: Context,
    private val indexedFileDao: IndexedFileDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val pinnedRootDao: PinnedRootDao,
    private val database: ExplorerDatabase? = null
) {
    private val indexMutex = Mutex()
    val historyFlow: Flow<List<SearchHistoryEntity>> = searchHistoryDao.observeAll()
    val indexedCountFlow: Flow<Int> = indexedFileDao.observeCount()

    suspend fun recordSearch(query: String, filter: SearchFilter) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        searchHistoryDao.upsert(
            SearchHistoryEntity(
                query = trimmed,
                filterSummary = filter.summary()
            )
        )
    }

    suspend fun deleteHistoryItem(query: String) = searchHistoryDao.delete(query)
    suspend fun clearHistory() = searchHistoryDao.clearAll()

    suspend fun getSuggestions(prefix: String): List<String> = withContext(Dispatchers.IO) {
        val clean = prefix.trim()
        if (clean.length < 2) return@withContext emptyList()
        indexedFileDao.suggestNames(clean)
    }

    suspend fun upsertDirectFile(file: File) = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext
        val parent = file.parentFile ?: return@withContext
        val vol = DirectStorageHelper.listDirectVolumes(context).firstOrNull { v ->
            file.absolutePath.startsWith(v.rootPath)
        }
        val rootKey = vol?.let { "DIRECT:${it.rootPath}" } ?: "DIRECT:${parent.absolutePath}"
        val folderLabel = if (vol != null) {
            val rel = parent.absolutePath.removePrefix(vol.rootPath).trimStart('/')
            if (rel.isBlank()) vol.label else "${vol.label}/$rel"
        } else {
            parent.name.ifBlank { parent.absolutePath }
        }
        val name = file.name
        val isDir = file.isDirectory
        val mime = if (isDir) "vnd.android.document/directory" else ExplorerFormatters.guessMimeType(name)
        val modMs = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
        indexedFileDao.upsertAll(
            listOf(
                IndexedFileEntity(
                    uri = Uri.fromFile(file).toString(),
                    documentId = file.absolutePath,
                    rootTreeUri = rootKey,
                    folderPath = folderLabel,
                    name = name,
                    extension = if (isDir) "" else ExplorerFormatters.extensionOf(name),
                    mimeType = mime,
                    isDirectory = isDir,
                    isHidden = ExplorerFormatters.isHiddenName(name),
                    sizeBytes = if (isDir) 0L else file.length(),
                    createdAtMs = modMs,
                    lastModifiedMs = modMs,
                    category = ExplorerFormatters.categorizeFile(name, mime, folderLabel, isDir),
                    sourceKind = "DIRECT"
                )
            )
        )
    }

    suspend fun removeUris(uris: List<String>) = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext
        uris.chunked(500).forEach { chunk ->
            indexedFileDao.deleteByUris(chunk)
        }
    }

    /**
     * Incrementally indexes app-owned MediaStore videos + all user-granted SAF roots
     * without requesting any broad storage permission.
     */
    suspend fun rebuildIndex(maxFilesPerRoot: Int = 6000): Int = indexMutex.withLock {
        withContext(Dispatchers.IO) {
            var total = 0
            val batch = mutableListOf<IndexedFileEntity>()

        val hasFullAccess = DirectStorageHelper.hasFullStorageAccess(context)
        // 1. MediaStore indexing: app-owned videos always; full MediaStore fallback when All Files Access isn't granted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collections = if (hasFullAccess) {
                listOf(
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to true
                )
            } else {
                listOf(
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to false,
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to false,
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to false,
                    MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to false
                )
            }
            for ((collection, appOwnedOnly) in collections) {
                runCatching {
                    val projection = arrayOf(
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.MIME_TYPE,
                        MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.DATE_ADDED,
                        MediaStore.MediaColumns.DATE_MODIFIED,
                        MediaStore.MediaColumns.RELATIVE_PATH
                    )
                    val sel = if (appOwnedOnly) "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?" else null
                    val selArgs = if (appOwnedOnly) arrayOf("${FileHelper.EXPORT_RELATIVE_DIR}%") else null
                    context.contentResolver.query(
                        collection, projection, sel, selArgs,
                        "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
                    )?.use { cursor ->
                        val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                        val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                        val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                        val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                        val addIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                        val modIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                        val relIdx = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                        var collectionCount = 0
                        while (cursor.moveToNext() && collectionCount < maxFilesPerRoot) {
                            val id = cursor.getLong(idIdx)
                            val name = cursor.getString(nameIdx) ?: continue
                            val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: ExplorerFormatters.guessMimeType(name)
                            else ExplorerFormatters.guessMimeType(name)
                            val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                            val addedMs = if (addIdx >= 0) cursor.getLong(addIdx) * 1000L else 0L
                            val modMs = if (modIdx >= 0) cursor.getLong(modIdx) * 1000L else addedMs
                            val rel = if (relIdx >= 0) cursor.getString(relIdx).orEmpty() else ""
                            val uri = ContentUris.withAppendedId(collection, id).toString()
                            batch += IndexedFileEntity(
                                uri = uri,
                                documentId = id.toString(),
                                rootTreeUri = "MEDIASTORE",
                                folderPath = rel,
                                name = name,
                                extension = ExplorerFormatters.extensionOf(name),
                                mimeType = mime,
                                isDirectory = false,
                                isHidden = ExplorerFormatters.isHiddenName(name),
                                sizeBytes = size,
                                createdAtMs = addedMs,
                                lastModifiedMs = modMs,
                                category = ExplorerFormatters.categorizeFile(name, mime, rel, false),
                                sourceKind = "MEDIASTORE"
                            )
                            collectionCount++
                        }
                    }
                }
            }
        }
        indexedFileDao.deleteByRoot("MEDIASTORE")
        if (batch.isNotEmpty()) {
            indexedFileDao.upsertAll(batch)
            total += batch.size
            batch.clear()
        }

        // 2. Direct full-storage volumes when All Files Access is granted
        if (hasFullAccess) {
            val directVolumes = DirectStorageHelper.listDirectVolumes(context)
            for (vol in directVolumes) {
                val rootFile = File(vol.rootPath)
                if (!rootFile.exists() || !rootFile.isDirectory) continue
                val rootKey = "DIRECT:${vol.rootPath}"
                val directItems = mutableListOf<IndexedFileEntity>()
                walkDirectDir(
                    dir = rootFile,
                    rootKey = rootKey,
                    folderPath = vol.label,
                    depth = 0,
                    maxDepth = 10,
                    maxCount = 50000,
                    out = directItems
                )
                if (database != null) {
                    database.withTransaction {
                        indexedFileDao.deleteByRoot(rootKey)
                        if (directItems.isNotEmpty()) indexedFileDao.upsertAll(directItems)
                    }
                } else {
                    indexedFileDao.deleteByRoot(rootKey)
                    if (directItems.isNotEmpty()) indexedFileDao.upsertAll(directItems)
                }
                total += directItems.size
            }
        }

        // 3. All persisted SAF roots (optional secondary / OTG shortcuts)
        val roots = pinnedRootDao.getAll()
        for (root in roots) {
            val treeUri = runCatching { Uri.parse(root.treeUri) }.getOrNull() ?: continue
            val rootItems = mutableListOf<IndexedFileEntity>()
            walkSafTree(
                treeUri = treeUri,
                parentDocId = root.rootDocumentId,
                folderPath = root.displayName,
                depth = 0,
                maxDepth = 8,
                maxCount = maxFilesPerRoot.coerceAtLeast(15000),
                out = rootItems
            )
            if (database != null) {
                database.withTransaction {
                    indexedFileDao.deleteByRoot(root.treeUri)
                    if (rootItems.isNotEmpty()) indexedFileDao.upsertAll(rootItems)
                }
            } else {
                indexedFileDao.deleteByRoot(root.treeUri)
                if (rootItems.isNotEmpty()) indexedFileDao.upsertAll(rootItems)
            }
            total += rootItems.size
        }
        total
        }
    }

    private fun walkDirectDir(
        dir: File,
        rootKey: String,
        folderPath: String,
        depth: Int,
        maxDepth: Int,
        maxCount: Int,
        out: MutableList<IndexedFileEntity>
    ) {
        if (depth > maxDepth || out.size >= maxCount) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        val subDirs = mutableListOf<Pair<File, String>>()
        for (child in children) {
            if (out.size >= maxCount) break
            val name = child.name
            val isDir = child.isDirectory
            val mime = if (isDir) "vnd.android.document/directory" else ExplorerFormatters.guessMimeType(name)
            val modMs = child.lastModified()
            out += IndexedFileEntity(
                uri = Uri.fromFile(child).toString(),
                documentId = child.absolutePath,
                rootTreeUri = rootKey,
                folderPath = folderPath,
                name = name,
                extension = if (isDir) "" else ExplorerFormatters.extensionOf(name),
                mimeType = mime,
                isDirectory = isDir,
                isHidden = ExplorerFormatters.isHiddenName(name),
                sizeBytes = if (isDir) 0L else child.length(),
                createdAtMs = modMs,
                lastModifiedMs = modMs,
                category = ExplorerFormatters.categorizeFile(name, mime, folderPath, isDir),
                sourceKind = "DIRECT"
            )
            if (isDir) {
                val lowerName = name.lowercase(Locale.US)
                val lowerPath = "${folderPath}/${name}".lowercase(Locale.US)
                val skip = lowerPath.endsWith("android/data") ||
                    lowerPath.endsWith("android/obb") ||
                    lowerName == ".thumbnails" ||
                    lowerName == ".trash" ||
                    lowerName == ".kryptic_trash" ||
                    lowerName == ".cache"
                if (!skip) {
                    subDirs += child to "$folderPath/$name"
                }
            }
        }
        for ((sub, subPath) in subDirs) {
            if (out.size >= maxCount) break
            walkDirectDir(sub, rootKey, subPath, depth + 1, maxDepth, maxCount, out)
        }
    }

    private fun walkSafTree(
        treeUri: Uri,
        parentDocId: String,
        folderPath: String,
        depth: Int,
        maxDepth: Int,
        maxCount: Int,
        out: MutableList<IndexedFileEntity>
    ) {
        if (depth > maxDepth || out.size >= maxCount) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val subDirs = mutableListOf<Pair<String, String>>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext() && out.size < maxCount) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) ?: continue else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: continue else continue
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    val modMs = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val resolvedMime = if (isDir) mime else mime.ifBlank { ExplorerFormatters.guessMimeType(name) }

                    out += IndexedFileEntity(
                        uri = docUri.toString(),
                        documentId = docId,
                        rootTreeUri = treeUri.toString(),
                        folderPath = folderPath,
                        name = name,
                        extension = if (isDir) "" else ExplorerFormatters.extensionOf(name),
                        mimeType = resolvedMime,
                        isDirectory = isDir,
                        isHidden = ExplorerFormatters.isHiddenName(name),
                        sizeBytes = size,
                        createdAtMs = modMs,
                        lastModifiedMs = modMs,
                        category = ExplorerFormatters.categorizeFile(name, resolvedMime, folderPath, isDir),
                        sourceKind = "SAF"
                    )
                    if (isDir) {
                        subDirs += docId to "$folderPath/$name"
                    }
                }
            }
        }
        subDirs.forEach { (dirId, dirPath) ->
            if (out.size < maxCount) {
                walkSafTree(treeUri, dirId, dirPath, depth + 1, maxDepth, maxCount, out)
            }
        }
    }

    suspend fun loadCategoryItems(category: ExplorerCategory, showHidden: Boolean): List<ExplorerItem> =
        withContext(Dispatchers.IO) {
            val raw = when (category) {
                ExplorerCategory.LARGE -> indexedFileDao.getLargeFiles(50L * 1024L * 1024L)
                ExplorerCategory.RECENT_MOD -> {
                    val monthAgo = System.currentTimeMillis() - (30L * 24L * 3600L * 1000L)
                    indexedFileDao.getRecentModified(monthAgo)
                }
                ExplorerCategory.UNKNOWN -> indexedFileDao.getUnknownFormats()
                ExplorerCategory.IMAGES -> indexedFileDao.getImages()
                ExplorerCategory.VIDEOS -> indexedFileDao.getVideos()
                ExplorerCategory.AUDIO -> indexedFileDao.getAudio()
                ExplorerCategory.DOWNLOADS -> indexedFileDao.getDownloads()
                ExplorerCategory.DOCUMENTS -> indexedFileDao.getDocuments()
                ExplorerCategory.WHATSAPP -> indexedFileDao.getByCategoryOrFolder("WHATSAPP", "whatsapp")
                ExplorerCategory.TELEGRAM -> indexedFileDao.getByCategoryOrFolder("TELEGRAM", "telegram")
                ExplorerCategory.BLUETOOTH -> indexedFileDao.getByCategoryOrFolder("BLUETOOTH", "bluetooth")
                ExplorerCategory.APKS -> indexedFileDao.getApks()
                else -> indexedFileDao.getByCategory(category.key)
            }
            raw.filter { showHidden || !it.isHidden }.map { it.toExplorerItem() }
        }

    suspend fun loadCategoryTotals(): CategoryTotals = withContext(Dispatchers.IO) {
        val files = indexedFileDao.getAll().filter { !it.isDirectory }
        var downloads = 0L
        var images = 0L
        var videos = 0L
        var audio = 0L
        var documents = 0L
        var apks = 0L
        for (f in files) {
            val ext = f.extension.lowercase(Locale.US)
            val mime = f.mimeType.lowercase(Locale.US)
            when {
                f.category == "APKS" || ext == "apk" || mime == "application/vnd.android.package-archive" -> apks += f.sizeBytes
                f.category in setOf("IMAGES", "SCREENSHOTS", "CAMERA") || mime.startsWith("image/") || ext in ExplorerFormatters.imageExts -> images += f.sizeBytes
                f.category in setOf("VIDEOS", "SCREEN_REC") || mime.startsWith("video/") || ext in ExplorerFormatters.videoExts -> videos += f.sizeBytes
                f.category == "AUDIO" || mime.startsWith("audio/") || ext in ExplorerFormatters.audioExts -> audio += f.sizeBytes
                f.category in setOf("DOCUMENTS", "PDF", "TEXT") || ext in ExplorerFormatters.docExts || ext in ExplorerFormatters.textExts || mime.startsWith("text/") || mime == "application/pdf" -> documents += f.sizeBytes
            }
            if (f.category == "DOWNLOADS" || f.folderPath.contains("download", ignoreCase = true)) {
                downloads += f.sizeBytes
            }
        }
        CategoryTotals(
            downloadsBytes = downloads,
            imagesBytes = images,
            videosBytes = videos,
            audioBytes = audio,
            documentsBytes = documents,
            appsBytes = apks
        )
    }

    suspend fun search(rawQuery: String, filter: SearchFilter): List<ExplorerItem> =
        withContext(Dispatchers.IO) {
            val tokens = rawQuery.trim().lowercase(Locale.US)
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
            val all = indexedFileDao.getAll()

            val matched = all.filter { entity ->
                // Hidden filter
                when (filter.hiddenFilter) {
                    SearchHiddenFilter.EXCLUDE -> if (entity.isHidden) return@filter false
                    SearchHiddenFilter.ONLY_HIDDEN -> if (!entity.isHidden) return@filter false
                    SearchHiddenFilter.INCLUDE -> {}
                }

                // Structural filters
                if (filter.extension.isNotBlank() &&
                    !entity.extension.equals(filter.extension.trimStart('.'), ignoreCase = true)
                ) return@filter false

                if (filter.locationPrefix.isNotBlank() &&
                    !entity.folderPath.contains(filter.locationPrefix, ignoreCase = true)
                ) return@filter false

                if (filter.minSizeBytes != null && entity.sizeBytes < filter.minSizeBytes) return@filter false
                if (filter.maxSizeBytes != null && entity.sizeBytes > filter.maxSizeBytes) return@filter false
                if (filter.modifiedAfterMs != null && entity.lastModifiedMs < filter.modifiedAfterMs) return@filter false
                if (filter.modifiedBeforeMs != null && entity.lastModifiedMs > filter.modifiedBeforeMs) return@filter false
                if (filter.createdAfterMs != null && entity.createdAtMs < filter.createdAfterMs) return@filter false

                if (filter.fileType != null) {
                    val itemType = ExplorerFileType.resolve(entity.isDirectory, entity.name, entity.mimeType)
                    if (itemType != filter.fileType) return@filter false
                }

                if (tokens.isEmpty()) return@filter true

                val haystack = "${entity.name} ${entity.extension} ${entity.folderPath}".lowercase(Locale.US)
                val nameMatch = tokens.all { token -> haystack.contains(token) }
                if (nameMatch) return@filter true

                if (filter.searchInsideText && !entity.isDirectory && entity.sizeBytes in 1..(2 * 1024 * 1024L)) {
                    val ext = entity.extension
                    if (ext in ExplorerFormatters.textExts || ext in ExplorerFormatters.codeExts) {
                        return@filter contentContainsAllTokens(Uri.parse(entity.uri), tokens)
                    }
                }
                false
            }

            val items = matched.map { it.toExplorerItem() }
            sortItems(items, filter.sortField, filter.sortAscending)
        }

    private fun contentContainsAllTokens(uri: Uri, tokens: List<String>): Boolean {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                val text = reader.readText().take(256 * 1024).lowercase(Locale.US)
                tokens.all { text.contains(it) }
            } ?: false
        }.getOrDefault(false)
    }

    private fun sortItems(
        items: List<ExplorerItem>,
        field: ExplorerSortField,
        asc: Boolean
    ): List<ExplorerItem> {
        val comparator = when (field) {
            ExplorerSortField.NAME -> compareBy<ExplorerItem> { it.name.lowercase(Locale.US) }
            ExplorerSortField.DATE -> compareBy<ExplorerItem> { it.lastModifiedMs }
            ExplorerSortField.SIZE -> compareBy<ExplorerItem> { it.sizeBytes }
            ExplorerSortField.TYPE -> compareBy<ExplorerItem> { it.extensionBadge }
        }
        val finalComp = if (asc) comparator else comparator.reversed()
        return items.sortedWith(compareByDescending<ExplorerItem> { it.isDirectory }.then(finalComp))
    }

    private fun IndexedFileEntity.toExplorerItem(): ExplorerItem {
        val type = ExplorerFileType.resolve(isDirectory, name, mimeType)
        val badge = ExplorerFormatters.badgeOf(isDirectory, name, type.defaultBadge)
        val src = when (sourceKind) {
            "MEDIASTORE" -> ExplorerSourceKind.MEDIASTORE
            "DIRECT" -> ExplorerSourceKind.DIRECT
            else -> ExplorerSourceKind.SAF
        }
        return ExplorerItem(
            uri = Uri.parse(uri),
            documentId = documentId,
            name = name,
            isDirectory = isDirectory,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            lastModifiedMs = lastModifiedMs,
            fileType = type,
            extensionBadge = badge,
            sourceKind = src,
            parentTreeUri = if (rootTreeUri != "MEDIASTORE" && !rootTreeUri.startsWith("DIRECT:")) Uri.parse(rootTreeUri) else null,
            folderPath = folderPath
        )
    }
}
