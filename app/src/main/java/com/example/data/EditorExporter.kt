package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.ReturnCode
import com.example.R
import com.example.explorer.storage.DirectSaveHelper
import com.example.model.EditorClip
import com.example.model.EditorExportSettings
import com.example.model.EditorFonts
import com.example.model.EditorProject
import com.example.model.EditorTextOverlay
import com.example.model.EditorTransitionType
import com.example.util.FileHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object EditorExporter {

    data class ExportResult(
        val succeeded: Boolean,
        val cancelled: Boolean,
        val outputUri: Uri? = null,
        val displayName: String = "",
        val destinationLabel: String = "Movies/Kryptic Files",
        val errorMessage: String? = null
    )

    suspend fun exportProject(
        context: Context,
        project: EditorProject,
        settings: EditorExportSettings,
        onSessionCreated: (Long) -> Unit,
        onProgress: (Float, String) -> Unit
    ): ExportResult = withContext(Dispatchers.IO) {
        if (project.clips.isEmpty() && project.audioTracks.isEmpty() && project.textOverlays.isEmpty()) {
            return@withContext ExportResult(
                succeeded = false,
                cancelled = false,
                errorMessage = "Add at least one clip before exporting."
            )
        }

        val tempDir = File(context.cacheDir, "editor_export_${UUID.randomUUID().toString().take(8)}")
        tempDir.mkdirs()
        val tempOutputFile = File(tempDir, "render.mp4")

        try {
            onProgress(0.02f, "Initializing render engine…")
            MediaProcessor.ensureEngineInitialized()

            val (outW, outH) = estimateOutputDimensions(project, settings)
            val totalDurationMs = project.totalDurationMs.coerceAtLeast(300L)
            val targetFps = settings.fps.value

            onProgress(0.06f, "Preparing overlays…")
            val textOrder = project.textTracks.associate { it.id to it.orderIndex }
            val activeOverlays = project.textOverlays
                .filter {
                    project.isTrackVisible(it.trackId) && it.text.isNotBlank() && it.endMs > it.startMs
                }
                .sortedWith(compareBy({ textOrder[it.trackId] ?: 0 }, { it.startMs }))

            val overlayFiles = activeOverlays.mapIndexed { idx, overlay ->
                renderOverlayPng(context, overlay, outW, outH, File(tempDir, "ov_$idx.png"))
            }

            val useHw = settings.useHardwareEncoder
            onProgress(0.09f, if (useHw) "Encoding (Hardware)…" else "Encoding…")

            var run = executeRenderAttempt(
                project = project,
                settings = settings,
                overlaySpecs = activeOverlays.zip(overlayFiles),
                outW = outW,
                outH = outH,
                targetFps = targetFps,
                totalDurationMs = totalDurationMs,
                outputPath = tempOutputFile.absolutePath,
                useHardwareEncoder = useHw,
                onSessionCreated = onSessionCreated,
                onProgress = { pct ->
                    onProgress(0.09f + pct * 0.84f, if (useHw) "Encoding (Hardware)…" else "Rendering timeline…")
                }
            )

            // Fallback to software libx264 if hardware MediaCodec rejects the graph
            if (!run.succeeded && !run.cancelled && useHw) {
                runCatching { tempOutputFile.delete() }
                onProgress(0.10f, "Retrying with software encoder…")
                run = executeRenderAttempt(
                    project = project,
                    settings = settings,
                    overlaySpecs = activeOverlays.zip(overlayFiles),
                    outW = outW,
                    outH = outH,
                    targetFps = targetFps,
                    totalDurationMs = totalDurationMs,
                    outputPath = tempOutputFile.absolutePath,
                    useHardwareEncoder = false,
                    onSessionCreated = onSessionCreated,
                    onProgress = { pct ->
                        onProgress(0.10f + pct * 0.83f, "Rendering timeline…")
                    }
                )
            }

            if (run.cancelled) {
                return@withContext ExportResult(succeeded = false, cancelled = true)
            }
            if (!run.succeeded || !tempOutputFile.exists() || tempOutputFile.length() == 0L) {
                return@withContext ExportResult(
                    succeeded = false,
                    cancelled = false,
                    errorMessage = run.errorMessage ?: "Export failed to produce a valid MP4."
                )
            }

            val customDir = settings.exportFolderPath
                ?.let { File(it) }
                ?.takeIf { it.exists() && it.isDirectory && it.canWrite() }
            val destLabel = if (customDir != null) {
                DirectSaveHelper.displayFolderName(customDir)
            } else {
                "Movies/Kryptic Files"
            }

            onProgress(0.95f, "Saving to $destLabel…")
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val safeTitle = project.title
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .trim('_', '.', '-')
                .take(36)
                .ifBlank { "kryptic_edit" }
            val exportName = "${safeTitle}_${stamp}.mp4"
            val outputUri = if (customDir != null) {
                FileHelper.exportToCustomFolder(context, tempOutputFile, customDir, exportName)
            } else {
                FileHelper.exportToMediaStore(context, tempOutputFile, exportName)
            }

            onProgress(1f, "Export complete")
            ExportResult(
                succeeded = true,
                cancelled = false,
                outputUri = outputUri,
                displayName = exportName,
                destinationLabel = destLabel
            )
        } catch (t: Throwable) {
            ExportResult(
                succeeded = false,
                cancelled = false,
                errorMessage = t.message ?: "Unexpected export error."
            )
        } finally {
            runCatching { tempDir.deleteRecursively() }
        }
    }

    fun cancel(sessionId: Long?) {
        if (sessionId != null) {
            runCatching { FFmpegKit.cancel(sessionId) }
        } else {
            runCatching { FFmpegKit.cancel() }
        }
    }

    fun estimateOutputDimensions(
        project: EditorProject,
        settings: EditorExportSettings
    ): Pair<Int, Int> {
        val first = project.clips.minByOrNull { it.timelineStartMs } ?: return 1080 to 1920
        val rotated = first.rotationDeg % 180 != 0
        val srcW = (if (rotated) first.height else first.width).coerceAtLeast(320)
        val srcH = (if (rotated) first.width else first.height).coerceAtLeast(320)
        val targetRatio = project.aspectRatio.ratio ?: (srcW.toFloat() / srcH.toFloat())

        val sourceShort = minOf(srcW, srcH)
        val shortSide = settings.resolution.maxShortSide ?: minOf(sourceShort, 2160)

        val rawW: Int
        val rawH: Int
        if (targetRatio >= 1f) {
            rawH = shortSide
            rawW = (shortSide * targetRatio).roundToInt()
        } else {
            rawW = shortSide
            rawH = (shortSide / targetRatio).roundToInt()
        }

        val evenW = makeEven(rawW.coerceIn(320, 3840))
        val evenH = makeEven(rawH.coerceIn(320, 3840))
        return evenW to evenH
    }

    private fun makeEven(v: Int): Int = if (v % 2 == 0) v else v - 1

    private fun renderOverlayPng(
        context: Context,
        overlay: EditorTextOverlay,
        width: Int,
        height: Int,
        outFile: File
    ): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val scaleFactor = minOf(width, height) / 360f
        val textPx = (overlay.fontSizeSp * scaleFactor * 0.92f).coerceIn(22f, height * 0.14f)
        val typeface = EditorFonts.androidTypeface(context, overlay.fontKey)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = overlay.colorHex.toInt()
            textSize = textPx
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            if (!overlay.hasBackgroundPill) {
                setShadowLayer(textPx * 0.18f, 0f, textPx * 0.06f, Color.argb(200, 0, 0, 0))
            }
        }

        val maxTextWidth = (width * 0.84f).roundToInt().coerceAtLeast(100)
        val staticLayout = StaticLayout.Builder.obtain(
            overlay.text,
            0,
            overlay.text.length,
            textPaint,
            maxTextWidth
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.15f)
            .setIncludePad(false)
            .build()

        var maxLineW = 0f
        for (line in 0 until staticLayout.lineCount) {
            maxLineW = max(maxLineW, staticLayout.getLineWidth(line))
        }
        val textBlockH = staticLayout.height.toFloat()
        val centerX = (width * overlay.normalizedX.coerceIn(0.08f, 0.92f))
        val centerY = (height * overlay.normalizedY.coerceIn(0.08f, 0.92f))
        val userScale = overlay.scale.coerceIn(0.4f, 3.0f)
        val rotDeg = overlay.rotationDeg.coerceIn(-180f, 180f)

        canvas.save()
        canvas.translate(centerX, centerY)
        canvas.rotate(rotDeg)
        canvas.scale(userScale, userScale)

        if (overlay.hasBackgroundPill) {
            val padH = textPx * overlay.pillPaddingHFactor.coerceIn(0.1f, 1.6f)
            val padV = textPx * overlay.pillPaddingVFactor.coerceIn(0.05f, 1.0f)
            val pillRect = RectF(
                -maxLineW / 2f - padH,
                -textBlockH / 2f - padV,
                maxLineW / 2f + padH,
                textBlockH / 2f + padV
            )
            val rawColor = overlay.pillColorHex.toInt()
            val alphaInt = (overlay.pillOpacity.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            val corner = textPx * overlay.pillCornerRadiusFactor.coerceIn(0f, 1.0f)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alphaInt, Color.red(rawColor), Color.green(rawColor), Color.blue(rawColor))
            }
            canvas.drawRoundRect(pillRect, corner, corner, bgPaint)
        }

        canvas.translate(-maxTextWidth / 2f, -textBlockH / 2f)
        staticLayout.draw(canvas)
        canvas.restore()

        FileOutputStream(outFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return outFile
    }

    private data class AttemptResult(
        val succeeded: Boolean,
        val cancelled: Boolean,
        val errorMessage: String? = null
    )

    private suspend fun executeRenderAttempt(
        project: EditorProject,
        settings: EditorExportSettings,
        overlaySpecs: List<Pair<EditorTextOverlay, File>>,
        outW: Int,
        outH: Int,
        targetFps: Int?,
        totalDurationMs: Long,
        outputPath: String,
        useHardwareEncoder: Boolean,
        onSessionCreated: (Long) -> Unit,
        onProgress: (Float) -> Unit
    ): AttemptResult = suspendCancellableCoroutine { continuation ->
        val args = mutableListOf(
            "-y",
            "-hide_banner",
            "-nostdin"
        )

        val videoOrder = project.videoTracks.associate { it.id to it.orderIndex }
        val visibleClips = project.clips
            .filter { project.isTrackVisible(it.trackId) && File(it.effectivePlaybackPath).exists() }
            .sortedWith(compareBy({ videoOrder[it.trackId] ?: 0 }, { it.timelineStartMs }))

        visibleClips.forEach { clip ->
            if (clip.isImage) {
                args += listOf("-loop", "1", "-t", fmtSec(clip.effectiveDurationMs), "-i", clip.effectivePlaybackPath)
            } else {
                val ss = fmtSec(clip.trimStartMs)
                val dur = fmtSec(clip.trimmedSourceMs)
                args += listOf("-ss", ss, "-t", dur, "-i", clip.effectivePlaybackPath)
            }
        }

        val activeAudioClips = project.audioTracks.filter {
            !project.isTrackMuted(it.trackId) &&
                !it.muted &&
                it.volume > 0.001f &&
                File(it.effectivePlaybackPath).exists()
        }
        val audioInputStartIdx = visibleClips.size
        activeAudioClips.forEach { track ->
            val ss = fmtSec(track.trimStartMs)
            val dur = fmtSec(track.trimmedSourceMs)
            args += listOf("-ss", ss, "-t", dur, "-i", track.effectivePlaybackPath)
        }

        val overlayInputStartIdx = visibleClips.size + activeAudioClips.size
        overlaySpecs.forEach { (_, file) ->
            args += listOf("-i", file.absolutePath)
        }

        val maxClipFps = visibleClips.filterNot { it.isImage }.maxOfOrNull { it.fps } ?: 30f
        val renderFps = targetFps ?: if (maxClipFps >= 50f) 60 else 30
        val totalDurSec = fmtSec(totalDurationMs)

        val filterParts = mutableListOf<String>()
        filterParts += "color=c=black:s=${outW}x${outH}:r=$renderFps:d=$totalDurSec,format=yuv420p[vbase]"
        filterParts += "anullsrc=channel_layout=stereo:sample_rate=48000,atrim=0:$totalDurSec,asetpts=PTS-STARTPTS[abase]"

        var currentVLabel = "vbase"
        val audioMixRefs = mutableListOf("[abase]")

        // Precompute outgoing tail hold durations so adjacent clips remain visible under incoming transitions
        val tailHoldMsByClipId = mutableMapOf<String, Long>()
        visibleClips.groupBy { it.trackId }.values.forEach { trClips ->
            val sorted = trClips.sortedBy { it.timelineStartMs }
            for (k in 0 until sorted.lastIndex) {
                val cur = sorted[k]
                val nxt = sorted[k + 1]
                val flush = (nxt.timelineStartMs - cur.timelineEndMs) in -50L..120L
                val isDual = nxt.transitionInType != EditorTransitionType.NONE &&
                    nxt.transitionInType != EditorTransitionType.DIP_BLACK &&
                    nxt.transitionInType != EditorTransitionType.DIP_WHITE
                if (flush && isDual && nxt.transitionInDurationMs >= 100L) {
                    val hold = nxt.transitionInDurationMs.coerceAtMost(nxt.effectiveDurationMs / 2L)
                    tailHoldMsByClipId[cur.id] = hold
                }
            }
        }

        // Layer each visible visual clip onto its exact timeline position & track stacking order
        visibleClips.forEachIndexed { i, clip ->
            val vLabel = "vc$i"
            val vOutLabel = "vcomp$i"
            val tailHoldMs = tailHoldMsByClipId[clip.id] ?: 0L
            val startSec = fmtSec(clip.timelineStartMs)
            val endSec = fmtSec((clip.timelineEndMs + tailHoldMs).coerceAtMost(totalDurationMs))

            val vChain = buildTimelineVideoFilterChain(
                clip = clip,
                outW = outW,
                outH = outH,
                renderFps = renderFps,
                timelineStartSec = startSec,
                tailHoldSec = if (tailHoldMs > 0L) fmtSec(tailHoldMs) else null
            )
            val ox = fmtFloat(clip.offsetXFraction.coerceIn(-1f, 1f))
            val oy = fmtFloat(clip.offsetYFraction.coerceIn(-1f, 1f))
            val transType = clip.transitionInType
            val td = fmtFloat((clip.transitionInDurationMs / 1000f).coerceAtMost((clip.effectiveDurationMs / 1000f) / 2f).coerceAtLeast(0.1f))
            val hasTrans = transType != EditorTransitionType.NONE && clip.transitionInDurationMs >= 100L

            val xExpr = when {
                hasTrans && transType == EditorTransitionType.SLIDE_LEFT ->
                    "(W-w)/2+(W*$ox)+W*(1-min(1,max(0,(t-$startSec)/$td)))"
                hasTrans && transType == EditorTransitionType.SLIDE_RIGHT ->
                    "(W-w)/2+(W*$ox)-W*(1-min(1,max(0,(t-$startSec)/$td)))"
                else -> "(W-w)/2+(W*$ox)"
            }
            val yExpr = "(H-h)/2+(H*$oy)"

            filterParts += "[$i:v]$vChain[$vLabel]"

            if (hasTrans && transType == EditorTransitionType.WIPE_LEFT) {
                val clipDurSec = fmtSec(clip.effectiveDurationMs + tailHoldMs)
                val wmBg = "wmbg$i"
                val wmFg = "wmfg$i"
                val wMask = "wmask$i"
                val vPlaced = "vpl$i"
                val vMasked = "vmask$i"
                filterParts += "color=c=black:s=${outW}x${outH}:r=$renderFps:d=$totalDurSec,format=gray[$wmBg]"
                filterParts += "color=c=white:s=${outW}x${outH}:r=$renderFps:d=$clipDurSec,format=gray,setpts=PTS+$startSec/TB[$wmFg]"
                filterParts += "[$wmBg][$wmFg]overlay=x='-W+W*min(1,max(0,(t-$startSec)/$td))':y=0:eof_action=pass,format=gray[$wMask]"
                filterParts += "color=c=black@0.0:s=${outW}x${outH}:r=$renderFps:d=$totalDurSec,format=yuva420p[$vPlaced]"
                val vCanvas = "vcan$i"
                filterParts += "[$vPlaced][$vLabel]overlay=x='$xExpr':y='$yExpr':enable='between(t,$startSec,$endSec)':eof_action=pass[$vCanvas]"
                filterParts += "[$vCanvas][$wMask]alphamerge[$vMasked]"
                filterParts += "[$currentVLabel][$vMasked]overlay=0:0:enable='between(t,$startSec,$endSec)':eof_action=pass[$vOutLabel]"
            } else {
                filterParts += "[$currentVLabel][$vLabel]overlay=x='$xExpr':y='$yExpr':enable='between(t,$startSec,$endSec)':eof_action=pass[$vOutLabel]"
            }
            currentVLabel = vOutLabel

            if (!clip.hasDetachedAudio && !project.isTrackMuted(clip.trackId) && !clip.isImage && clip.hasAudio && !clip.muted && clip.volume > 0.001f) {
                val aLabel = "aclip$i"
                filterParts += buildTimelineClipAudioChain(i, clip) + "[$aLabel]"
                audioMixRefs += "[$aLabel]"
            }
        }

        // Composite PNG text overlays cleanly across visible text tracks
        overlaySpecs.forEachIndexed { idx, (overlay, _) ->
            val inputIdx = overlayInputStartIdx + idx
            val nextLabel = "vov$idx"
            val clampedStart = overlay.startMs.coerceIn(0L, (totalDurationMs - 100L).coerceAtLeast(0L))
            val clampedEnd = overlay.endMs.coerceIn(clampedStart + 100L, totalDurationMs)
            val startSec = fmtSec(clampedStart)
            val endSec = fmtSec(clampedEnd)
            filterParts += "[$currentVLabel][$inputIdx:v]overlay=0:0:enable='between(t,$startSec,$endSec)'[$nextLabel]"
            currentVLabel = nextLabel
        }

        filterParts += "[$currentVLabel]format=yuv420p[vfinal]"
        currentVLabel = "vfinal"

        // Mix extra trimmed/positioned audio clips across all unmuted audio tracks
        activeAudioClips.forEachIndexed { idx, track ->
            val inputIdx = audioInputStartIdx + idx
            val trLabel = "aext$idx"
            val trimDurSec = fmtSec(track.trimmedSourceMs)
            val steps = mutableListOf(
                "atrim=0:$trimDurSec",
                "asetpts=PTS-STARTPTS"
            )
            if (abs(track.speed - 1f) > 0.01f) {
                steps += buildAtempoStages(track.speed.coerceIn(0.25f, 4f))
            }
            if (abs(track.volume - 1f) > 0.01f) {
                steps += "volume=${fmtFloat(track.volume.coerceIn(0f, 2f))}"
            }
            val effSecFloat = track.trimmedDurationMs / 1000f
            if (track.fadeInMs > 50L) {
                val d = fmtFloat((track.fadeInMs / 1000f).coerceAtMost(effSecFloat / 2f))
                steps += "afade=t=in:st=0:d=$d"
            }
            if (track.fadeOutMs > 50L) {
                val dVal = (track.fadeOutMs / 1000f).coerceAtMost(effSecFloat / 2f)
                val stVal = (effSecFloat - dVal).coerceAtLeast(0f)
                steps += "afade=t=out:st=${fmtFloat(stVal)}:d=${fmtFloat(dVal)}"
            }
            steps += "aformat=sample_fmts=fltp:sample_rates=48000:channel_layouts=stereo"
            if (track.startOffsetMs > 0L) {
                val delayMs = track.startOffsetMs.coerceAtLeast(0L)
                steps += "adelay=$delayMs|$delayMs"
            }
            filterParts += "[$inputIdx:a]${steps.joinToString(",")}[$trLabel]"
            audioMixRefs += "[$trLabel]"
        }

        val finalALabel: String
        if (audioMixRefs.size == 1) {
            finalALabel = "abase"
        } else {
            filterParts += "${audioMixRefs.joinToString("")}amix=inputs=${audioMixRefs.size}:duration=first:dropout_transition=0:normalize=0,atrim=0:$totalDurSec,asetpts=PTS-STARTPTS[aout]"
            finalALabel = "aout"
        }

        args += listOf(
            "-filter_complex", filterParts.joinToString(";"),
            "-map", "[$currentVLabel]",
            "-map", "[$finalALabel]"
        )

        if (settings.stripMetadata) {
            args += listOf(
                "-map_metadata", "-1",
                "-map_chapters", "-1",
                "-fflags", "+bitexact"
            )
        }

        if (useHardwareEncoder) {
            val pixels = outW.toLong() * outH.toLong()
            val estBps = ((pixels * renderFps * 0.12).roundToLong()).coerceIn(3_000_000L, 28_000_000L)
            args += listOf(
                "-c:v", "h264_mediacodec",
                "-b:v", "${estBps / 1000L}k",
                "-pix_fmt", "yuv420p"
            )
        } else {
            args += listOf(
                "-c:v", "libx264",
                "-preset", "medium",
                "-crf", settings.crf.coerceIn(14, 28).toString(),
                "-pix_fmt", "yuv420p"
            )
        }

        args += listOf("-fps_mode", "cfr", "-r", renderFps.toString())

        args += listOf(
            "-c:a", "aac",
            "-b:a", "192k",
            "-ar", "48000",
            "-movflags", "+faststart",
            outputPath
        )

        val timeRegex = Regex("""time=(\d+):(\d+):(\d+(?:\.\d+)?)""")
        val session = FFmpegKit.executeWithArgumentsAsync(
            args.toTypedArray(),
            { finished ->
                val rc = finished.returnCode
                val result = when {
                    ReturnCode.isSuccess(rc) -> AttemptResult(succeeded = true, cancelled = false)
                    ReturnCode.isCancel(rc) -> AttemptResult(succeeded = false, cancelled = true)
                    else -> {
                        val tail = finished.allLogsAsString
                            ?.lines()
                            ?.takeLast(8)
                            ?.joinToString("\n")
                            ?.trim()
                            .orEmpty()
                        AttemptResult(
                            succeeded = false,
                            cancelled = false,
                            errorMessage = tail.ifBlank { "Export failed (code ${rc?.value ?: -1})." }
                        )
                    }
                }
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            },
            { log ->
                val line = log.message ?: return@executeWithArgumentsAsync
                timeRegex.find(line)?.let { match ->
                    val hrs = match.groupValues[1].toLongOrNull() ?: 0L
                    val min = match.groupValues[2].toLongOrNull() ?: 0L
                    val sec = match.groupValues[3].toDoubleOrNull() ?: 0.0
                    val processedMs = ((hrs * 3600L + min * 60L) * 1000L) + (sec * 1000.0).roundToLong()
                    onProgress((processedMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 0.99f))
                }
            },
            { stats ->
                val timeMs = stats.time.toLong().coerceAtLeast(0L)
                onProgress((timeMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 0.99f))
            }
        )

        val sessionId = session.sessionId
        onSessionCreated(sessionId)

        continuation.invokeOnCancellation {
            runCatching { FFmpegKit.cancel(sessionId) }
            runCatching { FFmpegKitConfig.clearSessions() }
        }
    }

    private fun buildTimelineVideoFilterChain(
        clip: EditorClip,
        outW: Int,
        outH: Int,
        renderFps: Int,
        timelineStartSec: String,
        tailHoldSec: String? = null
    ): String {
        val steps = mutableListOf<String>()

        when (((clip.rotationDeg % 360) + 360) % 360) {
            90 -> steps += "transpose=1"
            180 -> steps += "hflip,vflip"
            270 -> steps += "transpose=2"
        }
        if (clip.flipH) steps += "hflip"
        if (clip.flipV) steps += "vflip"

        val speed = if (clip.isImage) 1f else clip.speed.coerceIn(0.25f, 4f)
        if (!clip.isImage && abs(speed - 1f) > 0.01f) {
            steps += "setpts=(PTS-STARTPTS)/${fmtFloat(speed)}"
        } else {
            steps += "setpts=PTS-STARTPTS"
        }

        steps += "scale=$outW:$outH:force_original_aspect_ratio=decrease"
        steps += "setsar=1"
        steps += "fps=$renderFps"

        val userScale = clip.scale.coerceIn(0.20f, 4.0f)
        if (abs(userScale - 1f) > 0.01f) {
            val sf = fmtFloat(userScale)
            steps += "scale='max(16,trunc(iw*$sf/2)*2)':'max(16,trunc(ih*$sf/2)*2)'"
        }

        val g = clip.colorGrade
        if (!g.isNeutral) {
            val bands = g.normalizedBands()
            val avgHueDeg = (bands.map { it.hue }.average().toFloat() * 35f).coerceIn(-90f, 90f)
            val avgHslSat = bands.map { it.saturation }.average().toFloat()
            val avgHslLum = bands.map { it.luminance }.average().toFloat()

            val netBrightness = (g.brightness + (g.shadows + g.highlights) * 0.14f + avgHslLum * 0.16f)
                .coerceIn(-0.5f, 0.5f)
            val netContrast = g.contrast.coerceIn(0.5f, 1.8f)
            val netSaturation = (g.saturation * (1f + avgHslSat * 0.45f)).coerceIn(0f, 2.5f)
            val netGamma = (1f + g.highlights * 0.25f - g.shadows * 0.25f).coerceIn(0.45f, 2.2f)

            if (abs(netBrightness) > 0.005f || abs(netContrast - 1f) > 0.005f || abs(netSaturation - 1f) > 0.005f || abs(netGamma - 1f) > 0.01f) {
                steps += "eq=brightness=${fmtFloat(netBrightness)}" +
                    ":contrast=${fmtFloat(netContrast)}" +
                    ":saturation=${fmtFloat(netSaturation)}" +
                    ":gamma=${fmtFloat(netGamma)}"
            }
            if (abs(g.warmth) > 0.01f || abs(g.tint) > 0.01f) {
                val w = g.warmth.coerceIn(-1f, 1f)
                val t = g.tint.coerceIn(-1f, 1f)
                val rs = fmtFloat((w * 0.22f + t * 0.08f).coerceIn(-0.45f, 0.45f))
                val gs = fmtFloat((-t * 0.18f).coerceIn(-0.45f, 0.45f))
                val bs = fmtFloat((-w * 0.22f + t * 0.08f).coerceIn(-0.45f, 0.45f))
                steps += "colorbalance=rs=$rs:gs=$gs:bs=$bs"
            }
            if (abs(avgHueDeg) > 0.5f) {
                steps += "hue=h=${fmtFloat(avgHueDeg)}"
            }
            if (g.sharpen > 0.01f) {
                val amt = fmtFloat((g.sharpen * 1.4f).coerceIn(0.1f, 1.5f))
                steps += "unsharp=5:5:$amt"
            }
            if (g.vignette > 0.01f) {
                val angle = fmtFloat((0.20f + g.vignette * 0.72f).coerceIn(0.2f, 1.0f))
                steps += "vignette=angle=$angle"
            }
        }

        // Convert to alpha-capable stream so fades, free rotation, and track opacity composite cleanly over canvas/lower tracks
        steps += "format=yuva420p"

        val freeDeg = clip.freeRotationDeg.coerceIn(-180f, 180f)
        if (abs(freeDeg) > 0.1f) {
            val radStr = String.format(Locale.US, "%.5f", freeDeg * Math.PI / 180.0)
            steps += "rotate=$radStr:ow='rotw($radStr)':oh='roth($radStr)':fillcolor=black@0.0"
        }

        val opacity = clip.opacity.coerceIn(0.05f, 1f)
        if (opacity < 0.99f) {
            steps += "colorchannelmixer=aa=${fmtFloat(opacity)}"
        }

        val effSec = clip.effectiveDurationMs / 1000f
        if (clip.fadeInMs > 50L) {
            val d = fmtFloat((clip.fadeInMs / 1000f).coerceAtMost(effSec / 2f))
            steps += "fade=t=in:st=0:d=$d:alpha=1"
        }
        if (clip.transitionInType != EditorTransitionType.NONE && clip.transitionInDurationMs >= 100L) {
            val td = fmtFloat((clip.transitionInDurationMs / 1000f).coerceAtMost(effSec / 2f).coerceAtLeast(0.1f))
            when (clip.transitionInType) {
                EditorTransitionType.DIP_BLACK -> steps += "fade=t=in:st=0:d=$td:color=black"
                EditorTransitionType.DIP_WHITE -> steps += "fade=t=in:st=0:d=$td:color=white"
                EditorTransitionType.CROSSFADE -> steps += "fade=t=in:st=0:d=$td:alpha=1"
                EditorTransitionType.ZOOM -> {
                    steps += "scale=w='max(2,trunc(iw*(1.35-0.35*min(1,t/$td))/2)*2)':h='max(2,trunc(ih*(1.35-0.35*min(1,t/$td))/2)*2)':eval=frame"
                    steps += "fade=t=in:st=0:d=$td:alpha=1"
                }
                // SLIDE_LEFT, SLIDE_RIGHT, and WIPE_LEFT are animated cleanly at overlay/mask time
                EditorTransitionType.SLIDE_LEFT,
                EditorTransitionType.SLIDE_RIGHT,
                EditorTransitionType.WIPE_LEFT,
                EditorTransitionType.NONE -> Unit
            }
        }
        if (clip.fadeOutMs > 50L) {
            val dVal = (clip.fadeOutMs / 1000f).coerceAtMost(effSec / 2f)
            val stVal = (effSec - dVal).coerceAtLeast(0f)
            steps += "fade=t=out:st=${fmtFloat(stVal)}:d=${fmtFloat(dVal)}:alpha=1"
        }

        if (tailHoldSec != null) {
            steps += "tpad=stop_mode=clone:stop_duration=$tailHoldSec"
        }

        steps += "settb=AVTB"
        // Shift clip's PTS to its exact timeline start timestamp so overlay matches timeline clock
        if ((clip.timelineStartMs) > 0L) {
            steps += "setpts=PTS+$timelineStartSec/TB"
        }
        return steps.joinToString(",")
    }

    private fun buildTimelineClipAudioChain(inputIndex: Int, clip: EditorClip): String {
        val trimDurSec = fmtSec(clip.trimmedSourceMs)
        val steps = mutableListOf<String>()
        steps += "atrim=0:$trimDurSec"
        steps += "asetpts=PTS-STARTPTS"
        steps += buildAtempoStages(clip.speed.coerceIn(0.25f, 4f))
        if (abs(clip.volume - 1f) > 0.01f) {
            steps += "volume=${fmtFloat(clip.volume.coerceIn(0f, 2f))}"
        }
        val effSecFloat = clip.effectiveDurationMs / 1000f
        if (clip.fadeInMs > 50L) {
            val d = fmtFloat((clip.fadeInMs / 1000f).coerceAtMost(effSecFloat / 2f))
            steps += "afade=t=in:st=0:d=$d"
        }
        if (clip.fadeOutMs > 50L) {
            val dVal = (clip.fadeOutMs / 1000f).coerceAtMost(effSecFloat / 2f)
            val stVal = (effSecFloat - dVal).coerceAtLeast(0f)
            steps += "afade=t=out:st=${fmtFloat(stVal)}:d=${fmtFloat(dVal)}"
        }
        steps += "aformat=sample_fmts=fltp:sample_rates=48000:channel_layouts=stereo"
        if (clip.timelineStartMs > 0L) {
            val delayMs = clip.timelineStartMs
            steps += "adelay=$delayMs|$delayMs"
        }
        return "[$inputIndex:a]${steps.joinToString(",")}"
    }

    private fun buildAtempoStages(speed: Float): String {
        var remaining = speed
        val stages = mutableListOf<String>()
        while (remaining > 2.0f) {
            stages += "atempo=2.0"
            remaining /= 2.0f
        }
        while (remaining < 0.5f) {
            stages += "atempo=0.5"
            remaining /= 0.5f
        }
        stages += "atempo=${fmtFloat(remaining.coerceIn(0.5f, 2.0f))}"
        return stages.joinToString(",")
    }

    private fun fmtSec(ms: Long): String =
        String.format(Locale.US, "%.3f", ms.coerceAtLeast(0L) / 1000.0)

    private fun fmtFloat(value: Float): String =
        String.format(Locale.US, "%.3f", value)
}
