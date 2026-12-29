package com.example.model

import android.net.Uri
import java.util.UUID

enum class AspectRatioPreset(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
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

enum class EditorTrackType(val shortPrefix: String, val label: String) {
    VIDEO("V", "Video"),
    AUDIO("A", "Audio"),
    TEXT("T", "Text")
}

data class EditorTrack(
    val id: String = UUID.randomUUID().toString(),
    val type: EditorTrackType,
    val name: String,
    val orderIndex: Int = 0,
    val visible: Boolean = true,
    val muted: Boolean = false,
    val locked: Boolean = false
)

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
    val trackId: String = DEFAULT_VIDEO_TRACK_ID,
    val timelineStartMs: Long = 0L,
    val sourceUriString: String,
    val cachePath: String,
    val displayName: String,
    val isImage: Boolean = false,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val width: Int = 1920,
    val height: Int = 1080,
    val fps: Float = 30f,
    val hasAudio: Boolean = !isImage,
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
        get() = (trimEndMs - trimStartMs).coerceAtLeast(250L)

    val effectiveDurationMs: Long
        get() = if (isImage) {
            trimmedSourceMs
        } else {
            (trimmedSourceMs / speed.coerceIn(0.25f, 4f)).toLong().coerceAtLeast(250L)
        }

    val timelineEndMs: Long
        get() = timelineStartMs + effectiveDurationMs

    companion object {
        const val DEFAULT_VIDEO_TRACK_ID = "track_v1"
        const val MAX_IMAGE_DURATION_MS = 30_000L
    }
}

data class EditorTextOverlay(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String = DEFAULT_TEXT_TRACK_ID,
    val text: String,
    val startMs: Long = 0L,
    val endMs: Long = 3000L,
    val normalizedY: Float = 0.78f, // 0.10 (top) .. 0.90 (bottom)
    val fontSizeSp: Float = 22f,
    val colorHex: Long = 0xFFFFFFFFL,
    val hasBackgroundPill: Boolean = true
) {
    val durationMs: Long
        get() = (endMs - startMs).coerceAtLeast(250L)

    companion object {
        const val DEFAULT_TEXT_TRACK_ID = "track_t1"
    }
}

data class EditorAudioTrack(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String = DEFAULT_AUDIO_TRACK_ID,
    val sourceUriString: String,
    val cachePath: String,
    val displayName: String,
    val durationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = durationMs,
    val startOffsetMs: Long = 0L,
    val volume: Float = 0.85f,
    val muted: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L
) {
    val trimmedDurationMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(250L)

    val timelineEndMs: Long
        get() = startOffsetMs + trimmedDurationMs

    companion object {
        const val DEFAULT_AUDIO_TRACK_ID = "track_a1"
    }
}

data class EditorProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled Edit",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.ORIGINAL,
    val tracks: List<EditorTrack> = defaultTracks(),
    val clips: List<EditorClip> = emptyList(),
    val textOverlays: List<EditorTextOverlay> = emptyList(),
    val audioTracks: List<EditorAudioTrack> = emptyList()
) {
    val videoTracks: List<EditorTrack>
        get() = tracks.filter { it.type == EditorTrackType.VIDEO }.sortedBy { it.orderIndex }

    val audioTimelineTracks: List<EditorTrack>
        get() = tracks.filter { it.type == EditorTrackType.AUDIO }.sortedBy { it.orderIndex }

    val textTracks: List<EditorTrack>
        get() = tracks.filter { it.type == EditorTrackType.TEXT }.sortedBy { it.orderIndex }

    val totalDurationMs: Long
        get() {
            val maxVideo = clips.maxOfOrNull { it.timelineEndMs } ?: 0L
            val maxAudio = audioTracks.maxOfOrNull { it.timelineEndMs } ?: 0L
            val maxText = textOverlays.maxOfOrNull { it.endMs } ?: 0L
            return maxOf(maxVideo, maxAudio, maxText)
        }

    fun isTrackLocked(trackId: String): Boolean =
        tracks.firstOrNull { it.id == trackId }?.locked == true

    fun isTrackVisible(trackId: String): Boolean =
        tracks.firstOrNull { it.id == trackId }?.visible != false

    fun isTrackMuted(trackId: String): Boolean =
        tracks.firstOrNull { it.id == trackId }?.muted == true

    fun clipRangeOnTimeline(clipId: String): Pair<Long, Long>? {
        val clip = clips.firstOrNull { it.id == clipId } ?: return null
        return clip.timelineStartMs to clip.timelineEndMs
    }

    /**
     * Returns all visible video/image clips active at [timelineMs], ordered bottom-to-top
     * (lowest track order first, highest overlay track last).
     */
    fun activeVisualClipsAt(timelineMs: Long): List<EditorClip> {
        val trackOrder = videoTracks.associate { it.id to it.orderIndex }
        return clips.filter { clip ->
            isTrackVisible(clip.trackId) &&
                timelineMs >= clip.timelineStartMs &&
                timelineMs < clip.timelineEndMs
        }.sortedBy { trackOrder[it.trackId] ?: 0 }
    }

    /**
     * Returns the topmost visible video/image clip covering [timelineMs] (or at the final boundary)
     * along with its local source playback timestamp.
     */
    fun clipAtTimelineMs(timelineMs: Long): Pair<EditorClip, Long>? {
        if (clips.isEmpty()) return null
        val maxTotal = totalDurationMs.coerceAtLeast(1L)
        val clamped = timelineMs.coerceIn(0L, maxTotal)
        val active = activeVisualClipsAt(clamped).lastOrNull()
            ?: activeVisualClipsAt((clamped - 1L).coerceAtLeast(0L)).lastOrNull()
            ?: return null
        val localOffset = (clamped - active.timelineStartMs).coerceIn(0L, active.effectiveDurationMs)
        val sourcePos = if (active.isImage) {
            localOffset
        } else {
            (active.trimStartMs + (localOffset * active.speed.coerceIn(0.25f, 4f)).toLong())
                .coerceIn(active.trimStartMs, active.trimEndMs)
        }
        return active to sourcePos
    }

    /**
     * Collects snap anchor timestamps across all clips, audio clips, and text overlays (excluding [excludeId]).
     */
    fun snapTargets(excludeId: String? = null, playheadMs: Long? = null): List<Long> {
        val targets = mutableSetOf(0L)
        if (playheadMs != null) targets += playheadMs.coerceAtLeast(0L)
        clips.filter { it.id != excludeId }.forEach { c ->
            targets += c.timelineStartMs
            targets += c.timelineEndMs
        }
        audioTracks.filter { it.id != excludeId }.forEach { a ->
            targets += a.startOffsetMs
            targets += a.timelineEndMs
        }
        textOverlays.filter { it.id != excludeId }.forEach { t ->
            targets += t.startMs
            targets += t.endMs
        }
        return targets.sorted()
    }

    /**
     * Ensures track definitions exist for all clips/overlays/audio and keeps clip fades & trim bounds valid.
     */
    fun ensureTracksAndClamp(): EditorProject {
        val ensured = tracks.toMutableList()
        if (ensured.none { it.type == EditorTrackType.VIDEO }) {
            ensured += EditorTrack(
                id = EditorClip.DEFAULT_VIDEO_TRACK_ID,
                type = EditorTrackType.VIDEO,
                name = "V1",
                orderIndex = 0
            )
        }
        if (ensured.none { it.type == EditorTrackType.AUDIO }) {
            ensured += EditorTrack(
                id = EditorAudioTrack.DEFAULT_AUDIO_TRACK_ID,
                type = EditorTrackType.AUDIO,
                name = "A1",
                orderIndex = 0
            )
        }
        if (ensured.none { it.type == EditorTrackType.TEXT }) {
            ensured += EditorTrack(
                id = EditorTextOverlay.DEFAULT_TEXT_TRACK_ID,
                type = EditorTrackType.TEXT,
                name = "T1",
                orderIndex = 0
            )
        }

        val validVideoIds = ensured.filter { it.type == EditorTrackType.VIDEO }.map { it.id }.toSet()
        val defaultVideoId = ensured.first { it.type == EditorTrackType.VIDEO }.id
        val validAudioIds = ensured.filter { it.type == EditorTrackType.AUDIO }.map { it.id }.toSet()
        val defaultAudioId = ensured.first { it.type == EditorTrackType.AUDIO }.id
        val validTextIds = ensured.filter { it.type == EditorTrackType.TEXT }.map { it.id }.toSet()
        val defaultTextId = ensured.first { it.type == EditorTrackType.TEXT }.id

        val clampedClips = clips.map { c ->
            val maxDur = if (c.isImage) EditorClip.MAX_IMAGE_DURATION_MS else c.sourceDurationMs.coerceAtLeast(250L)
            val tStart = c.trimStartMs.coerceIn(0L, (maxDur - 250L).coerceAtLeast(0L))
            val tEnd = c.trimEndMs.coerceIn(tStart + 250L, maxDur)
            val safeTimelineStart = c.timelineStartMs.coerceAtLeast(0L)
            val safeTrack = if (c.trackId in validVideoIds) c.trackId else defaultVideoId
            val temp = c.copy(
                trackId = safeTrack,
                timelineStartMs = safeTimelineStart,
                trimStartMs = tStart,
                trimEndMs = tEnd
            )
            val maxFade = (temp.effectiveDurationMs / 2L).coerceAtLeast(0L)
            temp.copy(
                fadeInMs = temp.fadeInMs.coerceIn(0L, maxFade),
                fadeOutMs = temp.fadeOutMs.coerceIn(0L, maxFade)
            )
        }

        val clampedAudio = audioTracks.map { tr ->
            val maxDur = tr.durationMs.coerceAtLeast(250L)
            val tStart = tr.trimStartMs.coerceIn(0L, (maxDur - 250L).coerceAtLeast(0L))
            val tEnd = tr.trimEndMs.coerceIn(tStart + 250L, maxDur)
            val eff = (tEnd - tStart).coerceAtLeast(250L)
            val maxFade = (eff / 2L).coerceAtLeast(0L)
            val safeTrack = if (tr.trackId in validAudioIds) tr.trackId else defaultAudioId
            tr.copy(
                trackId = safeTrack,
                trimStartMs = tStart,
                trimEndMs = tEnd,
                startOffsetMs = tr.startOffsetMs.coerceAtLeast(0L),
                fadeInMs = tr.fadeInMs.coerceIn(0L, maxFade),
                fadeOutMs = tr.fadeOutMs.coerceIn(0L, maxFade)
            )
        }

        val minSpan = 250L
        val clampedTexts = textOverlays.map { ov ->
            val start = ov.startMs.coerceAtLeast(0L)
            val end = ov.endMs.coerceAtLeast(start + minSpan)
            val safeTrack = if (ov.trackId in validTextIds) ov.trackId else defaultTextId
            ov.copy(trackId = safeTrack, startMs = start, endMs = end)
        }

        return copy(
            tracks = ensured,
            clips = clampedClips,
            textOverlays = clampedTexts,
            audioTracks = clampedAudio
        )
    }

    companion object {
        fun defaultTracks(): List<EditorTrack> = listOf(
            EditorTrack(
                id = EditorClip.DEFAULT_VIDEO_TRACK_ID,
                type = EditorTrackType.VIDEO,
                name = "V1",
                orderIndex = 0
            ),
            EditorTrack(
                id = EditorAudioTrack.DEFAULT_AUDIO_TRACK_ID,
                type = EditorTrackType.AUDIO,
                name = "A1",
                orderIndex = 0
            ),
            EditorTrack(
                id = EditorTextOverlay.DEFAULT_TEXT_TRACK_ID,
                type = EditorTrackType.TEXT,
                name = "T1",
                orderIndex = 0
            )
        )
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
    val stripMetadata: Boolean = true,
    val exportFolderPath: String? = null
)

sealed interface EditorExportState {
    data object Idle : EditorExportState
    data class Rendering(val progress: Float, val stage: String) : EditorExportState
    data class Completed(
        val outputUri: Uri,
        val displayName: String,
        val destinationLabel: String,
        val metadataStripped: Boolean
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
    val activeAudioClipId: String? = null,
    val activeTextId: String? = null,
    val activeTool: EditorToolTab = EditorToolTab.TRIM,
    val playheadMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isPreviewMuted: Boolean = false,
    val snapEnabled: Boolean = true,
    val timelineZoomPxPerSec: Float = 56f,
    val isLoadingMedia: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val exportSettings: EditorExportSettings = EditorExportSettings(),
    val showExportSheet: Boolean = false,
    val exportState: EditorExportState = EditorExportState.Idle
) {
    val activeClip: EditorClip?
        get() = project?.clips?.firstOrNull { it.id == activeClipId } ?: project?.clips?.firstOrNull()

    val activeAudioClip: EditorAudioTrack?
        get() = project?.audioTracks?.firstOrNull { it.id == activeAudioClipId }

    val activeText: EditorTextOverlay?
        get() = project?.textOverlays?.firstOrNull { it.id == activeTextId }
}
