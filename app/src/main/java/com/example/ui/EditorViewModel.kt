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
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.example.data.EditorExporter
import com.example.data.EditorStorage
import com.example.data.MediaProcessor
import com.example.data.SrtParser
import com.example.model.AspectRatioPreset
import com.example.model.EditorAudioTrack
import com.example.model.EditorClip
import com.example.model.EditorColorGrade
import com.example.model.EditorExportSettings
import com.example.model.EditorExportState
import com.example.model.EditorProject
import com.example.model.EditorSheetType
import com.example.model.EditorTextOverlay
import com.example.model.EditorToolTab
import com.example.model.EditorTrack
import com.example.model.EditorTrackType
import com.example.model.EditorTransitionType
import com.example.model.EditorUiState
import com.example.model.NewProjectConfig
import com.example.model.timelineItemKey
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

    fun setPendingNewProjectConfig(config: NewProjectConfig?) {
        _uiState.update { it.copy(pendingNewProjectConfig = config) }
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

            var workingTracks = (existing?.tracks ?: EditorProject.defaultTracks()).toMutableList()
            val vTracksSorted = workingTracks.filter { it.type == EditorTrackType.VIDEO }.sortedBy { it.orderIndex }
            val vIndex = vTracksSorted.indexOfFirst { it.id == resolvedTrackId }.coerceAtLeast(0)
            val aTracksSorted = workingTracks.filter { it.type == EditorTrackType.AUDIO }.sortedBy { it.orderIndex }
            val defaultPairedAudioTrackId = if (vIndex < aTracksSorted.size) {
                aTracksSorted[vIndex].id
            } else {
                val created = EditorTrack(
                    id = "track_a_${UUID.randomUUID().toString().take(6)}",
                    type = EditorTrackType.AUDIO,
                    name = "A${aTracksSorted.size + 1}",
                    orderIndex = (aTracksSorted.maxOfOrNull { it.orderIndex } ?: 0) + 1
                )
                workingTracks += created
                created.id
            }

            val existingAudioClips = (existing?.audioTracks ?: emptyList()).toMutableList()
            val imported = mutableListOf<EditorClip>()
            val importedAudios = mutableListOf<EditorAudioTrack>()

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
                        val lastError = StringBuilder()
                        val meta = readVideoMetadata(cached.absolutePath, lastError)
                            ?: run {
                                runCatching { cached.delete() }
                                val detail = lastError.toString().trim().takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
                                error("Unable to read valid video stream from $displayName$detail.")
                            }
                        val dur = meta.durationMs.coerceAtLeast(300L)
                        val linkId = if (meta.hasAudio) UUID.randomUUID().toString() else null
                        val videoClip = EditorClip(
                            trackId = resolvedTrackId,
                            timelineStartMs = cursorMs,
                            sourceUriString = uri.toString(),
                            cachePath = cached.absolutePath,
                            displayName = displayName,
                            isImage = false,
                            sourceDurationMs = dur,
                            trimStartMs = 0L,
                            trimEndMs = dur,
                            width = meta.width.coerceAtLeast(240),
                            height = meta.height.coerceAtLeast(240),
                            fps = meta.fps,
                            hasAudio = meta.hasAudio,
                            linkGroupId = linkId,
                            hasDetachedAudio = meta.hasAudio
                        )
                        if (meta.hasAudio && linkId != null) {
                            val clipStart = videoClip.timelineStartMs
                            val clipEnd = videoClip.timelineEndMs
                            val targetAudioId = chooseFreeOrCreateAudioTrack(
                                tracks = workingTracks,
                                existingAudios = existingAudioClips + importedAudios,
                                preferredTrackId = defaultPairedAudioTrackId,
                                startMs = clipStart,
                                endMs = clipEnd
                            )
                            val linkedAudio = EditorAudioTrack(
                                trackId = targetAudioId,
                                sourceUriString = uri.toString(),
                                cachePath = cached.absolutePath,
                                displayName = displayName,
                                durationMs = dur,
                                trimStartMs = 0L,
                                trimEndMs = dur,
                                startOffsetMs = clipStart,
                                volume = 1f,
                                muted = false,
                                linkGroupId = linkId
                            )
                            importedAudios += linkedAudio
                        }
                        videoClip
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
            val pending = _uiState.value.pendingNewProjectConfig
            val updatedProject = if (currentAfterImport == null) {
                undoStack.clear()
                redoStack.clear()
                continuousEditBaseline = null
                lastSavedProject = null
                val baseTitle = pending?.title?.trim()?.take(28)?.ifBlank { null }
                    ?: imported.first().displayName
                        .substringBeforeLast('.')
                        .take(28)
                        .ifBlank { "Untitled Edit" }
                EditorProject(
                    title = baseTitle,
                    aspectRatio = pending?.aspectRatio ?: AspectRatioPreset.ORIGINAL,
                    tracks = workingTracks,
                    clips = imported,
                    audioTracks = importedAudios
                ).ensureTracksAndClamp()
            } else {
                flushContinuousEditIfNeeded()
                pushUndoSnapshot(currentAfterImport)
                val mergedTracks = (currentAfterImport.tracks + workingTracks).distinctBy { it.id }
                currentAfterImport.copy(
                    updatedAtMs = System.currentTimeMillis(),
                    tracks = mergedTracks,
                    clips = currentAfterImport.clips + imported,
                    audioTracks = currentAfterImport.audioTracks + importedAudios
                ).ensureTracksAndClamp()
            }

            _uiState.update {
                it.copy(
                    project = updatedProject,
                    pendingNewProjectConfig = null,
                    exportSettings = if (currentAfterImport == null && pending != null) {
                        it.exportSettings.copy(resolution = pending.resolution)
                    } else it.exportSettings,
                    activeClipId = null,
                    activeAudioClipId = null,
                    activeTextId = null,
                    selectedTimelineKeys = emptySet(),
                    activeTool = if (currentAfterImport == null) null else it.activeTool,
                    activeSheet = if (currentAfterImport == null) null else it.activeSheet,
                    isToolSheetExpanded = if (currentAfterImport == null) false else it.isToolSheetExpanded,
                    isLoadingMedia = false,
                    hasUnsavedChanges = true,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }

            imported.forEach { clip -> loadClipVisuals(clip) }
            importedAudios.forEach { aud -> loadAudioWaveform(aud.id, aud.effectivePlaybackPath, aud.durationMs) }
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
                    activeClipId = null,
                    activeAudioClipId = track.id,
                    activeTextId = null,
                    selectedTimelineKeys = setOf(timelineItemKey(EditorTrackType.AUDIO, track.id))
                )
                _uiState.update {
                    it.copy(
                        activeTool = if (it.isToolSheetExpanded) EditorToolTab.AUDIO else null,
                        activeSheet = if (it.isToolSheetExpanded) EditorSheetType.AUDIO else null
                    )
                }
                loadAudioWaveform(track.id, track.effectivePlaybackPath, track.durationMs)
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
                    pendingNewProjectConfig = null,
                    activeClipId = null,
                    activeAudioClipId = null,
                    activeTextId = null,
                    selectedTimelineKeys = emptySet(),
                    activeTool = null,
                    activeSheet = null,
                    playheadMs = 0L,
                    isPlaying = false,
                    isLoadingMedia = false,
                    hasUnsavedChanges = false,
                    canUndo = false,
                    canRedo = false,
                    isToolSheetExpanded = false,
                    exportState = EditorExportState.Idle
                )
            }
            sanitized.clips.forEach { loadClipVisuals(it) }
            sanitized.audioTracks.forEach { loadAudioWaveform(it.id, it.effectivePlaybackPath, it.durationMs) }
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
                selectedTimelineKeys = emptySet(),
                activeTool = null,
                activeSheet = null,
                playheadMs = 0L,
                isPlaying = false,
                hasUnsavedChanges = false,
                canUndo = false,
                canRedo = false,
                isToolSheetExpanded = false,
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
            val activeClip = if (it.activeClipId != null) prev.clips.firstOrNull { c -> c.id == it.activeClipId } else null
            val activeAudio = if (it.activeAudioClipId != null) prev.audioTracks.firstOrNull { a -> a.id == it.activeAudioClipId }?.id else null
            val activeText = if (it.activeTextId != null) prev.textOverlays.firstOrNull { t -> t.id == it.activeTextId }?.id else null
            val hasVisualOrText = activeClip != null || activeText != null
            val hasAny = hasVisualOrText || activeAudio != null
            val safeTool = if (!it.isToolSheetExpanded || it.activeTool == null) {
                null
            } else {
                when (it.activeTool) {
                    EditorToolTab.EDIT -> if (hasAny) EditorToolTab.EDIT else null
                    EditorToolTab.TRANSFORM -> if (hasVisualOrText) EditorToolTab.TRANSFORM else null
                    EditorToolTab.STYLE -> if (hasVisualOrText) EditorToolTab.STYLE else null
                    EditorToolTab.TEXT -> EditorToolTab.TEXT
                    EditorToolTab.AUDIO -> EditorToolTab.AUDIO
                }
            }
            val safeSheet = if (!it.isToolSheetExpanded || it.activeSheet == null) {
                null
            } else {
                when (it.activeSheet) {
                    EditorSheetType.SPEED -> if (activeClip != null && !activeClip.isImage) it.activeSheet else null
                    EditorSheetType.DURATION -> if (activeClip != null && activeClip.isImage) it.activeSheet else null
                    EditorSheetType.COLOR,
                    EditorSheetType.TRANSFORM -> if (activeClip != null) it.activeSheet else null
                    EditorSheetType.AUDIO,
                    EditorSheetType.FADES -> if (activeClip != null || activeAudio != null) it.activeSheet else null
                    EditorSheetType.TRIM -> if ((activeClip != null && !activeClip.isImage) || activeAudio != null) it.activeSheet else null
                    EditorSheetType.TEXT_STYLE,
                    EditorSheetType.TEXT_TRANSFORM,
                    EditorSheetType.TEXT_TIMING -> if (activeText != null) it.activeSheet else null
                }
            }
            val keepExpanded = it.isToolSheetExpanded && (safeTool != null || safeSheet != null)
            val validKeys = pruneSelectedKeys(prev, it.selectedTimelineKeys)
            it.copy(
                project = prev,
                activeClipId = if (validKeys.size >= 2) null else activeClip?.id,
                activeAudioClipId = if (validKeys.size >= 2) null else activeAudio,
                activeTextId = if (validKeys.size >= 2) null else activeText,
                selectedTimelineKeys = validKeys,
                activeTool = if (keepExpanded && validKeys.size < 2) safeTool else null,
                activeSheet = if (keepExpanded && validKeys.size < 2) safeSheet else null,
                isToolSheetExpanded = keepExpanded && validKeys.size < 2,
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
            val activeClip = if (it.activeClipId != null) next.clips.firstOrNull { c -> c.id == it.activeClipId } else null
            val activeAudio = if (it.activeAudioClipId != null) next.audioTracks.firstOrNull { a -> a.id == it.activeAudioClipId }?.id else null
            val activeText = if (it.activeTextId != null) next.textOverlays.firstOrNull { t -> t.id == it.activeTextId }?.id else null
            val hasVisualOrText = activeClip != null || activeText != null
            val hasAny = hasVisualOrText || activeAudio != null
            val safeTool = if (!it.isToolSheetExpanded || it.activeTool == null) {
                null
            } else {
                when (it.activeTool) {
                    EditorToolTab.EDIT -> if (hasAny) EditorToolTab.EDIT else null
                    EditorToolTab.TRANSFORM -> if (hasVisualOrText) EditorToolTab.TRANSFORM else null
                    EditorToolTab.STYLE -> if (hasVisualOrText) EditorToolTab.STYLE else null
                    EditorToolTab.TEXT -> EditorToolTab.TEXT
                    EditorToolTab.AUDIO -> EditorToolTab.AUDIO
                }
            }
            val safeSheet = if (!it.isToolSheetExpanded || it.activeSheet == null) {
                null
            } else {
                when (it.activeSheet) {
                    EditorSheetType.SPEED -> if (activeClip != null && !activeClip.isImage) it.activeSheet else null
                    EditorSheetType.DURATION -> if (activeClip != null && activeClip.isImage) it.activeSheet else null
                    EditorSheetType.COLOR,
                    EditorSheetType.TRANSFORM -> if (activeClip != null) it.activeSheet else null
                    EditorSheetType.AUDIO,
                    EditorSheetType.FADES -> if (activeClip != null || activeAudio != null) it.activeSheet else null
                    EditorSheetType.TRIM -> if ((activeClip != null && !activeClip.isImage) || activeAudio != null) it.activeSheet else null
                    EditorSheetType.TEXT_STYLE,
                    EditorSheetType.TEXT_TRANSFORM,
                    EditorSheetType.TEXT_TIMING -> if (activeText != null) it.activeSheet else null
                }
            }
            val keepExpanded = it.isToolSheetExpanded && (safeTool != null || safeSheet != null)
            val validKeys = pruneSelectedKeys(next, it.selectedTimelineKeys)
            it.copy(
                project = next,
                activeClipId = if (validKeys.size >= 2) null else activeClip?.id,
                activeAudioClipId = if (validKeys.size >= 2) null else activeAudio,
                activeTextId = if (validKeys.size >= 2) null else activeText,
                selectedTimelineKeys = validKeys,
                activeTool = if (keepExpanded && validKeys.size < 2) safeTool else null,
                activeSheet = if (keepExpanded && validKeys.size < 2) safeSheet else null,
                isToolSheetExpanded = keepExpanded && validKeys.size < 2,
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
            val nextTool = if (!it.isToolSheetExpanded) {
                null
            } else if (it.activeTool == EditorToolTab.TEXT || it.activeTool == EditorToolTab.AUDIO) {
                EditorToolTab.EDIT
            } else {
                it.activeTool
            }
            val nextSheet = if (!it.isToolSheetExpanded) {
                null
            } else when (it.activeSheet) {
                EditorSheetType.COLOR,
                EditorSheetType.TRANSFORM,
                EditorSheetType.FADES,
                EditorSheetType.AUDIO -> it.activeSheet
                EditorSheetType.SPEED,
                EditorSheetType.TRIM -> if (!targetClip.isImage) it.activeSheet else EditorSheetType.DURATION
                EditorSheetType.DURATION -> if (targetClip.isImage) it.activeSheet else EditorSheetType.TRIM
                else -> null
            }
            val keepExpanded = it.isToolSheetExpanded && if (it.activeSheet != null) nextSheet != null else (nextSheet != null || nextTool != null)
            val nextPlayhead = if (it.playheadMs in range.first..range.second) {
                it.playheadMs
            } else {
                range.first
            }
            it.copy(
                activeClipId = clipId,
                activeAudioClipId = null,
                activeTextId = null,
                selectedTimelineKeys = setOf(timelineItemKey(EditorTrackType.VIDEO, clipId)),
                activeTool = if (keepExpanded) nextTool else null,
                activeSheet = if (keepExpanded) nextSheet else null,
                isToolSheetExpanded = keepExpanded,
                playheadMs = nextPlayhead
            )
        }
    }

    fun selectAudioClip(audioClipId: String?) {
        _uiState.update {
            val track = if (audioClipId != null) {
                it.project?.audioTracks?.firstOrNull { a -> a.id == audioClipId }
            } else null
            val nextTool = if (!it.isToolSheetExpanded) {
                null
            } else if (audioClipId != null) {
                when (it.activeTool) {
                    EditorToolTab.EDIT, EditorToolTab.AUDIO -> it.activeTool
                    else -> EditorToolTab.AUDIO
                }
            } else {
                if (it.activeTool == EditorToolTab.AUDIO) EditorToolTab.AUDIO else null
            }
            val nextSheet = if (!it.isToolSheetExpanded || audioClipId == null) {
                null
            } else when (it.activeSheet) {
                EditorSheetType.AUDIO,
                EditorSheetType.FADES,
                EditorSheetType.SPEED,
                EditorSheetType.TRIM -> it.activeSheet
                else -> null
            }
            val keepExpanded = it.isToolSheetExpanded && if (it.activeSheet != null) nextSheet != null else (nextSheet != null || nextTool != null)
            val resolvedClipId = if (audioClipId != null) null else it.activeClipId
            val nextKeys = when {
                audioClipId != null -> setOf(timelineItemKey(EditorTrackType.AUDIO, audioClipId))
                resolvedClipId != null -> setOf(timelineItemKey(EditorTrackType.VIDEO, resolvedClipId))
                else -> emptySet()
            }
            it.copy(
                activeClipId = resolvedClipId,
                activeAudioClipId = audioClipId,
                activeTextId = null,
                selectedTimelineKeys = nextKeys,
                activeTool = if (keepExpanded) nextTool else null,
                activeSheet = if (keepExpanded) nextSheet else null,
                isToolSheetExpanded = keepExpanded,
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
            val nextTool = if (!it.isToolSheetExpanded) {
                null
            } else if (textId != null) {
                when (it.activeTool) {
                    EditorToolTab.EDIT, EditorToolTab.TRANSFORM, EditorToolTab.STYLE, EditorToolTab.TEXT -> it.activeTool
                    else -> EditorToolTab.TEXT
                }
            } else {
                if (it.activeTool == EditorToolTab.TEXT) EditorToolTab.TEXT else null
            }
            val nextSheet = if (!it.isToolSheetExpanded || textId == null) {
                null
            } else when (it.activeSheet) {
                EditorSheetType.TEXT_STYLE,
                EditorSheetType.TEXT_TRANSFORM,
                EditorSheetType.TEXT_TIMING -> it.activeSheet
                else -> null
            }
            val keepExpanded = it.isToolSheetExpanded && if (it.activeSheet != null) nextSheet != null else (nextSheet != null || nextTool != null)
            val resolvedClipId = if (textId != null) null else it.activeClipId
            val nextKeys = when {
                textId != null -> setOf(timelineItemKey(EditorTrackType.TEXT, textId))
                resolvedClipId != null -> setOf(timelineItemKey(EditorTrackType.VIDEO, resolvedClipId))
                else -> emptySet()
            }
            it.copy(
                activeClipId = resolvedClipId,
                activeTextId = textId,
                activeAudioClipId = null,
                selectedTimelineKeys = nextKeys,
                activeTool = if (keepExpanded) nextTool else null,
                activeSheet = if (keepExpanded) nextSheet else null,
                isToolSheetExpanded = keepExpanded,
                playheadMs = if (ov != null && it.playheadMs !in ov.startMs..ov.endMs) {
                    ov.startMs
                } else {
                    it.playheadMs
                }
            )
        }
    }

    /**
     * Handles tapping a timeline item:
     * - Normal tap (`allowMultiSelect = false`) selects only that item (unless already in multi-select mode).
     * - When `allowMultiSelect = true` (e.g. a clip's contextual menu is open) OR 2+ items are already selected,
     *   tapping adds/toggles the item in the multi-selection set.
     */
    fun tapTimelineItem(type: EditorTrackType, id: String, allowMultiSelect: Boolean = false) {
        val project = _uiState.value.project ?: return
        val exists = when (type) {
            EditorTrackType.VIDEO -> project.clips.any { it.id == id }
            EditorTrackType.AUDIO -> project.audioTracks.any { it.id == id }
            EditorTrackType.TEXT -> project.textOverlays.any { it.id == id }
        }
        if (!exists) return

        val state = _uiState.value
        val inMultiSelect = allowMultiSelect || state.selectedTimelineKeys.size >= 2
        if (!inMultiSelect) {
            when (type) {
                EditorTrackType.VIDEO -> selectClip(id)
                EditorTrackType.AUDIO -> selectAudioClip(id)
                EditorTrackType.TEXT -> selectTextOverlay(id)
            }
            return
        }

        val baseKeys = state.selectedTimelineKeys.ifEmpty {
            buildSet {
                state.activeClipId?.let { add(timelineItemKey(EditorTrackType.VIDEO, it)) }
                state.activeAudioClipId?.let { add(timelineItemKey(EditorTrackType.AUDIO, it)) }
                state.activeTextId?.let { add(timelineItemKey(EditorTrackType.TEXT, it)) }
            }
        }
        val tappedKey = timelineItemKey(type, id)
        val nextKeys = if (tappedKey in baseKeys) baseKeys - tappedKey else baseKeys + tappedKey

        when (nextKeys.size) {
            0 -> clearSelection()
            1 -> {
                val remainingKey = nextKeys.first()
                when {
                    remainingKey.startsWith("video:") -> selectClip(remainingKey.removePrefix("video:"))
                    remainingKey.startsWith("audio:") -> selectAudioClip(remainingKey.removePrefix("audio:"))
                    remainingKey.startsWith("text:") -> selectTextOverlay(remainingKey.removePrefix("text:"))
                }
            }
            else -> {
                flushContinuousEditIfNeeded()
                _uiState.update {
                    it.copy(
                        activeClipId = null,
                        activeAudioClipId = null,
                        activeTextId = null,
                        selectedTimelineKeys = nextKeys,
                        activeTool = null,
                        activeSheet = null,
                        isToolSheetExpanded = false
                    )
                }
            }
        }
    }

    /**
     * Ensures a long-pressed clip is selected for its contextual menu WITHOUT toggling off
     * an existing multi-selection that already includes it.
     */
    fun ensureItemSelectedForMenu(type: EditorTrackType, id: String) {
        val state = _uiState.value
        val key = timelineItemKey(type, id)
        if (key in state.selectedTimelineKeys || state.isItemSelected(type, id)) {
            return
        }
        when (type) {
            EditorTrackType.VIDEO -> selectClip(id)
            EditorTrackType.AUDIO -> selectAudioClip(id)
            EditorTrackType.TEXT -> selectTextOverlay(id)
        }
    }

    fun deleteSelectedTimelineItems() {
        val state = _uiState.value
        if (state.selectedTimelineKeys.isEmpty()) return
        deleteTimelineItemsByKeys(state.selectedTimelineKeys)
    }

    private fun deleteTimelineItemsByKeys(keys: Set<String>) {
        flushContinuousEditIfNeeded()
        val project = _uiState.value.project ?: return
        val videoIdsToDelete = project.clips
            .filter { timelineItemKey(EditorTrackType.VIDEO, it.id) in keys && !project.isTrackLocked(it.trackId) }
            .map { it.id }
            .toMutableSet()
        val audioIdsToDelete = project.audioTracks
            .filter { timelineItemKey(EditorTrackType.AUDIO, it.id) in keys && !project.isTrackLocked(it.trackId) }
            .map { it.id }
            .toMutableSet()
        val textIdsToDelete = project.textOverlays
            .filter { timelineItemKey(EditorTrackType.TEXT, it.id) in keys && !project.isTrackLocked(it.trackId) }
            .map { it.id }
            .toSet()

        if (videoIdsToDelete.isEmpty() && audioIdsToDelete.isEmpty() && textIdsToDelete.isEmpty()) {
            notifyTrackLocked()
            return
        }

        var preservedLastVideo = false
        val remainingVideoCheck = project.clips.filterNot { it.id in videoIdsToDelete }
        if (remainingVideoCheck.isEmpty() && project.clips.isNotEmpty()) {
            if (audioIdsToDelete.isEmpty() && textIdsToDelete.isEmpty() && videoIdsToDelete.size == 1) {
                emit(EditorEvent.ShowMessage("A project needs at least one video or image clip."))
                return
            }
            val keeper = project.clips.first()
            videoIdsToDelete.remove(keeper.id)
            preservedLastVideo = true
        }

        val deletedLinkGroups = project.clips
            .filter { it.id in videoIdsToDelete }
            .mapNotNull { it.linkGroupId }
            .toSet()

        val remainingClips = project.clips.filterNot { it.id in videoIdsToDelete }
        val remainingAudios = project.audioTracks.filterNot { aud ->
            aud.id in audioIdsToDelete || (aud.linkGroupId != null && aud.linkGroupId in deletedLinkGroups)
        }
        val remainingTexts = project.textOverlays.filterNot { it.id in textIdsToDelete }

        val deletedCount = videoIdsToDelete.size + audioIdsToDelete.size + textIdsToDelete.size
        commitProject(
            project.copy(
                clips = remainingClips,
                audioTracks = remainingAudios,
                textOverlays = remainingTexts
            ).ensureTracksAndClamp(),
            activeClipId = null,
            activeAudioClipId = null,
            activeTextId = null,
            selectedTimelineKeys = emptySet()
        )
        _uiState.update { it.copy(activeTool = null, activeSheet = null, isToolSheetExpanded = false) }
        if (preservedLastVideo) {
            emit(EditorEvent.ShowMessage("Deleted $deletedCount item(s); kept 1 video clip"))
        } else {
            emit(EditorEvent.ShowMessage("Deleted $deletedCount clip(s)"))
        }
    }

    fun clearSelection() {
        flushContinuousEditIfNeeded()
        _uiState.update { state ->
            state.copy(
                activeClipId = null,
                activeAudioClipId = null,
                activeTextId = null,
                selectedTimelineKeys = emptySet(),
                activeTool = null,
                activeSheet = null,
                isToolSheetExpanded = false
            )
        }
    }

    fun clearSubSelection() {
        _uiState.update { state ->
            val keepTool = if (state.isToolSheetExpanded && state.activeClip != null &&
                state.activeTool != EditorToolTab.AUDIO && state.activeTool != EditorToolTab.TEXT
            ) {
                state.activeTool
            } else {
                null
            }
            val keepSheet = if (state.isToolSheetExpanded && state.activeClip != null &&
                state.activeSheet != EditorSheetType.TEXT_STYLE &&
                state.activeSheet != EditorSheetType.TEXT_TRANSFORM &&
                state.activeSheet != EditorSheetType.TEXT_TIMING
            ) {
                state.activeSheet
            } else {
                null
            }
            val keepExpanded = state.isToolSheetExpanded && (keepTool != null || keepSheet != null)
            val clipKey = state.activeClipId?.let { setOf(timelineItemKey(EditorTrackType.VIDEO, it)) } ?: emptySet()
            state.copy(
                activeAudioClipId = null,
                activeTextId = null,
                selectedTimelineKeys = clipKey,
                activeTool = if (keepExpanded) keepTool else null,
                activeSheet = if (keepExpanded) keepSheet else null,
                isToolSheetExpanded = keepExpanded
            )
        }
    }

    fun notifyTrackLocked() {
        emit(EditorEvent.ShowMessage("Track is locked — unlock it from the track header"))
    }

    fun openSheet(sheet: EditorSheetType) {
        val current = _uiState.value
        if (!current.isSheetEligible(sheet)) {
            emit(EditorEvent.ShowMessage("Select a matching clip on the timeline first"))
            return
        }
        val project = current.project
        val locked = when {
            current.activeClip != null -> project?.isTrackLocked(current.activeClip!!.trackId) == true
            current.activeAudioClip != null -> project?.isTrackLocked(current.activeAudioClip!!.trackId) == true
            current.activeText != null -> project?.isTrackLocked(current.activeText!!.trackId) == true
            else -> false
        }
        if (locked) {
            notifyTrackLocked()
            return
        }
        if (current.isToolSheetExpanded && current.activeSheet == sheet) {
            closeSheet()
            return
        }
        val mappedTool = when (sheet) {
            EditorSheetType.SPEED, EditorSheetType.DURATION, EditorSheetType.TRIM, EditorSheetType.FADES -> EditorToolTab.EDIT
            EditorSheetType.COLOR -> EditorToolTab.STYLE
            EditorSheetType.TRANSFORM -> EditorToolTab.TRANSFORM
            EditorSheetType.AUDIO -> EditorToolTab.AUDIO
            EditorSheetType.TEXT_STYLE, EditorSheetType.TEXT_TRANSFORM, EditorSheetType.TEXT_TIMING -> EditorToolTab.TEXT
        }
        _uiState.update { state ->
            state.copy(
                activeTool = mappedTool,
                activeSheet = sheet,
                isToolSheetExpanded = true
            )
        }
    }

    fun closeSheet() {
        flushContinuousEditIfNeeded()
        _uiState.update { it.copy(activeSheet = null, activeTool = null, isToolSheetExpanded = false) }
    }

    fun setActiveTool(tool: EditorToolTab) {
        val current = _uiState.value
        if (!current.isToolEligible(tool)) {
            val msg = when (tool) {
                EditorToolTab.EDIT -> "Select a clip on the timeline first"
                EditorToolTab.TRANSFORM -> "Select a video, photo, or text layer first"
                EditorToolTab.STYLE -> "Select a video, photo, or text layer first"
                else -> "Select a clip first"
            }
            emit(EditorEvent.ShowMessage(msg))
            return
        }
        if (current.isToolSheetExpanded && current.activeTool == tool) {
            closeSheet()
            return
        }
        val mappedSheet = when (tool) {
            EditorToolTab.EDIT -> when {
                current.activeClip != null && !current.activeClip!!.isImage -> EditorSheetType.TRIM
                current.activeClip != null && current.activeClip!!.isImage -> EditorSheetType.DURATION
                current.activeAudioClip != null -> EditorSheetType.TRIM
                current.activeText != null -> EditorSheetType.TEXT_TIMING
                else -> null
            }
            EditorToolTab.TRANSFORM -> when {
                current.activeText != null -> EditorSheetType.TEXT_TRANSFORM
                current.activeClip != null -> EditorSheetType.TRANSFORM
                else -> null
            }
            EditorToolTab.STYLE -> when {
                current.activeText != null -> EditorSheetType.TEXT_STYLE
                current.activeClip != null -> EditorSheetType.COLOR
                else -> null
            }
            EditorToolTab.TEXT -> if (current.activeText != null) EditorSheetType.TEXT_STYLE else null
            EditorToolTab.AUDIO -> if (current.activeAudioClip != null || current.activeClip != null) EditorSheetType.AUDIO else null
        }
        _uiState.update { state ->
            state.copy(
                activeTool = tool,
                activeSheet = mappedSheet,
                isToolSheetExpanded = true
            )
        }
    }

    fun setToolSheetExpanded(expanded: Boolean) {
        if (!expanded) {
            closeSheet()
            return
        }
        _uiState.update { state ->
            val validSheet = state.activeSheet?.takeIf { state.isSheetEligible(it) }
            val validTool = state.activeTool?.takeIf { state.isToolEligible(it) }
            val keep = validSheet != null || validTool != null
            state.copy(
                isToolSheetExpanded = keep,
                activeSheet = if (keep) validSheet else null,
                activeTool = if (keep) validTool else null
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
        _uiState.update { it.copy(timelineZoomPxPerSec = pxPerSec.coerceIn(1.5f, 2400f)) }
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
        val groupId = clip.linkGroupId
        val nextProject = project.copy(
            clips = project.clips.map { if (it.id == clipId) it.copy(trimStartMs = 0L, trimEndMs = allowedEnd) else it },
            audioTracks = if (groupId != null) {
                project.audioTracks.map { aud ->
                    if (aud.linkGroupId == groupId && !project.isTrackLocked(aud.trackId)) {
                        aud.copy(trimStartMs = 0L, trimEndMs = allowedEnd.coerceIn(250L, aud.durationMs))
                    } else aud
                }
            } else project.audioTracks
        )
        commitProject(nextProject, activeClipId = clipId)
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

        val finalTimelineStart = if (rightTrimming) clip.timelineStartMs else nextTimelineStart
        val groupId = clip.linkGroupId

        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }
        val updatedClips = project.clips.map {
            if (it.id == clipId) {
                it.copy(trimStartMs = finalSourceStart, trimEndMs = clampedEnd, timelineStartMs = finalTimelineStart)
            } else it
        }
        val updatedAudios = if (groupId != null) {
            project.audioTracks.map { aud ->
                if (aud.linkGroupId == groupId && !project.isTrackLocked(aud.trackId)) {
                    aud.copy(
                        trimStartMs = finalSourceStart.coerceIn(0L, (aud.durationMs - 250L).coerceAtLeast(0L)),
                        trimEndMs = clampedEnd.coerceIn(250L, aud.durationMs),
                        startOffsetMs = finalTimelineStart
                    )
                } else aud
            }
        } else project.audioTracks

        val nextProj = project.copy(
            clips = updatedClips,
            audioTracks = updatedAudios,
            updatedAtMs = System.currentTimeMillis()
        ).ensureTracksAndClamp()

        if (recordUndo) {
            commitProject(nextProj, activeClipId = clipId)
        } else {
            _uiState.update {
                it.copy(
                    project = nextProj,
                    playheadMs = it.playheadMs.coerceIn(0L, nextProj.totalDurationMs),
                    hasUnsavedChanges = nextProj != lastSavedProject
                )
            }
        }
    }

    /**
     * Moves a video/image clip freely in timeline space and/or onto another VIDEO track.
     * Moves any linked paired audio track in lockstep unless unlinked, and shifts any Option B
     * cross-track group members together while preserving each member's track & relative offsets.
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

        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }
        val linkId = clip.linkGroupId
        val updatedClips = project.clips.map {
            if (it.id == clipId) it.copy(trackId = targetTrack.id, timelineStartMs = resolvedStart) else it
        }
        val updatedAudios = if (linkId != null) {
            project.audioTracks.map { aud ->
                if (aud.linkGroupId == linkId && !project.isTrackLocked(aud.trackId)) {
                    val audIntervals = project.audioTracks
                        .filter { it.trackId == aud.trackId && it.id != aud.id }
                        .map { it.startOffsetMs to it.timelineEndMs }
                    val safeAudStart = resolveNonOverlappingStart(
                        intervals = audIntervals,
                        requestedStartMs = resolvedStart,
                        itemDurationMs = aud.trimmedDurationMs
                    )
                    aud.copy(startOffsetMs = safeAudStart)
                } else aud
            }
        } else project.audioTracks
        val nextProj = project.copy(
            clips = updatedClips,
            audioTracks = updatedAudios,
            updatedAtMs = System.currentTimeMillis()
        ).ensureTracksAndClamp()

        if (recordUndo) {
            val preserveMulti = _uiState.value.selectedTimelineKeys.size >= 2
            commitProject(
                nextProj,
                activeClipId = if (preserveMulti) null else clipId,
                selectedTimelineKeys = if (preserveMulti) _uiState.value.selectedTimelineKeys else null
            )
        } else {
            _uiState.update {
                it.copy(
                    project = nextProj,
                    playheadMs = it.playheadMs.coerceIn(0L, nextProj.totalDurationMs),
                    hasUnsavedChanges = nextProj != lastSavedProject
                )
            }
        }
    }

    fun splitAtPlayhead() {
        flushContinuousEditIfNeeded()
        val state = _uiState.value
        val project = state.project ?: return
        if (state.activeAudioClip != null) {
            splitAudioAtPlayhead()
            return
        }
        if (state.activeText != null) {
            splitTextAtPlayhead()
            return
        }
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

        val secondLinkId = if (clip.linkGroupId != null) UUID.randomUUID().toString() else null
        val firstPart = clip.copy(trimEndMs = sourceSplitMs)
        val secondTimelineStart = clip.timelineStartMs + firstPart.effectiveDurationMs
        val secondPart = if (clip.isImage) {
            val remainingDur = (clip.effectiveDurationMs - firstPart.effectiveDurationMs).coerceAtLeast(250L)
            clip.copy(
                id = UUID.randomUUID().toString(),
                timelineStartMs = secondTimelineStart,
                trimStartMs = 0L,
                trimEndMs = remainingDur,
                linkGroupId = secondLinkId
            )
        } else {
            clip.copy(
                id = UUID.randomUUID().toString(),
                timelineStartMs = secondTimelineStart,
                trimStartMs = sourceSplitMs,
                trimEndMs = clip.trimEndMs,
                linkGroupId = secondLinkId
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

        val updatedAudios = if (clip.linkGroupId != null && secondLinkId != null) {
            val resultAud = mutableListOf<EditorAudioTrack>()
            project.audioTracks.forEach { aud ->
                if (aud.linkGroupId == clip.linkGroupId &&
                    sourceSplitMs - aud.trimStartMs >= 260L &&
                    aud.trimEndMs - sourceSplitMs >= 260L
                ) {
                    val firstAud = aud.copy(trimEndMs = sourceSplitMs)
                    val secondAud = aud.copy(
                        id = UUID.randomUUID().toString(),
                        trimStartMs = sourceSplitMs,
                        startOffsetMs = secondTimelineStart,
                        linkGroupId = secondLinkId
                    )
                    _waveforms.value[aud.id]?.let { p -> _waveforms.update { it + (secondAud.id to p) } }
                    resultAud += firstAud
                    resultAud += secondAud
                } else {
                    resultAud += aud
                }
            }
            resultAud
        } else project.audioTracks

        commitProject(
            project.copy(clips = updatedClips, audioTracks = updatedAudios).ensureTracksAndClamp(),
            activeClipId = secondPart.id,
            activeAudioClipId = null,
            activeTextId = null,
            selectedTimelineKeys = setOf(timelineItemKey(EditorTrackType.VIDEO, secondPart.id))
        )
        loadClipVisuals(secondPart)
    }

    fun splitAudioAtPlayhead() {
        flushContinuousEditIfNeeded()
        val state = _uiState.value
        val project = state.project ?: return
        val audio = state.activeAudioClip?.takeIf {
            state.playheadMs >= it.startOffsetMs && state.playheadMs < it.timelineEndMs
        } ?: project.audioTracks.firstOrNull {
            !project.isTrackLocked(it.trackId) && state.playheadMs >= it.startOffsetMs && state.playheadMs < it.timelineEndMs
        } ?: return

        if (project.isTrackLocked(audio.trackId)) {
            emit(EditorEvent.ShowMessage("Track is locked."))
            return
        }
        val localEff = (state.playheadMs - audio.startOffsetMs).coerceIn(0L, audio.trimmedDurationMs)
        val speed = audio.speed.coerceIn(0.25f, 4f)
        val sourceSplitMs = audio.trimStartMs + (localEff * speed).toLong()
        if (sourceSplitMs - audio.trimStartMs < 260L || audio.trimEndMs - sourceSplitMs < 260L) {
            emit(EditorEvent.ShowMessage("Move playhead further inside the audio clip to split."))
            return
        }
        val idx = project.audioTracks.indexOfFirst { it.id == audio.id }
        if (idx < 0) return

        val firstEffDur = ((sourceSplitMs - audio.trimStartMs) / speed).toLong().coerceAtLeast(250L)
        val secondStartMs = audio.startOffsetMs + firstEffDur
        val secondEffDur = ((audio.trimEndMs - sourceSplitMs) / speed).toLong().coerceAtLeast(250L)

        // Unlink split halves safely so editing one half doesn't distort the video clip
        val firstPart = audio.copy(
            trimEndMs = sourceSplitMs,
            fadeOutMs = audio.fadeOutMs.coerceAtMost(firstEffDur / 2L),
            fadeInMs = audio.fadeInMs.coerceAtMost(firstEffDur / 2L),
            linkGroupId = null
        )
        val secondPart = audio.copy(
            id = UUID.randomUUID().toString(),
            trimStartMs = sourceSplitMs,
            trimEndMs = audio.trimEndMs,
            startOffsetMs = secondStartMs,
            fadeInMs = 0L,
            fadeOutMs = audio.fadeOutMs.coerceAtMost(secondEffDur / 2L),
            linkGroupId = null
        )
        _waveforms.value[audio.id]?.let { peaks ->
            _waveforms.update { it + (secondPart.id to peaks) }
        }
        val updatedAudios = project.audioTracks.toMutableList().apply {
            removeAt(idx)
            add(idx, firstPart)
            add(idx + 1, secondPart)
        }
        val unlinkedClips = if (audio.linkGroupId != null) {
            project.clips.map { if (it.linkGroupId == audio.linkGroupId) it.copy(linkGroupId = null) else it }
        } else project.clips

        commitProject(
            project.copy(clips = unlinkedClips, audioTracks = updatedAudios).ensureTracksAndClamp(),
            activeClipId = null,
            activeAudioClipId = secondPart.id,
            activeTextId = null,
            selectedTimelineKeys = setOf(timelineItemKey(EditorTrackType.AUDIO, secondPart.id))
        )
    }

    fun splitTextAtPlayhead() {
        flushContinuousEditIfNeeded()
        val state = _uiState.value
        val project = state.project ?: return
        val ov = state.activeText?.takeIf {
            state.playheadMs >= it.startMs && state.playheadMs < it.endMs
        } ?: project.textOverlays.firstOrNull {
            !project.isTrackLocked(it.trackId) && state.playheadMs >= it.startMs && state.playheadMs < it.endMs
        } ?: return

        if (project.isTrackLocked(ov.trackId)) {
            emit(EditorEvent.ShowMessage("Track is locked."))
            return
        }
        val splitMs = state.playheadMs
        if (splitMs - ov.startMs < 260L || ov.endMs - splitMs < 260L) {
            emit(EditorEvent.ShowMessage("Move playhead further inside the text clip to split."))
            return
        }
        val idx = project.textOverlays.indexOfFirst { it.id == ov.id }
        if (idx < 0) return

        val firstPart = ov.copy(endMs = splitMs)
        val secondPart = ov.copy(
            id = UUID.randomUUID().toString(),
            startMs = splitMs,
            endMs = ov.endMs
        )
        val updatedTexts = project.textOverlays.toMutableList().apply {
            removeAt(idx)
            add(idx, firstPart)
            add(idx + 1, secondPart)
        }
        commitProject(
            project.copy(textOverlays = updatedTexts).ensureTracksAndClamp(),
            activeClipId = null,
            activeAudioClipId = null,
            activeTextId = secondPart.id,
            selectedTimelineKeys = setOf(timelineItemKey(EditorTrackType.TEXT, secondPart.id))
        )
    }

    fun setAudioSpeed(speed: Float, recordUndo: Boolean = false) {
        val active = _uiState.value.activeAudioClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        val clamped = speed.coerceIn(0.25f, 4f)
        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }
        val groupId = active.linkGroupId
        val updatedAudios = project.audioTracks.map {
            if (it.id == active.id) it.copy(speed = clamped) else it
        }
        val updatedClips = if (groupId != null) {
            project.clips.map { c ->
                if (c.linkGroupId == groupId && !c.isImage && !project.isTrackLocked(c.trackId)) {
                    c.copy(speed = clamped)
                } else c
            }
        } else project.clips
        val nextProj = project.copy(
            clips = updatedClips,
            audioTracks = updatedAudios,
            updatedAtMs = System.currentTimeMillis()
        ).ensureTracksAndClamp()
        if (recordUndo) {
            commitProject(nextProj, activeClipId = null, activeAudioClipId = active.id)
        } else {
            _uiState.update {
                it.copy(
                    project = nextProj,
                    playheadMs = it.playheadMs.coerceIn(0L, nextProj.totalDurationMs),
                    hasUnsavedChanges = nextProj != lastSavedProject
                )
            }
        }
    }

    fun setClipTransition(
        clipId: String,
        type: EditorTransitionType,
        durationMs: Long,
        applyToAll: Boolean = false
    ) {
        val project = _uiState.value.project ?: return
        val target = project.clips.firstOrNull { it.id == clipId } ?: return
        if (project.isTrackLocked(target.trackId)) return
        val safeDur = durationMs.coerceIn(200L, 1_500L)
        val updated = if (applyToAll) {
            val byTrack = project.clips.groupBy { it.trackId }
            project.clips.map { c ->
                if (project.isTrackLocked(c.trackId)) return@map c
                val sorted = byTrack[c.trackId].orEmpty().sortedBy { it.timelineStartMs }
                val idx = sorted.indexOfFirst { it.id == c.id }
                val prev = if (idx > 0) sorted[idx - 1] else null
                val isFlush = prev != null && abs(c.timelineStartMs - prev.timelineEndMs) <= 10L
                if (isFlush) {
                    val maxAllowed = minOf(prev.effectiveDurationMs / 2L, c.effectiveDurationMs / 2L).coerceAtLeast(200L)
                    c.copy(
                        transitionInType = type,
                        transitionInDurationMs = safeDur.coerceAtMost(maxAllowed)
                    )
                } else c
            }
        } else {
            val maxAllowed = (target.effectiveDurationMs / 2L).coerceAtLeast(200L)
            project.clips.map { c ->
                if (c.id == clipId) {
                    c.copy(
                        transitionInType = type,
                        transitionInDurationMs = safeDur.coerceAtMost(maxAllowed)
                    )
                } else c
            }
        }
        commitProject(project.copy(clips = updated).ensureTracksAndClamp(), activeClipId = _uiState.value.activeClipId)
    }

    fun closeGap(
        trackId: String,
        gapStartMs: Long,
        gapEndMs: Long,
        rippleAllTracks: Boolean = false
    ) {
        flushContinuousEditIfNeeded()
        val project = _uiState.value.project ?: return
        val gapMs = (gapEndMs - gapStartMs).coerceAtLeast(0L)
        if (gapMs <= 10L) return
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            emit(EditorEvent.ShowMessage("Track is locked."))
            return
        }

        val updatedClips: List<EditorClip>
        val updatedAudios: List<EditorAudioTrack>
        val updatedTexts: List<EditorTextOverlay>

        var skippedLockedTracks = 0
        if (rippleAllTracks) {
            skippedLockedTracks = project.tracks.count { it.locked }
            updatedClips = project.clips.map { c ->
                if (project.isTrackLocked(c.trackId)) {
                    c
                } else when {
                    c.timelineStartMs >= gapEndMs - 10L -> {
                        c.copy(timelineStartMs = (c.timelineStartMs - gapMs).coerceAtLeast(0L))
                    }
                    c.timelineStartMs > gapStartMs -> {
                        val overlap = (c.timelineStartMs - gapStartMs).coerceAtMost(gapMs)
                        c.copy(timelineStartMs = (c.timelineStartMs - overlap).coerceAtLeast(0L))
                    }
                    c.timelineStartMs <= gapStartMs && c.timelineEndMs > gapStartMs + 250L -> {
                        val overlapEff = minOf(gapEndMs, c.timelineEndMs) - gapStartMs
                        if (overlapEff > 10L) {
                            val shrinkSrc = if (c.isImage) overlapEff else (overlapEff * c.speed.coerceIn(0.25f, 4f)).toLong()
                            val nextTrimEnd = (c.trimEndMs - shrinkSrc).coerceAtLeast(c.trimStartMs + 250L)
                            c.copy(trimEndMs = nextTrimEnd)
                        } else c
                    }
                    else -> c
                }
            }
            updatedAudios = project.audioTracks.map { a ->
                if (project.isTrackLocked(a.trackId)) {
                    a
                } else when {
                    a.startOffsetMs >= gapEndMs - 10L -> {
                        a.copy(startOffsetMs = (a.startOffsetMs - gapMs).coerceAtLeast(0L))
                    }
                    a.startOffsetMs > gapStartMs -> {
                        val overlap = (a.startOffsetMs - gapStartMs).coerceAtMost(gapMs)
                        a.copy(startOffsetMs = (a.startOffsetMs - overlap).coerceAtLeast(0L))
                    }
                    a.startOffsetMs <= gapStartMs && a.timelineEndMs > gapStartMs + 250L -> {
                        val overlapEff = minOf(gapEndMs, a.timelineEndMs) - gapStartMs
                        if (overlapEff > 10L) {
                            val shrinkSrc = (overlapEff * a.speed.coerceIn(0.25f, 4f)).toLong()
                            val nextTrimEnd = (a.trimEndMs - shrinkSrc).coerceAtLeast(a.trimStartMs + 250L)
                            a.copy(trimEndMs = nextTrimEnd)
                        } else a
                    }
                    else -> a
                }
            }
            updatedTexts = project.textOverlays.map { t ->
                if (project.isTrackLocked(t.trackId)) {
                    t
                } else when {
                    t.startMs >= gapEndMs - 10L -> {
                        val shift = gapMs.coerceAtMost(t.startMs)
                        t.copy(startMs = t.startMs - shift, endMs = t.endMs - shift)
                    }
                    t.startMs > gapStartMs -> {
                        val shift = (t.startMs - gapStartMs).coerceAtMost(gapMs)
                        t.copy(startMs = t.startMs - shift, endMs = (t.endMs - shift).coerceAtLeast(t.startMs - shift + 250L))
                    }
                    t.startMs <= gapStartMs && t.endMs > gapStartMs + 250L -> {
                        val overlap = minOf(gapEndMs, t.endMs) - gapStartMs
                        t.copy(endMs = (t.endMs - overlap).coerceAtLeast(t.startMs + 250L))
                    }
                    else -> t
                }
            }
        } else {
            val shiftedLinkGroups = mutableSetOf<String>()
            updatedClips = when (track.type) {
                EditorTrackType.VIDEO -> project.clips.map { c ->
                    if (c.trackId == trackId && c.timelineStartMs >= gapEndMs - 10L) {
                        c.linkGroupId?.let { shiftedLinkGroups += it }
                        c.copy(timelineStartMs = (c.timelineStartMs - gapMs).coerceAtLeast(0L))
                    } else c
                }
                else -> project.clips
            }
            updatedAudios = when (track.type) {
                EditorTrackType.AUDIO -> project.audioTracks.map { a ->
                    if (a.trackId == trackId && a.startOffsetMs >= gapEndMs - 10L) {
                        a.copy(startOffsetMs = (a.startOffsetMs - gapMs).coerceAtLeast(0L))
                    } else a
                }
                EditorTrackType.VIDEO -> project.audioTracks.map { a ->
                    if (a.linkGroupId in shiftedLinkGroups && !project.isTrackLocked(a.trackId)) {
                        a.copy(startOffsetMs = (a.startOffsetMs - gapMs).coerceAtLeast(0L))
                    } else a
                }
                else -> project.audioTracks
            }
            updatedTexts = when (track.type) {
                EditorTrackType.TEXT -> project.textOverlays.map { t ->
                    if (t.trackId == trackId && t.startMs >= gapEndMs - 10L) {
                        val shift = gapMs.coerceAtMost(t.startMs)
                        t.copy(startMs = t.startMs - shift, endMs = t.endMs - shift)
                    } else t
                }
                else -> project.textOverlays
            }
        }
        commitProject(
            project.copy(
                clips = updatedClips,
                audioTracks = updatedAudios,
                textOverlays = updatedTexts
            ).ensureTracksAndClamp()
        )
        val msg = when {
            rippleAllTracks && skippedLockedTracks > 0 -> "Rippled unlocked tracks ($skippedLockedTracks locked skipped)"
            rippleAllTracks -> "Closed gap across all tracks"
            else -> "Closed gap"
        }
        emit(EditorEvent.ShowMessage(msg))
    }

    fun closeAllGaps(trackId: String) {
        flushContinuousEditIfNeeded()
        val project = _uiState.value.project ?: return
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            emit(EditorEvent.ShowMessage("Track is locked."))
            return
        }

        var closedCount = 0
        val updatedClips: List<EditorClip>
        val updatedAudios: List<EditorAudioTrack>
        val updatedTexts: List<EditorTextOverlay>

        when (track.type) {
            EditorTrackType.VIDEO -> {
                val sorted = project.clips.filter { it.trackId == trackId }.sortedBy { it.timelineStartMs }
                if (sorted.size < 2) return
                val newStarts = mutableMapOf<String, Long>()
                val linkedShift = mutableMapOf<String, Long>()
                var cursorMs = sorted.first().timelineStartMs
                sorted.forEach { clip ->
                    val gap = clip.timelineStartMs - cursorMs
                    if (gap > 10L) {
                        closedCount++
                        val nextStart = cursorMs
                        newStarts[clip.id] = nextStart
                        clip.linkGroupId?.let { linkedShift[it] = gap }
                        cursorMs = nextStart + clip.effectiveDurationMs
                    } else {
                        cursorMs = maxOf(cursorMs, clip.timelineEndMs)
                    }
                }
                if (closedCount == 0) {
                    emit(EditorEvent.ShowMessage("No gaps to close on ${track.name}"))
                    return
                }
                updatedClips = project.clips.map { c ->
                    newStarts[c.id]?.let { c.copy(timelineStartMs = it.coerceAtLeast(0L)) } ?: c
                }
                updatedAudios = project.audioTracks.map { a ->
                    val delta = a.linkGroupId?.let { linkedShift[it] }
                    if (delta != null && !project.isTrackLocked(a.trackId)) {
                        a.copy(startOffsetMs = (a.startOffsetMs - delta).coerceAtLeast(0L))
                    } else a
                }
                updatedTexts = project.textOverlays
            }
            EditorTrackType.AUDIO -> {
                val sorted = project.audioTracks.filter { it.trackId == trackId }.sortedBy { it.startOffsetMs }
                if (sorted.size < 2) return
                val newStarts = mutableMapOf<String, Long>()
                val linkedShift = mutableMapOf<String, Long>()
                var cursorMs = sorted.first().startOffsetMs
                sorted.forEach { aud ->
                    val gap = aud.startOffsetMs - cursorMs
                    if (gap > 10L) {
                        closedCount++
                        val nextStart = cursorMs
                        newStarts[aud.id] = nextStart
                        aud.linkGroupId?.let { linkedShift[it] = gap }
                        cursorMs = nextStart + aud.trimmedDurationMs
                    } else {
                        cursorMs = maxOf(cursorMs, aud.timelineEndMs)
                    }
                }
                if (closedCount == 0) {
                    emit(EditorEvent.ShowMessage("No gaps to close on ${track.name}"))
                    return
                }
                updatedAudios = project.audioTracks.map { a ->
                    newStarts[a.id]?.let { a.copy(startOffsetMs = it.coerceAtLeast(0L)) } ?: a
                }
                updatedClips = project.clips.map { c ->
                    val delta = c.linkGroupId?.let { linkedShift[it] }
                    if (delta != null && !project.isTrackLocked(c.trackId)) {
                        c.copy(timelineStartMs = (c.timelineStartMs - delta).coerceAtLeast(0L))
                    } else c
                }
                updatedTexts = project.textOverlays
            }
            EditorTrackType.TEXT -> {
                val sorted = project.textOverlays.filter { it.trackId == trackId }.sortedBy { it.startMs }
                if (sorted.size < 2) return
                val newStarts = mutableMapOf<String, Long>()
                var cursorMs = sorted.first().startMs
                sorted.forEach { ov ->
                    val gap = ov.startMs - cursorMs
                    if (gap > 10L) {
                        closedCount++
                        newStarts[ov.id] = cursorMs
                        cursorMs += ov.durationMs
                    } else {
                        cursorMs = maxOf(cursorMs, ov.endMs)
                    }
                }
                if (closedCount == 0) {
                    emit(EditorEvent.ShowMessage("No gaps to close on ${track.name}"))
                    return
                }
                updatedClips = project.clips
                updatedAudios = project.audioTracks
                updatedTexts = project.textOverlays.map { t ->
                    newStarts[t.id]?.let { ns ->
                        val dur = t.durationMs
                        t.copy(startMs = ns.coerceAtLeast(0L), endMs = ns.coerceAtLeast(0L) + dur)
                    } ?: t
                }
            }
        }

        commitProject(
            project.copy(
                clips = updatedClips,
                audioTracks = updatedAudios,
                textOverlays = updatedTexts
            ).ensureTracksAndClamp()
        )
        emit(EditorEvent.ShowMessage("Closed $closedCount gap${if (closedCount == 1) "" else "s"} on ${track.name}"))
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
        val cloneLinkId = if (active.linkGroupId != null) UUID.randomUUID().toString() else null
        val clone = active.copy(
            id = UUID.randomUUID().toString(),
            timelineStartMs = startPos,
            linkGroupId = cloneLinkId
        )
        val clonedAudio = if (active.linkGroupId != null && cloneLinkId != null) {
            project.audioTracks.firstOrNull { it.linkGroupId == active.linkGroupId }?.let { linked ->
                val audIntervals = project.audioTracks
                    .filter { it.trackId == linked.trackId }
                    .map { it.startOffsetMs to it.timelineEndMs }
                val audStart = resolveNonOverlappingStart(
                    intervals = audIntervals,
                    requestedStartMs = startPos,
                    itemDurationMs = linked.trimmedDurationMs
                )
                val audClone = linked.copy(
                    id = UUID.randomUUID().toString(),
                    startOffsetMs = audStart,
                    linkGroupId = cloneLinkId
                )
                _waveforms.value[linked.id]?.let { peaks ->
                    _waveforms.update { it + (audClone.id to peaks) }
                }
                audClone
            }
        } else null

        _filmstrips.value[active.id]?.let { frames ->
            _filmstrips.update { it + (clone.id to frames) }
        }
        _waveforms.value[active.id]?.let { peaks ->
            _waveforms.update { it + (clone.id to peaks) }
        }
        commitProject(
            project.copy(
                clips = project.clips + clone,
                audioTracks = if (clonedAudio != null) project.audioTracks + clonedAudio else project.audioTracks
            ).ensureTracksAndClamp(),
            activeClipId = clone.id,
            activeAudioClipId = null,
            activeTextId = null,
            selectedTimelineKeys = setOf(timelineItemKey(EditorTrackType.VIDEO, clone.id))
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
        val remainingAudios = if (active.linkGroupId != null) {
            project.audioTracks.filterNot { it.linkGroupId == active.linkGroupId }
        } else project.audioTracks
        val nextActive = remaining
            .sortedBy { abs(it.timelineStartMs - active.timelineStartMs) }
            .firstOrNull()?.id
        commitProject(
            project.copy(clips = remaining, audioTracks = remainingAudios).ensureTracksAndClamp(),
            activeClipId = nextActive,
            activeAudioClipId = null,
            activeTextId = null,
            selectedTimelineKeys = nextActive?.let { setOf(timelineItemKey(EditorTrackType.VIDEO, it)) } ?: emptySet()
        )
    }

    fun nudgeActiveTimelineItem(deltaMs: Long) {
        flushContinuousEditIfNeeded()
        val state = _uiState.value
        val project = state.project ?: return
        state.activeClip?.let { clip ->
            if (project.isTrackLocked(clip.trackId)) return
            moveClip(clip.id, clip.trackId, (clip.timelineStartMs + deltaMs).coerceAtLeast(0L), recordUndo = true)
            return
        }
        state.activeAudioClip?.let { audio ->
            if (project.isTrackLocked(audio.trackId)) return
            moveAudioClip(audio.id, audio.trackId, (audio.startOffsetMs + deltaMs).coerceAtLeast(0L), recordUndo = true)
            return
        }
        state.activeText?.let { text ->
            if (project.isTrackLocked(text.trackId)) return
            moveTextOverlay(text.id, text.trackId, (text.startMs + deltaMs).coerceAtLeast(0L), text.durationMs, recordUndo = true)
        }
    }

    fun moveActiveClip(direction: Int) {
        nudgeActiveTimelineItem(direction.toLong() * 100L)
    }

    fun setClipSpeed(speed: Float, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        if (active.isImage) return
        val clamped = speed.coerceIn(0.25f, 4f)
        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }
        val groupId = active.linkGroupId
        val updatedClips = project.clips.map { if (it.id == active.id) it.copy(speed = clamped) else it }
        val updatedAudios = if (groupId != null) {
            project.audioTracks.map { aud ->
                if (aud.linkGroupId == groupId) aud.copy(speed = clamped) else aud
            }
        } else project.audioTracks
        val nextProj = project.copy(
            clips = updatedClips,
            audioTracks = updatedAudios,
            updatedAtMs = System.currentTimeMillis()
        ).ensureTracksAndClamp()
        if (recordUndo) {
            commitProject(nextProj, activeClipId = active.id)
        } else {
            _uiState.update {
                it.copy(
                    project = nextProj,
                    playheadMs = it.playheadMs.coerceIn(0L, nextProj.totalDurationMs),
                    hasUnsavedChanges = nextProj != lastSavedProject
                )
            }
        }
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
        val safeVol = volume.coerceIn(0f, 1.5f)
        val isMute = safeVol <= 0.001f
        val groupId = active.linkGroupId
        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }
        val updatedClips = project.clips.map { if (it.id == active.id) it.copy(volume = safeVol, muted = isMute) else it }
        val updatedAudios = if (groupId != null) {
            project.audioTracks.map { aud -> if (aud.linkGroupId == groupId) aud.copy(volume = safeVol, muted = isMute) else aud }
        } else project.audioTracks
        val nextProj = project.copy(clips = updatedClips, audioTracks = updatedAudios, updatedAtMs = System.currentTimeMillis()).ensureTracksAndClamp()
        if (recordUndo) {
            commitProject(nextProj, activeClipId = active.id)
        } else {
            _uiState.update { it.copy(project = nextProj, hasUnsavedChanges = nextProj != lastSavedProject) }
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
        val groupId = active.linkGroupId
        commitProject(
            project.copy(
                clips = project.clips.map { if (it.id == clipId) it.copy(muted = nextMuted, volume = restoredVol) else it },
                audioTracks = if (groupId != null) {
                    project.audioTracks.map { aud -> if (aud.linkGroupId == groupId) aud.copy(muted = nextMuted, volume = restoredVol) else aud }
                } else project.audioTracks
            ),
            activeClipId = clipId
        )
    }

    fun unlinkClip(clipId: String) {
        val project = _uiState.value.project ?: return
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return
        val groupId = clip.linkGroupId ?: return
        commitProject(
            project.copy(
                clips = project.clips.map { if (it.linkGroupId == groupId) it.copy(linkGroupId = null) else it },
                audioTracks = project.audioTracks.map { if (it.linkGroupId == groupId) it.copy(linkGroupId = null) else it }
            ),
            activeClipId = clipId
        )
        emit(EditorEvent.ShowMessage("Unlinked audio from ${clip.displayName}"))
    }

    fun unlinkAudioClip(audioId: String) {
        val project = _uiState.value.project ?: return
        val audio = project.audioTracks.firstOrNull { it.id == audioId } ?: return
        val groupId = audio.linkGroupId ?: return
        commitProject(
            project.copy(
                clips = project.clips.map { if (it.linkGroupId == groupId) it.copy(linkGroupId = null) else it },
                audioTracks = project.audioTracks.map { if (it.linkGroupId == groupId) it.copy(linkGroupId = null) else it }
            ),
            activeClipId = null,
            activeAudioClipId = audioId
        )
        emit(EditorEvent.ShowMessage("Audio clip unlinked from video"))
    }

    fun toggleReverseActiveClip() {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (active.isImage || project.isTrackLocked(active.trackId)) return
        if (active.id in _uiState.value.reversingClipIds) return

        val cachedRev = active.reversedCachePath
        if (active.isReversed || (!cachedRev.isNullOrBlank() && File(cachedRev).exists())) {
            val nextRev = !active.isReversed
            val newTrimStart = (active.sourceDurationMs - active.trimEndMs).coerceIn(0L, (active.sourceDurationMs - 250L).coerceAtLeast(0L))
            val newTrimEnd = (active.sourceDurationMs - active.trimStartMs).coerceIn(newTrimStart + 250L, active.sourceDurationMs)
            val groupId = active.linkGroupId
            val nextProject = project.copy(
                clips = project.clips.map {
                    if (it.id == active.id) it.copy(isReversed = nextRev, trimStartMs = newTrimStart, trimEndMs = newTrimEnd) else it
                },
                audioTracks = if (groupId != null) {
                    project.audioTracks.map { aud ->
                        if (aud.linkGroupId == groupId) {
                            aud.copy(
                                isReversed = nextRev,
                                reversedCachePath = cachedRev ?: aud.reversedCachePath,
                                trimStartMs = newTrimStart.coerceIn(0L, (aud.durationMs - 250L).coerceAtLeast(0L)),
                                trimEndMs = newTrimEnd.coerceIn(250L, aud.durationMs)
                            )
                        } else aud
                    }
                } else project.audioTracks
            ).ensureTracksAndClamp()
            commitProject(nextProject, activeClipId = active.id)
            nextProject.clips.firstOrNull { it.id == active.id }?.let { updatedClip ->
                _filmstrips.update { it - updatedClip.id }
                loadClipVisuals(updatedClip)
            }
            if (groupId != null) {
                nextProject.audioTracks.firstOrNull { it.linkGroupId == groupId }?.let { updatedAud ->
                    loadAudioWaveform(updatedAud.id, updatedAud.effectivePlaybackPath, updatedAud.durationMs)
                }
            }
            return
        }

        _uiState.update { it.copy(reversingClipIds = it.reversingClipIds + active.id) }
        viewModelScope.launch {
            val app = getApplication<Application>()
            val revDir = File(app.cacheDir, "editor_reversed").apply { mkdirs() }
            val srcFile = File(active.cachePath)
            val trimStart = active.trimStartMs.coerceAtLeast(0L)
            val trimEnd = active.trimEndMs.coerceIn(trimStart + 250L, active.sourceDurationMs)
            val isTrimmedSegment = trimStart > 50L || trimEnd < active.sourceDurationMs - 50L
            val segDurMs = if (isTrimmedSegment) (trimEnd - trimStart).coerceAtLeast(250L) else active.sourceDurationMs
            val sig = "${srcFile.name}_${srcFile.length()}_${active.hasAudio}_${if (isTrimmedSegment) "${trimStart}_${trimEnd}" else "full"}".hashCode().toUInt().toString(16)
            val outFile = File(revDir, "rev_$sig.mp4")

            val result = withContext(Dispatchers.IO) {
                if (outFile.exists() && outFile.length() > 1024L) {
                    Result.success(outFile.absolutePath to isTrimmedSegment)
                } else {
                    runCatching {
                        MediaProcessor.ensureEngineInitialized()
                        val chunkMs = 2_500L
                        val revStartMs = if (isTrimmedSegment) trimStart else 0L
                        val totalMs = segDurMs.coerceAtLeast(250L)
                        if (totalMs <= 3_500L) {
                            reverseSegmentToFile(
                                srcPath = active.cachePath,
                                startMs = revStartMs,
                                durationMs = totalMs,
                                hasAudio = active.hasAudio,
                                outFile = outFile
                            )
                        } else {
                            val tmpDir = File(revDir, "chunks_$sig").apply {
                                deleteRecursively()
                                mkdirs()
                            }
                            try {
                                val chunkFiles = mutableListOf<File>()
                                var cursor = revStartMs
                                val endAt = revStartMs + totalMs
                                var idx = 0
                                while (cursor < endAt) {
                                    val dur = minOf(chunkMs, endAt - cursor)
                                    val chunkOut = File(tmpDir, String.format(Locale.US, "c_%04d.mp4", idx++))
                                    reverseSegmentToFile(
                                        srcPath = active.cachePath,
                                        startMs = cursor,
                                        durationMs = dur,
                                        hasAudio = active.hasAudio,
                                        outFile = chunkOut
                                    )
                                    chunkFiles += chunkOut
                                    cursor += dur
                                }
                                val listFile = File(tmpDir, "concat.txt")
                                listFile.writeText(chunkFiles.asReversed().joinToString("\n") { "file '${it.absolutePath}'" })
                                val concatArgs = arrayOf(
                                    "-y", "-hide_banner", "-nostdin",
                                    "-f", "concat", "-safe", "0",
                                    "-i", listFile.absolutePath,
                                    "-c", "copy",
                                    outFile.absolutePath
                                )
                                val session = FFmpegKit.executeWithArguments(concatArgs)
                                if (!ReturnCode.isSuccess(session.returnCode) || !outFile.exists() || outFile.length() == 0L) {
                                    runCatching { outFile.delete() }
                                    error("Reverse concat failed.")
                                }
                            } finally {
                                runCatching { tmpDir.deleteRecursively() }
                            }
                        }
                        outFile.absolutePath to isTrimmedSegment
                    }
                }
            }

            result.onSuccess { (revPath, wasTrimmedSeg) ->
                val latest = _uiState.value.project
                val latestClip = latest?.clips?.firstOrNull { it.id == active.id }
                if (latest != null && latestClip != null) {
                    val newTrimStart = if (wasTrimmedSeg) {
                        0L
                    } else {
                        (latestClip.sourceDurationMs - latestClip.trimEndMs)
                            .coerceIn(0L, (latestClip.sourceDurationMs - 250L).coerceAtLeast(0L))
                    }
                    val newTrimEnd = if (wasTrimmedSeg) {
                        latestClip.trimmedSourceMs
                    } else {
                        (latestClip.sourceDurationMs - latestClip.trimStartMs)
                            .coerceIn(newTrimStart + 250L, latestClip.sourceDurationMs)
                    }
                    val groupId = latestClip.linkGroupId
                    val updatedProj = latest.copy(
                        clips = latest.clips.map {
                            if (it.id == latestClip.id) {
                                it.copy(
                                    isReversed = true,
                                    reversedCachePath = revPath,
                                    trimStartMs = newTrimStart,
                                    trimEndMs = newTrimEnd
                                )
                            } else it
                        },
                        audioTracks = if (groupId != null) {
                            latest.audioTracks.map { aud ->
                                if (aud.linkGroupId == groupId) {
                                    aud.copy(
                                        isReversed = true,
                                        reversedCachePath = revPath,
                                        trimStartMs = newTrimStart.coerceIn(0L, (aud.durationMs - 250L).coerceAtLeast(0L)),
                                        trimEndMs = newTrimEnd.coerceIn(250L, aud.durationMs)
                                    )
                                } else aud
                            }
                        } else latest.audioTracks
                    ).ensureTracksAndClamp()
                    commitProject(updatedProj, activeClipId = latestClip.id)
                    updatedProj.clips.firstOrNull { it.id == latestClip.id }?.let { updatedClip ->
                        _filmstrips.update { it - updatedClip.id }
                        loadClipVisuals(updatedClip)
                    }
                    if (groupId != null) {
                        updatedProj.audioTracks.firstOrNull { it.linkGroupId == groupId }?.let { updatedAud ->
                            loadAudioWaveform(updatedAud.id, updatedAud.effectivePlaybackPath, updatedAud.durationMs)
                        }
                    }
                    emit(EditorEvent.ShowMessage("Clip reversed"))
                }
            }.onFailure { err ->
                emit(EditorEvent.ShowMessage(err.message ?: "Unable to reverse clip."))
            }

            _uiState.update { it.copy(reversingClipIds = it.reversingClipIds - active.id) }
        }
    }

    fun setClipFades(fadeInMs: Long, fadeOutMs: Long, recordUndo: Boolean = false) {
        val active = _uiState.value.activeClip ?: return
        setClipFadesById(active.id, fadeInMs, fadeOutMs, recordUndo)
    }

    fun setClipFadesById(clipId: String, fadeInMs: Long, fadeOutMs: Long, recordUndo: Boolean = false) {
        val project = _uiState.value.project ?: return
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return
        if (project.isTrackLocked(clip.trackId)) return
        val maxFade = (clip.effectiveDurationMs / 2L).coerceAtLeast(0L)
        updateClipById(clip.id, recordUndo) {
            it.copy(
                fadeInMs = fadeInMs.coerceIn(0L, maxFade),
                fadeOutMs = fadeOutMs.coerceIn(0L, maxFade)
            )
        }
    }

    fun setAudioFadesById(audioId: String, fadeInMs: Long, fadeOutMs: Long, recordUndo: Boolean = false) {
        val project = _uiState.value.project ?: return
        val audio = project.audioTracks.firstOrNull { it.id == audioId } ?: return
        if (project.isTrackLocked(audio.trackId)) return
        val maxFade = (audio.trimmedDurationMs / 2L).coerceAtLeast(0L)
        updateAudioTrack(audio.id, recordUndo) {
            it.copy(
                fadeInMs = fadeInMs.coerceIn(0L, maxFade),
                fadeOutMs = fadeOutMs.coerceIn(0L, maxFade)
            )
        }
    }

    fun resetActiveClipSpeed() {
        setClipSpeed(1f, recordUndo = true)
    }

    fun resetActiveClipColor() {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        updateClipById(active.id, true) { it.copy(colorGrade = EditorColorGrade()) }
    }

    fun resetActiveClipAudio() {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        setClipVolume(1f, recordUndo = true)
    }

    fun resetActiveClipFades() {
        val active = _uiState.value.activeClip ?: return
        setClipFadesById(active.id, 0L, 0L, recordUndo = true)
    }

    fun resetActiveAudioSpeed() {
        setAudioSpeed(1f, recordUndo = true)
    }

    fun resetActiveAudioVolume() {
        val active = _uiState.value.activeAudioClip ?: return
        updateAudioTrack(active.id, recordUndo = true) { it.copy(volume = 0.85f, muted = false) }
    }

    fun resetActiveAudioFades() {
        val active = _uiState.value.activeAudioClip ?: return
        setAudioFadesById(active.id, 0L, 0L, recordUndo = true)
    }

    fun resetActiveTextStyle() {
        val active = _uiState.value.activeText ?: return
        updateTextOverlay(active.id, recordUndo = true) {
            it.copy(
                fontKey = "nunito_sans",
                colorHex = 0xFFFFFFFFL,
                hasBackgroundPill = true,
                pillColorHex = 0xFF08080AL,
                pillOpacity = 0.75f,
                pillCornerRadiusFactor = 0.36f,
                pillPaddingHFactor = 0.55f,
                pillPaddingVFactor = 0.28f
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

    fun updateActiveClipTransform(
        recordUndo: Boolean = false,
        transform: (EditorClip) -> EditorClip
    ) {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        updateClipById(active.id, recordUndo) { clip ->
            val next = transform(clip)
            next.copy(
                offsetXFraction = next.offsetXFraction.coerceIn(-1f, 1f),
                offsetYFraction = next.offsetYFraction.coerceIn(-1f, 1f),
                scale = next.scale.coerceIn(0.20f, 4.0f),
                freeRotationDeg = next.freeRotationDeg.coerceIn(-180f, 180f),
                opacity = next.opacity.coerceIn(0.15f, 1f)
            )
        }
    }

    fun resetActiveClipTransform() {
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        updateClipById(active.id, true) {
            it.copy(
                offsetXFraction = 0f,
                offsetYFraction = 0f,
                scale = 1f,
                freeRotationDeg = 0f,
                rotationDeg = 0,
                flipH = false,
                flipV = false,
                opacity = 1f
            )
        }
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

    fun applyColorGradeToAllClips() {
        flushContinuousEditIfNeeded()
        val active = _uiState.value.activeClip ?: return
        val project = _uiState.value.project ?: return
        val targetGrade = active.colorGrade
        var updatedAny = false
        val updated = project.clips.map { clip ->
            if (!project.isTrackLocked(clip.trackId) && clip.id != active.id) {
                updatedAny = true
                clip.copy(colorGrade = targetGrade)
            } else {
                clip
            }
        }
        if (updatedAny) {
            commitProject(project.copy(clips = updated), activeClipId = active.id)
        }
        emit(EditorEvent.ShowMessage("Applied adjustments to all clips"))
    }

    fun resetActiveTextTransform() {
        val active = _uiState.value.activeText ?: return
        val project = _uiState.value.project ?: return
        if (project.isTrackLocked(active.trackId)) return
        updateTextOverlay(active.id, recordUndo = true) {
            it.copy(
                normalizedX = 0.5f,
                normalizedY = 0.78f,
                scale = 1f,
                rotationDeg = 0f
            )
        }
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
            activeClipId = null,
            activeAudioClipId = null,
            activeTextId = overlay.id,
            selectedTimelineKeys = setOf(timelineItemKey(EditorTrackType.TEXT, overlay.id))
        )
        _uiState.update {
            it.copy(
                activeTextId = overlay.id,
                activeAudioClipId = null,
                activeClipId = null,
                selectedTimelineKeys = setOf(timelineItemKey(EditorTrackType.TEXT, overlay.id)),
                activeTool = if (it.isToolSheetExpanded) EditorToolTab.TEXT else null,
                activeSheet = if (it.isToolSheetExpanded) EditorSheetType.TEXT_STYLE else null
            )
        }
    }

    fun importSrt(uri: Uri) {
        val project = _uiState.value.project ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMedia = true) }
            val app = getApplication<Application>()
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Unable to open subtitle file.")
                }
                val cues = SrtParser.parse(raw)
                if (cues.isEmpty()) error("No valid subtitle cues found in file.")
                cues
            }.onSuccess { cues ->
                val latest = _uiState.value.project ?: project
                val hasSubTrack = latest.tracks.any { it.id == EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID }
                val tracksWithSub = if (hasSubTrack) {
                    latest.tracks
                } else {
                    val nextTextOrder = maxOf((latest.textTracks.maxOfOrNull { it.orderIndex } ?: 0) + 10, 100)
                    latest.tracks + EditorTrack(
                        id = EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID,
                        type = EditorTrackType.TEXT,
                        name = "SUB",
                        orderIndex = nextTextOrder
                    )
                }
                val overlays = SrtParser.toOverlays(cues, trackId = EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID)
                val minStart = overlays.minOf { it.startMs }
                val maxEnd = overlays.maxOf { it.endMs }
                val keptTexts = latest.textOverlays.filterNot {
                    it.trackId == EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID &&
                        it.startMs < maxEnd && it.endMs > minStart
                }
                commitProject(
                    latest.copy(
                        tracks = tracksWithSub,
                        textOverlays = (keptTexts + overlays).sortedBy { it.startMs }
                    ).ensureTracksAndClamp(),
                    activeClipId = null,
                    activeAudioClipId = null,
                    activeTextId = overlays.firstOrNull()?.id
                )
                _uiState.update {
                    it.copy(
                        activeTool = if (it.isToolSheetExpanded) EditorToolTab.TEXT else null,
                        activeSheet = if (it.isToolSheetExpanded) EditorSheetType.TEXT_STYLE else null,
                        playheadMs = overlays.firstOrNull()?.startMs ?: it.playheadMs
                    )
                }
                emit(EditorEvent.ShowMessage("Imported ${overlays.size} subtitles"))
            }.onFailure { err ->
                emit(EditorEvent.ShowMessage(err.message ?: "Failed to import SRT file."))
            }
            _uiState.update { it.copy(isLoadingMedia = false) }
        }
    }

    fun applyStyleToAllSubtitles(sourceOverlayId: String) {
        val project = _uiState.value.project ?: return
        val src = project.textOverlays.firstOrNull { it.id == sourceOverlayId } ?: return
        val updated = project.textOverlays.map { ov ->
            if (ov.isSubtitle || ov.trackId == EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID) {
                ov.copy(
                    normalizedX = src.normalizedX,
                    normalizedY = src.normalizedY,
                    scale = src.scale,
                    rotationDeg = src.rotationDeg,
                    fontSizeSp = src.fontSizeSp,
                    fontKey = src.fontKey,
                    colorHex = src.colorHex,
                    hasBackgroundPill = src.hasBackgroundPill,
                    pillColorHex = src.pillColorHex,
                    pillOpacity = src.pillOpacity,
                    pillCornerRadiusFactor = src.pillCornerRadiusFactor,
                    pillPaddingHFactor = src.pillPaddingHFactor,
                    pillPaddingVFactor = src.pillPaddingVFactor
                )
            } else ov
        }
        commitProject(
            project.copy(textOverlays = updated).ensureTracksAndClamp(),
            activeClipId = null,
            activeAudioClipId = null,
            activeTextId = sourceOverlayId
        )
        emit(EditorEvent.ShowMessage("Applied subtitle style to all cues"))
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
            activeClipId = null,
            activeAudioClipId = null,
            activeTextId = clone.id,
            selectedTimelineKeys = setOf(timelineItemKey(EditorTrackType.TEXT, clone.id))
        )
    }

    fun deleteTextOverlay(id: String) {
        val project = _uiState.value.project ?: return
        val target = project.textOverlays.firstOrNull { it.id == id } ?: return
        if (project.isTrackLocked(target.trackId)) return
        val updated = project.textOverlays.filterNot { it.id == id }
        val wasActive = _uiState.value.activeTextId == id
        val remainingKeys = _uiState.value.selectedTimelineKeys - timelineItemKey(EditorTrackType.TEXT, id)
        commitProject(
            project.copy(textOverlays = updated).ensureTracksAndClamp(),
            activeTextId = if (wasActive) null else _uiState.value.activeTextId,
            selectedTimelineKeys = remainingKeys
        )
        if (wasActive) {
            _uiState.update { it.copy(activeTool = null, activeSheet = null, isToolSheetExpanded = false) }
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
            commitProject(newProj, activeClipId = null, activeAudioClipId = id)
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
        val fullEff = (track.durationMs / track.speed.coerceIn(0.25f, 4f)).toLong()
        val allowedEnd = if (nextStart != null && track.startOffsetMs + fullEff > nextStart) {
            val allowedEff = (nextStart - track.startOffsetMs).coerceAtLeast(250L)
            (allowedEff * track.speed).toLong().coerceIn(250L, track.durationMs)
        } else track.durationMs
        val groupId = track.linkGroupId
        val nextProject = project.copy(
            audioTracks = project.audioTracks.map { if (it.id == id) it.copy(trimStartMs = 0L, trimEndMs = allowedEnd) else it },
            clips = if (groupId != null) {
                project.clips.map { c ->
                    if (c.linkGroupId == groupId && !c.isImage && !project.isTrackLocked(c.trackId)) {
                        c.copy(trimStartMs = 0L, trimEndMs = allowedEnd.coerceIn(250L, c.sourceDurationMs))
                    } else c
                }
            } else project.clips
        )
        commitProject(nextProject, activeClipId = null, activeAudioClipId = id)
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
        val speed = track.speed.coerceIn(0.25f, 4f)
        val newEff = ((clampedEnd - clampedStart).coerceAtLeast(250L) / speed).toLong().coerceAtLeast(250L)

        val nextOffset = if (rightTrimming) {
            val nextStart = others
                .filter { it.startOffsetMs >= track.timelineEndMs }
                .minOfOrNull { it.startOffsetMs }
            if (nextStart != null && track.startOffsetMs + newEff > nextStart) {
                val allowedEff = (nextStart - track.startOffsetMs).coerceAtLeast(250L)
                val allowedSource = (allowedEff * speed).toLong().coerceAtLeast(250L)
                clampedEnd = (clampedStart + allowedSource).coerceIn(clampedStart + 250L, maxDur)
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
            val actualEff = (track.timelineEndMs - nextOffset).coerceAtLeast(250L)
            val actualSpan = (actualEff * speed).toLong().coerceAtLeast(250L)
            (clampedEnd - actualSpan).coerceIn(0L, clampedEnd - 250L)
        } else clampedStart
        val finalOffset = if (rightTrimming) track.startOffsetMs else nextOffset
        val groupId = track.linkGroupId

        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }
        val updatedAudios = project.audioTracks.map {
            if (it.id == id) it.copy(trimStartMs = finalTrimStart, trimEndMs = clampedEnd, startOffsetMs = finalOffset) else it
        }
        val updatedClips = if (groupId != null) {
            project.clips.map { c ->
                if (c.linkGroupId == groupId && !c.isImage && !project.isTrackLocked(c.trackId)) {
                    c.copy(
                        trimStartMs = finalTrimStart.coerceIn(0L, (c.sourceDurationMs - 250L).coerceAtLeast(0L)),
                        trimEndMs = clampedEnd.coerceIn(250L, c.sourceDurationMs),
                        timelineStartMs = finalOffset
                    )
                } else c
            }
        } else project.clips

        val nextProj = project.copy(
            audioTracks = updatedAudios,
            clips = updatedClips,
            updatedAtMs = System.currentTimeMillis()
        ).ensureTracksAndClamp()

        if (recordUndo) {
            commitProject(nextProj, activeClipId = null, activeAudioClipId = id)
        } else {
            _uiState.update {
                it.copy(
                    project = nextProj,
                    playheadMs = it.playheadMs.coerceIn(0L, nextProj.totalDurationMs),
                    hasUnsavedChanges = nextProj != lastSavedProject
                )
            }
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
        if (!recordUndo && continuousEditBaseline == null) {
            continuousEditBaseline = project
        }

        val linkId = audio.linkGroupId
        val updatedAudios = project.audioTracks.map {
            if (it.id == id) it.copy(trackId = track.id, startOffsetMs = resolvedStart) else it
        }
        val updatedClips = if (linkId != null) {
            project.clips.map { c ->
                if (c.linkGroupId == linkId && !project.isTrackLocked(c.trackId)) {
                    val clipIntervals = project.clips
                        .filter { it.trackId == c.trackId && it.id != c.id }
                        .map { it.timelineStartMs to it.timelineEndMs }
                    val safeClipStart = resolveNonOverlappingStart(
                        intervals = clipIntervals,
                        requestedStartMs = resolvedStart,
                        itemDurationMs = c.effectiveDurationMs
                    )
                    c.copy(timelineStartMs = safeClipStart)
                } else c
            }
        } else project.clips
        val nextProj = project.copy(
            audioTracks = updatedAudios,
            clips = updatedClips,
            updatedAtMs = System.currentTimeMillis()
        ).ensureTracksAndClamp()

        if (recordUndo) {
            val preserveMulti = _uiState.value.selectedTimelineKeys.size >= 2
            commitProject(
                nextProj,
                activeClipId = null,
                activeAudioClipId = if (preserveMulti) null else id,
                selectedTimelineKeys = if (preserveMulti) _uiState.value.selectedTimelineKeys else null
            )
        } else {
            _uiState.update {
                it.copy(
                    project = nextProj,
                    playheadMs = it.playheadMs.coerceIn(0L, nextProj.totalDurationMs),
                    hasUnsavedChanges = nextProj != lastSavedProject
                )
            }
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
            startOffsetMs = startPos,
            linkGroupId = null
        )
        _waveforms.value[audio.id]?.let { peaks ->
            _waveforms.update { it + (clone.id to peaks) }
        }
        commitProject(
            project.copy(audioTracks = project.audioTracks + clone).ensureTracksAndClamp(),
            activeClipId = null,
            activeAudioClipId = clone.id,
            activeTextId = null,
            selectedTimelineKeys = setOf(timelineItemKey(EditorTrackType.AUDIO, clone.id))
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
        val groupId = target.linkGroupId
        val updatedClips = if (groupId != null) {
            project.clips.map { if (it.linkGroupId == groupId) it.copy(linkGroupId = null, hasDetachedAudio = true) else it }
        } else project.clips
        val wasActive = _uiState.value.activeAudioClipId == id
        val remainingKeys = _uiState.value.selectedTimelineKeys - timelineItemKey(EditorTrackType.AUDIO, id)
        commitProject(
            project.copy(audioTracks = updated, clips = updatedClips).ensureTracksAndClamp(),
            activeAudioClipId = if (wasActive) null else _uiState.value.activeAudioClipId,
            selectedTimelineKeys = remainingKeys
        )
        if (wasActive) {
            _uiState.update { it.copy(activeTool = null, activeSheet = null, isToolSheetExpanded = false) }
        }
    }

    fun addTrack(type: EditorTrackType) {
        val project = _uiState.value.project ?: return
        val existingOfType = project.tracks.filter { it.type == type }
        val nonSubText = if (type == EditorTrackType.TEXT) {
            existingOfType.filter { it.id != EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID }
        } else {
            existingOfType
        }
        val nextOrder = (nonSubText.maxOfOrNull { it.orderIndex } ?: 0) + 1
        val nextNum = nonSubText.size + 1
        val newTrack = EditorTrack(
            id = "track_${type.shortPrefix.lowercase(Locale.US)}_${UUID.randomUUID().toString().take(6)}",
            type = type,
            name = "${type.shortPrefix}$nextNum",
            orderIndex = nextOrder
        )
        val extraAudioTrack = if (type == EditorTrackType.VIDEO && project.audioTimelineTracks.size < nextNum) {
            val aExisting = project.audioTimelineTracks
            val aNextOrder = (aExisting.maxOfOrNull { it.orderIndex } ?: 0) + 1
            EditorTrack(
                id = "track_a_${UUID.randomUUID().toString().take(6)}",
                type = EditorTrackType.AUDIO,
                name = "A${aExisting.size + 1}",
                orderIndex = aNextOrder
            )
        } else null
        val newTracks = if (extraAudioTrack != null) {
            project.tracks + newTrack + extraAudioTrack
        } else {
            project.tracks + newTrack
        }
        commitProject(project.copy(tracks = newTracks).ensureTracksAndClamp())
        val msg = if (extraAudioTrack != null) {
            "Added Video ${newTrack.name} & Audio ${extraAudioTrack.name}"
        } else {
            "Added ${type.label} track ${newTrack.name}"
        }
        emit(EditorEvent.ShowMessage(msg))
    }

    fun removeTrack(trackId: String) {
        val project = _uiState.value.project ?: return
        val target = project.tracks.firstOrNull { it.id == trackId } ?: return
        val sameType = project.tracks.filter { it.type == target.type }
        if (target.type != EditorTrackType.TEXT && sameType.size <= 1) {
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
        activeTextId: String? = _uiState.value.activeTextId,
        selectedTimelineKeys: Set<String>? = null
    ) {
        continuousEditBaseline = null
        val current = _uiState.value.project
        if (current != null) pushUndoSnapshot(current)
        val stamped = updated.ensureTracksAndClamp().copy(updatedAtMs = System.currentTimeMillis())
        _uiState.update {
            val safeActive = if (activeClipId != null) {
                stamped.clips.firstOrNull { c -> c.id == activeClipId }?.id
            } else null
            val safeAudio = if (activeAudioClipId != null) {
                stamped.audioTracks.firstOrNull { a -> a.id == activeAudioClipId }?.id
            } else null
            val safeText = if (activeTextId != null) {
                stamped.textOverlays.firstOrNull { t -> t.id == activeTextId }?.id
            } else null
            val resolvedKeys = when {
                selectedTimelineKeys != null -> pruneSelectedKeys(stamped, selectedTimelineKeys)
                it.selectedTimelineKeys.size >= 2 -> pruneSelectedKeys(stamped, it.selectedTimelineKeys)
                else -> buildSet {
                    safeActive?.let { id -> add(timelineItemKey(EditorTrackType.VIDEO, id)) }
                    safeAudio?.let { id -> add(timelineItemKey(EditorTrackType.AUDIO, id)) }
                    safeText?.let { id -> add(timelineItemKey(EditorTrackType.TEXT, id)) }
                }
            }
            it.copy(
                project = stamped,
                activeClipId = if (resolvedKeys.size >= 2) null else safeActive,
                activeAudioClipId = if (resolvedKeys.size >= 2) null else safeAudio,
                activeTextId = if (resolvedKeys.size >= 2) null else safeText,
                selectedTimelineKeys = resolvedKeys,
                playheadMs = it.playheadMs.coerceIn(0L, stamped.totalDurationMs),
                hasUnsavedChanges = stamped != lastSavedProject,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    private fun pruneSelectedKeys(project: EditorProject, keys: Set<String>): Set<String> {
        if (keys.isEmpty()) return emptySet()
        val videoIds = project.clips.map { it.id }.toSet()
        val audioIds = project.audioTracks.map { it.id }.toSet()
        val textIds = project.textOverlays.map { it.id }.toSet()
        return keys.filterTo(mutableSetOf()) { key ->
            when {
                key.startsWith("video:") -> key.removePrefix("video:") in videoIds
                key.startsWith("audio:") -> key.removePrefix("audio:") in audioIds
                key.startsWith("text:") -> key.removePrefix("text:") in textIds
                else -> false
            }
        }
    }

    private fun reverseSegmentToFile(
        srcPath: String,
        startMs: Long,
        durationMs: Long,
        hasAudio: Boolean,
        outFile: File
    ) {
        val ssSec = String.format(Locale.US, "%.3f", startMs.coerceAtLeast(0L) / 1000.0)
        val durSec = String.format(Locale.US, "%.3f", durationMs.coerceAtLeast(250L) / 1000.0)
        val args = mutableListOf(
            "-y", "-hide_banner", "-nostdin",
            "-ss", ssSec,
            "-t", durSec,
            "-i", srcPath,
            "-vf", "reverse"
        )
        if (hasAudio) {
            args += listOf(
                "-af", "areverse",
                "-c:v", "libx264", "-preset", "ultrafast", "-crf", "21", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-b:a", "160k",
                outFile.absolutePath
            )
        } else {
            args += listOf(
                "-c:v", "libx264", "-preset", "ultrafast", "-crf", "21", "-pix_fmt", "yuv420p",
                "-an",
                outFile.absolutePath
            )
        }
        val session = FFmpegKit.executeWithArguments(args.toTypedArray())
        if (!ReturnCode.isSuccess(session.returnCode) || !outFile.exists() || outFile.length() == 0L) {
            runCatching { outFile.delete() }
            error("Reverse encoding failed.")
        }
    }

    private fun pushUndoSnapshot(snapshot: EditorProject) {
        undoStack.addLast(snapshot)
        while (undoStack.size > maxHistory) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun chooseFreeOrCreateAudioTrack(
        tracks: MutableList<EditorTrack>,
        existingAudios: List<EditorAudioTrack>,
        preferredTrackId: String,
        startMs: Long,
        endMs: Long
    ): String {
        val candidates = tracks.filter { it.type == EditorTrackType.AUDIO }.sortedBy { it.orderIndex }
        val orderedCandidates = listOfNotNull(candidates.firstOrNull { it.id == preferredTrackId }) +
            candidates.filter { it.id != preferredTrackId }
        val free = orderedCandidates.firstOrNull { tr ->
            existingAudios
                .filter { it.trackId == tr.id }
                .none { existing -> startMs < existing.timelineEndMs && endMs > existing.startOffsetMs }
        }
        if (free != null) return free.id

        val nextOrder = (candidates.maxOfOrNull { it.orderIndex } ?: 0) + 1
        val created = EditorTrack(
            id = "track_a_${UUID.randomUUID().toString().take(6)}",
            type = EditorTrackType.AUDIO,
            name = "A${candidates.size + 1}",
            orderIndex = nextOrder
        )
        tracks += created
        return created.id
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
        val playPath = clip.effectivePlaybackPath
        viewModelScope.launch {
            if (!_filmstrips.value.containsKey(clip.id)) {
                val existingFromSameSource = _uiState.value.project?.clips
                    ?.firstOrNull { it.id != clip.id && it.effectivePlaybackPath == playPath }
                    ?.let { _filmstrips.value[it.id] }
                val frames = existingFromSameSource ?: if (clip.isImage) {
                    EditorStorage.extractImageThumb(playPath)
                } else {
                    EditorStorage.extractFilmstrip(
                        context = getApplication(),
                        videoPath = playPath,
                        durationMs = clip.sourceDurationMs
                    )
                }
                if (frames.isNotEmpty()) {
                    _filmstrips.update { it + (clip.id to frames) }
                }
            }
            if (clip.hasAudio && !clip.hasDetachedAudio && !clip.isImage && !_waveforms.value.containsKey(clip.id)) {
                val existingPeaks = _uiState.value.project?.clips
                    ?.firstOrNull { it.id != clip.id && it.effectivePlaybackPath == playPath }
                    ?.let { _waveforms.value[it.id] }
                val peaks = existingPeaks ?: EditorStorage.extractWaveformPeaks(
                    context = getApplication(),
                    filePath = playPath,
                    bucketCount = 0,
                    fallbackDurationMs = clip.sourceDurationMs
                )
                if (peaks.isNotEmpty()) {
                    _waveforms.update { it + (clip.id to peaks) }
                }
            }
        }
    }

    private fun loadAudioWaveform(audioClipId: String, filePath: String, durationMs: Long) {
        viewModelScope.launch {
            val peaks = EditorStorage.extractWaveformPeaks(
                context = getApplication(),
                filePath = filePath,
                bucketCount = 0,
                fallbackDurationMs = durationMs
            )
            if (peaks.isNotEmpty()) {
                _waveforms.update { it + (audioClipId to peaks) }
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

    /**
     * 3-tier video metadata probe so files that play on-device never fail import due to
     * strict MediaMetadataRetriever failures:
     *   1) MediaMetadataRetriever
     *   2) MediaExtractor
     *   3) FFprobeKit (handles exotic containers, 10-bit HEVC, AV1, non-standard moov atoms)
     */
    private suspend fun readVideoMetadata(path: String, errorOut: StringBuilder? = null): VideoMeta? = withContext(Dispatchers.IO) {
        // Tier 1: MediaMetadataRetriever
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (dur > 0L && rawW > 0 && rawH > 0) {
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)?.equals("yes", true) ?: false
                val captureFps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
                    ?: readVideoFpsFallback(path)
                return@withContext if (rot == 90 || rot == 270) {
                    VideoMeta(dur, rawH, rawW, captureFps, hasAudio)
                } else {
                    VideoMeta(dur, rawW, rawH, captureFps, hasAudio)
                }
            }
        } catch (t: Throwable) {
            errorOut?.append("MMR: ${t.javaClass.simpleName}")
        } finally {
            runCatching { retriever.release() }
        }

        // Tier 2: MediaExtractor fallback
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            var width = 0
            var height = 0
            var rotation = 0
            var durationMs = 0L
            var fps = 30f
            var hasAudio = false
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && width == 0) {
                    if (f.containsKey(MediaFormat.KEY_WIDTH)) width = f.getInteger(MediaFormat.KEY_WIDTH)
                    if (f.containsKey(MediaFormat.KEY_HEIGHT)) height = f.getInteger(MediaFormat.KEY_HEIGHT)
                    if (f.containsKey(MediaFormat.KEY_ROTATION)) rotation = f.getInteger(MediaFormat.KEY_ROTATION)
                    if (f.containsKey(MediaFormat.KEY_DURATION)) durationMs = f.getLong(MediaFormat.KEY_DURATION) / 1000L
                    if (f.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = f.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat().coerceIn(15f, 120f)
                    }
                } else if (mime.startsWith("audio/")) {
                    hasAudio = true
                }
            }
            if (durationMs > 0L && width > 0 && height > 0) {
                return@withContext if (rotation == 90 || rotation == 270) {
                    VideoMeta(durationMs, height, width, fps, hasAudio)
                } else {
                    VideoMeta(durationMs, width, height, fps, hasAudio)
                }
            }
        } catch (t: Throwable) {
            if (errorOut != null && errorOut.isNotEmpty()) errorOut.append("; ")
            errorOut?.append("MX: ${t.javaClass.simpleName}")
        } finally {
            runCatching { extractor.release() }
        }

        // Tier 3: FFprobeKit fallback
        try {
            MediaProcessor.ensureEngineInitialized()
            val probe = FFprobeKit.getMediaInformation(path)
            val info = probe?.mediaInformation
            val streams = info?.streams.orEmpty()
            val vStream = streams.firstOrNull { it.type?.equals("video", ignoreCase = true) == true }
            if (vStream != null) {
                val rawW = vStream.width?.toInt() ?: 0
                val rawH = vStream.height?.toInt() ?: 0
                val durSec = info?.duration?.toDoubleOrNull()
                    ?: vStream.getStringProperty("duration")?.toDoubleOrNull()
                    ?: 0.0
                val durMs = (durSec * 1000.0).toLong()
                val rot = vStream.tags?.optString("rotate")?.toIntOrNull()
                    ?: vStream.getAllProperties()?.optJSONArray("side_data_list")
                        ?.let { arr ->
                            (0 until arr.length())
                                .mapNotNull { arr.optJSONObject(it)?.optInt("rotation", Int.MIN_VALUE)?.takeIf { r -> r != Int.MIN_VALUE } }
                                .firstOrNull()
                        } ?: 0
                val fps = parseFrameRate(vStream.averageFrameRate ?: vStream.realFrameRate)
                val hasAudio = streams.any { it.type?.equals("audio", ignoreCase = true) == true }
                if (rawW > 0 && rawH > 0 && durMs > 0L) {
                    return@withContext if (abs(rot) % 180 == 90) {
                        VideoMeta(durMs, rawH, rawW, fps, hasAudio)
                    } else {
                        VideoMeta(durMs, rawW, rawH, fps, hasAudio)
                    }
                } else {
                    val codec = vStream.codec ?: "unknown"
                    if (errorOut != null && errorOut.isNotEmpty()) errorOut.append("; ")
                    errorOut?.append("codec=$codec ${rawW}x${rawH}")
                }
            }
        } catch (t: Throwable) {
            if (errorOut != null && errorOut.isNotEmpty()) errorOut.append("; ")
            errorOut?.append("FP: ${t.javaClass.simpleName}")
        }
        null
    }

    private fun parseFrameRate(rateStr: String?): Float {
        if (rateStr.isNullOrBlank()) return 30f
        val parts = rateStr.split("/")
        return if (parts.size == 2) {
            val num = parts[0].toFloatOrNull() ?: 30f
            val den = parts[1].toFloatOrNull() ?: 1f
            if (den > 0f) (num / den).coerceIn(15f, 120f) else 30f
        } else {
            rateStr.toFloatOrNull()?.coerceIn(15f, 120f) ?: 30f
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
