package com.example

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.data.EditorStorage
import com.example.model.EditorAudioTrack
import com.example.model.EditorClip
import com.example.model.EditorProject
import com.example.model.EditorTextOverlay
import com.example.model.EditorToolTab
import com.example.model.EditorTrack
import com.example.model.EditorTrackType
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

        // Video clip allows SPEED tool
        vm.setActiveTool(EditorToolTab.SPEED)
        assertEquals(EditorToolTab.SPEED, vm.uiState.value.activeTool)

        // Selecting an image clip skips SPEED and resets to TRIM
        vm.selectClip("img1")
        assertEquals("img1", vm.uiState.value.activeClipId)
        assertEquals(EditorToolTab.TRIM, vm.uiState.value.activeTool)

        // Selecting an audio clip switches to contextual AUDIO mode
        vm.selectAudioClip("aud1")
        assertEquals("aud1", vm.uiState.value.activeAudioClipId)
        assertNull(vm.uiState.value.activeTextId)
        assertEquals(EditorToolTab.AUDIO, vm.uiState.value.activeTool)

        // Selecting a text overlay switches to contextual TEXT mode and clears audio
        vm.selectTextOverlay("txt1")
        assertEquals("txt1", vm.uiState.value.activeTextId)
        assertNull(vm.uiState.value.activeAudioClipId)
        assertEquals(EditorToolTab.TEXT, vm.uiState.value.activeTool)

        // Tapping empty lane clears sub-selection back to TRIM
        vm.clearSubSelection()
        assertNull(vm.uiState.value.activeAudioClipId)
        assertNull(vm.uiState.value.activeTextId)
        assertEquals(EditorToolTab.TRIM, vm.uiState.value.activeTool)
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

        // Selecting active audio, deleting it resets tool to TRIM, then Undo restores AUDIO tool
        vm.selectAudioClip("aud1")
        assertEquals(EditorToolTab.AUDIO, vm.uiState.value.activeTool)
        vm.deleteAudioTrack("aud1")
        assertTrue(vm.uiState.value.project!!.audioTracks.isEmpty())
        assertEquals(EditorToolTab.TRIM, vm.uiState.value.activeTool)

        vm.undo()
        assertEquals(1, vm.uiState.value.project!!.audioTracks.size)
        assertNull(vm.uiState.value.activeAudioClipId)
        assertEquals(EditorToolTab.TRIM, vm.uiState.value.activeTool)
        vm.selectAudioClip("aud1")
        assertEquals("aud1", vm.uiState.value.activeAudioClipId)
        assertEquals(EditorToolTab.AUDIO, vm.uiState.value.activeTool)
    }
}
