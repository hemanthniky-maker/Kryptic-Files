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
import com.example.model.EditorProject
import com.example.model.EditorTextOverlay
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
        if (project.clips.isEmpty()) {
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
            val totalDurationMs = project.totalDurationMs.coerceAtLeast(200L)
            val targetFps = settings.fps.value

            onProgress(0.06f, "Preparing overlays…")
            val activeOverlays = project.textOverlays.filter {
                it.text.isNotBlank() && it.endMs > it.startMs
            }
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
        val first = project.clips.firstOrNull() ?: return 1080 to 1920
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
        val typeface = runCatching {
            ResourcesCompat.getFont(context, R.font.nunito_sans)
        }.getOrNull() ?: Typeface.DEFAULT_BOLD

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
        val centerY = (height * overlay.normalizedY.coerceIn(0.10f, 0.90f))
        val topY = (centerY - textBlockH / 2f).coerceIn(height * 0.04f, height - textBlockH - height * 0.04f)
        val layoutLeft = (width - maxTextWidth) / 2f

        if (overlay.hasBackgroundPill) {
            val padH = textPx * 0.55f
            val padV = textPx * 0.28f
            val pillLeft = (width - maxLineW) / 2f - padH
            val pillRight = (width + maxLineW) / 2f + padH
            val pillRect = RectF(
                pillLeft.coerceAtLeast(8f),
                (topY - padV).coerceAtLeast(8f),
                pillRight.coerceAtMost(width - 8f),
                (topY + textBlockH + padV).coerceAtMost(height - 8f)
            )
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(190, 8, 8, 10)
            }
            canvas.drawRoundRect(pillRect, textPx * 0.36f, textPx * 0.36f, bgPaint)
        }

        canvas.save()
        canvas.translate(layoutLeft, topY)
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

        val clipCount = project.clips.size
        project.clips.forEach { clip ->
            val ss = fmtSec(clip.trimStartMs)
            val dur = fmtSec(clip.trimmedSourceMs)
            args += listOf("-ss", ss, "-t", dur, "-i", clip.cachePath)
        }

        val activeAudioTracks = project.audioTracks.filter {
            !it.muted && it.volume > 0.001f && File(it.cachePath).exists()
        }
        val audioInputStartIdx = clipCount
        activeAudioTracks.forEach { track ->
            args += listOf("-i", track.cachePath)
        }

        val overlayInputStartIdx = clipCount + activeAudioTracks.size
        overlaySpecs.forEach { (_, file) ->
            args += listOf("-i", file.absolutePath)
        }

        val filterParts = mutableListOf<String>()
        val concatInputs = StringBuilder()
        val maxClipFps = project.clips.maxOfOrNull { it.fps } ?: 30f
        val normalizeFps = targetFps ?: if (clipCount > 1) {
            if (maxClipFps >= 50f) 60 else 30
        } else null

        project.clips.forEachIndexed { i, clip ->
            val vLabel = "v$i"
            val aLabel = "a$i"
            val vChain = buildVideoFilterChain(clip, outW, outH, normalizeFps)
            filterParts += "[$i:v]$vChain[$vLabel]"

            val aChain = buildAudioFilterChain(i, clip)
            filterParts += aChain + "[$aLabel]"

            concatInputs.append("[$vLabel][$aLabel]")
        }

        var currentVLabel: String
        var baseALabel: String
        if (clipCount == 1) {
            currentVLabel = "v0"
            baseALabel = "a0"
        } else {
            filterParts += "${concatInputs}concat=n=$clipCount:v=1:a=1[vcat][acat]"
            currentVLabel = "vcat"
            baseALabel = "acat"
        }

        // Composite PNG text overlays cleanly within clamped project span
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

        // Mix extra audio tracks on top of base clip audio (normalize stereo BEFORE adelay so mono tracks never misalign)
        val finalALabel: String
        if (activeAudioTracks.isEmpty()) {
            finalALabel = baseALabel
        } else {
            val mixRefs = mutableListOf("[$baseALabel]")
            activeAudioTracks.forEachIndexed { idx, track ->
                val inputIdx = audioInputStartIdx + idx
                val trLabel = "atr$idx"
                val delayMs = track.startOffsetMs.coerceIn(0L, (totalDurationMs - 100L).coerceAtLeast(0L))
                val vol = fmtFloat(track.volume.coerceIn(0f, 2f))
                filterParts += "[$inputIdx:a]aformat=sample_fmts=fltp:sample_rates=48000:channel_layouts=stereo,adelay=$delayMs|$delayMs,volume=$vol[$trLabel]"
                mixRefs += "[$trLabel]"
            }
            val totalDurSec = fmtSec(totalDurationMs)
            filterParts += "${mixRefs.joinToString("")}amix=inputs=${mixRefs.size}:duration=first:dropout_transition=0:normalize=0,atrim=0:$totalDurSec,asetpts=PTS-STARTPTS[aout]"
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
            val fpsVal = normalizeFps ?: maxClipFps.roundToInt().coerceIn(24, 60)
            val estBps = ((pixels * fpsVal * 0.12).roundToLong()).coerceIn(3_000_000L, 28_000_000L)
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

        if (targetFps != null) {
            args += listOf("-fps_mode", "cfr", "-r", targetFps.toString())
        }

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

    private fun buildVideoFilterChain(
        clip: EditorClip,
        outW: Int,
        outH: Int,
        normalizeFps: Int?
    ): String {
        val steps = mutableListOf<String>()

        // Rotation
        when (((clip.rotationDeg % 360) + 360) % 360) {
            90 -> steps += "transpose=1"
            180 -> steps += "hflip,vflip"
            270 -> steps += "transpose=2"
        }
        if (clip.flipH) steps += "hflip"
        if (clip.flipV) steps += "vflip"

        // Speed (always subtract STARTPTS so -ss seeks never shift fade/concat timestamps)
        val speed = clip.speed.coerceIn(0.25f, 4f)
        if (kotlin.math.abs(speed - 1f) > 0.01f) {
            steps += "setpts=(PTS-STARTPTS)/${fmtFloat(speed)}"
        } else {
            steps += "setpts=PTS-STARTPTS"
        }

        // Frame scaling + letterbox pad to even H.264 canvas
        steps += "scale=$outW:$outH:force_original_aspect_ratio=decrease"
        steps += "pad=$outW:$outH:(ow-iw)/2:(oh-ih)/2:black"
        steps += "setsar=1"

        if (normalizeFps != null) {
            steps += "fps=$normalizeFps"
        }

        // Color grade
        val g = clip.colorGrade
        if (!g.isNeutral) {
            if (g.brightness != 0f || g.contrast != 1f || g.saturation != 1f) {
                steps += "eq=brightness=${fmtFloat(g.brightness.coerceIn(-0.5f, 0.5f))}" +
                    ":contrast=${fmtFloat(g.contrast.coerceIn(0.5f, 1.8f))}" +
                    ":saturation=${fmtFloat(g.saturation.coerceIn(0f, 2f))}"
            }
            if (kotlin.math.abs(g.warmth) > 0.01f) {
                val w = g.warmth.coerceIn(-1f, 1f)
                val rs = fmtFloat((w * 0.22f).coerceIn(-0.35f, 0.35f))
                val bs = fmtFloat((-w * 0.22f).coerceIn(-0.35f, 0.35f))
                steps += "colorbalance=rs=$rs:bs=$bs"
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

        // Opacity over black obsidian canvas
        val opacity = clip.opacity.coerceIn(0.05f, 1f)
        if (opacity < 0.99f) {
            val opStr = fmtFloat(opacity)
            steps += "colorchannelmixer=rr=$opStr:gg=$opStr:bb=$opStr"
        }

        // Fades
        val effSec = clip.effectiveDurationMs / 1000f
        if (clip.fadeInMs > 50L) {
            val d = fmtFloat((clip.fadeInMs / 1000f).coerceAtMost(effSec / 2f))
            steps += "fade=t=in:st=0:d=$d"
        }
        if (clip.fadeOutMs > 50L) {
            val dVal = (clip.fadeOutMs / 1000f).coerceAtMost(effSec / 2f)
            val stVal = (effSec - dVal).coerceAtLeast(0f)
            steps += "fade=t=out:st=${fmtFloat(stVal)}:d=${fmtFloat(dVal)}"
        }

        steps += "settb=AVTB"
        steps += "format=yuv420p"
        return steps.joinToString(",")
    }

    private fun buildAudioFilterChain(inputIndex: Int, clip: EditorClip): String {
        val effDurSec = fmtSec(clip.effectiveDurationMs)
        if (!clip.hasAudio || clip.muted || clip.volume <= 0.001f) {
            return "anullsrc=channel_layout=stereo:sample_rate=48000,atrim=0:$effDurSec,asetpts=PTS-STARTPTS"
        }
        val trimDurSec = fmtSec(clip.trimmedSourceMs)
        val steps = mutableListOf<String>()
        steps += "atrim=0:$trimDurSec"
        steps += "asetpts=PTS-STARTPTS"
        steps += buildAtempoStages(clip.speed.coerceIn(0.25f, 4f))
        if (kotlin.math.abs(clip.volume - 1f) > 0.01f) {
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
