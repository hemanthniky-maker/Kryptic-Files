package com.example

import com.example.data.EditorExporter
import com.example.model.AspectRatioPreset
import com.example.model.EditorAudioTrack
import com.example.model.EditorClip
import com.example.model.EditorColorGrade
import com.example.model.EditorColorPresets
import com.example.model.EditorExportSettings
import com.example.model.EditorProject
import com.example.model.EditorTextOverlay
import com.example.model.ExportResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorLogicUnitTest {

    private fun clip(
        id: String = "c1",
        sourceDurationMs: Long = 10_000L,
        trimStartMs: Long = 0L,
        trimEndMs: Long = sourceDurationMs,
        speed: Float = 1f,
        width: Int = 1920,
        height: Int = 1080,
        rotationDeg: Int = 0,
        fadeInMs: Long = 0L,
        fadeOutMs: Long = 0L
    ) = EditorClip(
        id = id,
        sourceUriString = "file:///tmp/$id.mp4",
        cachePath = "/tmp/$id.mp4",
        displayName = "$id.mp4",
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
    fun `multi-clip timeline maps timeline ms to source ms accurately`() {
        val first = clip(id = "c1", sourceDurationMs = 10_000L, trimStartMs = 1_000L, trimEndMs = 5_000L, speed = 2f) // eff 2000ms
        val second = clip(id = "c2", sourceDurationMs = 8_000L, trimStartMs = 2_000L, trimEndMs = 6_000L, speed = 1f) // eff 4000ms
        val project = EditorProject(clips = listOf(first, second))

        assertEquals(6_000L, project.totalDurationMs)
        assertEquals(0L to 2_000L, project.clipRangeOnTimeline("c1"))
        assertEquals(2_000L to 6_000L, project.clipRangeOnTimeline("c2"))

        val at1000 = project.clipAtTimelineMs(1_000L)
        assertNotNull(at1000)
        assertEquals("c1", at1000!!.first.id)
        assertEquals(3_000L, at1000.second)

        val at3500 = project.clipAtTimelineMs(3_500L)
        assertNotNull(at3500)
        assertEquals("c2", at3500!!.first.id)
        assertEquals(3_500L, at3500.second)
    }

    @Test
    fun `clampTimingDependents bounds fades text and audio offsets after shrink`() {
        val shortClip = clip(
            id = "c1",
            sourceDurationMs = 5_000L,
            trimStartMs = 0L,
            trimEndMs = 2_000L,
            fadeInMs = 1_800L,
            fadeOutMs = 1_800L
        )
        val longText = EditorTextOverlay(
            id = "t1",
            text = "Title",
            startMs = 1_900L,
            endMs = 9_000L
        )
        val lateAudio = EditorAudioTrack(
            id = "a1",
            sourceUriString = "file:///tmp/a.mp3",
            cachePath = "/tmp/a.mp3",
            displayName = "a.mp3",
            durationMs = 10_000L,
            startOffsetMs = 6_500L
        )

        val clamped = EditorProject(
            clips = listOf(shortClip),
            textOverlays = listOf(longText),
            audioTracks = listOf(lateAudio)
        ).clampTimingDependents()

        val c = clamped.clips.single()
        assertEquals(1_000L, c.fadeInMs)
        assertEquals(1_000L, c.fadeOutMs)

        val t = clamped.textOverlays.single()
        assertEquals(2_000L, t.endMs)
        assertTrue(t.startMs <= 1_750L)

        val a = clamped.audioTracks.single()
        assertEquals(1_800L, a.startOffsetMs)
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
}
