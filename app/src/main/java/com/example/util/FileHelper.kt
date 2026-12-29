package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object FileHelper {

    const val EXPORT_RELATIVE_DIR = "Movies/Kryptic Files"
    private const val CACHE_INPUT_DIR = "kryptic"
    private const val CACHE_OUTPUT_DIR = "kryptic_out"
    private const val CACHE_EDITOR_CLIPS_DIR = "editor_clips"
    private const val CACHE_THUMB_DIR = "kryptic/thumbs"

    fun queryDisplayName(context: Context, uri: Uri): String {
        val fallback = "video_${System.currentTimeMillis()}.mp4"
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                } else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: fallback
    }

    fun queryFileSize(context: Context, uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else 0L
                } else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    suspend fun copyUriToCache(
        context: Context,
        uri: Uri,
        displayName: String
    ): File = copyUriToSubCache(context, uri, displayName, CACHE_INPUT_DIR)

    suspend fun copyUriToEditorCache(
        context: Context,
        uri: Uri,
        displayName: String
    ): File = copyUriToSubCache(context, uri, displayName, CACHE_EDITOR_CLIPS_DIR)

    private suspend fun copyUriToSubCache(
        context: Context,
        uri: Uri,
        displayName: String,
        subDir: String
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, subDir).apply { mkdirs() }
        val ext = displayName.substringAfterLast('.', "mp4")
            .lowercase(Locale.US)
            .takeIf {
                it in setOf(
                    "mp4", "mov", "m4v", "mkv", "webm", "3gp",
                    "jpg", "jpeg", "png", "webp", "bmp", "heic", "heif"
                )
            } ?: "mp4"
        val safeBase = sanitizeBaseName(displayName.substringBeforeLast('.'))
        val uniqueName = "${safeBase}_${UUID.randomUUID().toString().take(8)}.$ext"
        val target = File(dir, uniqueName)

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: error("Unable to open selected media URI.")

        target
    }

    fun createTempOutputFile(
        context: Context,
        sourceDisplayName: String,
        removeAudio: Boolean
    ): File {
        val dir = File(context.cacheDir, CACHE_OUTPUT_DIR).apply { mkdirs() }
        val base = sanitizeBaseName(sourceDisplayName.substringBeforeLast('.'))
        val suffix = if (removeAudio) "_clean_muted" else "_clean"
        val shortId = UUID.randomUUID().toString().take(6)
        return File(dir, "${base}${suffix}_$shortId.mp4")
    }

    fun buildExportDisplayName(sourceDisplayName: String, removeAudio: Boolean): String {
        val base = sanitizeBaseName(sourceDisplayName.substringBeforeLast('.'))
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val audioTag = if (removeAudio) "_muted" else ""
        return "${base}_clean${audioTag}_${stamp}.mp4"
    }

    suspend fun exportToMediaStore(
        context: Context,
        sourceFile: File,
        exportDisplayName: String
    ): Uri = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            error("Output file is empty or missing.")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, exportDisplayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, EXPORT_RELATIVE_DIR)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val insertedUri = resolver.insert(collection, values)
                ?: error("Failed to create MediaStore video entry.")

            try {
                resolver.openOutputStream(insertedUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: error("Failed to open MediaStore output stream.")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(insertedUri, publishValues, null, null)
                insertedUri
            } catch (t: Throwable) {
                resolver.delete(insertedUri, null, null)
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val moviesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "Kryptic Files"
            ).apply { mkdirs() }
            val destFile = File(moviesDir, exportDisplayName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf("video/mp4"),
                null
            )
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile
            )
        }
    }

    suspend fun exportToCustomFolder(
        context: Context,
        sourceFile: File,
        targetDir: File,
        exportDisplayName: String
    ): Uri = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            error("Output file is empty or missing.")
        }
        val destFile = com.example.explorer.storage.DirectSaveHelper.copyFileToLocalDir(
            context = context,
            sourceFile = sourceFile,
            targetDir = targetDir,
            desiredName = exportDisplayName
        ).getOrThrow()
        runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile
            )
        }.getOrElse { Uri.fromFile(destFile) }
    }

    suspend fun generateThumbnail(context: Context, localVideoPath: String): String? =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(localVideoPath)
                val frame: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        0L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        480,
                        480
                    )
                } else {
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (frame == null) return@withContext null

                val thumbDir = File(context.cacheDir, CACHE_THUMB_DIR).apply { mkdirs() }
                val thumbFile = File(thumbDir, "thumb_${UUID.randomUUID().toString().take(8)}.jpg")
                FileOutputStream(thumbFile).use { out ->
                    frame.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                frame.recycle()
                thumbFile.absolutePath
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

    fun cleanupFiles(vararg paths: String?) {
        paths.filterNotNull().forEach { path ->
            runCatching {
                val file = File(path)
                if (file.exists()) file.delete()
            }
        }
    }

    fun clearSessionCache(context: Context) {
        runCatching {
            File(context.cacheDir, CACHE_INPUT_DIR).deleteRecursively()
            File(context.cacheDir, CACHE_OUTPUT_DIR).deleteRecursively()
        }
    }

    fun buildShareIntent(context: Context, uri: Uri, title: String = "Share cleaned video"): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, title).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun buildShareMultipleIntent(uris: List<Uri>): Intent {
        return if (uris.size == 1) {
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                "Share cleaned video"
            )
        } else {
            Intent.createChooser(
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "video/mp4"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                "Share cleaned videos"
            )
        }
    }

    fun buildViewIntent(uri: Uri): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    sealed interface DeleteOutcome {
        data class DeletedDirectly(val count: Int) : DeleteOutcome
        data class RequiresUserConsent(
            val intentSender: android.content.IntentSender,
            val targetIds: List<String>
        ) : DeleteOutcome
        data class Failed(val reason: String) : DeleteOutcome
    }

    /**
     * Resolves Photo Picker or MediaStore URIs and prepares a zero-permission
     * MediaStore.createDeleteRequest IntentSender on Android 11+ (API 30+).
     */
    fun prepareDeleteOriginals(
        context: Context,
        items: List<Triple<String, Uri, Pair<String, Long>>>
    ): DeleteOutcome {
        if (items.isEmpty()) {
            return DeleteOutcome.Failed("No original videos available to delete.")
        }

        val resolvedPairs = items.mapNotNull { (id, uri, meta) ->
            resolveMediaStoreVideoUri(context, uri, meta.first, meta.second)?.let { id to it }
        }

        if (resolvedPairs.isEmpty()) {
            return DeleteOutcome.Failed("Android didn't expose a deletable MediaStore URI for this item.")
        }

        val ids = resolvedPairs.map { it.first }
        val uris = resolvedPairs.map { it.second }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, uris)
                DeleteOutcome.RequiresUserConsent(pendingIntent.intentSender, ids)
            }.getOrElse { t ->
                DeleteOutcome.Failed(t.message ?: "Unable to request video deletion.")
            }
        } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            try {
                var deleted = 0
                uris.forEach { uri ->
                    deleted += context.contentResolver.delete(uri, null, null)
                }
                if (deleted > 0) DeleteOutcome.DeletedDirectly(deleted)
                else DeleteOutcome.Failed("Could not delete original video.")
            } catch (sec: android.app.RecoverableSecurityException) {
                DeleteOutcome.RequiresUserConsent(sec.userAction.actionIntent.intentSender, ids)
            } catch (t: Throwable) {
                DeleteOutcome.Failed(t.message ?: "Unable to delete original video.")
            }
        } else {
            runCatching {
                var deleted = 0
                uris.forEach { uri ->
                    deleted += context.contentResolver.delete(uri, null, null)
                }
                if (deleted > 0) DeleteOutcome.DeletedDirectly(deleted)
                else DeleteOutcome.Failed("Permission denied while deleting original video.")
            }.getOrElse { t ->
                DeleteOutcome.Failed(t.message ?: "Unable to delete original video.")
            }
        }
    }

    private fun resolveMediaStoreVideoUri(
        context: Context,
        sourceUri: Uri,
        displayName: String,
        sizeBytes: Long
    ): Uri? {
        // Already a direct MediaStore video URI
        if (sourceUri.authority == MediaStore.AUTHORITY &&
            sourceUri.path?.contains("/video/media/") == true &&
            sourceUri.path?.contains("/picker/") != true
        ) {
            return sourceUri
        }

        // Photo Picker URI: try querying MediaStore.Video by display name + size
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        // Try direct document ID match first if picker URI ends with numeric MediaStore ID
        val lastSeg = sourceUri.lastPathSegment?.toLongOrNull()
        if (lastSeg != null) {
            val candidate = android.content.ContentUris.withAppendedId(collection, lastSeg)
            val exists = runCatching {
                context.contentResolver.query(
                    candidate,
                    arrayOf(MediaStore.Video.Media._ID),
                    null,
                    null,
                    null
                )?.use { it.moveToFirst() } ?: false
            }.getOrDefault(false)
            if (exists) return candidate
        }

        return runCatching {
            val selection = if (sizeBytes > 0L) {
                "${MediaStore.Video.Media.DISPLAY_NAME} = ? AND ${MediaStore.Video.Media.SIZE} = ?"
            } else {
                "${MediaStore.Video.Media.DISPLAY_NAME} = ?"
            }
            val args = if (sizeBytes > 0L) {
                arrayOf(displayName, sizeBytes.toString())
            } else {
                arrayOf(displayName)
            }
            context.contentResolver.query(
                collection,
                arrayOf(MediaStore.Video.Media._ID),
                selection,
                args,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    android.content.ContentUris.withAppendedId(collection, id)
                } else null
            }
        }.getOrNull()
    }

    private fun sanitizeBaseName(raw: String): String {
        val cleaned = raw
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_', '.', '-')
            .take(48)
        return cleaned.ifBlank { "kryptic_video" }
    }
}
