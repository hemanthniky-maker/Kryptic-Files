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
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.model.ExplorerSourceKind
import com.example.model.ExplorerViewMode
import kotlinx.coroutines.launch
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
    onCopyItems: ((List<ExplorerItem>) -> Unit)? = null,
    onCutItems: ((List<ExplorerItem>) -> Unit)? = null,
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
    var rawItems by remember { mutableStateOf<List<ExplorerItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedFolderTab by remember(category) { mutableStateOf("All") }
    var topMenuOpen by remember { mutableStateOf(false) }
    var confirmBulkDelete by remember { mutableStateOf(false) }

    var viewMode by remember(category) {
        mutableStateOf(
            if (category == ExplorerCategory.IMAGES || category == ExplorerCategory.VIDEOS) {
                ExplorerViewMode.GRID
            } else {
                ExplorerViewMode.LIST
            }
        )
    }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedKeys.isNotEmpty()

    LaunchedEffect(category, showHidden, refreshSignal) {
        isLoading = true
        val loaded = searchRepository.loadCategoryItems(category, showHidden)
            .sortedByDescending { it.lastModifiedMs }
        rawItems = loaded
        val validKeys = loaded.mapTo(HashSet()) { it.key }
        selectedKeys = selectedKeys.intersect(validKeys)
        isLoading = false
    }

    val subfolderTabs = remember(rawItems) {
        rawItems.map { subfolderTabLabel(it) }
            .filter { it.isNotBlank() && it != "Other" }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    val filteredItems = remember(rawItems, selectedFolderTab) {
        if (selectedFolderTab == "All") rawItems
        else rawItems.filter { subfolderTabLabel(it) == selectedFolderTab }
    }

    val groupedByDate = remember(filteredItems) {
        filteredItems.groupBy { dateGroupLabel(it.lastModifiedMs) }.entries.toList()
    }

    val selectedItems = remember(filteredItems, selectedKeys) {
        filteredItems.filter { it.key in selectedKeys }
    }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    val flatKeysWithHeaders = remember(groupedByDate) {
        buildList<String?> {
            groupedByDate.forEach { (_, dayItems) ->
                add(null) // date group header slot
                dayItems.forEach { add(it.key) }
            }
        }
    }

    val totalLazySlots = flatKeysWithHeaders.size.coerceAtLeast(1)

    // Real period ticks strictly from periods that actually contain files in the list
    val datePeriodTicks = remember(groupedByDate) {
        if (groupedByDate.isEmpty() || flatKeysWithHeaders.size < 8) return@remember emptyList()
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
            val idx = if (viewMode == ExplorerViewMode.LIST) listState.firstVisibleItemIndex
            else gridState.firstVisibleItemIndex
            (idx.toFloat() / (totalLazySlots - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        }
    }

    val currentMonthLabel by remember(flatKeysWithHeaders, filteredItems, viewMode) {
        derivedStateOf {
            if (datePeriodTicks.isEmpty()) return@derivedStateOf ""
            val idx = if (viewMode == ExplorerViewMode.LIST) {
                listState.firstVisibleItemIndex
            } else {
                gridState.firstVisibleItemIndex
            }
            val key = (idx until flatKeysWithHeaders.size).firstNotNullOfOrNull { flatKeysWithHeaders.getOrNull(it) }
            val approx = key?.let { k -> filteredItems.firstOrNull { it.key == k } }
                ?: filteredItems.firstOrNull()
            monthYearLabel(approx?.lastModifiedMs ?: 0L)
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

    fun handleLongPress(item: ExplorerItem) {
        selectedKeys = if (item.key in selectedKeys) selectedKeys - item.key else selectedKeys + item.key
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
            SelectionOverflowTopBar(
                selectedCount = selectedItems.size,
                allSelected = allSelected,
                singleSelectedItem = single,
                onClose = { selectedKeys = emptySet() },
                onSelectAllToggle = {
                    selectedKeys = if (allSelected) emptySet() else filteredItems.mapTo(HashSet()) { it.key }
                },
                onMoveTo = {
                    val list = selectedItems
                    selectedKeys = emptySet()
                    onCutItems?.invoke(list)
                },
                onCopyTo = {
                    val list = selectedItems
                    selectedKeys = emptySet()
                    onCopyItems?.invoke(list)
                },
                onCompress = {
                    val list = selectedItems
                    selectedKeys = emptySet()
                    onZipItems?.invoke(list)
                },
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
                    DropdownMenu(expanded = topMenuOpen, onDismissRequest = { topMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Select all") },
                            onClick = {
                                topMenuOpen = false
                                selectedKeys = filteredItems.mapTo(HashSet()) { it.key }
                            }
                        )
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
                EmptyState("No files indexed in ${category.label}.")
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
                    contentPadding = PaddingValues(top = 6.dp, bottom = if (isSelectionMode) 96.dp else 24.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filteredItems, key = { it.key }) { item ->
                        ApkItemRow(
                            item = item,
                            selected = item.key in selectedKeys,
                            isSelectionMode = isSelectionMode,
                            onClick = { handleTap(item) },
                            onLongClick = { handleLongPress(item) },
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
                        start = 12.dp,
                        end = 28.dp,
                        top = 4.dp,
                        bottom = if (isSelectionMode) 96.dp else 28.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                                onLongClick = { handleLongPress(item) },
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
                        end = 26.dp,
                        top = 4.dp,
                        bottom = if (isSelectionMode) 96.dp else 28.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                                    onLongClick = { handleLongPress(item) }
                                )
                            } else {
                                CollectionGridTile(
                                    item = item,
                                    selected = item.key in selectedKeys,
                                    isSelectionMode = isSelectionMode,
                                    onClick = { handleTap(item) },
                                    onLongClick = { handleLongPress(item) },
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
                    activeLabel = currentMonthLabel,
                    scrollFraction = scrollFraction,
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

            if (isSelectionMode && (onEditItem != null || onCopyItems != null || onCutItems != null || onZipItems != null || onShareUris != null || onMoveToTrash != null || onDeleteItems != null || onImagesToPdf != null || onMergePdfs != null)) {
                CollectionSelectionBar(
                    selectedItems = selectedItems,
                    onEdit = onEditItem?.let { cb -> { item -> selectedKeys = emptySet(); cb(item) } },
                    onCopy = onCopyItems?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onCut = onCutItems?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onZip = onZipItems?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onShare = onShareUris?.let { cb -> { uris -> selectedKeys = emptySet(); cb(uris) } },
                    onTrash = onMoveToTrash?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onDelete = onDeleteItems?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onImagesToPdf = onImagesToPdf?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onMergePdfs = onMergePdfs?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onBatchConvertImages = onBatchConvertImages?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }

    if (confirmBulkDelete) {
        DeleteChoiceDialog(
            title = if (selectedItems.size == 1) "Delete \"${selectedItems.first().name}\"?" else "Delete ${selectedItems.size} items?",
            message = "Choose whether to move selected item(s) to Trash or permanently delete them from storage.",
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
    onEditItem: ((ExplorerItem) -> Unit)? = null,
    onCopyItems: ((List<ExplorerItem>) -> Unit)? = null,
    onCutItems: ((List<ExplorerItem>) -> Unit)? = null,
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
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedKeys.isNotEmpty()
    val selectedItems = remember(items, selectedKeys) { items.filter { it.key in selectedKeys } }

    BackHandler {
        if (isSelectionMode) selectedKeys = emptySet() else onBack()
    }

    fun handleTap(item: ExplorerItem) {
        if (isSelectionMode) {
            selectedKeys = if (item.key in selectedKeys) selectedKeys - item.key else selectedKeys + item.key
        } else if (onOpenItemInList != null) {
            onOpenItemInList(item, items)
        } else {
            onOpenItem(item)
        }
    }

    fun handleLongPress(item: ExplorerItem) {
        selectedKeys = if (item.key in selectedKeys) selectedKeys - item.key else selectedKeys + item.key
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (isSelectionMode) {
            CollectionSelectionTopBar(
                selectedCount = selectedKeys.size,
                totalCount = items.size,
                onClose = { selectedKeys = emptySet() },
                onToggleSelectAll = {
                    selectedKeys = if (selectedKeys.size >= items.size) emptySet() else items.mapTo(HashSet()) { it.key }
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
                    text = "Recent (${items.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                GridColumnsMenuButton(
                    viewMode = viewMode,
                    gridColumns = gridColumns,
                    onSetViewMode = { viewMode = it },
                    onSetGridColumns = onSetGridColumns
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (items.isEmpty()) {
                EmptyState("No recently opened files.")
            } else if (viewMode == ExplorerViewMode.LIST) {
                val recentKeys = remember(items) { items.map { it.key } }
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
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = if (isSelectionMode) 96.dp else 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { it.key }) { item ->
                        CollectionListRow(
                            item = item,
                            selected = item.key in selectedKeys,
                            isSelectionMode = isSelectionMode,
                            onClick = { handleTap(item) },
                            onLongClick = { handleLongPress(item) },
                            onMoreClick = { onOpenItemActions?.invoke(item) }
                        )
                    }
                }
            } else {
                val recentKeys = remember(items) { items.map { it.key } }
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
                        start = 12.dp,
                        end = 12.dp,
                        top = 8.dp,
                        bottom = if (isSelectionMode) 96.dp else 20.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { it.key }) { item ->
                        CollectionGridTile(
                            item = item,
                            selected = item.key in selectedKeys,
                            isSelectionMode = isSelectionMode,
                            onClick = { handleTap(item) },
                            onLongClick = { handleLongPress(item) },
                            onMoreClick = { onOpenItemActions?.invoke(item) }
                        )
                    }
                }
            }

            if (isSelectionMode) {
                CollectionSelectionBar(
                    selectedItems = selectedItems,
                    onEdit = onEditItem?.let { cb -> { item -> selectedKeys = emptySet(); cb(item) } },
                    onCopy = onCopyItems?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onCut = onCutItems?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onZip = onZipItems?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onShare = onShareUris?.let { cb -> { uris -> selectedKeys = emptySet(); cb(uris) } },
                    onTrash = onMoveToTrash?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onDelete = onDeleteItems?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onImagesToPdf = onImagesToPdf?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onMergePdfs = onMergePdfs?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    onBatchConvertImages = onBatchConvertImages?.let { cb -> { list -> selectedKeys = emptySet(); cb(list) } },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrashScreen(
    storageRepository: StorageRepository,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val entries by storageRepository.trashFlow.collectAsStateWithLifecycle(emptyList())
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedIds.isNotEmpty()
    val listState = rememberLazyListState()

    BackHandler {
        if (isSelectionMode) selectedIds = emptySet() else onBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (isSelectionMode) {
            CollectionSelectionTopBar(
                selectedCount = selectedIds.size,
                totalCount = entries.size,
                onClose = { selectedIds = emptySet() },
                onToggleSelectAll = {
                    selectedIds = if (selectedIds.size >= entries.size) emptySet()
                    else entries.mapTo(HashSet()) { it.id }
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
                Text("Trash (${entries.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                if (entries.isNotEmpty()) {
                    TextButton(onClick = { confirmEmpty = true }) {
                        Text("Empty", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        if (entries.isEmpty()) {
            EmptyState("Trash is empty.")
        } else {
            val entryKeys = remember(entries) { entries.map { it.id } }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelectOnLongPress(
                            listState = listState,
                            itemKeysByIndex = entryKeys,
                            selectedKeys = selectedIds,
                            onSelectionChange = { selectedIds = it },
                            haptics = haptics
                        ),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = if (isSelectionMode) 88.dp else 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entries, key = { it.id }) { entry ->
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
                            onLongClick = {
                                selectedIds = if (selected) selectedIds - entry.id else selectedIds + entry.id
                            },
                            onRestore = {
                                scope.launch {
                                    storageRepository.restoreTrashEntry(entry)
                                        .onSuccess { onShowMessage("Restored ${entry.originalName}") }
                                        .onFailure { onShowMessage(it.message ?: "Restore failed") }
                                }
                            },
                            onDeleteForever = {
                                scope.launch {
                                    storageRepository.permanentlyDeleteTrashEntry(entry)
                                    onShowMessage("Deleted permanently")
                                }
                            }
                        )
                    }
                }

                if (isSelectionMode) {
                    val targets = entries.filter { it.id in selectedIds }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 4.dp,
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = {
                                selectedIds = emptySet()
                                scope.launch {
                                    var restored = 0
                                    targets.forEach { entry ->
                                        if (storageRepository.restoreTrashEntry(entry).isSuccess) restored++
                                    }
                                    onShowMessage("Restored $restored item(s)")
                                }
                            }) {
                                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restore (${targets.size})")
                            }
                            Button(
                                onClick = { confirmBulkDelete = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmBulkDelete) {
        val targets = entries.filter { it.id in selectedIds }
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text("Delete ${targets.size} item(s) permanently?") },
            text = { Text("Selected items will be permanently removed from Trash.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmBulkDelete = false
                        selectedIds = emptySet()
                        scope.launch {
                            var removed = 0
                            targets.forEach {
                                storageRepository.permanentlyDeleteTrashEntry(it)
                                removed++
                            }
                            onShowMessage("Deleted $removed item(s)")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmBulkDelete = false }) { Text("Cancel") } }
        )
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Empty Trash?") },
            text = { Text("Permanently remove all ${entries.size} item(s) in Trash?") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmEmpty = false
                        selectedIds = emptySet()
                        scope.launch {
                            val count = storageRepository.emptyTrash()
                            onShowMessage("Removed $count item(s)")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Empty") }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("Cancel") } }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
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
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.originalName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${ExplorerFormatters.formatSize(context, entry.sizeBytes)} · ${ExplorerFormatters.formatRelativeDate(entry.deletedAtMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!isSelectionMode) {
            IconButton(onClick = onRestore) {
                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restore", tint = MaterialTheme.colorScheme.tertiary)
            }
            IconButton(onClick = onDeleteForever) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete permanently", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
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
