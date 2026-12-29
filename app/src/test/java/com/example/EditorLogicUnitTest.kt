package com.example

import com.example.data.EditorExporter
import com.example.data.SrtParser
import com.example.model.AspectRatioPreset
import com.example.model.EditorAudioTrack
import com.example.model.EditorClip
import com.example.model.EditorColorGrade
import com.example.model.EditorColorPresets
import com.example.model.EditorExportSettings
import com.example.model.EditorProject
import com.example.model.EditorTextOverlay
import com.example.model.EditorToolTab
import com.example.model.EditorTrack
import com.example.model.EditorTrackType
import com.example.model.ExportResolution
import com.example.model.HslBandShift
import com.example.ui.EditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorLogicUnitTest {

    private fun clip(
        id: String = "c1",
        trackId: String = EditorClip.DEFAULT_VIDEO_TRACK_ID,
        timelineStartMs: Long = 0L,
        sourceDurationMs: Long = 10_000L,
        trimStartMs: Long = 0L,
        trimEndMs: Long = sourceDurationMs,
        speed: Float = 1f,
        isImage: Boolean = false,
        width: Int = 1920,
        height: Int = 1080,
        rotationDeg: Int = 0,
        fadeInMs: Long = 0L,
        fadeOutMs: Long = 0L
    ) = EditorClip(
        id = id,
        trackId = trackId,
        timelineStartMs = timelineStartMs,
        sourceUriString = "file:///tmp/$id.mp4",
        cachePath = "/tmp/$id.mp4",
        displayName = "$id.mp4",
        isImage = isImage,
        sourceDurationMs = sourceDurationMs,
        trimStartMs = trimStartMs,
        trimEndMs = trimEndMs,
        width = width,
        height = height,
        speed = speed,
        rotationDeg = rotationDeg,
        fadeInMs = fadeInMs,
        fadeOutMs = fadeOutMs
    )

    @Test
    fun `clip duration accounts for trim and speed`() {
        val c = clip(
            sourceDurationMs = 12_000L,
            trimStartMs = 2_000L,
            trimEndMs = 8_000L,
            speed = 2f
        )
        assertEquals(6_000L, c.trimmedSourceMs)
        assertEquals(3_000L, c.effectiveDurationMs)

        val slow = clip(
            sourceDurationMs = 4_000L,
            trimStartMs = 1_000L,
            trimEndMs = 3_000L,
            speed = 0.5f
        )
        assertEquals(4_000L, slow.effectiveDurationMs)
    }

    @Test
    fun `multi-clip timeline with free gaps maps timeline ms and gaps accurately`() {
        val first = clip(
            id = "c1",
            timelineStartMs = 0L,
            sourceDurationMs = 10_000L,
            trimStartMs = 1_000L,
            trimEndMs = 5_000L,
            speed = 2f // effective = 2_000ms -> ends at 2_000ms
        )
        val second = clip(
            id = "c2",
            timelineStartMs = 4_000L, // leaves explicit 2_000ms empty gap [2000..4000)
            sourceDurationMs = 8_000L,
            trimStartMs = 2_000L,
            trimEndMs = 6_000L,
            speed = 1f // effective = 4_000ms -> ends at 8_000ms
        )
        val project = EditorProject(clips = listOf(first, second)).ensureTracksAndClamp()

        assertEquals(8_000L, project.totalDurationMs)
        assertEquals(0L to 2_000L, project.clipRangeOnTimeline("c1"))
        assertEquals(4_000L to 8_000L, project.clipRangeOnTimeline("c2"))

        val at1000 = project.clipAtTimelineMs(1_000L)
        assertNotNull(at1000)
        assertEquals("c1", at1000!!.first.id)
        assertEquals(3_000L, at1000.second)

        // Inside the empty gap there must be no active clip
        assertNull(project.clipAtTimelineMs(2_500L))
        assertTrue(project.activeVisualClipsAt(2_500L).isEmpty())

        val at5500 = project.clipAtTimelineMs(5_500L)
        assertNotNull(at5500)
        assertEquals("c2", at5500!!.first.id)
        assertEquals(3_500L, at5500.second)
    }

    @Test
    fun `overlapping multi-track clips respect track order and visibility`() {
        val v1 = EditorTrack(id = "v1", type = EditorTrackType.VIDEO, name = "V1", orderIndex = 0, visible = true)
        val v2 = EditorTrack(id = "v2", type = EditorTrackType.VIDEO, name = "V2", orderIndex = 1, visible = true)
        val baseClip = clip(id = "base", trackId = "v1", timelineStartMs = 0L, sourceDurationMs = 6_000L)
        val overlayClip = clip(id = "overlay", trackId = "v2", timelineStartMs = 1_500L, sourceDurationMs = 3_000L)

        val project = EditorProject(
            tracks = listOf(v1, v2) + EditorProject.defaultTracks().filter { it.type != EditorTrackType.VIDEO },
            clips = listOf(baseClip, overlayClip)
        ).ensureTracksAndClamp()

        val layers = project.activeVisualClipsAt(2_000L)
        assertEquals(listOf("base", "overlay"), layers.map { it.id })
        assertEquals("overlay", project.clipAtTimelineMs(2_000L)!!.first.id)

        // Hiding V2 reveals V1 beneath it
        val hiddenV2Project = project.copy(
            tracks = project.tracks.map { if (it.id == "v2") it.copy(visible = false) else it }
        )
        assertFalse(hiddenV2Project.isTrackVisible("v2"))
        assertEquals(listOf("base"), hiddenV2Project.activeVisualClipsAt(2_000L).map { it.id })
        assertEquals("base", hiddenV2Project.clipAtTimelineMs(2_000L)!!.first.id)
    }

    @Test
    fun `ensureTracksAndClamp bounds fades image durations and audio trim bounds`() {
        val shortClip = clip(
            id = "c1",
            sourceDurationMs = 5_000L,
            trimStartMs = 0L,
            trimEndMs = 2_000L,
            fadeInMs = 1_800L,
            fadeOutMs = 1_800L
        )
        val photoClip = clip(
            id = "img1",
            isImage = true,
            sourceDurationMs = 3_500L,
            trimStartMs = 0L,
            trimEndMs = 3_500L
        )
        val longText = EditorTextOverlay(
            id = "t1",
            text = "Title",
            startMs = 1_900L,
            endMs = 9_000L
        )
        val trimmedAudio = EditorAudioTrack(
            id = "a1",
            sourceUriString = "file:///tmp/a.mp3",
            cachePath = "/tmp/a.mp3",
            displayName = "a.mp3",
            durationMs = 10_000L,
            trimStartMs = 2_000L,
            trimEndMs = 14_000L, // exceeds source duration -> clamped to 10_000L
            startOffsetMs = 1_000L,
            fadeInMs = 9_000L // clamped to half trimmed duration (4_000L)
        )

        val clamped = EditorProject(
            clips = listOf(shortClip, photoClip),
            textOverlays = listOf(longText),
            audioTracks = listOf(trimmedAudio)
        ).ensureTracksAndClamp()

        val c = clamped.clips.first { it.id == "c1" }
        assertEquals(1_000L, c.fadeInMs)
        assertEquals(1_000L, c.fadeOutMs)

        val img = clamped.clips.first { it.id == "img1" }
        assertTrue(img.isImage)
        assertEquals(3_500L, img.effectiveDurationMs)

        val a = clamped.audioTracks.single()
        assertEquals(10_000L, a.trimEndMs)
        assertEquals(8_000L, a.trimmedDurationMs)
        assertEquals(4_000L, a.fadeInMs)
    }

    @Test
    fun `resolveNonOverlappingStart preserves gaps and skips occupied intervals`() {
        val occupied = listOf(0L to 2_000L, 5_000L to 7_000L)

        // Fits cleanly inside the empty [2000..5000) gap at requested 2_500ms
        val insideGap = EditorViewModel.resolveNonOverlappingStart(
            intervals = occupied,
            requestedStartMs = 2_500L,
            itemDurationMs = 1_500L
        )
        assertEquals(2_500L, insideGap)

        // Overlapping 2_000ms item requested at 1_500ms pushes past [0..2000) to 2_000ms
        val pushedRight = EditorViewModel.resolveNonOverlappingStart(
            intervals = occupied,
            requestedStartMs = 1_500L,
            itemDurationMs = 2_000L
        )
        assertEquals(2_000L, pushedRight)

        // Item of 3_500ms doesn't fit [2000..5000), so it jumps after [5000..7000) to 7_000ms
        val pushedAfterSecond = EditorViewModel.resolveNonOverlappingStart(
            intervals = occupied,
            requestedStartMs = 1_800L,
            itemDurationMs = 3_500L
        )
        assertEquals(7_000L, pushedAfterSecond)
    }

    @Test
    fun `snapTargets collects clip audio text and playhead edges`() {
        val project = EditorProject(
            clips = listOf(clip(id = "c1", timelineStartMs = 1_000L, sourceDurationMs = 2_000L)),
            audioTracks = listOf(
                EditorAudioTrack(
                    id = "a1",
                    sourceUriString = "file:///tmp/a.mp3",
                    cachePath = "/tmp/a.mp3",
                    displayName = "a.mp3",
                    durationMs = 4_000L,
                    startOffsetMs = 500L,
                    trimStartMs = 0L,
                    trimEndMs = 4_000L
                )
            ),
            textOverlays = listOf(EditorTextOverlay(id = "t1", text = "Hi", startMs = 2_500L, endMs = 6_000L))
        ).ensureTracksAndClamp()

        val targets = project.snapTargets(excludeId = "c1", playheadMs = 1_250L)
        assertTrue(0L in targets)
        assertTrue(500L in targets)
        assertTrue(1_250L in targets)
        assertTrue(2_500L in targets)
        assertTrue(4_500L in targets)
        assertTrue(6_000L in targets)
        assertFalse(1_000L in targets) // excluded c1 start
    }

    @Test
    fun `export dimensions stay even and respect rotation and aspect ratio`() {
        val landscape = clip(width = 1920, height = 1080, rotationDeg = 0)
        val rotated = clip(width = 1920, height = 1080, rotationDeg = 90)

        val (origW, origH) = EditorExporter.estimateOutputDimensions(
            EditorProject(aspectRatio = AspectRatioPreset.ORIGINAL, clips = listOf(landscape)),
            EditorExportSettings(resolution = ExportResolution.SOURCE)
        )
        assertEquals(1920, origW)
        assertEquals(1080, origH)

        val (rotW, rotH) = EditorExporter.estimateOutputDimensions(
            EditorProject(aspectRatio = AspectRatioPreset.ORIGINAL, clips = listOf(rotated)),
            EditorExportSettings(resolution = ExportResolution.FHD_1080)
        )
        assertEquals(1080, rotW)
        assertEquals(1920, rotH)

        val (sq720W, sq720H) = EditorExporter.estimateOutputDimensions(
            EditorProject(aspectRatio = AspectRatioPreset.R_1_1, clips = listOf(landscape)),
            EditorExportSettings(resolution = ExportResolution.HD_720)
        )
        assertEquals(720, sq720W)
        assertEquals(720, sq720H)

        val (p45W, p45H) = EditorExporter.estimateOutputDimensions(
            EditorProject(aspectRatio = AspectRatioPreset.R_4_5, clips = listOf(landscape)),
            EditorExportSettings(resolution = ExportResolution.HD_720)
        )
        assertEquals(0, p45W % 2)
        assertEquals(0, p45H % 2)
        assertEquals(720, p45W)
        assertEquals(900, p45H)
    }

    @Test
    fun `color grade neutral state detects presets accurately`() {
        assertTrue(EditorColorGrade().isNeutral)
        assertTrue(EditorColorPresets.all.first().isNeutral)
        EditorColorPresets.all.drop(1).forEach { preset ->
            assertFalse("${preset.presetName} should not be neutral", preset.isNeutral)
        }
    }

    @Test
    fun `estimateOutputDimensions uses chronological earliest clip even if reordered in list`() {
        val laterClip = clip(
            id = "later",
            timelineStartMs = 4_000L,
            width = 1920,
            height = 1080
        )
        val earliestPortraitClip = clip(
            id = "earliest",
            timelineStartMs = 500L,
            width = 1080,
            height = 1920
        )
        val (outW, outH) = EditorExporter.estimateOutputDimensions(
            EditorProject(
                aspectRatio = AspectRatioPreset.ORIGINAL,
                clips = listOf(laterClip, earliestPortraitClip)
            ),
            EditorExportSettings(resolution = ExportResolution.FHD_1080)
        )
        assertEquals(1080, outW)
        assertEquals(1920, outH)
    }

    @Test
    fun `timelineDisplayTracks stacks SUB and text on top V2 above V1 and audio downward`() {
        val tracks = listOf(
            EditorTrack(id = "v1", type = EditorTrackType.VIDEO, name = "V1", orderIndex = 0),
            EditorTrack(id = "v2", type = EditorTrackType.VIDEO, name = "V2", orderIndex = 1),
            EditorTrack(id = "a1", type = EditorTrackType.AUDIO, name = "A1", orderIndex = 0),
            EditorTrack(id = "a2", type = EditorTrackType.AUDIO, name = "A2", orderIndex = 1),
            EditorTrack(id = "t1", type = EditorTrackType.TEXT, name = "T1", orderIndex = 0),
            EditorTrack(id = EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID, type = EditorTrackType.TEXT, name = "SUB", orderIndex = 100)
        )
        val ordered = EditorProject(tracks = tracks).timelineDisplayTracks().map { it.name }
        assertEquals(listOf("SUB", "T1", "V2", "V1", "A1", "A2"), ordered)
        assertEquals("Edit", EditorToolTab.EDIT.label)
        assertEquals(
            listOf(
                EditorToolTab.EDIT,
                EditorToolTab.TRANSFORM,
                EditorToolTab.STYLE,
                EditorToolTab.TEXT,
                EditorToolTab.AUDIO
            ),
            EditorToolTab.entries
        )
        assertNotNull(AspectRatioPreset.R_4_3.ratio)
    }

    @Test
    fun `srt parser parses srt and vtt cues cleans html and resolves overlaps`() {
        val rawSrt = """
            1
            00:00:01,000 --> 00:00:03,500
            <b>Hello</b> world

            2
            00:00:03,000 --> 00:00:05,250
            Second line
        """.trimIndent()

        val cues = SrtParser.parse(rawSrt)
        assertEquals(2, cues.size)
        assertEquals(1_000L, cues[0].startMs)
        assertEquals(3_500L, cues[0].endMs)
        assertEquals("Hello world", cues[0].text)
        // Cue 2 overlapped Cue 1 at 3000 < 3500 -> clamped safely to start at 3500
        assertEquals(3_500L, cues[1].startMs)
        assertEquals(5_250L, cues[1].endMs)

        val rawVtt = """
            WEBVTT

            00:02.500 --> 00:04.000
            Quick VTT caption
        """.trimIndent()
        val vttCues = SrtParser.parse(rawVtt)
        assertEquals(1, vttCues.size)
        assertEquals(2_500L, vttCues[0].startMs)
        assertEquals(4_000L, vttCues[0].endMs)
        val overlays = SrtParser.toOverlays(vttCues, EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID)
        assertTrue(overlays.single().isSubtitle)
        assertEquals(EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID, overlays.single().trackId)
    }

    @Test
    fun `linked audio duration scales with speed and respects reversed path`() {
        val audio = EditorAudioTrack(
            sourceUriString = "file:///tmp/a.mp4",
            cachePath = "/tmp/orig.mp4",
            displayName = "orig.mp4",
            durationMs = 10_000L,
            trimStartMs = 2_000L,
            trimEndMs = 6_000L,
            speed = 2f,
            isReversed = true,
            reversedCachePath = "/tmp/rev.mp4"
        )
        assertEquals(4_000L, audio.trimmedSourceMs)
        assertEquals(2_000L, audio.trimmedDurationMs)
        assertEquals("/tmp/rev.mp4", audio.effectivePlaybackPath)
    }

    @Test
    fun `spatial transform clamps bounds cleanly and detects default transform`() {
        val clean = clip(id = "clean")
        assertTrue(clean.isTransformDefault)

        val wild = clean.copy(
            offsetXFraction = 2.5f,
            offsetYFraction = -3.0f,
            scale = 8.0f,
            freeRotationDeg = 275f,
            opacity = 0.01f
        )
        assertFalse(wild.isTransformDefault)

        val clamped = EditorProject(clips = listOf(wild)).ensureTracksAndClamp().clips.single()
        assertEquals(1f, clamped.offsetXFraction, 0.0001f)
        assertEquals(-1f, clamped.offsetYFraction, 0.0001f)
        assertEquals(4.0f, clamped.scale, 0.0001f)
        assertEquals(180f, clamped.freeRotationDeg, 0.0001f)
        assertEquals(0.15f, clamped.opacity, 0.0001f)

        val tiny = clean.copy(scale = 0.02f, freeRotationDeg = -250f)
        val clampedTiny = EditorProject(clips = listOf(tiny)).ensureTracksAndClamp().clips.single()
        assertEquals(0.20f, clampedTiny.scale, 0.0001f)
        assertEquals(-180f, clampedTiny.freeRotationDeg, 0.0001f)
    }

    @Test
    fun `text free transform clamps normalizedX Y scale rotation and tracks default`() {
        val cleanText = EditorTextOverlay(id = "t_clean", text = "Hello")
        assertTrue(cleanText.isTransformDefault)

        val wildText = cleanText.copy(
            normalizedX = 2.0f,
            normalizedY = -0.5f,
            scale = 9.0f,
            rotationDeg = 270f
        )
        assertFalse(wildText.isTransformDefault)

        val clamped = EditorProject(
            clips = listOf(clip()),
            textOverlays = listOf(wildText)
        ).ensureTracksAndClamp().textOverlays.single()
        assertEquals(0.92f, clamped.normalizedX, 0.0001f)
        assertEquals(0.08f, clamped.normalizedY, 0.0001f)
        assertEquals(3.0f, clamped.scale, 0.0001f)
        assertEquals(180f, clamped.rotationDeg, 0.0001f)

        val smallText = cleanText.copy(normalizedX = -1f, normalizedY = 3f, scale = 0.05f, rotationDeg = -290f)
        val clampedSmall = EditorProject(
            clips = listOf(clip()),
            textOverlays = listOf(smallText)
        ).ensureTracksAndClamp().textOverlays.single()
        assertEquals(0.08f, clampedSmall.normalizedX, 0.0001f)
        assertEquals(0.92f, clampedSmall.normalizedY, 0.0001f)
        assertEquals(0.4f, clampedSmall.scale, 0.0001f)
        assertEquals(-180f, clampedSmall.rotationDeg, 0.0001f)
    }

    @Test
    fun `extended color grade detects tint highlights shadows and hsl band shifts`() {
        val neutral = EditorColorGrade()
        assertTrue(neutral.isNeutral)
        assertEquals(HslBandShift.BAND_COUNT, neutral.normalizedBands().size)

        assertFalse(neutral.copy(tint = 0.2f).isNeutral)
        assertFalse(neutral.copy(highlights = -0.35f).isNeutral)
        assertFalse(neutral.copy(shadows = 0.4f).isNeutral)

        val bands = neutral.normalizedBands().toMutableList()
        bands[2] = HslBandShift(hue = 0.3f, saturation = -0.2f, luminance = 0.1f)
        val withHsl = neutral.copy(hslBands = bands)
        assertFalse(withHsl.isNeutral)
    }
}
