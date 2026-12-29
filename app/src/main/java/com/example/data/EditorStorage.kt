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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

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
            targetPaths.filter { path ->
                path !in stillReferenced &&
                    (path.startsWith(editorClipsCache) || path.startsWith(legacyKrypticCache) || path.startsWith(audioCache))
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
        listOf("editor_clips", "editor_audio").forEach { subDir ->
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
        (project.clips.map { it.cachePath } + project.audioTracks.map { it.cachePath }).toSet()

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
     * Extracts real evenly-spaced frame thumbnails from the video file for the timeline filmstrip.
     */
    suspend fun extractFilmstrip(
        videoPath: String,
        durationMs: Long,
        frameCount: Int = 8
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val file = File(videoPath)
        if (!file.exists() || durationMs <= 0L) return@withContext emptyList()
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(videoPath)
            val safeCount = frameCount.coerceIn(2, 16)
            for (i in 0 until safeCount) {
                val fraction = if (safeCount == 1) 0f else i.toFloat() / safeCount.toFloat()
                val timeUs = (durationMs * 1000L * fraction).toLong().coerceAtLeast(0L)
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 140, 140)
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (bmp != null) frames += bmp
            }
        } catch (_: Throwable) {
            // Leave partial or empty frames gracefully
        } finally {
            runCatching { retriever.release() }
        }
        frames
    }

    /**
     * Samples real PCM amplitude peaks using MediaExtractor + MediaCodec for the timeline waveform.
     * Returns empty list cleanly if the clip has no audio stream.
     */
    suspend fun extractWaveformPeaks(
        filePath: String,
        bucketCount: Int = 56,
        fallbackDurationMs: Long = 0L
    ): List<Float> = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists() || bucketCount <= 0) return@withContext emptyList()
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

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val peaks = FloatArray(bucketCount)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var decodedFrames = 0

            val maxIterations = 450
            var iterations = 0
            while (!outputDone && iterations < maxIterations) {
                iterations++
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                val stepUs = max(0L, durationUs / (bucketCount * 3L))
                                if (stepUs > 40_000L) {
                                    extractor.seekTo(extractor.sampleTime + stepUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                                } else {
                                    extractor.advance()
                                }
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        val bucketIdx = ((bufferInfo.presentationTimeUs.toFloat() / durationUs.toFloat()) * bucketCount)
                            .toInt().coerceIn(0, bucketCount - 1)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        var localMax = 0
                        val stride = max(1, shortBuf.remaining() / 64)
                        var p = shortBuf.position()
                        while (p < shortBuf.limit()) {
                            val v = abs(shortBuf.get(p).toInt())
                            if (v > localMax) localMax = v
                            p += stride
                        }
                        val norm = (localMax / 32768f).coerceIn(0f, 1f)
                        if (norm > peaks[bucketIdx]) peaks[bucketIdx] = norm
                        decodedFrames++
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            if (decodedFrames == 0) return@withContext emptyList()
            val maxPeak = peaks.maxOrNull()?.takeIf { it > 0.01f } ?: 1f
            peaks.map { (it / maxPeak).coerceIn(0.08f, 1f) }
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
                    put("fadeInMs", c.fadeInMs)
                    put("fadeOutMs", c.fadeOutMs)
                    put("grade", JSONObject().apply {
                        put("brightness", c.colorGrade.brightness.toDouble())
                        put("contrast", c.colorGrade.contrast.toDouble())
                        put("saturation", c.colorGrade.saturation.toDouble())
                        put("warmth", c.colorGrade.warmth.toDouble())
                        put("sharpen", c.colorGrade.sharpen.toDouble())
                        put("vignette", c.colorGrade.vignette.toDouble())
                        put("presetName", c.colorGrade.presetName)
                    })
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
                    put("normalizedY", t.normalizedY.toDouble())
                    put("fontSizeSp", t.fontSizeSp.toDouble())
                    put("colorHex", t.colorHex)
                    put("hasBackgroundPill", t.hasBackgroundPill)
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
                    fadeInMs = c.optLong("fadeInMs", 0L),
                    fadeOutMs = c.optLong("fadeOutMs", 0L),
                    colorGrade = if (g != null) {
                        EditorColorGrade(
                            brightness = g.optDouble("brightness", 0.0).toFloat(),
                            contrast = g.optDouble("contrast", 1.0).toFloat(),
                            saturation = g.optDouble("saturation", 1.0).toFloat(),
                            warmth = g.optDouble("warmth", 0.0).toFloat(),
                            sharpen = g.optDouble("sharpen", 0.0).toFloat(),
                            vignette = g.optDouble("vignette", 0.0).toFloat(),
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
                    normalizedY = t.optDouble("normalizedY", 0.78).toFloat(),
                    fontSizeSp = t.optDouble("fontSizeSp", 22.0).toFloat(),
                    colorHex = t.optLong("colorHex", 0xFFFFFFFFL),
                    hasBackgroundPill = t.optBoolean("hasBackgroundPill", true)
                )
            }
        }

        val audios = mutableListOf<EditorAudioTrack>()
        val audioArr = o.optJSONArray("audioTracks")
        if (audioArr != null) {
            for (i in 0 until audioArr.length()) {
                val a = audioArr.optJSONObject(i) ?: continue
                val dur = a.optLong("durationMs").coerceAtLeast(250L)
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
                    fadeOutMs = a.optLong("fadeOutMs", 0L)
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
