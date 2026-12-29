package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EditorClip
import com.example.model.EditorProject
import com.example.ui.theme.KrypticMonoStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun EditorTimeline(
    project: EditorProject,
    activeClipId: String?,
    activeTextId: String?,
    playheadMs: Long,
    zoomPxPerSec: Float,
    isPlaying: Boolean,
    filmstrips: Map<String, List<Bitmap>>,
    waveforms: Map<String, List<Float>>,
    maxTracksHeight: Dp = 156.dp,
    onSeek: (Long) -> Unit,
    onSelectClip: (String) -> Unit,
    onSelectText: (String) -> Unit,
    onTrimClip: (clipId: String, newStartMs: Long, newEndMs: Long) -> Unit,
    onTrimCommit: () -> Unit,
    onMoveAudioOffset: (trackId: String, newOffsetMs: Long) -> Unit,
    onAudioOffsetCommit: () -> Unit,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val horizontalScrollState = rememberScrollState()
    val verticalScrollState = rememberScrollState()
    var viewportWidthPx by remember { mutableIntStateOf(0) }

    val totalMs = project.totalDurationMs.coerceAtLeast(1000L)
    val dpPerSec = zoomPxPerSec.coerceIn(24f, 220f)
    val totalWidthDp = ((totalMs / 1000f) * dpPerSec).coerceAtLeast(160f).dp
    val sidePadDp = 24.dp
    val totalWidthPx = with(density) { totalWidthDp.toPx() }
    val pxPerMs = totalWidthPx / totalMs.toFloat()

    // Keep latest callbacks/values accessible inside gesture blocks without restarting pointerInput
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestPlayheadMs by rememberUpdatedState(playheadMs)
    val latestTotalMs by rememberUpdatedState(totalMs)
    val latestTotalWidthPx by rememberUpdatedState(totalWidthPx)
    val latestZoom by rememberUpdatedState(dpPerSec)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)

    // Keep active playhead gently in view during playback using actual measured viewport width
    LaunchedEffect(playheadMs, isPlaying, viewportWidthPx) {
        if (isPlaying && viewportWidthPx > 0) {
            val playheadX = (playheadMs * pxPerMs).roundToInt()
            val margin = (viewportWidthPx * 0.18f).roundToInt()
            if (playheadX < horizontalScrollState.value || playheadX > horizontalScrollState.value + viewportWidthPx - margin) {
                horizontalScrollState.scrollTo((playheadX - margin).coerceAtLeast(0))
            }
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val surfaceContainer = MaterialTheme.colorScheme.surfaceContainer
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .heightIn(max = maxTracksHeight)
            .onSizeChanged { viewportWidthPx = it.width }
            // Two-finger pinch-to-zoom only; single-finger drags pass untouched to scroll / trim / scrub
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            val zoomFactor = event.calculateZoom()
                            if (abs(zoomFactor - 1f) > 0.012f) {
                                latestOnZoomChange((latestZoom * zoomFactor).coerceIn(24f, 220f))
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(verticalScrollState)
                .horizontalScroll(horizontalScrollState)
                .padding(horizontal = sidePadDp, vertical = 6.dp)
        ) {
            Column(
                modifier = Modifier.width(totalWidthDp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Time ruler (generous 28dp scrub & tap strip)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val targetMs = (offset.x / latestTotalWidthPx * latestTotalMs).toLong()
                                latestOnSeek(targetMs)
                            }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val targetMs = (change.position.x / latestTotalWidthPx * latestTotalMs).toLong()
                                latestOnSeek(targetMs)
                            }
                        }
                ) {
                    val stepSec = when {
                        dpPerSec >= 130f -> 1
                        dpPerSec >= 70f -> 2
                        dpPerSec >= 38f -> 4
                        else -> 8
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val totalSec = (totalMs / 1000f)
                        var sec = 0
                        while (sec <= totalSec.toInt() + 1) {
                            val x = (sec / (totalMs / 1000f)) * size.width
                            if (x <= size.width + 2f) {
                                drawLine(
                                    color = outlineVariant.copy(alpha = 0.7f),
                                    start = Offset(x, size.height * 0.55f),
                                    end = Offset(x, size.height),
                                    strokeWidth = 1.5f
                                )
                            }
                            sec += stepSec
                        }
                    }
                    val totalSecInt = (totalMs / 1000L).toInt()
                    var sec = 0
                    while (sec <= totalSecInt) {
                        val xDp = (sec * dpPerSec).dp
                        Text(
                            text = formatShortTime(sec * 1000L),
                            style = KrypticMonoStyle.copy(fontSize = 9.sp),
                            color = onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.offset(x = xDp + 2.dp, y = 2.dp)
                        )
                        sec += stepSec
                    }
                }

                // Video filmstrip lane (strictly proportional width so clips stay locked to ruler timestamps)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    project.clips.forEach { clip ->
                        val widthDp = ((clip.effectiveDurationMs / 1000f) * dpPerSec).coerceAtLeast(4f).dp
                        val isSelected = clip.id == activeClipId
                        TimelineClipItem(
                            clip = clip,
                            widthDp = widthDp,
                            dpPerSec = dpPerSec,
                            isSelected = isSelected,
                            frames = filmstrips[clip.id].orEmpty(),
                            primary = primary,
                            surfaceHigh = surfaceHigh,
                            onSelect = { onSelectClip(clip.id) },
                            onTrim = { newStart, newEnd ->
                                onTrimClip(clip.id, newStart, newEnd)
                            },
                            onTrimCommit = onTrimCommit
                        )
                    }
                }

                // Built-in clip audio waveform strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    project.clips.forEach { clip ->
                        val widthDp = ((clip.effectiveDurationMs / 1000f) * dpPerSec).coerceAtLeast(4f).dp
                        val peaks = waveforms[clip.id].orEmpty()
                        Box(
                            modifier = Modifier
                                .width(widthDp)
                                .fillMaxHeight()
                                .padding(horizontal = 0.5.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (clip.muted || !clip.hasAudio) surfaceContainer.copy(alpha = 0.7f)
                                    else tertiary.copy(alpha = 0.14f)
                                )
                        ) {
                            if (clip.hasAudio && !clip.muted && peaks.isNotEmpty()) {
                                val startFrac = (clip.trimStartMs.toFloat() / clip.sourceDurationMs.coerceAtLeast(1L)).coerceIn(0f, 0.99f)
                                val endFrac = (clip.trimEndMs.toFloat() / clip.sourceDurationMs.coerceAtLeast(1L)).coerceIn(startFrac + 0.01f, 1f)
                                val fromIdx = (startFrac * peaks.size).toInt().coerceIn(0, peaks.lastIndex)
                                val toIdx = (endFrac * peaks.size).toInt().coerceIn(fromIdx + 1, peaks.size)
                                val visiblePeaks = peaks.subList(fromIdx, toIdx)
                                Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 2.dp)) {
                                    val barW = (size.width / visiblePeaks.size.coerceAtLeast(1))
                                    val midY = size.height / 2f
                                    visiblePeaks.forEachIndexed { idx, p ->
                                        val h = (p * size.height * 0.85f).coerceAtLeast(2f)
                                        drawRect(
                                            color = tertiary.copy(alpha = 0.84f),
                                            topLeft = Offset(idx * barW + 0.5f, midY - h / 2f),
                                            size = Size(max(1.5f, barW - 1.5f), h)
                                        )
                                    }
                                }
                            } else if (widthDp >= 44.dp) {
                                Text(
                                    text = if (!clip.hasAudio) "no audio" else "muted",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = onSurfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Text overlay track (when user has added manual text overlays)
                if (project.textOverlays.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                    ) {
                        project.textOverlays.forEach { ov ->
                            val startDp = ((ov.startMs / 1000f) * dpPerSec).dp
                            val durMs = (ov.endMs - ov.startMs).coerceAtLeast(250L)
                            val wDp = ((durMs / 1000f) * dpPerSec).coerceAtLeast(36f).dp
                            val selected = ov.id == activeTextId
                            Surface(
                                onClick = { onSelectText(ov.id) },
                                color = if (selected) primary.copy(alpha = 0.28f) else surfaceHigh,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .offset(x = startDp)
                                    .width(wDp)
                                    .fillMaxHeight()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Title,
                                        contentDescription = null,
                                        tint = if (selected) primary else onSurfaceVariant,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = ov.text,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Extra audio tracks lane (horizontally draggable to shift startOffsetMs)
                project.audioTracks.forEach { track ->
                    val latestTrack by rememberUpdatedState(track)
                    val latestMoveAudio by rememberUpdatedState(onMoveAudioOffset)
                    val latestCommitAudio by rememberUpdatedState(onAudioOffsetCommit)
                    var dragAccumPx by remember(track.id) { mutableFloatStateOf(0f) }

                    val startDp = ((track.startOffsetMs / 1000f) * dpPerSec).dp
                    val visibleDur = (totalMs - track.startOffsetMs).coerceIn(400L, track.durationMs)
                    val wDp = ((visibleDur / 1000f) * dpPerSec).coerceAtLeast(48f).dp
                    val peaks = waveforms[track.id].orEmpty()

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .offset(x = startDp)
                                .width(wDp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (track.muted) surfaceHigh.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                                )
                                .pointerInput(track.id, pxPerMs) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { dragAccumPx = 0f },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragAccumPx += dragAmount
                                            val deltaMs = (dragAccumPx / pxPerMs).toLong()
                                            if (abs(deltaMs) >= 40L) {
                                                dragAccumPx = 0f
                                                val maxOffset = (latestTotalMs - 200L).coerceAtLeast(0L)
                                                val nextOffset = (latestTrack.startOffsetMs + deltaMs).coerceIn(0L, maxOffset)
                                                latestMoveAudio(latestTrack.id, nextOffset)
                                            }
                                        },
                                        onDragEnd = { latestCommitAudio() },
                                        onDragCancel = { latestCommitAudio() }
                                    )
                                }
                        ) {
                            if (!track.muted && peaks.isNotEmpty()) {
                                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 3.dp)) {
                                    val barW = size.width / peaks.size.coerceAtLeast(1)
                                    val midY = size.height / 2f
                                    peaks.forEachIndexed { idx, p ->
                                        val h = (p * size.height * 0.85f).coerceAtLeast(2f)
                                        drawRect(
                                            color = Color(0xFFE39E47).copy(alpha = 0.65f),
                                            topLeft = Offset(idx * barW + 0.5f, midY - h / 2f),
                                            size = Size(max(1.5f, barW - 1.5f), h)
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = track.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Amber vertical playhead needle + 48dp top scrub knob
            val playheadX = (playheadMs * pxPerMs).roundToInt()
            var needleDragStartMs by remember { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier.matchParentSize()
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(playheadX - with(density) { 24.dp.roundToPx() }, 0) }
                        .width(48.dp)
                        .fillMaxHeight()
                ) {
                    // Draggable 48x30 top handle on ruler row
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .width(48.dp)
                            .height(30.dp)
                            .pointerInput(pxPerMs) {
                                detectHorizontalDragGestures(
                                    onDragStart = { needleDragStartMs = latestPlayheadMs.toFloat() },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        needleDragStartMs = (needleDragStartMs + dragAmount / pxPerMs)
                                            .coerceIn(0f, latestTotalMs.toFloat())
                                        latestOnSeek(needleDragStartMs.toLong())
                                    }
                                )
                            },
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(primary)
                        )
                    }

                    // Needle line
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(top = 12.dp)
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(primary)
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineClipItem(
    clip: EditorClip,
    widthDp: Dp,
    dpPerSec: Float,
    isSelected: Boolean,
    frames: List<Bitmap>,
    primary: Color,
    surfaceHigh: Color,
    onSelect: () -> Unit,
    onTrim: (newStartMs: Long, newEndMs: Long) -> Unit,
    onTrimCommit: () -> Unit
) {
    val density = LocalDensity.current
    val pxPerMs = with(density) { dpPerSec.dp.toPx() / 1000f }
    val latestClip by rememberUpdatedState(clip)
    val latestOnTrim by rememberUpdatedState(onTrim)
    val latestOnTrimCommit by rememberUpdatedState(onTrimCommit)

    var leftDragAccum by remember(clip.id) { mutableFloatStateOf(0f) }
    var rightDragAccum by remember(clip.id) { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .width(widthDp)
            .fillMaxHeight()
            .padding(horizontal = 0.5.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(surfaceHigh)
            .then(
                if (isSelected) Modifier.border(2.dp, primary, RoundedCornerShape(10.dp))
                else Modifier
            )
            .clickable(onClick = onSelect)
            .testTag("timeline_clip_${clip.id}")
    ) {
        if (frames.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxSize()) {
                val sliceCount = (widthDp.value / 42f).roundToInt().coerceIn(2, 10)
                for (i in 0 until sliceCount) {
                    val idx = ((i.toFloat() / sliceCount) * frames.size).toInt().coerceIn(0, frames.lastIndex)
                    val bmp = frames[idx]
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        // Micro speed pill when sped up or slowed down
        if (abs(clip.speed - 1f) > 0.01f && widthDp >= 44.dp) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%.2gx", clip.speed),
                    style = KrypticMonoStyle.copy(fontSize = 9.sp),
                    color = primary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        // Active draggable trim handles (shown when selected & wide enough so middle stays tappable)
        if (isSelected && widthDp >= 28.dp) {
            val handleHitWidth = if (widthDp >= 84.dp) 22.dp else (widthDp * 0.24f).coerceAtLeast(10.dp)
            val handleVisualWidth = if (widthDp >= 48.dp) 14.dp else 8.dp
            // Left handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(handleHitWidth)
                    .fillMaxHeight()
                    .pointerInput(clip.id, pxPerMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { leftDragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                leftDragAccum += dragAmount
                                val c = latestClip
                                val deltaSourceMs = ((leftDragAccum / pxPerMs) * c.speed).toLong()
                                if (abs(deltaSourceMs) >= 40L) {
                                    leftDragAccum = 0f
                                    latestOnTrim(c.trimStartMs + deltaSourceMs, c.trimEndMs)
                                }
                            },
                            onDragEnd = { latestOnTrimCommit() },
                            onDragCancel = { latestOnTrimCommit() }
                        )
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .width(handleVisualWidth)
                        .fillMaxHeight()
                        .background(primary),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Color(0xFF221400))
                    )
                }
            }

            // Right handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(handleHitWidth)
                    .fillMaxHeight()
                    .pointerInput(clip.id, pxPerMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { rightDragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                rightDragAccum += dragAmount
                                val c = latestClip
                                val deltaSourceMs = ((rightDragAccum / pxPerMs) * c.speed).toLong()
                                if (abs(deltaSourceMs) >= 40L) {
                                    rightDragAccum = 0f
                                    latestOnTrim(c.trimStartMs, c.trimEndMs + deltaSourceMs)
                                }
                            },
                            onDragEnd = { latestOnTrimCommit() },
                            onDragCancel = { latestOnTrimCommit() }
                        )
                    },
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .width(handleVisualWidth)
                        .fillMaxHeight()
                        .background(primary),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Color(0xFF221400))
                    )
                }
            }
        }
    }
}

fun formatShortTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}

fun formatTimecode(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSec = clamped / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    val tenths = (clamped % 1000L) / 100L
    return String.format(Locale.US, "%02d:%02d.%d", min, sec, tenths)
}
