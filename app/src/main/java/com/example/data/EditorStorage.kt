package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import com.example.model.AspectRatioPreset
import com.example.model.EditorAudioTrack
import com.example.model.EditorClip
import com.example.model.EditorColorGrade
import com.example.model.EditorDraftSummary
import com.example.model.EditorProject
import com.example.model.EditorTextOverlay
import com.example.model.EditorTrack
import com.example.model.EditorTrackType
import com.example.model.EditorTransitionType
import com.example.model.HslBandShift
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

object EditorStorage {

    private const val DRAFTS_DIR = "editor_drafts"

    private fun draftsDir(context: Context): File =
        File(context.filesDir, DRAFTS_DIR).apply { mkdirs() }

    suspend fun saveDraft(context: Context, project: EditorProject): Unit =
        withContext(Dispatchers.IO) {
            val updated = project.copy(updatedAtMs = System.currentTimeMillis())
            val json = encodeProject(updated)
            val file = File(draftsDir(context), "${updated.id}.json")
            file.writeText(json.toString())
        }

    suspend fun loadDraftSummaries(context: Context): List<EditorDraftSummary> =
        withContext(Dispatchers.IO) {
            val files = draftsDir(context).listFiles { f -> f.extension == "json" }.orEmpty()
            files.mapNotNull { file ->
                runCatching {
                    val project = decodeProject(JSONObject(file.readText()))
                    EditorDraftSummary(
                        id = project.id,
                        title = project.title,
                        updatedAtMs = project.updatedAtMs,
                        clipCount = project.clips.size,
                        totalDurationMs = project.totalDurationMs,
                        aspectRatioLabel = project.aspectRatio.label,
                        firstClipPath = project.clips.firstOrNull()?.cachePath
                    )
                }.getOrNull()
            }.sortedByDescending { it.updatedAtMs }
        }

    suspend fun loadDraft(context: Context, draftId: String): EditorProject? =
        withContext(Dispatchers.IO) {
            val file = File(draftsDir(context), "$draftId.json")
            if (!file.exists()) return@withContext null
            runCatching {
                decodeProject(JSONObject(file.readText()))
            }.getOrNull()
        }

    suspend fun deleteDraft(
        context: Context,
        draftId: String,
        activeProject: EditorProject? = null
    ): Unit = withContext(Dispatchers.IO) {
        val targetFile = File(draftsDir(context), "$draftId.json")
        val targetPaths = runCatching {
            if (targetFile.exists()) {
                collectProjectMediaPaths(decodeProject(JSONObject(targetFile.readText())))
            } else emptySet()
        }.getOrDefault(emptySet())

        runCatching { targetFile.delete() }

        if (targetPaths.isNotEmpty()) {
            val stillReferenced = collectAllReferencedMediaPaths(context, activeProject)
            val editorClipsCache = File(context.cacheDir, "editor_clips").absolutePath
            val legacyKrypticCache = File(context.cacheDir, "kryptic").absolutePath
            val audioCache = File(context.cacheDir, "editor_audio").absolutePath
            val reversedCache = File(context.cacheDir, "editor_reversed").absolutePath
            targetPaths.filter { path ->
                path !in stillReferenced &&
                    (path.startsWith(editorClipsCache) ||
                        path.startsWith(legacyKrypticCache) ||
                        path.startsWith(audioCache) ||
                        path.startsWith(reversedCache))
            }.forEach { orphanPath ->
                runCatching { File(orphanPath).delete() }
            }
        }
    }

    suspend fun cleanupOrphanEditorCache(
        context: Context,
        activeProject: EditorProject? = null
    ): Unit = withContext(Dispatchers.IO) {
        val referenced = collectAllReferencedMediaPaths(context, activeProject)
        listOf("editor_clips", "editor_audio", "editor_reversed").forEach { subDir ->
            val dir = File(context.cacheDir, subDir)
            if (dir.exists()) {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && f.absolutePath !in referenced) {
                        runCatching { f.delete() }
                    }
                }
            }
        }
    }

    private fun collectProjectMediaPaths(project: EditorProject): Set<String> =
        (project.clips.flatMap { listOfNotNull(it.cachePath, it.reversedCachePath) } +
            project.audioTracks.flatMap { listOfNotNull(it.cachePath, it.reversedCachePath) }).toSet()

    private fun collectAllReferencedMediaPaths(
        context: Context,
        activeProject: EditorProject?
    ): Set<String> {
        val paths = mutableSetOf<String>()
        if (activeProject != null) {
            paths += collectProjectMediaPaths(activeProject)
        }
        draftsDir(context).listFiles { f -> f.extension == "json" }.orEmpty().forEach { file ->
            runCatching {
                val p = decodeProject(JSONObject(file.readText()))
                paths += collectProjectMediaPaths(p)
            }
        }
        return paths
    }

    suspend fun extractDraftThumbnail(mediaPath: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (mediaPath.isNullOrBlank()) return@withContext null
        val file = File(mediaPath)
        if (!file.exists()) return@withContext null
        val ext = file.extension.lowercase()
        if (ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif")) {
            return@withContext decodeScaledBitmap(file.absolutePath, 240, 240)
        }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(mediaPath)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 240, 240)
            } else {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun extractImageThumb(imagePath: String): List<Bitmap> = withContext(Dispatchers.IO) {
        val bmp = decodeScaledBitmap(imagePath, 160, 160) ?: return@withContext emptyList()
        listOf(bmp)
    }

    private fun decodeScaledBitmap(path: String, reqW: Int, reqH: Int): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            var sample = 1
            while ((opts.outWidth / sample) > reqW * 2 && (opts.outHeight / sample) > reqH * 2) {
                sample *= 2
            }
            BitmapFactory.decodeFile(
                path,
                BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
            )
        }.getOrNull()
    }

    /**
     * Extracts cached keyframe-fast timeline thumbnails scaled proportionally to clip duration.
     * Reuses lightweight disk-cached JPEG frames keyed by file signature + count for fast previews.
     */
    suspend fun extractFilmstrip(
        context: Context? = null,
        videoPath: String,
        durationMs: Long,
        requestedCount: Int? = null
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val file = File(videoPath)
        if (!file.exists() || durationMs <= 0L) return@withContext emptyList()
        val safeCount = (requestedCount ?: (durationMs / 1100L).toInt()).coerceIn(6, 28)

        val thumbDir = context?.let { ctx ->
            val sig = "${file.name}_${file.length()}_${file.lastModified()}_$safeCount".hashCode().toUInt().toString(16)
            File(ctx.cacheDir, "editor_thumbs/$sig")
        }
        if (thumbDir != null && thumbDir.exists()) {
            val cachedFiles = thumbDir.listFiles { f -> f.extension == "jpg" }
                ?.sortedBy { it.nameWithoutExtension.removePrefix("f_").toIntOrNull() ?: 0 }
                .orEmpty()
            if (cachedFiles.size == safeCount) {
                val decoded = cachedFiles.mapNotNull { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
                if (decoded.size == safeCount) return@withContext decoded
            }
        }

        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(videoPath)
            thumbDir?.mkdirs()
            for (i in 0 until safeCount) {
                val fraction = if (safeCount == 1) 0f else i.toFloat() / safeCount.toFloat()
                val timeUs = (durationMs * 1000L * fraction).toLong().coerceAtLeast(0L)
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 112, 112)
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (bmp != null) {
                    frames += bmp
                    if (thumbDir != null) {
                        runCatching {
                            File(thumbDir, "f_$i.jpg").outputStream().use { out ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // Leave partial or empty frames gracefully
        } finally {
            runCatching { retriever.release() }
        }
        frames
    }

    /**
     * Samples continuous PCM amplitude peaks sequentially using MediaExtractor + MediaCodec
     * (avoiding sync-keyframe seeking gaps) with silent floor & perceptual curve, cached on disk.
     */
    fun recommendedWaveformBuckets(durationMs: Long): Int {
        // ~66 buckets per second (~15ms resolution) so micro-beats, breaths, and transients read clearly at 0.5s zoom
        val target = ((durationMs.coerceAtLeast(1_000L) / 15L)).toInt()
        return target.coerceIn(400, 12_000)
    }

    suspend fun extractWaveformPeaks(
        context: Context? = null,
        filePath: String,
        bucketCount: Int = 0,
        fallbackDurationMs: Long = 0L
    ): List<Float> = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext emptyList()

        val resolvedBuckets = if (bucketCount > 0) {
            bucketCount.coerceIn(64, 12_000)
        } else {
            recommendedWaveformBuckets(fallbackDurationMs)
        }

        val waveCacheFile = context?.let { ctx ->
            val dir = File(ctx.cacheDir, "editor_waveforms").apply { mkdirs() }
            val sig = "${file.name}_${file.length()}_${file.lastModified()}_v3_$resolvedBuckets".hashCode().toUInt().toString(16)
            File(dir, "$sig.wave")
        }
        if (waveCacheFile != null && waveCacheFile.exists()) {
            val cached = runCatching {
                waveCacheFile.readText().split(',').mapNotNull { it.toFloatOrNull() }
            }.getOrNull()
            if (cached != null && cached.size == resolvedBuckets) return@withContext cached
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(filePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return@withContext emptyList()
            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext emptyList()
            val formatDurationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val durationUs = max(formatDurationUs, fallbackDurationMs.coerceAtLeast(0L) * 1000L)
                .coerceAtLeast(1_000_000L)
            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
            } else 44_100
            val channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            } else 1
            val totalDurationMs = durationUs / 1_000.0

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val bucketRmsSum = DoubleArray(resolvedBuckets)
            val bucketRmsCount = IntArray(resolvedBuckets)
            val bucketMaxPeak = FloatArray(resolvedBuckets)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var decodedFrames = 0

            // Sequential advance up to ~24,000 audio frames (~8+ min full scan without skipping)
            val approxTotalFrames = (durationUs / 21_333L).coerceAtLeast(1L)
            val frameSkipStride = (approxTotalFrames / 24_000L).toInt().coerceAtLeast(1)
            var inputPacketIndex = 0
            var iterations = 0
            val maxIterations = 48_000

            while (!outputDone && iterations < maxIterations) {
                iterations++
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(2_500)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            while (frameSkipStride > 1 && inputPacketIndex % frameSkipStride != 0) {
                                inputPacketIndex++
                                if (!extractor.advance()) break
                            }
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                inputPacketIndex++
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 2_500)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val sampleCount = shortBuf.remaining()
                        val framesInBuf = (sampleCount / channelCount).coerceAtLeast(1)
                        val bufStartMs = bufferInfo.presentationTimeUs / 1_000.0
                        val bufDurationMs = (framesInBuf * 1_000.0) / sampleRate.toDouble()
                        // Tight stride keeps sharp transients & short speech plosives accurate
                        val stride = max(1, sampleCount / 256)
                        val startPos = shortBuf.position()
                        val limitPos = shortBuf.limit()
                        var p = startPos
                        while (p < limitPos) {
                            val relFrac = (p - startPos).toDouble() / sampleCount.coerceAtLeast(1).toDouble()
                            val sampleMs = bufStartMs + relFrac * bufDurationMs
                            val bIdx = ((sampleMs / totalDurationMs) * resolvedBuckets)
                                .toInt().coerceIn(0, resolvedBuckets - 1)
                            val v = abs(shortBuf.get(p).toInt()) / 32768f
                            bucketRmsSum[bIdx] += (v * v).toDouble()
                            bucketRmsCount[bIdx]++
                            if (v > bucketMaxPeak[bIdx]) bucketMaxPeak[bIdx] = v
                            p += stride
                        }
                        decodedFrames++
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            if (decodedFrames == 0) return@withContext emptyList()
            val combined = FloatArray(resolvedBuckets)
            for (i in 0 until resolvedBuckets) {
                val rms = if (bucketRmsCount[i] > 0) {
                    kotlin.math.sqrt(bucketRmsSum[i] / bucketRmsCount[i]).toFloat()
                } else 0f
                // Peak-weighted blend preserves sharp transients and quiet micro-beats
                combined[i] = bucketMaxPeak[i] * 0.78f + rms * 0.22f
            }
            val refPeak = combined.maxOrNull()?.takeIf { it > 0.005f } ?: 1f
            val result = combined.map { raw ->
                val norm = (raw / refPeak).coerceIn(0f, 1f)
                if (norm <= 0.004f) 0f
                else norm.toDouble().pow(0.56).toFloat().coerceIn(0f, 1f)
            }
            if (waveCacheFile != null) {
                runCatching { waveCacheFile.writeText(result.joinToString(",")) }
            }
            result
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun encodeProject(p: EditorProject): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("title", p.title)
        put("updatedAtMs", p.updatedAtMs)
        put("aspectRatio", p.aspectRatio.name)
        put("tracks", JSONArray().apply {
            p.tracks.forEach { tr ->
                put(JSONObject().apply {
                    put("id", tr.id)
                    put("type", tr.type.name)
                    put("name", tr.name)
                    put("orderIndex", tr.orderIndex)
                    put("visible", tr.visible)
                    put("muted", tr.muted)
                    put("locked", tr.locked)
                })
            }
        })
        put("clips", JSONArray().apply {
            p.clips.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("trackId", c.trackId)
                    put("timelineStartMs", c.timelineStartMs)
                    put("sourceUriString", c.sourceUriString)
                    put("cachePath", c.cachePath)
                    put("displayName", c.displayName)
                    put("isImage", c.isImage)
                    put("sourceDurationMs", c.sourceDurationMs)
                    put("trimStartMs", c.trimStartMs)
                    put("trimEndMs", c.trimEndMs)
                    put("width", c.width)
                    put("height", c.height)
                    put("fps", c.fps.toDouble())
                    put("hasAudio", c.hasAudio)
                    put("speed", c.speed.toDouble())
                    put("volume", c.volume.toDouble())
                    put("muted", c.muted)
                    put("rotationDeg", c.rotationDeg)
                    put("flipH", c.flipH)
                    put("flipV", c.flipV)
                    put("opacity", c.opacity.toDouble())
                    put("offsetXFraction", c.offsetXFraction.toDouble())
                    put("offsetYFraction", c.offsetYFraction.toDouble())
                    put("scale", c.scale.toDouble())
                    put("freeRotationDeg", c.freeRotationDeg.toDouble())
                    put("fadeInMs", c.fadeInMs)
                    put("fadeOutMs", c.fadeOutMs)
                    c.linkGroupId?.let { put("linkGroupId", it) }
                    c.groupId?.let { put("groupId", it) }
                    put("hasDetachedAudio", c.hasDetachedAudio)
                    put("isReversed", c.isReversed)
                    c.reversedCachePath?.let { put("reversedCachePath", it) }
                    put("grade", JSONObject().apply {
                        put("brightness", c.colorGrade.brightness.toDouble())
                        put("contrast", c.colorGrade.contrast.toDouble())
                        put("saturation", c.colorGrade.saturation.toDouble())
                        put("warmth", c.colorGrade.warmth.toDouble())
                        put("tint", c.colorGrade.tint.toDouble())
                        put("highlights", c.colorGrade.highlights.toDouble())
                        put("shadows", c.colorGrade.shadows.toDouble())
                        put("sharpen", c.colorGrade.sharpen.toDouble())
                        put("vignette", c.colorGrade.vignette.toDouble())
                        put("hslBands", JSONArray().apply {
                            c.colorGrade.normalizedBands().forEach { b ->
                                put(JSONObject().apply {
                                    put("hue", b.hue.toDouble())
                                    put("sat", b.saturation.toDouble())
                                    put("lum", b.luminance.toDouble())
                                })
                            }
                        })
                        put("presetName", c.colorGrade.presetName)
                    })
                    put("transitionInType", c.transitionInType.name)
                    put("transitionInDurationMs", c.transitionInDurationMs)
                })
            }
        })
        put("texts", JSONArray().apply {
            p.textOverlays.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("trackId", t.trackId)
                    put("text", t.text)
                    put("startMs", t.startMs)
                    put("endMs", t.endMs)
                    put("normalizedX", t.normalizedX.toDouble())
                    put("normalizedY", t.normalizedY.toDouble())
                    put("scale", t.scale.toDouble())
                    put("rotationDeg", t.rotationDeg.toDouble())
                    put("fontSizeSp", t.fontSizeSp.toDouble())
                    put("fontKey", t.fontKey)
                    put("colorHex", t.colorHex)
                    put("hasBackgroundPill", t.hasBackgroundPill)
                    put("pillColorHex", t.pillColorHex)
                    put("pillOpacity", t.pillOpacity.toDouble())
                    put("pillCornerRadiusFactor", t.pillCornerRadiusFactor.toDouble())
                    put("pillPaddingHFactor", t.pillPaddingHFactor.toDouble())
                    put("pillPaddingVFactor", t.pillPaddingVFactor.toDouble())
                    put("isSubtitle", t.isSubtitle)
                    t.groupId?.let { put("groupId", it) }
                })
            }
        })
        put("audioTracks", JSONArray().apply {
            p.audioTracks.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("trackId", a.trackId)
                    put("sourceUriString", a.sourceUriString)
                    put("cachePath", a.cachePath)
                    put("displayName", a.displayName)
                    put("durationMs", a.durationMs)
                    put("trimStartMs", a.trimStartMs)
                    put("trimEndMs", a.trimEndMs)
                    put("startOffsetMs", a.startOffsetMs)
                    put("volume", a.volume.toDouble())
                    put("muted", a.muted)
                    put("fadeInMs", a.fadeInMs)
                    put("fadeOutMs", a.fadeOutMs)
                    a.linkGroupId?.let { put("linkGroupId", it) }
                    a.groupId?.let { put("groupId", it) }
                    put("speed", a.speed.toDouble())
                    put("isReversed", a.isReversed)
                    a.reversedCachePath?.let { put("reversedCachePath", it) }
                })
            }
        })
    }

    private fun decodeProject(o: JSONObject): EditorProject {
        val tracks = mutableListOf<EditorTrack>()
        val tracksArr = o.optJSONArray("tracks")
        if (tracksArr != null) {
            for (i in 0 until tracksArr.length()) {
                val tr = tracksArr.optJSONObject(i) ?: continue
                val type = runCatching {
                    EditorTrackType.valueOf(tr.optString("type", EditorTrackType.VIDEO.name))
                }.getOrDefault(EditorTrackType.VIDEO)
                tracks += EditorTrack(
                    id = tr.optString("id"),
                    type = type,
                    name = tr.optString("name", "${type.shortPrefix}1"),
                    orderIndex = tr.optInt("orderIndex", 0),
                    visible = tr.optBoolean("visible", true),
                    muted = tr.optBoolean("muted", false),
                    locked = tr.optBoolean("locked", false)
                )
            }
        }

        val clips = mutableListOf<EditorClip>()
        val clipsArr = o.optJSONArray("clips")
        var legacyCursorMs = 0L
        if (clipsArr != null) {
            for (i in 0 until clipsArr.length()) {
                val c = clipsArr.optJSONObject(i) ?: continue
                val g = c.optJSONObject("grade")
                val hasStart = c.has("timelineStartMs")
                val revPath = c.optString("reversedCachePath", "").ifBlank { null }
                val hasRev = c.optBoolean("isReversed", false) && revPath != null && File(revPath).exists()
                val clipObj = EditorClip(
                    id = c.optString("id"),
                    trackId = c.optString("trackId", EditorClip.DEFAULT_VIDEO_TRACK_ID).ifBlank { EditorClip.DEFAULT_VIDEO_TRACK_ID },
                    timelineStartMs = if (hasStart) c.optLong("timelineStartMs", 0L) else legacyCursorMs,
                    sourceUriString = c.optString("sourceUriString"),
                    cachePath = c.optString("cachePath"),
                    displayName = c.optString("displayName"),
                    isImage = c.optBoolean("isImage", false),
                    sourceDurationMs = c.optLong("sourceDurationMs"),
                    trimStartMs = c.optLong("trimStartMs"),
                    trimEndMs = c.optLong("trimEndMs"),
                    width = c.optInt("width", 1920),
                    height = c.optInt("height", 1080),
                    fps = c.optDouble("fps", 30.0).toFloat(),
                    hasAudio = c.optBoolean("hasAudio", true),
                    speed = c.optDouble("speed", 1.0).toFloat(),
                    volume = c.optDouble("volume", 1.0).toFloat(),
                    muted = c.optBoolean("muted", false),
                    rotationDeg = c.optInt("rotationDeg", 0),
                    flipH = c.optBoolean("flipH", false),
                    flipV = c.optBoolean("flipV", false),
                    opacity = c.optDouble("opacity", 1.0).toFloat(),
                    offsetXFraction = c.optDouble("offsetXFraction", 0.0).toFloat(),
                    offsetYFraction = c.optDouble("offsetYFraction", 0.0).toFloat(),
                    scale = c.optDouble("scale", 1.0).toFloat(),
                    freeRotationDeg = c.optDouble("freeRotationDeg", 0.0).toFloat(),
                    fadeInMs = c.optLong("fadeInMs", 0L),
                    fadeOutMs = c.optLong("fadeOutMs", 0L),
                    linkGroupId = c.optString("linkGroupId", "").ifBlank { null },
                    groupId = c.optString("groupId", "").ifBlank { null },
                    hasDetachedAudio = c.optBoolean("hasDetachedAudio", false),
                    isReversed = hasRev,
                    reversedCachePath = if (hasRev) revPath else null,
                    transitionInType = runCatching {
                        EditorTransitionType.valueOf(c.optString("transitionInType", EditorTransitionType.NONE.name))
                    }.getOrDefault(EditorTransitionType.NONE),
                    transitionInDurationMs = c.optLong("transitionInDurationMs", 500L),
                    colorGrade = if (g != null) {
                        val bandsArr = g.optJSONArray("hslBands")
                        val decodedBands = List(HslBandShift.BAND_COUNT) { idx ->
                            val bo = bandsArr?.optJSONObject(idx)
                            if (bo != null) {
                                HslBandShift(
                                    hue = bo.optDouble("hue", 0.0).toFloat(),
                                    saturation = bo.optDouble("sat", 0.0).toFloat(),
                                    luminance = bo.optDouble("lum", 0.0).toFloat()
                                )
                            } else HslBandShift()
                        }
                        EditorColorGrade(
                            brightness = g.optDouble("brightness", 0.0).toFloat(),
                            contrast = g.optDouble("contrast", 1.0).toFloat(),
                            saturation = g.optDouble("saturation", 1.0).toFloat(),
                            warmth = g.optDouble("warmth", 0.0).toFloat(),
                            tint = g.optDouble("tint", 0.0).toFloat(),
                            highlights = g.optDouble("highlights", 0.0).toFloat(),
                            shadows = g.optDouble("shadows", 0.0).toFloat(),
                            sharpen = g.optDouble("sharpen", 0.0).toFloat(),
                            vignette = g.optDouble("vignette", 0.0).toFloat(),
                            hslBands = decodedBands,
                            presetName = g.optString("presetName", "Original")
                        )
                    } else EditorColorGrade()
                )
                clips += clipObj
                legacyCursorMs += clipObj.effectiveDurationMs
            }
        }

        val texts = mutableListOf<EditorTextOverlay>()
        val textsArr = o.optJSONArray("texts")
        if (textsArr != null) {
            for (i in 0 until textsArr.length()) {
                val t = textsArr.optJSONObject(i) ?: continue
                texts += EditorTextOverlay(
                    id = t.optString("id"),
                    trackId = t.optString("trackId", EditorTextOverlay.DEFAULT_TEXT_TRACK_ID).ifBlank { EditorTextOverlay.DEFAULT_TEXT_TRACK_ID },
                    text = t.optString("text"),
                    startMs = t.optLong("startMs"),
                    endMs = t.optLong("endMs"),
                    normalizedX = t.optDouble("normalizedX", 0.5).toFloat(),
                    normalizedY = t.optDouble("normalizedY", 0.78).toFloat(),
                    scale = t.optDouble("scale", 1.0).toFloat(),
                    rotationDeg = t.optDouble("rotationDeg", 0.0).toFloat(),
                    fontSizeSp = t.optDouble("fontSizeSp", 22.0).toFloat(),
                    fontKey = t.optString("fontKey", "nunito_sans").ifBlank { "nunito_sans" },
                    colorHex = t.optLong("colorHex", 0xFFFFFFFFL),
                    hasBackgroundPill = t.optBoolean("hasBackgroundPill", true),
                    pillColorHex = t.optLong("pillColorHex", 0xFF08080AL),
                    pillOpacity = t.optDouble("pillOpacity", 0.75).toFloat(),
                    pillCornerRadiusFactor = t.optDouble("pillCornerRadiusFactor", 0.36).toFloat(),
                    pillPaddingHFactor = t.optDouble("pillPaddingHFactor", 0.55).toFloat(),
                    pillPaddingVFactor = t.optDouble("pillPaddingVFactor", 0.28).toFloat(),
                    isSubtitle = t.optBoolean("isSubtitle", false),
                    groupId = t.optString("groupId", "").ifBlank { null }
                )
            }
        }

        val audios = mutableListOf<EditorAudioTrack>()
        val audioArr = o.optJSONArray("audioTracks")
        if (audioArr != null) {
            for (i in 0 until audioArr.length()) {
                val a = audioArr.optJSONObject(i) ?: continue
                val dur = a.optLong("durationMs").coerceAtLeast(250L)
                val revPath = a.optString("reversedCachePath", "").ifBlank { null }
                val hasRev = a.optBoolean("isReversed", false) && revPath != null && File(revPath).exists()
                audios += EditorAudioTrack(
                    id = a.optString("id"),
                    trackId = a.optString("trackId", EditorAudioTrack.DEFAULT_AUDIO_TRACK_ID).ifBlank { EditorAudioTrack.DEFAULT_AUDIO_TRACK_ID },
                    sourceUriString = a.optString("sourceUriString"),
                    cachePath = a.optString("cachePath"),
                    displayName = a.optString("displayName"),
                    durationMs = dur,
                    trimStartMs = a.optLong("trimStartMs", 0L),
                    trimEndMs = a.optLong("trimEndMs", dur),
                    startOffsetMs = a.optLong("startOffsetMs"),
                    volume = a.optDouble("volume", 0.85).toFloat(),
                    muted = a.optBoolean("muted", false),
                    fadeInMs = a.optLong("fadeInMs", 0L),
                    fadeOutMs = a.optLong("fadeOutMs", 0L),
                    linkGroupId = a.optString("linkGroupId", "").ifBlank { null },
                    groupId = a.optString("groupId", "").ifBlank { null },
                    speed = a.optDouble("speed", 1.0).toFloat(),
                    isReversed = hasRev,
                    reversedCachePath = if (hasRev) revPath else null
                )
            }
        }

        val ratio = runCatching {
            AspectRatioPreset.valueOf(o.optString("aspectRatio", AspectRatioPreset.ORIGINAL.name))
        }.getOrDefault(AspectRatioPreset.ORIGINAL)

        return EditorProject(
            id = o.optString("id"),
            title = o.optString("title", "Untitled Edit"),
            updatedAtMs = o.optLong("updatedAtMs"),
            aspectRatio = ratio,
            tracks = if (tracks.isEmpty()) EditorProject.defaultTracks() else tracks,
            clips = clips,
            textOverlays = texts,
            audioTracks = audios
        ).ensureTracksAndClamp()
    }
}
