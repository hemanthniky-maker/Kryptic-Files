package com.example.explorer.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.DpOffset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.explorer.core.ExplorerFormatters
import com.example.model.ExplorerItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun subfolderTabLabel(item: ExplorerItem): String {
    val fp = item.folderPath.trim().trimEnd('/')
    if (fp.isNotBlank()) {
        val seg = fp.substringAfterLast('/')
        if (seg.isNotBlank()) return seg
    }
    if (item.uri.scheme == "file" && !item.uri.path.isNullOrBlank()) {
        val parentName = File(item.uri.path!!).parentFile?.name
        if (!parentName.isNullOrBlank()) return parentName
    }
    return "Other"
}

fun dateGroupLabel(timeMs: Long): String {
    if (timeMs <= 0L) return "Earlier"
    val calNow = Calendar.getInstance()
    val calItem = Calendar.getInstance().apply { timeInMillis = timeMs }
    val sameYear = calNow.get(Calendar.YEAR) == calItem.get(Calendar.YEAR)
    val dayDiff = calNow.get(Calendar.DAY_OF_YEAR) - calItem.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "Today"
        sameYear && dayDiff == 1 -> "Yesterday"
        sameYear -> SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(timeMs))
        else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timeMs))
    }
}

fun monthYearLabel(timeMs: Long): String {
    if (timeMs <= 0L) return ""
    return SimpleDateFormat("MMM, yyyy", Locale.getDefault()).format(Date(timeMs))
}

@Composable
fun SubfolderFilterTabs(
    folders: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (folders.isEmpty()) return
    val tabs = remember(folders) { listOf("All") + folders }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEach { tab ->
                val active = tab == selected
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .clickable { onSelect(tab) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = tab,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .height(2.5.dp)
                            .width(if (active) 28.dp else 0.dp)
                            .clip(CircleShape)
                            .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    }
}

@Composable
fun DateGroupHeader(
    label: String,
    allSelected: Boolean,
    onToggleDay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        IconButton(
            onClick = onToggleDay,
            modifier = Modifier.testTag("date_group_select_$label")
        ) {
            Icon(
                imageVector = if (allSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (allSelected) "Deselect $label" else "Select all in $label",
                tint = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaThumbTile(
    item: ExplorerItem,
    selected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sizeText = remember(item.sizeBytes) {
        ExplorerFormatters.formatSize(context, item.sizeBytes)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                else Modifier
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        ExplorerFileThumb(
            item = item,
            cornerRadius = 12.dp,
            showBadgeOverlay = false,
            modifier = Modifier.fillMaxSize()
        )

        // Centered white Play circle for videos (matches reference 204158)
        if (item.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play video",
                    tint = Color(0xFF1A1A1F),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // File size pill in top-right (matches references 204158 & 204153)
        if (item.sizeBytes > 0L) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = sizeText,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
            )
        }

        if (isSelectionMode || selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (selected) "Selected" else "Not selected",
                    tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

data class DatePeriodTick(
    val label: String,
    val shortLabel: String,
    val targetIndex: Int,
    val fraction: Float
)

/**
 * Compact edge-attached circular scroll handle matching Google Files with tiny month/year
 * ticks derived strictly from periods that actually contain files in the list.
 */
@Composable
fun FastScrollDatePill(
    label: String,
    onJumpTop: () -> Unit,
    onJumpBottom: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (label.isBlank()) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .clickable(onClick = onJumpTop)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

/**
 * Clean MaterialFiles-style edge fast-scroller:
 * - Zero permanent edge date labels overlapping row overflow menus
 * - Generous touch target (44.dp wide x 54.dp tall draggable handle)
 * - Floating indicator pill appears ONLY while dragging
 */
@Composable
fun EdgeDateSlider(
    ticks: List<DatePeriodTick>,
    activeLabel: String,
    scrollFraction: Float,
    totalItems: Int = 0,
    isListScrolling: Boolean = false,
    labelForIndex: ((Int) -> String)? = null,
    onScrubToIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (ticks.isEmpty()) return
    var isDragging by remember { mutableStateOf(false) }
    var showPill by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(scrollFraction.coerceIn(0f, 1f)) }
    var trackHeightPx by remember { mutableFloatStateOf(1f) }
    var previewLabel by remember { mutableStateOf(activeLabel) }

    LaunchedEffect(activeLabel) {
        if (!isDragging && activeLabel.isNotBlank()) {
            previewLabel = activeLabel
        }
    }

    LaunchedEffect(isDragging, isListScrolling, scrollFraction) {
        if (isDragging || isListScrolling) {
            showPill = true
        } else if (showPill) {
            delay(1100L)
            showPill = false
        }
    }

    val displayFraction = if (isDragging) dragFraction else scrollFraction.coerceIn(0f, 1f)
    val density = LocalDensity.current
    val thumbHeightDp = 52.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
    val thumbYDp = with(density) {
        (displayFraction * (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)).toDp()
    }

    val currentTicks by rememberUpdatedState(ticks)
    val currentTotalItems by rememberUpdatedState(totalItems)
    val currentTrackHeightPx by rememberUpdatedState(trackHeightPx)
    val currentDisplayFraction by rememberUpdatedState(displayFraction)
    val currentLabelForIndex by rememberUpdatedState(labelForIndex)
    val currentOnScrubToIndex by rememberUpdatedState(onScrubToIndex)

    fun scrubAt(yPx: Float) {
        val activeTicks = currentTicks
        if (activeTicks.isEmpty()) return
        val usable = (currentTrackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val frac = ((yPx - thumbHeightPx * 0.5f) / usable).coerceIn(0f, 1f)
        dragFraction = frac
        val nearestTick = activeTicks.minByOrNull { kotlin.math.abs(it.fraction - frac) } ?: activeTicks.first()
        val count = currentTotalItems
        val targetIndex = if (count > 1) {
            (frac * (count - 1)).toInt().coerceIn(0, count - 1)
        } else {
            nearestTick.targetIndex
        }
        previewLabel = currentLabelForIndex?.invoke(targetIndex)?.takeIf { it.isNotBlank() } ?: nearestTick.label
        currentOnScrubToIndex(targetIndex)
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(48.dp)
            .padding(vertical = 12.dp)
            .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
    ) {
        // Floating date pill visible while dragging AND actively scrolling
        val labelToShow = previewLabel.ifBlank { activeLabel }
        if ((isDragging || showPill) && labelToShow.isNotBlank()) {
            Surface(
                shape = CircleShape,
                color = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-50).dp, y = (thumbYDp + 6.dp).coerceAtLeast(0.dp))
            ) {
                Text(
                    text = labelToShow,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isDragging) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Generous edge-attached draggable handle
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(y = thumbYDp)
                .width(48.dp)
                .height(thumbHeightDp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            isDragging = true
                            val startY = currentDisplayFraction * (currentTrackHeightPx - thumbHeightPx).coerceAtLeast(1f) + thumbHeightPx * 0.5f
                            scrubAt(startY)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val curY = dragFraction * (currentTrackHeightPx - thumbHeightPx).coerceAtLeast(1f) + thumbHeightPx * 0.5f
                            scrubAt(curY + dragAmount)
                        }
                    )
                },
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                color = if (isDragging) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f)
                },
                tonalElevation = 4.dp,
                modifier = Modifier
                    .width(34.dp)
                    .height(48.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    val iconTint = if (isDragging) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    Icon(
                        Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Scroll list",
                        tint = iconTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Long-press any row in a LazyColumn and slide up/down to continuously select or deselect
 * all items in that range, intercepted on PointerEventPass.Initial so child combinedClickable
 * rows never swallow the drag gesture. Includes haptic feedback and edge auto-scrolling.
 */
fun Modifier.dragSelectOnLongPress(
    listState: LazyListState,
    itemKeysByIndex: List<String?>,
    selectedKeys: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    haptics: HapticFeedback
): Modifier = composed {
    val currentKeys by rememberUpdatedState(itemKeysByIndex)
    val currentSelected by rememberUpdatedState(selectedKeys)
    val currentOnChange by rememberUpdatedState(onSelectionChange)
    val scope = rememberCoroutineScope()

    this.pointerInput(listState) {
        val touchSlop = viewConfiguration.touchSlop
        val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis

        fun indexAt(y: Float): Int? {
            return listState.layoutInfo.visibleItemsInfo
                .firstOrNull { info -> y >= info.offset && y <= info.offset + info.size }
                ?.index
        }

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val pointerId = down.id
            val downPos = down.position
            var lastPos = downPos
            var longPressTriggered = false
            var movedPastSlopBeforeLongPress = false

            val startTimeMs = System.currentTimeMillis()
            while (true) {
                val elapsed = System.currentTimeMillis() - startTimeMs
                val remaining = (longPressTimeoutMs - elapsed).coerceAtLeast(0L)
                val event = withTimeoutOrNull(remaining) {
                    awaitPointerEvent(pass = PointerEventPass.Initial)
                }
                if (event == null) {
                    longPressTriggered = true
                    break
                }
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                if (!change.pressed) {
                    // Released before long press fired
                    return@awaitEachGesture
                }
                lastPos = change.position
                val dist = (lastPos - downPos).getDistance()
                if (dist > touchSlop) {
                    movedPastSlopBeforeLongPress = true
                    break
                }
            }

            if (!longPressTriggered || movedPastSlopBeforeLongPress) {
                return@awaitEachGesture
            }

            val hitIdx = indexAt(lastPos.y) ?: return@awaitEachGesture
            val hitKey = currentKeys.getOrNull(hitIdx) ?: return@awaitEachGesture

            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            val initialSelected = currentSelected
            val anchorIndex = hitIdx
            val addMode = hitKey !in currentSelected
            var lastPointerY = lastPos.y
            var lastAppliedTarget = hitIdx

            fun applyRange(targetIdx: Int) {
                if (targetIdx < 0 || currentKeys.isEmpty()) return
                val lo = minOf(anchorIndex, targetIdx).coerceAtLeast(0)
                val hi = maxOf(anchorIndex, targetIdx).coerceAtMost(currentKeys.lastIndex)
                val next = initialSelected.toMutableSet()
                for (i in lo..hi) {
                    val k = currentKeys.getOrNull(i) ?: continue
                    if (addMode) next.add(k) else next.remove(k)
                }
                currentOnChange(next)
            }

            applyRange(hitIdx)

            val autoScrollJob: Job = scope.launch {
                val threshold = 76.dp.toPx()
                while (true) {
                    val height = listState.layoutInfo.viewportSize.height.toFloat()
                    val delta = when {
                        lastPointerY < threshold -> -((threshold - lastPointerY) / 3f).coerceIn(4f, 24f)
                        lastPointerY > height - threshold -> ((lastPointerY - (height - threshold)) / 3f).coerceIn(4f, 24f)
                        else -> 0f
                    }
                    if (delta != 0f) {
                        listState.scrollBy(delta)
                        indexAt(lastPointerY)?.let { idx ->
                            if (idx != lastAppliedTarget) {
                                lastAppliedTarget = idx
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                applyRange(idx)
                            }
                        }
                    }
                    delay(16L)
                }
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                    lastPointerY = change.position.y
                    change.consume()
                    indexAt(lastPointerY)?.let { idx ->
                        if (idx != lastAppliedTarget) {
                            lastAppliedTarget = idx
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            applyRange(idx)
                        }
                    }
                }
            } finally {
                autoScrollJob.cancel()
            }
        }
    }
}

/**
 * Long-press any tile in a LazyVerticalGrid and slide up/down/across to select or deselect
 * an entire range continuously, intercepted on PointerEventPass.Initial so child tiles never
 * steal the drag gesture. Includes haptic feedback and edge auto-scrolling.
 */
fun Modifier.dragSelectGridOnLongPress(
    gridState: LazyGridState,
    itemKeysByIndex: List<String?>,
    selectedKeys: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    haptics: HapticFeedback
): Modifier = composed {
    val currentKeys by rememberUpdatedState(itemKeysByIndex)
    val currentSelected by rememberUpdatedState(selectedKeys)
    val currentOnChange by rememberUpdatedState(onSelectionChange)
    val scope = rememberCoroutineScope()

    this.pointerInput(gridState) {
        val touchSlop = viewConfiguration.touchSlop
        val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis

        fun indexAt(x: Float, y: Float): Int? {
            return gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                x >= info.offset.x && x <= info.offset.x + info.size.width &&
                    y >= info.offset.y && y <= info.offset.y + info.size.height
            }?.index
        }

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val pointerId = down.id
            val downPos = down.position
            var lastPos = downPos
            var lastPointerX = lastPos.x
            var lastPointerY = lastPos.y
            var longPressTriggered = false
            var movedPastSlopBeforeLongPress = false

            val startTimeMs = System.currentTimeMillis()
            while (true) {
                val elapsed = System.currentTimeMillis() - startTimeMs
                val remaining = (longPressTimeoutMs - elapsed).coerceAtLeast(0L)
                val event = withTimeoutOrNull(remaining) {
                    awaitPointerEvent(pass = PointerEventPass.Initial)
                }
                if (event == null) {
                    longPressTriggered = true
                    break
                }
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                if (!change.pressed) {
                    return@awaitEachGesture
                }
                lastPos = change.position
                if ((lastPos - downPos).getDistance() > touchSlop) {
                    movedPastSlopBeforeLongPress = true
                    break
                }
            }

            if (!longPressTriggered || movedPastSlopBeforeLongPress) {
                return@awaitEachGesture
            }

            val hitIdx = indexAt(lastPos.x, lastPos.y) ?: return@awaitEachGesture
            val hitKey = currentKeys.getOrNull(hitIdx) ?: return@awaitEachGesture

            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            val initialSelected = currentSelected
            val anchorIndex = hitIdx
            val addMode = hitKey !in currentSelected
            lastPointerX = lastPos.x
            lastPointerY = lastPos.y
            var lastAppliedTarget = hitIdx

            fun applyRange(targetIdx: Int) {
                if (targetIdx < 0 || currentKeys.isEmpty()) return
                val lo = minOf(anchorIndex, targetIdx).coerceAtLeast(0)
                val hi = maxOf(anchorIndex, targetIdx).coerceAtMost(currentKeys.lastIndex)
                val next = initialSelected.toMutableSet()
                for (i in lo..hi) {
                    val k = currentKeys.getOrNull(i) ?: continue
                    if (addMode) next.add(k) else next.remove(k)
                }
                currentOnChange(next)
            }

            applyRange(hitIdx)

            val autoScrollJob: Job = scope.launch {
                val threshold = 76.dp.toPx()
                while (true) {
                    val height = gridState.layoutInfo.viewportSize.height.toFloat()
                    val delta = when {
                        lastPointerY < threshold -> -((threshold - lastPointerY) / 3f).coerceIn(4f, 24f)
                        lastPointerY > height - threshold -> ((lastPointerY - (height - threshold)) / 3f).coerceIn(4f, 24f)
                        else -> 0f
                    }
                    if (delta != 0f) {
                        gridState.scrollBy(delta)
                        indexAt(lastPointerX, lastPointerY)?.let { idx ->
                            if (idx != lastAppliedTarget) {
                                lastAppliedTarget = idx
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                applyRange(idx)
                            }
                        }
                    }
                    delay(16L)
                }
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                    lastPointerX = change.position.x
                    lastPointerY = change.position.y
                    change.consume()
                    indexAt(lastPointerX, lastPointerY)?.let { idx ->
                        if (idx != lastAppliedTarget) {
                            lastAppliedTarget = idx
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            applyRange(idx)
                        }
                    }
                }
            } finally {
                autoScrollJob.cancel()
            }
        }
    }
}

@Composable
fun SelectionOverflowTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    singleSelectedItem: ExplorerItem?,
    onClose: () -> Unit,
    onSelectAllToggle: () -> Unit,
    onMoveTo: (() -> Unit)? = null,
    onCopyTo: (() -> Unit)? = null,
    onMoveToVault: (() -> Unit)? = null,
    onCompress: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onAddToEditor: (() -> Unit)? = null,
    addToEditorLabel: String = "Add to Editor",
    onImagesToPdf: (() -> Unit)? = null,
    onConvertImages: (() -> Unit)? = null,
    onMergePdfs: (() -> Unit)? = null,
    onSendToDismantle: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onDeletePermanently: () -> Unit,
    onInfo: (() -> Unit)? = null
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose, modifier = Modifier.testTag("selection_bar_close")) {
            Icon(Icons.Rounded.Close, contentDescription = "Exit selection", tint = MaterialTheme.colorScheme.onBackground)
        }
        Text(
            text = "$selectedCount selected",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        if (onAddToEditor != null) {
            TextButton(
                onClick = onAddToEditor,
                modifier = Modifier.testTag("selection_bar_add_editor")
            ) {
                Text(
                    text = "To Editor",
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (onShare != null) {
            IconButton(
                onClick = onShare,
                modifier = Modifier.testTag("selection_bar_share")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "Share selected", tint = MaterialTheme.colorScheme.onBackground)
            }
        }
        IconButton(
            onClick = onDeletePermanently,
            modifier = Modifier.testTag("selection_bar_delete")
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
        }
        Box {
            IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier.testTag("selection_bar_overflow")
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Selection actions", tint = MaterialTheme.colorScheme.onBackground)
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                offset = DpOffset(x = (-10).dp, y = 4.dp)
            ) {
                DropdownMenuItem(
                    text = { Text(if (allSelected) "Clear selection" else "Select all") },
                    onClick = { menuOpen = false; onSelectAllToggle() }
                )
                if (onAddToEditor != null) {
                    DropdownMenuItem(
                        text = { Text(addToEditorLabel) },
                        onClick = { menuOpen = false; onAddToEditor() }
                    )
                }
                if (onEdit != null) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        onClick = { menuOpen = false; onEdit() }
                    )
                }
                if (onSendToDismantle != null) {
                    DropdownMenuItem(
                        text = { Text("Send to Dismantle") },
                        onClick = { menuOpen = false; onSendToDismantle() }
                    )
                }
                if (onMoveTo != null) {
                    DropdownMenuItem(
                        text = { Text("Move to") },
                        onClick = { menuOpen = false; onMoveTo() }
                    )
                }
                if (onCopyTo != null) {
                    DropdownMenuItem(
                        text = { Text("Copy to") },
                        onClick = { menuOpen = false; onCopyTo() }
                    )
                }
                if (onMoveToVault != null) {
                    DropdownMenuItem(
                        text = { Text("Move to Vault") },
                        onClick = { menuOpen = false; onMoveToVault() }
                    )
                }
                if (onCompress != null) {
                    DropdownMenuItem(
                        text = { Text("Compress") },
                        onClick = { menuOpen = false; onCompress() }
                    )
                }
                if (onImagesToPdf != null) {
                    DropdownMenuItem(
                        text = { Text("Images to PDF") },
                        onClick = { menuOpen = false; onImagesToPdf() }
                    )
                }
                if (onConvertImages != null) {
                    DropdownMenuItem(
                        text = { Text("Convert images") },
                        onClick = { menuOpen = false; onConvertImages() }
                    )
                }
                if (onMergePdfs != null) {
                    DropdownMenuItem(
                        text = { Text("Merge PDFs") },
                        onClick = { menuOpen = false; onMergePdfs() }
                    )
                }
                if (singleSelectedItem != null && onRename != null) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = { menuOpen = false; onRename() }
                    )
                }
                if (singleSelectedItem != null && onInfo != null) {
                    DropdownMenuItem(
                        text = { Text(if (singleSelectedItem.isDirectory) "Folder info" else "File info") },
                        onClick = { menuOpen = false; onInfo() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ApkItemRow(
    item: ExplorerItem,
    selected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSelect: () -> Unit,
    onInstall: () -> Unit,
    onCompress: () -> Unit,
    onTrash: () -> Unit,
    onDeletePermanently: () -> Unit,
    onInfo: () -> Unit
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val bg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExplorerFileThumb(
            item = item,
            cornerRadius = 10.dp,
            showBadgeOverlay = false,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${ExplorerFormatters.formatSize(context, item.sizeBytes)} · ${ExplorerFormatters.formatRelativeDate(item.lastModifiedMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }

        if (isSelectionMode) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Not selected",
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 10.dp)
                    .size(22.dp)
            )
        } else {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "APK options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    offset = DpOffset(x = (-10).dp, y = 4.dp)
                ) {
                    DropdownMenuItem(text = { Text("Select") }, onClick = { menuOpen = false; onSelect() })
                    DropdownMenuItem(text = { Text("Install") }, onClick = { menuOpen = false; onInstall() })
                    DropdownMenuItem(text = { Text("Compress") }, onClick = { menuOpen = false; onCompress() })
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; confirmDelete = true }
                    )
                    DropdownMenuItem(text = { Text("File info") }, onClick = { menuOpen = false; onInfo() })
                }
            }
        }
    }

    if (confirmDelete) {
        DeleteChoiceDialog(
            title = "Delete \"${item.name}\"?",
            onDismiss = { confirmDelete = false },
            onMoveToTrash = { confirmDelete = false; onTrash() },
            onDeletePermanently = { confirmDelete = false; onDeletePermanently() }
        )
    }
}
