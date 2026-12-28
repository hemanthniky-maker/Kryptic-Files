package com.example.explorer.transfer

import android.content.Context
import android.net.Uri
import com.example.explorer.core.NetworkServerDao
import com.example.explorer.core.NetworkServerEntity
import com.example.explorer.core.TransferDao
import com.example.explorer.core.TransferRecordEntity
import com.example.explorer.security.VaultCrypto
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import java.io.File
import java.io.FileOutputStream
import java.util.EnumSet
import java.util.Properties
import java.util.UUID

data class RemoteEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

class RemoteClientRepository(
    private val context: Context,
    private val serverDao: NetworkServerDao,
    private val transferDao: TransferDao
) {
    val serversFlow: Flow<List<NetworkServerEntity>> = serverDao.observeAll()
    val transfersFlow: Flow<List<TransferRecordEntity>> = transferDao.observeAll()

    val downloadDir: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "RemoteDownloads").apply { mkdirs() }

    suspend fun saveServer(
        id: String? = null,
        alias: String,
        protocol: String,
        host: String,
        port: Int,
        username: String,
        plainPassword: String,
        basePath: String,
        shareName: String
    ) {
        serverDao.upsert(
            NetworkServerEntity(
                id = id ?: UUID.randomUUID().toString(),
                alias = alias.ifBlank { "$protocol · $host" },
                protocol = protocol.uppercase(),
                host = host.trim(),
                port = port,
                username = username.trim(),
                encryptedPassword = VaultCrypto.encryptString(plainPassword),
                basePath = basePath.ifBlank { if (protocol.equals("SMB", true)) "" else "/" },
                shareName = shareName.trim()
            )
        )
    }

    suspend fun deleteServer(id: String) = serverDao.deleteById(id)
    suspend fun clearTransfers() = transferDao.clearAll()

    suspend fun listDirectory(server: NetworkServerEntity, path: String): Result<List<RemoteEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pwd = VaultCrypto.decryptString(server.encryptedPassword)
                when (server.protocol.uppercase()) {
                    "FTP" -> listFtp(server, pwd, path.ifBlank { "/" })
                    "SFTP" -> listSftp(server, pwd, path.ifBlank { "/" })
                    "SMB" -> listSmb(server, pwd, path)
                    else -> error("Unsupported protocol: ${server.protocol}")
                }
            }
        }

    suspend fun downloadFile(
        server: NetworkServerEntity,
        remotePath: String,
        fileName: String,
        onProgress: ((Long, Long) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        val recordId = UUID.randomUUID().toString()
        val dest = File(downloadDir, fileName)
        var bytesCopied = 0L
        val res = runCatching {
            val pwd = VaultCrypto.decryptString(server.encryptedPassword)
            when (server.protocol.uppercase()) {
                "FTP" -> bytesCopied = downloadFtp(server, pwd, remotePath, dest, onProgress)
                "SFTP" -> bytesCopied = downloadSftp(server, pwd, remotePath, dest, onProgress)
                "SMB" -> bytesCopied = downloadSmb(server, pwd, remotePath, dest, onProgress)
                else -> error("Unsupported protocol")
            }
            dest
        }
        transferDao.upsert(
            TransferRecordEntity(
                id = recordId,
                protocol = server.protocol,
                direction = "DOWNLOAD",
                fileName = fileName,
                localUri = Uri.fromFile(dest).toString(),
                remotePath = remotePath,
                bytesTotal = bytesCopied,
                bytesTransferred = bytesCopied,
                status = if (res.isSuccess) "COMPLETED" else "FAILED",
                errorMessage = res.exceptionOrNull()?.message
            )
        )
        res
    }

    suspend fun uploadFile(
        server: NetworkServerEntity,
        remoteDir: String,
        localUri: Uri,
        fileName: String,
        sizeBytes: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val recordId = UUID.randomUUID().toString()
        val remotePath = buildRemotePath(server.protocol, remoteDir, fileName)
        val res = runCatching {
            val pwd = VaultCrypto.decryptString(server.encryptedPassword)
            when (server.protocol.uppercase()) {
                "FTP" -> uploadFtp(server, pwd, remotePath, localUri)
                "SFTP" -> uploadSftp(server, pwd, remotePath, localUri)
                "SMB" -> uploadSmb(server, pwd, remotePath, localUri)
                else -> error("Unsupported protocol")
            }
        }
        transferDao.upsert(
            TransferRecordEntity(
                id = recordId,
                protocol = server.protocol,
                direction = "UPLOAD",
                fileName = fileName,
                localUri = localUri.toString(),
                remotePath = remotePath,
                bytesTotal = sizeBytes,
                bytesTransferred = if (res.isSuccess) sizeBytes else 0L,
                status = if (res.isSuccess) "COMPLETED" else "FAILED",
                errorMessage = res.exceptionOrNull()?.message
            )
        )
        res
    }

    // ---- FTP ----
    private fun listFtp(server: NetworkServerEntity, pwd: String, path: String): List<RemoteEntry> {
        val ftp = FTPClient()
        try {
            ftp.connectTimeout = 10_000
            ftp.connect(server.host, server.port.takeIf { it > 0 } ?: 21)
            if (!ftp.login(server.username.ifBlank { "anonymous" }, pwd)) error("FTP login failed.")
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            return ftp.listFiles(path).map { f ->
                RemoteEntry(
                    name = f.name,
                    path = if (path.endsWith("/")) "$path${f.name}" else "$path/${f.name}",
                    isDirectory = f.isDirectory,
                    sizeBytes = f.size,
                    lastModifiedMs = f.timestamp?.timeInMillis ?: 0L
                )
            }.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            runCatching { ftp.logout() }
            runCatching { ftp.disconnect() }
        }
    }

    private fun downloadFtp(
        server: NetworkServerEntity,
        pwd: String,
        remotePath: String,
        dest: File,
        onProgress: ((Long, Long) -> Unit)?
    ): Long {
        val ftp = FTPClient()
        try {
            ftp.connectTimeout = 10_000
            ftp.connect(server.host, server.port.takeIf { it > 0 } ?: 21)
            if (!ftp.login(server.username.ifBlank { "anonymous" }, pwd)) error("FTP login failed.")
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            var total = 0L
            ftp.retrieveFileStream(remotePath)?.use { input ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                        total += r
                        onProgress?.invoke(total, 0L)
                    }
                }
            } ?: error("FTP file stream failed.")
            ftp.completePendingCommand()
            return total
        } finally {
            runCatching { ftp.logout() }
            runCatching { ftp.disconnect() }
        }
    }

    private fun uploadFtp(server: NetworkServerEntity, pwd: String, remotePath: String, localUri: Uri) {
        val ftp = FTPClient()
        try {
            ftp.connectTimeout = 10_000
            ftp.connect(server.host, server.port.takeIf { it > 0 } ?: 21)
            if (!ftp.login(server.username.ifBlank { "anonymous" }, pwd)) error("FTP login failed.")
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            context.contentResolver.openInputStream(localUri)?.use { input ->
                if (!ftp.storeFile(remotePath, input)) error("FTP upload rejected.")
            } ?: error("Cannot read local file.")
        } finally {
            runCatching { ftp.logout() }
            runCatching { ftp.disconnect() }
        }
    }

    // ---- SFTP ----
    private fun listSftp(server: NetworkServerEntity, pwd: String, path: String): List<RemoteEntry> {
        val jsch = JSch()
        val session = jsch.getSession(server.username, server.host, server.port.takeIf { it > 0 } ?: 22)
        session.setPassword(pwd)
        session.setConfig(Properties().apply { put("StrictHostKeyChecking", "no") })
        session.connect(10_000)
        val channel = session.openChannel("sftp") as ChannelSftp
        try {
            channel.connect(10_000)
            @Suppress("UNCHECKED_CAST")
            val ls = channel.ls(path) as java.util.Vector<ChannelSftp.LsEntry>
            return ls.filter { it.filename != "." && it.filename != ".." }.map { e ->
                RemoteEntry(
                    name = e.filename,
                    path = if (path.endsWith("/")) "$path${e.filename}" else "$path/${e.filename}",
                    isDirectory = e.attrs.isDir,
                    sizeBytes = e.attrs.size,
                    lastModifiedMs = e.attrs.mTime.toLong() * 1000L
                )
            }.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            runCatching { channel.disconnect() }
            runCatching { session.disconnect() }
        }
    }

    private fun downloadSftp(
        server: NetworkServerEntity,
        pwd: String,
        remotePath: String,
        dest: File,
        onProgress: ((Long, Long) -> Unit)?
    ): Long {
        val jsch = JSch()
        val session = jsch.getSession(server.username, server.host, server.port.takeIf { it > 0 } ?: 22)
        session.setPassword(pwd)
        session.setConfig(Properties().apply { put("StrictHostKeyChecking", "no") })
        session.connect(10_000)
        val channel = session.openChannel("sftp") as ChannelSftp
        try {
            channel.connect(10_000)
            var total = 0L
            channel.get(remotePath).use { input ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                        total += r
                        onProgress?.invoke(total, 0L)
                    }
                }
            }
            return total
        } finally {
            runCatching { channel.disconnect() }
            runCatching { session.disconnect() }
        }
    }

    private fun uploadSftp(server: NetworkServerEntity, pwd: String, remotePath: String, localUri: Uri) {
        val jsch = JSch()
        val session = jsch.getSession(server.username, server.host, server.port.takeIf { it > 0 } ?: 22)
        session.setPassword(pwd)
        session.setConfig(Properties().apply { put("StrictHostKeyChecking", "no") })
        session.connect(10_000)
        val channel = session.openChannel("sftp") as ChannelSftp
        try {
            channel.connect(10_000)
            context.contentResolver.openInputStream(localUri)?.use { input ->
                channel.put(input, remotePath)
            } ?: error("Cannot read local file.")
        } finally {
            runCatching { channel.disconnect() }
            runCatching { session.disconnect() }
        }
    }

    // ---- SMB2/3 ----
    private fun listSmb(server: NetworkServerEntity, pwd: String, path: String): List<RemoteEntry> {
        val client = SMBClient()
        client.connect(server.host, server.port.takeIf { it > 0 } ?: 445).use { conn ->
            val auth = AuthenticationContext(server.username, pwd.toCharArray(), "")
            conn.authenticate(auth).use { session ->
                val share = session.connectShare(server.shareName.ifBlank { error("SMB share name required.") }) as DiskShare
                share.use { ds ->
                    val clean = path.trimStart('/', '\\').replace('/', '\\')
                    return ds.list(clean)
                        .filter { it.fileName != "." && it.fileName != ".." }
                        .map { info ->
                            val isDir = (info.fileAttributes and 0x10L) != 0L
                            val rel = if (clean.isBlank()) info.fileName else "$clean\\${info.fileName}"
                            RemoteEntry(
                                name = info.fileName,
                                path = rel,
                                isDirectory = isDir,
                                sizeBytes = info.endOfFile,
                                lastModifiedMs = info.lastWriteTime.toEpochMillis()
                            )
                        }
                        .sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
                }
            }
        }
    }

    private fun downloadSmb(
        server: NetworkServerEntity,
        pwd: String,
        remotePath: String,
        dest: File,
        onProgress: ((Long, Long) -> Unit)?
    ): Long {
        val client = SMBClient()
        client.connect(server.host, server.port.takeIf { it > 0 } ?: 445).use { conn ->
            val auth = AuthenticationContext(server.username, pwd.toCharArray(), "")
            conn.authenticate(auth).use { session ->
                val share = session.connectShare(server.shareName) as DiskShare
                share.use { ds ->
                    ds.openFile(
                        remotePath.trimStart('/', '\\').replace('/', '\\'),
                        EnumSet.of(AccessMask.GENERIC_READ),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OPEN,
                        null
                    ).use { file ->
                        var total = 0L
                        file.inputStream.use { input ->
                            FileOutputStream(dest).use { out ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    val r = input.read(buf)
                                    if (r <= 0) break
                                    out.write(buf, 0, r)
                                    total += r
                                    onProgress?.invoke(total, 0L)
                                }
                            }
                        }
                        return total
                    }
                }
            }
        }
    }

    private fun uploadSmb(server: NetworkServerEntity, pwd: String, remotePath: String, localUri: Uri) {
        val client = SMBClient()
        client.connect(server.host, server.port.takeIf { it > 0 } ?: 445).use { conn ->
            val auth = AuthenticationContext(server.username, pwd.toCharArray(), "")
            conn.authenticate(auth).use { session ->
                val share = session.connectShare(server.shareName) as DiskShare
                share.use { ds ->
                    ds.openFile(
                        remotePath.trimStart('/', '\\').replace('/', '\\'),
                        EnumSet.of(AccessMask.GENERIC_WRITE),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OVERWRITE_IF,
                        null
                    ).use { file ->
                        context.contentResolver.openInputStream(localUri)?.use { input ->
                            file.outputStream.use { out -> input.copyTo(out, 64 * 1024) }
                        } ?: error("Cannot read local file.")
                    }
                }
            }
        }
    }

    private fun buildRemotePath(protocol: String, dir: String, fileName: String): String {
        return if (protocol.equals("SMB", true)) {
            val cleanDir = dir.trim('/').trim('\\').replace('/', '\\')
            if (cleanDir.isBlank()) fileName else "$cleanDir\\$fileName"
        } else {
            val cleanDir = dir.trimEnd('/')
            if (cleanDir.isBlank()) "/$fileName" else "$cleanDir/$fileName"
        }
    }
}
