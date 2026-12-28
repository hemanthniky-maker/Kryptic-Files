package com.example.explorer.transfer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.example.explorer.core.TransferDao
import com.example.explorer.core.TransferRecordEntity
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

data class LanSharedFile(
    val id: String,
    val name: String,
    val uri: Uri,
    val mimeType: String,
    val sizeBytes: Long
)

data class LanServerState(
    val isRunning: Boolean = false,
    val url: String = "",
    val sharedFiles: List<LanSharedFile> = emptyList(),
    val receivedCount: Int = 0,
    val lastError: String? = null
)

class LanHttpServer(
    private val context: Context,
    private val transferDao: TransferDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val shared = CopyOnWriteArrayList<LanSharedFile>()

    val receiveDir: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "LanReceived").apply { mkdirs() }

    private val _state = MutableStateFlow(LanServerState())
    val state: StateFlow<LanServerState> = _state.asStateFlow()

    fun addSharedFile(file: LanSharedFile) {
        if (shared.none { it.uri == file.uri }) {
            shared.add(file)
            _state.value = _state.value.copy(sharedFiles = shared.toList())
        }
    }

    fun removeSharedFile(id: String) {
        shared.removeAll { it.id == id }
        _state.value = _state.value.copy(sharedFiles = shared.toList())
    }

    fun clearSharedFiles() {
        shared.clear()
        _state.value = _state.value.copy(sharedFiles = emptyList())
    }

    fun start(preferredPort: Int = 8080) {
        if (_state.value.isRunning) return
        val ip = detectLocalIpv4()
        if (ip == null) {
            _state.value = _state.value.copy(lastError = "Connect to Wi-Fi or hotspot first.")
            return
        }
        runCatching {
            val socket = try {
                ServerSocket(preferredPort)
            } catch (_: Exception) {
                ServerSocket(0)
            }
            serverSocket = socket
            val url = "http://$ip:${socket.localPort}/"
            _state.value = _state.value.copy(
                isRunning = true,
                url = url,
                sharedFiles = shared.toList(),
                lastError = null
            )
            acceptJob = scope.launch {
                while (!socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleClient(client) }
                }
            }
        }.onFailure { err ->
            _state.value = _state.value.copy(lastError = err.message ?: "Failed to start Wi-Fi server.")
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _state.value = _state.value.copy(isRunning = false, url = "")
    }

    fun generateQrBitmap(url: String, sizePx: Int = 512): Bitmap? {
        if (url.isBlank()) return null
        return runCatching {
            val matrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, sizePx, sizePx)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                for (x in 0 until sizePx) {
                    pixels[y * sizePx + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.RGB_565)
        }.getOrNull()
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { s ->
            val input = BufferedInputStream(s.getInputStream())
            val out = BufferedOutputStream(s.getOutputStream())
            val requestLine = readLineAscii(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0]
            val rawPath = parts[1]

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readLineAscii(input) ?: break
                if (line.isEmpty()) break
                val idx = line.indexOf(':')
                if (idx > 0) {
                    headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
            }

            when {
                method == "GET" && rawPath == "/" -> serveIndexHtml(out)
                method == "GET" && rawPath.startsWith("/download/") -> {
                    val id = URLDecoder.decode(rawPath.removePrefix("/download/"), "UTF-8")
                    serveFileDownload(id, out)
                }
                method == "POST" && rawPath.startsWith("/upload") -> {
                    val nameParam = rawPath.substringAfter("name=", "upload_${System.currentTimeMillis()}.bin")
                    val safeName = URLDecoder.decode(nameParam, "UTF-8")
                        .replace(Regex("[/\\\\:*?\"<>|]"), "_")
                        .ifBlank { "upload_${System.currentTimeMillis()}.bin" }
                    val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
                    handleRawUpload(input, out, safeName, contentLength)
                }
                else -> sendSimpleResponse(out, 404, "Not Found", "text/plain", "Not found")
            }
        }
    }

    private fun serveIndexHtml(out: OutputStream) {
        val rows = shared.joinToString("") { file ->
            val encodedId = URLEncoder.encode(file.id, "UTF-8")
            val escapedName = escapeHtml(file.name)
            "<div class='row'><span>$escapedName</span><a href='/download/$encodedId'>Download</a></div>"
        }.ifBlank { "<p class='muted'>No shared files selected on phone.</p>" }

        val html = """
            <!doctype html>
            <html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>
            <title>Kryptic Dysmantle Transfer</title>
            <style>
              body{background:#080809;color:#f3f3f5;font-family:system-ui,sans-serif;max-width:640px;margin:28px auto;padding:0 16px}
              h2{color:#fda811;margin-bottom:4px}.card{background:#121316;border-radius:14px;padding:16px;margin:16px 0}
              .row{display:flex;justify-content:space-between;align-items:center;padding:10px 0;border-bottom:1px solid #222}
              a,button{background:#fda811;color:#080809;text-decoration:none;border:0;border-radius:8px;padding:7px 14px;font-weight:600;cursor:pointer}
              .muted{color:#888;font-size:13px}
              input[type=file]{color:#ccc;margin-bottom:10px;display:block}
            </style></head><body>
            <h2>Kryptic Dysmantle</h2>
            <p class='muted'>Local Wi-Fi Transfer</p>
            <div class='card'><h3>Phone &rarr; PC</h3>$rows</div>
            <div class='card'><h3>PC &rarr; Phone</h3>
              <input id='f' type='file'><button onclick='up()'>Upload</button>
              <p id='st' class='muted'></p>
            </div>
            <script>
            async function up(){
              const el=document.getElementById('f'), st=document.getElementById('st');
              if(!el.files.length)return;
              const f=el.files[0]; st.textContent='Uploading '+f.name+'...';
              const res=await fetch('/upload?name='+encodeURIComponent(f.name),{method:'POST',body:f});
              st.textContent=res.ok?'Saved to phone: '+f.name:'Upload failed';
            }
            </script></body></html>
        """.trimIndent()
        sendSimpleResponse(out, 200, "OK", "text/html; charset=utf-8", html)
    }

    private suspend fun serveFileDownload(id: String, out: OutputStream) {
        val file = shared.firstOrNull { it.id == id }
        if (file == null) {
            sendSimpleResponse(out, 404, "Not Found", "text/plain", "File not found")
            return
        }
        val safeName = file.name.replace("\"", "_")
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ${file.mimeType.ifBlank { "application/octet-stream" }}\r\n")
            if (file.sizeBytes > 0L) append("Content-Length: ${file.sizeBytes}\r\n")
            append("Content-Disposition: attachment; filename=\"$safeName\"\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.US_ASCII))
        var transferred = 0L
        val recordId = UUID.randomUUID().toString()
        val res = runCatching {
            val buf = ByteArray(64 * 1024)
            context.contentResolver.openInputStream(file.uri)?.use { input ->
                while (true) {
                    val r = input.read(buf)
                    if (r <= 0) break
                    out.write(buf, 0, r)
                    transferred += r
                }
            }
            out.flush()
        }
        transferDao.upsert(
            TransferRecordEntity(
                id = recordId,
                protocol = "WIFI",
                direction = "UPLOAD",
                fileName = file.name,
                localUri = file.uri.toString(),
                remotePath = "LAN Client",
                bytesTotal = file.sizeBytes,
                bytesTransferred = transferred,
                status = if (res.isSuccess) "COMPLETED" else "FAILED",
                errorMessage = res.exceptionOrNull()?.message
            )
        )
    }

    private suspend fun handleRawUpload(
        input: InputStream,
        out: OutputStream,
        fileName: String,
        contentLength: Long
    ) {
        val target = File(receiveDir, fileName)
        var received = 0L
        val recordId = UUID.randomUUID().toString()
        val res = runCatching {
            val buf = ByteArray(64 * 1024)
            FileOutputStream(target).use { fos ->
                var remaining = contentLength
                while (contentLength <= 0L || remaining > 0L) {
                    val toRead = if (contentLength > 0L) minOf(remaining, buf.size.toLong()).toInt() else buf.size
                    val r = input.read(buf, 0, toRead)
                    if (r <= 0) break
                    fos.write(buf, 0, r)
                    received += r
                    if (contentLength > 0L) remaining -= r
                }
                fos.flush()
            }
        }
        transferDao.upsert(
            TransferRecordEntity(
                id = recordId,
                protocol = "WIFI",
                direction = "DOWNLOAD",
                fileName = fileName,
                localUri = Uri.fromFile(target).toString(),
                remotePath = "LAN Upload",
                bytesTotal = if (contentLength > 0L) contentLength else received,
                bytesTransferred = received,
                status = if (res.isSuccess) "COMPLETED" else "FAILED",
                errorMessage = res.exceptionOrNull()?.message
            )
        )
        if (res.isSuccess) {
            _state.value = _state.value.copy(receivedCount = _state.value.receivedCount + 1)
            sendSimpleResponse(out, 200, "OK", "text/plain", "OK")
        } else {
            sendSimpleResponse(out, 500, "Internal Server Error", "text/plain", "Error")
        }
    }

    private fun sendSimpleResponse(
        out: OutputStream,
        code: Int,
        status: String,
        contentType: String,
        body: String
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $code $status\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun readLineAscii(input: InputStream): String? {
        val baos = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) return if (baos.size() == 0) null else baos.toString("US-ASCII")
            if (b == '\n'.code) {
                val arr = baos.toByteArray()
                val len = if (prev == '\r'.code && arr.isNotEmpty()) arr.size - 1 else arr.size
                return String(arr, 0, len, Charsets.US_ASCII)
            }
            baos.write(b)
            prev = b
        }
    }

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun detectLocalIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    }.getOrNull()
}
