package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.EditorExporter
import com.example.data.EditorStorage
import com.example.model.AspectRatioPreset
import com.example.model.EditorAudioTrack
import com.example.model.EditorClip
import com.example.model.EditorColorGrade
import com.example.model.EditorExportSettings
import com.example.model.EditorExportState
import com.example.model.EditorProject
import com.example.model.EditorTextOverlay
import com.example.model.EditorToolTab
import com.example.model.EditorTrack
import com.example.model.EditorTrackType
import com.example.model.EditorUiState
import com.example.util.FileHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

sealed interface EditorEvent {
    data class ShowMessage(val message: String) : EditorEvent
    data class HandOffToDismantle(val uri: Uri) : EditorEvent
    data object ExportCompletedRefreshExplorer : EditorEvent
}

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val _filmstrips = MutableStateFlow<Map<String, List<Bitmap>>>(emptyMap())
    val filmstrips: StateFlow<Map<String, List<Bitmap>>> = _filmstrips.asStateFlow()

    private val _waveforms = MutableStateFlow<Map<String, List<Float>>>(emptyMap())
    val waveforms: StateFlow<Map<String, List<Float>>> = _waveforms.asStateFlow()

    private val _draftThumbnails = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val draftThumbnails: StateFlow<Map<String, Bitmap>> = _draftThumbnails.asStateFlow()

    private val _event = MutableStateFlow<EditorEvent?>(null)
    val event: StateFlow<EditorEvent?> = _event.asStateFlow()

    private val undoStack = ArrayDeque<EditorProject>()
    private val redoStack = ArrayDeque<EditorProject>()
    private val maxHistory = 30

    private var continuousEditBaseline: EditorProject? = null
    private var lastSavedProject: EditorProject? = null

    private var exportJob: Job? = null
    private var activeExportSessionId: Long? = null

    init {
        refreshDrafts()
    }

    fun consumeEvent() {
        _event.value = null
    }

    private fun emit(event: EditorEvent) {
        _event.value = event
    }

    fun refreshDrafts() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val summaries = EditorStorage.loadDraftSummaries(app)
            _uiState.update { it.copy(savedDrafts = summaries) }
            summaries.forEach { summary ->
                if (!_draftThumbnails.value.containsKey(summary.id) && !summary.firstClipPath.isNullOrBlank()) {
                    val bmp = EditorStorage.extractDraftThumbnail(summary.firstClipPath)
                    if (bmp != null) {
                        _draftThumbnails.update { it + (summary.id to bmp) }
                    }
                }
            }
        }
    }

    fun openOrAddClips(
        uris: List<Uri>,
        targetTrackId: String? = null
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMedia = true) }
            val app = getApplication<Application>()
            val existing = _uiState.value.project
            val resolvedTrackId = targetTrackId
                ?: existing?.videoTracks?.firstOrNull()?.id
                ?: EditorClip.DEFAULT_VIDEO_TRACK_ID
            var cursorMs = existing?.clips
                ?.filter { it.trackId == resolvedTrackId }
                ?.maxOfOrNull { it.timelineEndMs }
                ?: 0L

            val imported = mutableListOf<EditorClip>()

            for (uri in uris) {
                runCatching {
                    val displayName = FileHelper.queryDisplayName(app, uri)
                    val cached = FileHelper.copyUriToEditorCache(app, uri, displayName)
                    val isImg = isImageMedia(app, uri, displayName, cached)
                    val clip = if (isImg) {
                        val bounds = readImageBounds(cached.absolutePath)
                            ?: run {
                                runCatching { cached.delete() }
                                error("Unable to read image from $displayName.")
                            }
                        EditorClip(
                            trackId = resolvedTrackId,
                            timelineStartMs = cursorMs,
                            sourceUriString = uri.toString(),
                            cachePath = cached.absolutePath,
                            displayName = displayName,
                            isImage = true,
                            sourceDurationMs = 4_000L,
                            trimStartMs = 0L,
                            trimEndMs = 4_000L,
                            width = bounds.first.coerceAtLeast(240),
                            height = bounds.second.coerceAtLeast(240),
                            fps = 30f,
                            hasAudio = false
                        )
                    } else {
                        val meta = readVideoMetadata(cached.absolutePath)
                            ?: run {
                                runCatching { cached.delete() }
                                error("Unable to read valid video stream from $displayName.")
                            }
                        EditorClip(
                            trackId = resolvedTrackId,
                            timelineStartMs = cursorMs,
                            sourceUriString = uri.toString(),
                            cachePath = cached.absolutePath,
                            displayName = displayName,
                            isImage = false,
                            sourceDurationMs = meta.durationMs.coerceAtLeast(300L),
                            trimStartMs = 0L,
                            trimEndMs = meta.durationMs.coerceAtLeast(300L),
                            width = meta.width.coerceAtLeast(240),
                            height = meta.height.coerceAtLeast(240),
                            fps = meta.fps,
                            hasAudio = meta.hasAudio
                        )
                    }
                    cursorMs = clip.timelineEndMs
                    clip
                }.onSuccess { clip ->
                    imported += clip
                }.onFailure { err ->
                    emit(EditorEvent.ShowMessage(err.message ?: "Failed to import clip."))
                }
            }

            if (imported.isEmpty()) {
                _uiState.update { it.copy(isLoadingMedia = false) }
                return@launch
            }

            val currentAfterImport = _uiState.value.project
            val updatedProject = if (currentAfterImport == null) {
                undoStack.clear()
                redoStack.clear()
                continuousEditBaseline = null
                lastSavedProject = null
                val baseTitle = imported.first().displayName
                    .substringBeforeLast('.')
                    .take(28)
                    .ifBlank { "Untitled Edit" }
                EditorProject(
                    title = baseTitle,
                    clips = imported
                ).ensureTracksAndClamp()
            } else {
                flushContinuousEditIfNeeded()
                pushUndoSnapshot(currentAfterImport)
                currentAfterImport.copy(
                    updatedAtMs = System.currentTimeMillis(),
                    clips = currentAfterImport.clips + imported
                ).ensureTracksAndClamp()
            }

            _uiState.update {
                it.copy(
                    project = updatedProject,
                    activeClipId = imported.first().id,
                    activeAudioClipId = null,
                    activeTextId = null,
                    isLoadingMedia = false,
                    hasUnsavedChanges = true,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }

            imported.forEach { clip ->
                loadClipVisuals(clip)
            }
        }
    }

    fun addAudioTrack(uri: Uri, targetTrackId: String? = null) {
        val current = _uiState.value.project ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMedia = true) }
            val app = getApplication<Application>()
            runCatching {
                val name = FileHelper.queryDisplayName(app, uri)
                val cached = copyAudioToCache(app, uri, name)
                val durationMs = readAudioDurationMs(cached.absolutePath).coerceAtLeast(400L)
                val preferredTrackId = targetTrackId
                    ?: findBestAudioTrackForRange(current, _uiState.value.playheadMs, durationMs)
                val startMs = resolveNonOverlappingStart(
                    intervals = current.audioTracks
                        .filter { it.trackId == preferredTrackId }
                        .map { it.startOffsetMs to it.timelineEndMs },
                    requestedStartMs = _uiState.value.playheadMs.coerceAtLeast(0L),
                    itemDurationMs = durationMs
                )
                EditorAudioTrack(
                    trackId = preferredTrackId,
                    sourceUriString = uri.toString(),
                    cachePath = cached.absolutePath,
                    displayName = name,
                    durationMs = durationMs,
                    trimStartMs = 0L,
                    trimEndMs = durationMs,
                    startOffsetMs = startMs
                )
            }.onSuccess { track ->
                val latestProject = _uiState.value.project ?: current
                commitProject(
                    latestProject.copy(audioTracks = latestProject.audioTracks + track).ensureTracksAndClamp(),
                    activeAudioClipId = track.id,
                    activeTextId = null
                )
                _uiState.update { it.copy(activeTool = EditorToolTab.AUDIO) }
                loadAudioWaveform(track.id, track.cachePath, track.durationMs)
                emit(EditorEvent.ShowMessage("Added audio: ${track.displayName}"))
            }.onFailure { err ->
                emit(EditorEvent.ShowMessage(err.message ?: "Unable to import audio track."))
            }
            _uiState.update { it.copy(isLoadingMedia = false) }
        }
    }

    fun openDraft(draftId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMedia = true) }
            val loaded = EditorStorage.loadDraft(getApplication(), draftId)
            if (loaded == null) {
                _uiState.update { it.copy(isLoadingMedia = false) }
                emit(EditorEvent.ShowMessage("Could not open saved draft."))
                return@launch
            }
            val validClips = loaded.clips.filter { File(it.cachePath).exists() }
            if (validClips.isEmpty()) {
                _uiState.update { it.copy(isLoadingMedia = false) }
                emit(EditorEvent.ShowMessage("Cached clips for this draft were cleared by Android."))
                return@launch
            }
            val sanitized = loaded.copy(
                clips = validClips,
                audioTracks = loaded.audioTracks.filter { File(it.cachePath).exists() }
            ).ensureTracksAndClamp()
            undoStack.clear()
            redoStack.clear()
            continuousEditBaseline = null
            lastSavedProject = sanitized
            _uiState.update {
                it.copy(
                    project = sanitized,
                    activeClipId = validClips.firstOrNull()?.id,
                    activeAudioClipId = null,
                    activeTextId = null,
                    playheadMs = 0L,
                    isPlaying = false,
                    isLoadingMedia = false,
                    hasUnsavedChanges = false,
                    canUndo = false,
                    canRedo = false,
                    exportState = EditorExportState.Idle
                )
            }
            sanitized.clips.forEach { loadClipVisuals(it) }
            sanitized.audioTracks.forEach { loadAudioWaveform(it.id, it.cachePath, it.durationMs) }
        }
    }

    fun saveDraft(showToast: Boolean = true) {
        flushContinuousEditIfNeeded()
        val project = _uiState.value.project ?: return
        viewModelScope.launch {
            EditorStorage.saveDraft(getApplication(), project)
            lastSavedProject = project
            _uiState.update { it.copy(hasUnsavedChanges = false) }
            refreshDrafts()
            if (showToast) {
                emit(EditorEvent.ShowMessage("Draft saved locally"))
            }
        }
    }

    fun deleteDraft(draftId: String) {
        viewModelScope.launch {
            val active = _uiState.value.project
            EditorStorage.deleteDraft(getApplication(), draftId, activeProject = active)
            _draftThumbnails.update { it - draftId }
            refreshDrafts()
            emit(EditorEvent.ShowMessage("Draft deleted"))
        }
    }

    fun saveAndCloseProject() {
        flushContinuousEditIfNeeded()
        val project = _uiState.value.project
        if (project != null && project.clips.isNotEmpty()) {
            viewModelScope.launch {
                EditorStorage.saveDraft(getApplication(), project)
                refreshDrafts()
            }
        }
        resetWorkspaceState()
    }

    fun discardAndCloseProject() {
        continuousEditBaseline = null
        resetWorkspaceState()
        viewModelScope.launch {
            EditorStorage.cleanupOrphanEditorCache(getApplication(), activeProject = null)
        }
    }

    fun closeProject() {
        saveAndCloseProject()
    }

    private fun resetWorkspaceState() {
        undoStack.clear()
        redoStack.clear()
        continuousEditBaseline = null
        lastSavedProject = null
        _filmstrips.value = emptyMap()
        _waveforms.value = emptyMap()
        _uiState.update {
            it.copy(
                project = null,
                activeClipId = null,
                activeAudioClipId = null,
                activeTextId = null,
                playheadMs = 0L,
                isPlaying = false,
                hasUnsavedChanges = false,
                canUndo = false,
                canRedo = false,
                showExportSheet = false,
                exportState = EditorExportState.Idle
            )
        }
    }

    fun undo() {
        flushContinuousEditIfNeeded()
        val current = _uiState.value.project ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(current)
        _uiState.update {
            val activeClip = prev.clips.firstOrNull { c -> c.id == it.activeClipId }
                ?: prev.clips.firstOrNull()
            val activeAudio = prev.audioTracks.firstOrNull { a -> a.id == it.activeAudioClipId }?.id
            val activeText = prev.textOverlays.firstOrNull { t -> t.id == it.activeTextId }?.id
            val safeTool = when {
                activeAudio != null -> EditorToolTab.AUDIO
                activeText != null -> EditorToolTab.TEXT
                activeClip?.isImage == true && it.activeTool == EditorToolTab.SPEED -> EditorToolTab.TRIM
                else -> it.activeTool
            }
            it.copy(
                project = prev,
                activeClipId = activeClip?.id,
                activeAudioClipId = activeAudio,
                activeTextId = activeText,
                activeTool = safeTool,
                playheadMs = it.playheadMs.coerceIn(0L, prev.totalDurationMs),
                hasUnsavedChanges = prev != lastSavedProject,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        flushContinuousEditIfNeeded()
        val current = _uiState.value.project ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(current)
        _uiState.update {
            val activeClip = next.clips.firstOrNull { c -> c.id == it.activeClipId }
                ?: next.clips.firstOrNull()
            val activeAudio = next.audioTracks.firstOrNull { a -> a.id == it.activeAudioClipId }?.id
            val activeText = next.textOverlays.firstOrNull { t -> t.id == it.activeTextId }?.id
            val safeTool = when {
                activeAudio != null -> EditorToolTab.AUDIO
                activeText != null -> EditorToolTab.TEXT
                activeClip?.isImage == true && it.activeTool == EditorToolTab.SPEED -> EditorToolTab.TRIM
                else -> it.activeTool
            }
            it.copy(
                project = next,
                activeClipId = activeClip?.id,
                activeAudioClipId = activeAudio,
                activeTextId = activeText,
                activeTool = safeTool,
                playheadMs = it.playheadMs.coerceIn(0L, next.totalDurationMs),
                hasUnsavedChanges = next != lastSavedProject,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun commitContinuousEdit() {
        flushContinuousEditIfNeeded()
    }

    private fun flushContinuousEditIfNeeded() {
        val baseline = continuousEditBaseline ?: return
        continuousEditBaseline = null
        val current = _uiState.value.project ?: return
        if (baseline != current) {
            pushUndoSnapshot(baseline)
            _uiState.update {
                it.copy(
                    hasUnsavedChanges = current != lastSavedProject,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }
        }
    }

    fun selectClip(clipId: String) {
        val project = _uiState.value.project ?: return
        val targetClip = project.clips.firstOrNull { it.id == clipId } ?: return
        val range = targetClip.timelineStartMs to targetClip.timelineEndMs
        _uiState.update {
            var nextTool = if (it.activeTool == EditorToolTab.TEXT || it.activeTool == EditorToolTab.AUDIO) {
                EditorToolTab.TRIM
            } else {
                it.activeTool
            }
            if (targetClip.isImage && nextTool == EditorToolTab.SPEED) {
                nextTool = EditorToolTab.TRIM
            }
            val nextPlayhead = if (it.playheadMs in range.first..range.second) {
                it.playheadMs
            } else {
                range.first
            }
            it.copy(
                activeClipId = clipId,
                activeAudioClipId = null,
                activeTextId = null,
                activeTool = nextTool,
                playheadMs = nextPlayhead
            )
        }
    }

    fun selectAudioClip(audioClipId: String?) {
        _uiState.update {
            val track = if (audioClipId != null) {
                it.project?.audioTracks?.firstOrNull { a -> a.id == audioClipId }
            } else null
            it.copy(
                activeAudioClipId = audioClipId,
                activeTextId = null,
                activeTool = if (audioClipId != null) EditorToolTab.AUDIO else EditorToolTab.TRIM,
                playheadMs = if (track != null && it.playheadMs !in track.startOffsetMs..track.timelineEndMs) {
                    track.startOffsetMs
                } else {
                    it.playheadMs
                }
            )
        }
    }

    fun selectTextOverlay(textId: String?) {
        _uiState.update {
            val ov = if (textId != null) {
                it.project?.textOverlays?.firstOrNull { t -> t.id == textId }
            } else null
            it.copy(
                activeTextId = textId,
                activeAudioClipId = null,
                activeTool = if (textId != null) EditorToolTab.TEXT else EditorToolTab.TRIM,
                playheadMs = if (ov != null && it.playheadMs !in ov.startMs..ov.endMs) {
                    ov.startMs
                } else {
                    it.playheadMs
                }
            )
        }
    }

    fun clearSubSelection() {
        _uiState.update { state ->
            val fallbackTool = if (state.activeTool == EditorToolTab.AUDIO || state.activeTool == EditorToolTab.TEXT) {
                EditorToolTab.TRIM
            } else if (state.activeClip?.isImage == true && state.activeTool == EditorToolTab.SPEED) {
                EditorToolTab.TRIM
            } else {
                state.activeTool
            }
            state.copy(
                activeAudioClipId = null,
                activeTextId = null,
                activeTool = fallbackTool
            )
        }
    }

    fun setActiveTool(tool: EditorToolTab) {
        _uiState.update { state ->
            val safeTool = if (state.activeClip?.isImage == true && tool == EditorToolTab.SPEED) {
                EditorToolTab.TRIM
            } else {
                tool
            }
            val clearAudio = safeTool != EditorToolTab.AUDIO
            val clearText = safeTool != EditorToolTab.TEXT
            state.copy(
                activeTool = safeTool,
                activeAudioClipId = if (clearAudio) null else state.activeAudioClipId,
                activeTextId = if (clearText) null else state.activeTextId
            )
        }
    }

    fun toggleSnapEnabled() {
        _uiState.update { it.copy(snapEnabled = !it.snapEnabled) }
    }

    fun setPlayheadMs(ms: Long) {
        val maxMs = _uiState.value.project?.totalDurationMs ?: 0L
        _uiState.update { it.copy(playheadMs = ms.coerceIn(0L, maxMs)) }
    }

    fun stepPlayhead(deltaMs: Long) {
        setPlayheadMs(_uiState.value.playheadMs + deltaMs)
    }

    fun setPlaying(playing: Boolean) {
        _uiState.update { it.copy(isPlaying = playing) }
    }

    fun togglePlaying() {
        val state = _uiState.value
        val maxMs = state.project?.totalDurationMs ?: 0L
        if (maxMs <= 0L) return
        val resetPos = if (!state.isPlaying && state.playheadMs >= maxMs - 150L) 0L else state.playheadMs
        _uiState.update { it.copy(isPlaying = !it.isPlaying, playheadMs = resetPos) }
    }

    fun togglePreviewMuted() {
        _uiState.update { it.copy(isPreviewMuted = !it.isPreviewMuted) }
    }

    fun setTimelineZoom(pxPerSec: Float) {
        _uiState.update { it.copy(timelineZoomPxPerSec = pxPerSec.coerceIn(24f, 220f)) }
    }

    fun renameProject(newTitle: String) {
        val clean = newTitle.trim().take(40).ifBlank { return }
        val current = _uiState.value.project ?: return
        commitProject(current.copy(title = clean))
    }

    fun setAspectRatio(preset: AspectRatioPreset) {
        val current = _uiState.value.project ?: return
        commitProject(current.copy(aspectRatio = preset))
    }

    fun trimActiveClip(newStartMs: Long, newEndMs: Long, recordUndo: Boolean = false) {
        val clip = _uiState.value.activeClip ?: return
        trimClipById(clip.id, newStartMs, newEndMs, recordUndo)
    }

    fun trimClipByDelta(clipId: String, isLeft: Boolean, deltaSourceMs: Long) {
        val project = _uiState.value.project ?: return
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return
        if (project.isTrackLocked(clip.trackId)) return

        if (clip.isImage) {
            val otherClipsOnTrack = project.clips.filter { it.trackId == clip.trackId && it.id != clip.id }
            if (isLeft) {
                val anchorEnd = clip.timelineEndMs
                val prevEnd = otherClipsOnTrack
                    .filter { it.timelineEndMs <= clip.timelineStartMs }
                    .maxOfOrNull { it.timelineEndMs } ?: 0L
                val minStart = maxOf(prevEnd, anchorEnd - EditorClip.MAX_IMAGE_DURATION_MS)
                val maxStart = (anchorEnd - 250L).coerceAtLeast(minStart)
                val nextStart = (clip.timelineStartMs + deltaSourceMs).coerceIn(minStart, maxStart)
                val nextDur = (anchorEnd - nextStart).coerceIn(250L, EditorClip.MAX_IMAGE_DURATION_MS)
                updateClipById(clipId, false) {
                    it.copy(timelineStartMs = nextStart, trimStartMs = 0L, trimEndMs = nextDur)
                }
            } else {
                val nextStart = otherClipsOnTrack
                    .filter { it.timelineStartMs >= clip.timelineEndMs }
                    .minOfOrNull { it.timelineStartMs }
                val maxDur = if (nextStart != null) {
                    (nextStart - clip.timelineStartMs).coerceIn(250L, EditorClip.MAX_IMAGE_DURATION_MS)
                } else EditorClip.MAX_IMAGE_DURATION_MS
                val nextDur = (clip.effectiveDurationMs + deltaSourceMs).coerceIn(250L, maxDur)
                updateClipById(clipId, false) {
                    it.copy(trimStartMs = 0L, trimEndMs = nextDur)
                }
            }
            return
        }

        val targetStart = if (isLeft) {
            (clip.trimStartMs + deltaSourceMs).coerceIn(0L, clip.trimEndMs - 250L)
        } else clip.trimStartMs
        val targetEnd = if (isLeft) clip.trimEndMs else {
            (clip.trimEndMs + deltaSourceMs).coerceIn(clip.trimStartMs + 250L, clip.sourceDurationMs)
        }
        trimClipById(clipId, targetStart, targetEnd, recordUndo = false)
    }

    fun resetClipTrim(clipId: String) {
        val project = _uiState.value.project ?: return
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return
        if (project.isTrackLocked(clip.trackId)) return
        if (clip.isImage) {
            setImageDuration(4_000L, recordUndo = true)
            return
        }
        val otherClipsOnTrack = project.clips.filter { it.trackId == clip.trackId && it.id != clip.id }
        val nextStart = otherClipsOnTrack
            .filter { it.timelineStartMs >= clip.timelineEndMs }
            .minOfOrNull { it.timelineStartMs }
        val fullDurEff = (clip.sourceDurationMs / clip.speed.coerceIn(0.25f, 4f)).toLong()
        val allowedEnd = if (nextStart != null && clip.timelineStartMs + fullDurEff > nextStart) {
            val allowedEff = (nextStart - clip.timelineStartMs).coerceAtLeast(250L)
            (allowedEff * clip.speed).toLong().coerceIn(250L, clip.sourceDurationMs)
        } else {
            clip.sourceDurationMs
        }
        updateClipById(clipId, true) {
            it.copy(trimStartMs = 0L, trimEndMs = allowedEnd)
        }
    }

    fun trimClipById(clipId: String, newStartMs: Long, newEndMs: Long, recordUndo: Boolean) {
        val project = _uiState.value.project ?: return
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return
        if (project.isTrackLocked(clip.trackId)) return

        val maxDur = if (clip.isImage) EditorClip.MAX_IMAGE_DURATION_MS else clip.sourceDurationMs.coerceAtLeast(250L)
        val clampedStart = newStartMs.coerceIn(0L, (maxDur - 250L).coerceAtLeast(0L))
        var clampedEnd = newEndMs.coerceIn(clampedStart + 250L, maxDur)

        val candidateTemp = clip.copy(trimStartMs = clampedStart, trimEndMs = clampedEnd)
        val newEff = candidateTemp.effectiveDurationMs

        val rightTrimming = abs(newEndMs - clip.trimEndMs) >= abs(newStartMs - clip.trimStartMs)
        val otherClipsOnTrack = project.clips.filter { it.trackId == clip.trackId && it.id != clip.id }

        val nextTimelineStart = if (rightTrimming) {
            val nextStart = otherClipsOnTrack
                .filter { it.timelineStartMs >= clip.timelineEndMs }
                .minOfOrNull { it.timelineStartMs }
            if (nextStart != null && clip.timelineStartMs + newEff > nextStart) {
                val allowedEff = (nextStart - clip.timelineStartMs).coerceAtLeast(250L)
                val allowedSourceSpan = if (clip.isImage) allowedEff else (allowedEff * clip.speed).toLong().coerceAtLeast(250L)
                clampedEnd = (clampedStart + allowedSourceSpan).coerceIn(clampedStart + 250L, maxDur)
            }
            clip.timelineStartMs
        } else {
            val anchorEnd = clip.timelineEndMs
            val prevEnd = otherClipsOnTrack
                .filter { it.timelineEndMs <= clip.timelineStartMs }
                .maxOfOrNull { it.timelineEndMs } ?: 0L
            (anchorEnd - newEff).coerceAtLeast(prevEnd)
        }

        val finalSourceStart = if (!rightTrimming) {
            val actualEff = (clip.timelineEndMs - nextTimelineStart).coerceAtLeast(250L)
            val actualSpan = if (clip.isImage) actualEff else (actualEff * clip.speed).toLong().coerceAtLeast(250L)
            (clampedEnd - actualSpan).coerceIn(0L, clampedEnd - 250L)
        } else {
            clampedStart
        }

        updateClipById(clipId, recordUndo) {
            it.copy(
                trimStartMs = finalSourceStart,
                trimEndMs = clampedEnd,
                timelineStartMs = if (rightTrimming) it.timelineStartMs else nextTimelineStart
            )
        }
    }

    /**
     * Moves a video/image clip freely in timeline space and/or onto another VIDEO track.
     * Preserves gaps and keeps unrelated clips at their stable timestamps.
     */
    fun moveClip(
        clipId: String,
        targetTrackId: String,
        requestedStartMs: Long,
        recordUndo: Boolean
    ) {
        val project = _uiState.value.project ?: return
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return
        if (project.isTrackLocked(clip.trackId) || project.isTrackLocked(targetTrackId)) return
        val targetTrack = project.videoTracks.firstOrNull { it.id == targetTrackId } ?: return

        val intervals = project.clips
            .filter { it.trackId == targetTrack.id && it.id != clip.id }
            .map { it.timelineStartMs to it.timelineEndMs }
        val resolvedStart = resolveNonOverlappingStart(
            intervals = intervals,
            requestedStartMs = requestedStartMs.coerceAtLeast(0L),
            itemDurationMs = clip.effectiveDurationMs
        )

        updateClipById(clipId, recordUndo) {
            it.copy(trackId = targetTrack.id, timelineStartMs = resolvedStart)
        }
    }

    fun splitAtPlayhead() {
        flushContinuousEditIfNeeded()
        val state = _uiState.value
        val project = state.project ?: return
        // Prefer active clip if playhead is inside it, else topmost visible clip at playhead
        val activeClip = state.activeClip?.takeIf {
            state.playheadMs >= it.timelineStartMs && state.playheadMs < it.timelineEndMs && !project.isTrackLocked(it.trackId)
        }
        val pair = if (activeClip != null) {
            val local = (state.playheadMs - activeClip.timelineStartMs).coerceIn(0L, activeClip.effectiveDurationMs)
            val srcPos = if (activeClip.isImage) local else (activeClip.trimStartMs + (local * activeClip.speed).toLong())
            activeClip to srcPos
        } else {
            project.clipAtTimelineMs(state.playheadMs)
        } ?: return

        val (clip, sourceSplitMs) = pair
        if (project.isTrackLocked(clip.trackId)) {
            emit(EditorEvent.ShowMessage("Track is locked."))
            return
        }
        if (sourceSplitMs - clip.trimStartMs < 260L || clip.trimEndMs - sourceSplitMs < 260L) {
            emit(EditorEvent.ShowMessage("Move playhead further inside the clip to split."))
            return
        }
        val idx = project.clips.indexOfFirst { it.id == clip.id }
        if (idx < 0) return

        val firstPart = clip.copy(trimEndMs = sourceSplitMs)
        val secondTimelineStart = clip.timelineStartMs + firstPart.effectiveDurationMs
        val secondPart = if (clip.isImage) {
            val remainingDur = (clip.effectiveDurationMs - firstPart.effectiveDurationMs).coerceAtLeast(250L)
            clip.copy(
                id = UUID.randomUUID().toString(),
                timelineStartMs = secondTimelineStart,
                trimStartMs = 0L,
                trimEndMs = remainingDur
            )
        } else {
            clip.copy(
                id = UUID.randomUUID().toString(),
                timelineStartMs = secondTimelineStart,
                trimStartMs = sourceSplitMs,
                trimEndMs = clip.trimEndMs
            )
        }

        _filmstrips.value[clip.id]?.let { frames ->
            _filmstrips.update { it + (secondPart.id to frames) }
        }
        _waveforms.value[clip.id]?.let { peaks ->
            _waveforms.update { it + (secondPart.id to peaks) }
        }

        val updatedClips = project.clips.toMutableList().apply {
            removeAt(idx)
            add(idx, firstPart)
            add(idx + 1, secondPart)
        }
        commitProject(
            project.copy(clips = updatedClips).ensureTracksAndClamp(),
            activeClipId = secondPart.id
        )
        loadClipVisuals(secondPart)
    }

    fun duplicateActiveClip() {
        val active = _uiState.value.activeClip ?: return
        duplicateClipById(active.id)
    }

    fun duplicateClipById(clipId: String) {
        flushContinuousEditIfNeeded()
        val project = _uiState.value.project ?: return
        val active = project.clips.firstOrNull { it.id == clipId } ?: return
        if (project.isTrackLocked(active.trackId)) {
            emit(EditorEvent.ShowMessage("Track is locked."))
            return
        }

        val intervals = project.clips
            .filter { it.trackId == active.trackId }
            .map { it.timelineStartMs to it.timelineEndMs }
        val startPos = resolveNonOverlappingStart(
            intervals = intervals,
            requestedStartMs = active.timelineEndMs,
            itemDurationMs = active.effectiveDurationMs
        )
        val clone = active.copy(
            id = UUID.randomUUID().toString(),
            timelineStartMs = startPos
        )
        _filmstrips.value[active.id]?.let { frames ->
            _filmstrips.update { it + (clone.id to frames) }
        }
        _waveforms.value[active.id]?.let { peaks ->
            _waveforms.update { it + (clone.id to peaks) }
        }
        commitProject(
            project.copy(clips = project.clips + clone).ensureTracksAndClamp(),
            activeClipId = clone.id,
            activeAudioClipId = null,
            activeTextId = null
        )
        loadClipVisuals(clone)
    }

    fun deleteActiveClip() {
        val active = _uiState.value.activeClip ?: return
        deleteClipById(active.id)
    }

    fun deleteClipById(clipId: String) {
        flushContinuousEditIfNeeded()
        val project = _uiState.value.project ?: return
        val active = project.clips.firstOrNull { it.id == clipId } ?: return
        if (project.isTrackLocked(active.trackId)) {
            emit(EditorEvent.ShowMessage("Track is locked."))
            return
        }
        if (project.clips.size <= 1) {
            emit(EditorEvent.ShowMessage("A project needs at least one video or image clip."))
            return
        }
        val remaining = project.clips.filterNot { it.id == active.id }
        val nextActive = remaining
            .sortedBy { abs(it.timelineStartMs - active.timelineStartMs) }
            .firstOrNull()?.id
        commitProject(
            project.copy(clips = remaining).ensureTracksAndClamp(),
            activeClipId = nextActive,
            activeAudioClipId = null,
            activeTextId = null
        )
    }

    fun moveActiveClip(direction: Int) {
        flushContinuousEditIfNeeded()
        val project = _uiState.value.project ?: return
        val active = _uiState.value.activeClip ?: return
        if (project.isTrackLocked(active.trackId)) return

        val onTrack = project.clips
            .filter { it.trackId == active.trackId }
            .sortedBy { it.timelineStartMs }
        val idx = onTrack.indexOfFirst { it.id == active.id }
        val neighborIdx = idx + direction
        if (idx < 0 || neighborIdx !in onTrack.indices) {
            // Nudge by 500ms if at boundary
            val delta = direction * 500L
            moveClip(active.id, active.trackId, (active.timelineStartMs + delta).coerceAtLeast(0L), recordUndo = true)
            return
        }
        val neighbor = onTrack[neighborIdx]
        val swappedStart = if (direction < 0) neighbor.timelineStartMs else neighbor.timelineEndMs - active.effectiveDurationMs
        val newNeighborStart = if (direction < 0) swappedStart + active.effectiveDurationMs else neighbor.timelineStartMs - active.effectiveDurationMs

        // If clean swap fits without shifting third-party clips, perform clean swap; otherwise nudge
        val safeNeighborStart = newNeighborStart.coerceAtLeast(0L)
        val updated = project.clips.map { c ->
            when (c.id) {
                active.id -> c.copy(timelineStartMs = swappedStart.coerceAtLeast(0L))
                neighbor.id -> c.copy(timelineStartMs = safeNeighborStart)
                else -> c
            }
        }
        commitProject(project.copy(clips = updated).ensureTracksAndClamp(), activeClipId = active.id)
    }

    fun setClipSpeed(speed: Float, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        if (active.isImage) return
        updateClipById(active.id, recordUndo) { it.copy(speed = speed.coerceIn(0.25f, 4f)) }
    }

    fun setImageDuration(durationMs: Long, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (!active.isImage || project.isTrackLocked(active.trackId)) return
        val clampedDur = durationMs.coerceIn(500L, EditorClip.MAX_IMAGE_DURATION_MS)
        val nextStart = project.clips
            .filter { it.trackId == active.trackId && it.id != active.id && it.timelineStartMs >= active.timelineEndMs }
            .minOfOrNull { it.timelineStartMs }
        val safeDur = if (nextStart != null) {
            clampedDur.coerceAtMost((nextStart - active.timelineStartMs).coerceAtLeast(500L))
        } else clampedDur
        updateClipById(active.id, recordUndo) {
            it.copy(trimStartMs = 0L, trimEndMs = safeDur)
        }
    }

    fun setClipVolume(volume: Float, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        updateClipById(active.id, recordUndo) {
            it.copy(volume = volume.coerceIn(0f, 1.5f), muted = volume <= 0.001f)
        }
    }

    fun toggleClipMuted() {
        val active = _uiState.value.activeClip ?: return
        toggleClipMutedById(active.id)
    }

    fun toggleClipMutedById(clipId: String) {
        val project = _uiState.value.project ?: return
        val active = project.clips.firstOrNull { it.id == clipId } ?: return
        if (project.isTrackLocked(active.trackId)) return
        val nextMuted = !active.muted
        val restoredVol = if (!nextMuted && active.volume <= 0.01f) 1f else active.volume
        updateClipById(active.id, true) { it.copy(muted = nextMuted, volume = restoredVol) }
    }

    fun setClipFades(fadeInMs: Long, fadeOutMs: Long, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        val maxFade = (active.effectiveDurationMs / 2L).coerceAtLeast(0L)
        updateClipById(active.id, recordUndo) {
            it.copy(
                fadeInMs = fadeInMs.coerceIn(0L, maxFade),
                fadeOutMs = fadeOutMs.coerceIn(0L, maxFade)
            )
        }
    }

    fun rotateActiveClip90() {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        updateClipById(active.id, true) { it.copy(rotationDeg = (it.rotationDeg + 90) % 360) }
    }

    fun toggleActiveFlipH() {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        updateClipById(active.id, true) { it.copy(flipH = !it.flipH) }
    }

    fun toggleActiveFlipV() {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        updateClipById(active.id, true) { it.copy(flipV = !it.flipV) }
    }

    fun setActiveOpacity(opacity: Float, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        updateClipById(active.id, recordUndo) { it.copy(opacity = opacity.coerceIn(0.15f, 1f)) }
    }

    fun updateActiveColorGrade(transform: (EditorColorGrade) -> EditorColorGrade, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        updateClipById(active.id, recordUndo) {
            it.copy(colorGrade = transform(it.colorGrade))
        }
    }

    fun applyColorPreset(preset: EditorColorGrade) {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        updateClipById(active.id, true) { it.copy(colorGrade = preset) }
    }

    fun addTextOverlay(text: String, targetTrackId: String? = null) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val project = _uiState.value.project ?: return
        val trackId = targetTrackId
            ?: project.textTracks.firstOrNull()?.id
            ?: EditorTextOverlay.DEFAULT_TEXT_TRACK_ID
        val start = _uiState.value.playheadMs.coerceAtLeast(0L)
        val desiredEnd = start + 3_000L
        val intervals = project.textOverlays
            .filter { it.trackId == trackId }
            .map { it.startMs to it.endMs }
        val resolvedStart = resolveNonOverlappingStart(intervals, start, desiredEnd - start)
        val overlay = EditorTextOverlay(
            trackId = trackId,
            text = clean,
            startMs = resolvedStart,
            endMs = resolvedStart + 3_000L
        )
        commitProject(
            project.copy(textOverlays = project.textOverlays + overlay).ensureTracksAndClamp(),
            activeTextId = overlay.id
        )
        _uiState.update {
            it.copy(activeTextId = overlay.id, activeAudioClipId = null, activeTool = EditorToolTab.TEXT)
        }
    }

    fun updateTextOverlay(id: String, recordUndo: Boolean = false, transform: (EditorTextOverlay) -> EditorTextOverlay) {
        val project = _uiState.value.project ?: return
        val target = project.textOverlays.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(target.trackId)) return
        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }
        val updated = project.textOverlays.map { if (it.id == id) transform(it) else it }
        val newProj = project.copy(textOverlays = updated, updatedAtMs = System.currentTimeMillis()).ensureTracksAndClamp()
        if (recordUndo) {
            commitProject(newProj, activeTextId = id)
        } else {
            _uiState.update {
                it.copy(
                    project = newProj,
                    hasUnsavedChanges = newProj != lastSavedProject
                )
            }
        }
    }

    fun moveTextOverlay(
        id: String,
        targetTrackId: String,
        requestedStartMs: Long,
        newDurationMs: Long? = null,
        recordUndo: Boolean = false
    ) {
        val project = _uiState.value.project ?: return
        val target = project.textOverlays.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(target.trackId) || project.isTrackLocked(targetTrackId)) return
        val track = project.textTracks.firstOrNull { it.id == targetTrackId } ?: return
        val span = (newDurationMs ?: target.durationMs).coerceAtLeast(250L)
        val intervals = project.textOverlays
            .filter { it.trackId == track.id && it.id != id }
            .map { it.startMs to it.endMs }
        val safeStart = resolveNonOverlappingStart(intervals, requestedStartMs.coerceAtLeast(0L), span)
        updateTextOverlay(id, recordUndo) {
            it.copy(trackId = track.id, startMs = safeStart, endMs = safeStart + span)
        }
    }

    fun trimTextByDelta(id: String, isLeft: Boolean, deltaMs: Long) {
        val project = _uiState.value.project ?: return
        val ov = project.textOverlays.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(ov.trackId)) return
        val others = project.textOverlays.filter { it.trackId == ov.trackId && it.id != ov.id }
        if (isLeft) {
            val maxStart = (ov.endMs - 250L).coerceAtLeast(0L)
            val prevEnd = (others.filter { it.endMs <= ov.startMs }.maxOfOrNull { it.endMs } ?: 0L)
                .coerceAtMost(maxStart)
            val nextStart = (ov.startMs + deltaMs).coerceIn(prevEnd, maxStart)
            updateTextOverlay(id, false) { it.copy(startMs = nextStart) }
        } else {
            val minEnd = ov.startMs + 250L
            val nextStart = others.filter { it.startMs >= ov.endMs }.minOfOrNull { it.startMs }
            val maxEnd = (nextStart ?: Long.MAX_VALUE).coerceAtLeast(minEnd)
            val nextEnd = (ov.endMs + deltaMs).coerceIn(minEnd, maxEnd)
            updateTextOverlay(id, false) { it.copy(endMs = nextEnd) }
        }
    }

    fun duplicateTextOverlay(id: String) {
        val project = _uiState.value.project ?: return
        val target = project.textOverlays.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(target.trackId)) return
        val span = target.durationMs
        val intervals = project.textOverlays
            .filter { it.trackId == target.trackId }
            .map { it.startMs to it.endMs }
        val nextStart = resolveNonOverlappingStart(intervals, target.endMs, span)
        val clone = target.copy(
            id = UUID.randomUUID().toString(),
            startMs = nextStart,
            endMs = nextStart + span
        )
        commitProject(
            project.copy(textOverlays = project.textOverlays + clone).ensureTracksAndClamp(),
            activeTextId = clone.id
        )
    }

    fun deleteTextOverlay(id: String) {
        val project = _uiState.value.project ?: return
        val target = project.textOverlays.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(target.trackId)) return
        val updated = project.textOverlays.filterNot { it.id == id }
        val wasActive = _uiState.value.activeTextId == id
        commitProject(
            project.copy(textOverlays = updated).ensureTracksAndClamp(),
            activeTextId = if (wasActive) null else _uiState.value.activeTextId
        )
        if (wasActive) {
            _uiState.update { it.copy(activeTool = EditorToolTab.TRIM) }
        }
    }

    fun updateAudioTrack(id: String, recordUndo: Boolean = false, transform: (EditorAudioTrack) -> EditorAudioTrack) {
        val project = _uiState.value.project ?: return
        val existing = project.audioTracks.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(existing.trackId)) return
        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }
        val updated = project.audioTracks.map { if (it.id == id) transform(it) else it }
        val newProj = project.copy(audioTracks = updated, updatedAtMs = System.currentTimeMillis()).ensureTracksAndClamp()
        if (recordUndo) {
            commitProject(newProj, activeAudioClipId = id)
        } else {
            _uiState.update {
                it.copy(
                    project = newProj,
                    hasUnsavedChanges = newProj != lastSavedProject
                )
            }
        }
    }

    fun trimAudioClipByDelta(id: String, isLeft: Boolean, deltaMs: Long) {
        val project = _uiState.value.project ?: return
        val track = project.audioTracks.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(track.trackId)) return
        if (isLeft) {
            val nextStart = (track.trimStartMs + deltaMs).coerceIn(0L, track.trimEndMs - 250L)
            trimAudioClip(id, nextStart, track.trimEndMs, recordUndo = false)
        } else {
            val nextEnd = (track.trimEndMs + deltaMs).coerceIn(track.trimStartMs + 250L, track.durationMs)
            trimAudioClip(id, track.trimStartMs, nextEnd, recordUndo = false)
        }
    }

    fun resetAudioClipTrim(id: String) {
        val project = _uiState.value.project ?: return
        val track = project.audioTracks.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(track.trackId)) return
        val others = project.audioTracks.filter { it.trackId == track.trackId && it.id != track.id }
        val nextStart = others
            .filter { it.startOffsetMs >= track.timelineEndMs }
            .minOfOrNull { it.startOffsetMs }
        val allowedEnd = if (nextStart != null && track.startOffsetMs + track.durationMs > nextStart) {
            (nextStart - track.startOffsetMs).coerceIn(250L, track.durationMs)
        } else track.durationMs
        updateAudioTrack(id, recordUndo = true) {
            it.copy(trimStartMs = 0L, trimEndMs = allowedEnd)
        }
    }

    fun trimAudioClip(
        id: String,
        newTrimStartMs: Long,
        newTrimEndMs: Long,
        recordUndo: Boolean = false
    ) {
        val project = _uiState.value.project ?: return
        val track = project.audioTracks.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(track.trackId)) return

        val maxDur = track.durationMs.coerceAtLeast(250L)
        val clampedStart = newTrimStartMs.coerceIn(0L, (maxDur - 250L).coerceAtLeast(0L))
        var clampedEnd = newTrimEndMs.coerceIn(clampedStart + 250L, maxDur)

        val rightTrimming = abs(newTrimEndMs - track.trimEndMs) >= abs(newTrimStartMs - track.trimStartMs)
        val others = project.audioTracks.filter { it.trackId == track.trackId && it.id != track.id }
        val newEff = (clampedEnd - clampedStart).coerceAtLeast(250L)

        val nextOffset = if (rightTrimming) {
            val nextStart = others
                .filter { it.startOffsetMs >= track.timelineEndMs }
                .minOfOrNull { it.startOffsetMs }
            if (nextStart != null && track.startOffsetMs + newEff > nextStart) {
                val allowed = (nextStart - track.startOffsetMs).coerceAtLeast(250L)
                clampedEnd = (clampedStart + allowed).coerceIn(clampedStart + 250L, maxDur)
            }
            track.startOffsetMs
        } else {
            val anchorEnd = track.timelineEndMs
            val prevEnd = others
                .filter { it.timelineEndMs <= track.startOffsetMs }
                .maxOfOrNull { it.timelineEndMs } ?: 0L
            (anchorEnd - newEff).coerceAtLeast(prevEnd)
        }

        val finalTrimStart = if (!rightTrimming) {
            val actualSpan = (track.timelineEndMs - nextOffset).coerceAtLeast(250L)
            (clampedEnd - actualSpan).coerceIn(0L, clampedEnd - 250L)
        } else clampedStart

        updateAudioTrack(id, recordUndo) {
            it.copy(
                trimStartMs = finalTrimStart,
                trimEndMs = clampedEnd,
                startOffsetMs = if (rightTrimming) it.startOffsetMs else nextOffset
            )
        }
    }

    fun moveAudioClip(
        id: String,
        targetTrackId: String,
        requestedStartMs: Long,
        recordUndo: Boolean = false
    ) {
        val project = _uiState.value.project ?: return
        val audio = project.audioTracks.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(audio.trackId) || project.isTrackLocked(targetTrackId)) return
        val track = project.audioTimelineTracks.firstOrNull { it.id == targetTrackId } ?: return

        val intervals = project.audioTracks
            .filter { it.trackId == track.id && it.id != audio.id }
            .map { it.startOffsetMs to it.timelineEndMs }
        val resolvedStart = resolveNonOverlappingStart(
            intervals = intervals,
            requestedStartMs = requestedStartMs.coerceAtLeast(0L),
            itemDurationMs = audio.trimmedDurationMs
        )
        updateAudioTrack(id, recordUndo) {
            it.copy(trackId = track.id, startOffsetMs = resolvedStart)
        }
    }

    fun duplicateAudioClip(id: String) {
        val project = _uiState.value.project ?: return
        val audio = project.audioTracks.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(audio.trackId)) return

        val intervals = project.audioTracks
            .filter { it.trackId == audio.trackId }
            .map { it.startOffsetMs to it.timelineEndMs }
        val startPos = resolveNonOverlappingStart(
            intervals = intervals,
            requestedStartMs = audio.timelineEndMs,
            itemDurationMs = audio.trimmedDurationMs
        )
        val clone = audio.copy(
            id = UUID.randomUUID().toString(),
            startOffsetMs = startPos
        )
        _waveforms.value[audio.id]?.let { peaks ->
            _waveforms.update { it + (clone.id to peaks) }
        }
        commitProject(
            project.copy(audioTracks = project.audioTracks + clone).ensureTracksAndClamp(),
            activeAudioClipId = clone.id
        )
    }

    fun toggleAudioTrackMuted(id: String) {
        val project = _uiState.value.project ?: return
        val track = project.audioTracks.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(track.trackId)) return
        val nextMuted = !track.muted
        val restoredVol = if (!nextMuted && track.volume <= 0.01f) 0.85f else track.volume
        updateAudioTrack(id, recordUndo = true) { it.copy(muted = nextMuted, volume = restoredVol) }
    }

    fun deleteAudioTrack(id: String) {
        val project = _uiState.value.project ?: return
        val target = project.audioTracks.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(target.trackId)) return
        val updated = project.audioTracks.filterNot { it.id == id }
        val wasActive = _uiState.value.activeAudioClipId == id
        commitProject(
            project.copy(audioTracks = updated).ensureTracksAndClamp(),
            activeAudioClipId = if (wasActive) null else _uiState.value.activeAudioClipId
        )
        if (wasActive) {
            _uiState.update { it.copy(activeTool = EditorToolTab.TRIM) }
        }
    }

    fun addTrack(type: EditorTrackType) {
        val project = _uiState.value.project ?: return
        val existingOfType = project.tracks.filter { it.type == type }
        val nextOrder = (existingOfType.maxOfOrNull { it.orderIndex } ?: 0) + 1
        val nextNum = existingOfType.size + 1
        val newTrack = EditorTrack(
            id = "track_${type.shortPrefix.lowercase(Locale.US)}_${UUID.randomUUID().toString().take(6)}",
            type = type,
            name = "${type.shortPrefix}$nextNum",
            orderIndex = nextOrder
        )
        commitProject(project.copy(tracks = project.tracks + newTrack).ensureTracksAndClamp())
        emit(EditorEvent.ShowMessage("Added ${type.label} track ${newTrack.name}"))
    }

    fun removeTrack(trackId: String) {
        val project = _uiState.value.project ?: return
        val target = project.tracks.firstOrNull { it.id == trackId } ?: return
        val sameType = project.tracks.filter { it.type == target.type }
        if (sameType.size <= 1) {
            emit(EditorEvent.ShowMessage("At least one ${target.type.label} track is required."))
            return
        }
        val remainingClips = project.clips.filterNot { it.trackId == trackId }
        if (target.type == EditorTrackType.VIDEO && remainingClips.isEmpty()) {
            emit(EditorEvent.ShowMessage("A project needs at least one video or image clip."))
            return
        }
        val remainingTracks = project.tracks.filterNot { it.id == trackId }
        val remainingAudios = project.audioTracks.filterNot { it.trackId == trackId }
        val remainingTexts = project.textOverlays.filterNot { it.trackId == trackId }
        commitProject(
            project.copy(
                tracks = remainingTracks,
                clips = remainingClips,
                audioTracks = remainingAudios,
                textOverlays = remainingTexts
            ).ensureTracksAndClamp()
        )
    }

    fun toggleTrackVisibility(trackId: String) {
        val project = _uiState.value.project ?: return
        val updated = project.tracks.map { tr ->
            if (tr.id == trackId) tr.copy(visible = !tr.visible) else tr
        }
        commitProject(project.copy(tracks = updated))
    }

    fun toggleTrackMute(trackId: String) {
        val project = _uiState.value.project ?: return
        val updated = project.tracks.map { tr ->
            if (tr.id == trackId) tr.copy(muted = !tr.muted) else tr
        }
        commitProject(project.copy(tracks = updated))
    }

    fun toggleTrackLock(trackId: String) {
        val project = _uiState.value.project ?: return
        val updated = project.tracks.map { tr ->
            if (tr.id == trackId) tr.copy(locked = !tr.locked) else tr
        }
        commitProject(project.copy(tracks = updated))
    }

    fun openExportSheet() {
        flushContinuousEditIfNeeded()
        _uiState.update {
            val cleanState = if (it.exportState is EditorExportState.Rendering) it.exportState else EditorExportState.Idle
            it.copy(showExportSheet = true, isPlaying = false, exportState = cleanState)
        }
    }

    fun dismissExportSheet() {
        if (_uiState.value.exportState is EditorExportState.Rendering) return
        _uiState.update { it.copy(showExportSheet = false, exportState = EditorExportState.Idle) }
    }

    fun updateExportSettings(transform: (EditorExportSettings) -> EditorExportSettings) {
        _uiState.update { it.copy(exportSettings = transform(it.exportSettings)) }
    }

    fun startExport() {
        val project = _uiState.value.project ?: return
        val settings = _uiState.value.exportSettings
        if (exportJob?.isActive == true) return

        exportJob = viewModelScope.launch {
            EditorStorage.saveDraft(getApplication(), project)
            lastSavedProject = project
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    hasUnsavedChanges = false,
                    exportState = EditorExportState.Rendering(0.02f, "Starting render…")
                )
            }

            val result = EditorExporter.exportProject(
                context = getApplication(),
                project = project,
                settings = settings,
                onSessionCreated = { id -> activeExportSessionId = id },
                onProgress = { pct, stage ->
                    _uiState.update {
                        it.copy(exportState = EditorExportState.Rendering(pct, stage))
                    }
                }
            )
            activeExportSessionId = null

            when {
                result.succeeded && result.outputUri != null -> {
                    emit(EditorEvent.ExportCompletedRefreshExplorer)
                    _uiState.update {
                        it.copy(
                            exportState = EditorExportState.Completed(
                                outputUri = result.outputUri,
                                displayName = result.displayName,
                                destinationLabel = result.destinationLabel,
                                metadataStripped = settings.stripMetadata
                            )
                        )
                    }
                }

                result.cancelled -> {
                    _uiState.update { it.copy(exportState = EditorExportState.Idle) }
                    emit(EditorEvent.ShowMessage("Export cancelled"))
                }

                else -> {
                    _uiState.update {
                        it.copy(
                            exportState = EditorExportState.Failed(
                                result.errorMessage ?: "Export failed."
                            )
                        )
                    }
                }
            }
        }
    }

    fun cancelExport() {
        EditorExporter.cancel(activeExportSessionId)
        exportJob?.cancel()
        activeExportSessionId = null
        _uiState.update { it.copy(exportState = EditorExportState.Idle) }
    }

    fun resetExportState() {
        _uiState.update { it.copy(exportState = EditorExportState.Idle) }
    }

    private fun updateClipById(
        clipId: String,
        recordUndo: Boolean,
        transform: (EditorClip) -> EditorClip
    ) {
        val project = _uiState.value.project ?: return
        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }
        val updated = project.clips.map { if (it.id == clipId) transform(it) else it }
        val newProj = project.copy(clips = updated, updatedAtMs = System.currentTimeMillis()).ensureTracksAndClamp()
        if (recordUndo) {
            commitProject(newProj, activeClipId = clipId)
        } else {
            _uiState.update {
                it.copy(
                    project = newProj,
                    playheadMs = it.playheadMs.coerceIn(0L, newProj.totalDurationMs),
                    hasUnsavedChanges = newProj != lastSavedProject
                )
            }
        }
    }

    private fun commitProject(
        updated: EditorProject,
        activeClipId: String? = _uiState.value.activeClipId,
        activeAudioClipId: String? = _uiState.value.activeAudioClipId,
        activeTextId: String? = _uiState.value.activeTextId
    ) {
        continuousEditBaseline = null
        val current = _uiState.value.project
        if (current != null) pushUndoSnapshot(current)
        val stamped = updated.ensureTracksAndClamp().copy(updatedAtMs = System.currentTimeMillis())
        _uiState.update {
            val safeActive = stamped.clips.firstOrNull { c -> c.id == activeClipId }?.id
                ?: stamped.clips.firstOrNull()?.id
            val safeAudio = stamped.audioTracks.firstOrNull { a -> a.id == activeAudioClipId }?.id
            val safeText = stamped.textOverlays.firstOrNull { t -> t.id == activeTextId }?.id
            it.copy(
                project = stamped,
                activeClipId = safeActive,
                activeAudioClipId = safeAudio,
                activeTextId = safeText,
                playheadMs = it.playheadMs.coerceIn(0L, stamped.totalDurationMs),
                hasUnsavedChanges = stamped != lastSavedProject,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    private fun pushUndoSnapshot(snapshot: EditorProject) {
        undoStack.addLast(snapshot)
        while (undoStack.size > maxHistory) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun findBestAudioTrackForRange(project: EditorProject, startMs: Long, durationMs: Long): String {
        val candidates = project.audioTimelineTracks
        val free = candidates.firstOrNull { tr ->
            project.audioTracks
                .filter { it.trackId == tr.id }
                .none { existing ->
                    startMs < existing.timelineEndMs && (startMs + durationMs) > existing.startOffsetMs
                }
        }
        return free?.id ?: candidates.firstOrNull()?.id ?: EditorAudioTrack.DEFAULT_AUDIO_TRACK_ID
    }

    private fun loadClipVisuals(clip: EditorClip) {
        viewModelScope.launch {
            if (!_filmstrips.value.containsKey(clip.id)) {
                val existingFromSameSource = _uiState.value.project?.clips
                    ?.firstOrNull { it.id != clip.id && it.cachePath == clip.cachePath }
                    ?.let { _filmstrips.value[it.id] }
                val frames = existingFromSameSource ?: if (clip.isImage) {
                    EditorStorage.extractImageThumb(clip.cachePath)
                } else {
                    EditorStorage.extractFilmstrip(
                        videoPath = clip.cachePath,
                        durationMs = clip.sourceDurationMs,
                        frameCount = 8
                    )
                }
                if (frames.isNotEmpty()) {
                    _filmstrips.update { it + (clip.id to frames) }
                }
            }
            if (clip.hasAudio && !clip.isImage && !_waveforms.value.containsKey(clip.id)) {
                val existingPeaks = _uiState.value.project?.clips
                    ?.firstOrNull { it.id != clip.id && it.cachePath == clip.cachePath }
                    ?.let { _waveforms.value[it.id] }
                val peaks = existingPeaks ?: EditorStorage.extractWaveformPeaks(
                    filePath = clip.cachePath,
                    bucketCount = 48,
                    fallbackDurationMs = clip.sourceDurationMs
                )
                if (peaks.isNotEmpty()) {
                    _waveforms.update { it + (clip.id to peaks) }
                }
            }
        }
    }

    private fun loadAudioWaveform(trackId: String, filePath: String, durationMs: Long) {
        viewModelScope.launch {
            val peaks = EditorStorage.extractWaveformPeaks(
                filePath = filePath,
                bucketCount = 64,
                fallbackDurationMs = durationMs
            )
            if (peaks.isNotEmpty()) {
                _waveforms.update { it + (trackId to peaks) }
            }
        }
    }

    private fun isImageMedia(app: Application, uri: Uri, displayName: String, cachedFile: File): Boolean {
        val mime = runCatching { app.contentResolver.getType(uri) }.getOrNull().orEmpty()
        if (mime.startsWith("image/", ignoreCase = true)) return true
        val ext = displayName.substringAfterLast('.', cachedFile.extension).lowercase(Locale.US)
        return ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif")
    }

    private suspend fun readImageBounds(path: String): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) opts.outWidth to opts.outHeight else null
        }.getOrNull()
    }

    private data class VideoMeta(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val fps: Float,
        val hasAudio: Boolean
    )

    private suspend fun readVideoMetadata(path: String): VideoMeta? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (dur <= 0L || rawW <= 0 || rawH <= 0) return@withContext null

            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)?.equals("yes", true) ?: false
            val captureFps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
                ?: readVideoFpsFallback(path)
            if (rot == 90 || rot == 270) {
                VideoMeta(dur, rawH, rawW, captureFps, hasAudio)
            } else {
                VideoMeta(dur, rawW, rawH, captureFps, hasAudio)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readVideoFpsFallback(path: String): Float {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(path)
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && f.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                    return f.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat().coerceIn(15f, 120f)
                }
            }
            30f
        } catch (_: Throwable) {
            30f
        } finally {
            runCatching { extractor.release() }
        }
    }

    private suspend fun readAudioDurationMs(path: String): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L
        } catch (_: Throwable) {
            5000L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun copyAudioToCache(context: Application, uri: Uri, displayName: String): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "editor_audio").apply { mkdirs() }
            val ext = displayName.substringAfterLast('.', "m4a").lowercase().take(5).ifBlank { "m4a" }
            val target = File(dir, "aud_${UUID.randomUUID().toString().take(8)}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: error("Unable to open selected audio file.")
            target
        }

    companion object {
        /**
         * Places an item of [itemDurationMs] near [requestedStartMs] on a track without overlapping
         * existing [intervals] and without shifting unrelated items.
         */
        fun resolveNonOverlappingStart(
            intervals: List<Pair<Long, Long>>,
            requestedStartMs: Long,
            itemDurationMs: Long
        ): Long {
            val safeReq = requestedStartMs.coerceAtLeast(0L)
            val dur = itemDurationMs.coerceAtLeast(250L)
            if (intervals.isEmpty()) return safeReq

            val sorted = intervals.sortedBy { it.first }
            fun overlapsAny(candidateStart: Long): Boolean {
                val candidateEnd = candidateStart + dur
                return sorted.any { (s, e) -> candidateStart < e && candidateEnd > s }
            }

            if (!overlapsAny(safeReq)) return safeReq

            // Collect valid non-overlapping candidate start anchors adjacent to neighbors or in gaps
            val candidates = mutableListOf<Long>()
            // 0L if it fits before first interval
            if (sorted.first().first >= dur) candidates += 0L
            for (i in sorted.indices) {
                val (s, e) = sorted[i]
                // Place right before interval i (ending at s)
                val beforeStart = s - dur
                if (beforeStart >= 0L && !overlapsAny(beforeStart)) {
                    candidates += beforeStart
                }
                // Place right after interval i (starting at e)
                if (!overlapsAny(e)) {
                    candidates += e
                }
            }
            return candidates.minByOrNull { abs(it - safeReq) }
                ?: sorted.maxOf { it.second }
        }
    }
}
