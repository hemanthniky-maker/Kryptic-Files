package com.example.explorer.security

import android.net.Uri
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.search.ExplorerCategory
import com.example.explorer.search.SearchRepository
import com.example.explorer.ui.ExplorerFileThumb
import com.example.explorer.ui.GridColumnsMenuButton
import com.example.explorer.ui.MediaThumbTile
import com.example.explorer.ui.dragSelectGridOnLongPress
import com.example.explorer.ui.dragSelectOnLongPress
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerSourceKind
import com.example.model.ExplorerViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

private enum class VaultBrowseTab(val label: String) {
    FOLDERS("Folders"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCS("Docs"),
    DOWNLOADS("Downloads")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VaultEmbeddedExplorerBrowser(
    searchRepository: SearchRepository?,
    onBack: () -> Unit,
    onMoveSelectedToVault: (List<File>) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    @Suppress("DEPRECATION")
    val rootDir = remember { Environment.getExternalStorageDirectory() }
    var currentDir by remember { mutableStateOf(rootDir) }
    var activeTab by remember { mutableStateOf(VaultBrowseTab.IMAGES) }
    var query by remember { mutableStateOf("") }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var viewMode by remember { mutableStateOf(ExplorerViewMode.GRID) }
    var gridCols by remember { mutableStateOf(3) }
    var items by remember { mutableStateOf<List<ExplorerItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    val canGoUp = activeTab == VaultBrowseTab.FOLDERS &&
        currentDir.absolutePath != rootDir.absolutePath &&
        currentDir.parentFile != null

    BackHandler {
        when {
            canGoUp -> currentDir = currentDir.parentFile ?: rootDir
            else -> onBack()
        }
    }

    LaunchedEffect(activeTab, currentDir, searchRepository) {
        if (items.isEmpty()) isLoading = true
        suspend fun loadCategory(cat: ExplorerCategory): List<ExplorerItem> {
            val repo = searchRepository ?: return emptyList()
            val firstPass = repo.loadCategoryItems(cat, false)
            if (firstPass.isEmpty() && repo.indexedCountFlow.first() == 0) {
                repo.rebuildIndex()
                return repo.loadCategoryItems(cat, false)
            }
            return firstPass
        }
        val loaded = withContext(Dispatchers.IO) {
            when (activeTab) {
                VaultBrowseTab.FOLDERS -> {
                    val children = currentDir.listFiles()
                        ?.filter { !it.name.startsWith(".") }
                        .orEmpty()
                    val dirs = children.filter { it.isDirectory }.sortedBy { it.name.lowercase() }
                    val files = children.filter { it.isFile }.sortedByDescending { it.lastModified() }
                    (dirs + files).map { it.toBrowserItem() }
                }
                VaultBrowseTab.IMAGES -> loadCategory(ExplorerCategory.IMAGES)
                VaultBrowseTab.VIDEOS -> loadCategory(ExplorerCategory.VIDEOS)
                VaultBrowseTab.AUDIO -> loadCategory(ExplorerCategory.AUDIO)
                VaultBrowseTab.DOCS -> loadCategory(ExplorerCategory.DOCUMENTS)
                VaultBrowseTab.DOWNLOADS -> loadCategory(ExplorerCategory.DOWNLOADS)
            }.filter { it.uri.scheme == "file" || it.sourceKind == ExplorerSourceKind.DIRECT }
        }
        items = loaded
        isLoading = false
    }

    val displayed = remember(items, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) items else items.filter { it.name.lowercase().contains(q) }
    }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val selectableKeys = remember(displayed) {
        displayed.map { if (it.isDirectory) null else it.documentId }
    }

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
            IconButton(
                onClick = {
                    if (canGoUp) currentDir = currentDir.parentFile ?: rootDir
                    else onBack()
                }
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (selectedPaths.isEmpty()) "Add to Vault" else "${selectedPaths.size} selected",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (activeTab == VaultBrowseTab.FOLDERS) {
                    val rel = currentDir.absolutePath.removePrefix(rootDir.absolutePath).trimStart('/')
                    Text(
                        text = if (rel.isBlank()) "Internal storage" else rel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (activeTab != VaultBrowseTab.FOLDERS) {
                GridColumnsMenuButton(
                    viewMode = viewMode,
                    gridColumns = gridCols,
                    onSetViewMode = { viewMode = it },
                    onSetGridColumns = { gridCols = it }
                )
            }
            if (selectedPaths.isNotEmpty()) {
                IconButton(onClick = { selectedPaths = emptySet() }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                }
            }
        }

        // Sleek borderless search bar
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search files",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { query = "" }
                    )
                }
            }
        }

        // Quick category tabs inside embedded browser
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VaultBrowseTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = {
                        activeTab = tab
                        viewMode = if (tab == VaultBrowseTab.IMAGES || tab == VaultBrowseTab.VIDEOS) {
                            ExplorerViewMode.GRID
                        } else {
                            ExplorerViewMode.LIST
                        }
                    },
                    label = { Text(tab.label) }
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (isLoading && displayed.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (displayed.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No files found.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (viewMode == ExplorerViewMode.GRID && activeTab != VaultBrowseTab.FOLDERS) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(gridCols.coerceIn(2, 4)),
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelectGridOnLongPress(
                            gridState = gridState,
                            itemKeysByIndex = selectableKeys,
                            selectedKeys = selectedPaths,
                            onSelectionChange = { selectedPaths = it },
                            haptics = haptics
                        ),
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 92.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    gridItems(displayed, key = { it.key }) { item ->
                        val path = item.documentId
                        val selected = path in selectedPaths
                        MediaThumbTile(
                            item = item,
                            selected = selected,
                            isSelectionMode = true,
                            onClick = {
                                selectedPaths = if (selected) selectedPaths - path else selectedPaths + path
                            },
                            onLongClick = {}
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelectOnLongPress(
                            listState = listState,
                            itemKeysByIndex = selectableKeys,
                            selectedKeys = selectedPaths,
                            onSelectionChange = { selectedPaths = it },
                            haptics = haptics
                        ),
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(displayed, key = { it.key }) { item ->
                        val path = item.documentId
                        val selected = path in selectedPaths
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                    else Color.Transparent
                                )
                                .combinedClickable(
                                    onClick = {
                                        if (item.isDirectory) {
                                            currentDir = File(item.documentId)
                                        } else {
                                            selectedPaths = if (selected) selectedPaths - path else selectedPaths + path
                                        }
                                    },
                                    onLongClick = {}
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (item.isDirectory) {
                                Icon(
                                    Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp).padding(6.dp)
                                )
                            } else {
                                ExplorerFileThumb(
                                    item = item,
                                    cornerRadius = 10.dp,
                                    showBadgeOverlay = false,
                                    modifier = Modifier.size(52.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (item.isDirectory) "Folder"
                                    else "${ExplorerFormatters.formatSize(context, item.sizeBytes)} · ${ExplorerFormatters.formatRelativeDate(item.lastModifiedMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            if (!item.isDirectory) {
                                Icon(
                                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (selected) "Selected" else "Not selected",
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp).size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (selectedPaths.isNotEmpty()) {
                Button(
                    onClick = {
                        val files = selectedPaths.map { File(it) }.filter { it.exists() && it.isFile }
                        onMoveSelectedToVault(files)
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 20.dp)
                        .height(50.dp)
                        .testTag("vault_browser_move_confirm")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Move to Vault (${selectedPaths.size})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private fun File.toBrowserItem(): ExplorerItem {
    val dir = isDirectory
    val mime = if (dir) "vnd.android.document/directory" else ExplorerFormatters.guessMimeType(name)
    val type = ExplorerFileType.resolve(dir, name, mime)
    return ExplorerItem(
        uri = Uri.fromFile(this),
        documentId = absolutePath,
        name = name,
        isDirectory = dir,
        mimeType = mime,
        sizeBytes = if (dir) 0L else length(),
        lastModifiedMs = lastModified(),
        fileType = type,
        extensionBadge = ExplorerFormatters.badgeOf(dir, name, type.defaultBadge),
        sourceKind = ExplorerSourceKind.DIRECT,
        folderPath = parentFile?.name.orEmpty()
    )
}
