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
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ExplorerRepository
import com.example.explorer.ui.DeleteChoiceDialog
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerLocation
import com.example.model.ExplorerSortField
import com.example.model.ExplorerSourceKind
import com.example.model.ExplorerUiState
import com.example.model.ExplorerViewMode
import com.example.model.PinnedFolder
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.search.CategoryTotals
import com.example.explorer.search.ExplorerCategory
import com.example.explorer.storage.ConflictResolution
import com.example.explorer.storage.DirectVolumeRoot
import com.example.explorer.storage.FileClipboard
import com.example.explorer.storage.FileProperties
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Transform
import com.example.explorer.ui.ExplorerFileThumb
import com.example.explorer.ui.ExplorerSubRoute
import com.example.explorer.ui.SelectionOverflowTopBar
import com.example.explorer.ui.dragSelectGridOnLongPress
import com.example.explorer.ui.dragSelectOnLongPress
import com.example.explorer.ui.subfolderTabLabel
import com.example.ui.ExplorerDashboardCounts
import com.example.ui.components.AmbientObsidianBackdrop
import com.example.ui.components.KrypticTabHeader
import com.example.ui.theme.KrypticMonoStyle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked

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
    hasFullStorageAccess: Boolean = false,
    directVolumes: List<DirectVolumeRoot> = emptyList(),
    categoryTotals: CategoryTotals = CategoryTotals(),
    counts: ExplorerDashboardCounts = ExplorerDashboardCounts(),
    clipboard: FileClipboard? = null,
    isPasting: Boolean = false,
    propertiesTarget: FileProperties? = null,
    showNewTextFileDialog: Boolean = false,
    onOpenSubRoute: (ExplorerSubRoute) -> Unit = {},
    onRequestFullStorageAccess: () -> Unit = {},
    onOpenDirectRoot: (DirectVolumeRoot) -> Unit = {},
    onCopyItems: (List<ExplorerItem>) -> Unit = {},
    onCutItems: (List<ExplorerItem>) -> Unit = {},
    onPasteClipboard: (ConflictResolution) -> Unit = {},
    onClearClipboard: () -> Unit = {},
    onDuplicateItem: (ExplorerItem) -> Unit = {},
    onMoveToTrash: (List<ExplorerItem>) -> Unit = {},
    onConfirmMovePendingToTrash: () -> Unit = {},
    onCreateArchiveFromItems: (List<ExplorerItem>) -> Unit = {},
    onShowProperties: (ExplorerItem) -> Unit = {},
    onDismissProperties: () -> Unit = {},
    onOpenExternally: (ExplorerItem) -> Unit = {},
    onOpenNewTextFile: () -> Unit = {},
    onDismissNewTextFile: () -> Unit = {},
    onConfirmNewTextFile: (String) -> Unit = {},
    recentCarouselItems: List<ExplorerItem> = emptyList(),
    onOpenRecentMenu: (ExplorerItem) -> Unit = {},
    hideSafeFolder: Boolean = false,
    onToggleHideSafeFolder: (Boolean) -> Unit = {},
    homeListState: LazyListState = rememberLazyListState(),
    folderListState: LazyListState = rememberLazyListState(),
    folderGridState: LazyGridState = rememberLazyGridState(),
    onSetSelectedKeys: (Set<String>) -> Unit = {},
    onImagesToPdf: ((List<ExplorerItem>) -> Unit)? = null,
    onMergePdfs: ((List<ExplorerItem>) -> Unit)? = null,
    onBatchConvertImages: ((List<ExplorerItem>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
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
                    val allSelected = displayedItems.isNotEmpty() && uiState.selectedKeys.size >= displayedItems.size
                    val singleItem = uiState.selectedItems.singleOrNull()
                    val singleWritable = singleItem?.takeIf {
                        it.sourceKind == ExplorerSourceKind.SAF || it.sourceKind == ExplorerSourceKind.DIRECT
                    }
                    SelectionOverflowTopBar(
                        selectedCount = uiState.selectedKeys.size,
                        allSelected = allSelected,
                        singleSelectedItem = singleItem,
                        onClose = onClearSelection,
                        onSelectAllToggle = {
                            if (allSelected) onClearSelection() else onSelectAll()
                        },
                        onMoveTo = { onCutItems(uiState.selectedItems) },
                        onCopyTo = { onCopyItems(uiState.selectedItems) },
                        onCompress = {
                            val targets = uiState.selectedItems
                            onClearSelection()
                            onCreateArchiveFromItems(targets)
                        },
                        onRename = singleWritable?.let { w -> { onRequestRename(w) } },
                        onDeletePermanently = onRequestDeleteSelected,
                        onInfo = singleItem?.let { s -> { onClearSelection(); onShowProperties(s) } }
                    )
                } else if (uiState.location == ExplorerLocation.Home) {
                    if (hasFullStorageAccess) {
                        KrypticTabHeader(
                            title = stringResource(id = R.string.nav_explorer),
                            actions = {
                                IconButton(
                                    onClick = { onOpenSubRoute(ExplorerSubRoute.Search) },
                                    modifier = Modifier.testTag("explorer_global_search_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Search all files",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                                IconButton(
                                    onClick = { onOpenSubRoute(ExplorerSubRoute.ToolsHub) },
                                    modifier = Modifier.testTag("explorer_tools_hub_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = "Explorer tools",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        )
                    } else {
                        KrypticTabHeader(title = stringResource(id = R.string.nav_explorer))
                    }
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
                                ExplorerLocation.Cleaned -> "Kryptic Files"
                                is ExplorerLocation.DirectFolder -> loc.breadcrumbs.lastOrNull()?.label ?: loc.rootName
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
                                onClick = onOpenNewTextFile,
                                modifier = Modifier.testTag("explorer_new_text_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NoteAdd,
                                    contentDescription = "New text file",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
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

                // Persistent Clipboard Paste Bar when Copy/Cut is active inside a SAF folder
                if (clipboard != null && uiState.canCreateFolderHere) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(
                                text = "${clipboard.items.size} ${clipboard.mode.name.lowercase()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(enabled = !isPasting, onClick = { onPasteClipboard(ConflictResolution.KEEP_BOTH) }) {
                                Text("Paste")
                            }
                            TextButton(enabled = !isPasting, onClick = { onPasteClipboard(ConflictResolution.REPLACE) }) {
                                Text("Replace")
                            }
                            IconButton(onClick = onClearClipboard) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cancel clipboard", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Main Content
                Box(modifier = Modifier.weight(1f)) {
                    when (uiState.location) {
                        ExplorerLocation.Home -> {
                            ExplorerHomeContent(
                                listState = homeListState,
                                hasFullStorageAccess = hasFullStorageAccess,
                                hideSafeFolder = hideSafeFolder,
                                onToggleHideSafeFolder = onToggleHideSafeFolder,
                                cleanedCount = uiState.cleanedCount,
                                directVolumes = directVolumes,
                                categoryTotals = categoryTotals,
                                counts = counts,
                                recentCarouselItems = recentCarouselItems,
                                onOpenItem = onOpenItem,
                                onOpenRecentMenu = onOpenRecentMenu,
                                onRequestFullStorageAccess = onRequestFullStorageAccess,
                                onOpenDirectRoot = onOpenDirectRoot,
                                onOpenCleaned = onOpenCleaned,
                                onOpenSubRoute = onOpenSubRoute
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
                                        actionLabel = if (!hasFullStorageAccess) "Allow access" else null,
                                        onAction = if (!hasFullStorageAccess) onRequestFullStorageAccess else null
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
                                    val visibleKeys = remember(displayedItems) { displayedItems.map { it.key } }
                                    LazyColumn(
                                        state = folderListState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .dragSelectOnLongPress(
                                                listState = folderListState,
                                                itemKeysByIndex = visibleKeys,
                                                selectedKeys = uiState.selectedKeys,
                                                onSelectionChange = onSetSelectedKeys,
                                                haptics = haptics
                                            ),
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
                                    val visibleKeys = remember(displayedItems) { displayedItems.map { it.key } }
                                    LazyVerticalGrid(
                                        state = folderGridState,
                                        columns = GridCells.Adaptive(minSize = 108.dp),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .dragSelectGridOnLongPress(
                                                gridState = folderGridState,
                                                itemKeysByIndex = visibleKeys,
                                                selectedKeys = uiState.selectedKeys,
                                                onSelectionChange = onSetSelectedKeys,
                                                haptics = haptics
                                            ),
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
                        val singleWritable = uiState.selectedItems.singleOrNull()
                            ?.takeIf {
                                it.sourceKind == ExplorerSourceKind.SAF || it.sourceKind == ExplorerSourceKind.DIRECT
                            }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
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
                                SelectionActionButton(
                                    icon = Icons.Rounded.ContentCopy,
                                    label = "Copy",
                                    onClick = { onCopyItems(uiState.selectedItems) }
                                )
                                SelectionActionButton(
                                    icon = Icons.Rounded.ContentCut,
                                    label = "Cut",
                                    onClick = { onCutItems(uiState.selectedItems) }
                                )
                                if (allFiles.isNotEmpty()) {
                                    val selectedImages = allFiles.filter { it.isImage }
                                    val selectedPdfs = allFiles.filter {
                                        it.name.endsWith(".pdf", ignoreCase = true) || it.mimeType == "application/pdf"
                                    }
                                    if (selectedImages.isNotEmpty() && selectedImages.size == allFiles.size && onImagesToPdf != null) {
                                        SelectionActionButton(
                                            icon = Icons.Rounded.PictureAsPdf,
                                            label = "To PDF",
                                            accent = true,
                                            onClick = {
                                                onClearSelection()
                                                onImagesToPdf(selectedImages)
                                            }
                                        )
                                    }
                                    if (selectedImages.size >= 2 && selectedImages.size == allFiles.size && onBatchConvertImages != null) {
                                        SelectionActionButton(
                                            icon = Icons.Rounded.Transform,
                                            label = "Convert",
                                            accent = true,
                                            onClick = {
                                                onClearSelection()
                                                onBatchConvertImages(selectedImages)
                                            }
                                        )
                                    }
                                    if (selectedPdfs.size >= 2 && selectedPdfs.size == allFiles.size && onMergePdfs != null) {
                                        SelectionActionButton(
                                            icon = Icons.Rounded.PictureAsPdf,
                                            label = "Merge PDF",
                                            accent = true,
                                            onClick = {
                                                onClearSelection()
                                                onMergePdfs(selectedPdfs)
                                            }
                                        )
                                    }
                                    SelectionActionButton(
                                        icon = Icons.Rounded.Archive,
                                        label = "Zip",
                                        onClick = {
                                            val targets = allFiles
                                            onClearSelection()
                                            onCreateArchiveFromItems(targets)
                                        }
                                    )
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
                                if (singleWritable != null) {
                                    SelectionActionButton(
                                        icon = Icons.Rounded.DriveFileRenameOutline,
                                        label = "Rename",
                                        onClick = { onRequestRename(singleWritable) }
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
                    SheetActionRow(Icons.AutoMirrored.Rounded.OpenInNew, "Open with external app") {
                        onDismissItemActions()
                        onOpenExternally(target)
                    }
                    SheetActionRow(Icons.Rounded.Archive, "Compress to archive") {
                        onDismissItemActions()
                        onCreateArchiveFromItems(listOf(target))
                    }
                }

                SheetActionRow(Icons.Rounded.ContentCopy, "Copy") {
                    onCopyItems(listOf(target))
                }
                SheetActionRow(Icons.Rounded.ContentCut, "Cut / Move") {
                    onCutItems(listOf(target))
                }
                val isWritable = target.sourceKind == ExplorerSourceKind.SAF ||
                    target.sourceKind == ExplorerSourceKind.DIRECT
                if (isWritable && !target.isDirectory) {
                    SheetActionRow(Icons.Rounded.FileCopy, "Duplicate") {
                        onDuplicateItem(target)
                    }
                }
                if (isWritable) {
                    SheetActionRow(Icons.Rounded.DriveFileRenameOutline, "Rename") {
                        onRequestRename(target)
                    }
                }
                SheetActionRow(Icons.Rounded.Info, "Properties") {
                    onShowProperties(target)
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

    // Unified Delete choice dialog (Move to Trash or Delete permanently)
    if (uiState.showDeleteDialog && uiState.pendingDeleteItems.isNotEmpty()) {
        val count = uiState.pendingDeleteItems.size
        DeleteChoiceDialog(
            title = if (count == 1) "Delete \"${uiState.pendingDeleteItems.first().name}\"?" else "Delete $count items?",
            message = "Choose whether to move selected item(s) to Trash or permanently delete them from storage.",
            onDismiss = onDismissDeleteDialog,
            onMoveToTrash = onConfirmMovePendingToTrash,
            onDeletePermanently = onConfirmDeleteSaf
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

    // New text file dialog
    if (showNewTextFileDialog) {
        TextInputDialog(
            title = "New text file",
            initialValue = "notes.txt",
            placeholder = "filename.txt",
            confirmLabel = "Create",
            onDismiss = onDismissNewTextFile,
            onConfirm = onConfirmNewTextFile
        )
    }

    // File properties dialog
    propertiesTarget?.let { props ->
        AlertDialog(
            onDismissRequest = onDismissProperties,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text(props.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Type: ${if (props.isDirectory) "Folder (${props.childCount} items)" else props.mimeType}", style = MaterialTheme.typography.bodySmall)
                    Text("Size: ${ExplorerFormatters.formatSize(context, props.sizeBytes)}", style = KrypticMonoStyle)
                    Text("Modified: ${ExplorerFormatters.formatFullDate(props.lastModifiedMs)}", style = MaterialTheme.typography.bodySmall)
                    Text("Source: ${props.sourceKind.name} (${if (props.isWritable) "writable" else "read-only"})", style = MaterialTheme.typography.bodySmall)
                    Text("Path: ${props.path}", style = KrypticMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissProperties) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ExplorerHomeContent(
    listState: LazyListState,
    hasFullStorageAccess: Boolean,
    hideSafeFolder: Boolean,
    onToggleHideSafeFolder: (Boolean) -> Unit,
    cleanedCount: Int,
    directVolumes: List<DirectVolumeRoot>,
    categoryTotals: CategoryTotals,
    counts: ExplorerDashboardCounts,
    recentCarouselItems: List<ExplorerItem>,
    onOpenItem: (ExplorerItem) -> Unit,
    onOpenRecentMenu: (ExplorerItem) -> Unit,
    onRequestFullStorageAccess: () -> Unit,
    onOpenDirectRoot: (DirectVolumeRoot) -> Unit,
    onOpenCleaned: () -> Unit,
    onOpenSubRoute: (ExplorerSubRoute) -> Unit
) {
    val context = LocalContext.current
    var collectionsMenuOpen by remember { mutableStateOf(false) }

    val fmt: (Long) -> String = { bytes ->
        if (bytes > 0L) ExplorerFormatters.formatSize(context, bytes) else "0 B"
    }

    if (!hasFullStorageAccess) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Allow storage access",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Grant All files access to browse, search, edit, and manage device storage.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onRequestFullStorageAccess,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("explorer_grant_full_access_cta")
                    ) {
                        Text("Allow Access", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Recents horizontal carousel (matches reference 204137)
        if (recentCarouselItems.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionTitle("Recents")
                    TextButton(
                        onClick = { onOpenSubRoute(ExplorerSubRoute.Recents) },
                        modifier = Modifier.testTag("home_recents_see_all")
                    ) {
                        Text("See all", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    items(recentCarouselItems, key = { it.key }) { rec ->
                        Surface(
                            modifier = Modifier
                                .width(152.dp)
                                .height(198.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onOpenItem(rec) },
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                ExplorerFileThumb(
                                    item = rec,
                                    cornerRadius = 18.dp,
                                    showBadgeOverlay = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                                                startY = 220f
                                            )
                                        )
                                )
                                IconButton(
                                    onClick = { onOpenRecentMenu(rec) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.45f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = "File actions",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = rec.name,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = subfolderTabLabel(rec),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Categories (2-column grid matching reference)
        item {
            SectionTitle("Categories")
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeGridCard(
                        icon = Icons.Rounded.Download,
                        title = "Downloads",
                        subtitle = fmt(categoryTotals.downloadsBytes),
                        onClick = { onOpenSubRoute(ExplorerSubRoute.Category(ExplorerCategory.DOWNLOADS)) },
                        modifier = Modifier.weight(1f).testTag("cat_downloads")
                    )
                    HomeGridCard(
                        icon = Icons.Rounded.Image,
                        title = "Images",
                        subtitle = fmt(categoryTotals.imagesBytes),
                        onClick = { onOpenSubRoute(ExplorerSubRoute.Category(ExplorerCategory.IMAGES)) },
                        modifier = Modifier.weight(1f).testTag("cat_images")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeGridCard(
                        icon = Icons.Rounded.Movie,
                        title = "Videos",
                        subtitle = fmt(categoryTotals.videosBytes),
                        onClick = { onOpenSubRoute(ExplorerSubRoute.Category(ExplorerCategory.VIDEOS)) },
                        modifier = Modifier.weight(1f).testTag("cat_videos")
                    )
                    HomeGridCard(
                        icon = Icons.Rounded.MusicNote,
                        title = "Audio",
                        subtitle = fmt(categoryTotals.audioBytes),
                        onClick = { onOpenSubRoute(ExplorerSubRoute.Category(ExplorerCategory.AUDIO)) },
                        modifier = Modifier.weight(1f).testTag("cat_audio")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeGridCard(
                        icon = Icons.Rounded.Description,
                        title = "Documents",
                        subtitle = fmt(categoryTotals.documentsBytes),
                        onClick = { onOpenSubRoute(ExplorerSubRoute.Category(ExplorerCategory.DOCUMENTS)) },
                        modifier = Modifier.weight(1f).testTag("cat_documents")
                    )
                    HomeGridCard(
                        icon = Icons.Rounded.Android,
                        title = "Apps",
                        subtitle = fmt(categoryTotals.appsBytes),
                        onClick = { onOpenSubRoute(ExplorerSubRoute.Category(ExplorerCategory.APKS)) },
                        modifier = Modifier.weight(1f).testTag("cat_apps")
                    )
                }
            }
        }

        // Collections (zero favorites / bookmarks)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionTitle("Collections")
                Box {
                    IconButton(
                        onClick = { collectionsMenuOpen = true },
                        modifier = Modifier.testTag("explorer_collections_menu")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More tools",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = collectionsMenuOpen,
                        onDismissRequest = { collectionsMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (hideSafeFolder) "Show Safe folder" else "Hide Safe folder") },
                            onClick = {
                                collectionsMenuOpen = false
                                onToggleHideSafeFolder(!hideSafeFolder)
                            },
                            modifier = Modifier.testTag("collections_toggle_safe_folder")
                        )
                    }
                }
            }
        }
        item {
            val collectionCards: List<@Composable (Modifier) -> Unit> = buildList {
                add { mod ->
                    HomeGridCard(
                        icon = Icons.Rounded.Shield,
                        title = "Dismantled",
                        subtitle = if (cleanedCount == 0) "Tab 3 output" else "$cleanedCount files",
                        onClick = onOpenCleaned,
                        modifier = mod.testTag("explorer_cleaned_folder")
                    )
                }
                if (!hideSafeFolder) {
                    add { mod ->
                        HomeGridCard(
                            icon = Icons.Rounded.Lock,
                            title = "Safe folder",
                            subtitle = if (counts.vault > 0) "${counts.vault} locked" else null,
                            onClick = { onOpenSubRoute(ExplorerSubRoute.Vault) },
                            modifier = mod.testTag("collection_vault")
                        )
                    }
                }
                add { mod ->
                    HomeGridCard(
                        icon = Icons.Rounded.Schedule,
                        title = "Recent",
                        subtitle = if (counts.recents > 0) "${counts.recents} files" else null,
                        onClick = { onOpenSubRoute(ExplorerSubRoute.Recents) },
                        modifier = mod.testTag("collection_recent")
                    )
                }
                add { mod ->
                    HomeGridCard(
                        icon = Icons.Rounded.DeleteOutline,
                        title = "Trash",
                        subtitle = if (counts.trash > 0) "${counts.trash} items" else null,
                        onClick = { onOpenSubRoute(ExplorerSubRoute.Trash) },
                        modifier = mod.testTag("collection_trash")
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                collectionCards.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair[0](Modifier.weight(1f))
                        if (pair.size > 1) {
                            pair[1](Modifier.weight(1f))
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // All storage (2-column grid matching reference)
        item {
            Box(modifier = Modifier.padding(top = 6.dp)) {
                SectionTitle("All storage")
            }
        }
        item {
            val storageCards: List<@Composable (Modifier) -> Unit> = buildList {
                directVolumes.forEach { vol ->
                    add { mod ->
                        val icon = when (vol.type) {
                            "USB_OTG" -> Icons.Rounded.Usb
                            "SD_CARD" -> Icons.Rounded.SdStorage
                            else -> Icons.Rounded.Smartphone
                        }
                        val sub = if (vol.totalBytes > 0L) {
                            "${ExplorerFormatters.formatSize(context, vol.availableBytes)} free"
                        } else null
                        HomeGridCard(
                            icon = icon,
                            title = if (vol.type == "INTERNAL") "Internal storage" else vol.label,
                            subtitle = sub,
                            onClick = {
                                if (hasFullStorageAccess) {
                                    onOpenDirectRoot(vol)
                                } else {
                                    onRequestFullStorageAccess()
                                }
                            },
                            modifier = mod.testTag("storage_${vol.id}")
                        )
                    }
                }
                add { mod ->
                    HomeGridCard(
                        icon = Icons.Rounded.Storage,
                        title = "Other storage",
                        subtitle = "Wi-Fi · FTP · SMB",
                        onClick = { onOpenSubRoute(ExplorerSubRoute.Transfer) },
                        modifier = mod.testTag("storage_other")
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                storageCards.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair[0](Modifier.weight(1f))
                        if (pair.size > 1) {
                            pair[1](Modifier.weight(1f))
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
    )
}

@Composable
private fun HomeGridCard(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(78.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
                        text = "Kryptic Files",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                    )
                }
            }
            is ExplorerLocation.DirectFolder -> {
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

        if (selectionMode) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Not selected",
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(22.dp)
            )
        } else {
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
