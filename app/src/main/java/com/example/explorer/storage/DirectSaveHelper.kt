package com.example.explorer.storage

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Resolves a writable local folder (preferring the source file's directory, falling back to
 * Downloads) and saves files directly without opening Android's external document picker.
 */
object DirectSaveHelper {

    fun defaultDownloadsDir(): File {
        @Suppress("DEPRECATION")
        return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            .apply { mkdirs() }
    }

    fun resolveTargetDir(context: Context, sourceUris: List<Uri>): File {
        @Suppress("DEPRECATION")
        val primaryRoot = Environment.getExternalStorageDirectory()
        val fileDirs = sourceUris.mapNotNull { uri ->
            when {
                uri.scheme == "file" && !uri.path.isNullOrBlank() -> File(uri.path!!).parentFile
                uri.scheme == "content" -> runCatching {
                    val cols = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        arrayOf(
                            android.provider.MediaStore.MediaColumns.DATA,
                            android.provider.MediaStore.MediaColumns.RELATIVE_PATH
                        )
                    } else {
                        arrayOf(android.provider.MediaStore.MediaColumns.DATA)
                    }
                    context.contentResolver.query(uri, cols, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val dataPath = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.DATA)
                                .takeIf { it >= 0 && !cursor.isNull(it) }
                                ?.let { cursor.getString(it) }
                                ?.takeIf { it.isNotBlank() }
                            if (dataPath != null) {
                                File(dataPath).parentFile
                            } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                val relPath = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.RELATIVE_PATH)
                                    .takeIf { it >= 0 && !cursor.isNull(it) }
                                    ?.let { cursor.getString(it) }
                                    ?.trim('/')
                                    ?.takeIf { it.isNotBlank() }
                                relPath?.let { File(primaryRoot, it).apply { if (!exists()) mkdirs() } }
                            } else null
                        } else null
                    }
                }.getOrNull()
                else -> null
            }
        }.filter { it.exists() && it.isDirectory && it.canWrite() }
            .distinctBy { it.absolutePath }

        return if (fileDirs.size == 1) fileDirs.first() else defaultDownloadsDir()
    }

    fun resolveTargetDir(context: Context, sourceUri: Uri?): File {
        return if (sourceUri != null) resolveTargetDir(context, listOf(sourceUri)) else defaultDownloadsDir()
    }

    fun uniqueFile(dir: File, desiredName: String): File {
        dir.mkdirs()
        val safeName = desiredName.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "output" }
        var candidate = File(dir, safeName)
        if (!candidate.exists()) return candidate

        val dot = safeName.lastIndexOf('.')
        val stem = if (dot > 0) safeName.substring(0, dot) else safeName
        val ext = if (dot > 0) safeName.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "$stem ($index)$ext")
            index++
        }
        return candidate
    }

    fun uniqueDir(parent: File, desiredName: String): File {
        parent.mkdirs()
        val safeName = desiredName.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "extracted" }
        var candidate = File(parent, safeName)
        if (!candidate.exists()) return candidate.apply { mkdirs() }
        var index = 1
        while (candidate.exists()) {
            candidate = File(parent, "$safeName ($index)")
            index++
        }
        return candidate.apply { mkdirs() }
    }

    suspend fun copyFileToLocalDir(
        context: Context,
        sourceFile: File,
        targetDir: File,
        desiredName: String = sourceFile.name
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dest = uniqueFile(targetDir, desiredName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, 64 * 1024)
                }
            }
            scanFiles(context, listOf(dest))
            dest
        }
    }

    suspend fun copyDirContentsToLocalDir(
        context: Context,
        sourceDir: File,
        destDir: File
    ): Result<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            destDir.mkdirs()
            val created = mutableListOf<File>()
            sourceDir.walkTopDown().forEach { src ->
                val rel = src.relativeTo(sourceDir).path
                if (rel.isEmpty()) return@forEach
                val target = File(destDir, rel)
                if (src.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    FileInputStream(src).use { input ->
                        FileOutputStream(target).use { output ->
                            input.copyTo(output, 64 * 1024)
                        }
                    }
                    created += target
                }
            }
            scanFiles(context, created)
            created
        }
    }

    fun scanFiles(context: Context, files: List<File>) {
        if (files.isEmpty()) return
        val paths = files.map { it.absolutePath }.toTypedArray()
        runCatching {
            MediaScannerConnection.scanFile(context.applicationContext, paths, null, null)
        }
    }

    fun displayFolderName(dir: File): String {
        val downloads = defaultDownloadsDir().absolutePath
        return if (dir.absolutePath == downloads) "Downloads" else dir.name.ifBlank { dir.absolutePath }
    }
}
