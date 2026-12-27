package com.example.ui

import android.app.Application
import android.graphics.Bitmap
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

    private val _event = MutableStateFlow<EditorEvent?>(null)
    val event: StateFlow<EditorEvent?> = _event.asStateFlow()

    private val undoStack = ArrayDeque<EditorProject>()
    private val redoStack = ArrayDeque<EditorProject>()
    private val maxHistory = 30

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
            val summaries = EditorStorage.loadDraftSummaries(getApplication())
            _uiState.update { it.copy(savedDrafts = summaries) }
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
                    val cached = FileHelper.copyUriToCache(app, uri, displayName)
                    val meta = readVideoMetadata(cached.absolutePath)
                    EditorClip(
                        sourceUriString = uri.toString(),
                        cachePath = cached.absolutePath,
                        displayName = displayName,
                        sourceDurationMs = meta.durationMs.coerceAtLeast(500L),
                        trimStartMs = 0L,
                        trimEndMs = meta.durationMs.coerceAtLeast(500L),
                        width = meta.width.coerceAtLeast(320),
                        height = meta.height.coerceAtLeast(240),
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
                val baseTitle = imported.first().displayName
                    .substringBeforeLast('.')
                    .take(28)
                    .ifBlank { "Untitled Edit" }
                EditorProject(
                    title = baseTitle,
                    clips = imported
                )
            } else {
                pushUndoSnapshot(existing)
                existing.copy(
                    updatedAtMs = System.currentTimeMillis(),
                    clips = existing.clips + imported
                )
            }

            _uiState.update {
                it.copy(
                    project = updatedProject,
                    activeClipId = imported.first().id,
                    isLoadingMedia = false,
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
                EditorAudioTrack(
                    sourceUriString = uri.toString(),
                    cachePath = cached.absolutePath,
                    displayName = name,
                    durationMs = durationMs,
                    startOffsetMs = _uiState.value.playheadMs.coerceAtLeast(0L)
                )
            }.onSuccess { track ->
                commitProject(current.copy(audioTracks = current.audioTracks + track))
                loadAudioWaveform(track.id, track.cachePath)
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
            )
            undoStack.clear()
            redoStack.clear()
            _uiState.update {
                it.copy(
                    project = sanitized,
                    activeClipId = validClips.firstOrNull()?.id,
                    activeTextId = sanitized.textOverlays.firstOrNull()?.id,
                    playheadMs = 0L,
                    isPlaying = false,
                    isLoadingMedia = false,
                    canUndo = false,
                    canRedo = false,
                    exportState = EditorExportState.Idle
                )
            }
            sanitized.clips.forEach { loadClipVisuals(it) }
            sanitized.audioTracks.forEach { loadAudioWaveform(it.id, it.cachePath) }
        }
    }

    fun saveDraft(showToast: Boolean = true) {
        val project = _uiState.value.project ?: return
        viewModelScope.launch {
            EditorStorage.saveDraft(getApplication(), project)
            refreshDrafts()
            if (showToast) {
                emit(EditorEvent.ShowMessage("Draft saved locally"))
            }
        }
    }

    fun deleteDraft(draftId: String) {
        viewModelScope.launch {
            EditorStorage.deleteDraft(getApplication(), draftId)
            refreshDrafts()
            emit(EditorEvent.ShowMessage("Draft removed"))
        }
    }

    fun closeProject() {
        val project = _uiState.value.project
        if (project != null && project.clips.isNotEmpty()) {
            viewModelScope.launch {
                EditorStorage.saveDraft(getApplication(), project)
                refreshDrafts()
            }
        }
        undoStack.clear()
        redoStack.clear()
        _uiState.update {
            it.copy(
                project = null,
                activeClipId = null,
                activeTextId = null,
                playheadMs = 0L,
                isPlaying = false,
                canUndo = false,
                canRedo = false,
                showExportSheet = false,
                exportState = EditorExportState.Idle
            )
        }
    }

    fun undo() {
        val current = _uiState.value.project ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(current)
        _uiState.update {
            val activeId = prev.clips.firstOrNull { c -> c.id == it.activeClipId }?.id
                ?: prev.clips.firstOrNull()?.id
            it.copy(
                project = prev,
                activeClipId = activeId,
                playheadMs = it.playheadMs.coerceIn(0L, prev.totalDurationMs),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        val current = _uiState.value.project ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(current)
        _uiState.update {
            val activeId = next.clips.firstOrNull { c -> c.id == it.activeClipId }?.id
                ?: next.clips.firstOrNull()?.id
            it.copy(
                project = next,
                activeClipId = activeId,
                playheadMs = it.playheadMs.coerceIn(0L, next.totalDurationMs),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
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
        _uiState.update { it.copy(timelineZoomPxPerSec = pxPerSec.coerceIn(24f, 140f)) }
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

    fun trimActiveClip(newStartMs: Long, newEndMs: Long, recordUndo: Boolean = true) {
        val clip = _uiState.value.activeClip ?: return
        val clampedStart = newStartMs.coerceIn(0L, (clip.sourceDurationMs - 250L).coerceAtLeast(0L))
        val clampedEnd = newEndMs.coerceIn(clampedStart + 250L, clip.sourceDurationMs)
        updateClipById(clip.id, recordUndo) {
            it.copy(trimStartMs = clampedStart, trimEndMs = clampedEnd)
        }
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
        val updatedClips = project.clips.toMutableList().apply {
            removeAt(idx)
            add(idx, firstPart)
            add(idx + 1, secondPart)
        }
        commitProject(project.copy(clips = updatedClips), activeClipId = secondPart.id)
        loadClipVisuals(secondPart)
    }

    fun duplicateActiveClip() {
        val project = _uiState.value.project ?: return
        val active = _uiState.value.activeClip ?: return
        val idx = project.clips.indexOfFirst { it.id == active.id }
        if (idx < 0) return
        val clone = active.copy(id = UUID.randomUUID().toString())
        val updatedClips = project.clips.toMutableList().apply {
            add(idx + 1, clone)
        }
        commitProject(project.copy(clips = updatedClips), activeClipId = clone.id)
        loadClipVisuals(clone)
    }

    fun deleteActiveClip() {
        val project = _uiState.value.project ?: return
        if (project.clips.size <= 1) {
            emit(EditorEvent.ShowMessage("A project needs at least one clip."))
            return
        }
        val active = _uiState.value.activeClip ?: return
        val idx = project.clips.indexOfFirst { it.id == active.id }
        val updatedClips = project.clips.filterNot { it.id == active.id }
        val nextActive = updatedClips.getOrNull(idx.coerceAtMost(updatedClips.lastIndex))?.id
        commitProject(project.copy(clips = updatedClips), activeClipId = nextActive)
    }

    fun moveActiveClip(direction: Int) {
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

    fun setClipSpeed(speed: Float) {
        val active = _uiState.value.activeClip ?: return
        updateClipById(active.id, true) { it.copy(speed = speed.coerceIn(0.25f, 4f)) }
    }

    fun setClipVolume(volume: Float) {
        val active = _uiState.value.activeClip ?: return
        updateClipById(active.id, false) { it.copy(volume = volume.coerceIn(0f, 1.5f), muted = volume <= 0.001f) }
    }

    fun toggleClipMuted() {
        val active = _uiState.value.activeClip ?: return
        updateClipById(active.id, true) { it.copy(muted = !it.muted) }
    }

    fun setClipFades(fadeInMs: Long, fadeOutMs: Long) {
        val active = _uiState.value.activeClip ?: return
        val maxFade = (active.effectiveDurationMs / 2L).coerceAtLeast(0L)
        updateClipById(active.id, false) {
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

    fun setActiveOpacity(opacity: Float) {
        val active = _uiState.value.activeClip ?: return
        updateClipById(active.id, false) { it.copy(opacity = opacity.coerceIn(0.15f, 1f)) }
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
        val start = _uiState.value.playheadMs.coerceIn(0L, (project.totalDurationMs - 300L).coerceAtLeast(0L))
        val end = (start + 3000L).coerceAtMost(project.totalDurationMs.coerceAtLeast(start + 1000L))
        val overlay = EditorTextOverlay(
            text = clean,
            startMs = start,
            endMs = end
        )
        commitProject(project.copy(textOverlays = project.textOverlays + overlay))
        _uiState.update { it.copy(activeTextId = overlay.id) }
    }

    fun updateTextOverlay(id: String, recordUndo: Boolean = false, transform: (EditorTextOverlay) -> EditorTextOverlay) {
        val project = _uiState.value.project ?: return
        val updated = project.textOverlays.map { if (it.id == id) transform(it) else it }
        if (recordUndo) {
            commitProject(project.copy(textOverlays = updated))
        } else {
            _uiState.update { it.copy(project = project.copy(textOverlays = updated)) }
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

    fun updateAudioTrack(id: String, transform: (EditorAudioTrack) -> EditorAudioTrack) {
        val project = _uiState.value.project ?: return
        val updated = project.audioTracks.map { if (it.id == id) transform(it) else it }
        _uiState.update { it.copy(project = project.copy(audioTracks = updated)) }
    }

    fun deleteAudioTrack(id: String) {
        val project = _uiState.value.project ?: return
        commitProject(project.copy(audioTracks = project.audioTracks.filterNot { it.id == id }))
    }

    fun openExportSheet() {
        _uiState.update { it.copy(showExportSheet = true, isPlaying = false) }
    }

    fun dismissExportSheet() {
        if (_uiState.value.exportState is EditorExportState.Rendering) return
        _uiState.update { it.copy(showExportSheet = false) }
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
            _uiState.update {
                it.copy(
                    isPlaying = false,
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
                                handedOffToDismantle = settings.stripMetadataViaDismantle
                            )
                        )
                    }
                    if (settings.stripMetadataViaDismantle) {
                        _uiState.update { it.copy(showExportSheet = false) }
                        emit(EditorEvent.HandOffToDismantle(result.outputUri))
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
        val updated = project.clips.map { if (it.id == clipId) transform(it) else it }
        val newProj = project.copy(clips = updated, updatedAtMs = System.currentTimeMillis())
        if (recordUndo) {
            commitProject(newProj, activeClipId = clipId)
        } else {
            _uiState.update {
                it.copy(
                    project = newProj,
                    playheadMs = it.playheadMs.coerceIn(0L, newProj.totalDurationMs)
                )
            }
        }
    }

    private fun commitProject(updated: EditorProject, activeClipId: String? = _uiState.value.activeClipId) {
        val current = _uiState.value.project
        if (current != null) pushUndoSnapshot(current)
        _uiState.update {
            val safeActive = updated.clips.firstOrNull { c -> c.id == activeClipId }?.id
                ?: updated.clips.firstOrNull()?.id
            it.copy(
                project = updated.copy(updatedAtMs = System.currentTimeMillis()),
                activeClipId = safeActive,
                playheadMs = it.playheadMs.coerceIn(0L, updated.totalDurationMs),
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
                val peaks = EditorStorage.extractWaveformPeaks(clip.cachePath, bucketCount = 48)
                if (peaks.isNotEmpty()) {
                    _waveforms.update { it + (clip.id to peaks) }
                }
            }
        }
    }

    private fun loadAudioWaveform(trackId: String, filePath: String) {
        viewModelScope.launch {
            val peaks = EditorStorage.extractWaveformPeaks(filePath, bucketCount = 64)
            if (peaks.isNotEmpty()) {
                _waveforms.update { it + (trackId to peaks) }
            }
        }
    }

    private data class VideoMeta(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val hasAudio: Boolean
    )

    private suspend fun readVideoMetadata(path: String): VideoMeta = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 1000L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1920
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1080
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)?.equals("yes", true) ?: false
            if (rot == 90 || rot == 270) {
                VideoMeta(dur, rawH, rawW, hasAudio)
            } else {
                VideoMeta(dur, rawW, rawH, hasAudio)
            }
        } catch (_: Throwable) {
            VideoMeta(1000L, 1920, 1080, true)
        } finally {
            runCatching { retriever.release() }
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
