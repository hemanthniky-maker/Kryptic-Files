package com.example.ui

import android.app.Application
import android.graphics.Bitmap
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
import java.util.UUID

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

    /**
     * Captures the pre-drag project state during continuous slider/handle drags so
     * releasing the gesture records exactly one Undo entry.
     */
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

    fun openOrAddClips(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMedia = true) }
            val app = getApplication<Application>()
            val imported = mutableListOf<EditorClip>()

            for (uri in uris) {
                runCatching {
                    val displayName = FileHelper.queryDisplayName(app, uri)
                    val cached = FileHelper.copyUriToEditorCache(app, uri, displayName)
                    val meta = readVideoMetadata(cached.absolutePath)
                        ?: run {
                            runCatching { cached.delete() }
                            error("Unable to read valid video stream from $displayName.")
                        }
                    EditorClip(
                        sourceUriString = uri.toString(),
                        cachePath = cached.absolutePath,
                        displayName = displayName,
                        sourceDurationMs = meta.durationMs.coerceAtLeast(300L),
                        trimStartMs = 0L,
                        trimEndMs = meta.durationMs.coerceAtLeast(300L),
                        width = meta.width.coerceAtLeast(240),
                        height = meta.height.coerceAtLeast(240),
                        fps = meta.fps,
                        hasAudio = meta.hasAudio
                    )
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

            val existing = _uiState.value.project
            val updatedProject = if (existing == null) {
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
                )
            } else {
                flushContinuousEditIfNeeded()
                pushUndoSnapshot(existing)
                existing.copy(
                    updatedAtMs = System.currentTimeMillis(),
                    clips = existing.clips + imported
                ).clampTimingDependents()
            }

            _uiState.update {
                it.copy(
                    project = updatedProject,
                    activeClipId = imported.first().id,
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

    fun addAudioTrack(uri: Uri) {
        val current = _uiState.value.project ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMedia = true) }
            val app = getApplication<Application>()
            runCatching {
                val name = FileHelper.queryDisplayName(app, uri)
                val cached = copyAudioToCache(app, uri, name)
                val durationMs = readAudioDurationMs(cached.absolutePath).coerceAtLeast(500L)
                val total = current.totalDurationMs.coerceAtLeast(200L)
                EditorAudioTrack(
                    sourceUriString = uri.toString(),
                    cachePath = cached.absolutePath,
                    displayName = name,
                    durationMs = durationMs,
                    startOffsetMs = _uiState.value.playheadMs.coerceIn(0L, (total - 200L).coerceAtLeast(0L))
                )
            }.onSuccess { track ->
                commitProject(current.copy(audioTracks = current.audioTracks + track))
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
            ).clampTimingDependents()
            undoStack.clear()
            redoStack.clear()
            continuousEditBaseline = null
            lastSavedProject = sanitized
            _uiState.update {
                it.copy(
                    project = sanitized,
                    activeClipId = validClips.firstOrNull()?.id,
                    activeTextId = sanitized.textOverlays.firstOrNull()?.id,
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
            val activeId = prev.clips.firstOrNull { c -> c.id == it.activeClipId }?.id
                ?: prev.clips.firstOrNull()?.id
            val activeText = prev.textOverlays.firstOrNull { t -> t.id == it.activeTextId }?.id
            it.copy(
                project = prev,
                activeClipId = activeId,
                activeTextId = activeText,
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
            val activeId = next.clips.firstOrNull { c -> c.id == it.activeClipId }?.id
                ?: next.clips.firstOrNull()?.id
            val activeText = next.textOverlays.firstOrNull { t -> t.id == it.activeTextId }?.id
            it.copy(
                project = next,
                activeClipId = activeId,
                activeTextId = activeText,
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
        val range = project.clipRangeOnTimeline(clipId) ?: return
        _uiState.update {
            it.copy(
                activeClipId = clipId,
                playheadMs = it.playheadMs.coerceIn(range.first, (range.second - 1L).coerceAtLeast(range.first))
            )
        }
    }

    fun selectTextOverlay(textId: String?) {
        _uiState.update { it.copy(activeTextId = textId, activeTool = EditorToolTab.TEXT) }
    }

    fun setActiveTool(tool: EditorToolTab) {
        _uiState.update { it.copy(activeTool = tool) }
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

    fun trimClipById(clipId: String, newStartMs: Long, newEndMs: Long, recordUndo: Boolean) {
        val project = _uiState.value.project ?: return
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return
        val clampedStart = newStartMs.coerceIn(0L, (clip.sourceDurationMs - 250L).coerceAtLeast(0L))
        val clampedEnd = newEndMs.coerceIn(clampedStart + 250L, clip.sourceDurationMs)
        updateClipById(clipId, recordUndo) {
            it.copy(trimStartMs = clampedStart, trimEndMs = clampedEnd)
        }
    }

    fun splitAtPlayhead() {
        flushContinuousEditIfNeeded()
        val state = _uiState.value
        val project = state.project ?: return
        val pair = project.clipAtTimelineMs(state.playheadMs) ?: return
        val (clip, sourceSplitMs) = pair
        if (sourceSplitMs - clip.trimStartMs < 300L || clip.trimEndMs - sourceSplitMs < 300L) {
            emit(EditorEvent.ShowMessage("Move the playhead at least 0.3s inside the clip to split."))
            return
        }
        val idx = project.clips.indexOfFirst { it.id == clip.id }
        if (idx < 0) return

        val firstPart = clip.copy(trimEndMs = sourceSplitMs)
        val secondPart = clip.copy(
            id = UUID.randomUUID().toString(),
            trimStartMs = sourceSplitMs,
            trimEndMs = clip.trimEndMs
        )
        // Reuse already decoded visuals immediately instead of re-decoding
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
        commitProject(project.copy(clips = updatedClips).clampTimingDependents(), activeClipId = secondPart.id)
        loadClipVisuals(secondPart)
    }

    fun duplicateActiveClip() {
        flushContinuousEditIfNeeded()
        val project = _uiState.value.project ?: return
        val active = _uiState.value.activeClip ?: return
        val idx = project.clips.indexOfFirst { it.id == active.id }
        if (idx < 0) return
        val clone = active.copy(id = UUID.randomUUID().toString())
        _filmstrips.value[active.id]?.let { frames ->
            _filmstrips.update { it + (clone.id to frames) }
        }
        _waveforms.value[active.id]?.let { peaks ->
            _waveforms.update { it + (clone.id to peaks) }
        }
        val updatedClips = project.clips.toMutableList().apply {
            add(idx + 1, clone)
        }
        commitProject(project.copy(clips = updatedClips).clampTimingDependents(), activeClipId = clone.id)
        loadClipVisuals(clone)
    }

    fun deleteActiveClip() {
        flushContinuousEditIfNeeded()
        val project = _uiState.value.project ?: return
        if (project.clips.size <= 1) {
            emit(EditorEvent.ShowMessage("A project needs at least one clip."))
            return
        }
        val active = _uiState.value.activeClip ?: return
        val idx = project.clips.indexOfFirst { it.id == active.id }
        val updatedClips = project.clips.filterNot { it.id == active.id }
        val nextActive = updatedClips.getOrNull(idx.coerceAtMost(updatedClips.lastIndex))?.id
        commitProject(project.copy(clips = updatedClips).clampTimingDependents(), activeClipId = nextActive)
    }

    fun moveActiveClip(direction: Int) {
        flushContinuousEditIfNeeded()
        val project = _uiState.value.project ?: return
        val active = _uiState.value.activeClip ?: return
        val idx = project.clips.indexOfFirst { it.id == active.id }
        val target = idx + direction
        if (idx < 0 || target !in project.clips.indices) return
        val updated = project.clips.toMutableList().apply {
            val item = removeAt(idx)
            add(target, item)
        }
        commitProject(project.copy(clips = updated), activeClipId = active.id)
    }

    fun setClipSpeed(speed: Float, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        updateClipById(active.id, recordUndo) { it.copy(speed = speed.coerceIn(0.25f, 4f)) }
    }

    fun setClipVolume(volume: Float, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        updateClipById(active.id, recordUndo) {
            it.copy(volume = volume.coerceIn(0f, 1.5f), muted = volume <= 0.001f)
        }
    }

    fun toggleClipMuted() {
        val active = _uiState.value.activeClip ?: return
        val nextMuted = !active.muted
        val restoredVol = if (!nextMuted && active.volume <= 0.01f) 1f else active.volume
        updateClipById(active.id, true) { it.copy(muted = nextMuted, volume = restoredVol) }
    }

    fun setClipFades(fadeInMs: Long, fadeOutMs: Long, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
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
        updateClipById(active.id, true) { it.copy(rotationDeg = (it.rotationDeg + 90) % 360) }
    }

    fun toggleActiveFlipH() {
        val active = _uiState.value.activeClip ?: return
        updateClipById(active.id, true) { it.copy(flipH = !it.flipH) }
    }

    fun toggleActiveFlipV() {
        val active = _uiState.value.activeClip ?: return
        updateClipById(active.id, true) { it.copy(flipV = !it.flipV) }
    }

    fun setActiveOpacity(opacity: Float, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        updateClipById(active.id, recordUndo) { it.copy(opacity = opacity.coerceIn(0.15f, 1f)) }
    }

    fun updateActiveColorGrade(transform: (EditorColorGrade) -> EditorColorGrade, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        updateClipById(active.id, recordUndo) {
            it.copy(colorGrade = transform(it.colorGrade))
        }
    }

    fun applyColorPreset(preset: EditorColorGrade) {
        val active = _uiState.value.activeClip ?: return
        updateClipById(active.id, true) { it.copy(colorGrade = preset) }
    }

    fun addTextOverlay(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val project = _uiState.value.project ?: return
        val total = project.totalDurationMs.coerceAtLeast(300L)
        val start = _uiState.value.playheadMs.coerceIn(0L, (total - 300L).coerceAtLeast(0L))
        val end = (start + 3000L).coerceIn(start + 250L.coerceAtMost(total - start), total)
        val overlay = EditorTextOverlay(
            text = clean,
            startMs = start,
            endMs = end
        )
        commitProject(project.copy(textOverlays = project.textOverlays + overlay).clampTimingDependents())
        _uiState.update { it.copy(activeTextId = overlay.id) }
    }

    fun updateTextOverlay(id: String, recordUndo: Boolean = false, transform: (EditorTextOverlay) -> EditorTextOverlay) {
        val project = _uiState.value.project ?: return
        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }
        val updated = project.textOverlays.map { if (it.id == id) transform(it) else it }
        val newProj = project.copy(textOverlays = updated, updatedAtMs = System.currentTimeMillis()).clampTimingDependents()
        if (recordUndo) {
            commitProject(newProj)
        } else {
            _uiState.update {
                it.copy(
                    project = newProj,
                    hasUnsavedChanges = newProj != lastSavedProject
                )
            }
        }
    }

    fun deleteTextOverlay(id: String) {
        val project = _uiState.value.project ?: return
        val updated = project.textOverlays.filterNot { it.id == id }
        commitProject(project.copy(textOverlays = updated))
        _uiState.update {
            if (it.activeTextId == id) it.copy(activeTextId = updated.firstOrNull()?.id) else it
        }
    }

    fun updateAudioTrack(id: String, recordUndo: Boolean = false, transform: (EditorAudioTrack) -> EditorAudioTrack) {
        val project = _uiState.value.project ?: return
        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }
        val updated = project.audioTracks.map { if (it.id == id) transform(it) else it }
        val newProj = project.copy(audioTracks = updated, updatedAtMs = System.currentTimeMillis()).clampTimingDependents()
        if (recordUndo) {
            commitProject(newProj)
        } else {
            _uiState.update {
                it.copy(
                    project = newProj,
                    hasUnsavedChanges = newProj != lastSavedProject
                )
            }
        }
    }

    fun toggleAudioTrackMuted(id: String) {
        val project = _uiState.value.project ?: return
        val track = project.audioTracks.firstOrNull { it.id == id } ?: return
        val nextMuted = !track.muted
        val restoredVol = if (!nextMuted && track.volume <= 0.01f) 0.85f else track.volume
        updateAudioTrack(id, recordUndo = true) { it.copy(muted = nextMuted, volume = restoredVol) }
    }

    fun deleteAudioTrack(id: String) {
        val project = _uiState.value.project ?: return
        commitProject(project.copy(audioTracks = project.audioTracks.filterNot { it.id == id }))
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
        val newProj = project.copy(clips = updated, updatedAtMs = System.currentTimeMillis()).clampTimingDependents()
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

    private fun commitProject(updated: EditorProject, activeClipId: String? = _uiState.value.activeClipId) {
        continuousEditBaseline = null
        val current = _uiState.value.project
        if (current != null) pushUndoSnapshot(current)
        val stamped = updated.copy(updatedAtMs = System.currentTimeMillis())
        _uiState.update {
            val safeActive = stamped.clips.firstOrNull { c -> c.id == activeClipId }?.id
                ?: stamped.clips.firstOrNull()?.id
            it.copy(
                project = stamped,
                activeClipId = safeActive,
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

    private fun loadClipVisuals(clip: EditorClip) {
        viewModelScope.launch {
            if (!_filmstrips.value.containsKey(clip.id)) {
                val existingFromSameSource = _uiState.value.project?.clips
                    ?.firstOrNull { it.id != clip.id && it.cachePath == clip.cachePath }
                    ?.let { _filmstrips.value[it.id] }
                val frames = existingFromSameSource ?: EditorStorage.extractFilmstrip(
                    videoPath = clip.cachePath,
                    durationMs = clip.sourceDurationMs,
                    frameCount = 8
                )
                if (frames.isNotEmpty()) {
                    _filmstrips.update { it + (clip.id to frames) }
                }
            }
            if (clip.hasAudio && !_waveforms.value.containsKey(clip.id)) {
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
}
