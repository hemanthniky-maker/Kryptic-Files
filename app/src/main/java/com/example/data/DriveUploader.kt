package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

object DriveUploader {

    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    private const val DRIVE_FOLDER_NAME = "Kryptic Dysmantle"
    private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"

    data class DriveUploadResult(
        val fileId: String,
        val webViewLink: String?
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(300, TimeUnit.SECONDS)
            .build()
    }

    suspend fun uploadVideo(
        context: Context,
        videoUri: Uri,
        displayName: String,
        accessToken: String,
        onProgress: (Float) -> Unit
    ): Result<DriveUploadResult> = withContext(Dispatchers.IO) {
        runCatching {
            val fileSize = queryUriSize(context, videoUri)
            if (fileSize <= 0L) {
                error("Cleaned video file size could not be read.")
            }

            // Step 1: Find or create the Kryptic Dysmantle folder inside Google Drive
            val folderId = findOrCreateFolder(accessToken)

            // Step 2: Initiate resumable upload session
            val metadataJson = JSONObject().apply {
                put("name", displayName)
                put("mimeType", "video/mp4")
                if (folderId != null) {
                    put("parents", JSONArray().put(folderId))
                }
            }.toString()

            val initRequest = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,name,webViewLink")
                .addHeader("Authorization", "Bearer $accessToken")
                .addHeader("X-Upload-Content-Type", "video/mp4")
                .addHeader("X-Upload-Content-Length", fileSize.toString())
                .post(metadataJson.toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
                .build()

            val uploadSessionUrl = httpClient.newCall(initRequest).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = parseDriveError(resp.code, resp.body?.string())
                    error(err)
                }
                resp.header("Location")
                    ?: error("Google Drive did not return an upload session URL.")
            }

            // Step 3: Stream the video bytes directly from MediaStore URI with progress
            val streamingBody = object : RequestBody() {
                override fun contentType() = "video/mp4".toMediaType()
                override fun contentLength() = fileSize

                override fun writeTo(sink: BufferedSink) {
                    val resolver = context.contentResolver
                    val buffer = ByteArray(64 * 1024)
                    var totalWritten = 0L
                    var lastReported = -1f

                    resolver.openInputStream(videoUri)?.use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            sink.write(buffer, 0, read)
                            totalWritten += read
                            val frac = (totalWritten.toFloat() / fileSize.toFloat()).coerceIn(0f, 1f)
                            if (frac - lastReported >= 0.01f || frac >= 1f) {
                                lastReported = frac
                                onProgress(frac)
                            }
                        }
                    } ?: error("Could not open cleaned video for upload.")
                }
            }

            val uploadRequest = Request.Builder()
                .url(uploadSessionUrl)
                .put(streamingBody)
                .build()

            httpClient.newCall(uploadRequest).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error(parseDriveError(resp.code, rawBody))
                }
                val json = JSONObject(rawBody)
                val fileId = json.optString("id")
                if (fileId.isBlank()) {
                    error("Drive upload completed without a file ID.")
                }
                val webLink = json.optString("webViewLink").takeIf {
                    it.startsWith("https://")
                } ?: "https://drive.google.com/file/d/$fileId/view"

                onProgress(1f)
                DriveUploadResult(fileId = fileId, webViewLink = webLink)
            }
        }
    }

    private fun findOrCreateFolder(accessToken: String): String? {
        return runCatching {
            val query = "name = '$DRIVE_FOLDER_NAME' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
            val encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
            val searchReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?q=$encodedQuery&fields=files(id,name)&pageSize=1")
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val existingId = httpClient.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val files = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files")
                files?.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
            }
            if (existingId != null) return@runCatching existingId

            val createJson = JSONObject().apply {
                put("name", DRIVE_FOLDER_NAME)
                put("mimeType", "application/vnd.google-apps.folder")
            }.toString()

            val createReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?fields=id")
                .addHeader("Authorization", "Bearer $accessToken")
                .post(createJson.toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
                .build()

            httpClient.newCall(createReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body?.string().orEmpty()).optString("id").takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun queryUriSize(context: Context, uri: Uri): Long {
        val reported = runCatching {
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
        if (reported > 0L) return reported

        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L)
    }

    private fun parseDriveError(code: Int, body: String?): String {
        val messageFromJson = runCatching {
            JSONObject(body.orEmpty()).optJSONObject("error")?.optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() }

        return when (code) {
            401 -> "Google Drive authorization expired. Tap Upload to sign in again."
            403 -> messageFromJson ?: "Google Drive access denied. Check Drive API quota or scope."
            404 -> "Google Drive session expired. Please try uploading again."
            else -> messageFromJson ?: "Upload failed (HTTP $code)."
        }
    }
}
