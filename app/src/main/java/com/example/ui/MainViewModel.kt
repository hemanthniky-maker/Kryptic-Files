package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.DriveUploader
import com.example.data.MediaProcessor
import com.example.model.CleanedVideoResult
import com.example.model.CleaningMode
import com.example.model.CleaningOptions
import com.example.model.DriveUploadState
import com.example.model.ProcessingProgress
import com.example.model.QueuedVideo
import com.example.model.VideoProbeInfo
import com.example.util.FileHelper
import com.example.worker.ProcessingBatchStore
import com.example.worker.VideoCleanWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface KrypticScreenEvent {
    data object NavigateToInspect : KrypticScreenEvent
    data object NavigateToProcessing : KrypticScreenEvent
    data object NavigateToResult : KrypticScreenEvent
    data object NavigateToHome : KrypticScreenEvent
    data class ShowMessage(val message: String) : KrypticScreenEvent
}

data class KrypticUiState(
    val queue: List<QueuedVideo> = emptyList(),
    val selectedVideoId: String? = null,
    val options: CleaningOptions = CleaningOptions(),
    val isProcessing: Boolean = false,
    val progress: ProcessingProgress = ProcessingProgress(),
    val results: List<CleanedVideoResult> = emptyList(),
    val showCommandPreview: Boolean = false,
    val showDeleteOriginalPopup: Boolean = false,
    val hasPromptedDeleteForBatch: Boolean = false
) {
    val selectedVideo: QueuedVideo?
        get() = queue.firstOrNull { it.id == selectedVideoId } ?: queue.firstOrNull()

    val anyProbing: Boolean
        get() = queue.any { it.isProbing }

    val readyCount: Int
        get() = queue.count { !it.isProbing && it.probeInfo != null && it.cacheInputPath != null }

    val canStartCleaning: Boolean
        get() = readyCount > 0 && !anyProbing && !isProcessing

    val totalDetectedTags: Int
        get() = queue.sumOf { it.probeInfo?.totalTagCount ?: 0 }

    val anyAiTagsDetected: Boolean
        get() = queue.any { it.probeInfo?.hasAiProvenanceTags == true }

    val deletableResults: List<CleanedVideoResult>
        get() = results.filter { it.succeeded && !it.originalDeleted && it.sourceUri != null }

    val drivePendingResults: List<CleanedVideoResult>
        get() = results.filter {
            it.succeeded &&
                it.outputUri != null &&
                it.driveUploadState !is DriveUploadState.Uploaded &&
                it.driveUploadState !is DriveUploadState.Uploading
        }

    val isUploadingToDrive: Boolean
        get() = results.any { it.driveUploadState is DriveUploadState.Uploading }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val workManager = WorkManager.getInstance(application)

    private val _uiState = MutableStateFlow(KrypticUiState())
    val uiState: StateFlow<KrypticUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<KrypticScreenEvent?>(null)
    val events: StateFlow<KrypticScreenEvent?> = _events.asStateFlow()

    private var activeWorkId: UUID? = null
    private var observeJob: Job? = null

    init {
        viewModelScope.launch {
            ProcessingBatchStore.liveProgress.collect { progress ->
                _uiState.update { it.copy(progress = progress) }
            }
        }
        viewModelScope.launch {
            ProcessingBatchStore.results.collect { results ->
                if (results.isNotEmpty()) {
                    _uiState.update { it.copy(results = results) }
                }
            }
        }
    }

    fun consumeEvent() {
        _events.value = null
    }

    fun onVideosPicked(uris: List<Uri>, append: Boolean = false) {
        if (uris.isEmpty()) return
        val context = getApplication<Application>()

        val newEntries = uris.map { uri ->
            QueuedVideo(
                id = UUID.randomUUID().toString(),
                sourceUri = uri,
                displayName = FileHelper.queryDisplayName(context, uri),
                sizeBytes = FileHelper.queryFileSize(context, uri),
                isProbing = true
            )
        }

        _uiState.update { current ->
            val updatedQueue = if (append) current.queue + newEntries else newEntries
            current.copy(
                queue = updatedQueue,
                selectedVideoId = newEntries.first().id,
                results = if (append) current.results else emptyList()
            )
        }

        if (!append) {
            _events.value = KrypticScreenEvent.NavigateToInspect
        }

        // Copy each URI into cache and run ffprobe + extract thumbnail
        newEntries.forEach { entry ->
            viewModelScope.launch {
                inspectQueuedVideo(entry)
            }
        }
    }

    private suspend fun inspectQueuedVideo(entry: QueuedVideo) {
        val context = getApplication<Application>()
        try {
            val cachedFile = FileHelper.copyUriToCache(context, entry.sourceUri, entry.displayName)
            val thumbPath = FileHelper.generateThumbnail(context, cachedFile.absolutePath)
            val probeResult = MediaProcessor.probeVideo(cachedFile.absolutePath)

            _uiState.update { state ->
                state.copy(
                    queue = state.queue.map { item ->
                        if (item.id != entry.id) item
                        else if (probeResult.isSuccess) {
                            item.copy(
                                cacheInputPath = cachedFile.absolutePath,
                                thumbnailPath = thumbPath,
                                sizeBytes = cachedFile.length(),
                                probeInfo = probeResult.getOrNull(),
                                isProbing = false,
                                probeError = null
                            )
                        } else {
                            item.copy(
                                cacheInputPath = cachedFile.absolutePath,
                                thumbnailPath = thumbPath,
                                sizeBytes = cachedFile.length(),
                                probeInfo = null,
                                isProbing = false,
                                probeError = probeResult.exceptionOrNull()?.message
                                    ?: "Unable to read metadata."
                            )
                        }
                    }
                )
            }
        } catch (t: Throwable) {
            _uiState.update { state ->
                state.copy(
                    queue = state.queue.map { item ->
                        if (item.id != entry.id) item
                        else item.copy(
                            isProbing = false,
                            probeError = t.message ?: "Failed copying selected video."
                        )
                    }
                )
            }
        }
    }

    fun selectVideo(id: String) {
        _uiState.update { it.copy(selectedVideoId = id) }
    }

    fun removeVideo(id: String) {
        val removed = _uiState.value.queue.firstOrNull { it.id == id }
        FileHelper.cleanupFiles(removed?.cacheInputPath, removed?.thumbnailPath)

        _uiState.update { state ->
            val remaining = state.queue.filterNot { it.id == id }
            val nextSelected = if (state.selectedVideoId == id) {
                remaining.firstOrNull()?.id
            } else state.selectedVideoId
            state.copy(queue = remaining, selectedVideoId = nextSelected)
        }
        if (_uiState.value.queue.isEmpty()) {
            _events.value = KrypticScreenEvent.NavigateToHome
        }
    }

    fun setMode(mode: CleaningMode) {
        _uiState.update { it.copy(options = it.options.copy(mode = mode)) }
    }

    fun setRemoveAudio(enabled: Boolean) {
        _uiState.update { it.copy(options = it.options.copy(removeAudio = enabled)) }
    }

    fun setUseHardwareEncoder(enabled: Boolean) {
        _uiState.update { it.copy(options = it.options.copy(useHardwareEncoder = enabled)) }
    }

    fun toggleCommandPreview() {
        _uiState.update { it.copy(showCommandPreview = !it.showCommandPreview) }
    }

    fun startCleaning() {
        val snapshot = _uiState.value
        val readySpecs = snapshot.queue.mapNotNull { item ->
            val path = item.cacheInputPath
            val info = item.probeInfo ?: VideoProbeInfo(fileSizeBytes = item.sizeBytes)
            if (path == null) null
            else ProcessingBatchStore.BatchItemSpec(
                id = item.id,
                sourceUri = item.sourceUri,
                displayName = item.displayName,
                cacheInputPath = path,
                beforeInfo = info
            )
        }
        if (readySpecs.isEmpty()) {
            _events.value = KrypticScreenEvent.ShowMessage("No readable videos in queue.")
            return
        }

        ProcessingBatchStore.prepareBatch(readySpecs)

        val workRequest = OneTimeWorkRequestBuilder<VideoCleanWorker>()
            .setInputData(
                workDataOf(
                    VideoCleanWorker.KEY_MODE to snapshot.options.mode.id,
                    VideoCleanWorker.KEY_REMOVE_AUDIO to snapshot.options.removeAudio,
                    VideoCleanWorker.KEY_USE_HW_ENCODER to snapshot.options.useHardwareEncoder
                )
            )
            .build()

        activeWorkId = workRequest.id
        _uiState.update {
            it.copy(
                isProcessing = true,
                results = emptyList(),
                showDeleteOriginalPopup = false,
                hasPromptedDeleteForBatch = false
            )
        }
        _events.value = KrypticScreenEvent.NavigateToProcessing

        workManager.enqueueUniqueWork(
            VideoCleanWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            workRequest
        )

        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            workManager.getWorkInfoByIdFlow(workRequest.id).collect { info ->
                if (info == null) return@collect
                when (info.state) {
                    WorkInfo.State.SUCCEEDED -> {
                        _uiState.update {
                            it.copy(
                                isProcessing = false,
                                results = ProcessingBatchStore.results.value
                            )
                        }
                        _events.value = KrypticScreenEvent.NavigateToResult
                    }

                    WorkInfo.State.FAILED -> {
                        _uiState.update {
                            it.copy(
                                isProcessing = false,
                                results = ProcessingBatchStore.results.value
                            )
                        }
                        if (ProcessingBatchStore.results.value.isNotEmpty()) {
                            _events.value = KrypticScreenEvent.NavigateToResult
                        } else {
                            val err = info.outputData.getString(VideoCleanWorker.KEY_ERROR)
                                ?: "Cleaning failed."
                            _events.value = KrypticScreenEvent.ShowMessage(err)
                            _events.value = KrypticScreenEvent.NavigateToInspect
                        }
                    }

                    WorkInfo.State.CANCELLED -> {
                        _uiState.update { it.copy(isProcessing = false) }
                        _events.value = KrypticScreenEvent.ShowMessage("Processing cancelled.")
                        _events.value = KrypticScreenEvent.NavigateToHome
                    }

                    else -> Unit
                }
            }
        }
    }

    fun cancelProcessing() {
        MediaProcessor.cancelSession(ProcessingBatchStore.activeSessionId)
        activeWorkId?.let { workManager.cancelWorkById(it) }
        workManager.cancelUniqueWork(VideoCleanWorker.UNIQUE_WORK_NAME)
        FileHelper.clearSessionCache(getApplication())
        _uiState.update { it.copy(isProcessing = false) }
    }

    fun resetToHome() {
        observeJob?.cancel()
        ProcessingBatchStore.reset()
        FileHelper.clearSessionCache(getApplication())
        _uiState.update {
            KrypticUiState(options = it.options)
        }
        _events.value = KrypticScreenEvent.NavigateToHome
    }

    fun openDeleteOriginalPopup() {
        if (_uiState.value.deletableResults.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    showDeleteOriginalPopup = true,
                    hasPromptedDeleteForBatch = true
                )
            }
        }
    }

    fun autoPromptDeleteOriginalIfNeeded() {
        _uiState.update { state ->
            if (!state.hasPromptedDeleteForBatch && state.deletableResults.isNotEmpty()) {
                state.copy(
                    showDeleteOriginalPopup = true,
                    hasPromptedDeleteForBatch = true
                )
            } else {
                state
            }
        }
    }

    fun dismissDeleteOriginalPopup() {
        _uiState.update { it.copy(showDeleteOriginalPopup = false) }
    }

    fun markOriginalsDeleted(deletedIds: List<String>) {
        val idSet = deletedIds.toSet()
        _uiState.update { state ->
            state.copy(
                showDeleteOriginalPopup = false,
                results = state.results.map { res ->
                    if (res.id in idSet) res.copy(originalDeleted = true) else res
                }
            )
        }
        val msg = if (deletedIds.size == 1) {
            "Original video deleted."
        } else {
            "${deletedIds.size} original videos deleted."
        }
        _events.value = KrypticScreenEvent.ShowMessage(msg)
    }

    fun notifyMessage(message: String) {
        _uiState.update { it.copy(showDeleteOriginalPopup = false) }
        _events.value = KrypticScreenEvent.ShowMessage(message)
    }

    fun uploadResultsToDrive(targetIds: List<String>, accessToken: String) {
        val context = getApplication<Application>()
        val targets = _uiState.value.results.filter {
            it.id in targetIds && it.succeeded && it.outputUri != null
        }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            var successCount = 0
            for (item in targets) {
                val uri = item.outputUri ?: continue
                updateDriveState(item.id, DriveUploadState.Uploading(0f))

                val result = DriveUploader.uploadVideo(
                    context = context,
                    videoUri = uri,
                    displayName = item.outputDisplayName,
                    accessToken = accessToken,
                    onProgress = { pct ->
                        updateDriveState(item.id, DriveUploadState.Uploading(pct))
                    }
                )

                if (result.isSuccess) {
                    val uploaded = result.getOrThrow()
                    updateDriveState(
                        item.id,
                        DriveUploadState.Uploaded(uploaded.fileId, uploaded.webViewLink)
                    )
                    successCount++
                } else {
                    val err = result.exceptionOrNull()?.message ?: "Drive upload failed."
                    updateDriveState(item.id, DriveUploadState.Failed(err))
                }
            }

            if (successCount > 0) {
                val msg = if (successCount == 1) {
                    "Uploaded to Drive / Kryptic Dysmantle."
                } else {
                    "Uploaded $successCount videos to Drive."
                }
                _events.value = KrypticScreenEvent.ShowMessage(msg)
            }
        }
    }

    private fun updateDriveState(resultId: String, state: DriveUploadState) {
        _uiState.update { current ->
            current.copy(
                results = current.results.map { res ->
                    if (res.id == resultId) res.copy(driveUploadState = state) else res
                }
            )
        }
    }
}
