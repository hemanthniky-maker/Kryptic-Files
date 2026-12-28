package com.example.data

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.example.model.CleaningMode
import com.example.model.CleaningOptions
import com.example.model.MetadataTag
import com.example.model.TagScope
import com.example.model.VideoProbeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToLong

object MediaProcessor {

    private val aiProvenanceKeywords = setOf(
        "aigc",
        "contentproducer",
        "contentpropagator",
        "produceid",
        "reservedcode",
        "kling",
        "c2pa",
        "jumbf",
        "midjourney",
        "sora",
        "runway",
        "pika",
        "luma",
        "veo",
        "hailuo",
        "minimax",
        "seedance",
        "gen_ai",
        "genai",
        "ai_generated",
        "provenance",
        "manifest",
        "digitalSourceType".lowercase(Locale.US),
        "trainedalgorithmicmedia",
        "com.apple.quicktime.artwork",
        "claim_generator"
    )

    private val highlightedTagKeywords = aiProvenanceKeywords + setOf(
        "encoder",
        "comment",
        "software",
        "description",
        "handler_name",
        "creation_time",
        "location",
        "gps",
        "artist",
        "author",
        "copyright",
        "title",
        "make",
        "model",
        "com.apple.quicktime",
        "compatible_brands"
    )

    data class ExecutionProgress(
        val percent: Float,
        val processedMs: Long,
        val speedLabel: String
    )

    data class ExecutionResult(
        val succeeded: Boolean,
        val cancelled: Boolean,
        val usedHardwareEncoder: Boolean,
        val elapsedMs: Long,
        val errorMessage: String? = null
    )

    private val probeMutex = Mutex()
    private val initLock = Any()

    @Volatile
    private var engineInitDone = false

    private var engineInitFailure: Throwable? = null

    /**
     * Loads native FFmpeg/FFmpegKit libraries in dependency order on a single
     * synchronized path to prevent concurrent <clinit> races on FFmpegKitConfig.
     */
    fun ensureEngineInitialized() {
        if (engineInitDone) {
            engineInitFailure?.let { throw it }
            return
        }
        synchronized(initLock) {
            if (engineInitDone) {
                engineInitFailure?.let { throw it }
                return
            }
            try {
                // Pre-load shared libraries explicitly so OEM dynamic linkers resolve
                // transitive dependencies (e.g., libc++_shared.so) before libffmpegkit.so.
                val orderedLibs = listOf(
                    "c++_shared",
                    "avutil",
                    "swscale",
                    "swresample",
                    "avcodec",
                    "avformat",
                    "avfilter",
                    "avdevice",
                    "ffmpegkit_abidetect",
                    "ffmpegkit"
                )
                for (lib in orderedLibs) {
                    runCatching { System.loadLibrary(lib) }
                }
                // Trigger FFmpegKitConfig static initialization once under lock.
                FFmpegKitConfig.getVersion()
                engineInitFailure = null
            } catch (t: Throwable) {
                engineInitFailure = t
                throw t
            } finally {
                engineInitDone = true
            }
        }
    }

    private fun formatThrowable(t: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = t
        var depth = 0
        while (current != null && depth < 3) {
            val type = current.javaClass.simpleName.ifBlank { "Error" }
            val msg = current.message?.takeIf { it.isNotBlank() }
            parts += if (msg != null) "$type: $msg" else type
            current = current.cause?.takeIf { it !== current }
            depth++
        }
        return parts.joinToString(" → ")
    }

    suspend fun probeVideo(filePath: String): Result<VideoProbeInfo> = withContext(Dispatchers.IO) {
        probeMutex.withLock {
            try {
                val file = File(filePath)
                if (!file.exists()) error("Video file not found on cache.")

                ensureEngineInitialized()

                val args = arrayOf(
                    "-v", "quiet",
                    "-print_format", "json",
                    "-show_format",
                    "-show_streams",
                    "-show_chapters",
                    filePath
                )
                val session = FFprobeKit.executeWithArguments(args)
                val output = session.output.orEmpty()
                if (!ReturnCode.isSuccess(session.returnCode) || output.isBlank()) {
                    val hint = session.allLogsAsString?.takeLast(240)?.trim().orEmpty()
                    error(if (hint.isNotBlank()) "ffprobe failed: $hint" else "ffprobe could not read this container.")
                }
                Result.success(parseProbeJson(output, file.length()))
            } catch (t: Throwable) {
                Result.failure(RuntimeException(formatThrowable(t), t))
            }
        }
    }

    internal fun parseProbeJson(rawJson: String, fallbackSizeBytes: Long): VideoProbeInfo {
        val root = JSONObject(rawJson)
        val tags = mutableListOf<MetadataTag>()

        val formatObj = root.optJSONObject("format")
        val containerFormat = formatObj?.optString("format_name").orEmpty()
            .split(',')
            .firstOrNull()
            .orEmpty()
            .ifBlank { "mp4" }
        val durationSec = formatObj?.optString("duration")?.toDoubleOrNull() ?: 0.0
        val fileSizeBytes = formatObj?.optString("size")?.toLongOrNull() ?: fallbackSizeBytes
        val formatBitrate = formatObj?.optString("bit_rate")?.toLongOrNull() ?: 0L

        formatObj?.optJSONObject("tags")?.let { tagObj ->
            collectTags(TagScope.CONTAINER, tagObj, tags)
        }

        val streamsArr = root.optJSONArray("streams")
        var width = 0
        var height = 0
        var fps = 0.0
        var videoCodec = "unknown"
        var pixelFormat = ""
        var videoBitrate = 0L
        var videoDurationSec = 0.0
        var audioCodec: String? = null
        var audioSampleRate = 0
        var audioChannels = 0
        var hasAudio = false
        var extraStreamCount = 0

        if (streamsArr != null) {
            for (i in 0 until streamsArr.length()) {
                val s = streamsArr.optJSONObject(i) ?: continue
                when (s.optString("codec_type")) {
                    "video" -> {
                        if (width == 0) {
                            width = s.optInt("width", 0)
                            height = s.optInt("height", 0)
                            videoCodec = s.optString("codec_name", "unknown")
                            pixelFormat = s.optString("pix_fmt", "")
                            videoBitrate = s.optString("bit_rate").toLongOrNull() ?: 0L
                            videoDurationSec = s.optString("duration").toDoubleOrNull() ?: 0.0
                            fps = parseFrameRate(s.optString("avg_frame_rate"))
                                .takeIf { it > 0.0 }
                                ?: parseFrameRate(s.optString("r_frame_rate"))
                        }
                        s.optJSONObject("tags")?.let { tagObj ->
                            collectTags(TagScope.VIDEO, tagObj, tags)
                        }
                    }

                    "audio" -> {
                        hasAudio = true
                        if (audioCodec == null) {
                            audioCodec = s.optString("codec_name", "aac")
                            audioSampleRate = s.optString("sample_rate").toIntOrNull() ?: 0
                            audioChannels = s.optInt("channels", 0)
                        }
                        s.optJSONObject("tags")?.let { tagObj ->
                            collectTags(TagScope.AUDIO, tagObj, tags)
                        }
                    }

                    else -> {
                        extraStreamCount++
                        s.optJSONObject("tags")?.let { tagObj ->
                            collectTags(TagScope.DATA, tagObj, tags)
                        }
                    }
                }
            }
        }

        val chaptersArr = root.optJSONArray("chapters")
        val chapterCount = chaptersArr?.length() ?: 0
        if (chaptersArr != null) {
            for (i in 0 until chaptersArr.length()) {
                val ch = chaptersArr.optJSONObject(i) ?: continue
                ch.optJSONObject("tags")?.let { tagObj ->
                    collectTags(TagScope.CHAPTER, tagObj, tags)
                }
            }
        }

        val finalDurationMs = ((if (durationSec > 0.0) durationSec else videoDurationSec) * 1000.0).roundToLong()

        // Sort sensitive AI/provenance tags first, then highlighted container tags, then rest
        val sortedTags = tags.sortedWith(
            compareByDescending<MetadataTag> { it.isAiOrProvenance }
                .thenByDescending { it.isHighlighted }
                .thenBy { it.scope.ordinal }
                .thenBy { it.key.lowercase(Locale.US) }
        )

        return VideoProbeInfo(
            width = width,
            height = height,
            fps = fps,
            durationMs = finalDurationMs,
            fileSizeBytes = fileSizeBytes,
            containerFormat = containerFormat,
            videoCodec = videoCodec,
            pixelFormat = pixelFormat,
            audioCodec = audioCodec,
            audioSampleRate = audioSampleRate,
            audioChannels = audioChannels,
            bitrateBps = if (formatBitrate > 0L) formatBitrate else videoBitrate,
            hasAudio = hasAudio,
            chapterCount = chapterCount,
            extraStreamCount = extraStreamCount,
            tags = sortedTags
        )
    }

    private fun collectTags(
        scope: TagScope,
        tagObj: JSONObject,
        out: MutableList<MetadataTag>
    ) {
        val keys = tagObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = tagObj.optString(key).trim()
            if (value.isBlank()) continue
            val combined = "${key.lowercase(Locale.US)} ${value.lowercase(Locale.US)}"
            val isAi = aiProvenanceKeywords.any { combined.contains(it) }
            val isHighlighted = isAi || highlightedTagKeywords.any { key.lowercase(Locale.US).contains(it) }
            out.add(
                MetadataTag(
                    scope = scope,
                    key = key,
                    value = if (value.length > 260) value.take(260) + "…" else value,
                    isAiOrProvenance = isAi,
                    isHighlighted = isHighlighted
                )
            )
        }
    }

    private fun parseFrameRate(raw: String?): Double {
        if (raw.isNullOrBlank() || raw == "0/0") return 0.0
        val parts = raw.split('/')
        return if (parts.size == 2) {
            val num = parts[0].toDoubleOrNull() ?: return 0.0
            val den = parts[1].toDoubleOrNull() ?: return 0.0
            if (den <= 0.0) 0.0 else num / den
        } else {
            raw.toDoubleOrNull() ?: 0.0
        }
    }

    fun buildCommandArgs(
        inputPath: String,
        outputPath: String,
        options: CleaningOptions,
        inputBitrateBps: Long = 0L,
        forceHardwareEncoder: Boolean = options.useHardwareEncoder
    ): Array<String> {
        val args = mutableListOf(
            "-y",
            "-hide_banner",
            "-nostdin",
            "-i", inputPath,
            "-map", "0:v:0"
        )

        if (!options.removeAudio) {
            args += listOf("-map", "0:a:0?")
        }

        // Strip container, stream, and chapter metadata cleanly
        args += listOf(
            "-map_metadata", "-1",
            "-map_chapters", "-1",
            "-fflags", "+bitexact"
        )

        when (options.mode) {
            CleaningMode.FAST -> {
                args += listOf("-c:v", "copy")
                if (options.removeAudio) {
                    args += "-an"
                } else {
                    args += listOf("-c:a", "copy")
                }
            }

            CleaningMode.BALANCED -> {
                args += listOf(
                    "-flags:v", "+bitexact",
                    "-vf", "deband,unsharp=3:3:0.3,noise=alls=2:allf=t+u"
                )
                if (forceHardwareEncoder) {
                    val targetBitrateKbps = ((inputBitrateBps.takeIf { it > 0L } ?: 8_000_000L) / 1000L)
                        .coerceIn(2_500L, 28_000L)
                    args += listOf(
                        "-c:v", "h264_mediacodec",
                        "-b:v", "${targetBitrateKbps}k",
                        "-pix_fmt", "yuv420p"
                    )
                } else {
                    args += listOf(
                        "-c:v", "libx264",
                        "-preset", "slow",
                        "-crf", "18",
                        "-pix_fmt", "yuv420p"
                    )
                }
                if (options.removeAudio) {
                    args += "-an"
                } else {
                    args += listOf("-c:a", "aac", "-b:a", "192k", "-ar", "48000")
                }
            }
        }

        args += listOf("-movflags", "+faststart", outputPath)
        return args.toTypedArray()
    }

    fun formatPreviewCommand(options: CleaningOptions): String {
        val audioFlags = if (options.removeAudio) {
            "-an"
        } else if (options.mode == CleaningMode.FAST) {
            "-c:a copy"
        } else {
            "-c:a aac -b:a 192k -ar 48000"
        }

        return when (options.mode) {
            CleaningMode.FAST ->
                "ffmpeg -i input.mp4 -map_metadata -1 -map_chapters -1 -fflags +bitexact -c:v copy $audioFlags -movflags +faststart output.mp4"

            CleaningMode.BALANCED -> {
                val encoder = if (options.useHardwareEncoder) {
                    "-c:v h264_mediacodec -pix_fmt yuv420p"
                } else {
                    "-c:v libx264 -preset slow -crf 18 -pix_fmt yuv420p"
                }
                "ffmpeg -i input.mp4 -map_metadata -1 -map_chapters -1 -fflags +bitexact -flags:v +bitexact -vf \"deband,unsharp=3:3:0.3,noise=alls=2:allf=t+u\" $encoder $audioFlags -movflags +faststart output.mp4"
            }
        }
    }

    suspend fun executeClean(
        inputPath: String,
        outputPath: String,
        options: CleaningOptions,
        totalDurationMs: Long,
        inputBitrateBps: Long,
        onSessionCreated: (Long) -> Unit,
        onProgress: (ExecutionProgress) -> Unit
    ): ExecutionResult {
        val primaryAttempt = runFfmpegOnce(
            inputPath = inputPath,
            outputPath = outputPath,
            options = options,
            totalDurationMs = totalDurationMs,
            inputBitrateBps = inputBitrateBps,
            useHardware = options.mode == CleaningMode.BALANCED && options.useHardwareEncoder,
            onSessionCreated = onSessionCreated,
            onProgress = onProgress
        )

        // Automatic software fallback when h264_mediacodec fails on unsupported color formats
        if (!primaryAttempt.succeeded &&
            !primaryAttempt.cancelled &&
            options.mode == CleaningMode.BALANCED &&
            options.useHardwareEncoder
        ) {
            return runFfmpegOnce(
                inputPath = inputPath,
                outputPath = outputPath,
                options = options,
                totalDurationMs = totalDurationMs,
                inputBitrateBps = inputBitrateBps,
                useHardware = false,
                onSessionCreated = onSessionCreated,
                onProgress = onProgress
            )
        }

        return primaryAttempt
    }

    private suspend fun runFfmpegOnce(
        inputPath: String,
        outputPath: String,
        options: CleaningOptions,
        totalDurationMs: Long,
        inputBitrateBps: Long,
        useHardware: Boolean,
        onSessionCreated: (Long) -> Unit,
        onProgress: (ExecutionProgress) -> Unit
    ): ExecutionResult = suspendCancellableCoroutine { continuation ->
        val startMs = System.currentTimeMillis()
        val args = buildCommandArgs(
            inputPath = inputPath,
            outputPath = outputPath,
            options = options,
            inputBitrateBps = inputBitrateBps,
            forceHardwareEncoder = useHardware
        )

        val timeRegex = Regex("""time=(\d+):(\d+):(\d+(?:\.\d+)?)""")
        val speedRegex = Regex("""speed=\s*([\d.]+x)""")
        var latestSpeed = ""

        val session = FFmpegKit.executeWithArgumentsAsync(
            args,
            { finishedSession ->
                val elapsed = System.currentTimeMillis() - startMs
                val rc = finishedSession.returnCode
                val result = when {
                    ReturnCode.isSuccess(rc) -> ExecutionResult(
                        succeeded = true,
                        cancelled = false,
                        usedHardwareEncoder = useHardware,
                        elapsedMs = elapsed
                    )

                    ReturnCode.isCancel(rc) -> ExecutionResult(
                        succeeded = false,
                        cancelled = true,
                        usedHardwareEncoder = useHardware,
                        elapsedMs = elapsed,
                        errorMessage = "Cancelled by user."
                    )

                    else -> {
                        val tail = finishedSession.allLogsAsString
                            ?.lines()
                            ?.takeLast(6)
                            ?.joinToString("\n")
                            ?.trim()
                            .orEmpty()
                        ExecutionResult(
                            succeeded = false,
                            cancelled = false,
                            usedHardwareEncoder = useHardware,
                            elapsedMs = elapsed,
                            errorMessage = tail.ifBlank { "Processing failed (code ${rc?.value ?: -1})." }
                        )
                    }
                }
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            },
            { log ->
                val line = log.message ?: return@executeWithArgumentsAsync
                speedRegex.find(line)?.groupValues?.getOrNull(1)?.let { latestSpeed = it }
                timeRegex.find(line)?.let { match ->
                    val hrs = match.groupValues[1].toLongOrNull() ?: 0L
                    val min = match.groupValues[2].toLongOrNull() ?: 0L
                    val sec = match.groupValues[3].toDoubleOrNull() ?: 0.0
                    val processedMs = ((hrs * 3600L + min * 60L) * 1000L) + (sec * 1000.0).roundToLong()
                    val pct = if (totalDurationMs > 0L) {
                        (processedMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 0.99f)
                    } else 0f
                    onProgress(ExecutionProgress(pct, processedMs, latestSpeed))
                }
            },
            { statistics ->
                val timeMs = statistics.time.toLong().coerceAtLeast(0L)
                val spd = if (statistics.speed > 0.0) {
                    String.format(Locale.US, "%.2fx", statistics.speed)
                } else latestSpeed
                val pct = if (totalDurationMs > 0L) {
                    (timeMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 0.99f)
                } else 0f
                onProgress(ExecutionProgress(pct, timeMs, spd))
            }
        )

        val sessionId = session.sessionId
        onSessionCreated(sessionId)

        continuation.invokeOnCancellation {
            runCatching { FFmpegKit.cancel(sessionId) }
            runCatching { FFmpegKitConfig.clearSessions() }
        }
    }

    fun cancelSession(sessionId: Long?) {
        if (sessionId != null) {
            runCatching { FFmpegKit.cancel(sessionId) }
        } else {
            runCatching { FFmpegKit.cancel() }
        }
    }
}
