package com.example.model

import android.net.Uri
import java.util.UUID

enum class AspectRatioPreset(val label: String, val ratio: Float?) {
    ORIGINAL("Orig", null),
    R_9_16("9:16", 9f / 16f),
    R_16_9("16:9", 16f / 9f),
    R_1_1("1:1", 1f),
    R_4_5("4:5", 4f / 5f)
}

enum class EditorToolTab(val label: String) {
    TRIM("Trim"),
    SPEED("Speed"),
    COLOR("Color"),
    TRANSFORM("Frame"),
    TEXT("Text"),
    AUDIO("Audio")
}

data class EditorColorGrade(
    val brightness: Float = 0f,    // -0.5f .. 0.5f
    val contrast: Float = 1f,      // 0.5f .. 1.8f
    val saturation: Float = 1f,    // 0f .. 2f
    val warmth: Float = 0f,        // -1f .. 1f (cool .. warm)
    val sharpen: Float = 0f,       // 0f .. 1f
    val vignette: Float = 0f,      // 0f .. 1f
    val presetName: String = "Original"
) {
    val isNeutral: Boolean
        get() = brightness == 0f &&
            contrast == 1f &&
            saturation == 1f &&
            warmth == 0f &&
            sharpen == 0f &&
            vignette == 0f
}

object EditorColorPresets {
    val all: List<EditorColorGrade> = listOf(
        EditorColorGrade(presetName = "Original"),
        EditorColorGrade(brightness = 0.03f, contrast = 1.15f, saturation = 1.12f, sharpen = 0.25f, presetName = "Crisp"),
        EditorColorGrade(brightness = -0.02f, contrast = 1.24f, saturation = 0.0f, vignette = 0.35f, presetName = "Noir"),
        EditorColorGrade(brightness = 0.01f, contrast = 1.18f, saturation = 1.08f, warmth = 0.28f, vignette = 0.25f, presetName = "Amber"),
        EditorColorGrade(brightness = 0.02f, contrast = 1.12f, saturation = 0.88f, warmth = -0.25f, vignette = 0.2f, presetName = "Slate"),
        EditorColorGrade(brightness = 0.04f, contrast = 1.08f, saturation = 1.32f, warmth = 0.1f, presetName = "Vivid"),
        EditorColorGrade(brightness = -0.03f, contrast = 0.94f, saturation = 0.78f, warmth = 0.18f, vignette = 0.45f, presetName = "Film")
    )
}

data class EditorClip(
    val id: String = UUID.randomUUID().toString(),
    val sourceUriString: String,
    val cachePath: String,
    val displayName: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val width: Int = 1920,
    val height: Int = 1080,
    val hasAudio: Boolean = true,
    val speed: Float = 1f,
    val volume: Float = 1f,
    val muted: Boolean = false,
    val rotationDeg: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val opacity: Float = 1f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val colorGrade: EditorColorGrade = EditorColorGrade()
) {
    val trimmedSourceMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(200L)

    val effectiveDurationMs: Long
        get() = (trimmedSourceMs / speed.coerceIn(0.25f, 4f)).toLong().coerceAtLeast(200L)
}

data class EditorTextOverlay(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val startMs: Long = 0L,
    val endMs: Long = 3000L,
    val normalizedY: Float = 0.78f, // 0.12 (top) .. 0.88 (bottom)
    val fontSizeSp: Float = 22f,
    val colorHex: Long = 0xFFFFFFFFL,
    val hasBackgroundPill: Boolean = true
)

data class EditorAudioTrack(
    val id: String = UUID.randomUUID().toString(),
    val sourceUriString: String,
    val cachePath: String,
    val displayName: String,
    val durationMs: Long,
    val startOffsetMs: Long = 0L,
    val volume: Float = 0.85f,
    val muted: Boolean = false
)

data class EditorProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled Edit",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.ORIGINAL,
    val clips: List<EditorClip> = emptyList(),
    val textOverlays: List<EditorTextOverlay> = emptyList(),
    val audioTracks: List<EditorAudioTrack> = emptyList()
) {
    val totalDurationMs: Long
        get() = clips.sumOf { it.effectiveDurationMs }

    fun clipRangeOnTimeline(clipId: String): Pair<Long, Long>? {
        var cursor = 0L
        for (clip in clips) {
            val end = cursor + clip.effectiveDurationMs
            if (clip.id == clipId) return cursor to end
            cursor = end
        }
        return null
    }

    fun clipAtTimelineMs(timelineMs: Long): Pair<EditorClip, Long>? {
        if (clips.isEmpty()) return null
        var cursor = 0L
        val clamped = timelineMs.coerceIn(0L, totalDurationMs.coerceAtLeast(1L))
        for (clip in clips) {
            val end = cursor + clip.effectiveDurationMs
            if (clamped < end || clip.id == clips.last().id) {
                val localOffset = (clamped - cursor).coerceIn(0L, clip.effectiveDurationMs)
                val sourcePos = (clip.trimStartMs + (localOffset * clip.speed).toLong())
                    .coerceIn(clip.trimStartMs, clip.trimEndMs)
                return clip to sourcePos
            }
            cursor = end
        }
        val last = clips.last()
        return last to last.trimEndMs
    }
}

enum class ExportResolution(val label: String, val maxShortSide: Int?) {
    SOURCE("Source", null),
    HD_720("720p", 720),
    FHD_1080("1080p", 1080),
    UHD_4K("4K", 2160)
}

enum class ExportFps(val label: String, val value: Int?) {
    SOURCE("Source", null),
    FPS_24("24", 24),
    FPS_30("30", 30),
    FPS_60("60", 60)
}

data class EditorExportSettings(
    val resolution: ExportResolution = ExportResolution.SOURCE,
    val fps: ExportFps = ExportFps.SOURCE,
    val crf: Int = 18,
    val useHardwareEncoder: Boolean = false,
    val stripMetadataViaDismantle: Boolean = true
)

sealed interface EditorExportState {
    data object Idle : EditorExportState
    data class Rendering(val progress: Float, val stage: String) : EditorExportState
    data class Completed(
        val outputUri: Uri,
        val displayName: String,
        val handedOffToDismantle: Boolean
    ) : EditorExportState
    data class Failed(val message: String) : EditorExportState
}

data class EditorDraftSummary(
    val id: String,
    val title: String,
    val updatedAtMs: Long,
    val clipCount: Int,
    val totalDurationMs: Long,
    val aspectRatioLabel: String,
    val firstClipPath: String?
)

data class EditorUiState(
    val project: EditorProject? = null,
    val savedDrafts: List<EditorDraftSummary> = emptyList(),
    val activeClipId: String? = null,
    val activeTextId: String? = null,
    val activeTool: EditorToolTab = EditorToolTab.TRIM,
    val playheadMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isPreviewMuted: Boolean = false,
    val timelineZoomPxPerSec: Float = 56f,
    val isLoadingMedia: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val exportSettings: EditorExportSettings = EditorExportSettings(),
    val showExportSheet: Boolean = false,
    val exportState: EditorExportState = EditorExportState.Idle
) {
    val activeClip: EditorClip?
        get() = project?.clips?.firstOrNull { it.id == activeClipId } ?: project?.clips?.firstOrNull()

    val activeText: EditorTextOverlay?
        get() = project?.textOverlays?.firstOrNull { it.id == activeTextId }
}
