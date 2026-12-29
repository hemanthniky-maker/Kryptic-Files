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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.explorer.ui.CollectionGridTile
import com.example.explorer.ui.CollectionListRow
import com.example.explorer.ui.DeleteChoiceDialog
import com.example.explorer.ui.GridColumnsMenuButton
import com.example.explorer.ui.SelectionOverflowTopBar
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
    onShowProperties: ((ExplorerItem) -> Unit)? = null,
    onEditItem: ((ExplorerItem) -> Unit)? = null,
    onSendMultipleToEditor: ((List<Uri>) -> Unit)? = null,
    onCopyItems: ((List<ExplorerItem>) -> Unit)? = null,
    onCutItems: ((List<ExplorerItem>) -> Unit)? = null,
    onZipItems: ((List<ExplorerItem>) -> Unit)? = null,
    onShareUris: ((List<Uri>) -> Unit)? = null,
    onMoveToTrash: ((List<ExplorerItem>) -> Unit)? = null,
    onDeleteItems: ((List<ExplorerItem>) -> Unit)? = null,
    onImagesToPdf: ((List<ExplorerItem>) -> Unit)? = null,
    onMergePdfs: ((List<ExplorerItem>) -> Unit)? = null,
    onBatchConvertImages: ((List<ExplorerItem>) -> Unit)? = null,
    onMoveToVault: ((List<ExplorerItem>) -> Unit)? = null,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val history by searchRepository.historyFlow.collectAsStateWithLifecycle(emptyList())

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(SearchFilter()) }
    var viewMode by remember { mutableStateOf(ExplorerViewMode.LIST) }
    var showFilters by remember { mutableStateOf(false) }
    var topMenuOpen by remember { mutableStateOf(false) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (isSelectionMode) {
            val allSelected = results.isNotEmpty() && selectedItems.size >= results.size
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
                    selectedKeys = if (allSelected) emptySet() else results.mapTo(HashSet()) { it.key }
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
                onMoveToVault = if (selectedItems.any { !it.isDirectory } && onMoveToVault != null) {
                    {
                        val targets = selectedItems.filterNot { it.isDirectory }
                        selectedKeys = emptySet()
                        onMoveToVault(targets)
                    }
                } else null,
                onDeletePermanently = { confirmBulkDelete = true },
                onInfo = single?.let { s ->
                    onShowProperties?.let { cb ->
                        { selectedKeys = emptySet(); cb(s) }
                    }
                }
            )
        } else {
            // Sleek borderless search pill bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Search files",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("global_search_input")
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        } else {
                            IconButton(onClick = { showFilters = true }, modifier = Modifier.testTag("search_filter_button")) {
                                Icon(
                                    Icons.Rounded.FilterList,
                                    contentDescription = "Filters",
                                    tint = if (filter.activeCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(2.dp))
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
                        if (results.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Select all") },
                                onClick = {
                                    topMenuOpen = false
                                    selectedKeys = results.mapTo(HashSet()) { it.key }
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Filters") },
                            onClick = {
                                topMenuOpen = false
                                showFilters = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Refresh files") },
                            enabled = !isIndexing,
                            onClick = {
                                topMenuOpen = false
                                scope.launch {
                                    isIndexing = true
                                    val count = searchRepository.rebuildIndex()
                                    isIndexing = false
                                    onShowMessage("Refreshed $count items")
                                }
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
                            val active = filter.sortField == sf
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (active) "${sf.label} ${if (filter.sortAscending) "↑" else "↓"}" else sf.label,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    topMenuOpen = false
                                    val asc = if (filter.sortField == sf) !filter.sortAscending else sf == ExplorerSortField.NAME
                                    filter = filter.copy(sortField = sf, sortAscending = asc)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Quick type chips
        if (!isSelectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    ExplorerFileType.IMAGE to "Images",
                    ExplorerFileType.VIDEO to "Videos",
                    ExplorerFileType.AUDIO to "Audio",
                    ExplorerFileType.DOCUMENT to "Docs",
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
                        start = 6.dp,
                        end = 10.dp,
                        top = 6.dp,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(results, key = { it.key }) { item ->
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
                        start = 10.dp,
                        end = 10.dp,
                        top = 6.dp,
                        bottom = 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(results, key = { it.key }) { item ->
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
