package com.example.explorer.utilities

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MediaUtilitiesRepository(private val context: Context) {

    val outDir: File
        get() = File(context.cacheDir, "explorer_media_tools").apply { mkdirs() }

    suspend fun inspectMediaMetadata(uri: Uri): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val rows = mutableListOf<Pair<String, String>>()
        val mmr = MediaMetadataRetriever()
        runCatching {
            mmr.setDataSource(context, uri)
            val fields = listOf(
                MediaMetadataRetriever.METADATA_KEY_TITLE to "Title",
                MediaMetadataRetriever.METADATA_KEY_ARTIST to "Artist",
                MediaMetadataRetriever.METADATA_KEY_ALBUM to "Album",
                MediaMetadataRetriever.METADATA_KEY_DURATION to "Duration (ms)",
                MediaMetadataRetriever.METADATA_KEY_MIMETYPE to "MIME",
                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH to "Width",
                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT to "Height",
                MediaMetadataRetriever.METADATA_KEY_BITRATE to "Bitrate",
                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION to "Rotation",
                MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE to "FPS"
            )
            fields.forEach { (key, label) ->
                mmr.extractMetadata(key)?.takeIf { it.isNotBlank() }?.let { rows += label to it }
            }
        }
        runCatching { mmr.release() }
        rows
    }

    suspend fun stageInput(uri: Uri, ext: String): File = withContext(Dispatchers.IO) {
        val dest = File(outDir, "in_${System.currentTimeMillis()}.${ext.ifBlank { "mp4" }}")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { out -> input.copyTo(out, 64 * 1024) }
        } ?: error("Cannot read media file.")
        dest
    }

    suspend fun compressVideo(uri: Uri, inputExt: String, crf: Int = 28): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val input = stageInput(uri, inputExt)
                val out = File(outDir, "compressed_${System.currentTimeMillis()}.mp4")
                val cmd = "-y -i \"${input.absolutePath}\" -c:v libx264 -preset veryfast -crf ${crf.coerceIn(18, 36)} -c:a aac -b:a 128k \"${out.absolutePath}\""
                val session = FFmpegKit.execute(cmd)
                input.delete()
                if (!ReturnCode.isSuccess(session.returnCode) || !out.exists()) {
                    error("Video compression failed.")
                }
                out
            }
        }

    suspend fun convertMedia(uri: Uri, inputExt: String, targetExt: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val input = stageInput(uri, inputExt)
                val cleanExt = targetExt.lowercase().trimStart('.')
                val out = File(outDir, "converted_${System.currentTimeMillis()}.$cleanExt")
                val cmd = when (cleanExt) {
                    "mp3" -> "-y -i \"${input.absolutePath}\" -vn -c:a libmp3lame -q:a 2 \"${out.absolutePath}\""
                    "m4a", "aac" -> "-y -i \"${input.absolutePath}\" -vn -c:a aac -b:a 192k \"${out.absolutePath}\""
                    "wav" -> "-y -i \"${input.absolutePath}\" -vn \"${out.absolutePath}\""
                    "mp4" -> "-y -i \"${input.absolutePath}\" -c:v libx264 -preset veryfast -crf 24 -c:a aac \"${out.absolutePath}\""
                    "mkv" -> "-y -i \"${input.absolutePath}\" -c copy \"${out.absolutePath}\""
                    else -> "-y -i \"${input.absolutePath}\" \"${out.absolutePath}\""
                }
                val session = FFmpegKit.execute(cmd)
                input.delete()
                if (!ReturnCode.isSuccess(session.returnCode) || !out.exists()) {
                    error("Conversion to $cleanExt failed.")
                }
                out
            }
        }

    suspend fun probeSummary(uri: Uri, inputExt: String): String = withContext(Dispatchers.IO) {
        val input = runCatching { stageInput(uri, inputExt) }.getOrNull() ?: return@withContext ""
        val info = runCatching {
            val session = FFprobeKit.getMediaInformation(input.absolutePath)
            val mi = session.mediaInformation
            buildString {
                mi?.format?.let { append("Format: $it\n") }
                mi?.duration?.let { append("Duration: ${it}s\n") }
                mi?.bitrate?.let { append("Bitrate: $it bps\n") }
                mi?.streams?.forEach { st ->
                    append("${st.type}: ${st.codec} ${st.width ?: ""}x${st.height ?: ""}\n")
                }
            }.trim()
        }.getOrDefault("")
        input.delete()
        info
    }
}
