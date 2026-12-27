package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EditorClip
import com.example.model.EditorProject
import com.example.ui.theme.KrypticMonoStyle
import java.util.Locale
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
    onSeek: (Long) -> Unit,
    onSelectClip: (String) -> Unit,
    onSelectText: (String) -> Unit,
    onTrimClip: (clipId: String, newStartMs: Long, newEndMs: Long, recordUndo: Boolean) -> Unit,
    onAddClipClick: () -> Unit,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val totalMs = project.totalDurationMs.coerceAtLeast(1000L)
    val dpPerSec = zoomPxPerSec.coerceIn(24f, 140f)
    val totalWidthDp = ((totalMs / 1000f) * dpPerSec).coerceAtLeast(220f).dp
    val sidePadDp = 24.dp
    val totalWidthPx = with(density) { totalWidthDp.toPx() }
    val pxPerMs = totalWidthPx / totalMs.toFloat()

    // Keep active playhead gently in view during playback
    LaunchedEffect(playheadMs, isPlaying) {
        if (isPlaying) {
            val playheadX = (playheadMs * pxPerMs).roundToInt()
            if (playheadX < scrollState.value || playheadX > scrollState.value + 420) {
                scrollState.scrollTo((playheadX - 120).coerceAtLeast(0))
            }
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val surfaceLow = MaterialTheme.colorScheme.surfaceContainerLow
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(width = 1.dp, color = outlineVariant.copy(alpha = 0.55f))
    ) {
        // Timeline utility header: Zoom & track count
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "TIMELINE",
                    style = KrypticMonoStyle.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
                    color = onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${project.clips.size} clip${if (project.clips.size == 1) "" else "s"}",
                    style = KrypticMonoStyle.copy(fontSize = 10.sp),
                    color = primary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onZoomChange(zoomPxPerSec - 16f) },
                    modifier = Modifier.testTag("timeline_zoom_out")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ZoomOut,
                        contentDescription = "Zoom out timeline",
                        tint = onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = "${(zoomPxPerSec / 56f * 100f).roundToInt()}%",
                    style = KrypticMonoStyle.copy(fontSize = 10.sp),
                    color = onSurfaceVariant
                )
                IconButton(
                    onClick = { onZoomChange(zoomPxPerSec + 16f) },
                    modifier = Modifier.testTag("timeline_zoom_in")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ZoomIn,
                        contentDescription = "Zoom in timeline",
                        tint = onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onAddClipClick,
                    modifier = Modifier.testTag("timeline_add_clip")
                ) {
                    Surface(
                        color = primary.copy(alpha = 0.16f),
                        shape = CircleShape,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add video clip",
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Scrollable multi-track lanes
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = sidePadDp, vertical = 6.dp)
        ) {
            Column(
                modifier = Modifier.width(totalWidthDp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Time ruler (tap or scrub to seek)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .pointerInput(totalMs, totalWidthPx) {
                            detectTapGestures { offset ->
                                val targetMs = (offset.x / totalWidthPx * totalMs).toLong()
                                onSeek(targetMs)
                            }
                        }
                        .pointerInput(totalMs, totalWidthPx) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val targetMs = (change.position.x / totalWidthPx * totalMs).toLong()
                                onSeek(targetMs)
                            }
                        }
                ) {
                    val stepSec = when {
                        dpPerSec >= 90f -> 1
                        dpPerSec >= 45f -> 2
                        else -> 5
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val totalSec = (totalMs / 1000f)
                        var sec = 0
                        while (sec <= totalSec.toInt() + 1) {
                            val x = (sec / (totalMs / 1000f)) * size.width
                            if (x <= size.width + 2f) {
                                drawLine(
                                    color = outlineVariant,
                                    start = Offset(x, size.height * 0.45f),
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
                            color = onSurfaceVariant.copy(alpha = 0.78f),
                            modifier = Modifier.offset(x = xDp + 2.dp, y = 0.dp)
                        )
                        sec += stepSec
                    }
                }

                // Video filmstrip lane
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    project.clips.forEach { clip ->
                        val widthDp = ((clip.effectiveDurationMs / 1000f) * dpPerSec).coerceAtLeast(36f).dp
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
                            onTrim = { newStart, newEnd, recordUndo ->
                                onTrimClip(clip.id, newStart, newEnd, recordUndo)
                            }
                        )
                    }
                }

                // Built-in clip audio waveform strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    project.clips.forEach { clip ->
                        val widthDp = ((clip.effectiveDurationMs / 1000f) * dpPerSec).coerceAtLeast(36f).dp
                        val peaks = waveforms[clip.id].orEmpty()
                        Box(
                            modifier = Modifier
                                .width(widthDp)
                                .fillMaxHeight()
                                .padding(horizontal = 1.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (clip.muted || !clip.hasAudio) surfaceLow.copy(alpha = 0.55f)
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
                                            color = tertiary.copy(alpha = 0.82f),
                                            topLeft = Offset(idx * barW + 0.5f, midY - h / 2f),
                                            size = Size(max(1.5f, barW - 1.5f), h)
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = if (!clip.hasAudio) "no audio" else "muted",
                                    style = KrypticMonoStyle.copy(fontSize = 8.sp),
                                    color = onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Text overlay track (shown when user has created manual text overlays)
                if (project.textOverlays.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                    ) {
                        project.textOverlays.forEach { ov ->
                            val startDp = ((ov.startMs / 1000f) * dpPerSec).dp
                            val durMs = (ov.endMs - ov.startMs).coerceAtLeast(400L)
                            val wDp = ((durMs / 1000f) * dpPerSec).coerceAtLeast(44f).dp
                            val selected = ov.id == activeTextId
                            Row(
                                modifier = Modifier
                                    .offset(x = startDp)
                                    .width(wDp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) primary.copy(alpha = 0.28f) else surfaceHigh)
                                    .border(
                                        width = if (selected) 1.dp else 0.dp,
                                        color = if (selected) primary else Color.Transparent,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .clickable { onSelectText(ov.id) }
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Title,
                                    contentDescription = null,
                                    tint = primary,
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

                // Extra audio tracks lane
                project.audioTracks.forEach { track ->
                    val startDp = ((track.startOffsetMs / 1000f) * dpPerSec).dp
                    val wDp = ((track.durationMs / 1000f) * dpPerSec).coerceAtLeast(60f).dp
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
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (track.muted) surfaceHigh.copy(alpha = 0.4f)
                                    else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                )
                                .border(
                                    1.dp,
                                    if (track.muted) outlineVariant else MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f),
                                    RoundedCornerShape(6.dp)
                                )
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
                                    .padding(horizontal = 6.dp),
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

            // Amber vertical playhead needle
            val playheadX = (playheadMs * pxPerMs).roundToInt()
            Box(
                modifier = Modifier
                    .matchParentSize()
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(playheadX - 6, 0) }
                        .width(12.dp)
                        .fillMaxHeight()
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(primary)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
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
    widthDp: androidx.compose.ui.unit.Dp,
    dpPerSec: Float,
    isSelected: Boolean,
    frames: List<Bitmap>,
    primary: Color,
    surfaceHigh: Color,
    onSelect: () -> Unit,
    onTrim: (newStartMs: Long, newEndMs: Long, recordUndo: Boolean) -> Unit
) {
    val density = LocalDensity.current
    val pxPerMs = with(density) { dpPerSec.dp.toPx() / 1000f }
    var leftDragAccum by remember(clip.id) { mutableFloatStateOf(0f) }
    var rightDragAccum by remember(clip.id) { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .width(widthDp)
            .fillMaxHeight()
            .padding(horizontal = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(surfaceHigh)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) primary else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp)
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

        // Micro speed / clip label inside frame strip
        if (kotlin.math.abs(clip.speed - 1f) > 0.01f) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(4.dp),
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

        // Active draggable trim handles
        if (isSelected) {
            // Left handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(16.dp)
                    .fillMaxHeight()
                    .background(primary)
                    .pointerInput(clip.id, pxPerMs, clip.trimStartMs, clip.trimEndMs, clip.speed) {
                        detectHorizontalDragGestures(
                            onDragStart = { leftDragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                leftDragAccum += dragAmount
                                val deltaSourceMs = ((leftDragAccum / pxPerMs) * clip.speed).toLong()
                                if (kotlin.math.abs(deltaSourceMs) >= 40L) {
                                    leftDragAccum = 0f
                                    onTrim(clip.trimStartMs + deltaSourceMs, clip.trimEndMs, false)
                                }
                            }
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(2.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(Color(0xFF221400))
                )
            }

            // Right handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(16.dp)
                    .fillMaxHeight()
                    .background(primary)
                    .pointerInput(clip.id, pxPerMs, clip.trimStartMs, clip.trimEndMs, clip.speed) {
                        detectHorizontalDragGestures(
                            onDragStart = { rightDragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                rightDragAccum += dragAmount
                                val deltaSourceMs = ((rightDragAccum / pxPerMs) * clip.speed).toLong()
                                if (kotlin.math.abs(deltaSourceMs) >= 40L) {
                                    rightDragAccum = 0f
                                    onTrim(clip.trimStartMs, clip.trimEndMs + deltaSourceMs, false)
                                }
                            }
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(2.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(Color(0xFF221400))
                )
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
