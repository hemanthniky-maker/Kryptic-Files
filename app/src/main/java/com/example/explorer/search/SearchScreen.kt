package com.example.explorer.search

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.explorer.ui.CollectionGridTile
import com.example.explorer.ui.CollectionListRow
import com.example.explorer.ui.CollectionSelectionBar
import com.example.explorer.ui.CollectionSelectionTopBar
import com.example.explorer.ui.GridColumnsMenuButton
import com.example.explorer.ui.dragSelectGridOnLongPress
import com.example.explorer.ui.dragSelectOnLongPress
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerSortField
import com.example.model.ExplorerViewMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    searchRepository: SearchRepository,
    gridColumns: Int = 3,
    onSetGridColumns: (Int) -> Unit = {},
    refreshSignal: Int = 0,
    onBack: () -> Unit,
    onOpenItem: (ExplorerItem) -> Unit,
    onOpenItemInList: ((ExplorerItem, List<ExplorerItem>) -> Unit)? = null,
    onOpenItemActions: (ExplorerItem) -> Unit,
    onEditItem: ((ExplorerItem) -> Unit)? = null,
    onCopyItems: ((List<ExplorerItem>) -> Unit)? = null,
    onCutItems: ((List<ExplorerItem>) -> Unit)? = null,
    onZipItems: ((List<ExplorerItem>) -> Unit)? = null,
    onShareUris: ((List<Uri>) -> Unit)? = null,
    onMoveToTrash: ((List<ExplorerItem>) -> Unit)? = null,
    onDeleteItems: ((List<ExplorerItem>) -> Unit)? = null,
    onImagesToPdf: ((List<ExplorerItem>) -> Unit)? = null,
    onMergePdfs: ((List<ExplorerItem>) -> Unit)? = null,
    onBatchConvertImages: ((List<ExplorerItem>) -> Unit)? = null,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val history by searchRepository.historyFlow.collectAsStateWithLifecycle(emptyList())
    val indexedCount by searchRepository.indexedCountFlow.collectAsStateWithLifecycle(0)

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(SearchFilter()) }
    var viewMode by remember { mutableStateOf(ExplorerViewMode.LIST) }
    var showFilters by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var results by remember { mutableStateOf<List<ExplorerItem>>(emptyList()) }
    var isIndexing by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    val isSelectionMode = selectedKeys.isNotEmpty()
    val selectedItems = remember(results, selectedKeys) { results.filter { it.key in selectedKeys } }

    BackHandler {
        if (isSelectionMode) {
            selectedKeys = emptySet()
        } else {
            onBack()
        }
    }

    LaunchedEffect(query, filter, refreshSignal) {
        delay(180)
        if (query.isBlank() && filter.activeCount == 0) {
            results = emptyList()
            suggestions = emptyList()
            selectedKeys = emptySet()
        } else {
            suggestions = searchRepository.getSuggestions(query)
            val loaded = searchRepository.search(query, filter)
            results = loaded
            val validKeys = loaded.mapTo(HashSet()) { it.key }
            selectedKeys = selectedKeys.intersect(validKeys)
        }
    }

    fun handleTap(item: ExplorerItem) {
        if (isSelectionMode) {
            selectedKeys = if (item.key in selectedKeys) selectedKeys - item.key else selectedKeys + item.key
        } else {
            scope.launch { searchRepository.recordSearch(query, filter) }
            if (onOpenItemInList != null) {
                onOpenItemInList(item, results)
            } else {
                onOpenItem(item)
            }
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
                totalCount = results.size,
                onClose = { selectedKeys = emptySet() },
                onToggleSelectAll = {
                    selectedKeys = if (selectedKeys.size >= results.size) {
                        emptySet()
                    } else {
                        results.mapTo(HashSet()) { it.key }
                    }
                }
            )
        } else {
            // Search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search $indexedCount indexed") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("global_search_input")
                )
                IconButton(onClick = { showFilters = true }, modifier = Modifier.testTag("search_filter_button")) {
                    Icon(
                        Icons.Rounded.FilterList,
                        contentDescription = "Filters",
                        tint = if (filter.activeCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                GridColumnsMenuButton(
                    viewMode = viewMode,
                    gridColumns = gridColumns,
                    onSetViewMode = { viewMode = it },
                    onSetGridColumns = onSetGridColumns
                )
            }
        }

        // Quick type & sort chips
        if (!isSelectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        scope.launch {
                            isIndexing = true
                            val count = searchRepository.rebuildIndex()
                            isIndexing = false
                            onShowMessage("Indexed $count items")
                        }
                    },
                    enabled = !isIndexing
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Rebuild index", tint = MaterialTheme.colorScheme.primary)
                }
                listOf(
                    ExplorerFileType.VIDEO to "Video",
                    ExplorerFileType.IMAGE to "Image",
                    ExplorerFileType.AUDIO to "Audio",
                    ExplorerFileType.DOCUMENT to "Doc",
                    ExplorerFileType.ARCHIVE to "Zip",
                    ExplorerFileType.APK to "APK"
                ).forEach { (type, label) ->
                    FilterChip(
                        selected = filter.fileType == type,
                        onClick = {
                            filter = filter.copy(fileType = if (filter.fileType == type) null else type)
                        },
                        label = { Text(label) }
                    )
                }
                ExplorerSortField.entries.forEach { sf ->
                    FilterChip(
                        selected = filter.sortField == sf,
                        onClick = {
                            val asc = if (filter.sortField == sf) !filter.sortAscending else sf == ExplorerSortField.NAME
                            filter = filter.copy(sortField = sf, sortAscending = asc)
                        },
                        label = { Text(sf.label) }
                    )
                }
            }

            if (suggestions.isNotEmpty() && query.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    suggestions.forEach { sug ->
                        FilterChip(
                            selected = false,
                            onClick = { query = sug },
                            label = { Text(sug, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (query.isBlank() && filter.activeCount == 0) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (history.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Recent searches", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = { scope.launch { searchRepository.clearHistory() } }) {
                                    Text("Clear")
                                }
                            }
                        }
                        items(history, key = { it.query }) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .clickable { query = entry.query }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.query, style = MaterialTheme.typography.bodyMedium)
                                    if (entry.filterSummary.isNotBlank()) {
                                        Text(entry.filterSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                IconButton(onClick = { scope.launch { searchRepository.deleteHistoryItem(entry.query) } }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    } else {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                Text("Type keywords or tap a filter.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else if (results.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No matches found.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else if (viewMode == ExplorerViewMode.LIST) {
                val resultKeys = remember(results) { results.map { it.key } }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelectOnLongPress(
                            listState = listState,
                            itemKeysByIndex = resultKeys,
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
                    items(results, key = { it.key }) { item ->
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
            } else {
                val resultKeys = remember(results) { results.map { it.key } }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(gridColumns.coerceIn(2, 4)),
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelectGridOnLongPress(
                            gridState = gridState,
                            itemKeysByIndex = resultKeys,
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
                    items(results, key = { it.key }) { item ->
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

    if (showFilters) {
        SearchFilterDialog(
            initial = filter,
            onDismiss = { showFilters = false },
            onApply = { updated ->
                filter = updated
                showFilters = false
            }
        )
    }
}

@Composable
private fun SearchFilterDialog(
    initial: SearchFilter,
    onDismiss: () -> Unit,
    onApply: (SearchFilter) -> Unit
) {
    var ext by remember { mutableStateOf(initial.extension) }
    var loc by remember { mutableStateOf(initial.locationPrefix) }
    var minMb by remember { mutableStateOf(initial.minSizeBytes?.div(1024 * 1024)?.toString() ?: "") }
    var insideText by remember { mutableStateOf(initial.searchInsideText) }
    var hidden by remember { mutableStateOf(initial.hiddenFilter) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search Filters") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(ext, { ext = it }, label = { Text("Extension (e.g. pdf, mp4)") }, singleLine = true)
                OutlinedTextField(loc, { loc = it }, label = { Text("Folder contains") }, singleLine = true)
                OutlinedTextField(minMb, { minMb = it.filter(Char::isDigit) }, label = { Text("Min size MB") }, singleLine = true)
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Search inside text files", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = insideText, onCheckedChange = { insideText = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SearchHiddenFilter.entries.forEach { hf ->
                        FilterChip(
                            selected = hidden == hf,
                            onClick = { hidden = hf },
                            label = {
                                Text(
                                    when (hf) {
                                        SearchHiddenFilter.EXCLUDE -> "Hide ."
                                        SearchHiddenFilter.INCLUDE -> "Include ."
                                        SearchHiddenFilter.ONLY_HIDDEN -> "Only ."
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onApply(
                    initial.copy(
                        extension = ext.trim(),
                        locationPrefix = loc.trim(),
                        minSizeBytes = minMb.toLongOrNull()?.times(1024L * 1024L),
                        searchInsideText = insideText,
                        hiddenFilter = hidden
                    )
                )
            }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = {
                onApply(SearchFilter())
            }) { Text("Reset") }
        }
    )
}
