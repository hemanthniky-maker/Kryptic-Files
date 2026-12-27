package com.example.model

import android.net.Uri
import java.util.Locale

enum class CleaningMode(val id: String, val label: String) {
    FAST("fast", "Fast"),
    BALANCED("balanced", "Balanced");

    companion object {
        fun fromId(id: String?): CleaningMode =
            entries.firstOrNull { it.id == id } ?: FAST
    }
}

data class CleaningOptions(
    val mode: CleaningMode = CleaningMode.FAST,
    val removeAudio: Boolean = false,
    val useHardwareEncoder: Boolean = false
)

enum class TagScope(val label: String) {
    CONTAINER("CONTAINER"),
    VIDEO("VIDEO"),
    AUDIO("AUDIO"),
    DATA("DATA"),
    CHAPTER("CHAPTER")
}

data class MetadataTag(
    val scope: TagScope,
    val key: String,
    val value: String,
    val isAiOrProvenance: Boolean = false,
    val isHighlighted: Boolean = false
)

data class VideoProbeInfo(
    val width: Int = 0,
    val height: Int = 0,
    val fps: Double = 0.0,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val containerFormat: String = "mp4",
    val videoCodec: String = "unknown",
    val pixelFormat: String = "",
    val audioCodec: String? = null,
    val audioSampleRate: Int = 0,
    val audioChannels: Int = 0,
    val bitrateBps: Long = 0L,
    val hasAudio: Boolean = false,
    val chapterCount: Int = 0,
    val extraStreamCount: Int = 0,
    val tags: List<MetadataTag> = emptyList()
) {
    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}x${height}" else "Unknown"

    val fpsLabel: String
        get() = if (fps > 0.0) {
            if (fps % 1.0 < 0.05) "${fps.toInt()} fps"
            else String.format(Locale.US, "%.2f fps", fps)
        } else "—"

    val durationLabel: String
        get() = formatDurationMs(durationMs)

    val fileSizeLabel: String
        get() = formatByteSize(fileSizeBytes)

    val bitrateLabel: String
        get() = if (bitrateBps > 0L) {
            String.format(Locale.US, "%.1f Mbps", bitrateBps / 1_000_000.0)
        } else "—"

    val audioSummary: String
        get() = if (!hasAudio || audioCodec.isNullOrBlank()) {
            "No Audio"
        } else {
            val sr = if (audioSampleRate > 0) " • ${audioSampleRate / 1000} kHz" else ""
            val ch = when (audioChannels) {
                1 -> " • Mono"
                2 -> " • Stereo"
                in 3..16 -> " • ${audioChannels}ch"
                else -> ""
            }
            audioCodec.uppercase(Locale.US) + sr + ch
        }

    val totalTagCount: Int get() = tags.size
    val highlightedTagCount: Int get() = tags.count { it.isHighlighted }
    val hasAiProvenanceTags: Boolean get() = tags.any { it.isAiOrProvenance }

    val isVerifiedClean: Boolean
        get() = tags.none { it.isHighlighted } &&
            chapterCount == 0 &&
            extraStreamCount == 0
}

data class QueuedVideo(
    val id: String,
    val sourceUri: Uri,
    val displayName: String,
    val cacheInputPath: String? = null,
    val thumbnailPath: String? = null,
    val sizeBytes: Long = 0L,
    val probeInfo: VideoProbeInfo? = null,
    val isProbing: Boolean = true,
    val probeError: String? = null
)

sealed interface DriveUploadState {
    data object Idle : DriveUploadState
    data class Uploading(val progress: Float) : DriveUploadState
    data class Uploaded(val fileId: String, val webViewLink: String?) : DriveUploadState
    data class Failed(val message: String) : DriveUploadState
}

data class CleanedVideoResult(
    val id: String,
    val sourceUri: Uri? = null,
    val sourceName: String,
    val outputDisplayName: String,
    val outputUri: Uri?,
    val beforeInfo: VideoProbeInfo,
    val afterInfo: VideoProbeInfo?,
    val modeUsed: CleaningMode,
    val removedAudio: Boolean,
    val usedHardwareEncoder: Boolean,
    val elapsedMs: Long,
    val succeeded: Boolean,
    val originalDeleted: Boolean = false,
    val driveUploadState: DriveUploadState = DriveUploadState.Idle,
    val errorMessage: String? = null
)

data class ProcessingProgress(
    val currentIndex: Int = 0,
    val totalCount: Int = 1,
    val currentFileName: String = "",
    val percent: Float = 0f,
    val speedLabel: String = "",
    val processedMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val stageMessage: String = "Preparing container..."
)

fun formatDurationMs(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSeconds = durationMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}
