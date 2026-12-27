package com.example.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.R
import com.example.data.MediaProcessor
import com.example.model.CleanedVideoResult
import com.example.model.CleaningMode
import com.example.model.CleaningOptions
import com.example.model.ProcessingProgress
import com.example.model.VideoProbeInfo
import com.example.util.FileHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * In-process handoff for rich ffprobe tag snapshots & live progress so batch jobs
 * never hit WorkManager's 10 KB Data payload limit.
 */
object ProcessingBatchStore {
    data class BatchItemSpec(
        val id: String,
        val sourceUri: android.net.Uri,
        val displayName: String,
        val cacheInputPath: String,
        val beforeInfo: VideoProbeInfo
    )

    private val _items = MutableStateFlow<List<BatchItemSpec>>(emptyList())
    val items: StateFlow<List<BatchItemSpec>> = _items.asStateFlow()

    private val _liveProgress = MutableStateFlow(ProcessingProgress())
    val liveProgress: StateFlow<ProcessingProgress> = _liveProgress.asStateFlow()

    private val _results = MutableStateFlow<List<CleanedVideoResult>>(emptyList())
    val results: StateFlow<List<CleanedVideoResult>> = _results.asStateFlow()

    @Volatile
    var activeSessionId: Long? = null

    fun prepareBatch(specs: List<BatchItemSpec>) {
        _items.value = specs
        _results.value = emptyList()
        _liveProgress.value = ProcessingProgress(
            currentIndex = 0,
            totalCount = specs.size.coerceAtLeast(1),
            currentFileName = specs.firstOrNull()?.displayName.orEmpty(),
            percent = 0f,
            stageMessage = "Starting cleaner..."
        )
    }

    fun updateProgress(progress: ProcessingProgress) {
        _liveProgress.value = progress
    }

    fun setResults(results: List<CleanedVideoResult>) {
        _results.value = results
    }

    fun reset() {
        _items.value = emptyList()
        _results.value = emptyList()
        _liveProgress.value = ProcessingProgress()
        activeSessionId = null
    }
}

class VideoCleanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override suspend fun doWork(): Result {
        ensureNotificationChannel()

        val mode = CleaningMode.fromId(inputData.getString(KEY_MODE))
        val removeAudio = inputData.getBoolean(KEY_REMOVE_AUDIO, false)
        val useHwEncoder = inputData.getBoolean(KEY_USE_HW_ENCODER, false)
        val options = CleaningOptions(
            mode = mode,
            removeAudio = removeAudio,
            useHardwareEncoder = useHwEncoder
        )

        val batchSpecs = ProcessingBatchStore.items.value
        if (batchSpecs.isEmpty()) {
            return Result.failure(workDataOf(KEY_ERROR to "No queued videos found."))
        }

        val total = batchSpecs.size
        val results = mutableListOf<CleanedVideoResult>()
        val activeSessionRef = AtomicReference<Long?>(null)

        setForegroundSafe(
            buildForegroundInfo(
                title = formatNotificationTitle(1, total),
                content = batchSpecs.first().displayName,
                progressPct = 0
            )
        )

        try {
            for ((index, spec) in batchSpecs.withIndex()) {
                if (isStopped) {
                    MediaProcessor.cancelSession(activeSessionRef.get())
                    break
                }

                val inputFile = File(spec.cacheInputPath)
                if (!inputFile.exists()) {
                    results += CleanedVideoResult(
                        id = spec.id,
                        sourceUri = spec.sourceUri,
                        sourceName = spec.displayName,
                        outputDisplayName = spec.displayName,
                        outputUri = null,
                        beforeInfo = spec.beforeInfo,
                        afterInfo = null,
                        modeUsed = options.mode,
                        removedAudio = options.removeAudio,
                        usedHardwareEncoder = false,
                        elapsedMs = 0L,
                        succeeded = false,
                        errorMessage = "Cached source file is no longer available."
                    )
                    continue
                }

                val tempOutput = FileHelper.createTempOutputFile(
                    applicationContext,
                    spec.displayName,
                    options.removeAudio
                )
                val exportName = FileHelper.buildExportDisplayName(
                    spec.displayName,
                    options.removeAudio
                )

                val initialStage = if (options.mode == CleaningMode.FAST) {
                    "Remuxing container losslessly..."
                } else if (options.useHardwareEncoder) {
                    "Re-encoding with MediaCodec..."
                } else {
                    "Re-encoding with x264 (slow)..."
                }

                ProcessingBatchStore.updateProgress(
                    ProcessingProgress(
                        currentIndex = index,
                        totalCount = total,
                        currentFileName = spec.displayName,
                        percent = (index.toFloat() / total.toFloat()),
                        stageMessage = initialStage,
                        totalDurationMs = spec.beforeInfo.durationMs
                    )
                )

                var lastNotifyMs = 0L
                val execResult = MediaProcessor.executeClean(
                    inputPath = inputFile.absolutePath,
                    outputPath = tempOutput.absolutePath,
                    options = options,
                    totalDurationMs = spec.beforeInfo.durationMs,
                    inputBitrateBps = spec.beforeInfo.bitrateBps,
                    onSessionCreated = { sessionId ->
                        activeSessionRef.set(sessionId)
                        ProcessingBatchStore.activeSessionId = sessionId
                    },
                    onProgress = { execProgress ->
                        val overallFraction =
                            ((index + execProgress.percent) / total.toFloat()).coerceIn(0f, 0.99f)
                        ProcessingBatchStore.updateProgress(
                            ProcessingProgress(
                                currentIndex = index,
                                totalCount = total,
                                currentFileName = spec.displayName,
                                percent = overallFraction,
                                speedLabel = execProgress.speedLabel,
                                processedMs = execProgress.processedMs,
                                totalDurationMs = spec.beforeInfo.durationMs,
                                stageMessage = initialStage
                            )
                        )
                        val now = System.currentTimeMillis()
                        if (now - lastNotifyMs > 350L) {
                            lastNotifyMs = now
                            val pctInt = (overallFraction * 100f).toInt().coerceIn(0, 99)
                            notificationManager.notify(
                                NOTIFICATION_ID,
                                buildNotification(
                                    title = formatNotificationTitle(index + 1, total),
                                    content = "${spec.displayName} • $pctInt%",
                                    progressPct = pctInt
                                )
                            )
                            setProgressAsync(
                                workDataOf(
                                    KEY_PROGRESS to pctInt,
                                    KEY_CURRENT_FILE to spec.displayName
                                )
                            )
                        }
                    }
                )

                if (execResult.cancelled || isStopped) {
                    FileHelper.cleanupFiles(tempOutput.absolutePath)
                    results += CleanedVideoResult(
                        id = spec.id,
                        sourceUri = spec.sourceUri,
                        sourceName = spec.displayName,
                        outputDisplayName = exportName,
                        outputUri = null,
                        beforeInfo = spec.beforeInfo,
                        afterInfo = null,
                        modeUsed = options.mode,
                        removedAudio = options.removeAudio,
                        usedHardwareEncoder = execResult.usedHardwareEncoder,
                        elapsedMs = execResult.elapsedMs,
                        succeeded = false,
                        errorMessage = "Cancelled by user."
                    )
                    break
                }

                if (!execResult.succeeded) {
                    FileHelper.cleanupFiles(tempOutput.absolutePath)
                    results += CleanedVideoResult(
                        id = spec.id,
                        sourceUri = spec.sourceUri,
                        sourceName = spec.displayName,
                        outputDisplayName = exportName,
                        outputUri = null,
                        beforeInfo = spec.beforeInfo,
                        afterInfo = null,
                        modeUsed = options.mode,
                        removedAudio = options.removeAudio,
                        usedHardwareEncoder = execResult.usedHardwareEncoder,
                        elapsedMs = execResult.elapsedMs,
                        succeeded = false,
                        errorMessage = execResult.errorMessage ?: "Encoding failed."
                    )
                    continue
                }

                // Re-probe output with ffprobe for Before vs After verification
                ProcessingBatchStore.updateProgress(
                    ProcessingProgress(
                        currentIndex = index,
                        totalCount = total,
                        currentFileName = spec.displayName,
                        percent = ((index + 0.96f) / total.toFloat()).coerceIn(0f, 0.99f),
                        stageMessage = "Verifying output with ffprobe...",
                        totalDurationMs = spec.beforeInfo.durationMs
                    )
                )
                val afterProbe = MediaProcessor.probeVideo(tempOutput.absolutePath).getOrNull()

                // Export to MediaStore Movies/Kryptic Dysmantle
                ProcessingBatchStore.updateProgress(
                    ProcessingProgress(
                        currentIndex = index,
                        totalCount = total,
                        currentFileName = spec.displayName,
                        percent = ((index + 0.98f) / total.toFloat()).coerceIn(0f, 0.99f),
                        stageMessage = "Saving to Movies/Kryptic Dysmantle...",
                        totalDurationMs = spec.beforeInfo.durationMs
                    )
                )
                val exportedUri = runCatching {
                    FileHelper.exportToMediaStore(applicationContext, tempOutput, exportName)
                }

                // Always clean up temp input/output cache files after export
                FileHelper.cleanupFiles(tempOutput.absolutePath)

                if (exportedUri.isSuccess) {
                    results += CleanedVideoResult(
                        id = spec.id,
                        sourceUri = spec.sourceUri,
                        sourceName = spec.displayName,
                        outputDisplayName = exportName,
                        outputUri = exportedUri.getOrNull(),
                        beforeInfo = spec.beforeInfo,
                        afterInfo = afterProbe,
                        modeUsed = options.mode,
                        removedAudio = options.removeAudio,
                        usedHardwareEncoder = execResult.usedHardwareEncoder,
                        elapsedMs = execResult.elapsedMs,
                        succeeded = true
                    )
                } else {
                    results += CleanedVideoResult(
                        id = spec.id,
                        sourceUri = spec.sourceUri,
                        sourceName = spec.displayName,
                        outputDisplayName = exportName,
                        outputUri = null,
                        beforeInfo = spec.beforeInfo,
                        afterInfo = afterProbe,
                        modeUsed = options.mode,
                        removedAudio = options.removeAudio,
                        usedHardwareEncoder = execResult.usedHardwareEncoder,
                        elapsedMs = execResult.elapsedMs,
                        succeeded = false,
                        errorMessage = exportedUri.exceptionOrNull()?.message
                            ?: "Failed saving video to gallery."
                    )
                }
            }

            ProcessingBatchStore.updateProgress(
                ProcessingProgress(
                    currentIndex = total,
                    totalCount = total,
                    currentFileName = "",
                    percent = 1f,
                    stageMessage = "Verification complete"
                )
            )
            ProcessingBatchStore.setResults(results)
            FileHelper.clearSessionCache(applicationContext)

            val succeededCount = results.count { it.succeeded }
            return if (succeededCount > 0) {
                Result.success(
                    workDataOf(
                        KEY_SUCCEEDED_COUNT to succeededCount,
                        KEY_TOTAL_COUNT to total
                    )
                )
            } else {
                Result.failure(
                    workDataOf(
                        KEY_ERROR to (results.firstOrNull()?.errorMessage ?: "Processing failed.")
                    )
                )
            }
        } finally {
            ProcessingBatchStore.activeSessionId = null
        }
    }

    private suspend fun setForegroundSafe(info: ForegroundInfo) {
        runCatching { setForeground(info) }
    }

    private fun buildForegroundInfo(
        title: String,
        content: String,
        progressPct: Int
    ): ForegroundInfo {
        val notification = buildNotification(title, content, progressPct)
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM -> {
                ForegroundInfo(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                )
            }

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                ForegroundInfo(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            }

            else -> ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(
        title: String,
        content: String,
        progressPct: Int
    ) = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
        .setSmallIcon(R.drawable.kryptic_logo_icon)
        .setContentTitle(title)
        .setContentText(content)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setProgress(100, progressPct, progressPct == 0)
        .addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            applicationContext.getString(R.string.action_cancel),
            WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        )
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()

    private fun formatNotificationTitle(current: Int, total: Int): String =
        if (total <= 1) {
            applicationContext.getString(R.string.notification_title_processing)
        } else {
            applicationContext.getString(R.string.notification_title_batch, current, total)
        }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            applicationContext.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = applicationContext.getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "kryptic_clean_channel"
        const val NOTIFICATION_ID = 4201
        const val UNIQUE_WORK_NAME = "kryptic_video_clean_work"

        const val KEY_MODE = "cleaning_mode"
        const val KEY_REMOVE_AUDIO = "remove_audio"
        const val KEY_USE_HW_ENCODER = "use_hw_encoder"
        const val KEY_PROGRESS = "progress_pct"
        const val KEY_CURRENT_FILE = "current_file"
        const val KEY_SUCCEEDED_COUNT = "succeeded_count"
        const val KEY_TOTAL_COUNT = "total_count"
        const val KEY_ERROR = "error_message"
    }
}
