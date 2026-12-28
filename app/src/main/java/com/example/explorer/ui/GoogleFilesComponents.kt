package com.example.explorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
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
    return SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(timeMs))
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
    // Kept for backwards compatibility if referenced anywhere else
    if (label.isBlank()) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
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

@Composable
fun EdgeDateSlider(
    ticks: List<DatePeriodTick>,
    activeLabel: String,
    scrollFraction: Float,
    onScrubToIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (ticks.isEmpty()) return
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(scrollFraction.coerceIn(0f, 1f)) }
    var trackHeightPx by remember { mutableFloatStateOf(1f) }
    var previewLabel by remember { mutableStateOf(activeLabel) }

    val displayFraction = if (isDragging) dragFraction else scrollFraction.coerceIn(0f, 1f)
    val visibleTicks = remember(ticks) {
        if (ticks.size <= 7) ticks
        else {
            val step = (ticks.size - 1).toFloat() / 6f
            (0..6).map { i -> ticks[(i * step).toInt().coerceIn(0, ticks.lastIndex)] }
                .distinctBy { it.label }
        }
    }

    fun scrubAt(yPx: Float) {
        val frac = (yPx / trackHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        dragFraction = frac
        val nearest = ticks.minByOrNull { kotlin.math.abs(it.fraction - frac) } ?: ticks.first()
        previewLabel = nearest.label
        onScrubToIndex(nearest.targetIndex)
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(68.dp)
            .padding(vertical = 24.dp)
            .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
            .pointerInput(ticks) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        scrubAt(offset.y)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        scrubAt(change.position.y)
                    }
                )
            }
    ) {
        // Subtle vertical timeline ticks showing ONLY periods with actual files
        visibleTicks.forEach { tick ->
            val yDp = with(LocalDensity.current) { (tick.fraction * trackHeightPx).toDp() }
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = (yDp - 7.dp).coerceAtLeast(0.dp))
                    .padding(end = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tick.shortLabel,
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    fontWeight = if (isDragging && previewLabel == tick.label) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = if (isDragging) 0.9f else 0.55f
                    ),
                    maxLines = 1
                )
                Spacer(Modifier.width(3.dp))
                Box(
                    modifier = Modifier
                        .size(width = 4.dp, height = 1.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                )
            }
        }

        // Sleek Google Files-style edge thumb + floating date pill beside it when dragging
        val thumbYDp = with(LocalDensity.current) {
            (displayFraction * (trackHeightPx - 36.dp.toPx()).coerceAtLeast(0f)).toDp()
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(y = thumbYDp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isDragging && previewLabel.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    tonalElevation = 4.dp,
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Text(
                        text = previewLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
                color = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .width(26.dp)
                    .height(36.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    val iconTint = if (isDragging) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    Icon(
                        Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Scroll dates",
                        tint = iconTint,
                        modifier = Modifier.size(13.dp)
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

/**
 * Long-press any row in a LazyColumn and slide up/down to continuously select or deselect
 * all items in that range, with haptic feedback and automatic edge scrolling.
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
        var initialSelected = emptySet<String>()
        var anchorIndex = -1
        var addMode = true
        var lastPointerY = 0f
        var autoScrollJob: Job? = null

        fun applyRange(targetIdx: Int) {
            if (anchorIndex < 0 || targetIdx < 0) return
            val lo = minOf(anchorIndex, targetIdx).coerceAtLeast(0)
            val hi = maxOf(anchorIndex, targetIdx).coerceAtMost(currentKeys.lastIndex)
            val next = initialSelected.toMutableSet()
            for (i in lo..hi) {
                val k = currentKeys.getOrNull(i) ?: continue
                if (addMode) next.add(k) else next.remove(k)
            }
            currentOnChange(next)
        }

        fun indexAt(y: Float): Int? {
            return listState.layoutInfo.visibleItemsInfo
                .firstOrNull { info -> y >= info.offset && y <= info.offset + info.size }
                ?.index
        }

        detectDragGesturesAfterLongPress(
            onDragStart = { startOffset ->
                val hitIdx = indexAt(startOffset.y) ?: return@detectDragGesturesAfterLongPress
                val hitKey = currentKeys.getOrNull(hitIdx) ?: return@detectDragGesturesAfterLongPress
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                initialSelected = currentSelected
                anchorIndex = hitIdx
                addMode = hitKey !in currentSelected
                lastPointerY = startOffset.y
                applyRange(hitIdx)

                autoScrollJob?.cancel()
                autoScrollJob = scope.launch {
                    val threshold = 72.dp.toPx()
                    while (true) {
                        val height = listState.layoutInfo.viewportSize.height.toFloat()
                        val delta = when {
                            lastPointerY < threshold -> -((threshold - lastPointerY) / 3f).coerceIn(4f, 22f)
                            lastPointerY > height - threshold -> ((lastPointerY - (height - threshold)) / 3f).coerceIn(4f, 22f)
                            else -> 0f
                        }
                        if (delta != 0f) {
                            listState.scrollBy(delta)
                            indexAt(lastPointerY)?.let(::applyRange)
                        }
                        delay(16L)
                    }
                }
            },
            onDragEnd = {
                autoScrollJob?.cancel()
                autoScrollJob = null
                anchorIndex = -1
            },
            onDragCancel = {
                autoScrollJob?.cancel()
                autoScrollJob = null
                anchorIndex = -1
            },
            onDrag = { change, _ ->
                if (anchorIndex < 0) return@detectDragGesturesAfterLongPress
                change.consume()
                lastPointerY = change.position.y
                indexAt(change.position.y)?.let(::applyRange)
            }
        )
    }
}

/**
 * Long-press any tile in a LazyVerticalGrid and slide up/down/across to select or deselect
 * an entire range continuously, with haptic feedback and automatic edge scrolling.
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
        var initialSelected = emptySet<String>()
        var anchorIndex = -1
        var addMode = true
        var lastPointerY = 0f
        var autoScrollJob: Job? = null

        fun applyRange(targetIdx: Int) {
            if (anchorIndex < 0 || targetIdx < 0) return
            val lo = minOf(anchorIndex, targetIdx).coerceAtLeast(0)
            val hi = maxOf(anchorIndex, targetIdx).coerceAtMost(currentKeys.lastIndex)
            val next = initialSelected.toMutableSet()
            for (i in lo..hi) {
                val k = currentKeys.getOrNull(i) ?: continue
                if (addMode) next.add(k) else next.remove(k)
            }
            currentOnChange(next)
        }

        fun indexAt(x: Float, y: Float): Int? {
            return gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                x >= info.offset.x && x <= info.offset.x + info.size.width &&
                    y >= info.offset.y && y <= info.offset.y + info.size.height
            }?.index
        }

        detectDragGesturesAfterLongPress(
            onDragStart = { startOffset ->
                val hitIdx = indexAt(startOffset.x, startOffset.y) ?: return@detectDragGesturesAfterLongPress
                val hitKey = currentKeys.getOrNull(hitIdx) ?: return@detectDragGesturesAfterLongPress
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                initialSelected = currentSelected
                anchorIndex = hitIdx
                addMode = hitKey !in currentSelected
                lastPointerY = startOffset.y
                applyRange(hitIdx)

                autoScrollJob?.cancel()
                autoScrollJob = scope.launch {
                    val threshold = 72.dp.toPx()
                    while (true) {
                        val height = gridState.layoutInfo.viewportSize.height.toFloat()
                        val delta = when {
                            lastPointerY < threshold -> -((threshold - lastPointerY) / 3f).coerceIn(4f, 22f)
                            lastPointerY > height - threshold -> ((lastPointerY - (height - threshold)) / 3f).coerceIn(4f, 22f)
                            else -> 0f
                        }
                        if (delta != 0f) {
                            gridState.scrollBy(delta)
                            indexAt(gridState.layoutInfo.viewportSize.width / 2f, lastPointerY)?.let(::applyRange)
                        }
                        delay(16L)
                    }
                }
            },
            onDragEnd = {
                autoScrollJob?.cancel()
                autoScrollJob = null
                anchorIndex = -1
            },
            onDragCancel = {
                autoScrollJob?.cancel()
                autoScrollJob = null
                anchorIndex = -1
            },
            onDrag = { change, _ ->
                if (anchorIndex < 0) return@detectDragGesturesAfterLongPress
                change.consume()
                lastPointerY = change.position.y
                indexAt(change.position.x, change.position.y)?.let(::applyRange)
            }
        )
    }
}

@Composable
fun SelectionOverflowTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    singleSelectedItem: ExplorerItem?,
    onClose: () -> Unit,
    onSelectAllToggle: () -> Unit,
    onMoveTo: () -> Unit,
    onCopyTo: () -> Unit,
    onCompress: () -> Unit,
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
        Box {
            IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier.testTag("selection_bar_overflow")
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Selection actions", tint = MaterialTheme.colorScheme.onBackground)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(if (allSelected) "Clear selection" else "Select all") },
                    onClick = { menuOpen = false; onSelectAllToggle() }
                )
                DropdownMenuItem(
                    text = { Text("Move to") },
                    onClick = { menuOpen = false; onMoveTo() }
                )
                DropdownMenuItem(
                    text = { Text("Copy to") },
                    onClick = { menuOpen = false; onCopyTo() }
                )
                DropdownMenuItem(
                    text = { Text("Compress") },
                    onClick = { menuOpen = false; onCompress() }
                )
                if (singleSelectedItem != null && onRename != null) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = { menuOpen = false; onRename() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    onClick = { menuOpen = false; onDeletePermanently() }
                )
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
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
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
