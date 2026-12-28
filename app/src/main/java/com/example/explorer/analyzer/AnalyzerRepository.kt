package com.example.explorer.analyzer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.IndexedFileDao
import com.example.explorer.core.IndexedFileEntity
import com.example.explorer.storage.StorageVolumeInfo
import com.example.explorer.storage.StorageVolumesHelper
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerSourceKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

data class CategoryStorageStat(
    val category: String,
    val label: String,
    val bytes: Long,
    val count: Int
)

data class DuplicateGroup(
    val sha256: String,
    val sizeBytes: Long,
    val items: List<ExplorerItem>
) {
    val reclaimableBytes: Long get() = sizeBytes * (items.size - 1).coerceAtLeast(0)
}

data class FolderSizeEntry(
    val folderPath: String,
    val bytes: Long,
    val fileCount: Int,
    val absolutePath: String = ""
)

data class AnalyzerSnapshot(
    val volumes: List<StorageVolumeInfo>,
    val totalIndexedBytes: Long,
    val totalIndexedFiles: Int,
    val categories: List<CategoryStorageStat>,
    val largeFiles: List<ExplorerItem>,
    val oldFiles: List<ExplorerItem>,
    val unusedApks: List<ExplorerItem>,
    val unnecessaryDownloads: List<ExplorerItem>,
    val emptyFolders: List<ExplorerItem>,
    val folderSizes: List<FolderSizeEntry>,
    val duplicateGroups: List<DuplicateGroup>,
    val isDuplicateScanDone: Boolean = false
)

class AnalyzerRepository(
    private val context: Context,
    private val indexedFileDao: IndexedFileDao
) {
    suspend fun loadSnapshot(): AnalyzerSnapshot = withContext(Dispatchers.IO) {
        val volumes = StorageVolumesHelper.listVolumes(context)
        val all = indexedFileDao.getAll()
        val files = all.filter { !it.isDirectory }
        val dirs = all.filter { it.isDirectory }

        val categoryBuckets = mutableMapOf<String, Pair<Long, Int>>()
        var totalBytes = 0L
        files.forEach { entity ->
            totalBytes += entity.sizeBytes
            val groupKey = when (entity.category) {
                "SCREENSHOTS", "CAMERA" -> "IMAGES"
                "SCREEN_REC" -> "VIDEOS"
                "PDF", "TEXT" -> "DOCUMENTS"
                else -> entity.category
            }
            val prev = categoryBuckets[groupKey] ?: (0L to 0)
            categoryBuckets[groupKey] = (prev.first + entity.sizeBytes) to (prev.second + 1)
        }

        val categoryOrder = listOf(
            "VIDEOS" to "Videos",
            "IMAGES" to "Images",
            "AUDIO" to "Audio",
            "DOCUMENTS" to "Documents",
            "ARCHIVES" to "Archives",
            "APKS" to "APKs",
            "WHATSAPP" to "WhatsApp",
            "TELEGRAM" to "Telegram",
            "DOWNLOADS" to "Downloads",
            "BLUETOOTH" to "Bluetooth",
            "OTHER" to "Other"
        )
        val categories = categoryOrder.mapNotNull { (key, label) ->
            val stat = categoryBuckets[key] ?: return@mapNotNull null
            if (stat.second == 0) null else CategoryStorageStat(key, label, stat.first, stat.second)
        }.sortedByDescending { it.bytes }

        val now = System.currentTimeMillis()
        val sixMonthsMs = 180L * 24L * 3600L * 1000L
        val thirtyDaysMs = 30L * 24L * 3600L * 1000L

        val largeFiles = files.filter { it.sizeBytes >= 50L * 1024L * 1024L }
            .sortedByDescending { it.sizeBytes }
            .take(150)
            .map { it.toExplorerItem() }

        val oldFiles = files.filter { it.lastModifiedMs in 1..(now - sixMonthsMs) }
            .sortedBy { it.lastModifiedMs }
            .take(150)
            .map { it.toExplorerItem() }

        val unusedApks = files.filter { it.extension == "apk" }
            .sortedByDescending { it.sizeBytes }
            .map { it.toExplorerItem() }

        val downloads = files.filter {
            it.folderPath.contains("download", ignoreCase = true) &&
                (it.lastModifiedMs in 1..(now - thirtyDaysMs) || it.sizeBytes >= 10L * 1024L * 1024L)
        }.sortedByDescending { it.sizeBytes }
            .take(150)
            .map { it.toExplorerItem() }

        val nonEmptyFolderPaths = mutableSetOf<String>()
        all.forEach { entity ->
            var parent = entity.folderPath.trimEnd('/')
            nonEmptyFolderPaths.add(parent)
            while (parent.contains('/')) {
                parent = parent.substringBeforeLast('/').trimEnd('/')
                if (parent.isNotEmpty()) nonEmptyFolderPaths.add(parent)
            }
        }
        val emptyFolders = dirs.filter { dir ->
            val fullPath = "${dir.folderPath.trimEnd('/')}/${dir.name}"
            fullPath !in nonEmptyFolderPaths
        }.take(150).map { it.toExplorerItem() }

        val folderTotals = mutableMapOf<String, Triple<Long, Int, String>>()
        files.forEach { f ->
            val realParent = if (f.sourceKind == "DIRECT") {
                runCatching { java.io.File(f.documentId).parentFile?.absolutePath.orEmpty() }.getOrDefault("")
            } else ""
            val prev = folderTotals[f.folderPath] ?: Triple(0L, 0, realParent)
            val resolvedAbs = prev.third.ifBlank { realParent }
            folderTotals[f.folderPath] = Triple(prev.first + f.sizeBytes, prev.second + 1, resolvedAbs)
        }
        val folderSizes = folderTotals.entries
            .map { FolderSizeEntry(it.key, it.value.first, it.value.second, it.value.third) }
            .sortedByDescending { it.bytes }
            .take(80)

        AnalyzerSnapshot(
            volumes = volumes,
            totalIndexedBytes = totalBytes,
            totalIndexedFiles = files.size,
            categories = categories,
            largeFiles = largeFiles,
            oldFiles = oldFiles,
            unusedApks = unusedApks,
            unnecessaryDownloads = downloads,
            emptyFolders = emptyFolders,
            folderSizes = folderSizes,
            duplicateGroups = emptyList(),
            isDuplicateScanDone = false
        )
    }

    /**
     * Two-phase duplicate finder: groups by exact byte size first, then streams 64 KB chunks
     * through SHA-256 only for size-colliding files (zero full-file buffering).
     */
    suspend fun findDuplicates(
        onProgress: ((checked: Int, total: Int) -> Unit)? = null
    ): List<DuplicateGroup> = withContext(Dispatchers.IO) {
        val candidates = indexedFileDao.getAll()
            .filter { !it.isDirectory && it.sizeBytes > 0L }
            .groupBy { it.sizeBytes }
            .values
            .filter { it.size >= 2 }
            .flatten()

        val hashGroups = mutableMapOf<String, MutableList<IndexedFileEntity>>()
        val total = candidates.size
        candidates.forEachIndexed { idx, entity ->
            val hash = sha256OfUri(Uri.parse(entity.uri))
            if (hash != null) {
                hashGroups.getOrPut("$hash:${entity.sizeBytes}") { mutableListOf() }.add(entity)
            }
            onProgress?.invoke(idx + 1, total)
        }

        hashGroups.entries
            .filter { it.value.size >= 2 }
            .map { (key, list) ->
                val sample = list.first()
                DuplicateGroup(
                    sha256 = key.substringBefore(':'),
                    sizeBytes = sample.sizeBytes,
                    items = list.map { it.toExplorerItem() }
                )
            }
            .sortedByDescending { it.reclaimableBytes }
    }

    suspend fun deleteSafItems(items: List<ExplorerItem>): Int = withContext(Dispatchers.IO) {
        var count = 0
        items.forEach { item ->
            val ok = when (item.sourceKind) {
                ExplorerSourceKind.DIRECT -> com.example.explorer.storage.DirectStorageHelper.deleteRecursive(item)
                ExplorerSourceKind.SAF -> runCatching {
                    DocumentsContract.deleteDocument(context.contentResolver, item.uri)
                }.getOrDefault(false)
                ExplorerSourceKind.MEDIASTORE -> false
            }
            if (ok) count++
        }
        count
    }

    fun checkAndNotifyLowStorage(enabled: Boolean, thresholdGb: Int): Boolean {
        if (!enabled) return false
        val (_, availBytes) = StorageVolumesHelper.internalStats()
        val thresholdBytes = thresholdGb.toLong() * 1024L * 1024L * 1024L
        if (availBytes in 1L..thresholdBytes) {
            postLowStorageNotification(availBytes)
            return true
        }
        return false
    }

    private fun postLowStorageNotification(availBytes: Long) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                LOW_STORAGE_CHANNEL_ID,
                "Storage Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(channel)
        }
        val formatted = ExplorerFormatters.formatSize(context, availBytes)
        val notification = NotificationCompat.Builder(context, LOW_STORAGE_CHANNEL_ID)
            .setSmallIcon(R.drawable.kryptic_logo)
            .setContentTitle("Low storage available")
            .setContentText("$formatted free remaining.")
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(LOW_STORAGE_NOTIF_ID, notification) }
    }

    private fun sha256OfUri(uri: Uri): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        context.contentResolver.openInputStream(uri)?.use { input ->
            while (true) {
                val r = input.read(buf)
                if (r <= 0) break
                md.update(buf, 0, r)
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }
    }.getOrNull()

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

    companion object {
        private const val LOW_STORAGE_CHANNEL_ID = "kryptic_low_storage"
        private const val LOW_STORAGE_NOTIF_ID = 4102
    }
}
