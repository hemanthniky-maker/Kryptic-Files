package com.example.explorer.core

import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.KrypticMonoStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExplorerFormatters {

    fun formatSize(context: Context, bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return Formatter.formatShortFileSize(context, bytes)
    }

    fun formatRelativeDate(timestampMs: Long): String {
        if (timestampMs <= 0L) return ""
        return DateUtils.getRelativeTimeSpanString(
            timestampMs,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_ALL
        ).toString()
    }

    fun formatFullDate(timestampMs: Long): String {
        if (timestampMs <= 0L) return "Unknown"
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(timestampMs))
    }

    fun extensionOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return if (ext == name.lowercase(Locale.US)) "" else ext
    }

    fun badgeOf(isDirectory: Boolean, name: String, fallback: String = "FILE"): String {
        if (isDirectory) return ""
        val ext = extensionOf(name).uppercase(Locale.US)
        return when {
            ext.isNotBlank() && ext.length <= 4 -> ext
            fallback.length <= 4 -> fallback
            else -> "FILE"
        }
    }

    fun isHiddenName(name: String): Boolean = name.startsWith(".")

    fun guessMimeType(name: String): String {
        return when (extensionOf(name)) {
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "3gp" -> "video/3gpp"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            "bmp" -> "image/bmp"
            "heic", "heif" -> "image/heif"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "ogg", "opus" -> "audio/ogg"
            "pdf" -> "application/pdf"
            "txt", "log", "srt", "vtt" -> "text/plain"
            "md" -> "text/markdown"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "js" -> "text/javascript"
            "kt", "java", "py", "sh", "yaml", "yml" -> "text/plain"
            "csv" -> "text/csv"
            "zip" -> "application/zip"
            "rar" -> "application/vnd.rar"
            "7z" -> "application/x-7z-compressed"
            "tar" -> "application/x-tar"
            "gz" -> "application/gzip"
            "apk" -> "application/vnd.android.package-archive"
            else -> "application/octet-stream"
        }
    }

    fun categorizeFile(
        name: String,
        mimeType: String,
        folderPath: String,
        isDirectory: Boolean
    ): String {
        if (isDirectory) return "FOLDER"
        val ext = extensionOf(name)
        val mime = mimeType.lowercase(Locale.US)
        val pathLower = folderPath.lowercase(Locale.US)
        val segments = pathLower.split('/').filter { it.isNotBlank() }
        return when {
            ext == "apk" || mime == "application/vnd.android.package-archive" -> "APKS"
            ext in archiveExts || mime.contains("zip") || mime.contains("tar") || mime.contains("compressed") -> "ARCHIVES"
            ext == "pdf" || mime == "application/pdf" -> "PDF"
            segments.any { it == "screenshots" } && (mime.startsWith("image/") || ext in imageExts) -> "SCREENSHOTS"
            segments.any { it == "screenrecord" || it == "screenrecords" || it == "screen recordings" || it == "recordings" } &&
                (mime.startsWith("video/") || ext in videoExts) -> "SCREEN_REC"
            mime.startsWith("image/") || ext in imageExts -> "IMAGES"
            mime.startsWith("video/") || ext in videoExts -> "VIDEOS"
            mime.startsWith("audio/") || ext in audioExts -> "AUDIO"
            ext in docExts -> "DOCUMENTS"
            ext in textExts || mime.startsWith("text/") || ext in codeExts -> "TEXT"
            segments.any { it == "download" || it == "downloads" } -> "DOWNLOADS"
            pathLower.contains("whatsapp") -> "WHATSAPP"
            pathLower.contains("telegram") -> "TELEGRAM"
            pathLower.contains("bluetooth") -> "BLUETOOTH"
            else -> "OTHER"
        }
    }

    val videoExts = setOf("mp4", "mov", "m4v", "mkv", "webm", "avi", "3gp", "flv", "wmv", "mts", "m2ts")
    val imageExts = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "svg", "dng")
    val audioExts = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma")
    val archiveExts = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz")
    val textExts = setOf("txt", "md", "log", "csv", "srt", "vtt")
    val codeExts = setOf("json", "xml", "html", "htm", "css", "js", "ts", "kt", "java", "py", "sh", "yaml", "yml", "gradle", "properties")
    val docExts = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "rtf", "epub")
}

/**
 * Tiny file-type micro-badge ONLY — enforces the strict minimal Explorer rule.
 */
@Composable
fun MicroTypeBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    if (label.isBlank()) return
    Text(
        text = label.take(4).uppercase(Locale.US),
        style = KrypticMonoStyle.copy(
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f))
            .padding(horizontal = 3.5.dp, vertical = 1.dp)
    )
}
