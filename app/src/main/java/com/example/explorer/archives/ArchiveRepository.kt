package com.example.explorer.archives

import android.content.Context
import android.net.Uri
import com.example.explorer.core.ExplorerFormatters
import com.github.junrar.Archive as RarArchive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import android.os.StatFs
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

enum class ArchiveFormat(val extension: String, val label: String) {
    ZIP("zip", "ZIP"),
    TAR("tar", "TAR"),
    TAR_GZ("tar.gz", "TAR.GZ"),
    SEVEN_Z("7z", "7Z"),
    RAR("rar", "RAR")
}

data class ArchiveEntryInfo(
    val path: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val isEncrypted: Boolean = false
)

data class ArchiveInspection(
    val format: ArchiveFormat,
    val entries: List<ArchiveEntryInfo>,
    val isPasswordRequired: Boolean = false,
    val isRar5Unsupported: Boolean = false,
    val message: String? = null
)

data class CreateArchiveOptions(
    val outputName: String,
    val format: ArchiveFormat = ArchiveFormat.ZIP,
    val password: String = "",
    val compressionLevel: Int = 5, // 0 store, 1 fast, 5 normal, 9 max
    val splitSizeMb: Int = 0 // 0 = no split (ZIP only)
)

class ArchiveRepository(private val context: Context) {

    private val workDir: File
        get() = File(context.cacheDir, "explorer_archives").apply { mkdirs() }

    /**
     * Copies a content Uri into a temporary working file for random-access archive engines.
     */
    suspend fun stageToTemp(uri: Uri, displayName: String): File = withContext(Dispatchers.IO) {
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dest = File(workDir, "${System.currentTimeMillis()}_$safeName")
        val buf = ByteArray(64 * 1024)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { out ->
                while (true) {
                    val r = input.read(buf)
                    if (r <= 0) break
                    out.write(buf, 0, r)
                }
            }
        } ?: error("Cannot read archive file.")
        dest
    }

    fun detectFormat(file: File): ArchiveFormat {
        val lower = file.name.lowercase()
        return when {
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> ArchiveFormat.TAR_GZ
            lower.endsWith(".tar") -> ArchiveFormat.TAR
            lower.endsWith(".7z") -> ArchiveFormat.SEVEN_Z
            lower.endsWith(".rar") -> ArchiveFormat.RAR
            else -> ArchiveFormat.ZIP
        }
    }

    private fun isRar5(file: File): Boolean = runCatching {
        val sig = ByteArray(8)
        FileInputStream(file).use { it.read(sig) }
        // RAR5 signature: 52 61 72 21 1A 07 01 00
        sig.size == 8 &&
            sig[0] == 0x52.toByte() && sig[1] == 0x61.toByte() &&
            sig[2] == 0x72.toByte() && sig[3] == 0x21.toByte() &&
            sig[4] == 0x1A.toByte() && sig[5] == 0x07.toByte() &&
            sig[6] == 0x01.toByte() && sig[7] == 0x00.toByte()
    }.getOrDefault(false)

    suspend fun inspectArchive(file: File, password: String = ""): ArchiveInspection =
        withContext(Dispatchers.IO) {
            val fmt = detectFormat(file)
            when (fmt) {
                ArchiveFormat.ZIP -> runCatching {
                    val zip = if (password.isNotEmpty()) ZipFile(file, password.toCharArray()) else ZipFile(file)
                    val entries = zip.fileHeaders.map { h ->
                        ArchiveEntryInfo(
                            path = h.fileName,
                            sizeBytes = h.uncompressedSize,
                            isDirectory = h.isDirectory,
                            isEncrypted = h.isEncrypted
                        )
                    }
                    ArchiveInspection(fmt, entries, isPasswordRequired = zip.isEncrypted && password.isEmpty())
                }.getOrElse { e ->
                    ArchiveInspection(fmt, emptyList(), message = e.message ?: "Unable to read ZIP.")
                }

                ArchiveFormat.SEVEN_Z -> runCatching {
                    val builder = SevenZFile.builder().setFile(file)
                    if (password.isNotEmpty()) builder.setPassword(password.toCharArray())
                    builder.get().use { sz ->
                        val entries = mutableListOf<ArchiveEntryInfo>()
                        var entry: SevenZArchiveEntry? = sz.nextEntry
                        while (entry != null) {
                            entries += ArchiveEntryInfo(entry.name, entry.size, entry.isDirectory)
                            entry = sz.nextEntry
                        }
                        ArchiveInspection(fmt, entries)
                    }
                }.getOrElse { e ->
                    val needsPwd = e.message?.contains("password", ignoreCase = true) == true
                    ArchiveInspection(fmt, emptyList(), isPasswordRequired = needsPwd, message = e.message)
                }

                ArchiveFormat.TAR -> runCatching {
                    val entries = mutableListOf<ArchiveEntryInfo>()
                    TarArchiveInputStream(BufferedInputStream(FileInputStream(file))).use { tis ->
                        var entry: TarArchiveEntry? = tis.nextEntry
                        while (entry != null) {
                            entries += ArchiveEntryInfo(entry.name, entry.size, entry.isDirectory)
                            entry = tis.nextEntry
                        }
                    }
                    ArchiveInspection(fmt, entries)
                }.getOrElse { e ->
                    ArchiveInspection(fmt, emptyList(), message = e.message)
                }

                ArchiveFormat.TAR_GZ -> runCatching {
                    val entries = mutableListOf<ArchiveEntryInfo>()
                    TarArchiveInputStream(GzipCompressorInputStream(BufferedInputStream(FileInputStream(file)))).use { tis ->
                        var entry: TarArchiveEntry? = tis.nextEntry
                        while (entry != null) {
                            entries += ArchiveEntryInfo(entry.name, entry.size, entry.isDirectory)
                            entry = tis.nextEntry
                        }
                    }
                    ArchiveInspection(fmt, entries)
                }.getOrElse { e ->
                    ArchiveInspection(fmt, emptyList(), message = e.message)
                }

                ArchiveFormat.RAR -> {
                    if (isRar5(file)) {
                        return@withContext ArchiveInspection(
                            format = fmt,
                            entries = emptyList(),
                            isRar5Unsupported = true,
                            message = "RAR5 requires an external archive app. RAR4 is supported natively."
                        )
                    }
                    runCatching {
                        RarArchive(file).use { rar ->
                            val entries = rar.fileHeaders.map { h ->
                                ArchiveEntryInfo(
                                    path = h.fileName.replace('\\', '/'),
                                    sizeBytes = h.fullUnpackSize,
                                    isDirectory = h.isDirectory,
                                    isEncrypted = h.isEncrypted
                                )
                            }
                            ArchiveInspection(fmt, entries, isPasswordRequired = rar.isEncrypted)
                        }
                    }.getOrElse { e ->
                        ArchiveInspection(fmt, emptyList(), message = e.message ?: "Unable to open RAR.")
                    }
                }
            }
        }

    suspend fun extractArchive(
        file: File,
        destDir: File,
        selectedPaths: Set<String> = emptySet(),
        password: String = ""
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            destDir.mkdirs()
            val canonicalDest = destDir.canonicalPath
            val availableBytes = runCatching {
                StatFs(destDir.absolutePath).availableBytes
            }.getOrDefault(Long.MAX_VALUE)
            // Guard against zip bombs / overflowing device storage (keep at least 32 MB free)
            val extractionBudgetBytes = (availableBytes - 32L * 1024L * 1024L).coerceAtLeast(16L * 1024L * 1024L)
            var extractedBytes = 0L
            fun accountBytes(delta: Long) {
                extractedBytes += delta
                if (extractedBytes > extractionBudgetBytes) {
                    error("Not enough free storage or oversized archive (safety limit reached).")
                }
            }

            var count = 0
            when (detectFormat(file)) {
                ArchiveFormat.ZIP -> {
                    val zip = if (password.isNotEmpty()) ZipFile(file, password.toCharArray()) else ZipFile(file)
                    val targetHeaders = if (selectedPaths.isEmpty()) {
                        zip.fileHeaders
                    } else {
                        zip.fileHeaders.filter { it.fileName in selectedPaths }
                    }
                    val totalDeclared = targetHeaders.sumOf { it.uncompressedSize.coerceAtLeast(0L) }
                    require(totalDeclared <= extractionBudgetBytes) {
                        "Not enough free space to extract archive (${totalDeclared / (1024 * 1024)} MB needed)."
                    }
                    if (selectedPaths.isEmpty()) {
                        zip.extractAll(destDir.absolutePath)
                        count = zip.fileHeaders.size
                    } else {
                        selectedPaths.forEach { entryPath ->
                            zip.extractFile(entryPath, destDir.absolutePath)
                            count++
                        }
                    }
                }

                ArchiveFormat.SEVEN_Z -> {
                    val builder = SevenZFile.builder().setFile(file)
                    if (password.isNotEmpty()) builder.setPassword(password.toCharArray())
                    builder.get().use { sz ->
                        val buf = ByteArray(64 * 1024)
                        var entry = sz.nextEntry
                        while (entry != null) {
                            if (selectedPaths.isEmpty() || entry.name in selectedPaths) {
                                val outFile = safeResolve(destDir, canonicalDest, entry.name)
                                if (entry.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile?.mkdirs()
                                    FileOutputStream(outFile).use { out ->
                                        while (true) {
                                            val r = sz.read(buf)
                                            if (r <= 0) break
                                            accountBytes(r.toLong())
                                            out.write(buf, 0, r)
                                        }
                                    }
                                    count++
                                }
                            }
                            entry = sz.nextEntry
                        }
                    }
                }

                ArchiveFormat.TAR, ArchiveFormat.TAR_GZ -> {
                    val raw = BufferedInputStream(FileInputStream(file))
                    val stream = if (detectFormat(file) == ArchiveFormat.TAR_GZ) {
                        GzipCompressorInputStream(raw)
                    } else raw
                    TarArchiveInputStream(stream).use { tis ->
                        val buf = ByteArray(64 * 1024)
                        var entry = tis.nextEntry
                        while (entry != null) {
                            if (selectedPaths.isEmpty() || entry.name in selectedPaths) {
                                val outFile = safeResolve(destDir, canonicalDest, entry.name)
                                if (entry.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile?.mkdirs()
                                    FileOutputStream(outFile).use { out ->
                                        while (true) {
                                            val r = tis.read(buf)
                                            if (r <= 0) break
                                            accountBytes(r.toLong())
                                            out.write(buf, 0, r)
                                        }
                                    }
                                    count++
                                }
                            }
                            entry = tis.nextEntry
                        }
                    }
                }

                ArchiveFormat.RAR -> {
                    require(!isRar5(file)) { "RAR5 is not supported natively. Open externally." }
                    RarArchive(file).use { rar ->
                        var header = rar.nextFileHeader()
                        while (header != null) {
                            val normalized = header.fileName.replace('\\', '/')
                            if (selectedPaths.isEmpty() || normalized in selectedPaths) {
                                val outFile = safeResolve(destDir, canonicalDest, normalized)
                                if (header.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile?.mkdirs()
                                    FileOutputStream(outFile).use { out ->
                                        rar.extractFile(header, out)
                                    }
                                    accountBytes(outFile.length())
                                    count++
                                }
                            }
                            header = rar.nextFileHeader()
                        }
                    }
                }
            }
            count
        }
    }

    suspend fun createArchiveFromUris(
        sourceUris: List<Pair<Uri, String>>,
        options: CreateArchiveOptions
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceUris.isNotEmpty()) { "Select at least one file." }
            val tempSources = sourceUris.map { (uri, name) ->
                val staged = File(workDir, "src_${System.nanoTime()}_${name.replace('/', '_')}")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(staged).use { out ->
                        input.copyTo(out, 64 * 1024)
                    }
                } ?: error("Cannot read $name")
                staged to name
            }

            val cleanBase = options.outputName.ifBlank { "archive_${System.currentTimeMillis()}" }
                .substringBeforeLast('.')
            val outFile = File(workDir, "$cleanBase.${options.format.extension}")
            if (outFile.exists()) outFile.delete()

            try {
                when (options.format) {
                    ArchiveFormat.ZIP -> {
                        val zip = if (options.password.isNotBlank()) {
                            ZipFile(outFile, options.password.toCharArray())
                        } else {
                            ZipFile(outFile)
                        }
                        val params = ZipParameters().apply {
                            compressionMethod = if (options.compressionLevel == 0) {
                                CompressionMethod.STORE
                            } else CompressionMethod.DEFLATE
                            compressionLevel = when {
                                options.compressionLevel <= 0 -> CompressionLevel.NORMAL
                                options.compressionLevel <= 2 -> CompressionLevel.FASTEST
                                options.compressionLevel <= 6 -> CompressionLevel.NORMAL
                                else -> CompressionLevel.MAXIMUM
                            }
                            if (options.password.isNotBlank()) {
                                isEncryptFiles = true
                                encryptionMethod = EncryptionMethod.AES
                                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                            }
                        }
                        if (options.splitSizeMb > 0) {
                            val splitBytes = options.splitSizeMb.toLong() * 1024L * 1024L
                            tempSources.forEachIndexed { idx, (f, displayName) ->
                                params.fileNameInZip = displayName
                                if (idx == 0) {
                                    zip.createSplitZipFile(listOf(f), params, true, splitBytes)
                                } else {
                                    zip.addFile(f, params)
                                }
                            }
                        } else {
                            tempSources.forEach { (f, displayName) ->
                                params.fileNameInZip = displayName
                                zip.addFile(f, params)
                            }
                        }
                    }

                    ArchiveFormat.TAR -> {
                        TarArchiveOutputStream(FileOutputStream(outFile)).use { tos ->
                            tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                            tempSources.forEach { (f, displayName) ->
                                val entry = TarArchiveEntry(f, displayName)
                                tos.putArchiveEntry(entry)
                                FileInputStream(f).use { it.copyTo(tos, 64 * 1024) }
                                tos.closeArchiveEntry()
                            }
                        }
                    }

                    ArchiveFormat.TAR_GZ -> {
                        TarArchiveOutputStream(GzipCompressorOutputStream(FileOutputStream(outFile))).use { tos ->
                            tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                            tempSources.forEach { (f, displayName) ->
                                val entry = TarArchiveEntry(f, displayName)
                                tos.putArchiveEntry(entry)
                                FileInputStream(f).use { it.copyTo(tos, 64 * 1024) }
                                tos.closeArchiveEntry()
                            }
                        }
                    }

                    ArchiveFormat.SEVEN_Z -> {
                        SevenZOutputFile(outFile).use { szOut ->
                            val buf = ByteArray(64 * 1024)
                            tempSources.forEach { (f, displayName) ->
                                val entry = szOut.createArchiveEntry(f, displayName)
                                szOut.putArchiveEntry(entry)
                                FileInputStream(f).use { fis ->
                                    while (true) {
                                        val r = fis.read(buf)
                                        if (r <= 0) break
                                        szOut.write(buf, 0, r)
                                    }
                                }
                                szOut.closeArchiveEntry()
                            }
                        }
                    }

                    ArchiveFormat.RAR -> error("RAR creation is proprietary. Choose ZIP, 7Z, or TAR.GZ.")
                }
            } finally {
                tempSources.forEach { (f, _) -> runCatching { f.delete() } }
            }
            outFile
        }
    }

    suspend fun renameZipEntry(file: File, oldName: String, newName: String, password: String = ""): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val backup = File(workDir, "${file.name}.${System.nanoTime()}.bak")
                file.copyTo(backup, overwrite = true)
                try {
                    val zip = if (password.isNotEmpty()) ZipFile(file, password.toCharArray()) else ZipFile(file)
                    zip.renameFile(oldName, newName)
                    runCatching { backup.delete() }
                } catch (t: Throwable) {
                    runCatching { backup.copyTo(file, overwrite = true) }
                    runCatching { backup.delete() }
                    throw t
                }
                Unit
            }
        }

    suspend fun removeZipEntry(file: File, entryName: String, password: String = ""): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val backup = File(workDir, "${file.name}.${System.nanoTime()}.bak")
                file.copyTo(backup, overwrite = true)
                try {
                    val zip = if (password.isNotEmpty()) ZipFile(file, password.toCharArray()) else ZipFile(file)
                    zip.removeFile(entryName)
                    runCatching { backup.delete() }
                } catch (t: Throwable) {
                    runCatching { backup.copyTo(file, overwrite = true) }
                    runCatching { backup.delete() }
                    throw t
                }
                Unit
            }
        }

    suspend fun copyFileToSafUri(file: File, targetUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                FileInputStream(file).use { it.copyTo(out, 64 * 1024) }
            } ?: error("Cannot write destination file.")
            Unit
        }
    }

    fun badgeFor(name: String): String = ExplorerFormatters.badgeOf(false, name, "ZIP")

    /**
     * Prevents Zip Slip path traversal attacks when extracting archives.
     */
    private fun safeResolve(destDir: File, canonicalDest: String, entryPath: String): File {
        val out = File(destDir, entryPath)
        val canonicalOut = out.canonicalPath
        require(canonicalOut.startsWith(canonicalDest + File.separator) || canonicalOut == canonicalDest) {
            "Unsafe archive entry path blocked: $entryPath"
        }
        return out
    }
}
