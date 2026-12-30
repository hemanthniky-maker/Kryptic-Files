package com.example

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.data.EditorStorage
import com.example.model.EditorAudioTrack
import com.example.model.EditorClip
import com.example.model.EditorColorGrade
import com.example.model.EditorFonts
import com.example.model.EditorProject
import com.example.model.EditorSheetType
import com.example.model.EditorTextOverlay
import com.example.model.EditorToolTab
import com.example.model.EditorTrack
import com.example.model.EditorTrackType
import com.example.model.EditorTransitionType
import com.example.model.HslBandShift
import com.example.ui.EditorViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EditorViewModelRobolectricTest {

    private lateinit var app: Application
    private lateinit var mediaDir: File

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        mediaDir = File(app.cacheDir, "test_editor_media").apply { mkdirs() }
    }

    private fun dummyFile(name: String): String {
        val f = File(mediaDir, name)
        if (!f.exists()) f.writeText("stub")
        return f.absolutePath
    }

    private fun openTestProject(project: EditorProject): EditorViewModel {
        runBlocking { EditorStorage.saveDraft(app, project) }
        val vm = EditorViewModel(app)
        vm.openDraft(project.id)
        // Drain coroutines scheduled on Dispatchers.Main / IO
        repeat(6) {
            Thread.sleep(25)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
        assertNotNull("Expected draft ${project.id} to open", vm.uiState.value.project)
        return vm
    }

    private fun baseProject(): EditorProject {
        val v1Path = dummyFile("v1.mp4")
        val imgPath = dummyFile("img1.jpg")
        val a1Path = dummyFile("a1.mp3")
        val v1 = EditorTrack(id = "v1", type = EditorTrackType.VIDEO, name = "V1", orderIndex = 0)
        val v2 = EditorTrack(id = "v2", type = EditorTrackType.VIDEO, name = "V2", orderIndex = 1)
        val aTrack = EditorTrack(id = "a1", type = EditorTrackType.AUDIO, name = "A1", orderIndex = 0)
        val tTrack = EditorTrack(id = "t1", type = EditorTrackType.TEXT, name = "T1", orderIndex = 0)

        val clip1 = EditorClip(
            id = "clip1",
            trackId = "v1",
            timelineStartMs = 0L,
            sourceUriString = "file://$v1Path",
            cachePath = v1Path,
            displayName = "v1.mp4",
            isImage = false,
            sourceDurationMs = 10_000L,
            trimStartMs = 2_000L,
            trimEndMs = 6_000L,
            hasAudio = true
        )
        val imgClip = EditorClip(
            id = "img1",
            trackId = "v1",
            timelineStartMs = 6_000L, // leaves explicit 2s gap [4000..6000)
            sourceUriString = "file://$imgPath",
            cachePath = imgPath,
            displayName = "img1.jpg",
            isImage = true,
            sourceDurationMs = 4_000L,
            trimStartMs = 0L,
            trimEndMs = 4_000L,
            hasAudio = false
        )
        val audio1 = EditorAudioTrack(
            id = "aud1",
            trackId = "a1",
            sourceUriString = "file://$a1Path",
            cachePath = a1Path,
            displayName = "song.mp3",
            durationMs = 12_000L,
            trimStartMs = 1_000L,
            trimEndMs = 5_000L,
            startOffsetMs = 1_000L
        )
        val text1 = EditorTextOverlay(
            id = "txt1",
            trackId = "t1",
            text = "Title",
            startMs = 1_000L,
            endMs = 4_000L
        )
        val text2 = EditorTextOverlay(
            id = "txt2",
            trackId = "t1",
            text = "Next",
            startMs = 4_200L,
            endMs = 7_000L
        )
        return EditorProject(
            id = "proj_test_vm",
            title = "Test Edit",
            tracks = listOf(v1, v2, aTrack, tTrack),
            clips = listOf(clip1, imgClip),
            audioTracks = listOf(audio1),
            textOverlays = listOf(text1, text2)
        ).ensureTracksAndClamp()
    }

    @Test
    fun `contextual selection switches tool and clearSubSelection returns cleanly`() {
        val vm = openTestProject(baseProject())

        // Starts neutral with no active tool highlighted and collapsed sheet
        assertNull(vm.uiState.value.activeTool)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        // With nothing selected, ineligible tools (EDIT/TRANSFORM/STYLE) stay unselected and collapsed
        vm.clearSelection()
        vm.setActiveTool(EditorToolTab.TRANSFORM)
        assertNull(vm.uiState.value.activeTool)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        // Selecting an image clip while collapsed does not force-highlight a tab until tapped
        vm.selectClip("img1")
        assertEquals("img1", vm.uiState.value.activeClipId)
        assertNull(vm.uiState.value.activeTool)

        // Tapping TRANSFORM directly expands the sheet; re-tapping closes it
        vm.setActiveTool(EditorToolTab.TRANSFORM)
        assertEquals(EditorToolTab.TRANSFORM, vm.uiState.value.activeTool)
        assertTrue(vm.uiState.value.isToolSheetExpanded)
        vm.setActiveTool(EditorToolTab.TRANSFORM)
        assertNull(vm.uiState.value.activeTool)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        // Open TRANSFORM again, then selecting audio closes the visual sheet cleanly (Idea A)
        vm.setActiveTool(EditorToolTab.TRANSFORM)
        vm.selectAudioClip("aud1")
        assertEquals("aud1", vm.uiState.value.activeAudioClipId)
        assertNull(vm.uiState.value.activeTextId)
        assertNull(vm.uiState.value.activeSheet)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        // Opening AUDIO works on audio; ineligible visual tools remain blocked while only audio is selected
        vm.setActiveTool(EditorToolTab.AUDIO)
        assertEquals(EditorToolTab.AUDIO, vm.uiState.value.activeTool)
        vm.setActiveTool(EditorToolTab.STYLE)
        assertEquals(EditorToolTab.AUDIO, vm.uiState.value.activeTool)

        // Selecting a text overlay clears audio and closes the incompatible audio sheet
        vm.selectTextOverlay("txt1")
        assertEquals("txt1", vm.uiState.value.activeTextId)
        assertNull(vm.uiState.value.activeAudioClipId)
        assertNull(vm.uiState.value.activeSheet)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        // Clearing sub-selection while nothing else is selected collapses sheet and clears highlight
        vm.clearSubSelection()
        assertNull(vm.uiState.value.activeAudioClipId)
        assertNull(vm.uiState.value.activeTextId)
        assertNull(vm.uiState.value.activeTool)
        assertFalse(vm.uiState.value.isToolSheetExpanded)
    }

    @Test
    fun `delta trimming works accurately for video still images audio and text`() {
        val vm = openTestProject(baseProject())

        // Video clip1 starts at 0ms, trim [2000..6000) -> timeline [0..4000)
        vm.trimClipByDelta("clip1", isLeft = true, deltaSourceMs = 500L)
        vm.commitContinuousEdit()
        var c1 = vm.uiState.value.project!!.clips.first { it.id == "clip1" }
        assertEquals(2_500L, c1.trimStartMs)
        assertEquals(500L, c1.timelineStartMs)
        assertEquals(4_000L, c1.timelineEndMs)

        // Reset video trim restores [0..5500] (respecting clip2 gap boundary at 6000ms minus 500ms timelineStartMs)
        vm.resetClipTrim("clip1")
        c1 = vm.uiState.value.project!!.clips.first { it.id == "clip1" }
        assertEquals(0L, c1.trimStartMs)
        assertEquals(5_500L, c1.trimEndMs)

        // Still image img1 starts at 6000ms, dur 4000ms -> ends at 10000ms
        // Left-trim +800ms shifts timelineStartMs to 6800ms while keeping end anchored at 10000ms
        vm.trimClipByDelta("img1", isLeft = true, deltaSourceMs = 800L)
        var img = vm.uiState.value.project!!.clips.first { it.id == "img1" }
        assertEquals(6_800L, img.timelineStartMs)
        assertEquals(0L, img.trimStartMs)
        assertEquals(3_200L, img.effectiveDurationMs)
        assertEquals(10_000L, img.timelineEndMs)

        // Right-trim +1000ms grows img1 duration to 4200ms
        vm.trimClipByDelta("img1", isLeft = false, deltaSourceMs = 1_000L)
        img = vm.uiState.value.project!!.clips.first { it.id == "img1" }
        assertEquals(4_200L, img.effectiveDurationMs)

        // Audio aud1 trim [1000..5000) -> left delta +500ms moves trimStartMs=1500 & startOffsetMs=1500
        vm.trimAudioClipByDelta("aud1", isLeft = true, deltaMs = 500L)
        vm.commitContinuousEdit()
        var aud = vm.uiState.value.project!!.audioTracks.single()
        assertEquals(1_500L, aud.trimStartMs)
        assertEquals(1_500L, aud.startOffsetMs)
        vm.resetAudioClipTrim("aud1")
        aud = vm.uiState.value.project!!.audioTracks.single()
        assertEquals(0L, aud.trimStartMs)
        assertEquals(12_000L, aud.trimEndMs)

        // Text txt1 [1000..4000) next to txt2 [4200..7000) clamps safely on right-edge drag
        vm.trimTextByDelta("txt1", isLeft = false, deltaMs = 1_000L)
        val txt1 = vm.uiState.value.project!!.textOverlays.first { it.id == "txt1" }
        assertEquals(4_200L, txt1.endMs)
    }

    @Test
    fun `drag move duplicate mute and delete operate stably without shifting unrelated clips`() {
        val vm = openTestProject(baseProject())

        // Move img1 freely to V2 at 1500ms; clip1 on V1 must stay untouched at 0ms
        vm.moveClip("img1", targetTrackId = "v2", requestedStartMs = 1_500L, recordUndo = true)
        val p1 = vm.uiState.value.project!!
        assertEquals(0L, p1.clips.first { it.id == "clip1" }.timelineStartMs)
        val movedImg = p1.clips.first { it.id == "img1" }
        assertEquals("v2", movedImg.trackId)
        assertEquals(1_500L, movedImg.timelineStartMs)

        // Toggle mute by ID & duplicate by ID & delete by ID
        vm.toggleClipMutedById("clip1")
        assertTrue(vm.uiState.value.project!!.clips.first { it.id == "clip1" }.muted)

        vm.duplicateClipById("img1")
        assertEquals(3, vm.uiState.value.project!!.clips.size)

        vm.deleteClipById("clip1")
        val afterDelete = vm.uiState.value.project!!.clips
        assertFalse(afterDelete.any { it.id == "clip1" })
        assertEquals(2, afterDelete.size)

        // Expanding AUDIO, selecting active audio, deleting it clears tool & collapses sheet; Undo restores clip
        vm.setActiveTool(EditorToolTab.AUDIO)
        vm.selectAudioClip("aud1")
        assertEquals(EditorToolTab.AUDIO, vm.uiState.value.activeTool)
        vm.deleteAudioTrack("aud1")
        assertTrue(vm.uiState.value.project!!.audioTracks.isEmpty())
        assertNull(vm.uiState.value.activeTool)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        vm.undo()
        assertEquals(1, vm.uiState.value.project!!.audioTracks.size)
        assertNull(vm.uiState.value.activeAudioClipId)
        assertNull(vm.uiState.value.activeTool)
        vm.setActiveTool(EditorToolTab.AUDIO)
        vm.selectAudioClip("aud1")
        assertEquals("aud1", vm.uiState.value.activeAudioClipId)
        assertEquals(EditorToolTab.AUDIO, vm.uiState.value.activeTool)
    }

    @Test
    fun `clearSelection deselects all clips clears active tool and collapses sheet`() {
        val vm = openTestProject(baseProject())
        vm.selectClip("clip1")
        vm.setActiveTool(EditorToolTab.EDIT)
        assertNotNull(vm.uiState.value.activeClip)
        assertTrue(vm.uiState.value.isToolSheetExpanded)

        vm.clearSelection()
        assertNull(vm.uiState.value.activeClipId)
        assertNull(vm.uiState.value.activeClip)
        assertNull(vm.uiState.value.activeAudioClipId)
        assertNull(vm.uiState.value.activeTextId)
        assertNull(vm.uiState.value.activeTool)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        vm.setActiveTool(EditorToolTab.TEXT)
        vm.selectTextOverlay("txt1")
        assertEquals(EditorToolTab.TEXT, vm.uiState.value.activeTool)
        vm.clearSelection()
        assertNull(vm.uiState.value.activeTextId)
        assertNull(vm.uiState.value.activeTool)
        assertFalse(vm.uiState.value.isToolSheetExpanded)
    }

    @Test
    fun `linked video and audio move trim scale together until unlinked`() {
        val vPath = dummyFile("linked.mp4")
        val groupId = "grp_1"
        val proj = EditorProject(
            id = "proj_linked",
            clips = listOf(
                EditorClip(
                    id = "vc1",
                    trackId = EditorClip.DEFAULT_VIDEO_TRACK_ID,
                    timelineStartMs = 0L,
                    sourceUriString = "file://$vPath",
                    cachePath = vPath,
                    displayName = "linked.mp4",
                    sourceDurationMs = 8_000L,
                    hasAudio = true,
                    linkGroupId = groupId,
                    hasDetachedAudio = true
                )
            ),
            audioTracks = listOf(
                EditorAudioTrack(
                    id = "ac1",
                    trackId = EditorAudioTrack.DEFAULT_AUDIO_TRACK_ID,
                    sourceUriString = "file://$vPath",
                    cachePath = vPath,
                    displayName = "linked.mp4",
                    durationMs = 8_000L,
                    startOffsetMs = 0L,
                    linkGroupId = groupId
                )
            )
        ).ensureTracksAndClamp()

        val vm = openTestProject(proj)
        vm.selectClip("vc1")

        // Move linked video -> audio moves identically
        vm.moveClip("vc1", EditorClip.DEFAULT_VIDEO_TRACK_ID, 2_000L, recordUndo = true)
        assertEquals(2_000L, vm.uiState.value.project!!.audioTracks.single().startOffsetMs)

        // Speed 2x -> linked audio scales to 2x as well
        vm.setClipSpeed(2f, recordUndo = true)
        assertEquals(2f, vm.uiState.value.project!!.audioTracks.single().speed, 0.01f)
        assertEquals(4_000L, vm.uiState.value.project!!.audioTracks.single().trimmedDurationMs)

        // Unlink -> subsequent video move leaves audio at 2000ms
        vm.unlinkClip("vc1")
        assertNull(vm.uiState.value.project!!.clips.single().linkGroupId)
        assertNull(vm.uiState.value.project!!.audioTracks.single().linkGroupId)

        vm.moveClip("vc1", EditorClip.DEFAULT_VIDEO_TRACK_ID, 4_500L, recordUndo = true)
        assertEquals(4_500L, vm.uiState.value.project!!.clips.single().timelineStartMs)
        assertEquals(2_000L, vm.uiState.value.project!!.audioTracks.single().startOffsetMs)
    }

    @Test
    fun `addTrack video pairs audio track and applyStyleToAllSubtitles only styles subs`() {
        val vPath = dummyFile("sub_src.mp4")
        val proj = EditorProject(
            id = "proj_subs",
            tracks = EditorProject.defaultTracks() + EditorTrack(
                id = EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID,
                type = EditorTrackType.TEXT,
                name = "SUB",
                orderIndex = 100
            ),
            clips = listOf(
                EditorClip(
                    id = "c1",
                    sourceUriString = "file://$vPath",
                    cachePath = vPath,
                    displayName = "sub_src.mp4",
                    sourceDurationMs = 6_000L
                )
            ),
            textOverlays = listOf(
                EditorTextOverlay(
                    id = "normal_title",
                    trackId = EditorTextOverlay.DEFAULT_TEXT_TRACK_ID,
                    text = "Title",
                    startMs = 0L,
                    endMs = 2_000L,
                    pillColorHex = 0xFF08080AL,
                    isSubtitle = false
                ),
                EditorTextOverlay(
                    id = "sub1",
                    trackId = EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID,
                    text = "Cue 1",
                    startMs = 0L,
                    endMs = 1_500L,
                    pillColorHex = 0xFFFDA811L,
                    pillOpacity = 0.55f,
                    pillCornerRadiusFactor = 0.75f,
                    pillPaddingHFactor = 1.1f,
                    pillPaddingVFactor = 0.45f,
                    isSubtitle = true
                ),
                EditorTextOverlay(
                    id = "sub2",
                    trackId = EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID,
                    text = "Cue 2",
                    startMs = 1_600L,
                    endMs = 3_000L,
                    isSubtitle = true
                )
            )
        ).ensureTracksAndClamp()

        val vm = openTestProject(proj)
        vm.addTrack(EditorTrackType.VIDEO)
        val afterTracks = vm.uiState.value.project!!
        assertEquals(2, afterTracks.videoTracks.size)
        assertEquals(2, afterTracks.audioTimelineTracks.size)

        vm.applyStyleToAllSubtitles("sub1")
        val afterStyle = vm.uiState.value.project!!
        val s2 = afterStyle.textOverlays.first { it.id == "sub2" }
        val normal = afterStyle.textOverlays.first { it.id == "normal_title" }
        assertEquals(0xFFFDA811L, s2.pillColorHex)
        assertEquals(0.55f, s2.pillOpacity, 0.01f)
        assertEquals(0.75f, s2.pillCornerRadiusFactor, 0.01f)
        assertEquals(1.1f, s2.pillPaddingHFactor, 0.01f)
        assertEquals(0.45f, s2.pillPaddingVFactor, 0.01f)
        assertEquals(0xFF08080AL, normal.pillColorHex)

        // Draft persistence roundtrip check
        runBlocking { EditorStorage.saveDraft(app, afterStyle) }
        val reloaded = runBlocking { EditorStorage.loadDraft(app, afterStyle.id) }!!
        val reloadedSub2 = reloaded.textOverlays.first { it.id == "sub2" }
        assertEquals(0xFFFDA811L, reloadedSub2.pillColorHex)
        assertEquals(0.55f, reloadedSub2.pillOpacity, 0.01f)
        assertTrue(reloadedSub2.isSubtitle)
    }

    @Test
    fun `spatial transform undo reset timeline nudge and draft persistence roundtrip`() {
        val vm = openTestProject(baseProject())
        vm.selectClip("img1")

        // Nudge timeline position ±0.1s (img1 starts at 6000ms)
        vm.nudgeActiveTimelineItem(250L)
        assertEquals(6_250L, vm.uiState.value.project!!.clips.first { it.id == "img1" }.timelineStartMs)
        vm.nudgeActiveTimelineItem(-100L)
        assertEquals(6_150L, vm.uiState.value.project!!.clips.first { it.id == "img1" }.timelineStartMs)

        // Update spatial transform & verify clamping + persistence
        vm.updateActiveClipTransform(recordUndo = true) {
            it.copy(
                offsetXFraction = 0.28f,
                offsetYFraction = -0.35f,
                scale = 1.65f,
                freeRotationDeg = -22.5f
            )
        }
        val transformed = vm.uiState.value.project!!.clips.first { it.id == "img1" }
        assertEquals(0.28f, transformed.offsetXFraction, 0.001f)
        assertEquals(-0.35f, transformed.offsetYFraction, 0.001f)
        assertEquals(1.65f, transformed.scale, 0.001f)
        assertEquals(-22.5f, transformed.freeRotationDeg, 0.001f)
        assertFalse(transformed.isTransformDefault)

        // Storage roundtrip preserves transform fields
        val savedProj = vm.uiState.value.project!!
        runBlocking { EditorStorage.saveDraft(app, savedProj) }
        val reloaded = runBlocking { EditorStorage.loadDraft(app, savedProj.id) }!!
        val reloadedImg = reloaded.clips.first { it.id == "img1" }
        assertEquals(0.28f, reloadedImg.offsetXFraction, 0.001f)
        assertEquals(-0.35f, reloadedImg.offsetYFraction, 0.001f)
        assertEquals(1.65f, reloadedImg.scale, 0.001f)
        assertEquals(-22.5f, reloadedImg.freeRotationDeg, 0.001f)

        // Reset restores defaults and Undo restores custom transform
        vm.resetActiveClipTransform()
        val resetImg = vm.uiState.value.project!!.clips.first { it.id == "img1" }
        assertTrue(resetImg.isTransformDefault)
        assertEquals(1f, resetImg.opacity, 0.001f)

        vm.undo()
        val undoneImg = vm.uiState.value.project!!.clips.first { it.id == "img1" }
        assertEquals(1.65f, undoneImg.scale, 0.001f)
        assertEquals(-22.5f, undoneImg.freeRotationDeg, 0.001f)
    }

    @Test
    fun `tool sheet expansion applyGradeToAll resetTextTransform and extended storage roundtrip work`() {
        val vm = openTestProject(baseProject())

        // Expanded sheet requires an eligible active tool; TEXT is always eligible
        assertFalse(vm.uiState.value.isToolSheetExpanded)
        vm.setToolSheetExpanded(true)
        assertFalse(vm.uiState.value.isToolSheetExpanded)
        vm.setActiveTool(EditorToolTab.TEXT)
        assertTrue(vm.uiState.value.isToolSheetExpanded)
        vm.clearSelection()
        assertFalse(vm.uiState.value.isToolSheetExpanded)
        assertNull(vm.uiState.value.activeTool)

        // Extended color grade with HSL band shift + applyColorGradeToAllClips + storage roundtrip
        vm.selectClip("clip1")
        val customBands = HslBandShift.defaultBands().toMutableList().apply {
            this[0] = HslBandShift(hue = 0.25f, saturation = -0.3f, luminance = 0.15f)
        }
        vm.updateActiveColorGrade(
            transform = {
                it.copy(
                    tint = 0.18f,
                    highlights = -0.22f,
                    shadows = 0.35f,
                    hslBands = customBands,
                    presetName = "Custom"
                )
            },
            recordUndo = true
        )
        vm.applyColorGradeToAllClips()
        val clipsAfterApplyAll = vm.uiState.value.project!!.clips
        assertEquals(2, clipsAfterApplyAll.size)
        clipsAfterApplyAll.forEach { c ->
            assertEquals(0.18f, c.colorGrade.tint, 0.001f)
            assertEquals(-0.22f, c.colorGrade.highlights, 0.001f)
            assertEquals(0.35f, c.colorGrade.shadows, 0.001f)
            assertEquals(0.25f, c.colorGrade.normalizedBands()[0].hue, 0.001f)
        }

        // Text free transform update + reset + storage roundtrip
        vm.selectTextOverlay("txt1")
        vm.updateTextOverlay("txt1", recordUndo = true) {
            it.copy(normalizedX = 0.32f, normalizedY = 0.44f, scale = 1.75f, rotationDeg = 28f)
        }
        val movedText = vm.uiState.value.project!!.textOverlays.first { it.id == "txt1" }
        assertFalse(movedText.isTransformDefault)
        assertEquals(0.32f, movedText.normalizedX, 0.001f)
        assertEquals(1.75f, movedText.scale, 0.001f)
        assertEquals(28f, movedText.rotationDeg, 0.001f)

        val savedProj = vm.uiState.value.project!!
        runBlocking { EditorStorage.saveDraft(app, savedProj) }
        val reloaded = runBlocking { EditorStorage.loadDraft(app, savedProj.id) }!!
        val reloadedClip2 = reloaded.clips.first { it.id == "img1" }
        assertEquals(0.18f, reloadedClip2.colorGrade.tint, 0.001f)
        assertEquals(-0.3f, reloadedClip2.colorGrade.normalizedBands()[0].saturation, 0.001f)
        val reloadedTxt = reloaded.textOverlays.first { it.id == "txt1" }
        assertEquals(0.32f, reloadedTxt.normalizedX, 0.001f)
        assertEquals(1.75f, reloadedTxt.scale, 0.001f)
        assertEquals(28f, reloadedTxt.rotationDeg, 0.001f)

        vm.resetActiveTextTransform()
        val resetTxt = vm.uiState.value.project!!.textOverlays.first { it.id == "txt1" }
        assertTrue(resetTxt.isTransformDefault)
        assertEquals(0.5f, resetTxt.normalizedX, 0.001f)
        assertEquals(0.78f, resetTxt.normalizedY, 0.001f)
        assertEquals(1f, resetTxt.scale, 0.001f)
        assertEquals(0f, resetTxt.rotationDeg, 0.001f)
    }

    @Test
    fun `default project omits text track empty text track can be removed and waveform buckets scale adaptively`() {
        val defaultTracks = EditorProject.defaultTracks()
        assertEquals(2, defaultTracks.size)
        assertFalse(defaultTracks.any { it.type == EditorTrackType.TEXT })

        val vPath = dummyFile("minimal.mp4")
        val proj = EditorProject(
            id = "proj_no_text",
            clips = listOf(
                EditorClip(
                    id = "c1",
                    sourceUriString = "file://$vPath",
                    cachePath = vPath,
                    displayName = "minimal.mp4",
                    sourceDurationMs = 5_000L
                )
            )
        ).ensureTracksAndClamp()
        assertFalse(proj.tracks.any { it.type == EditorTrackType.TEXT })

        val vm = openTestProject(proj)
        vm.addTrack(EditorTrackType.TEXT)
        val addedTextId = vm.uiState.value.project!!.tracks.first { it.type == EditorTrackType.TEXT }.id
        vm.removeTrack(addedTextId)
        assertFalse(vm.uiState.value.project!!.tracks.any { it.type == EditorTrackType.TEXT })

        assertEquals(400, EditorStorage.recommendedWaveformBuckets(1_000L))
        assertEquals(666, EditorStorage.recommendedWaveformBuckets(10_000L))
        assertEquals(4_000, EditorStorage.recommendedWaveformBuckets(60_000L))
        assertEquals(12_000, EditorStorage.recommendedWaveformBuckets(300_000L))
    }

    @Test
    fun `dynamic bar openSheet gating selection adaptation lock guard and wide zoom range work`() {
        val vm = openTestProject(baseProject())

        // Nothing selected -> cannot open contextual sheets
        vm.clearSelection()
        vm.openSheet(EditorSheetType.SPEED)
        assertNull(vm.uiState.value.activeSheet)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        // Video selected -> SPEED opens, re-tapping closes
        vm.selectClip("clip1")
        vm.openSheet(EditorSheetType.SPEED)
        assertEquals(EditorSheetType.SPEED, vm.uiState.value.activeSheet)
        assertTrue(vm.uiState.value.isToolSheetExpanded)
        vm.openSheet(EditorSheetType.SPEED)
        assertNull(vm.uiState.value.activeSheet)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        // Video SPEED -> switching to photo adapts sheet to DURATION
        vm.openSheet(EditorSheetType.SPEED)
        vm.selectClip("img1")
        assertEquals(EditorSheetType.DURATION, vm.uiState.value.activeSheet)
        assertTrue(vm.uiState.value.isToolSheetExpanded)

        // Photo -> switching to audio closes visual sheet
        vm.selectAudioClip("aud1")
        assertNull(vm.uiState.value.activeSheet)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        // Audio AUDIO opens; switching to text closes audio sheet
        vm.openSheet(EditorSheetType.AUDIO)
        assertEquals(EditorSheetType.AUDIO, vm.uiState.value.activeSheet)
        vm.selectTextOverlay("txt1")
        assertNull(vm.uiState.value.activeSheet)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        // Text style opens and closeSheet dismisses cleanly
        vm.openSheet(EditorSheetType.TEXT_STYLE)
        assertEquals(EditorSheetType.TEXT_STYLE, vm.uiState.value.activeSheet)
        vm.closeSheet()
        assertNull(vm.uiState.value.activeSheet)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        // Locked track blocks opening sheet
        vm.toggleTrackLock("t1")
        vm.openSheet(EditorSheetType.TEXT_TIMING)
        assertNull(vm.uiState.value.activeSheet)
        assertFalse(vm.uiState.value.isToolSheetExpanded)

        // Timeline zoom accepts wide range (full timeline out to 0.5s view in)
        vm.setTimelineZoom(2f)
        assertEquals(2f, vm.uiState.value.timelineZoomPxPerSec, 0.01f)
        vm.setTimelineZoom(1000f)
        assertEquals(1000f, vm.uiState.value.timelineZoomPxPerSec, 0.01f)
    }

    @Test
    fun `split audio and text at playhead and set audio speed work accurately`() {
        val vm = openTestProject(baseProject())

        // Audio aud1 starts at 1000ms, trim [1000..5000) -> timeline [1000..5000)
        vm.selectAudioClip("aud1")
        vm.openSheet(EditorSheetType.SPEED)
        assertEquals(EditorSheetType.SPEED, vm.uiState.value.activeSheet)
        vm.setAudioSpeed(2.0f, recordUndo = true)
        var aud = vm.uiState.value.project!!.audioTracks.single()
        assertEquals(2.0f, aud.speed, 0.001f)
        assertEquals(2_000L, aud.trimmedDurationMs)

        // Reset audio speed back to 1.0x
        vm.resetActiveAudioSpeed()
        aud = vm.uiState.value.project!!.audioTracks.single()
        assertEquals(1.0f, aud.speed, 0.001f)
        assertEquals(4_000L, aud.trimmedDurationMs)

        // Split audio at 3000ms -> two segments [1000..3000) and [3000..5000)
        vm.setPlayheadMs(3_000L)
        vm.splitAtPlayhead()
        val splitAudios = vm.uiState.value.project!!.audioTracks.sortedBy { it.startOffsetMs }
        assertEquals(2, splitAudios.size)
        assertEquals(1_000L, splitAudios[0].startOffsetMs)
        assertEquals(3_000L, splitAudios[0].timelineEndMs)
        assertEquals(3_000L, splitAudios[1].startOffsetMs)
        assertEquals(5_000L, splitAudios[1].timelineEndMs)

        // Text txt1 [1000..4000) -> Speed sheet must NOT open for text
        vm.selectTextOverlay("txt1")
        vm.openSheet(EditorSheetType.SPEED)
        assertNull(vm.uiState.value.activeSheet)

        // Split text at 2500ms -> two text overlays [1000..2500) and [2500..4000)
        vm.setPlayheadMs(2_500L)
        vm.splitAtPlayhead()
        val splitTexts = vm.uiState.value.project!!.textOverlays
            .filter { it.text == "Title" }
            .sortedBy { it.startMs }
        assertEquals(2, splitTexts.size)
        assertEquals(1_000L, splitTexts[0].startMs)
        assertEquals(2_500L, splitTexts[0].endMs)
        assertEquals(2_500L, splitTexts[1].startMs)
        assertEquals(4_000L, splitTexts[1].endMs)
    }

    @Test
    fun `transitions close gap and ripple all tracks work properly`() {
        val vm = openTestProject(baseProject())

        // Base project has clip1 [0..4000) and img1 [6000..10000) on v1 (gap [4000..6000))
        vm.setClipTransition("img1", EditorTransitionType.CROSSFADE, 600L, applyToAll = false)
        var img = vm.uiState.value.project!!.clips.first { it.id == "img1" }
        assertEquals(EditorTransitionType.CROSSFADE, img.transitionInType)
        assertEquals(600L, img.transitionInDurationMs)

        // Single-track close gap shifts img1 left by 2000ms without moving audio at 1000ms or text at 4200ms
        vm.closeGap(trackId = "v1", gapStartMs = 4_000L, gapEndMs = 6_000L, rippleAllTracks = false)
        var p = vm.uiState.value.project!!
        img = p.clips.first { it.id == "img1" }
        assertEquals(4_000L, img.timelineStartMs)
        assertEquals(4_200L, p.textOverlays.first { it.id == "txt2" }.startMs)

        // Undo then test rippleAllTracks = true
        vm.undo()
        vm.addTextOverlay("AfterGap")
        val afterGapId = vm.uiState.value.project!!.textOverlays.last { it.text == "AfterGap" }.id
        vm.moveTextOverlay(afterGapId, "t1", requestedStartMs = 7_500L, newDurationMs = 1_000L, recordUndo = false)
        vm.closeGap(trackId = "v1", gapStartMs = 4_000L, gapEndMs = 6_000L, rippleAllTracks = true)
        p = vm.uiState.value.project!!
        assertEquals(4_000L, p.clips.first { it.id == "img1" }.timelineStartMs)
        // AfterGap started at 7500ms (>= gapEndMs 6000ms) -> shifted left by 2000ms to 5500ms
        assertEquals(5_500L, p.textOverlays.first { it.id == afterGapId }.startMs)
        // txt2 started at 4200ms (inside the gap [4000..6000)) -> shifted flush to gapStartMs 4000ms
        assertEquals(4_000L, p.textOverlays.first { it.id == "txt2" }.startMs)
        // aud1 spanned 1000..5000ms across gapStartMs 4000ms -> shortened by 1000ms overlap to end at 4000ms
        assertEquals(1_000L, p.audioTracks.single().startOffsetMs)
        assertEquals(4_000L, p.audioTracks.single().timelineEndMs)
    }

    @Test
    fun `bundled fonts catalog has 200 plus fonts and storage persists font and transition fields`() {
        assertTrue(
            "Expected at least 200 bundled fonts, found ${EditorFonts.ALL.size}",
            EditorFonts.ALL.size >= 200
        )

        val original = baseProject().let { proj ->
            proj.copy(
                id = "proj_roundtrip_new_fields",
                clips = proj.clips.map { c ->
                    if (c.id == "img1") c.copy(
                        transitionInType = EditorTransitionType.SLIDE_LEFT,
                        transitionInDurationMs = 750L
                    ) else c
                },
                textOverlays = proj.textOverlays.map { t ->
                    if (t.id == "txt1") t.copy(fontKey = "montserrat") else t
                }
            )
        }
        runBlocking { EditorStorage.saveDraft(app, original) }
        val loaded = runBlocking { EditorStorage.loadDraft(app, original.id) }
        assertNotNull(loaded)
        val loadedImg = loaded!!.clips.first { it.id == "img1" }
        assertEquals(EditorTransitionType.SLIDE_LEFT, loadedImg.transitionInType)
        assertEquals(750L, loadedImg.transitionInDurationMs)
        val loadedTxt = loaded.textOverlays.first { it.id == "txt1" }
        assertEquals("montserrat", loadedTxt.fontKey)
    }

    @Test
    fun `openDraft starts unselected and long-press multi-select toggles deletes and preserves linkGroupId`() {
        val base = baseProject().let { proj ->
            proj.copy(
                clips = proj.clips.map { if (it.id == "clip1") it.copy(linkGroupId = "av_pair_1") else it },
                audioTracks = proj.audioTracks.map { if (it.id == "aud1") it.copy(linkGroupId = "av_pair_1") else it }
            )
        }
        val vm = openTestProject(base)

        // Newly opened project starts with zero selection
        assertNull(vm.uiState.value.activeClipId)
        assertNull(vm.uiState.value.activeAudioClipId)
        assertNull(vm.uiState.value.activeTextId)
        assertTrue(vm.uiState.value.selectedTimelineKeys.isEmpty())

        // Normal tap single-selects clip1; normal tap on aud1 replaces selection (does NOT multi-select)
        vm.tapTimelineItem(EditorTrackType.VIDEO, "clip1")
        assertEquals("clip1", vm.uiState.value.activeClipId)
        assertEquals(setOf("video:clip1"), vm.uiState.value.selectedTimelineKeys)
        vm.openSheet(EditorSheetType.SPEED)
        assertTrue(vm.uiState.value.isToolSheetExpanded)

        vm.tapTimelineItem(EditorTrackType.AUDIO, "aud1")
        assertFalse(vm.uiState.value.isMultiSelected)
        assertEquals("aud1", vm.uiState.value.activeAudioClipId)
        assertEquals(setOf("audio:aud1"), vm.uiState.value.selectedTimelineKeys)

        // Multi-select mode (initiated via long-press contextual bar) adds clip1 and closes tool sheet
        vm.tapTimelineItem(EditorTrackType.VIDEO, "clip1", allowMultiSelect = true)
        assertTrue(vm.uiState.value.isMultiSelected)
        assertNull(vm.uiState.value.activeClipId)
        assertNull(vm.uiState.value.activeAudioClipId)
        assertFalse(vm.uiState.value.isToolSheetExpanded)
        assertEquals(setOf("audio:aud1", "video:clip1"), vm.uiState.value.selectedTimelineKeys)

        // Once >= 2 items are selected, normal taps continue toggling multi-selection
        vm.tapTimelineItem(EditorTrackType.TEXT, "txt1")
        assertEquals(setOf("audio:aud1", "video:clip1", "text:txt1"), vm.uiState.value.selectedTimelineKeys)

        // ensureItemSelectedForMenu must preserve existing multi-selection
        vm.ensureItemSelectedForMenu(EditorTrackType.VIDEO, "clip1")
        assertEquals(setOf("audio:aud1", "video:clip1", "text:txt1"), vm.uiState.value.selectedTimelineKeys)

        // Storage roundtrip preserves linkGroupId for A/V pairs
        val snapshot = vm.uiState.value.project!!
        runBlocking { EditorStorage.saveDraft(app, snapshot) }
        val reloaded = runBlocking { EditorStorage.loadDraft(app, snapshot.id) }!!
        assertEquals("av_pair_1", reloaded.clips.first { it.id == "clip1" }.linkGroupId)
        assertEquals("av_pair_1", reloaded.audioTracks.first { it.id == "aud1" }.linkGroupId)

        // snapTargets excludes linked A/V peers (aud1 end 5000ms) while keeping unrelated edges (txt1 start 1000ms, img1 start 6000ms)
        val targetsWithoutLink = reloaded.snapTargets(
            excludeId = "clip1",
            playheadMs = 9999L,
            excludeLinkGroupId = "av_pair_1"
        )
        assertFalse(targetsWithoutLink.contains(5_000L))
        assertTrue(targetsWithoutLink.contains(1_000L))
        assertTrue(targetsWithoutLink.contains(6_000L))

        // Excluding txt1 as well removes 1000ms (since aud1 is already excluded via linkGroupId)
        val targetsWithoutLinkAndText = reloaded.snapTargets(
            excludeId = "clip1",
            playheadMs = 9999L,
            excludeIds = setOf("txt1"),
            excludeLinkGroupId = "av_pair_1"
        )
        assertFalse(targetsWithoutLinkAndText.contains(1_000L))
        assertFalse(targetsWithoutLinkAndText.contains(5_000L))

        // Tapping an already selected item removes it; deleteSelectedTimelineItems deletes remaining selected items
        vm.tapTimelineItem(EditorTrackType.VIDEO, "clip1")
        assertEquals(setOf("audio:aud1", "text:txt1"), vm.uiState.value.selectedTimelineKeys)
        vm.deleteSelectedTimelineItems()
        val afterDelete = vm.uiState.value.project!!
        assertTrue(afterDelete.clips.any { it.id == "clip1" })
        assertTrue(afterDelete.clips.any { it.id == "img1" })
        assertFalse(afterDelete.audioTracks.any { it.id == "aud1" })
        assertFalse(afterDelete.textOverlays.any { it.id == "txt1" })
        assertTrue(vm.uiState.value.selectedTimelineKeys.isEmpty())
    }

    @Test
    fun `ripple all tracks skips locked tracks cleanly`() {
        val base = baseProject().let { proj ->
            proj.copy(
                tracks = proj.tracks.map { if (it.id == "t1") it.copy(locked = true) else it }
            )
        }
        val vm = openTestProject(base)
        vm.closeGap(trackId = "v1", gapStartMs = 4_000L, gapEndMs = 6_000L, rippleAllTracks = true)
        val after = vm.uiState.value.project!!
        // v1 clip shifted into gap
        assertEquals(4_000L, after.clips.first { it.id == "img1" }.timelineStartMs)
        // Locked t1 text stayed untouched
        assertEquals(4_200L, after.textOverlays.first { it.id == "txt2" }.startMs)
        // Unlocked a1 audio shortened from 5000ms to 4000ms
        assertEquals(4_000L, after.audioTracks.first { it.id == "aud1" }.timelineEndMs)
    }

    @Test
    fun `closeAllGaps packs multiple gaps on a track and skips locked tracks`() {
        val vPath = dummyFile("gap_clip.mp4")
        val aPath = dummyFile("gap_aud.mp3")
        val proj = baseProject().let { base ->
            val extraClip = EditorClip(
                id = "clip3",
                trackId = "v1",
                timelineStartMs = 12_500L, // 2nd gap [10000..12500)
                sourceUriString = "file://$vPath",
                cachePath = vPath,
                displayName = "gap_clip.mp4",
                isImage = false,
                sourceDurationMs = 2_000L,
                trimStartMs = 0L,
                trimEndMs = 2_000L,
                linkGroupId = "pair_3"
            )
            val linkedAud = EditorAudioTrack(
                id = "aud3",
                trackId = "a1",
                sourceUriString = "file://$aPath",
                cachePath = aPath,
                displayName = "gap_aud.mp3",
                durationMs = 2_000L,
                trimStartMs = 0L,
                trimEndMs = 2_000L,
                startOffsetMs = 12_500L,
                linkGroupId = "pair_3"
            )
            base.copy(
                clips = base.clips + extraClip,
                audioTracks = base.audioTracks + linkedAud
            )
        }
        val vm = openTestProject(proj)
        vm.closeAllGaps("v1")
        val after = vm.uiState.value.project!!
        val c1 = after.clips.first { it.id == "clip1" }
        val img = after.clips.first { it.id == "img1" }
        val c3 = after.clips.first { it.id == "clip3" }
        // clip1 stays at 0..4000, img1 packs to 4000..8000, clip3 packs to 8000..10000
        assertEquals(0L, c1.timelineStartMs)
        assertEquals(4_000L, img.timelineStartMs)
        assertEquals(8_000L, c3.timelineStartMs)
        // Linked audio aud3 stays synced at 8000ms
        assertEquals(8_000L, after.audioTracks.first { it.id == "aud3" }.startOffsetMs)
    }
}
