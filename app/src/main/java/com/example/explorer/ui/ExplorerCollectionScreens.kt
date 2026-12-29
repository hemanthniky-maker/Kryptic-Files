package com.example.explorer.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.explorer.core.BookmarkEntity
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.MicroTypeBadge
import com.example.explorer.core.TrashEntryEntity
import com.example.explorer.search.ExplorerCategory
import com.example.explorer.search.SearchRepository
import com.example.explorer.storage.StorageRepository
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerSortField
import com.example.model.ExplorerSourceKind
import com.example.model.ExplorerViewMode
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CategoryItemsScreen(
    category: ExplorerCategory,
    searchRepository: SearchRepository,
    showHidden: Boolean,
    gridColumns: Int = 3,
    onSetGridColumns: (Int) -> Unit = {},
    refreshSignal: Int = 0,
    onBack: () -> Unit,
    onOpenSearch: (() -> Unit)? = null,
    onOpenItem: (ExplorerItem) -> Unit,
    onOpenItemInList: ((ExplorerItem, List<ExplorerItem>) -> Unit)? = null,
    onOpenItemActions: (ExplorerItem) -> Unit,
    onShowProperties: ((ExplorerItem) -> Unit)? = null,
    onInstallApk: ((ExplorerItem) -> Unit)? = null,
    onEditItem: ((ExplorerItem) -> Unit)? = null,
    onSendMultipleToEditor: ((List<Uri>) -> Unit)? = null,
    onCopyItems: ((List<ExplorerItem>) -> Unit)? = null,
    onCutItems: ((List<ExplorerItem>) -> Unit)? = null,
    onMoveToVault: ((List<ExplorerItem>) -> Unit)? = null,
    onZipItems: ((List<ExplorerItem>) -> Unit)? = null,
    onShareUris: ((List<Uri>) -> Unit)? = null,
    onMoveToTrash: ((List<ExplorerItem>) -> Unit)? = null,
    onDeleteItems: ((List<ExplorerItem>) -> Unit)? = null,
    onImagesToPdf: ((List<ExplorerItem>) -> Unit)? = null,
    onMergePdfs: ((List<ExplorerItem>) -> Unit)? = null,
    onBatchConvertImages: ((List<ExplorerItem>) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var rawItems by remember(category) { mutableStateOf<List<ExplorerItem>>(emptyList()) }
    var isLoading by remember(category) { mutableStateOf(true) }
    var selectedFolderTab by remember(category) { mutableStateOf("All") }
    var topMenuOpen by remember { mutableStateOf(false) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var sortField by remember(category) { mutableStateOf(ExplorerSortField.DATE) }
    var sortAscending by remember(category) { mutableStateOf(false) }

    var viewMode by remember(category) {
        mutableStateOf(
            if (category == ExplorerCategory.IMAGES || category == ExplorerCategory.VIDEOS) {
                ExplorerViewMode.GRID
            } else {
                ExplorerViewMode.LIST
            }
        )
    }
    var selectedKeys by remember(category) { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedKeys.isNotEmpty()

    LaunchedEffect(category, showHidden, refreshSignal) {
        if (rawItems.isEmpty()) isLoading = true
        val loaded = searchRepository.loadCategoryItems(category, showHidden)
        rawItems = loaded
        val validKeys = loaded.mapTo(HashSet()) { it.key }
        if (selectedKeys.isNotEmpty()) {
            selectedKeys = selectedKeys.intersect(validKeys)
        }
        isLoading = false
    }

    val subfolderTabs = remember(rawItems) {
        rawItems.map { subfolderTabLabel(it) }
            .filter { it.isNotBlank() && it != "Other" }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    val filteredItems = remember(rawItems, selectedFolderTab, sortField, sortAscending) {
        val base = if (selectedFolderTab == "All") rawItems
        else rawItems.filter { subfolderTabLabel(it) == selectedFolderTab }
        sortExplorerItems(base, sortField, sortAscending)
    }

    val groupedByDate = remember(filteredItems, sortField) {
        if (sortField == ExplorerSortField.DATE) {
            filteredItems.groupBy { dateGroupLabel(it.lastModifiedMs) }.entries.toList()
        } else {
            emptyList()
        }
    }

    val selectedItems = remember(filteredItems, selectedKeys) {
        filteredItems.filter { it.key in selectedKeys }
    }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    val flatKeysWithHeaders = remember(groupedByDate, filteredItems, sortField) {
        if (sortField == ExplorerSortField.DATE && groupedByDate.isNotEmpty()) {
            buildList<String?> {
                groupedByDate.forEach { (_, dayItems) ->
                    add(null)
                    dayItems.forEach { add(it.key) }
                }
            }
        } else {
            filteredItems.map { it.key }
        }
    }

    val totalLazySlots = flatKeysWithHeaders.size.coerceAtLeast(1)

    // Real period ticks strictly from periods that actually contain files in the list
    val datePeriodTicks = remember(groupedByDate, sortField) {
        if (sortField != ExplorerSortField.DATE || groupedByDate.isEmpty() || flatKeysWithHeaders.size < 8) {
            return@remember emptyList()
        }
        val shortFmt = SimpleDateFormat("MMM ''yy", Locale.getDefault())
        val seen = linkedMapOf<String, DatePeriodTick>()
        var slotIndex = 0
        groupedByDate.forEach { (_, dayItems) ->
            val firstMs = dayItems.firstOrNull()?.lastModifiedMs ?: 0L
            if (firstMs > 0L) {
                val full = monthYearLabel(firstMs)
                if (full.isNotBlank() && full !in seen) {
                    val short = shortFmt.format(Date(firstMs))
                    val frac = slotIndex.toFloat() / (totalLazySlots - 1).coerceAtLeast(1).toFloat()
                    seen[full] = DatePeriodTick(
                        label = full,
                        shortLabel = short,
                        targetIndex = slotIndex,
                        fraction = frac.coerceIn(0f, 1f)
                    )
                }
            }
            slotIndex += 1 + dayItems.size
        }
        seen.values.toList()
    }

    val scrollFraction by remember(totalLazySlots, viewMode) {
        derivedStateOf {
            if (viewMode == ExplorerViewMode.LIST) {
                val info = listState.layoutInfo
                if (!listState.canScrollForward && info.visibleItemsInfo.isNotEmpty()) 1f
                else (listState.firstVisibleItemIndex.toFloat() / (totalLazySlots - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            } else {
                val info = gridState.layoutInfo
                if (!gridState.canScrollForward && info.visibleItemsInfo.isNotEmpty()) 1f
                else (gridState.firstVisibleItemIndex.toFloat() / (totalLazySlots - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    val itemTimeByKey = remember(filteredItems) {
        filteredItems.associate { it.key to it.lastModifiedMs }
    }

    fun dateLabelForSlot(slotIdx: Int): String {
        val key = (slotIdx until flatKeysWithHeaders.size).firstNotNullOfOrNull { flatKeysWithHeaders.getOrNull(it) }
            ?: (slotIdx.coerceAtMost(flatKeysWithHeaders.lastIndex) downTo 0).firstNotNullOfOrNull { flatKeysWithHeaders.getOrNull(it) }
        val ts = key?.let { itemTimeByKey[it] } ?: filteredItems.firstOrNull()?.lastModifiedMs ?: 0L
        return monthYearLabel(ts).ifBlank { dateGroupLabel(ts) }
    }

    val currentDateLabel by remember(flatKeysWithHeaders, itemTimeByKey, viewMode, datePeriodTicks) {
        derivedStateOf {
            if (datePeriodTicks.isEmpty()) return@derivedStateOf ""
            val idx = if (viewMode == ExplorerViewMode.LIST) {
                listState.firstVisibleItemIndex
            } else {
                gridState.firstVisibleItemIndex
            }
            dateLabelForSlot(idx)
        }
    }

    val isActivelyScrolling by remember(viewMode) {
        derivedStateOf {
            if (viewMode == ExplorerViewMode.LIST) listState.isScrollInProgress
            else gridState.isScrollInProgress
        }
    }

    BackHandler {
        when {
            isSelectionMode -> selectedKeys = emptySet()
            selectedFolderTab != "All" -> selectedFolderTab = "All"
            else -> onBack()
        }
    }

    fun handleTap(item: ExplorerItem) {
        if (isSelectionMode) {
            selectedKeys = if (item.key in selectedKeys) selectedKeys - item.key else selectedKeys + item.key
        } else if (onOpenItemInList != null) {
            onOpenItemInList(item, filteredItems)
        } else {
            onOpenItem(item)
        }
    }

    fun toggleDateGroup(dayItems: List<ExplorerItem>) {
        val dayKeys = dayItems.mapTo(HashSet()) { it.key }
        selectedKeys = if (dayKeys.isNotEmpty() && selectedKeys.containsAll(dayKeys)) {
            selectedKeys - dayKeys
        } else {
            selectedKeys + dayKeys
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (isSelectionMode) {
            val allSelected = filteredItems.isNotEmpty() && selectedItems.size >= filteredItems.size
            val single = selectedItems.singleOrNull()
            val singleEditable = single?.takeIf { it.isImage || it.isVideo }
            val selectedImages = selectedItems.filter { it.isImage }
            val mediaTargets = selectedItems.filter { it.isVideo || it.isImage }
            val selectedPdfs = selectedItems.filter {
                !it.isDirectory && (it.name.endsWith(".pdf", ignoreCase = true) || it.mimeType == "application/pdf")
            }
            SelectionOverflowTopBar(
                selectedCount = selectedItems.size,
                allSelected = allSelected,
                singleSelectedItem = single,
                onClose = { selectedKeys = emptySet() },
                onSelectAllToggle = {
                    selectedKeys = if (allSelected) emptySet() else filteredItems.mapTo(HashSet()) { it.key }
                },
                onAddToEditor = if (mediaTargets.isNotEmpty() && onSendMultipleToEditor != null) {
                    {
                        val uris = mediaTargets.map { it.uri }
                        selectedKeys = emptySet()
                        onSendMultipleToEditor(uris)
                    }
                } else null,
                addToEditorLabel = if (mediaTargets.size > 1) "Add ${mediaTargets.size} clips to Editor" else "Add to Editor",
                onEdit = singleEditable?.let { item ->
                    onEditItem?.let { cb -> { selectedKeys = emptySet(); cb(item) } }
                },
                onShare = onShareUris?.let { cb ->
                    {
                        val uris = selectedItems.map { it.uri }
                        selectedKeys = emptySet()
                        cb(uris)
                    }
                },
                onMoveTo = onCutItems?.let { cb ->
                    {
                        val list = selectedItems
                        selectedKeys = emptySet()
                        cb(list)
                    }
                },
                onCopyTo = onCopyItems?.let { cb ->
                    {
                        val list = selectedItems
                        selectedKeys = emptySet()
                        cb(list)
                    }
                },
                onMoveToVault = onMoveToVault?.let { cb ->
                    {
                        val list = selectedItems
                        selectedKeys = emptySet()
                        cb(list)
                    }
                },
                onCompress = onZipItems?.let { cb ->
                    {
                        val list = selectedItems
                        selectedKeys = emptySet()
                        cb(list)
                    }
                },
                onImagesToPdf = if (selectedImages.isNotEmpty() && selectedImages.size == selectedItems.size && onImagesToPdf != null) {
                    { selectedKeys = emptySet(); onImagesToPdf(selectedImages) }
                } else null,
                onConvertImages = if (selectedImages.size >= 2 && selectedImages.size == selectedItems.size && onBatchConvertImages != null) {
                    { selectedKeys = emptySet(); onBatchConvertImages(selectedImages) }
                } else null,
                onMergePdfs = if (selectedPdfs.size >= 2 && selectedPdfs.size == selectedItems.size && onMergePdfs != null) {
                    { selectedKeys = emptySet(); onMergePdfs(selectedPdfs) }
                } else null,
                onDeletePermanently = { confirmBulkDelete = true },
                onInfo = single?.let { s ->
                    onShowProperties?.let { cb ->
                        { selectedKeys = emptySet(); cb(s) }
                    }
                }
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = if (category == ExplorerCategory.APKS) "Apps" else category.label,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (onOpenSearch != null) {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search")
                    }
                }
                if (category != ExplorerCategory.APKS) {
                    GridColumnsMenuButton(
                        viewMode = viewMode,
                        gridColumns = gridColumns,
                        onSetViewMode = { viewMode = it },
                        onSetGridColumns = onSetGridColumns
                    )
                }
                Box {
                    IconButton(onClick = { topMenuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(
                        expanded = topMenuOpen,
                        onDismissRequest = { topMenuOpen = false },
                        offset = DpOffset(x = (-10).dp, y = 4.dp)
                    ) {
                        if (filteredItems.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Select all") },
                                onClick = {
                                    topMenuOpen = false
                                    selectedKeys = filteredItems.mapTo(HashSet()) { it.key }
                                }
                            )
                            HorizontalDivider()
                        }
                        Text(
                            text = "Sort by",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                        ExplorerSortField.entries.forEach { sf ->
                            val active = sortField == sf
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (active) "${sf.label} ${if (sortAscending) "↑" else "↓"}" else sf.label,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    topMenuOpen = false
                                    if (sortField == sf) sortAscending = !sortAscending
                                    else {
                                        sortField = sf
                                        sortAscending = sf == ExplorerSortField.NAME
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (subfolderTabs.isNotEmpty() && category != ExplorerCategory.APKS) {
            SubfolderFilterTabs(
                folders = subfolderTabs,
                selected = selectedFolderTab,
                onSelect = {
                    selectedFolderTab = it
                    selectedKeys = emptySet()
                }
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            if (isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (filteredItems.isEmpty()) {
                EmptyState("No files in ${category.label}.")
            } else if (category == ExplorerCategory.APKS) {
                val apkKeys = remember(filteredItems) { filteredItems.map { it.key } }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelectOnLongPress(
                            listState = listState,
                            itemKeysByIndex = apkKeys,
                            selectedKeys = selectedKeys,
                            onSelectionChange = { selectedKeys = it },
                            haptics = haptics
                        ),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filteredItems, key = { it.key }) { item ->
                        ApkItemRow(
                            item = item,
                            selected = item.key in selectedKeys,
                            isSelectionMode = isSelectionMode,
                            onClick = { handleTap(item) },
                            onLongClick = {},
                            onSelect = { selectedKeys = selectedKeys + item.key },
                            onInstall = { (onInstallApk ?: onOpenItem)(item) },
                            onCompress = { onZipItems?.invoke(listOf(item)) },
                            onTrash = { onMoveToTrash?.invoke(listOf(item)) },
                            onDeletePermanently = { onDeleteItems?.invoke(listOf(item)) },
                            onInfo = { onShowProperties?.invoke(item) }
                        )
                    }
                }
            } else if (viewMode == ExplorerViewMode.LIST) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelectOnLongPress(
                            listState = listState,
                            itemKeysByIndex = flatKeysWithHeaders,
                            selectedKeys = selectedKeys,
                            onSelectionChange = { selectedKeys = it },
                            haptics = haptics
                        ),
                    contentPadding = PaddingValues(
                        start = 6.dp,
                        end = 10.dp,
                        top = 4.dp,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (sortField == ExplorerSortField.DATE && groupedByDate.isNotEmpty()) {
                        groupedByDate.forEach { (dateLabel, dayItems) ->
                            val allDaySelected = dayItems.isNotEmpty() && dayItems.all { it.key in selectedKeys }
                            item(key = "hdr_$dateLabel") {
                                DateGroupHeader(
                                    label = dateLabel,
                                    allSelected = allDaySelected,
                                    onToggleDay = { toggleDateGroup(dayItems) }
                                )
                            }
                            items(dayItems, key = { it.key }) { item ->
                                CollectionListRow(
                                    item = item,
                                    selected = item.key in selectedKeys,
                                    isSelectionMode = isSelectionMode,
                                    onClick = { handleTap(item) },
                                    onLongClick = {},
                                    onMoreClick = { onOpenItemActions(item) }
                                )
                            }
                        }
                    } else {
                        items(filteredItems, key = { it.key }) { item ->
                            CollectionListRow(
                                item = item,
                                selected = item.key in selectedKeys,
                                isSelectionMode = isSelectionMode,
                                onClick = { handleTap(item) },
                                onLongClick = {},
                                onMoreClick = { onOpenItemActions(item) }
                            )
                        }
                    }
                }
            } else {
                val cols = gridColumns.coerceIn(2, 4)
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(cols),
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelectGridOnLongPress(
                            gridState = gridState,
                            itemKeysByIndex = flatKeysWithHeaders,
                            selectedKeys = selectedKeys,
                            onSelectionChange = { selectedKeys = it },
                            haptics = haptics
                        ),
                    contentPadding = PaddingValues(
                        start = 10.dp,
                        end = 10.dp,
                        top = 4.dp,
                        bottom = 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (sortField == ExplorerSortField.DATE && groupedByDate.isNotEmpty()) {
                        groupedByDate.forEach { (dateLabel, dayItems) ->
                            val allDaySelected = dayItems.isNotEmpty() && dayItems.all { it.key in selectedKeys }
                            item(key = "ghdr_$dateLabel", span = { GridItemSpan(cols) }) {
                                DateGroupHeader(
                                    label = dateLabel,
                                    allSelected = allDaySelected,
                                    onToggleDay = { toggleDateGroup(dayItems) }
                                )
                            }
                            items(dayItems, key = { it.key }) { item ->
                                if (item.isImage || item.isVideo) {
                                    MediaThumbTile(
                                        item = item,
                                        selected = item.key in selectedKeys,
                                        isSelectionMode = isSelectionMode,
                                        onClick = { handleTap(item) },
                                        onLongClick = {}
                                    )
                                } else {
                                    CollectionGridTile(
                                        item = item,
                                        selected = item.key in selectedKeys,
                                        isSelectionMode = isSelectionMode,
                                        onClick = { handleTap(item) },
                                        onLongClick = {},
                                        onMoreClick = { onOpenItemActions(item) }
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredItems, key = { it.key }) { item ->
                            if (item.isImage || item.isVideo) {
                                MediaThumbTile(
                                    item = item,
                                    selected = item.key in selectedKeys,
                                    isSelectionMode = isSelectionMode,
                                    onClick = { handleTap(item) },
                                    onLongClick = {}
                                )
                            } else {
                                CollectionGridTile(
                                    item = item,
                                    selected = item.key in selectedKeys,
                                    isSelectionMode = isSelectionMode,
                                    onClick = { handleTap(item) },
                                    onLongClick = {},
                                    onMoreClick = { onOpenItemActions(item) }
                                )
                            }
                        }
                    }
                }
            }

            if (datePeriodTicks.isNotEmpty() && category != ExplorerCategory.APKS && !isSelectionMode) {
                EdgeDateSlider(
                    ticks = datePeriodTicks,
                    activeLabel = currentDateLabel,
                    scrollFraction = scrollFraction,
                    totalItems = flatKeysWithHeaders.size,
                    isListScrolling = isActivelyScrolling,
                    labelForIndex = ::dateLabelForSlot,
                    onScrubToIndex = { targetIdx ->
                        scope.launch {
                            if (viewMode == ExplorerViewMode.LIST) {
                                listState.scrollToItem(targetIdx.coerceIn(0, (totalLazySlots - 1).coerceAtLeast(0)))
                            } else {
                                gridState.scrollToItem(targetIdx.coerceIn(0, (totalLazySlots - 1).coerceAtLeast(0)))
                            }
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }

        }
    }

    if (confirmBulkDelete) {
        DeleteChoiceDialog(
            title = if (selectedItems.size == 1) "Delete \"${selectedItems.first().name}\"?" else "Delete ${selectedItems.size} items?",
            onDismiss = { confirmBulkDelete = false },
            onMoveToTrash = onMoveToTrash?.let { cb ->
                {
                    val targets = selectedItems
                    confirmBulkDelete = false
                    selectedKeys = emptySet()
                    cb(targets)
                }
            },
            onDeletePermanently = onDeleteItems?.let { cb ->
                {
                    val targets = selectedItems
                    confirmBulkDelete = false
                    selectedKeys = emptySet()
                    cb(targets)
                }
            }
        )
    }
}

@Composable
fun BookmarksListScreen(
    title: String,
    kind: String, // FAVORITE or BOOKMARK
    storageRepository: StorageRepository,
    onBack: () -> Unit,
    onOpenItem: (ExplorerItem) -> Unit
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    val all by storageRepository.bookmarksFlow.collectAsStateWithLifecycle(emptyList())
    val filtered = remember(all, kind) { all.filter { it.kind == kind } }

    CollectionScaffold(title = "$title (${filtered.size})", onBack = onBack) {
        if (filtered.isEmpty()) {
            EmptyState("No $title yet.")
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.uri }) { bm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable { onOpenItem(bm.toExplorerItem()) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (bm.isDirectory) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(bm.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (!bm.isDirectory) MicroTypeBadge(bm.extensionBadge)
                        IconButton(onClick = { scope.launch { storageRepository.removeBookmark(bm.uri, bm.kind) } }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RecentsScreen(
    storageRepository: StorageRepository,
    searchRepository: SearchRepository? = null,
    showHidden: Boolean = false,
    refreshSignal: Int = 0,
    gridColumns: Int = 3,
    onSetGridColumns: (Int) -> Unit = {},
    onBack: () -> Unit,
    onOpenItem: (ExplorerItem) -> Unit,
    onOpenItemInList: ((ExplorerItem, List<ExplorerItem>) -> Unit)? = null,
    onOpenItemActions: ((ExplorerItem) -> Unit)? = null,
    onShowProperties: ((ExplorerItem) -> Unit)? = null,
    onEditItem: ((ExplorerItem) -> Unit)? = null,
    onSendMultipleToEditor: ((List<Uri>) -> Unit)? = null,
    onCopyItems: ((List<ExplorerItem>) -> Unit)? = null,
    onCutItems: ((List<ExplorerItem>) -> Unit)? = null,
    onMoveToVault: ((List<ExplorerItem>) -> Unit)? = null,
    onZipItems: ((List<ExplorerItem>) -> Unit)? = null,
    onShareUris: ((List<Uri>) -> Unit)? = null,
    onMoveToTrash: ((List<ExplorerItem>) -> Unit)? = null,
    onDeleteItems: ((List<ExplorerItem>) -> Unit)? = null,
    onImagesToPdf: ((List<ExplorerItem>) -> Unit)? = null,
    onMergePdfs: ((List<ExplorerItem>) -> Unit)? = null,
    onBatchConvertImages: ((List<ExplorerItem>) -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val recents by storageRepository.recentsFlow.collectAsStateWithLifecycle(emptyList())
    var recentModified by remember { mutableStateOf<List<ExplorerItem>>(emptyList()) }
    LaunchedEffect(searchRepository, showHidden, refreshSignal) {
        if (searchRepository != null) {
            recentModified = searchRepository.loadCategoryItems(
                ExplorerCategory.RECENT_MOD,
                showHidden = showHidden
            ).filter { !it.isDirectory }
        }
    }
    val openedItems = remember(recents) {
        recents.map { rec ->
            val type = ExplorerFileType.resolve(false, rec.displayName, rec.mimeType)
            val parsedUri = Uri.parse(rec.uri)
            ExplorerItem(
                uri = parsedUri,
                documentId = rec.documentId,
                name = rec.displayName,
                isDirectory = false,
                mimeType = rec.mimeType,
                sizeBytes = rec.sizeBytes,
                lastModifiedMs = rec.openedAtMs,
                fileType = type,
                extensionBadge = ExplorerFormatters.badgeOf(false, rec.displayName, type.defaultBadge),
                sourceKind = when {
                    parsedUri.scheme == "file" -> ExplorerSourceKind.DIRECT
                    rec.parentTreeUri != null -> ExplorerSourceKind.SAF
                    else -> ExplorerSourceKind.MEDIASTORE
                },
                parentTreeUri = rec.parentTreeUri?.let { Uri.parse(it) }
            )
        }
    }
    // Unify recently modified (same source as Home Recents carousel, without the 15-item cap)
    // and recently opened files so "See all" ALWAYS shows everything on Home plus more.
    val items = remember(openedItems, recentModified) {
        val byUri = LinkedHashMap<String, ExplorerItem>()
        (openedItems + recentModified)
            .sortedByDescending { it.lastModifiedMs }
            .forEach { item ->
                byUri.putIfAbsent(item.uri.toString(), item)
            }
        byUri.values.toList()
    }

    var viewMode by remember { mutableStateOf(ExplorerViewMode.LIST) }
    var sortField by remember { mutableStateOf(ExplorerSortField.DATE) }
    var sortAscending by remember { mutableStateOf(false) }
    var topMenuOpen by remember { mutableStateOf(false) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedKeys.isNotEmpty()
    val sortedItems = remember(items, sortField, sortAscending) {
        sortExplorerItems(items, sortField, sortAscending)
    }
    val selectedItems = remember(sortedItems, selectedKeys) { sortedItems.filter { it.key in selectedKeys } }

    LaunchedEffect(sortedItems) {
        if (selectedKeys.isNotEmpty()) {
            val valid = sortedItems.mapTo(HashSet()) { it.key }
            val next = selectedKeys.intersect(valid)
            if (next != selectedKeys) selectedKeys = next
        }
    }

    BackHandler {
        if (isSelectionMode) selectedKeys = emptySet() else onBack()
    }

    fun handleTap(item: ExplorerItem) {
        if (isSelectionMode) {
            selectedKeys = if (item.key in selectedKeys) selectedKeys - item.key else selectedKeys + item.key
        } else if (onOpenItemInList != null) {
            onOpenItemInList(item, sortedItems)
        } else {
            onOpenItem(item)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (isSelectionMode) {
            val allSelected = sortedItems.isNotEmpty() && selectedItems.size >= sortedItems.size
            val single = selectedItems.singleOrNull()
            val singleEditable = single?.takeIf { it.isImage || it.isVideo }
            val selectedImages = selectedItems.filter { it.isImage }
            val mediaTargets = selectedItems.filter { it.isVideo || it.isImage }
            val selectedPdfs = selectedItems.filter {
                !it.isDirectory && (it.name.endsWith(".pdf", ignoreCase = true) || it.mimeType == "application/pdf")
            }
            SelectionOverflowTopBar(
                selectedCount = selectedItems.size,
                allSelected = allSelected,
                singleSelectedItem = single,
                onClose = { selectedKeys = emptySet() },
                onSelectAllToggle = {
                    selectedKeys = if (allSelected) emptySet() else sortedItems.mapTo(HashSet()) { it.key }
                },
                onAddToEditor = if (mediaTargets.isNotEmpty() && onSendMultipleToEditor != null) {
                    {
                        val uris = mediaTargets.map { it.uri }
                        selectedKeys = emptySet()
                        onSendMultipleToEditor(uris)
                    }
                } else null,
                addToEditorLabel = if (mediaTargets.size > 1) "Add ${mediaTargets.size} clips to Editor" else "Add to Editor",
                onEdit = singleEditable?.let { item ->
                    onEditItem?.let { cb -> { selectedKeys = emptySet(); cb(item) } }
                },
                onShare = onShareUris?.let { cb ->
                    {
                        val uris = selectedItems.map { it.uri }
                        selectedKeys = emptySet()
                        cb(uris)
                    }
                },
                onMoveTo = onCutItems?.let { cb ->
                    {
                        val list = selectedItems
                        selectedKeys = emptySet()
                        cb(list)
                    }
                },
                onCopyTo = onCopyItems?.let { cb ->
                    {
                        val list = selectedItems
                        selectedKeys = emptySet()
                        cb(list)
                    }
                },
                onMoveToVault = onMoveToVault?.let { cb ->
                    {
                        val list = selectedItems
                        selectedKeys = emptySet()
                        cb(list)
                    }
                },
                onCompress = onZipItems?.let { cb ->
                    {
                        val list = selectedItems
                        selectedKeys = emptySet()
                        cb(list)
                    }
                },
                onImagesToPdf = if (selectedImages.isNotEmpty() && selectedImages.size == selectedItems.size && onImagesToPdf != null) {
                    { selectedKeys = emptySet(); onImagesToPdf(selectedImages) }
                } else null,
                onConvertImages = if (selectedImages.size >= 2 && selectedImages.size == selectedItems.size && onBatchConvertImages != null) {
                    { selectedKeys = emptySet(); onBatchConvertImages(selectedImages) }
                } else null,
                onMergePdfs = if (selectedPdfs.size >= 2 && selectedPdfs.size == selectedItems.size && onMergePdfs != null) {
                    { selectedKeys = emptySet(); onMergePdfs(selectedPdfs) }
                } else null,
                onDeletePermanently = { confirmBulkDelete = true },
                onInfo = single?.let { s ->
                    onShowProperties?.let { cb ->
                        { selectedKeys = emptySet(); cb(s) }
                    }
                }
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Recent (${sortedItems.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                GridColumnsMenuButton(
                    viewMode = viewMode,
                    gridColumns = gridColumns,
                    onSetViewMode = { viewMode = it },
                    onSetGridColumns = onSetGridColumns
                )
                Box {
                    IconButton(onClick = { topMenuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(
                        expanded = topMenuOpen,
                        onDismissRequest = { topMenuOpen = false },
                        offset = DpOffset(x = (-10).dp, y = 4.dp)
                    ) {
                        if (sortedItems.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Select all") },
                                onClick = {
                                    topMenuOpen = false
                                    selectedKeys = sortedItems.mapTo(HashSet()) { it.key }
                                }
                            )
                            HorizontalDivider()
                        }
                        Text(
                            text = "Sort by",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                        ExplorerSortField.entries.forEach { sf ->
                            val active = sortField == sf
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (active) "${sf.label} ${if (sortAscending) "↑" else "↓"}" else sf.label,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    topMenuOpen = false
                                    if (sortField == sf) sortAscending = !sortAscending
                                    else {
                                        sortField = sf
                                        sortAscending = sf == ExplorerSortField.NAME
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (sortedItems.isEmpty()) {
                EmptyState("No recent files yet.")
            } else if (viewMode == ExplorerViewMode.LIST) {
                val recentKeys = remember(sortedItems) { sortedItems.map { it.key } }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelectOnLongPress(
                            listState = listState,
                            itemKeysByIndex = recentKeys,
                            selectedKeys = selectedKeys,
                            onSelectionChange = { selectedKeys = it },
                            haptics = haptics
                        ),
                    contentPadding = PaddingValues(
                        start = 6.dp,
                        end = 10.dp,
                        top = 6.dp,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(sortedItems, key = { it.key }) { item ->
                        CollectionListRow(
                            item = item,
                            selected = item.key in selectedKeys,
                            isSelectionMode = isSelectionMode,
                            onClick = { handleTap(item) },
                            onLongClick = {},
                            onMoreClick = { onOpenItemActions?.invoke(item) }
                        )
                    }
                }
            } else {
                val recentKeys = remember(sortedItems) { sortedItems.map { it.key } }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(gridColumns.coerceIn(2, 4)),
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelectGridOnLongPress(
                            gridState = gridState,
                            itemKeysByIndex = recentKeys,
                            selectedKeys = selectedKeys,
                            onSelectionChange = { selectedKeys = it },
                            haptics = haptics
                        ),
                    contentPadding = PaddingValues(
                        start = 10.dp,
                        end = 10.dp,
                        top = 6.dp,
                        bottom = 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(sortedItems, key = { it.key }) { item ->
                        CollectionGridTile(
                            item = item,
                            selected = item.key in selectedKeys,
                            isSelectionMode = isSelectionMode,
                            onClick = { handleTap(item) },
                            onLongClick = {},
                            onMoreClick = { onOpenItemActions?.invoke(item) }
                        )
                    }
                }
            }
        }
    }

    if (confirmBulkDelete) {
        DeleteChoiceDialog(
            title = if (selectedItems.size == 1) "Delete \"${selectedItems.first().name}\"?" else "Delete ${selectedItems.size} items?",
            onDismiss = { confirmBulkDelete = false },
            onMoveToTrash = onMoveToTrash?.let { cb ->
                {
                    val targets = selectedItems
                    confirmBulkDelete = false
                    selectedKeys = emptySet()
                    cb(targets)
                }
            },
            onDeletePermanently = onDeleteItems?.let { cb ->
                {
                    val targets = selectedItems
                    confirmBulkDelete = false
                    selectedKeys = emptySet()
                    cb(targets)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrashScreen(
    storageRepository: StorageRepository,
    onBack: () -> Unit,
    onTrashChanged: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val entries by storageRepository.trashFlow.collectAsStateWithLifecycle(emptyList())
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var pendingDeleteEntry by remember { mutableStateOf<TrashEntryEntity?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var topMenuOpen by remember { mutableStateOf(false) }
    var sortField by remember { mutableStateOf(ExplorerSortField.DATE) }
    var sortAscending by remember { mutableStateOf(false) }
    val isSelectionMode = selectedIds.isNotEmpty()
    val listState = rememberLazyListState()

    val sortedEntries = remember(entries, sortField, sortAscending) {
        val comparator = when (sortField) {
            ExplorerSortField.NAME -> compareBy<TrashEntryEntity> { it.originalName.lowercase(Locale.getDefault()) }
            ExplorerSortField.DATE -> compareBy<TrashEntryEntity> { it.deletedAtMs }
            ExplorerSortField.SIZE -> compareBy<TrashEntryEntity> { it.sizeBytes }
            ExplorerSortField.TYPE -> compareBy<TrashEntryEntity> { it.mimeType.lowercase(Locale.getDefault()) }
                .thenBy { it.originalName.lowercase(Locale.getDefault()) }
        }
        if (sortAscending) entries.sortedWith(comparator) else entries.sortedWith(comparator.reversed())
    }

    LaunchedEffect(Unit) {
        if (storageRepository.purgeExpiredTrash() > 0) {
            onTrashChanged?.invoke()
        }
    }

    LaunchedEffect(entries) {
        if (selectedIds.isNotEmpty()) {
            val valid = entries.mapTo(HashSet()) { it.id }
            val next = selectedIds.intersect(valid)
            if (next != selectedIds) selectedIds = next
        }
    }

    BackHandler {
        if (isSelectionMode) selectedIds = emptySet() else onBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (isSelectionMode) {
            val targets = sortedEntries.filter { it.id in selectedIds }
            val allSelected = sortedEntries.isNotEmpty() && selectedIds.size >= sortedEntries.size
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { selectedIds = emptySet() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Cancel selection")
                }
                Text(
                    text = "${selectedIds.size} selected",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        selectedIds = emptySet()
                        scope.launch {
                            var restored = 0
                            targets.forEach { entry ->
                                if (storageRepository.restoreTrashEntry(entry).isSuccess) restored++
                            }
                            if (restored > 0) onTrashChanged?.invoke()
                            onShowMessage("Restored $restored item(s)")
                        }
                    }
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = "Restore selected", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { confirmBulkDelete = true }) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete selected permanently", tint = MaterialTheme.colorScheme.error)
                }
                Box {
                    IconButton(onClick = { topMenuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(
                        expanded = topMenuOpen,
                        onDismissRequest = { topMenuOpen = false },
                        offset = DpOffset(x = (-10).dp, y = 4.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (allSelected) "Clear selection" else "Select all") },
                            onClick = {
                                topMenuOpen = false
                                selectedIds = if (allSelected) emptySet() else sortedEntries.mapTo(HashSet()) { it.id }
                            }
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Trash (${entries.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                if (entries.isNotEmpty()) {
                    TextButton(onClick = { confirmEmpty = true }) {
                        Text("Empty", color = MaterialTheme.colorScheme.error)
                    }
                    Box {
                        IconButton(onClick = { topMenuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = topMenuOpen,
                            onDismissRequest = { topMenuOpen = false },
                            offset = DpOffset(x = (-10).dp, y = 4.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Select all") },
                                onClick = {
                                    topMenuOpen = false
                                    selectedIds = sortedEntries.mapTo(HashSet()) { it.id }
                                }
                            )
                            HorizontalDivider()
                            Text(
                                text = "Sort by",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                            ExplorerSortField.entries.forEach { sf ->
                                val active = sortField == sf
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (active) "${sf.label} ${if (sortAscending) "↑" else "↓"}" else sf.label,
                                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        topMenuOpen = false
                                        if (sortField == sf) sortAscending = !sortAscending
                                        else {
                                            sortField = sf
                                            sortAscending = sf == ExplorerSortField.NAME
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        var showRetentionNotice by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { showRetentionNotice = true }
        AnimatedVisibility(
            visible = showRetentionNotice,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Items in Trash are permanently deleted automatically after 30 days. Each item shows its remaining days below.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        if (sortedEntries.isEmpty()) {
            EmptyState("Trash is empty.")
        } else {
            val entryKeys = remember(sortedEntries) { sortedEntries.map { it.id } }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .dragSelectOnLongPress(
                        listState = listState,
                        itemKeysByIndex = entryKeys,
                        selectedKeys = selectedIds,
                        onSelectionChange = { selectedIds = it },
                        haptics = haptics
                    ),
                contentPadding = PaddingValues(
                    start = 6.dp,
                    end = 8.dp,
                    top = 4.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(sortedEntries, key = { it.id }) { entry ->
                    val selected = entry.id in selectedIds
                    TrashRow(
                        entry = entry,
                        context = context,
                        selected = selected,
                        isSelectionMode = isSelectionMode,
                        onClick = {
                            if (isSelectionMode) {
                                selectedIds = if (selected) selectedIds - entry.id else selectedIds + entry.id
                            }
                        },
                        onLongClick = {},
                        onRestore = {
                            scope.launch {
                                storageRepository.restoreTrashEntry(entry)
                                    .onSuccess {
                                        onTrashChanged?.invoke()
                                        onShowMessage("Restored ${entry.originalName}")
                                    }
                                    .onFailure { onShowMessage(it.message ?: "Restore failed") }
                            }
                        },
                        onDeleteForever = { pendingDeleteEntry = entry }
                    )
                }
            }
        }
    }

    pendingDeleteEntry?.let { entry ->
        KrypticConfirmDeleteDialog(
            title = "Delete \"${entry.originalName}\" permanently?",
            confirmLabel = "Delete",
            onDismiss = { pendingDeleteEntry = null },
            onConfirm = {
                pendingDeleteEntry = null
                scope.launch {
                    storageRepository.permanentlyDeleteTrashEntry(entry)
                    onTrashChanged?.invoke()
                    onShowMessage("Deleted permanently")
                }
            }
        )
    }

    if (confirmBulkDelete) {
        val targets = sortedEntries.filter { it.id in selectedIds }
        KrypticConfirmDeleteDialog(
            title = if (targets.size == 1) "Delete \"${targets.first().originalName}\" permanently?" else "Delete ${targets.size} items permanently?",
            confirmLabel = "Delete",
            onDismiss = { confirmBulkDelete = false },
            onConfirm = {
                confirmBulkDelete = false
                selectedIds = emptySet()
                scope.launch {
                    var removed = 0
                    targets.forEach {
                        storageRepository.permanentlyDeleteTrashEntry(it)
                        removed++
                    }
                    if (removed > 0) onTrashChanged?.invoke()
                    onShowMessage("Deleted $removed item(s)")
                }
            }
        )
    }

    if (confirmEmpty) {
        KrypticConfirmDeleteDialog(
            title = "Delete all ${entries.size} items permanently?",
            confirmLabel = "Delete permanently",
            onDismiss = { confirmEmpty = false },
            onConfirm = {
                confirmEmpty = false
                selectedIds = emptySet()
                scope.launch {
                    val count = storageRepository.emptyTrash()
                    if (count > 0) onTrashChanged?.invoke()
                    onShowMessage("Removed $count item(s)")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrashRow(
    entry: TrashEntryEntity,
    context: android.content.Context,
    selected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    val thumbItem = remember(entry.id, entry.blobPath) {
        val type = ExplorerFileType.resolve(false, entry.originalName, entry.mimeType)
        val blobFile = File(entry.blobPath)
        ExplorerItem(
            uri = if (blobFile.exists()) Uri.fromFile(blobFile) else Uri.parse(entry.originalUri),
            documentId = entry.id,
            name = entry.originalName,
            isDirectory = false,
            mimeType = entry.mimeType,
            sizeBytes = entry.sizeBytes,
            lastModifiedMs = entry.deletedAtMs,
            fileType = type,
            extensionBadge = ExplorerFormatters.badgeOf(false, entry.originalName, type.defaultBadge),
            sourceKind = ExplorerSourceKind.DIRECT
        )
    }
    val currentDay = System.currentTimeMillis() / (24L * 60L * 60L * 1000L)
    val daysLeft = remember(entry.deletedAtMs, currentDay) {
        val elapsedMs = (System.currentTimeMillis() - entry.deletedAtMs).coerceAtLeast(0L)
        val elapsedDays = (elapsedMs / (24L * 60L * 60L * 1000L)).toInt()
        (StorageRepository.TRASH_RETENTION_DAYS - elapsedDays).coerceAtLeast(0)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                else Color.Transparent
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Not selected",
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
        }
        ExplorerFileThumb(
            item = thumbItem,
            cornerRadius = 10.dp,
            showBadgeOverlay = false,
            modifier = Modifier.size(52.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.originalName,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val expiryLabel = if (daysLeft <= 0) "Expires today" else "$daysLeft days left"
            Text(
                text = "${ExplorerFormatters.formatSize(context, entry.sizeBytes)} · $expiryLabel",
                style = MaterialTheme.typography.bodySmall,
                color = if (daysLeft <= 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!isSelectionMode) {
            IconButton(onClick = onRestore) {
                Icon(Icons.Rounded.Restore, contentDescription = "Restore", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onDeleteForever) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete permanently", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private fun sortExplorerItems(
    items: List<ExplorerItem>,
    field: ExplorerSortField,
    ascending: Boolean
): List<ExplorerItem> {
    val comparator = when (field) {
        ExplorerSortField.NAME -> compareBy<ExplorerItem> { it.name.lowercase(Locale.getDefault()) }
        ExplorerSortField.DATE -> compareBy<ExplorerItem> { it.lastModifiedMs }
        ExplorerSortField.SIZE -> compareBy<ExplorerItem> { it.sizeBytes }
        ExplorerSortField.TYPE -> compareBy<ExplorerItem> { it.extensionBadge.lowercase(Locale.getDefault()) }
            .thenBy { it.name.lowercase(Locale.getDefault()) }
    }
    return if (ascending) items.sortedWith(comparator) else items.sortedWith(comparator.reversed())
}

@Composable
private fun CollectionScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Box(modifier = Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun EmptyState(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun BookmarkEntity.toExplorerItem(): ExplorerItem {
    val type = ExplorerFileType.resolve(isDirectory, label, mimeType)
    return ExplorerItem(
        uri = Uri.parse(uri),
        documentId = documentId,
        name = label,
        isDirectory = isDirectory,
        mimeType = mimeType,
        sizeBytes = 0L,
        lastModifiedMs = addedAtMs,
        fileType = type,
        extensionBadge = extensionBadge,
        sourceKind = if (parentTreeUri != null) ExplorerSourceKind.SAF else ExplorerSourceKind.MEDIASTORE,
        parentTreeUri = parentTreeUri?.let { Uri.parse(it) }
    )
}
