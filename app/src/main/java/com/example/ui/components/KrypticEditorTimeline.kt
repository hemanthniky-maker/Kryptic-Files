package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GroupWork
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EditorAudioTrack
import com.example.model.EditorClip
import com.example.model.EditorProject
import com.example.model.EditorTextOverlay
import com.example.model.EditorTrack
import com.example.model.EditorTrackType
import com.example.model.EditorTransitionType
import com.example.model.timelineItemKey
import com.example.ui.EditorViewModel
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

private data class TimelineDragPreview(
    val itemId: String,
    val trackType: EditorTrackType,
    val targetTrackId: String,
    val startMs: Long,
    val durationMs: Long,
    val snappedAtMs: Long?
)

private data class TrackVerticalBounds(
    val topPx: Float,
    val bottomPx: Float
)

@Composable
fun KrypticTimelineResizeHandle(
    onResizeDeltaDp: (Float) -> Unit,
    onResetHeight: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    var isResizingHandle by remember { mutableStateOf(false) }
    val latestOnResizeDelta by rememberUpdatedState(onResizeDeltaDp)
    val latestOnResetHeight by rememberUpdatedState(onResetHeight)
    val primary = MaterialTheme.colorScheme.primary
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            isResizingHandle = true
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            latestOnResizeDelta(-dragAmount / density.density)
                        },
                        onDragEnd = { isResizingHandle = false },
                        onDragCancel = { isResizingHandle = false }
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnResetHeight()
                        }
                    )
                }
                .testTag("timeline_resize_handle"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(if (isResizingHandle) 54.dp else 40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (isResizingHandle) primary
                        else outlineVariant.copy(alpha = 0.85f)
                    )
            )
        }
        HorizontalDivider(color = outlineVariant.copy(alpha = 0.25f))
    }
}

/** Natural content-fit height of the timeline for a given set of tracks (zero empty void). */
fun timelineNaturalHeightDp(tracks: List<EditorTrack>): Dp {
    val rulerDp = 30.dp
    val lanesDp = tracks.fold(0.dp) { acc, tr ->
        acc + when (tr.type) {
            EditorTrackType.VIDEO -> 56.dp
            EditorTrackType.AUDIO -> 48.dp
            EditorTrackType.TEXT -> 48.dp
        }
    }
    val gapsDp = (4 * tracks.size).dp
    val verticalPadDp = 8.dp
    return rulerDp + lanesDp + gapsDp + verticalPadDp
}

@Composable
fun KrypticEditorTimeline(
    project: EditorProject,
    activeClipId: String?,
    activeAudioClipId: String?,
    activeTextId: String?,
    playheadMs: Long,
    zoomPxPerSec: Float,
    snapEnabled: Boolean,
    isPlaying: Boolean,
    filmstrips: Map<String, List<Bitmap>>,
    waveforms: Map<String, List<Float>>,
    reversingClipIds: Set<String> = emptySet(),
    maxTracksHeight: Dp = 260.dp,
    timelineHeightDp: Dp? = null,
    onSeek: (Long) -> Unit,
    onSelectClip: (String) -> Unit,
    onSelectAudioClip: (String) -> Unit,
    onSelectText: (String) -> Unit,
    onClearAllSelection: () -> Unit,
    onUnlinkClip: (String) -> Unit,
    onUnlinkAudio: (String) -> Unit,
    onTrimClipByDelta: (clipId: String, isLeft: Boolean, deltaSourceMs: Long) -> Unit,
    onResetClipTrim: (clipId: String) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onDuplicateClip: (clipId: String) -> Unit,
    onToggleClipMute: (clipId: String) -> Unit,
    onDeleteClip: (clipId: String) -> Unit,
    onMoveVideoClip: (clipId: String, targetTrackId: String, newStartMs: Long) -> Unit,
    onTrimAudioClipByDelta: (audioId: String, isLeft: Boolean, deltaMs: Long) -> Unit,
    onResetAudioClipTrim: (audioId: String) -> Unit,
    onDuplicateAudioClip: (audioId: String) -> Unit,
    onToggleAudioTrackMute: (audioId: String) -> Unit,
    onDeleteAudioTrack: (audioId: String) -> Unit,
    onMoveAudioClip: (audioId: String, targetTrackId: String, newStartMs: Long) -> Unit,
    onTrimTextByDelta: (textId: String, isLeft: Boolean, deltaMs: Long) -> Unit,
    onUpdateText: (textId: String, recordUndo: Boolean, transform: (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onDuplicateText: (textId: String) -> Unit,
    onDeleteText: (textId: String) -> Unit,
    onMoveTextOverlay: (textId: String, targetTrackId: String, newStartMs: Long, newDurationMs: Long?) -> Unit,
    onCommitContinuousEdit: () -> Unit,
    onAddTrack: (EditorTrackType) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onToggleTrackVisibility: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onZoomChange: (Float) -> Unit,
    isFadesSheetOpen: Boolean = false,
    onSetClipFades: (clipId: String, fadeInMs: Long, fadeOutMs: Long) -> Unit = { _, _, _ -> },
    onSetAudioFades: (audioId: String, fadeInMs: Long, fadeOutMs: Long) -> Unit = { _, _, _ -> },
    onCloseGap: (trackId: String, gapStartMs: Long, gapEndMs: Long, rippleAllTracks: Boolean) -> Unit = { _, _, _, _ -> },
    onSetClipTransition: (clipId: String, type: EditorTransitionType, durationMs: Long, applyToAll: Boolean) -> Unit = { _, _, _, _ -> },
    selectedTimelineKeys: Set<String> = emptySet(),
    onTapTimelineItem: (EditorTrackType, String) -> Unit = { _, _ -> },
    onEnsureItemSelectedForMenu: (EditorTrackType, String) -> Unit = { _, _ -> },
    onGroupSelected: () -> Unit = {},
    onUngroupItem: (String?) -> Unit = {},
    onDeleteSelected: () -> Unit = {},
    onDeleteGroup: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isMultiSelect = selectedTimelineKeys.size >= 2
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val horizontalScrollState = rememberScrollState()
    val verticalScrollState = rememberScrollState()
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var isPinching by remember { mutableStateOf(false) }
    var pinchSessionActive by remember { mutableStateOf(false) }

    val orderedTracks = remember(project.tracks) {
        project.timelineDisplayTracks()
    }

    // All track rows >= 48.dp so left track headers satisfy minimum touch target height while matching lanes 1:1
    val trackRowHeightDp: (EditorTrackType) -> Dp = { type ->
        when (type) {
            EditorTrackType.VIDEO -> 56.dp
            EditorTrackType.AUDIO -> 48.dp
            EditorTrackType.TEXT -> 48.dp
        }
    }

    val totalMs = project.totalDurationMs.coerceAtLeast(1000L)
    val canvasDurationMs = max(totalMs + 4_000L, 8_000L)
    val sidePadDp = 14.dp
    val leftRailWidthDp = 64.dp
    val laneWidthDp = if (viewportWidthPx > 0) {
        (viewportWidthPx / density.density - sidePadDp.value * 2f).coerceAtLeast(160f)
    } else {
        320f
    }
    val minZoomDpPerSec = (laneWidthDp / (canvasDurationMs / 1000f)).coerceIn(2f, 60f)
    val maxZoomDpPerSec = (laneWidthDp / 0.5f).coerceIn(240f, 2200f)
    val dpPerSec = zoomPxPerSec.coerceIn(minZoomDpPerSec, maxZoomDpPerSec)
    val canvasWidthDp = ((canvasDurationMs / 1000f) * dpPerSec).coerceAtLeast(laneWidthDp).dp

    val naturalHeightDp = timelineNaturalHeightDp(orderedTracks)
    val extraHeightDp = if (timelineHeightDp != null) {
        (timelineHeightDp - naturalHeightDp).coerceAtLeast(0.dp)
    } else 0.dp
    val emptyRowCount = if (extraHeightDp > 4.dp) {
        ceil(extraHeightDp.value / 52f).toInt().coerceAtMost(24)
    } else 0

    val canvasWidthPx = with(density) { canvasWidthDp.toPx() }
    val pxPerMs = canvasWidthPx / canvasDurationMs.toFloat()
    val snapThresholdMs = with(density) { 10.dp.toPx() / pxPerMs.coerceAtLeast(0.001f) }.toLong()

    val latestProject by rememberUpdatedState(project)
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestOnClearAllSelection by rememberUpdatedState(onClearAllSelection)
    val latestPlayheadMs by rememberUpdatedState(playheadMs)
    val latestTotalMs by rememberUpdatedState(totalMs)
    val latestCanvasWidthPx by rememberUpdatedState(canvasWidthPx)
    val latestCanvasDurMs by rememberUpdatedState(canvasDurationMs)
    val latestZoom by rememberUpdatedState(dpPerSec)
    val latestMinZoom by rememberUpdatedState(minZoomDpPerSec)
    val latestMaxZoom by rememberUpdatedState(maxZoomDpPerSec)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)
    val latestSnapEnabled by rememberUpdatedState(snapEnabled)
    val latestPxPerMs by rememberUpdatedState(pxPerMs)
    val latestSnapThresholdMs by rememberUpdatedState(snapThresholdMs)

    var dragPreview by remember { mutableStateOf<TimelineDragPreview?>(null) }
    var lastHapticSnapMs by remember { mutableStateOf<Long?>(null) }
    val trackBoundsMap = remember { mutableStateMapOf<String, TrackVerticalBounds>() }

    var menuTrack by remember { mutableStateOf<EditorTrack?>(null) }
    var showAddTrackMenu by remember { mutableStateOf(false) }
    var timelineEditTextTarget by remember { mutableStateOf<EditorTextOverlay?>(null) }
    var selectedGap by remember { mutableStateOf<TimelineGapKey?>(null) }

    LaunchedEffect(playheadMs, isPlaying, viewportWidthPx, isPinching) {
        if (isPlaying && !isPinching && viewportWidthPx > 0) {
            val playheadX = (playheadMs * pxPerMs).roundToInt()
            val margin = (viewportWidthPx * 0.18f).roundToInt()
            if (playheadX < horizontalScrollState.value || playheadX > horizontalScrollState.value + viewportWidthPx - margin) {
                horizontalScrollState.scrollTo((playheadX - margin).coerceAtLeast(0))
            }
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val secondary = MaterialTheme.colorScheme.secondary
    val surfaceLow = MaterialTheme.colorScheme.surfaceContainerLow
    val surfaceContainer = MaterialTheme.colorScheme.surfaceContainer
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    fun findTargetTrackAtOffsetY(type: EditorTrackType, originTrackId: String, dragOffsetY: Float): String {
        val originBounds = trackBoundsMap[originTrackId] ?: return originTrackId
        val centerY = (originBounds.topPx + originBounds.bottomPx) / 2f + dragOffsetY
        val candidates = orderedTracks.filter { it.type == type }
        val hit = candidates.firstOrNull { tr ->
            val b = trackBoundsMap[tr.id]
            b != null && centerY in b.topPx..b.bottomPx
        }
        return hit?.id ?: originTrackId
    }

    fun computeSnappedStart(
        itemId: String,
        rawStartMs: Long,
        durationMs: Long
    ): Pair<Long, Long?> {
        val safeRaw = rawStartMs.coerceAtLeast(0L)
        if (!latestSnapEnabled) return safeRaw to null
        val anchors = latestProject.snapTargets(excludeId = itemId, playheadMs = latestPlayheadMs)
        val thresh = latestSnapThresholdMs.coerceIn(60L, 450L)

        var bestDelta = Long.MAX_VALUE
        var snappedStart = safeRaw
        var anchorHit: Long? = null

        val rawEnd = safeRaw + durationMs
        anchors.forEach { anchor ->
            val startDiff = abs(safeRaw - anchor)
            if (startDiff <= thresh && startDiff < abs(bestDelta)) {
                bestDelta = anchor - safeRaw
                snappedStart = anchor
                anchorHit = anchor
            }
            val endDiff = abs(rawEnd - anchor)
            if (endDiff <= thresh && endDiff < abs(bestDelta)) {
                bestDelta = anchor - rawEnd
                snappedStart = (anchor - durationMs).coerceAtLeast(0L)
                anchorHit = anchor
            }
        }
        return snappedStart.coerceAtLeast(0L) to anchorHit
    }

    fun computeSnappedTimestamp(itemId: String, rawMs: Long): Long {
        val safe = rawMs.coerceAtLeast(0L)
        if (!latestSnapEnabled) return safe
        val anchors = latestProject.snapTargets(excludeId = itemId, playheadMs = latestPlayheadMs)
        val thresh = latestSnapThresholdMs.coerceIn(60L, 450L)
        val best = anchors.minByOrNull { abs(it - safe) } ?: return safe
        return if (abs(best - safe) <= thresh) best else safe
    }

    val containerHeightMod = if (timelineHeightDp != null) {
        Modifier.height(timelineHeightDp)
    } else {
        Modifier.heightIn(max = maxTracksHeight)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(containerHeightMod)
            .background(surfaceLow)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (timelineHeightDp != null) Modifier.weight(1f) else Modifier)
                .pointerInput(Unit) {
                    detectTapGestures {
                        if (!pinchSessionActive) latestOnClearAllSelection()
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        try {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var currentZoom = latestZoom
                            do {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) {
                                    if (!isPinching) {
                                        isPinching = true
                                        currentZoom = latestZoom
                                    }
                                    pinchSessionActive = true
                                    val zoomFactor = event.calculateZoom()
                                    if (zoomFactor.isFinite() && abs(zoomFactor - 1f) > 0.004f) {
                                        val centroid = event.calculateCentroid(useCurrent = false)
                                        val railOffsetPx = with(density) { (leftRailWidthDp + sidePadDp).toPx() }
                                        val laneX = if (centroid != Offset.Unspecified) {
                                            (centroid.x - railOffsetPx).coerceAtLeast(0f)
                                        } else {
                                            viewportWidthPx / 2f
                                        }
                                        val oldPxPerMs = with(density) { currentZoom.dp.toPx() / 1000f }.coerceAtLeast(0.001f)
                                        val anchorMs = (horizontalScrollState.value + laneX) / oldPxPerMs
                                        val nextZoom = (currentZoom * zoomFactor).coerceIn(latestMinZoom, latestMaxZoom)
                                        currentZoom = nextZoom
                                        latestOnZoomChange(nextZoom)
                                        val newPxPerMs = with(density) { nextZoom.dp.toPx() / 1000f }
                                        val targetScroll = (anchorMs * newPxPerMs - laneX).coerceAtLeast(0f)
                                        horizontalScrollState.dispatchRawDelta(targetScroll - horizontalScrollState.value.toFloat())
                                    }
                                    event.changes.forEach { change -> change.consume() }
                                } else {
                                    if (isPinching) isPinching = false
                                    if (pinchSessionActive) {
                                        event.changes.forEach { change -> change.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            isPinching = false
                            pinchSessionActive = false
                        }
                    }
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(verticalScrollState, enabled = !isPinching && !pinchSessionActive)
            ) {
            // Fixed Left Track Header Rail (visually separated from timeline clips)
            Column(
                modifier = Modifier
                    .width(leftRailWidthDp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .drawBehind {
                        drawLine(
                            color = outlineVariant.copy(alpha = 0.45f),
                            start = Offset(size.width - 0.5f, 0f),
                            end = Offset(size.width - 0.5f, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Ruler-aligned "+ Track" header control
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .clickable { showAddTrackMenu = true }
                        .testTag("timeline_add_track_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add track",
                            tint = primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Track",
                            style = KrypticMonoStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = primary
                        )
                    }
                    DropdownMenu(
                        expanded = showAddTrackMenu,
                        onDismissRequest = { showAddTrackMenu = false }
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Videocam, contentDescription = null, tint = primary) },
                            text = { Text("Add Video track") },
                            onClick = {
                                showAddTrackMenu = false
                                onAddTrack(EditorTrackType.VIDEO)
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = tertiary) },
                            text = { Text("Add Audio track") },
                            onClick = {
                                showAddTrackMenu = false
                                onAddTrack(EditorTrackType.AUDIO)
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null, tint = secondary) },
                            text = { Text("Add Text track") },
                            onClick = {
                                showAddTrackMenu = false
                                onAddTrack(EditorTrackType.TEXT)
                            }
                        )
                    }
                }

                orderedTracks.forEach { track ->
                    val accent = when (track.type) {
                        EditorTrackType.VIDEO -> primary
                        EditorTrackType.AUDIO -> tertiary
                        EditorTrackType.TEXT -> secondary
                    }
                    val typeLabel = when {
                        track.type == EditorTrackType.TEXT &&
                            (track.name.equals("SUB", true) || track.id == EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID) -> "SRT"
                        track.type == EditorTrackType.VIDEO -> "VID"
                        track.type == EditorTrackType.AUDIO -> "AUD"
                        else -> "TXT"
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(trackRowHeightDp(track.type))
                            .padding(start = 4.dp, end = 5.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (track.locked) surfaceContainer.copy(alpha = 0.55f)
                                else surfaceContainer
                            )
                            .clickable { menuTrack = track }
                            .testTag("track_header_${track.id}")
                    ) {
                        // Left color accent bar distinguishing track type
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(3.dp)
                                .fillMaxHeight(0.7f)
                                .clip(RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp))
                                .background(if (!track.visible) onSurfaceVariant.copy(alpha = 0.3f) else accent)
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 5.dp, end = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = track.name,
                                    style = KrypticMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                    color = if (!track.visible) onSurfaceVariant.copy(alpha = 0.45f) else accent
                                )
                                Text(
                                    text = typeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.5.sp),
                                    color = onSurfaceVariant.copy(alpha = 0.55f)
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (track.type != EditorTrackType.AUDIO) {
                                    Icon(
                                        imageVector = if (track.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                        contentDescription = if (track.visible) "Visible" else "Hidden",
                                        tint = if (track.visible) onSurfaceVariant.copy(alpha = 0.7f) else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                if (track.type != EditorTrackType.TEXT) {
                                    Icon(
                                        imageVector = if (track.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = if (track.muted) "Muted" else "Audio on",
                                        tint = if (track.muted) MaterialTheme.colorScheme.error else onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                if (track.locked) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Locked",
                                        tint = primary,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        }

                        if (menuTrack?.id == track.id) {
                            val sameTypeCount = orderedTracks.count { it.type == track.type }
                            val canDelete = if (track.type == EditorTrackType.TEXT) {
                                sameTypeCount > 1 || project.textOverlays.none { it.trackId == track.id }
                            } else {
                                sameTypeCount > 1 && !(track.type == EditorTrackType.VIDEO && project.clips.none { it.trackId != track.id })
                            }
                            DropdownMenu(
                                expanded = true,
                                onDismissRequest = { menuTrack = null }
                            ) {
                                if (track.type != EditorTrackType.AUDIO) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                if (track.visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null
                                            )
                                        },
                                        text = { Text(if (track.visible) "Hide ${track.name}" else "Show ${track.name}") },
                                        onClick = {
                                            menuTrack = null
                                            onToggleTrackVisibility(track.id)
                                        }
                                    )
                                }
                                if (track.type != EditorTrackType.TEXT) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                if (track.muted) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                                contentDescription = null
                                            )
                                        },
                                        text = { Text(if (track.muted) "Unmute ${track.name}" else "Mute ${track.name}") },
                                        onClick = {
                                            menuTrack = null
                                            onToggleTrackMute(track.id)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            if (track.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                            contentDescription = null
                                        )
                                    },
                                    text = { Text(if (track.locked) "Unlock ${track.name}" else "Lock ${track.name}") },
                                    onClick = {
                                        menuTrack = null
                                        onToggleTrackLock(track.id)
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                    text = { Text("Add ${track.type.label} track") },
                                    onClick = {
                                        menuTrack = null
                                        onAddTrack(track.type)
                                    }
                                )
                                if (canDelete) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        text = { Text("Delete ${track.name}", color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuTrack = null
                                            onRemoveTrack(track.id)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Blank filler cells matching extra expanded timeline height (no icons or labels)
                repeat(emptyRowCount) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(start = 4.dp, end = 5.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(surfaceContainer.copy(alpha = 0.25f))
                    )
                }
            }

            // Scrollable Multi-Track Canvas (clips occupy remaining width cleanly)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .onSizeChanged { viewportWidthPx = it.width }
                    .horizontalScroll(horizontalScrollState, enabled = !isPinching && !pinchSessionActive)
                    .padding(start = sidePadDp, end = sidePadDp, top = 4.dp, bottom = 4.dp)
            ) {
                Column(
                    modifier = Modifier.width(canvasWidthDp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Time Ruler with major, half, and minor subdivisions
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    val targetMs = ((offset.x / latestCanvasWidthPx) * latestCanvasDurMs)
                                        .toLong()
                                        .coerceIn(0L, latestTotalMs)
                                    latestOnSeek(targetMs)
                                }
                            }
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    val targetMs = ((change.position.x / latestCanvasWidthPx) * latestCanvasDurMs)
                                        .toLong()
                                        .coerceIn(0L, latestTotalMs)
                                    latestOnSeek(targetMs)
                                }
                            }
                    ) {
                        val (stepMs, subdivisions) = when {
                            dpPerSec >= 360f -> 200L to 4
                            dpPerSec >= 180f -> 500L to 5
                            dpPerSec >= 110f -> 1_000L to 5
                            dpPerSec >= 60f -> 2_000L to 4
                            dpPerSec >= 30f -> 4_000L to 4
                            dpPerSec >= 15f -> 8_000L to 4
                            dpPerSec >= 7f -> 15_000L to 3
                            else -> 30_000L to 3
                        }
                        val minorStepMs = (stepMs / subdivisions).coerceAtLeast(1L)
                        val showTenths = stepMs < 1_000L
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val totalSteps = (canvasDurationMs / minorStepMs).toInt()
                            for (i in 0..totalSteps) {
                                val tMs = i * minorStepMs
                                val x = (tMs.toFloat() / canvasDurationMs.toFloat()) * size.width
                                val isMajor = (i % subdivisions == 0)
                                val isHalf = !isMajor && subdivisions % 2 == 0 && (i % (subdivisions / 2) == 0)
                                val startFrac = when {
                                    isMajor -> 0.64f
                                    isHalf -> 0.76f
                                    else -> 0.85f
                                }
                                val strokeW = when {
                                    isMajor -> 1.6f
                                    isHalf -> 1.2f
                                    else -> 1.0f
                                }
                                val alpha = when {
                                    isMajor -> 0.85f
                                    isHalf -> 0.55f
                                    else -> 0.34f
                                }
                                drawLine(
                                    color = outlineVariant.copy(alpha = alpha),
                                    start = Offset(x, size.height * startFrac),
                                    end = Offset(x, size.height),
                                    strokeWidth = strokeW
                                )
                            }
                        }
                        var labelMs = 0L
                        while (labelMs <= canvasDurationMs) {
                            val xDp = ((labelMs / 1000f) * dpPerSec).dp
                            Text(
                                text = formatRulerTime(labelMs, showTenths),
                                style = KrypticMonoStyle.copy(fontSize = 9.sp),
                                color = onSurfaceVariant.copy(alpha = 0.78f),
                                modifier = Modifier.offset(x = xDp + 3.dp, y = 9.dp)
                            )
                            labelMs += stepMs
                        }
                    }

                    // Horizontal Track Lanes
                    orderedTracks.forEach { track ->
                        val laneBg = when (track.type) {
                            EditorTrackType.VIDEO -> surfaceContainer.copy(alpha = 0.55f)
                            EditorTrackType.AUDIO -> surfaceContainer.copy(alpha = 0.42f)
                            EditorTrackType.TEXT -> surfaceContainer.copy(alpha = 0.35f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(trackRowHeightDp(track.type))
                                .clip(RoundedCornerShape(8.dp))
                                .background(laneBg)
                                .border(0.5.dp, outlineVariant.copy(alpha = 0.22f), RoundedCornerShape(8.dp))
                                .then(
                                    if (!track.visible) Modifier.alpha(0.45f) else Modifier
                                )
                                .pointerInput(track.id) {
                                    detectTapGestures {
                                        if (!pinchSessionActive) {
                                            selectedGap = null
                                            latestOnClearAllSelection()
                                        }
                                    }
                                }
                                .onGloballyPositioned { coords ->
                                    val b = coords.boundsInParent()
                                    trackBoundsMap[track.id] = TrackVerticalBounds(b.top, b.bottom)
                                }
                        ) {
                            when (track.type) {
                                EditorTrackType.VIDEO -> {
                                    val laneClips = project.clips
                                        .filter { it.trackId == track.id }
                                        .sortedBy { it.timelineStartMs }
                                    laneClips.forEachIndexed { idx, clip ->
                                        val isBeingDragged = dragPreview?.itemId == clip.id
                                        val nextClip = laneClips.getOrNull(idx + 1)
                                        val startDpVal = (clip.timelineStartMs / 1000f) * dpPerSec
                                        val rawWidthDpVal = (clip.effectiveDurationMs / 1000f) * dpPerSec
                                        val maxWidthBeforeNext = nextClip?.let {
                                            (((it.timelineStartMs - clip.timelineStartMs) / 1000f) * dpPerSec).coerceAtLeast(1f)
                                        } ?: rawWidthDpVal
                                        val startDp = startDpVal.dp
                                        val widthDp = rawWidthDpVal.coerceAtMost(maxWidthBeforeNext).coerceAtLeast(2f).dp
                                        val itemKey = timelineItemKey(EditorTrackType.VIDEO, clip.id)
                                        val isSelected = itemKey in selectedTimelineKeys || clip.id == activeClipId

                                        TimelineVideoClipItem(
                                            clip = clip,
                                            startDp = startDp,
                                            widthDp = widthDp,
                                            pxPerMsProvider = { latestPxPerMs },
                                            isPinchingProvider = { pinchSessionActive },
                                            isSelected = isSelected,
                                            isMultiSelect = isMultiSelect,
                                            selectedCount = selectedTimelineKeys.size,
                                            isFadesSheetOpen = isFadesSheetOpen,
                                            isTrackLocked = track.locked,
                                            isTrackMuted = track.muted,
                                            isDraggingSource = isBeingDragged,
                                            isReversing = clip.id in reversingClipIds,
                                            frames = filmstrips[clip.id].orEmpty(),
                                            peaks = waveforms[clip.id].orEmpty(),
                                            primary = primary,
                                            secondary = secondary,
                                            tertiary = tertiary,
                                            surfaceHigh = surfaceHigh,
                                            onSelect = {
                                                selectedGap = null
                                                onTapTimelineItem(EditorTrackType.VIDEO, clip.id)
                                            },
                                            onEnsureSelectedForMenu = {
                                                selectedGap = null
                                                onEnsureItemSelectedForMenu(EditorTrackType.VIDEO, clip.id)
                                            },
                                            onGroupSelected = onGroupSelected,
                                            onUngroup = { onUngroupItem(itemKey) },
                                            onDeleteSelected = onDeleteSelected,
                                            onDeleteGroup = { gid -> onDeleteGroup(gid) },
                                            onUnlink = { onUnlinkClip(clip.id) },
                                            onSetFades = { fIn, fOut -> onSetClipFades(clip.id, fIn, fOut) },
                                            onCommitFades = onCommitContinuousEdit,
                                            onLeftTrim = { deltaSourceMs ->
                                                onTrimClipByDelta(clip.id, true, deltaSourceMs)
                                            },
                                            onRightTrim = { deltaSourceMs ->
                                                onTrimClipByDelta(clip.id, false, deltaSourceMs)
                                            },
                                            onTrimEndSnap = { isLeft ->
                                                val cur = latestProject.clips.firstOrNull { it.id == clip.id }
                                                if (cur != null && latestSnapEnabled) {
                                                    if (isLeft) {
                                                        val snappedStart = computeSnappedTimestamp(cur.id, cur.timelineStartMs)
                                                        val diffEff = snappedStart - cur.timelineStartMs
                                                        if (diffEff != 0L) {
                                                            val diffSrc = if (cur.isImage) diffEff else (diffEff * cur.speed).toLong()
                                                            onTrimClipByDelta(cur.id, true, diffSrc)
                                                        }
                                                    } else {
                                                        val snappedEnd = computeSnappedTimestamp(cur.id, cur.timelineEndMs)
                                                        val diffEff = snappedEnd - cur.timelineEndMs
                                                        if (diffEff != 0L) {
                                                            val diffSrc = if (cur.isImage) diffEff else (diffEff * cur.speed).toLong()
                                                            onTrimClipByDelta(cur.id, false, diffSrc)
                                                        }
                                                    }
                                                }
                                                onCommitContinuousEdit()
                                            },
                                            onDragUpdate = { dragDelta ->
                                                val curClip = latestProject.clips.firstOrNull { it.id == clip.id } ?: clip
                                                val rawStart = (curClip.timelineStartMs + (dragDelta.x / latestPxPerMs).toLong()).coerceAtLeast(0L)
                                                val targetId = findTargetTrackAtOffsetY(EditorTrackType.VIDEO, curClip.trackId, dragDelta.y)
                                                val (snappedStart, hitAnchor) = computeSnappedStart(
                                                    itemId = curClip.id,
                                                    rawStartMs = rawStart,
                                                    durationMs = curClip.effectiveDurationMs
                                                )
                                                val intervals = latestProject.clips
                                                    .filter { it.trackId == targetId && it.id != curClip.id }
                                                    .map { it.timelineStartMs to it.timelineEndMs }
                                                val validStart = EditorViewModel.resolveNonOverlappingStart(
                                                    intervals = intervals,
                                                    requestedStartMs = snappedStart,
                                                    itemDurationMs = curClip.effectiveDurationMs
                                                )
                                                val finalAnchor = if (validStart == snappedStart) hitAnchor else null
                                                if (finalAnchor != null && finalAnchor != lastHapticSnapMs) {
                                                    lastHapticSnapMs = finalAnchor
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                } else if (finalAnchor == null) {
                                                    lastHapticSnapMs = null
                                                }
                                                dragPreview = TimelineDragPreview(
                                                    itemId = curClip.id,
                                                    trackType = EditorTrackType.VIDEO,
                                                    targetTrackId = targetId,
                                                    startMs = validStart,
                                                    durationMs = curClip.effectiveDurationMs,
                                                    snappedAtMs = finalAnchor
                                                )
                                            },
                                            onDragDrop = {
                                                val pending = dragPreview
                                                dragPreview = null
                                                lastHapticSnapMs = null
                                                if (pending != null && pending.itemId == clip.id) {
                                                    onMoveVideoClip(clip.id, pending.targetTrackId, pending.startMs)
                                                    onCommitContinuousEdit()
                                                }
                                            },
                                            onDragCancel = {
                                                dragPreview = null
                                                lastHapticSnapMs = null
                                            },
                                            onSplitAtPlayhead = onSplitAtPlayhead,
                                            onDuplicate = { onDuplicateClip(clip.id) },
                                            onToggleMute = { onToggleClipMute(clip.id) },
                                            onResetTrim = { onResetClipTrim(clip.id) },
                                            onDelete = { onDeleteClip(clip.id) }
                                        )
                                    }

                                    // Empty gaps strictly between consecutive video clips
                                    for (i in 1 until laneClips.size) {
                                        val prev = laneClips[i - 1]
                                        val next = laneClips[i]
                                        val gapMs = next.timelineStartMs - prev.timelineEndMs
                                        if (gapMs > 10L) {
                                            val gapKey = TimelineGapKey(track.id, prev.timelineEndMs, next.timelineStartMs)
                                            TimelineGapOverlay(
                                                gapKey = gapKey,
                                                startDp = ((prev.timelineEndMs / 1000f) * dpPerSec).dp,
                                                widthDp = ((gapMs / 1000f) * dpPerSec).dp,
                                                isSelected = selectedGap == gapKey,
                                                isLocked = track.locked,
                                                onSelectGap = {
                                                    latestOnClearAllSelection()
                                                    selectedGap = gapKey
                                                },
                                                onDismissGap = { if (selectedGap == gapKey) selectedGap = null },
                                                onCloseGap = { rippleAll ->
                                                    onCloseGap(track.id, prev.timelineEndMs, next.timelineStartMs, rippleAll)
                                                }
                                            )
                                        } else if (abs(gapMs) <= 10L && dpPerSec >= 18f) {
                                            val prevWidthDp = (prev.effectiveDurationMs / 1000f) * dpPerSec
                                            val nextWidthDp = (next.effectiveDurationMs / 1000f) * dpPerSec
                                            if (prevWidthDp >= 26f && nextWidthDp >= 26f) {
                                                TimelineTransitionSeamConnector(
                                                    clipId = next.id,
                                                    seamCenterDp = ((next.timelineStartMs / 1000f) * dpPerSec).dp,
                                                    currentType = next.transitionInType,
                                                    currentDurationMs = next.transitionInDurationMs,
                                                    isLocked = track.locked,
                                                    primary = primary,
                                                    onApplyTransition = { type, durMs, applyAll ->
                                                        onSetClipTransition(next.id, type, durMs, applyAll)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                EditorTrackType.AUDIO -> {
                                    val laneAudio = project.audioTracks
                                        .filter { it.trackId == track.id }
                                        .sortedBy { it.startOffsetMs }
                                    laneAudio.forEachIndexed { idx, audioClip ->
                                        val isBeingDragged = dragPreview?.itemId == audioClip.id
                                        val nextAudio = laneAudio.getOrNull(idx + 1)
                                        val startDpVal = (audioClip.startOffsetMs / 1000f) * dpPerSec
                                        val rawWidthDpVal = (audioClip.trimmedDurationMs / 1000f) * dpPerSec
                                        val maxWidthBeforeNext = nextAudio?.let {
                                            (((it.startOffsetMs - audioClip.startOffsetMs) / 1000f) * dpPerSec).coerceAtLeast(1f)
                                        } ?: rawWidthDpVal
                                        val startDp = startDpVal.dp
                                        val widthDp = rawWidthDpVal.coerceAtMost(maxWidthBeforeNext).coerceAtLeast(2f).dp
                                        val itemKey = timelineItemKey(EditorTrackType.AUDIO, audioClip.id)
                                        val isSelected = itemKey in selectedTimelineKeys || audioClip.id == activeAudioClipId

                                        TimelineAudioClipItem(
                                            audioClip = audioClip,
                                            startDp = startDp,
                                            widthDp = widthDp,
                                            pxPerMsProvider = { latestPxPerMs },
                                            isPinchingProvider = { pinchSessionActive },
                                            isSelected = isSelected,
                                            isMultiSelect = isMultiSelect,
                                            selectedCount = selectedTimelineKeys.size,
                                            isFadesSheetOpen = isFadesSheetOpen,
                                            isTrackLocked = track.locked,
                                            isTrackMuted = track.muted,
                                            isDraggingSource = isBeingDragged,
                                            peaks = waveforms[audioClip.id].orEmpty(),
                                            primary = primary,
                                            secondary = secondary,
                                            tertiary = tertiary,
                                            surfaceHigh = surfaceHigh,
                                            onSelect = {
                                                selectedGap = null
                                                onTapTimelineItem(EditorTrackType.AUDIO, audioClip.id)
                                            },
                                            onEnsureSelectedForMenu = {
                                                selectedGap = null
                                                onEnsureItemSelectedForMenu(EditorTrackType.AUDIO, audioClip.id)
                                            },
                                            onGroupSelected = onGroupSelected,
                                            onUngroup = { onUngroupItem(itemKey) },
                                            onDeleteSelected = onDeleteSelected,
                                            onDeleteGroup = { gid -> onDeleteGroup(gid) },
                                            onUnlink = { onUnlinkAudio(audioClip.id) },
                                            onSetFades = { fIn, fOut -> onSetAudioFades(audioClip.id, fIn, fOut) },
                                            onCommitFades = onCommitContinuousEdit,
                                            onLeftTrim = { deltaMs ->
                                                onTrimAudioClipByDelta(audioClip.id, true, deltaMs)
                                            },
                                            onRightTrim = { deltaMs ->
                                                onTrimAudioClipByDelta(audioClip.id, false, deltaMs)
                                            },
                                            onTrimCommit = { isLeft ->
                                                val cur = latestProject.audioTracks.firstOrNull { it.id == audioClip.id }
                                                if (cur != null && latestSnapEnabled) {
                                                    if (isLeft) {
                                                        val snappedStart = computeSnappedTimestamp(cur.id, cur.startOffsetMs)
                                                        val diff = snappedStart - cur.startOffsetMs
                                                        if (diff != 0L) onTrimAudioClipByDelta(cur.id, true, diff)
                                                    } else {
                                                        val snappedEnd = computeSnappedTimestamp(cur.id, cur.timelineEndMs)
                                                        val diff = snappedEnd - cur.timelineEndMs
                                                        if (diff != 0L) onTrimAudioClipByDelta(cur.id, false, diff)
                                                    }
                                                }
                                                onCommitContinuousEdit()
                                            },
                                            onDragUpdate = { dragDelta ->
                                                val cur = latestProject.audioTracks.firstOrNull { it.id == audioClip.id } ?: audioClip
                                                val rawStart = (cur.startOffsetMs + (dragDelta.x / latestPxPerMs).toLong()).coerceAtLeast(0L)
                                                val targetId = findTargetTrackAtOffsetY(EditorTrackType.AUDIO, cur.trackId, dragDelta.y)
                                                val (snappedStart, hitAnchor) = computeSnappedStart(
                                                    itemId = cur.id,
                                                    rawStartMs = rawStart,
                                                    durationMs = cur.trimmedDurationMs
                                                )
                                                val intervals = latestProject.audioTracks
                                                    .filter { it.trackId == targetId && it.id != cur.id }
                                                    .map { it.startOffsetMs to it.timelineEndMs }
                                                val validStart = EditorViewModel.resolveNonOverlappingStart(
                                                    intervals = intervals,
                                                    requestedStartMs = snappedStart,
                                                    itemDurationMs = cur.trimmedDurationMs
                                                )
                                                val finalAnchor = if (validStart == snappedStart) hitAnchor else null
                                                if (finalAnchor != null && finalAnchor != lastHapticSnapMs) {
                                                    lastHapticSnapMs = finalAnchor
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                } else if (finalAnchor == null) {
                                                    lastHapticSnapMs = null
                                                }
                                                dragPreview = TimelineDragPreview(
                                                    itemId = cur.id,
                                                    trackType = EditorTrackType.AUDIO,
                                                    targetTrackId = targetId,
                                                    startMs = validStart,
                                                    durationMs = cur.trimmedDurationMs,
                                                    snappedAtMs = finalAnchor
                                                )
                                            },
                                            onDragDrop = {
                                                val pending = dragPreview
                                                dragPreview = null
                                                lastHapticSnapMs = null
                                                if (pending != null && pending.itemId == audioClip.id) {
                                                    onMoveAudioClip(audioClip.id, pending.targetTrackId, pending.startMs)
                                                    onCommitContinuousEdit()
                                                }
                                            },
                                            onDragCancel = {
                                                dragPreview = null
                                                lastHapticSnapMs = null
                                            },
                                            onDuplicate = { onDuplicateAudioClip(audioClip.id) },
                                            onToggleMute = { onToggleAudioTrackMute(audioClip.id) },
                                            onResetTrim = { onResetAudioClipTrim(audioClip.id) },
                                            onDelete = { onDeleteAudioTrack(audioClip.id) }
                                        )
                                    }

                                    // Empty gaps strictly between consecutive audio clips
                                    for (i in 1 until laneAudio.size) {
                                        val prev = laneAudio[i - 1]
                                        val next = laneAudio[i]
                                        val gapMs = next.startOffsetMs - prev.timelineEndMs
                                        if (gapMs > 10L) {
                                            val gapKey = TimelineGapKey(track.id, prev.timelineEndMs, next.startOffsetMs)
                                            TimelineGapOverlay(
                                                gapKey = gapKey,
                                                startDp = ((prev.timelineEndMs / 1000f) * dpPerSec).dp,
                                                widthDp = ((gapMs / 1000f) * dpPerSec).dp,
                                                isSelected = selectedGap == gapKey,
                                                isLocked = track.locked,
                                                onSelectGap = {
                                                    latestOnClearAllSelection()
                                                    selectedGap = gapKey
                                                },
                                                onDismissGap = { if (selectedGap == gapKey) selectedGap = null },
                                                onCloseGap = { rippleAll ->
                                                    onCloseGap(track.id, prev.timelineEndMs, next.startOffsetMs, rippleAll)
                                                }
                                            )
                                        }
                                    }
                                }

                                EditorTrackType.TEXT -> {
                                    val laneTexts = project.textOverlays
                                        .filter { it.trackId == track.id }
                                        .sortedBy { it.startMs }
                                    laneTexts.forEachIndexed { idx, ov ->
                                        val isBeingDragged = dragPreview?.itemId == ov.id
                                        val nextOv = laneTexts.getOrNull(idx + 1)
                                        val startDpVal = (ov.startMs / 1000f) * dpPerSec
                                        val rawWidthDpVal = (ov.durationMs / 1000f) * dpPerSec
                                        val maxWidthBeforeNext = nextOv?.let {
                                            (((it.startMs - ov.startMs) / 1000f) * dpPerSec).coerceAtLeast(1f)
                                        } ?: rawWidthDpVal
                                        val startDp = startDpVal.dp
                                        val widthDp = rawWidthDpVal.coerceAtMost(maxWidthBeforeNext).coerceAtLeast(2f).dp
                                        val itemKey = timelineItemKey(EditorTrackType.TEXT, ov.id)
                                        val isSelected = itemKey in selectedTimelineKeys || ov.id == activeTextId

                                        TimelineTextClipItem(
                                            overlay = ov,
                                            startDp = startDp,
                                            widthDp = widthDp,
                                            pxPerMsProvider = { latestPxPerMs },
                                            isPinchingProvider = { pinchSessionActive },
                                            isSelected = isSelected,
                                            isMultiSelect = isMultiSelect,
                                            selectedCount = selectedTimelineKeys.size,
                                            isTrackLocked = track.locked,
                                            isDraggingSource = isBeingDragged,
                                            primary = primary,
                                            secondary = secondary,
                                            surfaceHigh = surfaceHigh,
                                            onSelect = {
                                                selectedGap = null
                                                onTapTimelineItem(EditorTrackType.TEXT, ov.id)
                                            },
                                            onEnsureSelectedForMenu = {
                                                selectedGap = null
                                                onEnsureItemSelectedForMenu(EditorTrackType.TEXT, ov.id)
                                            },
                                            onGroupSelected = onGroupSelected,
                                            onUngroup = { onUngroupItem(itemKey) },
                                            onDeleteSelected = onDeleteSelected,
                                            onDeleteGroup = { gid -> onDeleteGroup(gid) },
                                            onLeftTrim = { deltaMs ->
                                                onTrimTextByDelta(ov.id, true, deltaMs)
                                            },
                                            onRightTrim = { deltaMs ->
                                                onTrimTextByDelta(ov.id, false, deltaMs)
                                            },
                                            onTrimCommit = { isLeft ->
                                                val cur = latestProject.textOverlays.firstOrNull { it.id == ov.id }
                                                if (cur != null && latestSnapEnabled) {
                                                    if (isLeft) {
                                                        val snappedStart = computeSnappedTimestamp(cur.id, cur.startMs)
                                                        val diff = snappedStart - cur.startMs
                                                        if (diff != 0L) onTrimTextByDelta(cur.id, true, diff)
                                                    } else {
                                                        val snappedEnd = computeSnappedTimestamp(cur.id, cur.endMs)
                                                        val diff = snappedEnd - cur.endMs
                                                        if (diff != 0L) onTrimTextByDelta(cur.id, false, diff)
                                                    }
                                                }
                                                onCommitContinuousEdit()
                                            },
                                            onDragUpdate = { dragDelta ->
                                                val cur = latestProject.textOverlays.firstOrNull { it.id == ov.id } ?: ov
                                                val rawStart = (cur.startMs + (dragDelta.x / latestPxPerMs).toLong()).coerceAtLeast(0L)
                                                val targetId = findTargetTrackAtOffsetY(EditorTrackType.TEXT, cur.trackId, dragDelta.y)
                                                val (snappedStart, hitAnchor) = computeSnappedStart(
                                                    itemId = cur.id,
                                                    rawStartMs = rawStart,
                                                    durationMs = cur.durationMs
                                                )
                                                val intervals = latestProject.textOverlays
                                                    .filter { it.trackId == targetId && it.id != cur.id }
                                                    .map { it.startMs to it.endMs }
                                                val validStart = EditorViewModel.resolveNonOverlappingStart(
                                                    intervals = intervals,
                                                    requestedStartMs = snappedStart,
                                                    itemDurationMs = cur.durationMs
                                                )
                                                val finalAnchor = if (validStart == snappedStart) hitAnchor else null
                                                if (finalAnchor != null && finalAnchor != lastHapticSnapMs) {
                                                    lastHapticSnapMs = finalAnchor
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                } else if (finalAnchor == null) {
                                                    lastHapticSnapMs = null
                                                }
                                                dragPreview = TimelineDragPreview(
                                                    itemId = cur.id,
                                                    trackType = EditorTrackType.TEXT,
                                                    targetTrackId = targetId,
                                                    startMs = validStart,
                                                    durationMs = cur.durationMs,
                                                    snappedAtMs = finalAnchor
                                                )
                                            },
                                            onDragDrop = {
                                                val pending = dragPreview
                                                dragPreview = null
                                                lastHapticSnapMs = null
                                                if (pending != null && pending.itemId == ov.id) {
                                                    onMoveTextOverlay(ov.id, pending.targetTrackId, pending.startMs, null)
                                                    onCommitContinuousEdit()
                                                }
                                            },
                                            onDragCancel = {
                                                dragPreview = null
                                                lastHapticSnapMs = null
                                            },
                                            onEditText = { timelineEditTextTarget = ov },
                                            onDuplicate = { onDuplicateText(ov.id) },
                                            onTogglePill = {
                                                onUpdateText(ov.id, true) { cur ->
                                                    cur.copy(hasBackgroundPill = !cur.hasBackgroundPill)
                                                }
                                            },
                                            onDelete = { onDeleteText(ov.id) }
                                        )
                                    }

                                    // Empty gaps strictly between consecutive text clips
                                    for (i in 1 until laneTexts.size) {
                                        val prev = laneTexts[i - 1]
                                        val next = laneTexts[i]
                                        val gapMs = next.startMs - prev.endMs
                                        if (gapMs > 10L) {
                                            val gapKey = TimelineGapKey(track.id, prev.endMs, next.startMs)
                                            TimelineGapOverlay(
                                                gapKey = gapKey,
                                                startDp = ((prev.endMs / 1000f) * dpPerSec).dp,
                                                widthDp = ((gapMs / 1000f) * dpPerSec).dp,
                                                isSelected = selectedGap == gapKey,
                                                isLocked = track.locked,
                                                onSelectGap = {
                                                    latestOnClearAllSelection()
                                                    selectedGap = gapKey
                                                },
                                                onDismissGap = { if (selectedGap == gapKey) selectedGap = null },
                                                onCloseGap = { rippleAll ->
                                                    onCloseGap(track.id, prev.endMs, next.startMs, rippleAll)
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Ghost target placement box matching exact final drop timestamp
                            val preview = dragPreview
                            if (preview != null && preview.targetTrackId == track.id) {
                                val ghostStartDp = ((preview.startMs / 1000f) * dpPerSec).dp
                                val ghostWidthDp = ((preview.durationMs / 1000f) * dpPerSec).coerceAtLeast(24f).dp
                                val ghostColor = when (preview.trackType) {
                                    EditorTrackType.VIDEO -> primary
                                    EditorTrackType.AUDIO -> tertiary
                                    EditorTrackType.TEXT -> secondary
                                }
                                Box(
                                    modifier = Modifier
                                        .offset(x = ghostStartDp)
                                        .width(ghostWidthDp)
                                        .fillMaxHeight()
                                        .drawBehind {
                                            drawRoundRect(
                                                color = ghostColor.copy(alpha = 0.22f),
                                                cornerRadius = CornerRadius(18f, 18f)
                                            )
                                            drawRoundRect(
                                                color = ghostColor,
                                                cornerRadius = CornerRadius(18f, 18f),
                                                style = Stroke(
                                                    width = 4f,
                                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                                                )
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.84f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = formatTimecode(preview.startMs),
                                            style = KrypticMonoStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                            color = ghostColor,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Blank filler lanes matching extra expanded timeline height (no icons or labels)
                    repeat(emptyRowCount) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(surfaceContainer.copy(alpha = 0.18f))
                                .border(0.5.dp, outlineVariant.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                                .pointerInput(Unit) {
                                    detectTapGestures {
                                        if (!pinchSessionActive) latestOnClearAllSelection()
                                    }
                                }
                        )
                    }
                }

                // Vertical snap anchor highlight line
                val snappedMs = dragPreview?.snappedAtMs
                if (snappedMs != null) {
                    val snapX = (snappedMs * pxPerMs).roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(snapX, 24) }
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(tertiary.copy(alpha = 0.9f))
                    )
                }

                // Amber vertical playhead needle + 48dp scrub thumb
                val playheadX = (playheadMs * pxPerMs).roundToInt()
                var needleDragStartMs by remember { mutableFloatStateOf(0f) }
                Box(modifier = Modifier.matchParentSize()) {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(playheadX - with(density) { 24.dp.roundToPx() }, 0) }
                            .width(48.dp)
                            .fillMaxHeight()
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .width(48.dp)
                                .height(30.dp)
                                .pointerInput(Unit) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { needleDragStartMs = latestPlayheadMs.toFloat() },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            val curPxPerMs = latestPxPerMs.coerceAtLeast(0.001f)
                                            needleDragStartMs = (needleDragStartMs + dragAmount / curPxPerMs)
                                                .coerceIn(0f, latestTotalMs.toFloat())
                                            latestOnSeek(needleDragStartMs.toLong())
                                        }
                                    )
                                },
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .width(14.dp)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp, topStart = 2.dp, topEnd = 2.dp))
                                    .background(primary)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(top = 9.dp)
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(primary)
                        )
                    }
                }
            }
        }
        }
    }

    val editOv = timelineEditTextTarget
    if (editOv != null) {
        var draft by remember(editOv.id) { mutableStateOf(editOv.text) }
        AlertDialog(
            onDismissRequest = { timelineEditTextTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Edit Text") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(120) },
                    label = { Text("Title or caption") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = draft.isNotBlank(),
                    onClick = {
                        val cleaned = draft.trim()
                        if (cleaned.isNotBlank()) {
                            onUpdateText(editOv.id, true) { it.copy(text = cleaned) }
                        }
                        timelineEditTextTarget = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { timelineEditTextTarget = null }) { Text("Cancel") }
            }
        )
    }
}

/**
 * Unified clip body gesture modifier cleanly separating:
 * - Tap -> select item
 * - Drag middle (when selected & unlocked) -> move item freely across timeline & tracks
 * - Long-press & release -> haptic + quick actions menu
 * - Long-press & slide (unlocked) -> haptic + select + move immediately
 */
private fun Modifier.timelineClipBodyGestures(
    itemKey: String,
    isPinchingProvider: () -> Boolean,
    isSelectedProvider: () -> Boolean,
    isTrackLockedProvider: () -> Boolean,
    onSelect: () -> Unit,
    onEnsureSelectedForMenu: () -> Unit,
    onOpenMenu: () -> Unit,
    onDragStart: () -> Unit,
    onDragMove: (totalDrag: Offset) -> Unit,
    onDragDrop: () -> Unit,
    onDragCancel: () -> Unit
): Modifier = this
    .semantics {
        onClick {
            onSelect()
            true
        }
    }
    .pointerInput(itemKey) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.isConsumed || isPinchingProvider()) return@awaitEachGesture

            val touchSlop = viewConfiguration.touchSlop
            val longPressMs = viewConfiguration.longPressTimeoutMillis

            var totalDrag = Offset.Zero
            var isDragging = false
            var movedPastSlop = false
            var cancelledByPinch = false
            var liftedEarly = false
            var upConsumedByOther = false
            var lastUpChange: androidx.compose.ui.input.pointer.PointerInputChange? = null

            // Wait up to longPressTimeout for either quick tap, immediate drag, or long press
            val heldToLongPress = withTimeoutOrNull(longPressMs) {
                while (true) {
                    val event = awaitPointerEvent()
                    if (isPinchingProvider() || event.changes.count { it.pressed } >= 2) {
                        cancelledByPinch = true
                        return@withTimeoutOrNull false
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        liftedEarly = true
                        upConsumedByOther = change?.isConsumed == true
                        lastUpChange = change
                        return@withTimeoutOrNull false
                    }
                    val delta = change.positionChange()
                    totalDrag += delta
                    if (totalDrag.getDistance() > touchSlop) {
                        movedPastSlop = true
                        // Strict select-first drag: swiping an unselected clip always scrolls the timeline
                        if (isSelectedProvider() && !isTrackLockedProvider() && !change.isConsumed) {
                            change.consume()
                            isDragging = true
                            onDragStart()
                            onDragMove(totalDrag)
                        }
                        return@withTimeoutOrNull false
                    }
                }
            }

            if (cancelledByPinch || isPinchingProvider()) {
                if (isDragging) onDragCancel()
                return@awaitEachGesture
            }

            if (liftedEarly && !movedPastSlop && !upConsumedByOther) {
                lastUpChange?.consume()
                onSelect()
                return@awaitEachGesture
            }

            if (heldToLongPress == null) {
                // Preserve existing multi-selection on long-press, then open context menu
                onEnsureSelectedForMenu()
                onOpenMenu()
                while (true) {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                    if (event.changes.none { it.pressed }) {
                        return@awaitEachGesture
                    }
                }
            } else if (isDragging) {
                // Continue active middle-drag until pointer lifts
                while (true) {
                    val event = awaitPointerEvent()
                    if (isPinchingProvider() || event.changes.count { it.pressed } >= 2) {
                        onDragCancel()
                        return@awaitEachGesture
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        change?.consume()
                        onDragDrop()
                        return@awaitEachGesture
                    }
                    val step = change.positionChange()
                    if (step != Offset.Zero) {
                        change.consume()
                        totalDrag += step
                        onDragMove(totalDrag)
                    }
                }
            }
        }
    }

@Composable
private fun TimelineVideoClipItem(
    clip: EditorClip,
    startDp: Dp,
    widthDp: Dp,
    pxPerMsProvider: () -> Float,
    isPinchingProvider: () -> Boolean,
    isSelected: Boolean,
    isMultiSelect: Boolean,
    selectedCount: Int,
    isFadesSheetOpen: Boolean,
    isTrackLocked: Boolean,
    isTrackMuted: Boolean,
    isDraggingSource: Boolean,
    isReversing: Boolean,
    frames: List<Bitmap>,
    peaks: List<Float>,
    primary: Color,
    secondary: Color,
    tertiary: Color,
    surfaceHigh: Color,
    onSelect: () -> Unit,
    onEnsureSelectedForMenu: () -> Unit,
    onGroupSelected: () -> Unit,
    onUngroup: () -> Unit,
    onDeleteSelected: () -> Unit,
    onDeleteGroup: (String) -> Unit,
    onUnlink: () -> Unit,
    onSetFades: (Long, Long) -> Unit,
    onCommitFades: () -> Unit,
    onLeftTrim: (deltaSourceMs: Long) -> Unit,
    onRightTrim: (deltaSourceMs: Long) -> Unit,
    onTrimEndSnap: (isLeft: Boolean) -> Unit,
    onDragUpdate: (totalDrag: Offset) -> Unit,
    onDragDrop: () -> Unit,
    onDragCancel: () -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleMute: () -> Unit,
    onResetTrim: () -> Unit,
    onDelete: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val latestClip by rememberUpdatedState(clip)
    val latestSelected by rememberUpdatedState(isSelected)
    val latestLocked by rememberUpdatedState(isTrackLocked)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnEnsureMenu by rememberUpdatedState(onEnsureSelectedForMenu)
    val latestOnLeftTrim by rememberUpdatedState(onLeftTrim)
    val latestOnRightTrim by rememberUpdatedState(onRightTrim)
    val latestOnTrimEndSnap by rememberUpdatedState(onTrimEndSnap)
    val latestOnDragUpdate by rememberUpdatedState(onDragUpdate)
    val latestOnDragDrop by rememberUpdatedState(onDragDrop)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)

    var leftDragAccum by remember(clip.id) { mutableFloatStateOf(0f) }
    var rightDragAccum by remember(clip.id) { mutableFloatStateOf(0f) }
    var menuExpanded by remember { mutableStateOf(false) }

    val showSingleHandles = isSelected && !isMultiSelect && !isTrackLocked
    val handleHitWidth = if (widthDp >= 96.dp) 28.dp else if (widthDp >= 52.dp) 20.dp else 10.dp
    val handleVisualWidth = if (widthDp >= 64.dp) 18.dp else if (widthDp >= 40.dp) 12.dp else 7.dp
    val cornerRadiusDp = when {
        widthDp >= 36.dp -> 10.dp
        widthDp >= 16.dp -> 5.dp
        else -> 2.dp
    }
    val borderStrokeDp = when {
        !isSelected -> if (clip.groupId != null && widthDp >= 16.dp) 1.5.dp else if (widthDp >= 16.dp) 1.dp else 0.5.dp
        widthDp >= 36.dp -> 2.5.dp
        widthDp >= 16.dp -> 1.5.dp
        else -> 1.dp
    }
    val borderColor = when {
        isSelected -> primary
        clip.groupId != null -> secondary.copy(alpha = 0.78f)
        else -> Color.White.copy(alpha = 0.1f)
    }
    val showFadeHandles = showSingleHandles && (widthDp >= 100.dp || (isFadesSheetOpen && widthDp >= 44.dp))
    val yieldTrimToFades = showSingleHandles && isFadesSheetOpen && widthDp >= 44.dp

    Box(
        modifier = Modifier
            .offset(x = startDp)
            .width(widthDp)
            .fillMaxHeight()
            .alpha(if (isDraggingSource) 0.4f else 1f)
            .clip(RoundedCornerShape(cornerRadiusDp))
            .background(surfaceHigh)
            .border(borderStrokeDp, borderColor, RoundedCornerShape(cornerRadiusDp))
            .testTag("timeline_clip_${clip.id}")
    ) {
        if (frames.isNotEmpty()) {
            val dur = clip.sourceDurationMs.coerceAtLeast(1L).toFloat()
            val startFrac = if (clip.isImage) 0f else (clip.trimStartMs / dur).coerceIn(0f, 0.99f)
            val endFrac = if (clip.isImage) 1f else (clip.trimEndMs / dur).coerceIn(startFrac + 0.01f, 1f)
            val sliceCount = (widthDp.value / 38f).roundToInt().coerceIn(2, 24)
            Row(modifier = Modifier.fillMaxSize()) {
                for (i in 0 until sliceCount) {
                    val u = startFrac + (endFrac - startFrac) * ((i + 0.5f) / sliceCount.toFloat())
                    val idx = (u * frames.size).toInt().coerceIn(0, frames.lastIndex)
                    Image(
                        bitmap = frames[idx].asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        if (clip.hasAudio && !clip.hasDetachedAudio && !clip.isImage && !clip.muted && !isTrackMuted && peaks.isNotEmpty()) {
            val durMs = clip.sourceDurationMs.coerceAtLeast(1L).toFloat()
            val startFrac = (clip.trimStartMs.toFloat() / durMs).coerceIn(0f, 0.999f)
            val endFrac = (clip.trimEndMs.toFloat() / durMs).coerceIn(startFrac + 0.001f, 1f)
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(Color.Black.copy(alpha = 0.45f))
            ) {
                val w = size.width
                val h = size.height
                if (w > 1f && peaks.isNotEmpty()) {
                    val lastIdx = peaks.lastIndex
                    val stepPx = 1.dp.toPx().coerceAtLeast(1f)
                    val sampleCount = (w / stepPx).toInt().coerceAtLeast(2)
                    val spanFrac = endFrac - startFrac
                    val fillPath = Path()
                    val edgePath = Path()
                    fillPath.moveTo(0f, h)
                    for (i in 0..sampleCount) {
                        val rel = i.toFloat() / sampleCount.toFloat()
                        val halfStep = 0.5f / sampleCount.toFloat()
                        val u0 = (startFrac + spanFrac * (rel - halfStep)).coerceIn(startFrac, endFrac)
                        val u1 = (startFrac + spanFrac * (rel + halfStep)).coerceIn(u0, endFrac)
                        val idx0 = (u0 * peaks.size).toInt().coerceIn(0, lastIdx)
                        val idx1 = (u1 * peaks.size).toInt().coerceIn(idx0, lastIdx)
                        var localMax = 0f
                        for (j in idx0..idx1) {
                            val v = peaks[j]
                            if (v > localMax) localMax = v
                        }
                        val x = rel * w
                        val y = (h - localMax.coerceIn(0f, 1f) * h * 0.92f).coerceIn(0f, h)
                        fillPath.lineTo(x, y)
                        if (i == 0) edgePath.moveTo(x, y) else edgePath.lineTo(x, y)
                    }
                    fillPath.lineTo(w, h)
                    fillPath.close()
                    drawPath(
                        path = fillPath,
                        color = tertiary.copy(alpha = 0.55f),
                        style = Fill
                    )
                    drawPath(
                        path = edgePath,
                        color = tertiary.copy(alpha = 0.95f),
                        style = Stroke(width = 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }

        // Top badges (photo / link / speed / reversed / reversing progress)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(horizontal = if (isSelected) handleVisualWidth + 2.dp else 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isReversing) {
                Surface(color = Color.Black.copy(alpha = 0.8f), shape = RoundedCornerShape(4.dp)) {
                    Text(
                        text = "REV…",
                        style = KrypticMonoStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                        color = primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            } else if (clip.isReversed && widthDp >= 44.dp) {
                Surface(color = Color.Black.copy(alpha = 0.75f), shape = RoundedCornerShape(4.dp)) {
                    Text(
                        text = "REV",
                        style = KrypticMonoStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                        color = primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            if (clip.groupId != null && widthDp >= 44.dp) {
                Surface(color = Color.Black.copy(alpha = 0.78f), shape = RoundedCornerShape(4.dp)) {
                    Text(
                        text = "GRP",
                        style = KrypticMonoStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                        color = secondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            if (clip.linkGroupId != null && widthDp >= 44.dp) {
                Surface(color = Color.Black.copy(alpha = 0.72f), shape = RoundedCornerShape(4.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = "Linked audio",
                        tint = tertiary,
                        modifier = Modifier.padding(2.dp).size(10.dp)
                    )
                }
            }
            if (abs(clip.speed - 1f) > 0.01f && !clip.isImage && widthDp >= 48.dp) {
                Surface(color = Color.Black.copy(alpha = 0.75f), shape = RoundedCornerShape(4.dp)) {
                    Text(
                        text = String.format(Locale.US, "%.2gx", clip.speed),
                        style = KrypticMonoStyle.copy(fontSize = 8.sp),
                        color = primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }

        if (clip.isImage && widthDp >= 44.dp) {
            Surface(
                color = Color.Black.copy(alpha = 0.7f),
                shape = RoundedCornerShape(5.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = if (isSelected) handleVisualWidth + 2.dp else 4.dp, vertical = 3.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = "Photo clip",
                    tint = Color.White,
                    modifier = Modifier.padding(2.dp).size(11.dp)
                )
            }
        }

        // Middle body gesture zone strictly inside trim handles
        val centerPad = if (showSingleHandles && widthDp >= 38.dp) handleHitWidth else 0.dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = centerPad)
                .timelineClipBodyGestures(
                    itemKey = clip.id,
                    isPinchingProvider = isPinchingProvider,
                    isSelectedProvider = { latestSelected },
                    isTrackLockedProvider = { latestLocked },
                    onSelect = { latestOnSelect() },
                    onEnsureSelectedForMenu = { latestOnEnsureMenu() },
                    onOpenMenu = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuExpanded = true
                    },
                    onDragStart = {},
                    onDragMove = { delta -> latestOnDragUpdate(delta) },
                    onDragDrop = { latestOnDragDrop() },
                    onDragCancel = { latestOnDragCancel() }
                )
        )

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            if (isMultiSelect) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.GroupWork, contentDescription = null, tint = secondary) },
                    text = { Text("Group selected ($selectedCount)") },
                    onClick = {
                        menuExpanded = false
                        onGroupSelected()
                    }
                )
                if (clip.groupId != null) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = secondary) },
                        text = { Text("Ungroup") },
                        onClick = {
                            menuExpanded = false
                            onUngroup()
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    text = { Text("Delete selected ($selectedCount)", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menuExpanded = false
                        onDeleteSelected()
                    }
                )
            } else {
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null) },
                text = { Text("Split at playhead") },
                enabled = !isTrackLocked,
                onClick = {
                    menuExpanded = false
                    onSplitAtPlayhead()
                }
            )
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                text = { Text("Duplicate") },
                enabled = !isTrackLocked,
                onClick = {
                    menuExpanded = false
                    onDuplicate()
                }
            )
            if (clip.linkGroupId != null) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = tertiary) },
                    text = { Text("Unlink audio") },
                    enabled = !isTrackLocked,
                    onClick = {
                        menuExpanded = false
                        onUnlink()
                    }
                )
            }
            if (!clip.isImage && clip.hasAudio) {
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            if (clip.muted) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = null
                        )
                    },
                    text = { Text(if (clip.muted) "Unmute clip audio" else "Mute clip audio") },
                    enabled = !isTrackLocked,
                    onClick = {
                        menuExpanded = false
                        onToggleMute()
                    }
                )
            }
            val canResetTrim = if (clip.isImage) {
                clip.effectiveDurationMs != 4_000L
            } else {
                clip.trimStartMs > 0L || clip.trimEndMs < clip.sourceDurationMs
            }
            if (canResetTrim) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                    text = { Text(if (clip.isImage) "Reset duration (4s)" else "Reset trim") },
                    enabled = !isTrackLocked,
                    onClick = {
                        menuExpanded = false
                        onResetTrim()
                    }
                )
            }
            val grpId = clip.groupId
            if (grpId != null) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = secondary) },
                    text = { Text("Ungroup") },
                    enabled = !isTrackLocked,
                    onClick = {
                        menuExpanded = false
                        onUngroup()
                    }
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    text = { Text("Delete group", color = MaterialTheme.colorScheme.error) },
                    enabled = !isTrackLocked,
                    onClick = {
                        menuExpanded = false
                        onDeleteGroup(grpId)
                    }
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                leadingIcon = {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                text = { Text("Delete clip", color = MaterialTheme.colorScheme.error) },
                enabled = !isTrackLocked,
                onClick = {
                    menuExpanded = false
                    onDelete()
                }
            )
            }
        }

        // Fade ramp curves + top-corner fade handles (top 30% zone, non-conflicting with trim bars)
        TimelineFadeOverlayAndHandles(
            itemId = clip.id,
            widthDp = widthDp,
            durationMs = clip.effectiveDurationMs,
            fadeInMs = clip.fadeInMs,
            fadeOutMs = clip.fadeOutMs,
            accentColor = primary,
            showHandles = showFadeHandles,
            enlargeHandles = isFadesSheetOpen,
            pxPerMsProvider = pxPerMsProvider,
            onFadesChange = onSetFades,
            onFadesCommit = onCommitFades
        )

        // Enlarged Edge Trim Handles (only when single-selected, unlocked, wide enough, and not yielded to Fades mode)
        if (showSingleHandles && widthDp >= 36.dp && !yieldTrimToFades) {
            TrimHandleEdge(
                isLeft = true,
                hitWidth = handleHitWidth,
                visualWidth = handleVisualWidth,
                accentColor = primary,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxHeight(if (showFadeHandles) 0.56f else 1f)
                    .pointerInput(clip.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { leftDragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                leftDragAccum += dragAmount
                                val c = latestClip
                                val mult = if (c.isImage) 1f else c.speed
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val deltaSourceMs = ((leftDragAccum / curPxPerMs) * mult).toLong()
                                if (abs(deltaSourceMs) >= 20L) {
                                    leftDragAccum = 0f
                                    latestOnLeftTrim(deltaSourceMs)
                                }
                            },
                            onDragEnd = {
                                val c = latestClip
                                val mult = if (c.isImage) 1f else c.speed
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val rem = ((leftDragAccum / curPxPerMs) * mult).toLong()
                                leftDragAccum = 0f
                                if (abs(rem) >= 5L) latestOnLeftTrim(rem)
                                latestOnTrimEndSnap(true)
                            },
                            onDragCancel = {
                                leftDragAccum = 0f
                                latestOnTrimEndSnap(true)
                            }
                        )
                    }
            )

            TrimHandleEdge(
                isLeft = false,
                hitWidth = handleHitWidth,
                visualWidth = handleVisualWidth,
                accentColor = primary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .fillMaxHeight(if (showFadeHandles) 0.56f else 1f)
                    .pointerInput(clip.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { rightDragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                rightDragAccum += dragAmount
                                val c = latestClip
                                val mult = if (c.isImage) 1f else c.speed
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val deltaSourceMs = ((rightDragAccum / curPxPerMs) * mult).toLong()
                                if (abs(deltaSourceMs) >= 20L) {
                                    rightDragAccum = 0f
                                    latestOnRightTrim(deltaSourceMs)
                                }
                            },
                            onDragEnd = {
                                val c = latestClip
                                val mult = if (c.isImage) 1f else c.speed
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val rem = ((rightDragAccum / curPxPerMs) * mult).toLong()
                                rightDragAccum = 0f
                                if (abs(rem) >= 5L) latestOnRightTrim(rem)
                                latestOnTrimEndSnap(false)
                            },
                            onDragCancel = {
                                rightDragAccum = 0f
                                latestOnTrimEndSnap(false)
                            }
                        )
                    }
            )
        }
    }
}

@Composable
private fun TimelineAudioClipItem(
    audioClip: EditorAudioTrack,
    startDp: Dp,
    widthDp: Dp,
    pxPerMsProvider: () -> Float,
    isPinchingProvider: () -> Boolean,
    isSelected: Boolean,
    isMultiSelect: Boolean,
    selectedCount: Int,
    isFadesSheetOpen: Boolean,
    isTrackLocked: Boolean,
    isTrackMuted: Boolean,
    isDraggingSource: Boolean,
    peaks: List<Float>,
    primary: Color,
    secondary: Color,
    tertiary: Color,
    surfaceHigh: Color,
    onSelect: () -> Unit,
    onEnsureSelectedForMenu: () -> Unit,
    onGroupSelected: () -> Unit,
    onUngroup: () -> Unit,
    onDeleteSelected: () -> Unit,
    onDeleteGroup: (String) -> Unit,
    onUnlink: () -> Unit,
    onSetFades: (Long, Long) -> Unit,
    onCommitFades: () -> Unit,
    onLeftTrim: (deltaMs: Long) -> Unit,
    onRightTrim: (deltaMs: Long) -> Unit,
    onTrimCommit: (isLeft: Boolean) -> Unit,
    onDragUpdate: (totalDrag: Offset) -> Unit,
    onDragDrop: () -> Unit,
    onDragCancel: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleMute: () -> Unit,
    onResetTrim: () -> Unit,
    onDelete: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val latestAudio by rememberUpdatedState(audioClip)
    val latestSelected by rememberUpdatedState(isSelected)
    val latestLocked by rememberUpdatedState(isTrackLocked)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnEnsureMenu by rememberUpdatedState(onEnsureSelectedForMenu)
    val latestOnLeftTrim by rememberUpdatedState(onLeftTrim)
    val latestOnRightTrim by rememberUpdatedState(onRightTrim)
    val latestOnTrimCommit by rememberUpdatedState(onTrimCommit)
    val latestOnDragUpdate by rememberUpdatedState(onDragUpdate)
    val latestOnDragDrop by rememberUpdatedState(onDragDrop)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)

    var leftDragAccum by remember(audioClip.id) { mutableFloatStateOf(0f) }
    var rightDragAccum by remember(audioClip.id) { mutableFloatStateOf(0f) }
    var menuExpanded by remember { mutableStateOf(false) }

    val showSingleHandles = isSelected && !isMultiSelect && !isTrackLocked
    val handleHitWidth = if (widthDp >= 88.dp) 26.dp else if (widthDp >= 48.dp) 18.dp else 10.dp
    val handleVisualWidth = if (widthDp >= 60.dp) 16.dp else 10.dp
    val cornerRadiusDp = when {
        widthDp >= 36.dp -> 8.dp
        widthDp >= 16.dp -> 4.dp
        else -> 2.dp
    }
    val borderStrokeDp = when {
        !isSelected -> if (audioClip.groupId != null && widthDp >= 16.dp) 1.5.dp else if (widthDp >= 16.dp) 1.dp else 0.5.dp
        widthDp >= 36.dp -> 2.5.dp
        widthDp >= 16.dp -> 1.5.dp
        else -> 1.dp
    }
    val borderColor = when {
        isSelected -> tertiary
        audioClip.groupId != null -> secondary.copy(alpha = 0.8f)
        else -> tertiary.copy(alpha = 0.45f)
    }
    val effectivelyMuted = audioClip.muted || isTrackMuted
    val showFadeHandles = showSingleHandles && (widthDp >= 100.dp || (isFadesSheetOpen && widthDp >= 44.dp))
    val yieldTrimToFades = showSingleHandles && isFadesSheetOpen && widthDp >= 44.dp

    Box(
        modifier = Modifier
            .offset(x = startDp)
            .width(widthDp)
            .fillMaxHeight()
            .alpha(if (isDraggingSource) 0.4f else 1f)
            .clip(RoundedCornerShape(cornerRadiusDp))
            .background(
                if (effectivelyMuted) surfaceHigh.copy(alpha = 0.55f)
                else tertiary.copy(alpha = 0.16f)
            )
            .border(borderStrokeDp, borderColor, RoundedCornerShape(cornerRadiusDp))
            .testTag("timeline_audio_${audioClip.id}")
    ) {
        if (!effectivelyMuted && peaks.isNotEmpty()) {
            val durMs = audioClip.durationMs.coerceAtLeast(1L).toFloat()
            val startFrac = (audioClip.trimStartMs.toFloat() / durMs).coerceIn(0f, 0.999f)
            val endFrac = (audioClip.trimEndMs.toFloat() / durMs).coerceIn(startFrac + 0.001f, 1f)

            // No horizontal padding so waveform timestamps stay pixel-locked under playhead when selected/unselected
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 3.dp)
            ) {
                val w = size.width
                val h = size.height
                val midY = h / 2f
                drawLine(
                    color = tertiary.copy(alpha = 0.25f),
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1f
                )
                if (w > 1f && peaks.isNotEmpty()) {
                    val lastIdx = peaks.lastIndex
                    val stepPx = 1.dp.toPx().coerceAtLeast(1f)
                    val sampleCount = (w / stepPx).toInt().coerceAtLeast(2)
                    val spanFrac = endFrac - startFrac
                    val effDur = audioClip.trimmedDurationMs.coerceAtLeast(1L).toFloat()
                    val fadeInFrac = (audioClip.fadeInMs / effDur).coerceIn(0f, 0.5f)
                    val fadeOutFrac = (audioClip.fadeOutMs / effDur).coerceIn(0f, 0.5f)
                    val halfStep = 0.5f / sampleCount.toFloat()

                    val xs = FloatArray(sampleCount + 1)
                    val amps = FloatArray(sampleCount + 1)
                    for (i in 0..sampleCount) {
                        val rel = i.toFloat() / sampleCount.toFloat()
                        val u0 = (startFrac + spanFrac * (rel - halfStep)).coerceIn(startFrac, endFrac)
                        val u1 = (startFrac + spanFrac * (rel + halfStep)).coerceIn(u0, endFrac)
                        val idx0 = (u0 * peaks.size).toInt().coerceIn(0, lastIdx)
                        val idx1 = (u1 * peaks.size).toInt().coerceIn(idx0, lastIdx)
                        var localMax = 0f
                        for (j in idx0..idx1) {
                            val v = peaks[j]
                            if (v > localMax) localMax = v
                        }
                        val fadeEnv = when {
                            fadeInFrac > 0.005f && rel < fadeInFrac -> (rel / fadeInFrac).coerceIn(0f, 1f)
                            fadeOutFrac > 0.005f && rel > (1f - fadeOutFrac) -> ((1f - rel) / fadeOutFrac).coerceIn(0f, 1f)
                            else -> 1f
                        }
                        xs[i] = rel * w
                        amps[i] = localMax.coerceIn(0f, 1f) * fadeEnv * h * 0.47f
                    }

                    val fillPath = Path()
                    val upperPath = Path()
                    val lowerPath = Path()
                    for (i in 0..sampleCount) {
                        val x = xs[i]
                        val yTop = midY - amps[i]
                        val yBot = midY + amps[i]
                        if (i == 0) {
                            fillPath.moveTo(x, yTop)
                            upperPath.moveTo(x, yTop)
                            lowerPath.moveTo(x, yBot)
                        } else {
                            fillPath.lineTo(x, yTop)
                            upperPath.lineTo(x, yTop)
                            lowerPath.lineTo(x, yBot)
                        }
                    }
                    for (i in sampleCount downTo 0) {
                        fillPath.lineTo(xs[i], midY + amps[i])
                    }
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        color = tertiary.copy(alpha = 0.42f),
                        style = Fill
                    )
                    drawPath(
                        path = upperPath,
                        color = tertiary.copy(alpha = 0.95f),
                        style = Stroke(width = 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = lowerPath,
                        color = tertiary.copy(alpha = 0.95f),
                        style = Stroke(width = 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }

        // Full body hit surface inside trim handles (prevents padded Row dead-zones)
        val centerPad = if (showSingleHandles && widthDp >= 34.dp) handleHitWidth else 0.dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = centerPad)
                .timelineClipBodyGestures(
                    itemKey = audioClip.id,
                    isPinchingProvider = isPinchingProvider,
                    isSelectedProvider = { latestSelected },
                    isTrackLockedProvider = { latestLocked },
                    onSelect = { latestOnSelect() },
                    onEnsureSelectedForMenu = { latestOnEnsureMenu() },
                    onOpenMenu = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuExpanded = true
                    },
                    onDragStart = {},
                    onDragMove = { delta -> latestOnDragUpdate(delta) },
                    onDragDrop = { latestOnDragDrop() },
                    onDragCancel = { latestOnDragCancel() }
                )
        )

        // Top-aligned compact pill keeps the center mirrored waveform graph unobstructed
        Surface(
            color = Color.Black.copy(alpha = 0.48f),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(
                    start = maxOf(4.dp, if (showSingleHandles) handleVisualWidth + 2.dp else 4.dp),
                    end = maxOf(4.dp, if (showSingleHandles) handleVisualWidth + 2.dp else 4.dp),
                    top = 2.dp
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (effectivelyMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = if (effectivelyMuted) MaterialTheme.colorScheme.error else tertiary,
                    modifier = Modifier.size(10.dp)
                )
                if (audioClip.groupId != null) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "GRP",
                        style = KrypticMonoStyle.copy(fontSize = 7.5.sp, fontWeight = FontWeight.Bold),
                        color = secondary
                    )
                }
                if (audioClip.linkGroupId != null) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = "Linked audio",
                        tint = tertiary,
                        modifier = Modifier.size(9.dp)
                    )
                }
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = audioClip.displayName,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            if (isMultiSelect) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.GroupWork, contentDescription = null, tint = secondary) },
                    text = { Text("Group selected ($selectedCount)") },
                    onClick = {
                        menuExpanded = false
                        onGroupSelected()
                    }
                )
                if (audioClip.groupId != null) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = secondary) },
                        text = { Text("Ungroup") },
                        onClick = {
                            menuExpanded = false
                            onUngroup()
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    text = { Text("Delete selected ($selectedCount)", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menuExpanded = false
                        onDeleteSelected()
                    }
                )
            } else {
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                text = { Text("Duplicate") },
                enabled = !isTrackLocked,
                onClick = {
                    menuExpanded = false
                    onDuplicate()
                }
            )
            if (audioClip.linkGroupId != null) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = tertiary) },
                    text = { Text("Unlink from video") },
                    enabled = !isTrackLocked,
                    onClick = {
                        menuExpanded = false
                        onUnlink()
                    }
                )
            }
            DropdownMenuItem(
                leadingIcon = {
                    Icon(
                        if (audioClip.muted) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = null
                    )
                },
                text = { Text(if (audioClip.muted) "Unmute audio" else "Mute audio") },
                enabled = !isTrackLocked,
                onClick = {
                    menuExpanded = false
                    onToggleMute()
                }
            )
            if (audioClip.trimStartMs > 0L || audioClip.trimEndMs < audioClip.durationMs) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                    text = { Text("Reset trim") },
                    enabled = !isTrackLocked,
                    onClick = {
                        menuExpanded = false
                        onResetTrim()
                    }
                )
            }
            val grpId = audioClip.groupId
            if (grpId != null) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = secondary) },
                    text = { Text("Ungroup") },
                    enabled = !isTrackLocked,
                    onClick = {
                        menuExpanded = false
                        onUngroup()
                    }
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    text = { Text("Delete group", color = MaterialTheme.colorScheme.error) },
                    enabled = !isTrackLocked,
                    onClick = {
                        menuExpanded = false
                        onDeleteGroup(grpId)
                    }
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                leadingIcon = {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                text = { Text("Delete audio", color = MaterialTheme.colorScheme.error) },
                enabled = !isTrackLocked,
                onClick = {
                    menuExpanded = false
                    onDelete()
                }
            )
            }
        }

        // Fade ramp curves + top-corner fade handles on audio clips
        TimelineFadeOverlayAndHandles(
            itemId = audioClip.id,
            widthDp = widthDp,
            durationMs = audioClip.trimmedDurationMs,
            fadeInMs = audioClip.fadeInMs,
            fadeOutMs = audioClip.fadeOutMs,
            accentColor = tertiary,
            showHandles = showFadeHandles,
            enlargeHandles = isFadesSheetOpen,
            pxPerMsProvider = pxPerMsProvider,
            onFadesChange = onSetFades,
            onFadesCommit = onCommitFades
        )

        if (showSingleHandles && widthDp >= 36.dp && !yieldTrimToFades) {
            TrimHandleEdge(
                isLeft = true,
                hitWidth = handleHitWidth,
                visualWidth = handleVisualWidth,
                accentColor = tertiary,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxHeight(if (showFadeHandles) 0.56f else 1f)
                    .pointerInput(audioClip.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { leftDragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                leftDragAccum += dragAmount
                                val mult = latestAudio.speed.coerceIn(0.25f, 4f)
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val deltaMs = ((leftDragAccum / curPxPerMs) * mult).toLong()
                                if (abs(deltaMs) >= 20L) {
                                    leftDragAccum = 0f
                                    latestOnLeftTrim(deltaMs)
                                }
                            },
                            onDragEnd = {
                                val mult = latestAudio.speed.coerceIn(0.25f, 4f)
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val rem = ((leftDragAccum / curPxPerMs) * mult).toLong()
                                leftDragAccum = 0f
                                if (abs(rem) >= 5L) latestOnLeftTrim(rem)
                                latestOnTrimCommit(true)
                            },
                            onDragCancel = {
                                leftDragAccum = 0f
                                latestOnTrimCommit(true)
                            }
                        )
                    }
            )
            TrimHandleEdge(
                isLeft = false,
                hitWidth = handleHitWidth,
                visualWidth = handleVisualWidth,
                accentColor = tertiary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .fillMaxHeight(if (showFadeHandles) 0.56f else 1f)
                    .pointerInput(audioClip.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { rightDragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                rightDragAccum += dragAmount
                                val mult = latestAudio.speed.coerceIn(0.25f, 4f)
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val deltaMs = ((rightDragAccum / curPxPerMs) * mult).toLong()
                                if (abs(deltaMs) >= 20L) {
                                    rightDragAccum = 0f
                                    latestOnRightTrim(deltaMs)
                                }
                            },
                            onDragEnd = {
                                val mult = latestAudio.speed.coerceIn(0.25f, 4f)
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val rem = ((rightDragAccum / curPxPerMs) * mult).toLong()
                                rightDragAccum = 0f
                                if (abs(rem) >= 5L) latestOnRightTrim(rem)
                                latestOnTrimCommit(false)
                            },
                            onDragCancel = {
                                rightDragAccum = 0f
                                latestOnTrimCommit(false)
                            }
                        )
                    }
            )
        }
    }
}

@Composable
private fun TimelineTextClipItem(
    overlay: EditorTextOverlay,
    startDp: Dp,
    widthDp: Dp,
    pxPerMsProvider: () -> Float,
    isPinchingProvider: () -> Boolean,
    isSelected: Boolean,
    isMultiSelect: Boolean,
    selectedCount: Int,
    isTrackLocked: Boolean,
    isDraggingSource: Boolean,
    primary: Color,
    secondary: Color,
    surfaceHigh: Color,
    onSelect: () -> Unit,
    onEnsureSelectedForMenu: () -> Unit,
    onGroupSelected: () -> Unit,
    onUngroup: () -> Unit,
    onDeleteSelected: () -> Unit,
    onDeleteGroup: (String) -> Unit,
    onLeftTrim: (deltaMs: Long) -> Unit,
    onRightTrim: (deltaMs: Long) -> Unit,
    onTrimCommit: (isLeft: Boolean) -> Unit,
    onDragUpdate: (totalDrag: Offset) -> Unit,
    onDragDrop: () -> Unit,
    onDragCancel: () -> Unit,
    onEditText: () -> Unit,
    onDuplicate: () -> Unit,
    onTogglePill: () -> Unit,
    onDelete: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val latestSelected by rememberUpdatedState(isSelected)
    val latestLocked by rememberUpdatedState(isTrackLocked)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnEnsureMenu by rememberUpdatedState(onEnsureSelectedForMenu)
    val latestOnLeftTrim by rememberUpdatedState(onLeftTrim)
    val latestOnRightTrim by rememberUpdatedState(onRightTrim)
    val latestOnTrimCommit by rememberUpdatedState(onTrimCommit)
    val latestOnDragUpdate by rememberUpdatedState(onDragUpdate)
    val latestOnDragDrop by rememberUpdatedState(onDragDrop)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)

    var leftDragAccum by remember(overlay.id) { mutableFloatStateOf(0f) }
    var rightDragAccum by remember(overlay.id) { mutableFloatStateOf(0f) }
    var menuExpanded by remember { mutableStateOf(false) }

    val showSingleHandles = isSelected && !isMultiSelect && !isTrackLocked
    val handleHitWidth = if (widthDp >= 78.dp) 22.dp else 14.dp
    val handleVisualWidth = if (widthDp >= 54.dp) 14.dp else 9.dp

    val textCornerDp = when {
        widthDp >= 36.dp -> 7.dp
        widthDp >= 16.dp -> 4.dp
        else -> 2.dp
    }
    val textBorderDp = when {
        !isSelected -> if (overlay.groupId != null && widthDp >= 16.dp) 1.5.dp else if (widthDp >= 16.dp) 1.dp else 0.5.dp
        widthDp >= 36.dp -> 2.dp
        else -> 1.dp
    }
    val borderColor = when {
        isSelected -> primary
        overlay.groupId != null -> secondary.copy(alpha = 0.85f)
        else -> secondary.copy(alpha = 0.4f)
    }

    Box(
        modifier = Modifier
            .offset(x = startDp)
            .width(widthDp)
            .fillMaxHeight()
            .alpha(if (isDraggingSource) 0.4f else 1f)
            .clip(RoundedCornerShape(textCornerDp))
            .background(
                if (isSelected) secondary.copy(alpha = 0.24f) else surfaceHigh
            )
            .border(textBorderDp, borderColor, RoundedCornerShape(textCornerDp))
            .testTag("timeline_text_${overlay.id}")
    ) {
        val centerPad = if (showSingleHandles && widthDp >= 40.dp) handleHitWidth else 0.dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = centerPad)
                .timelineClipBodyGestures(
                    itemKey = overlay.id,
                    isPinchingProvider = isPinchingProvider,
                    isSelectedProvider = { latestSelected },
                    isTrackLockedProvider = { latestLocked },
                    onSelect = { latestOnSelect() },
                    onEnsureSelectedForMenu = { latestOnEnsureMenu() },
                    onOpenMenu = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuExpanded = true
                    },
                    onDragStart = {},
                    onDragMove = { delta -> latestOnDragUpdate(delta) },
                    onDragDrop = { latestOnDragDrop() },
                    onDragCancel = { latestOnDragCancel() }
                )
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = maxOf(6.dp, centerPad)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Title,
                contentDescription = null,
                tint = if (isSelected) primary else secondary,
                modifier = Modifier.size(12.dp)
            )
            if (overlay.groupId != null && widthDp >= 44.dp) {
                Spacer(modifier = Modifier.width(3.dp))
                Surface(color = Color.Black.copy(alpha = 0.65f), shape = RoundedCornerShape(4.dp)) {
                    Text(
                        text = "GRP",
                        style = KrypticMonoStyle.copy(fontSize = 7.5.sp, fontWeight = FontWeight.Bold),
                        color = secondary,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = overlay.text,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            if (isMultiSelect) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.GroupWork, contentDescription = null, tint = secondary) },
                    text = { Text("Group selected ($selectedCount)") },
                    onClick = {
                        menuExpanded = false
                        onGroupSelected()
                    }
                )
                if (overlay.groupId != null) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = secondary) },
                        text = { Text("Ungroup") },
                        onClick = {
                            menuExpanded = false
                            onUngroup()
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    text = { Text("Delete selected ($selectedCount)", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menuExpanded = false
                        onDeleteSelected()
                    }
                )
            } else {
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                text = { Text("Edit text") },
                enabled = !isTrackLocked,
                onClick = {
                    menuExpanded = false
                    onEditText()
                }
            )
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                text = { Text("Duplicate") },
                enabled = !isTrackLocked,
                onClick = {
                    menuExpanded = false
                    onDuplicate()
                }
            )
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null) },
                text = { Text(if (overlay.hasBackgroundPill) "Hide background pill" else "Show background pill") },
                enabled = !isTrackLocked,
                onClick = {
                    menuExpanded = false
                    onTogglePill()
                }
            )
            val grpId = overlay.groupId
            if (grpId != null) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = secondary) },
                    text = { Text("Ungroup") },
                    enabled = !isTrackLocked,
                    onClick = {
                        menuExpanded = false
                        onUngroup()
                    }
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    text = { Text("Delete group", color = MaterialTheme.colorScheme.error) },
                    enabled = !isTrackLocked,
                    onClick = {
                        menuExpanded = false
                        onDeleteGroup(grpId)
                    }
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                leadingIcon = {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                text = { Text("Delete text", color = MaterialTheme.colorScheme.error) },
                enabled = !isTrackLocked,
                onClick = {
                    menuExpanded = false
                    onDelete()
                }
            )
            }
        }

        if (showSingleHandles && widthDp >= 38.dp) {
            TrimHandleEdge(
                isLeft = true,
                hitWidth = handleHitWidth,
                visualWidth = handleVisualWidth,
                accentColor = primary,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .pointerInput(overlay.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { leftDragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                leftDragAccum += dragAmount
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val deltaMs = (leftDragAccum / curPxPerMs).toLong()
                                if (abs(deltaMs) >= 20L) {
                                    leftDragAccum = 0f
                                    latestOnLeftTrim(deltaMs)
                                }
                            },
                            onDragEnd = {
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val rem = (leftDragAccum / curPxPerMs).toLong()
                                leftDragAccum = 0f
                                if (abs(rem) >= 5L) latestOnLeftTrim(rem)
                                latestOnTrimCommit(true)
                            },
                            onDragCancel = {
                                leftDragAccum = 0f
                                latestOnTrimCommit(true)
                            }
                        )
                    }
            )
            TrimHandleEdge(
                isLeft = false,
                hitWidth = handleHitWidth,
                visualWidth = handleVisualWidth,
                accentColor = primary,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .pointerInput(overlay.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { rightDragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                rightDragAccum += dragAmount
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val deltaMs = (rightDragAccum / curPxPerMs).toLong()
                                if (abs(deltaMs) >= 20L) {
                                    rightDragAccum = 0f
                                    latestOnRightTrim(deltaMs)
                                }
                            },
                            onDragEnd = {
                                val curPxPerMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val rem = (rightDragAccum / curPxPerMs).toLong()
                                rightDragAccum = 0f
                                if (abs(rem) >= 5L) latestOnRightTrim(rem)
                                latestOnTrimCommit(false)
                            },
                            onDragCancel = {
                                rightDragAccum = 0f
                                latestOnTrimCommit(false)
                            }
                        )
                    }
            )
        }
    }
}

@Composable
private fun TrimHandleEdge(
    isLeft: Boolean,
    hitWidth: Dp,
    visualWidth: Dp,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(hitWidth)
            .fillMaxHeight(),
        contentAlignment = if (isLeft) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        Box(
            modifier = Modifier
                .width(visualWidth)
                .fillMaxHeight()
                .background(accentColor),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(Color(0xFF1F1400))
            )
        }
    }
}

fun formatShortTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}

private fun formatRulerTime(ms: Long, showTenths: Boolean): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSec = clamped / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return if (showTenths) {
        val tenths = (clamped % 1000L) / 100L
        String.format(Locale.US, "%d:%02d.%d", min, sec, tenths)
    } else {
        String.format(Locale.US, "%d:%02d", min, sec)
    }
}

fun formatTimecode(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSec = clamped / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    val tenths = (clamped % 1000L) / 100L
    return String.format(Locale.US, "%02d:%02d.%d", min, sec, tenths)
}
