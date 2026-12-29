package com.example.explorer.storage

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.explorer.core.ExplorerFormatters
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerSourceKind
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class DirectVolumeRoot(
    val id: String,
    val label: String,
    val type: String, // INTERNAL, SD_CARD, USB_OTG
    val rootPath: String,
    val totalBytes: Long,
    val availableBytes: Long
) {
    val usedBytes: Long get() = (totalBytes - availableBytes).coerceAtLeast(0L)
    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

object DirectStorageHelper {

    fun hasFullStorageAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val read = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            val write = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            read && write
        }
    }

    fun buildAllFilesAccessIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
    }

    fun buildFallbackAllFilesAccessIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        } else {
            Intent(Settings.ACTION_SETTINGS)
        }
    }

    fun listDirectVolumes(context: Context): List<DirectVolumeRoot> {
        val result = mutableListOf<DirectVolumeRoot>()
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && sm != null) {
            runCatching {
                sm.storageVolumes.forEachIndexed { idx, vol ->
                    val dir = vol.directory ?: return@forEachIndexed
                    if (!dir.exists()) return@forEachIndexed
                    val desc = vol.getDescription(context).orEmpty().ifBlank {
                        if (vol.isPrimary) "Internal Storage" else "External ${idx + 1}"
                    }
                    val lower = desc.lowercase()
                    val type = when {
                        vol.isPrimary -> "INTERNAL"
                        lower.contains("usb") || lower.contains("otg") -> "USB_OTG"
                        else -> "SD_CARD"
                    }
                    val (total, avail) = statPath(dir.absolutePath)
                    result += DirectVolumeRoot(
                        id = vol.uuid ?: if (vol.isPrimary) "primary" else "vol_$idx",
                        label = desc,
                        type = type,
                        rootPath = dir.absolutePath,
                        totalBytes = total,
                        availableBytes = avail
                    )
                }
            }
        }
        if (result.isEmpty()) {
            @Suppress("DEPRECATION")
            val primary = Environment.getExternalStorageDirectory()
            val (total, avail) = statPath(primary.absolutePath)
            result += DirectVolumeRoot(
                id = "primary",
                label = "Internal Storage",
                type = "INTERNAL",
                rootPath = primary.absolutePath,
                totalBytes = total,
                availableBytes = avail
            )
        }
        return result
    }

    fun listDirectory(path: String): Result<List<ExplorerItem>> = runCatching {
        val dir = File(path)
        require(dir.exists() && dir.isDirectory) { "Folder not found." }
        val children = dir.listFiles() ?: throw SecurityException("Android restricts direct access to this system folder.")
        children.map { f -> f.toExplorerItem() }
    }

    fun File.toExplorerItem(): ExplorerItem {
        val isDir = isDirectory
        val mime = if (isDir) "vnd.android.document/directory" else ExplorerFormatters.guessMimeType(name)
        val type = ExplorerFileType.resolve(isDir, name, mime)
        val badge = ExplorerFormatters.badgeOf(isDir, name, type.defaultBadge)
        return ExplorerItem(
            uri = Uri.fromFile(this),
            documentId = absolutePath,
            name = name,
            isDirectory = isDir,
            mimeType = mime,
            sizeBytes = if (isDir) 0L else length(),
            lastModifiedMs = lastModified(),
            fileType = type,
            extensionBadge = badge,
            sourceKind = ExplorerSourceKind.DIRECT,
            parentTreeUri = null
        )
    }

    fun toShareableUri(context: Context, item: ExplorerItem): Uri {
        return if (item.sourceKind == ExplorerSourceKind.DIRECT) {
            runCatching {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    File(item.documentId)
                )
            }.getOrDefault(item.uri)
        } else item.uri
    }

    private fun sanitizeName(name: String): String {
        val cleaned = name.trim()
            .replace(Regex("""[\\/:*?"<>|\u0000]"""), "_")
        require(cleaned.isNotBlank() && cleaned != "." && cleaned != "..") { "Invalid name." }
        return cleaned
    }

    fun createFolder(parentPath: String, name: String): Result<File> = runCatching {
        val safe = sanitizeName(name)
        val target = File(parentPath, safe)
        require(!target.exists()) { "A file or folder with that name already exists." }
        require(target.mkdirs()) { "Unable to create folder here." }
        target
    }

    fun createTextFile(parentPath: String, name: String, content: String = ""): Result<File> = runCatching {
        val safe = sanitizeName(name)
        val target = File(parentPath, safe)
        require(!target.exists()) { "File already exists." }
        target.writeText(content, Charsets.UTF_8)
        target
    }

    fun rename(item: ExplorerItem, newName: String): Result<File> = runCatching {
        val safe = sanitizeName(newName)
        val src = File(item.documentId)
        val parent = src.parentFile ?: error("Parent folder unavailable.")
        val dst = File(parent, safe)
        if (src.absolutePath == dst.absolutePath) return@runCatching src
        val isCaseOnlyRename = runCatching {
            src.canonicalPath.equals(dst.canonicalPath, ignoreCase = true)
        }.getOrDefault(false)
        if (isCaseOnlyRename && dst.exists()) {
            val tmp = File(parent, ".kryptic_rename_${System.nanoTime()}_$safe")
            require(src.renameTo(tmp)) { "Rename failed." }
            if (!tmp.renameTo(dst)) {
                tmp.renameTo(src)
                error("Rename failed.")
            }
            dst
        } else {
            require(!dst.exists()) { "An item named \"$safe\" already exists." }
            require(src.renameTo(dst)) { "Rename failed." }
            dst
        }
    }

    fun duplicate(item: ExplorerItem): Result<File> = runCatching {
        val src = File(item.documentId)
        require(src.exists() && src.isFile) { "Select a file to duplicate." }
        val dst = uniqueFile(src.parentFile!!, src.name)
        copyFileChunked(src, dst)
        dst
    }

    fun copyOrMoveInto(
        src: File,
        destDir: File,
        move: Boolean,
        conflict: ConflictResolution
    ): File {
        require(src.exists()) { "Source missing: ${src.name}" }
        destDir.mkdirs()
        if (src.isDirectory) {
            val srcCanon = src.canonicalPath
            val destCanon = destDir.canonicalPath
            require(destCanon != srcCanon && !destCanon.startsWith("$srcCanon${File.separator}")) {
                "Cannot copy or move a folder into itself."
            }
        }
        val candidate = File(destDir, src.name)
        val replacingExisting = candidate.exists() && conflict == ConflictResolution.REPLACE
        val finalTarget = when {
            !candidate.exists() -> candidate
            conflict == ConflictResolution.SKIP -> return candidate
            conflict == ConflictResolution.REPLACE -> {
                if (candidate.canonicalPath == src.canonicalPath) return candidate
                candidate
            }
            else -> uniqueFile(destDir, src.name)
        }
        if (move && src.canonicalPath == finalTarget.canonicalPath) return finalTarget
        if (move && !replacingExisting && src.renameTo(finalTarget)) return finalTarget
        if (src.isDirectory) {
            if (replacingExisting) finalTarget.deleteRecursively()
            finalTarget.mkdirs()
            src.listFiles()?.forEach { child ->
                copyOrMoveInto(child, finalTarget, move = false, conflict = conflict)
            }
            if (move) {
                check(src.deleteRecursively()) { "Copied ${src.name}, but could not remove original." }
            }
        } else {
            val stageTarget = if (replacingExisting) {
                File(destDir, ".kryptic_tmp_${System.nanoTime()}_${src.name}")
            } else {
                finalTarget
            }
            try {
                copyFileChunked(src, stageTarget)
                check(stageTarget.exists() && stageTarget.length() == src.length()) {
                    "Copy verification failed for ${src.name}."
                }
                if (replacingExisting) {
                    if (finalTarget.exists()) finalTarget.deleteRecursively()
                    if (!stageTarget.renameTo(finalTarget)) {
                        copyFileChunked(stageTarget, finalTarget)
                        stageTarget.delete()
                    }
                }
                if (move) {
                    check(src.delete()) { "Copied ${src.name}, but could not remove original." }
                }
            } catch (t: Throwable) {
                runCatching { stageTarget.delete() }
                throw t
            }
        }
        return finalTarget
    }

    fun copyFromUriToDirect(
        context: Context,
        srcUri: Uri,
        desiredName: String,
        destDir: File,
        conflict: ConflictResolution
    ): File {
        destDir.mkdirs()
        val safeName = sanitizeName(desiredName)
        val candidate = File(destDir, safeName)
        val replacingExisting = candidate.exists() && conflict == ConflictResolution.REPLACE
        val finalTarget = when {
            !candidate.exists() -> candidate
            conflict == ConflictResolution.SKIP -> return candidate
            conflict == ConflictResolution.REPLACE -> candidate
            else -> uniqueFile(destDir, safeName)
        }
        val expectedSize = runCatching {
            context.contentResolver.query(
                srcUri,
                arrayOf(android.provider.OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
            } ?: -1L
        }.getOrDefault(-1L)

        val stageFile = File(destDir, ".kryptic_tmp_${System.nanoTime()}_$safeName")
        val buf = ByteArray(1024 * 1024)
        var written = 0L
        try {
            context.contentResolver.openInputStream(srcUri)?.use { input ->
                FileOutputStream(stageFile).use { out ->
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                        written += r
                    }
                    out.flush()
                }
            } ?: error("Cannot read $safeName")
            if (expectedSize > 0L) {
                check(written == expectedSize) { "Incomplete transfer for $safeName ($written/$expectedSize bytes)." }
            }
            if (replacingExisting && finalTarget.exists()) {
                finalTarget.deleteRecursively()
            }
            if (!stageFile.renameTo(finalTarget)) {
                copyFileChunked(stageFile, finalTarget)
                stageFile.delete()
            }
        } catch (t: Throwable) {
            runCatching { stageFile.delete() }
            throw t
        }
        return finalTarget
    }

    fun deleteRecursive(item: ExplorerItem): Boolean = runCatching {
        val f = File(item.documentId)
        if (!f.exists()) false else f.deleteRecursively()
    }.getOrDefault(false)

    private fun copyFileChunked(src: File, dst: File) {
        val buf = ByteArray(1024 * 1024)
        FileInputStream(src).use { input ->
            FileOutputStream(dst).use { out ->
                while (true) {
                    val r = input.read(buf)
                    if (r <= 0) break
                    out.write(buf, 0, r)
                }
                out.flush()
            }
        }
    }

    fun uniqueFile(dir: File, name: String): File {
        val dot = name.lastIndexOf('.')
        val hasExt = dot > 0 && dot < name.lastIndex
        val base = if (hasExt) name.substring(0, dot) else name
        val ext = if (hasExt) name.substring(dot + 1) else ""
        var counter = 1
        while (counter < 999) {
            val candidateName = if (ext.isNotBlank()) "$base ($counter).$ext" else "$base ($counter)"
            val f = File(dir, candidateName)
            if (!f.exists()) return f
            counter++
        }
        return File(dir, "${System.currentTimeMillis()}_$name")
    }

    private fun statPath(path: String): Pair<Long, Long> = runCatching {
        val stat = StatFs(path)
        stat.totalBytes to stat.availableBytes
    }.getOrDefault(0L to 0L)
}
