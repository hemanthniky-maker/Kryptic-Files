package com.example.explorer.search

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.MicroTypeBadge
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerSortField
import com.example.model.ExplorerViewMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    searchRepository: SearchRepository,
    onBack: () -> Unit,
    onOpenItem: (ExplorerItem) -> Unit,
    onOpenItemActions: (ExplorerItem) -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val history by searchRepository.historyFlow.collectAsStateWithLifecycle(emptyList())
    val indexedCount by searchRepository.indexedCountFlow.collectAsStateWithLifecycle(0)

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(SearchFilter()) }
    var viewMode by remember { mutableStateOf(ExplorerViewMode.LIST) }
    var showFilters by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var results by remember { mutableStateOf<List<ExplorerItem>>(emptyList()) }
    var isIndexing by remember { mutableStateOf(false) }

    LaunchedEffect(query, filter) {
        delay(180)
        if (query.isBlank() && filter.activeCount == 0) {
            results = emptyList()
            suggestions = emptyList()
        } else {
            suggestions = searchRepository.getSuggestions(query)
            results = searchRepository.search(query, filter)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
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
            IconButton(onClick = {
                viewMode = if (viewMode == ExplorerViewMode.LIST) ExplorerViewMode.GRID else ExplorerViewMode.LIST
            }) {
                Icon(
                    if (viewMode == ExplorerViewMode.LIST) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList,
                    contentDescription = "Toggle view"
                )
            }
        }

        // Quick type & sort chips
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
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(results, key = { it.key }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable {
                                scope.launch { searchRepository.recordSearch(query, filter) }
                                onOpenItem(item)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${ExplorerFormatters.formatSize(context, item.sizeBytes)} · ${ExplorerFormatters.formatRelativeDate(item.lastModifiedMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!item.isDirectory) {
                            MicroTypeBadge(item.extensionBadge)
                        }
                        IconButton(onClick = { onOpenItemActions(item) }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Actions", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(148.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(results, key = { it.key }) { item ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable {
                                scope.launch { searchRepository.recordSearch(query, filter) }
                                onOpenItem(item)
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MicroTypeBadge(item.extensionBadge)
                            Text(ExplorerFormatters.formatSize(context, item.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(item.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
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
