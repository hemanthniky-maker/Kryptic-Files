package com.example.model

import android.net.Uri
import java.util.UUID
import kotlin.math.abs

enum class AspectRatioPreset(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    R_9_16("9:16", 9f / 16f),
    R_16_9("16:9", 16f / 9f),
    R_1_1("1:1", 1f),
    R_4_5("4:5", 4f / 5f),
    R_4_3("4:3", 4f / 3f)
}

enum class EditorToolTab(val label: String) {
    EDIT("Edit"),
    TRANSFORM("Transform"),
    STYLE("Style"),
    TEXT("Text"),
    AUDIO("Audio")
}

enum class EditorTrackType(val shortPrefix: String, val label: String) {
    VIDEO("V", "Video"),
    AUDIO("A", "Audio"),
    TEXT("T", "Text")
}

fun timelineItemKey(type: EditorTrackType, id: String): String = when (type) {
    EditorTrackType.VIDEO -> "video:$id"
    EditorTrackType.AUDIO -> "audio:$id"
    EditorTrackType.TEXT -> "text:$id"
}

data class NewProjectConfig(
    val title: String = "",
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.ORIGINAL,
    val resolution: ExportResolution = ExportResolution.SOURCE
)

data class EditorTrack(
    val id: String = UUID.randomUUID().toString(),
    val type: EditorTrackType,
    val name: String,
    val orderIndex: Int = 0,
    val visible: Boolean = true,
    val muted: Boolean = false,
    val locked: Boolean = false
)

data class HslBandShift(
    val hue: Float = 0f,        // -1f .. 1f
    val saturation: Float = 0f, // -1f .. 1f
    val luminance: Float = 0f   // -1f .. 1f
) {
    val isNeutral: Boolean
        get() = hue == 0f && saturation == 0f && luminance == 0f

    companion object {
        const val BAND_COUNT = 8
        fun defaultBands(): List<HslBandShift> = List(BAND_COUNT) { HslBandShift() }
        val swatchHexes: List<Long> = listOf(
            0xFFFF2424L, // Red
            0xFFFF8200L, // Orange
            0xFFFFEA00L, // Yellow
            0xFF00FA32L, // Green
            0xFF00F6FFL, // Cyan
            0xFF1432FFL, // Blue
            0xFF7B00FFL, // Purple
            0xFFFF00E6L  // Magenta
        )
        val bandNames: List<String> = listOf(
            "Red", "Orange", "Yellow", "Green", "Cyan", "Blue", "Purple", "Magenta"
        )
    }
}

data class EditorColorGrade(
    val brightness: Float = 0f,    // -0.5f .. 0.5f
    val contrast: Float = 1f,      // 0.5f .. 1.8f
    val saturation: Float = 1f,    // 0f .. 2f
    val warmth: Float = 0f,        // -1f .. 1f (cool .. warm)
    val tint: Float = 0f,          // -1f .. 1f (green .. magenta)
    val highlights: Float = 0f,    // -1f .. 1f
    val shadows: Float = 0f,       // -1f .. 1f
    val sharpen: Float = 0f,       // 0f .. 1f
    val vignette: Float = 0f,      // 0f .. 1f
    val hslBands: List<HslBandShift> = HslBandShift.defaultBands(),
    val presetName: String = "Original"
) {
    val isNeutral: Boolean
        get() = brightness == 0f &&
            contrast == 1f &&
            saturation == 1f &&
            warmth == 0f &&
            tint == 0f &&
            highlights == 0f &&
            shadows == 0f &&
            sharpen == 0f &&
            vignette == 0f &&
            hslBands.all { it.isNeutral }

    fun normalizedBands(): List<HslBandShift> =
        if (hslBands.size == HslBandShift.BAND_COUNT) hslBands
        else List(HslBandShift.BAND_COUNT) { idx -> hslBands.getOrNull(idx) ?: HslBandShift() }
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

enum class EditorTransitionType(val label: String) {
    NONE("None"),
    CROSSFADE("Crossfade"),
    DIP_BLACK("Dip Black"),
    DIP_WHITE("Dip White"),
    SLIDE_LEFT("Slide L"),
    SLIDE_RIGHT("Slide R"),
    WIPE_LEFT("Wipe L"),
    ZOOM("Zoom")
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
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = 0f,
    val scale: Float = 1f,
    val freeRotationDeg: Float = 0f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val colorGrade: EditorColorGrade = EditorColorGrade(),
    val linkGroupId: String? = null,
    val hasDetachedAudio: Boolean = false,
    val isReversed: Boolean = false,
    val reversedCachePath: String? = null,
    val transitionInType: EditorTransitionType = EditorTransitionType.NONE,
    val transitionInDurationMs: Long = 500L
) {
    val isTransformDefault: Boolean
        get() = offsetXFraction == 0f &&
            offsetYFraction == 0f &&
            scale == 1f &&
            freeRotationDeg == 0f &&
            rotationDeg == 0 &&
            !flipH &&
            !flipV &&
            abs(opacity - 1f) < 0.005f

    val isSpeedModified: Boolean get() = !isImage && abs(speed - 1f) > 0.01f
    val isColorModified: Boolean get() = !colorGrade.isNeutral
    val isAudioModified: Boolean get() = muted || abs(volume - 1f) > 0.01f
    val isFadesModified: Boolean get() = fadeInMs > 0L || fadeOutMs > 0L
    val isTrimModified: Boolean get() = if (isImage) false else (trimStartMs > 0L || trimEndMs < sourceDurationMs)
    val isDurationModified: Boolean get() = isImage && effectiveDurationMs != 4_000L
    val effectivePlaybackPath: String
        get() = if (isReversed && !reversedCachePath.isNullOrBlank()) reversedCachePath else cachePath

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
    val normalizedX: Float = 0.5f, // 0.08 (left) .. 0.92 (right)
    val normalizedY: Float = 0.78f, // 0.08 (top) .. 0.92 (bottom)
    val scale: Float = 1f,          // 0.4 .. 3.0
    val rotationDeg: Float = 0f,    // -180 .. 180
    val fontSizeSp: Float = 22f,
    val fontKey: String = "nunito_sans",
    val colorHex: Long = 0xFFFFFFFFL,
    val hasBackgroundPill: Boolean = true,
    val pillColorHex: Long = 0xFF08080AL,
    val pillOpacity: Float = 0.75f,
    val pillCornerRadiusFactor: Float = 0.36f,
    val pillPaddingHFactor: Float = 0.55f,
    val pillPaddingVFactor: Float = 0.28f,
    val isSubtitle: Boolean = false
) {
    val durationMs: Long
        get() = (endMs - startMs).coerceAtLeast(250L)

    val isTransformDefault: Boolean
        get() = abs(normalizedX - 0.5f) < 0.002f &&
            abs(normalizedY - 0.78f) < 0.002f &&
            abs(scale - 1f) < 0.005f &&
            abs(rotationDeg) < 0.1f &&
            abs(fontSizeSp - 22f) < 0.2f

    val isStyleModified: Boolean
        get() = fontKey != "nunito_sans" ||
            colorHex != 0xFFFFFFFFL ||
            !hasBackgroundPill ||
            pillColorHex != 0xFF08080AL ||
            abs(pillOpacity - 0.75f) > 0.01f ||
            abs(pillCornerRadiusFactor - 0.36f) > 0.01f ||
            abs(pillPaddingHFactor - 0.55f) > 0.01f ||
            abs(pillPaddingVFactor - 0.28f) > 0.01f

    companion object {
        const val DEFAULT_TEXT_TRACK_ID = "track_t1"
        const val DEFAULT_SUBTITLE_TRACK_ID = "track_s1"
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
    val fadeOutMs: Long = 0L,
    val linkGroupId: String? = null,
    val speed: Float = 1f,
    val isReversed: Boolean = false,
    val reversedCachePath: String? = null
) {
    val effectivePlaybackPath: String
        get() = if (isReversed && !reversedCachePath.isNullOrBlank()) reversedCachePath else cachePath

    val trimmedSourceMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(250L)

    val trimmedDurationMs: Long
        get() = (trimmedSourceMs / speed.coerceIn(0.25f, 4f)).toLong().coerceAtLeast(250L)

    val timelineEndMs: Long
        get() = startOffsetMs + trimmedDurationMs

    val isSpeedModified: Boolean get() = abs(speed - 1f) > 0.01f
    val isVolumeModified: Boolean get() = muted || abs(volume - 0.85f) > 0.01f
    val isFadesModified: Boolean get() = fadeInMs > 0L || fadeOutMs > 0L
    val isTrimModified: Boolean get() = trimStartMs > 0L || trimEndMs < durationMs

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

    /**
     * Visual top-to-bottom timeline stacking order:
     * Subtitles / Text tracks (highest order at very top) ->
     * Video tracks (higher overlay tracks stacked above V1) ->
     * Audio tracks (stacked downward below V1).
     */
    fun timelineDisplayTracks(): List<EditorTrack> =
        textTracks.sortedByDescending { it.orderIndex } +
            videoTracks.sortedByDescending { it.orderIndex } +
            audioTimelineTracks.sortedBy { it.orderIndex }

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
     * Collects snap anchor timestamps across all clips, audio clips, and text overlays
     * excluding [excludeId], [excludeIds], and any items sharing [excludeLinkGroupId]
     * so clips never fight to snap against themselves or their own linked A/V peer.
     */
    fun snapTargets(
        excludeId: String? = null,
        playheadMs: Long? = null,
        excludeIds: Set<String> = emptySet(),
        excludeLinkGroupId: String? = null
    ): List<Long> {
        val targets = mutableSetOf(0L)
        if (playheadMs != null) targets += playheadMs.coerceAtLeast(0L)
        clips.forEach { c ->
            val skip = c.id == excludeId ||
                c.id in excludeIds ||
                (excludeLinkGroupId != null && c.linkGroupId == excludeLinkGroupId)
            if (!skip) {
                targets += c.timelineStartMs
                targets += c.timelineEndMs
            }
        }
        audioTracks.forEach { a ->
            val skip = a.id == excludeId ||
                a.id in excludeIds ||
                (excludeLinkGroupId != null && a.linkGroupId == excludeLinkGroupId)
            if (!skip) {
                targets += a.startOffsetMs
                targets += a.timelineEndMs
            }
        }
        textOverlays.forEach { t ->
            val skip = t.id == excludeId || t.id in excludeIds
            if (!skip) {
                targets += t.startMs
                targets += t.endMs
            }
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
        val needsDefaultTextTrack = textOverlays.any {
            !it.isSubtitle && it.trackId == EditorTextOverlay.DEFAULT_TEXT_TRACK_ID
        } && ensured.none { it.id == EditorTextOverlay.DEFAULT_TEXT_TRACK_ID }
        if (needsDefaultTextTrack || (textOverlays.isNotEmpty() && ensured.none { it.type == EditorTrackType.TEXT })) {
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
        val defaultTextId = ensured.firstOrNull { it.type == EditorTrackType.TEXT }?.id
            ?: EditorTextOverlay.DEFAULT_TEXT_TRACK_ID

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
            val safeGrade = temp.colorGrade.let { g ->
                g.copy(
                    brightness = g.brightness.coerceIn(-0.5f, 0.5f),
                    contrast = g.contrast.coerceIn(0.5f, 1.8f),
                    saturation = g.saturation.coerceIn(0f, 2f),
                    warmth = g.warmth.coerceIn(-1f, 1f),
                    tint = g.tint.coerceIn(-1f, 1f),
                    highlights = g.highlights.coerceIn(-1f, 1f),
                    shadows = g.shadows.coerceIn(-1f, 1f),
                    sharpen = g.sharpen.coerceIn(0f, 1f),
                    vignette = g.vignette.coerceIn(0f, 1f),
                    hslBands = g.normalizedBands().map { b ->
                        b.copy(
                            hue = b.hue.coerceIn(-1f, 1f),
                            saturation = b.saturation.coerceIn(-1f, 1f),
                            luminance = b.luminance.coerceIn(-1f, 1f)
                        )
                    }
                )
            }
            val maxFade = (temp.effectiveDurationMs / 2L).coerceAtLeast(0L)
            temp.copy(
                opacity = temp.opacity.coerceIn(0.15f, 1f),
                offsetXFraction = temp.offsetXFraction.coerceIn(-1f, 1f),
                offsetYFraction = temp.offsetYFraction.coerceIn(-1f, 1f),
                scale = temp.scale.coerceIn(0.20f, 4.0f),
                freeRotationDeg = temp.freeRotationDeg.coerceIn(-180f, 180f),
                fadeInMs = temp.fadeInMs.coerceIn(0L, maxFade),
                fadeOutMs = temp.fadeOutMs.coerceIn(0L, maxFade),
                transitionInDurationMs = temp.transitionInDurationMs.coerceIn(200L, maxFade.coerceAtLeast(200L).coerceAtMost(1500L)),
                colorGrade = safeGrade
            )
        }

        val clampedAudio = audioTracks.map { tr ->
            val maxDur = tr.durationMs.coerceAtLeast(250L)
            val tStart = tr.trimStartMs.coerceIn(0L, (maxDur - 250L).coerceAtLeast(0L))
            val tEnd = tr.trimEndMs.coerceIn(tStart + 250L, maxDur)
            val safeSpeed = tr.speed.coerceIn(0.25f, 4f)
            val eff = ((tEnd - tStart).coerceAtLeast(250L) / safeSpeed).toLong().coerceAtLeast(250L)
            val maxFade = (eff / 2L).coerceAtLeast(0L)
            val safeTrack = if (tr.trackId in validAudioIds) tr.trackId else defaultAudioId
            tr.copy(
                trackId = safeTrack,
                trimStartMs = tStart,
                trimEndMs = tEnd,
                speed = safeSpeed,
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
            ov.copy(
                trackId = safeTrack,
                startMs = start,
                endMs = end,
                normalizedX = ov.normalizedX.coerceIn(0.08f, 0.92f),
                normalizedY = ov.normalizedY.coerceIn(0.08f, 0.92f),
                scale = ov.scale.coerceIn(0.4f, 3.0f),
                rotationDeg = ov.rotationDeg.coerceIn(-180f, 180f),
                fontSizeSp = ov.fontSizeSp.coerceIn(10f, 64f),
                pillOpacity = ov.pillOpacity.coerceIn(0f, 1f),
                pillCornerRadiusFactor = ov.pillCornerRadiusFactor.coerceIn(0f, 1.0f),
                pillPaddingHFactor = ov.pillPaddingHFactor.coerceIn(0.1f, 1.6f),
                pillPaddingVFactor = ov.pillPaddingVFactor.coerceIn(0.05f, 1.0f)
            )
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

enum class EditorSheetType(val label: String) {
    SPEED("Speed"),
    COLOR("Color"),
    TRANSFORM("Transform"),
    AUDIO("Audio"),
    FADES("Fades"),
    TRIM("Trim"),
    DURATION("Duration"),
    TEXT_STYLE("Style"),
    TEXT_TRANSFORM("Transform"),
    TEXT_TIMING("Timing")
}

data class EditorUiState(
    val project: EditorProject? = null,
    val savedDrafts: List<EditorDraftSummary> = emptyList(),
    val pendingNewProjectConfig: NewProjectConfig? = null,
    val activeClipId: String? = null,
    val activeAudioClipId: String? = null,
    val activeTextId: String? = null,
    val selectedTimelineKeys: Set<String> = emptySet(),
    val activeTool: EditorToolTab? = null,
    val activeSheet: EditorSheetType? = null,
    val isToolSheetExpanded: Boolean = false,
    val playheadMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isPreviewMuted: Boolean = false,
    val snapEnabled: Boolean = true,
    val timelineZoomPxPerSec: Float = 56f,
    val isLoadingMedia: Boolean = false,
    val reversingClipIds: Set<String> = emptySet(),
    val hasUnsavedChanges: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val exportSettings: EditorExportSettings = EditorExportSettings(),
    val showExportSheet: Boolean = false,
    val exportState: EditorExportState = EditorExportState.Idle
) {
    val activeClip: EditorClip?
        get() = if (activeClipId != null) project?.clips?.firstOrNull { it.id == activeClipId } else null

    val activeAudioClip: EditorAudioTrack?
        get() = if (activeAudioClipId != null) project?.audioTracks?.firstOrNull { it.id == activeAudioClipId } else null

    val activeText: EditorTextOverlay?
        get() = if (activeTextId != null) project?.textOverlays?.firstOrNull { it.id == activeTextId } else null

    val isMultiSelected: Boolean
        get() = selectedTimelineKeys.size >= 2

    val hasAnySelection: Boolean
        get() = activeClip != null || activeAudioClip != null || activeText != null || selectedTimelineKeys.isNotEmpty()

    fun isItemSelected(type: EditorTrackType, id: String): Boolean =
        timelineItemKey(type, id) in selectedTimelineKeys || when (type) {
            EditorTrackType.VIDEO -> id == activeClipId
            EditorTrackType.AUDIO -> id == activeAudioClipId
            EditorTrackType.TEXT -> id == activeTextId
        }

    fun isToolEligible(tool: EditorToolTab): Boolean = when (tool) {
        EditorToolTab.EDIT -> hasAnySelection
        EditorToolTab.TRANSFORM -> activeClip != null || activeText != null
        EditorToolTab.STYLE -> activeClip != null || activeText != null
        EditorToolTab.TEXT -> true
        EditorToolTab.AUDIO -> true
    }

    fun isSheetEligible(sheet: EditorSheetType): Boolean = when (sheet) {
        EditorSheetType.SPEED -> (activeClip != null && !activeClip!!.isImage) || activeAudioClip != null
        EditorSheetType.DURATION -> activeClip != null && activeClip!!.isImage
        EditorSheetType.COLOR -> activeClip != null
        EditorSheetType.TRANSFORM -> activeClip != null
        EditorSheetType.AUDIO -> activeClip != null || activeAudioClip != null
        EditorSheetType.FADES -> activeClip != null || activeAudioClip != null
        EditorSheetType.TRIM -> (activeClip != null && !activeClip!!.isImage) || activeAudioClip != null
        EditorSheetType.TEXT_STYLE,
        EditorSheetType.TEXT_TRANSFORM,
        EditorSheetType.TEXT_TIMING -> activeText != null
    }
}
