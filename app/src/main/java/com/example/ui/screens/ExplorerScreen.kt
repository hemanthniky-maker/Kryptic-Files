package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ExplorerRepository
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerLocation
import com.example.model.ExplorerSortField
import com.example.model.ExplorerSourceKind
import com.example.model.ExplorerUiState
import com.example.model.ExplorerViewMode
import com.example.model.PinnedFolder
import com.example.ui.components.AmbientObsidianBackdrop
import com.example.ui.components.KrypticTabHeader
import com.example.ui.theme.KrypticMonoStyle

/**
 * Minimal, distraction-free file explorer inspired by Material Files & Prism File Explorer.
 * Strict rule: NO metadata/AI/status badges — ONLY tiny file-type micro-badges (e.g. MP4, JPG, PDF).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ExplorerScreen(
    uiState: ExplorerUiState,
    displayedItems: List<ExplorerItem>,
    onConnectFolder: () -> Unit,
    onOpenHome: () -> Unit,
    onOpenCleaned: () -> Unit,
    onOpenSafRoot: (PinnedFolder) -> Unit,
    onUnpinFolder: (PinnedFolder) -> Unit,
    onOpenSubfolder: (ExplorerItem) -> Unit,
    onNavigateToBreadcrumb: (Int) -> Unit,
    onNavigateUp: () -> Boolean,
    onToggleViewMode: () -> Unit,
    onSetSearchOpen: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSetSort: (ExplorerSortField) -> Unit,
    onToggleSelect: (ExplorerItem) -> Unit,
    onEnterSelection: (ExplorerItem) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenItem: (ExplorerItem) -> Unit,
    onOpenItemActions: (ExplorerItem) -> Unit,
    onDismissItemActions: () -> Unit,
    onSendToEditor: (Uri) -> Unit,
    onSendToDismantle: (List<Uri>) -> Unit,
    onShareUris: (List<Uri>) -> Unit,
    onRequestDeleteSingle: (ExplorerItem) -> Unit,
    onRequestDeleteSelected: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onConfirmDeleteSaf: () -> Unit,
    onRequestRename: (ExplorerItem) -> Unit,
    onDismissRenameDialog: () -> Unit,
    onConfirmRename: (String) -> Unit,
    onOpenNewFolder: () -> Unit,
    onDismissNewFolder: () -> Unit,
    onConfirmNewFolder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var sortMenuExpanded by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.location != ExplorerLocation.Home || uiState.isSelectionMode || uiState.isSearchOpen) {
        onNavigateUp()
    }

    AmbientObsidianBackdrop(
        modifier = modifier,
        glowCenterYFraction = 0.04f,
        glowRadiusFraction = 0.5f,
        glowAlpha = 0.06f
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                // Clean Minimal Top Bar
                if (uiState.isSelectionMode) {
                    SelectionTopBar(
                        selectedCount = uiState.selectedKeys.size,
                        onClear = onClearSelection,
                        onSelectAll = onSelectAll
                    )
                } else if (uiState.location == ExplorerLocation.Home) {
                    KrypticTabHeader(
                        title = stringResource(id = R.string.nav_explorer),
                        actions = {
                            IconButton(
                                onClick = onConnectFolder,
                                modifier = Modifier.testTag("explorer_header_add_folder")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CreateNewFolder,
                                    contentDescription = "Add folder",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onNavigateUp() },
                            modifier = Modifier.testTag("explorer_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(id = R.string.cd_back),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Text(
                            text = when (val loc = uiState.location) {
                                ExplorerLocation.Cleaned -> "Kryptic Dysmantle"
                                is ExplorerLocation.SafFolder -> loc.breadcrumbs.lastOrNull()?.label ?: loc.rootName
                                ExplorerLocation.Home -> ""
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        if (uiState.location != ExplorerLocation.Home) {
                            IconButton(
                                onClick = { onSetSearchOpen(!uiState.isSearchOpen) },
                                modifier = Modifier.testTag("explorer_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search files",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { sortMenuExpanded = true },
                                    modifier = Modifier.testTag("explorer_sort_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                                        contentDescription = "Sort files",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false }
                                ) {
                                    ExplorerSortField.entries.forEach { field ->
                                        val active = uiState.sortField == field
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (active) {
                                                        "${field.label} ${if (uiState.sortAscending) "↑" else "↓"}"
                                                    } else field.label,
                                                    color = if (active) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            },
                                            onClick = {
                                                sortMenuExpanded = false
                                                onSetSort(field)
                                            }
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = onToggleViewMode,
                                modifier = Modifier.testTag("explorer_view_toggle")
                            ) {
                                Icon(
                                    imageVector = if (uiState.viewMode == ExplorerViewMode.LIST) {
                                        Icons.Rounded.GridView
                                    } else {
                                        Icons.Rounded.ViewList
                                    },
                                    contentDescription = "Toggle list or grid view",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }

                        if (uiState.canCreateFolderHere) {
                            IconButton(
                                onClick = onOpenNewFolder,
                                modifier = Modifier.testTag("explorer_new_folder_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CreateNewFolder,
                                    contentDescription = "Create folder",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }

                // Expandable search bar
                AnimatedVisibility(visible = uiState.isSearchOpen && uiState.location != ExplorerLocation.Home) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        placeholder = { Text("Search in folder") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("explorer_search_input")
                    )
                }

                // Prism-style breadcrumb bar inside browsed folders
                if (uiState.location != ExplorerLocation.Home) {
                    BreadcrumbBar(
                        location = uiState.location,
                        onOpenHome = onOpenHome,
                        onNavigateToBreadcrumb = onNavigateToBreadcrumb
                    )
                }

                // Main Content
                Box(modifier = Modifier.weight(1f)) {
                    when (uiState.location) {
                        ExplorerLocation.Home -> {
                            ExplorerHomeContent(
                                cleanedCount = uiState.cleanedCount,
                                pinnedFolders = uiState.pinnedFolders,
                                onOpenCleaned = onOpenCleaned,
                                onOpenSafRoot = onOpenSafRoot,
                                onUnpinFolder = onUnpinFolder,
                                onConnectFolder = onConnectFolder
                            )
                        }

                        else -> {
                            when {
                                uiState.isLoading -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.primary,
                                            strokeWidth = 3.dp
                                        )
                                    }
                                }

                                uiState.errorMessage != null -> {
                                    EmptyStateMessage(
                                        icon = Icons.Rounded.FolderOpen,
                                        title = "Couldn't open folder",
                                        subtitle = uiState.errorMessage,
                                        actionLabel = "Reconnect folder",
                                        onAction = onConnectFolder
                                    )
                                }

                                displayedItems.isEmpty() -> {
                                    EmptyStateMessage(
                                        icon = Icons.Rounded.FolderOpen,
                                        title = if (uiState.searchQuery.isNotBlank()) {
                                            "No matching files"
                                        } else if (uiState.location == ExplorerLocation.Cleaned) {
                                            "No cleaned videos yet"
                                        } else {
                                            "Folder is empty"
                                        },
                                        subtitle = if (uiState.location == ExplorerLocation.Cleaned && uiState.searchQuery.isBlank()) {
                                            "Videos cleaned in Dismantle will appear here."
                                        } else null
                                    )
                                }

                                uiState.viewMode == ExplorerViewMode.LIST -> {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = 12.dp,
                                            end = 12.dp,
                                            top = 4.dp,
                                            bottom = if (uiState.isSelectionMode) 96.dp else 20.dp
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        items(displayedItems, key = { it.key }) { item ->
                                            val selected = item.key in uiState.selectedKeys
                                            ExplorerListRow(
                                                item = item,
                                                selected = selected,
                                                selectionMode = uiState.isSelectionMode,
                                                onClick = {
                                                    when {
                                                        uiState.isSelectionMode -> onToggleSelect(item)
                                                        item.isDirectory -> onOpenSubfolder(item)
                                                        else -> onOpenItem(item)
                                                    }
                                                },
                                                onLongClick = { onEnterSelection(item) },
                                                onMoreClick = { onOpenItemActions(item) }
                                            )
                                        }
                                    }
                                }

                                else -> {
                                    LazyVerticalGrid(
                                        columns = GridCells.Adaptive(minSize = 108.dp),
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = 14.dp,
                                            end = 14.dp,
                                            top = 6.dp,
                                            bottom = if (uiState.isSelectionMode) 96.dp else 20.dp
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        gridItems(displayedItems, key = { it.key }) { item ->
                                            val selected = item.key in uiState.selectedKeys
                                            ExplorerGridTile(
                                                item = item,
                                                selected = selected,
                                                selectionMode = uiState.isSelectionMode,
                                                onClick = {
                                                    when {
                                                        uiState.isSelectionMode -> onToggleSelect(item)
                                                        item.isDirectory -> onOpenSubfolder(item)
                                                        else -> onOpenItem(item)
                                                    }
                                                },
                                                onLongClick = { onEnterSelection(item) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Contextual multi-select bottom action bar
                    this@Column.AnimatedVisibility(
                        visible = uiState.isSelectionMode,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        val videoTargets = uiState.selectedVideoItems
                        val allFiles = uiState.selectedItems.filterNot { it.isDirectory }
                        val singleSaf = uiState.selectedItems.singleOrNull()
                            ?.takeIf { it.sourceKind == ExplorerSourceKind.SAF }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (videoTargets.size == 1) {
                                    SelectionActionButton(
                                        icon = Icons.Rounded.MovieCreation,
                                        label = "Edit",
                                        onClick = {
                                            val uri = videoTargets.first().uri
                                            onClearSelection()
                                            onSendToEditor(uri)
                                        }
                                    )
                                }
                                if (videoTargets.isNotEmpty()) {
                                    SelectionActionButton(
                                        icon = Icons.Rounded.Shield,
                                        label = "Dismantle",
                                        accent = true,
                                        onClick = {
                                            val uris = videoTargets.map { it.uri }
                                            onClearSelection()
                                            onSendToDismantle(uris)
                                        }
                                    )
                                }
                                if (allFiles.isNotEmpty()) {
                                    SelectionActionButton(
                                        icon = Icons.Rounded.Share,
                                        label = "Share",
                                        onClick = {
                                            val uris = allFiles.map { it.uri }
                                            onClearSelection()
                                            onShareUris(uris)
                                        }
                                    )
                                }
                                if (singleSaf != null) {
                                    SelectionActionButton(
                                        icon = Icons.Rounded.DriveFileRenameOutline,
                                        label = "Rename",
                                        onClick = { onRequestRename(singleSaf) }
                                    )
                                }
                                SelectionActionButton(
                                    icon = Icons.Rounded.DeleteOutline,
                                    label = "Delete",
                                    destructive = true,
                                    onClick = onRequestDeleteSelected
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Single-item action sheet
    val target = uiState.actionTarget
    if (target != null) {
        ModalBottomSheet(
            onDismissRequest = onDismissItemActions,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(bottom = 14.dp)
                ) {
                    FileThumbnailBox(item = target, size = 44.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildString {
                            if (!target.isDirectory) {
                                append(Formatter.formatShortFileSize(context, target.sizeBytes))
                            } else {
                                append("Folder")
                            }
                            if (target.lastModifiedMs > 0L) {
                                append(" • ")
                                append(
                                    DateUtils.getRelativeTimeSpanString(
                                        target.lastModifiedMs,
                                        System.currentTimeMillis(),
                                        DateUtils.MINUTE_IN_MILLIS
                                    )
                                )
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Spacer(modifier = Modifier.height(6.dp))

                if (target.isDirectory) {
                    SheetActionRow(Icons.Rounded.FolderOpen, "Open folder") {
                        onDismissItemActions()
                        onOpenSubfolder(target)
                    }
                } else {
                    SheetActionRow(Icons.AutoMirrored.Rounded.DriveFileMove, "Open") {
                        onDismissItemActions()
                        onOpenItem(target)
                    }
                    if (target.isVideo) {
                        SheetActionRow(Icons.Rounded.MovieCreation, "Open in Editor") {
                            onDismissItemActions()
                            onSendToEditor(target.uri)
                        }
                        SheetActionRow(
                            icon = Icons.Rounded.Shield,
                            label = "Send to Dismantle",
                            tint = MaterialTheme.colorScheme.primary
                        ) {
                            onDismissItemActions()
                            onSendToDismantle(listOf(target.uri))
                        }
                    }
                    SheetActionRow(Icons.Rounded.Share, "Share") {
                        onDismissItemActions()
                        onShareUris(listOf(target.uri))
                    }
                }

                if (target.sourceKind == ExplorerSourceKind.SAF) {
                    SheetActionRow(Icons.Rounded.DriveFileRenameOutline, "Rename") {
                        onRequestRename(target)
                    }
                }
                SheetActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete",
                    tint = MaterialTheme.colorScheme.error
                ) {
                    onRequestDeleteSingle(target)
                }
            }
        }
    }

    // SAF delete confirmation dialog
    if (uiState.showDeleteDialog && uiState.pendingDeleteItems.isNotEmpty()) {
        val count = uiState.pendingDeleteItems.size
        AlertDialog(
            onDismissRequest = onDismissDeleteDialog,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(if (count == 1) "Delete item?" else "Delete $count items?")
            },
            text = {
                Text(
                    if (count == 1) {
                        "\"${uiState.pendingDeleteItems.first().name}\" will be permanently removed."
                    } else {
                        "These $count items will be permanently removed from this folder."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDeleteSaf,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteDialog) {
                    Text("Cancel")
                }
            }
        )
    }

    // Rename dialog
    val renameTarget = uiState.renameTarget
    if (renameTarget != null) {
        TextInputDialog(
            title = "Rename",
            initialValue = renameTarget.name,
            confirmLabel = "Rename",
            onDismiss = onDismissRenameDialog,
            onConfirm = onConfirmRename
        )
    }

    // New folder dialog
    if (uiState.showNewFolderDialog) {
        TextInputDialog(
            title = "New folder",
            initialValue = "",
            placeholder = "Folder name",
            confirmLabel = "Create",
            onDismiss = onDismissNewFolder,
            onConfirm = onConfirmNewFolder
        )
    }
}

@Composable
private fun ExplorerHomeContent(
    cleanedCount: Int,
    pinnedFolders: List<PinnedFolder>,
    onOpenCleaned: () -> Unit,
    onOpenSafRoot: (PinnedFolder) -> Unit,
    onUnpinFolder: (PinnedFolder) -> Unit,
    onConnectFolder: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "Quick Access",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp)
            )
        }

        item {
            QuickFolderRow(
                icon = Icons.Rounded.Movie,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "Kryptic Dysmantle",
                subtitle = if (cleanedCount == 0) {
                    "Movies/Kryptic Dysmantle"
                } else {
                    "$cleanedCount file${if (cleanedCount == 1) "" else "s"} • Movies/Kryptic Dysmantle"
                },
                onClick = onOpenCleaned,
                trailing = {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                modifier = Modifier.testTag("explorer_cleaned_folder")
            )
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Folders",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onConnectFolder,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("explorer_add_folder_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreateNewFolder,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add folder")
                }
            }
        }

        if (pinnedFolders.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "No folders added",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Button(
                            onClick = onConnectFolder,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("explorer_connect_cta")
                        ) {
                            Text("Choose Folder", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            items(pinnedFolders, key = { it.treeUri.toString() }) { folder ->
                var menuOpen by remember { mutableStateOf(false) }
                QuickFolderRow(
                    icon = Icons.Rounded.Folder,
                    iconTint = MaterialTheme.colorScheme.secondary,
                    title = folder.displayName,
                    subtitle = "Connected folder",
                    onClick = { onOpenSafRoot(folder) },
                    trailing = {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Folder options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Remove shortcut") },
                                    onClick = {
                                        menuOpen = false
                                        onUnpinFolder(folder)
                                    }
                                )
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun QuickFolderRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            trailing()
        }
    }
}

@Composable
private fun SelectionTopBar(
    selectedCount: Int,
    onClear: () -> Unit,
    onSelectAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClear) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Exit selection",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
        Text(
            text = "$selectedCount selected",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onSelectAll) {
            Icon(
                imageVector = Icons.Rounded.SelectAll,
                contentDescription = "Select all",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
private fun BreadcrumbBar(
    location: ExplorerLocation,
    onOpenHome: () -> Unit,
    onNavigateToBreadcrumb: (Int) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenHome)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = "Explorer home",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        when (location) {
            ExplorerLocation.Cleaned -> {
                item {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                item {
                    Text(
                        text = "Kryptic Dysmantle",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                    )
                }
            }
            is ExplorerLocation.SafFolder -> {
                itemsIndexed(location.breadcrumbs) { idx, node ->
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                    val isLast = idx == location.breadcrumbs.lastIndex
                    Text(
                        text = node.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isLast) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isLast) { onNavigateToBreadcrumb(idx) }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    )
                }
            }
            ExplorerLocation.Home -> Unit
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerListRow(
    item: ExplorerItem,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val context = LocalContext.current
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(bgColor)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box {
            FileThumbnailBox(item = item, size = 48.dp)
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                if (item.isDirectory) {
                    append("Folder")
                } else {
                    append(Formatter.formatShortFileSize(context, item.sizeBytes))
                }
                if (item.lastModifiedMs > 0L) {
                    append(" • ")
                    append(
                        DateUtils.getRelativeTimeSpanString(
                            item.lastModifiedMs,
                            System.currentTimeMillis(),
                            DateUtils.MINUTE_IN_MILLIS
                        )
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!selectionMode) {
            IconButton(onClick = onMoreClick) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerGridTile(
    item: ExplorerItem,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        Color.Transparent
    }

    Column(
        modifier = Modifier
            .clip(MaterialTheme.shapes.medium)
            .background(bgColor)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            FileThumbnailBox(
                item = item,
                size = 112.dp,
                fillMax = true
            )
            if (selected || selectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.5f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Text(
            text = item.name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Thumbnail / file icon with ONLY the tiny subtle file-type micro-badge (e.g. MP4, JPG, PDF).
 * Zero metadata/AI/status badges.
 */
@Composable
private fun FileThumbnailBox(
    item: ExplorerItem,
    size: androidx.compose.ui.unit.Dp,
    fillMax: Boolean = false
) {
    val context = LocalContext.current
    var bitmap by remember(item.key) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.key) {
        if (item.isVideo || item.isImage) {
            bitmap = ExplorerRepository.loadThumbnail(context, item)
        }
    }

    val boxModifier = if (fillMax) {
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
    } else {
        Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
    }

    Box(
        modifier = boxModifier,
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val (icon, tint) = when (item.fileType) {
                ExplorerFileType.FOLDER -> Icons.Rounded.Folder to MaterialTheme.colorScheme.secondary
                ExplorerFileType.VIDEO -> Icons.Rounded.Movie to MaterialTheme.colorScheme.primary
                ExplorerFileType.IMAGE -> Icons.Rounded.Image to MaterialTheme.colorScheme.onSurfaceVariant
                ExplorerFileType.AUDIO -> Icons.Rounded.AudioFile to MaterialTheme.colorScheme.onSurfaceVariant
                ExplorerFileType.DOCUMENT -> Icons.Rounded.Description to MaterialTheme.colorScheme.onSurfaceVariant
                ExplorerFileType.ARCHIVE -> Icons.Rounded.Archive to MaterialTheme.colorScheme.onSurfaceVariant
                ExplorerFileType.APK -> Icons.Rounded.Android to MaterialTheme.colorScheme.onSurfaceVariant
                ExplorerFileType.OTHER -> Icons.Rounded.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(if (fillMax) 36.dp else 24.dp)
            )
        }

        // Tiny, subtle file-type micro-badge ONLY (no metadata/status clutter)
        if (!item.isDirectory && item.extensionBadge.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = item.extensionBadge,
                    style = KrypticMonoStyle.copy(
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp
                    ),
                    color = Color.White.copy(alpha = 0.92f)
                )
            }
        }
    }
}

@Composable
private fun SelectionActionButton(
    icon: ImageVector,
    label: String,
    accent: Boolean = false,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = when {
        destructive -> MaterialTheme.colorScheme.error
        accent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}

@Composable
private fun EmptyStateMessage(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            TextButton(
                onClick = onAction,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    initialValue: String,
    confirmLabel: String,
    placeholder: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                placeholder = if (placeholder.isNotBlank()) ({ Text(placeholder) }) else null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value) },
                enabled = value.isNotBlank(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
