package com.example.explorer.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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

@Composable
fun CategoryItemsScreen(
    category: ExplorerCategory,
    searchRepository: SearchRepository,
    showHidden: Boolean,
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
    onDeleteItems: ((List<ExplorerItem>) -> Unit)? = null
) {
    var items by remember { mutableStateOf<List<ExplorerItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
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
    val selectedItems = remember(items, selectedKeys) { items.filter { it.key in selectedKeys } }

    BackHandler {
        if (isSelectionMode) {
            selectedKeys = emptySet()
        } else {
            onBack()
        }
    }

    LaunchedEffect(category, showHidden, refreshSignal) {
        isLoading = true
        val loaded = searchRepository.loadCategoryItems(category, showHidden)
        items = loaded
        val validKeys = loaded.mapTo(HashSet()) { it.key }
        selectedKeys = selectedKeys.intersect(validKeys)
        isLoading = false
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
                    selectedKeys = if (selectedKeys.size >= items.size) {
                        emptySet()
                    } else {
                        items.mapTo(HashSet()) { it.key }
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
                    text = "${category.label} (${items.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
            if (isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (items.isEmpty()) {
                EmptyState("No files indexed in ${category.label}.")
            } else if (viewMode == ExplorerViewMode.LIST) {
                LazyColumn(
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
                            onMoreClick = { onOpenItemActions(item) }
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumns.coerceIn(2, 4)),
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
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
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
    onDeleteItems: ((List<ExplorerItem>) -> Unit)? = null
) {
    val recents by storageRepository.recentsFlow.collectAsStateWithLifecycle(emptyList())
    val items = remember(recents) {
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

    var viewMode by remember { mutableStateOf(ExplorerViewMode.LIST) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedKeys.isNotEmpty()
    val selectedItems = remember(items, selectedKeys) { items.filter { it.key in selectedKeys } }

    BackHandler {
        if (isSelectionMode) {
            selectedKeys = emptySet()
        } else {
            onBack()
        }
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
                    selectedKeys = if (selectedKeys.size >= items.size) {
                        emptySet()
                    } else {
                        items.mapTo(HashSet()) { it.key }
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
                LazyColumn(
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
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumns.coerceIn(2, 4)),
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
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

@Composable
fun TrashScreen(
    storageRepository: StorageRepository,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entries by storageRepository.trashFlow.collectAsStateWithLifecycle(emptyList())
    var confirmEmpty by remember { mutableStateOf(false) }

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
            Text("Trash (${entries.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
            if (entries.isNotEmpty()) {
                TextButton(onClick = { confirmEmpty = true }) {
                    Text("Empty", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (entries.isEmpty()) {
            EmptyState("Trash is empty.")
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(entries, key = { it.id }) { entry ->
                    TrashRow(
                        entry = entry,
                        context = context,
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
        }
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

@Composable
private fun TrashRow(
    entry: TrashEntryEntity,
    context: android.content.Context,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.originalName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${ExplorerFormatters.formatSize(context, entry.sizeBytes)} · ${ExplorerFormatters.formatRelativeDate(entry.deletedAtMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onRestore) {
            Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restore", tint = MaterialTheme.colorScheme.tertiary)
        }
        IconButton(onClick = onDeleteForever) {
            Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete permanently", tint = MaterialTheme.colorScheme.error)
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
