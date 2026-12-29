package com.example.ui.components

import android.net.Uri
import android.os.Environment
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.search.CategoryTotals
import com.example.explorer.search.ExplorerCategory
import com.example.explorer.search.SearchFilter
import com.example.explorer.search.SearchRepository
import com.example.explorer.storage.DirectStorageHelper
import com.example.explorer.storage.DirectVolumeRoot
import com.example.explorer.ui.ExplorerFileThumb
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class EditorExplorerPickMode {
    NONE,
    CLIPS,
    AUDIO,
    SUBTITLES,
    EXPORT_FOLDER
}

private sealed interface InPickerLocation {
    data object Home : InPickerLocation
    data class Category(val category: ExplorerCategory, val title: String) : InPickerLocation
    data object SubtitlesAll : InPickerLocation
    data class Folder(val path: String, val rootPath: String, val rootLabel: String) : InPickerLocation
}

private data class QuickFolderShortcut(
    val label: String,
    val subtitle: String,
    val path: String,
    val rootPath: String,
    val icon: ImageVector
)

@Composable
fun KrypticEditorExplorerPickerDialog(
    mode: EditorExplorerPickMode,
    searchRepository: SearchRepository,
    categoryTotals: CategoryTotals,
    recentCarouselItems: List<ExplorerItem>,
    directVolumes: List<DirectVolumeRoot>,
    hasFullStorageAccess: Boolean,
    showHidden: Boolean,
    currentExportFolderPath: String?,
    onDismiss: () -> Unit,
    onPickClips: (List<Uri>) -> Unit,
    onPickAudio: (Uri) -> Unit,
    onPickSubtitle: (Uri) -> Unit,
    onSelectExportFolder: (String?) -> Unit,
    onOpenDevicePickerFallback: () -> Unit
) {
    if (mode == EditorExplorerPickMode.NONE) return

    val context = LocalContext.current
    val primaryVolume = remember(directVolumes) {
        directVolumes.firstOrNull { it.type == "INTERNAL" } ?: directVolumes.firstOrNull()
    }
    @Suppress("DEPRECATION")
    val fallbackRoot = remember(primaryVolume) {
        primaryVolume?.rootPath ?: Environment.getExternalStorageDirectory().absolutePath
    }

    var location by remember(mode) { mutableStateOf<InPickerLocation>(InPickerLocation.Home) }
    var searchQuery by remember(mode) { mutableStateOf("") }
    var isLoading by remember(mode) { mutableStateOf(false) }
    var activeItems by remember(mode) { mutableStateOf<List<ExplorerItem>>(emptyList()) }
    var homeRecentItems by remember(mode) { mutableStateOf<List<ExplorerItem>>(emptyList()) }
    var selectedClipUris by remember(mode) { mutableStateOf<List<Uri>>(emptyList()) }
    val selectedUriLookup = remember { mutableStateMapOf<String, Uri>() }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var folderRefreshTick by remember { mutableStateOf(0) }

    val quickFolders = remember(fallbackRoot, mode) {
        val movies = File(fallbackRoot, Environment.DIRECTORY_MOVIES)
        val kryptic = File(movies, "Kryptic Files")
        val downloads = File(fallbackRoot, Environment.DIRECTORY_DOWNLOADS)
        val music = File(fallbackRoot, Environment.DIRECTORY_MUSIC)
        val camera = File(fallbackRoot, "${Environment.DIRECTORY_DCIM}/Camera")
        val docs = File(fallbackRoot, Environment.DIRECTORY_DOCUMENTS)
        buildList {
            if (mode == EditorExplorerPickMode.EXPORT_FOLDER) {
                add(QuickFolderShortcut("Kryptic Files", "Movies/Kryptic Files (Default)", kryptic.absolutePath, fallbackRoot, Icons.Rounded.MovieCreation))
                add(QuickFolderShortcut("Movies", "Movies", movies.absolutePath, fallbackRoot, Icons.Rounded.Movie))
                add(QuickFolderShortcut("Downloads", "Downloads", downloads.absolutePath, fallbackRoot, Icons.Rounded.Download))
                add(QuickFolderShortcut("Camera", "DCIM/Camera", camera.absolutePath, fallbackRoot, Icons.Rounded.CameraAlt))
            } else if (mode == EditorExplorerPickMode.AUDIO) {
                add(QuickFolderShortcut("Music", "Music", music.absolutePath, fallbackRoot, Icons.Rounded.MusicNote))
                add(QuickFolderShortcut("Downloads", "Downloads", downloads.absolutePath, fallbackRoot, Icons.Rounded.Download))
                add(QuickFolderShortcut("Kryptic Files", "Movies/Kryptic Files", kryptic.absolutePath, fallbackRoot, Icons.Rounded.Folder))
            } else if (mode == EditorExplorerPickMode.SUBTITLES) {
                add(QuickFolderShortcut("Downloads", "Downloads", downloads.absolutePath, fallbackRoot, Icons.Rounded.Download))
                add(QuickFolderShortcut("Documents", "Documents", docs.absolutePath, fallbackRoot, Icons.Rounded.Description))
                add(QuickFolderShortcut("Kryptic Files", "Movies/Kryptic Files", kryptic.absolutePath, fallbackRoot, Icons.Rounded.Folder))
            } else {
                add(QuickFolderShortcut("Camera", "DCIM/Camera", camera.absolutePath, fallbackRoot, Icons.Rounded.CameraAlt))
                add(QuickFolderShortcut("Movies", "Movies", movies.absolutePath, fallbackRoot, Icons.Rounded.Movie))
                add(QuickFolderShortcut("Downloads", "Downloads", downloads.absolutePath, fallbackRoot, Icons.Rounded.Download))
                add(QuickFolderShortcut("Kryptic Files", "Movies/Kryptic Files", kryptic.absolutePath, fallbackRoot, Icons.Rounded.Folder))
            }
        }.filter { shortcut ->
            mode == EditorExplorerPickMode.EXPORT_FOLDER || File(shortcut.path).exists()
        }
    }

    fun matchesMode(item: ExplorerItem): Boolean {
        if (item.isDirectory) return true
        return when (mode) {
            EditorExplorerPickMode.CLIPS -> item.isVideo || item.isImage
            EditorExplorerPickMode.AUDIO -> item.fileType == ExplorerFileType.AUDIO
            EditorExplorerPickMode.SUBTITLES -> {
                val ext = ExplorerFormatters.extensionOf(item.name)
                ext == "srt" || ext == "vtt"
            }
            EditorExplorerPickMode.EXPORT_FOLDER -> false
            EditorExplorerPickMode.NONE -> false
        }
    }

    // Load Home recents tailored to the active pick mode
    LaunchedEffect(mode, recentCarouselItems, showHidden) {
        homeRecentItems = withContext(Dispatchers.IO) {
            val fromCarousel = recentCarouselItems.filter { !it.isDirectory && matchesMode(it) }
            val extra = when (mode) {
                EditorExplorerPickMode.CLIPS -> {
                    val vids = searchRepository.loadCategoryItems(ExplorerCategory.VIDEOS, showHidden)
                    val imgs = searchRepository.loadCategoryItems(ExplorerCategory.IMAGES, showHidden)
                    (vids + imgs).sortedByDescending { it.lastModifiedMs }
                }
                EditorExplorerPickMode.AUDIO -> {
                    searchRepository.loadCategoryItems(ExplorerCategory.AUDIO, showHidden)
                        .sortedByDescending { it.lastModifiedMs }
                }
                EditorExplorerPickMode.SUBTITLES -> {
                    val texts = searchRepository.loadCategoryItems(ExplorerCategory.TEXT, showHidden)
                    val docs = searchRepository.loadCategoryItems(ExplorerCategory.DOCUMENTS, showHidden)
                    val dls = searchRepository.loadCategoryItems(ExplorerCategory.DOWNLOADS, showHidden)
                    (texts + docs + dls)
                        .filter { matchesMode(it) }
                        .distinctBy { it.key }
                        .sortedByDescending { it.lastModifiedMs }
                }
                EditorExplorerPickMode.EXPORT_FOLDER,
                EditorExplorerPickMode.NONE -> emptyList()
            }
            (fromCarousel + extra)
                .distinctBy { it.key }
                .take(15)
        }
    }

    // Load active view items (search / category / folder)
    LaunchedEffect(mode, location, searchQuery, showHidden, folderRefreshTick) {
        val q = searchQuery.trim()
        if (q.isNotEmpty() && mode != EditorExplorerPickMode.EXPORT_FOLDER) {
            isLoading = true
            activeItems = withContext(Dispatchers.IO) {
                searchRepository.search(q, SearchFilter())
                    .filter { !it.isDirectory && matchesMode(it) }
                    .sortedByDescending { it.lastModifiedMs }
            }
            isLoading = false
            return@LaunchedEffect
        }

        when (val loc = location) {
            InPickerLocation.Home -> {
                activeItems = emptyList()
                isLoading = false
            }
            is InPickerLocation.Category -> {
                isLoading = true
                activeItems = withContext(Dispatchers.IO) {
                    val base = searchRepository.loadCategoryItems(loc.category, showHidden)
                    val filtered = if (mode == EditorExplorerPickMode.SUBTITLES && loc.category == ExplorerCategory.DOCUMENTS) {
                        val texts = searchRepository.loadCategoryItems(ExplorerCategory.TEXT, showHidden)
                        (texts + base).distinctBy { it.key }.filter { matchesMode(it) }
                    } else if (loc.category == ExplorerCategory.DOWNLOADS) {
                        base.filter { matchesMode(it) }
                    } else {
                        base.filter { matchesMode(it) }
                    }
                    filtered.sortedByDescending { it.lastModifiedMs }
                }
                isLoading = false
            }
            InPickerLocation.SubtitlesAll -> {
                isLoading = true
                activeItems = withContext(Dispatchers.IO) {
                    val all = searchRepository.search("", SearchFilter())
                    all.filter { !it.isDirectory && matchesMode(it) }
                        .sortedByDescending { it.lastModifiedMs }
                }
                isLoading = false
            }
            is InPickerLocation.Folder -> {
                isLoading = true
                activeItems = withContext(Dispatchers.IO) {
                    val loaded = DirectStorageHelper.listDirectory(loc.path).getOrDefault(emptyList())
                    loaded.filter { item ->
                        (showHidden || !item.name.startsWith(".")) &&
                            (item.isDirectory || (mode != EditorExplorerPickMode.EXPORT_FOLDER && matchesMode(item)))
                    }.sortedWith(
                        compareByDescending<ExplorerItem> { it.isDirectory }
                            .thenBy { if (it.isDirectory) it.name.lowercase(Locale.US) else "" }
                            .thenByDescending { if (it.isDirectory) 0L else it.lastModifiedMs }
                    )
                }
                isLoading = false
            }
        }
    }

    fun navigateUpInPicker(): Boolean {
        if (searchQuery.isNotEmpty()) {
            searchQuery = ""
            return true
        }
        return when (val loc = location) {
            InPickerLocation.Home -> false
            is InPickerLocation.Category, InPickerLocation.SubtitlesAll -> {
                location = InPickerLocation.Home
                true
            }
            is InPickerLocation.Folder -> {
                val cur = File(loc.path)
                val parent = cur.parentFile
                if (loc.path == loc.rootPath || parent == null || !parent.absolutePath.startsWith(loc.rootPath)) {
                    location = InPickerLocation.Home
                } else {
                    location = loc.copy(path = parent.absolutePath)
                }
                true
            }
        }
    }

    fun handleItemClick(item: ExplorerItem) {
        if (item.isDirectory) {
            val root = directVolumes.firstOrNull { item.documentId.startsWith(it.rootPath) }
            location = InPickerLocation.Folder(
                path = item.documentId,
                rootPath = root?.rootPath ?: fallbackRoot,
                rootLabel = root?.label ?: "Internal Storage"
            )
            return
        }
        when (mode) {
            EditorExplorerPickMode.CLIPS -> {
                val key = item.uri.toString()
                if (selectedUriLookup.containsKey(key)) {
                    selectedUriLookup.remove(key)
                    selectedClipUris = selectedClipUris.filterNot { it.toString() == key }
                } else {
                    selectedUriLookup[key] = item.uri
                    selectedClipUris = selectedClipUris + item.uri
                }
            }
            EditorExplorerPickMode.AUDIO -> onPickAudio(item.uri)
            EditorExplorerPickMode.SUBTITLES -> onPickSubtitle(item.uri)
            EditorExplorerPickMode.EXPORT_FOLDER,
            EditorExplorerPickMode.NONE -> Unit
        }
    }

    val title = when (mode) {
        EditorExplorerPickMode.CLIPS -> if (selectedClipUris.isEmpty()) "Import Media" else "${selectedClipUris.size} selected"
        EditorExplorerPickMode.AUDIO -> "Import Audio"
        EditorExplorerPickMode.SUBTITLES -> "Import Subtitles"
        EditorExplorerPickMode.EXPORT_FOLDER -> "Choose Export Folder"
        EditorExplorerPickMode.NONE -> ""
    }

    val subtitleText = when (val loc = location) {
        InPickerLocation.Home -> when (mode) {
            EditorExplorerPickMode.EXPORT_FOLDER -> currentExportFolderPath ?: "Movies/Kryptic Files (Default)"
            else -> "File Explorer Home"
        }
        is InPickerLocation.Category -> loc.title
        InPickerLocation.SubtitlesAll -> "Subtitles (.srt / .vtt)"
        is InPickerLocation.Folder -> {
            val rel = loc.path.removePrefix(loc.rootPath).trimStart('/')
            if (rel.isBlank()) loc.rootLabel else "${loc.rootLabel}/$rel"
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val fmt: (Long) -> String = { bytes ->
        if (bytes > 0L) Formatter.formatShortFileSize(context, bytes) else "0 B"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val dialogWindow = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        androidx.compose.runtime.SideEffect {
            dialogWindow?.setDimAmount(0.35f)
        }
        BackHandler {
            if (!navigateUpInPicker()) onDismiss()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.88f)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), RoundedCornerShape(24.dp))
                    .testTag("editor_explorer_picker_dialog")
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (!navigateUpInPicker()) onDismiss()
                        },
                        modifier = Modifier.testTag("editor_picker_back_or_close")
                    ) {
                        Icon(
                            imageVector = if (location != InPickerLocation.Home || searchQuery.isNotEmpty()) {
                                Icons.AutoMirrored.Rounded.ArrowBack
                            } else {
                                Icons.Rounded.Close
                            },
                            contentDescription = "Back or close"
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall,
                            color = primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (mode == EditorExplorerPickMode.EXPORT_FOLDER && location is InPickerLocation.Folder) {
                        IconButton(
                            onClick = { newFolderName = ""; showNewFolderDialog = true },
                            modifier = Modifier.testTag("editor_picker_new_folder")
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New folder", tint = primary)
                        }
                    }

                    if (location != InPickerLocation.Home || searchQuery.isNotEmpty()) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close picker")
                        }
                    }
                }

                // Search bar (for file pick modes)
                if (mode != EditorExplorerPickMode.EXPORT_FOLDER) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = {
                            val hint = when (mode) {
                                EditorExplorerPickMode.CLIPS -> "Search videos & photos…"
                                EditorExplorerPickMode.AUDIO -> "Search audio tracks…"
                                EditorExplorerPickMode.SUBTITLES -> "Search .srt / .vtt files…"
                                else -> "Search…"
                            }
                            Text(hint, style = MaterialTheme.typography.bodySmall)
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                }
                            }
                        } else null,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("editor_picker_search")
                    )
                }

                // Quick Explorer Home / Category / System Picker Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = location == InPickerLocation.Home && searchQuery.isBlank(),
                        onClick = {
                            searchQuery = ""
                            location = InPickerLocation.Home
                        },
                        leadingIcon = { Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = { Text("Home") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = primary
                        )
                    )

                    when (mode) {
                        EditorExplorerPickMode.CLIPS -> {
                            FilterChip(
                                selected = (location as? InPickerLocation.Category)?.category == ExplorerCategory.VIDEOS,
                                onClick = {
                                    searchQuery = ""
                                    location = InPickerLocation.Category(ExplorerCategory.VIDEOS, "Videos")
                                },
                                label = { Text("Videos") }
                            )
                            FilterChip(
                                selected = (location as? InPickerLocation.Category)?.category == ExplorerCategory.IMAGES,
                                onClick = {
                                    searchQuery = ""
                                    location = InPickerLocation.Category(ExplorerCategory.IMAGES, "Photos")
                                },
                                label = { Text("Photos") }
                            )
                            FilterChip(
                                selected = (location as? InPickerLocation.Category)?.category == ExplorerCategory.DOWNLOADS,
                                onClick = {
                                    searchQuery = ""
                                    location = InPickerLocation.Category(ExplorerCategory.DOWNLOADS, "Downloads")
                                },
                                label = { Text("Downloads") }
                            )
                        }
                        EditorExplorerPickMode.AUDIO -> {
                            FilterChip(
                                selected = (location as? InPickerLocation.Category)?.category == ExplorerCategory.AUDIO,
                                onClick = {
                                    searchQuery = ""
                                    location = InPickerLocation.Category(ExplorerCategory.AUDIO, "Audio")
                                },
                                label = { Text("Audio") }
                            )
                            FilterChip(
                                selected = (location as? InPickerLocation.Category)?.category == ExplorerCategory.DOWNLOADS,
                                onClick = {
                                    searchQuery = ""
                                    location = InPickerLocation.Category(ExplorerCategory.DOWNLOADS, "Downloads")
                                },
                                label = { Text("Downloads") }
                            )
                        }
                        EditorExplorerPickMode.SUBTITLES -> {
                            FilterChip(
                                selected = location == InPickerLocation.SubtitlesAll,
                                onClick = {
                                    searchQuery = ""
                                    location = InPickerLocation.SubtitlesAll
                                },
                                label = { Text("All Subtitles") }
                            )
                            FilterChip(
                                selected = (location as? InPickerLocation.Category)?.category == ExplorerCategory.DOCUMENTS,
                                onClick = {
                                    searchQuery = ""
                                    location = InPickerLocation.Category(ExplorerCategory.DOCUMENTS, "Documents")
                                },
                                label = { Text("Docs") }
                            )
                            FilterChip(
                                selected = (location as? InPickerLocation.Category)?.category == ExplorerCategory.DOWNLOADS,
                                onClick = {
                                    searchQuery = ""
                                    location = InPickerLocation.Category(ExplorerCategory.DOWNLOADS, "Downloads")
                                },
                                label = { Text("Downloads") }
                            )
                        }
                        EditorExplorerPickMode.EXPORT_FOLDER -> Unit
                        EditorExplorerPickMode.NONE -> Unit
                    }

                    if (hasFullStorageAccess) {
                        FilterChip(
                            selected = location is InPickerLocation.Folder,
                            onClick = {
                                searchQuery = ""
                                val startPath = if (mode == EditorExplorerPickMode.EXPORT_FOLDER) {
                                    val saved = currentExportFolderPath?.takeIf { File(it).isDirectory }
                                    saved ?: File(fallbackRoot, "${Environment.DIRECTORY_MOVIES}/Kryptic Files")
                                        .apply { if (!exists()) mkdirs() }
                                        .absolutePath
                                } else {
                                    fallbackRoot
                                }
                                location = InPickerLocation.Folder(
                                    path = startPath,
                                    rootPath = fallbackRoot,
                                    rootLabel = primaryVolume?.label ?: "Internal Storage"
                                )
                            },
                            label = { Text("Folders") }
                        )
                    }

                    if (mode != EditorExplorerPickMode.EXPORT_FOLDER) {
                        FilterChip(
                            selected = false,
                            onClick = onOpenDevicePickerFallback,
                            label = { Text("Device Picker") }
                        )
                    }
                }

                // Body
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        isLoading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = primary, strokeWidth = 3.dp)
                            }
                        }

                        location == InPickerLocation.Home && searchQuery.isBlank() -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Recents Carousel (Explorer Home Style)
                                if (mode != EditorExplorerPickMode.EXPORT_FOLDER && homeRecentItems.isNotEmpty()) {
                                    item {
                                        Text(
                                            text = if (mode == EditorExplorerPickMode.SUBTITLES) "Recent Subtitles" else "Recents",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    item {
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            items(homeRecentItems, key = { it.key }) { rec ->
                                                val isSelected = selectedUriLookup.containsKey(rec.uri.toString())
                                                Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier
                                                        .width(124.dp)
                                                        .height(148.dp)
                                                        .border(
                                                            width = if (isSelected) 2.dp else 0.dp,
                                                            color = if (isSelected) primary else Color.Transparent,
                                                            shape = RoundedCornerShape(16.dp)
                                                        )
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .clickable { handleItemClick(rec) }
                                                ) {
                                                    Box(modifier = Modifier.fillMaxSize()) {
                                                        ExplorerFileThumb(
                                                            item = rec,
                                                            cornerRadius = 16.dp,
                                                            showBadgeOverlay = false,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .background(
                                                                    Brush.verticalGradient(
                                                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)),
                                                                        startY = 120f
                                                                    )
                                                                )
                                                        )
                                                        if (mode == EditorExplorerPickMode.CLIPS) {
                                                            Icon(
                                                                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                                contentDescription = null,
                                                                tint = if (isSelected) primary else Color.White.copy(alpha = 0.85f),
                                                                modifier = Modifier
                                                                    .align(Alignment.TopEnd)
                                                                    .padding(8.dp)
                                                                    .size(20.dp)
                                                            )
                                                        }
                                                        Column(
                                                            modifier = Modifier
                                                                .align(Alignment.BottomStart)
                                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                                        ) {
                                                            Text(
                                                                text = rec.name,
                                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                                color = Color.White,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = fmt(rec.sizeBytes),
                                                                style = KrypticMonoStyle.copy(fontSize = 10.sp),
                                                                color = Color.White.copy(alpha = 0.78f),
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Categories Grid (Explorer Home Style)
                                if (mode != EditorExplorerPickMode.EXPORT_FOLDER) {
                                    item {
                                        Text(
                                            text = "Categories",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    item {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            when (mode) {
                                                EditorExplorerPickMode.CLIPS -> {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.Movie,
                                                            title = "Videos",
                                                            subtitle = fmt(categoryTotals.videosBytes),
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.VIDEOS, "Videos") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.Image,
                                                            title = "Images",
                                                            subtitle = fmt(categoryTotals.imagesBytes),
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.IMAGES, "Images") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.Download,
                                                            title = "Downloads",
                                                            subtitle = fmt(categoryTotals.downloadsBytes),
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.DOWNLOADS, "Downloads") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.CameraAlt,
                                                            title = "Camera",
                                                            subtitle = "Photos & Videos",
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.CAMERA, "Camera") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.Videocam,
                                                            title = "Screen Recs",
                                                            subtitle = "Recordings",
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.SCREEN_REC, "Screen Recordings") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.Folder,
                                                            title = "WhatsApp",
                                                            subtitle = "Shared media",
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.WHATSAPP, "WhatsApp Media") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                                EditorExplorerPickMode.AUDIO -> {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.MusicNote,
                                                            title = "Audio",
                                                            subtitle = fmt(categoryTotals.audioBytes),
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.AUDIO, "Audio") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.Download,
                                                            title = "Downloads",
                                                            subtitle = fmt(categoryTotals.downloadsBytes),
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.DOWNLOADS, "Downloads") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.AudioFile,
                                                            title = "WhatsApp Audio",
                                                            subtitle = "Voice & music",
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.WHATSAPP, "WhatsApp Audio") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.AudioFile,
                                                            title = "Telegram Audio",
                                                            subtitle = "Received tracks",
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.TELEGRAM, "Telegram Audio") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                                EditorExplorerPickMode.SUBTITLES -> {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.Subtitles,
                                                            title = "All Subtitles",
                                                            subtitle = ".srt & .vtt",
                                                            onClick = { location = InPickerLocation.SubtitlesAll },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.Description,
                                                            title = "Documents",
                                                            subtitle = fmt(categoryTotals.documentsBytes),
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.DOCUMENTS, "Documents") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.Download,
                                                            title = "Downloads",
                                                            subtitle = fmt(categoryTotals.downloadsBytes),
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.DOWNLOADS, "Downloads") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        PickerCategoryCard(
                                                            icon = Icons.Rounded.Folder,
                                                            title = "WhatsApp Docs",
                                                            subtitle = "Shared captions",
                                                            onClick = { location = InPickerLocation.Category(ExplorerCategory.WHATSAPP, "WhatsApp") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                                else -> Unit
                                            }
                                        }
                                    }
                                }

                                // Quick Folders & Storage Volumes (Explorer Home Style)
                                if (hasFullStorageAccess) {
                                    if (quickFolders.isNotEmpty()) {
                                        item {
                                            Text(
                                                text = if (mode == EditorExplorerPickMode.EXPORT_FOLDER) "Save Destinations" else "Quick Folders",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        items(quickFolders, key = { it.path }) { shortcut ->
                                            val isSelectedExport = mode == EditorExplorerPickMode.EXPORT_FOLDER &&
                                                (currentExportFolderPath == shortcut.path ||
                                                    (currentExportFolderPath == null && shortcut.subtitle.contains("Default")))
                                            Surface(
                                                color = if (isSelectedExport) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .border(
                                                        width = if (isSelectedExport) 1.dp else 0.dp,
                                                        color = if (isSelectedExport) primary.copy(alpha = 0.6f) else Color.Transparent,
                                                        shape = RoundedCornerShape(14.dp)
                                                    )
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable {
                                                        if (mode == EditorExplorerPickMode.EXPORT_FOLDER) {
                                                            File(shortcut.path).mkdirs()
                                                            location = InPickerLocation.Folder(
                                                                path = shortcut.path,
                                                                rootPath = shortcut.rootPath,
                                                                rootLabel = primaryVolume?.label ?: "Internal Storage"
                                                            )
                                                        } else {
                                                            location = InPickerLocation.Folder(
                                                                path = shortcut.path,
                                                                rootPath = shortcut.rootPath,
                                                                rootLabel = primaryVolume?.label ?: "Internal Storage"
                                                            )
                                                        }
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = shortcut.icon,
                                                        contentDescription = null,
                                                        tint = primary,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = shortcut.label,
                                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = shortcut.subtitle,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    if (mode == EditorExplorerPickMode.EXPORT_FOLDER) {
                                                        TextButton(onClick = {
                                                            File(shortcut.path).mkdirs()
                                                            onSelectExportFolder(shortcut.path)
                                                        }) {
                                                            Text("Select")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (directVolumes.isNotEmpty()) {
                                        item {
                                            Text(
                                                text = "Storage",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        items(directVolumes, key = { it.rootPath }) { vol ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable {
                                                        location = InPickerLocation.Folder(
                                                            path = vol.rootPath,
                                                            rootPath = vol.rootPath,
                                                            rootLabel = vol.label
                                                        )
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Storage,
                                                        contentDescription = null,
                                                        tint = primary,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = vol.label,
                                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        if (vol.totalBytes > 0L) {
                                                            Text(
                                                                text = "${fmt(vol.availableBytes)} free of ${fmt(vol.totalBytes)}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        activeItems.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = when {
                                            searchQuery.isNotBlank() -> "No matching files"
                                            mode == EditorExplorerPickMode.EXPORT_FOLDER -> "No subfolders here"
                                            mode == EditorExplorerPickMode.SUBTITLES -> "No .srt or .vtt files found here"
                                            else -> "Nothing found here"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        mode == EditorExplorerPickMode.CLIPS && location is InPickerLocation.Category -> {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 104.dp),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                gridItems(activeItems, key = { it.key }) { item ->
                                    val isSelected = selectedUriLookup.containsKey(item.uri.toString())
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.88f)
                                            .border(
                                                width = if (isSelected) 2.dp else 0.dp,
                                                color = if (isSelected) primary else Color.Transparent,
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { handleItemClick(item) }
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            ExplorerFileThumb(
                                                item = item,
                                                cornerRadius = 14.dp,
                                                showBadgeOverlay = true,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                                                            startY = 120f
                                                        )
                                                    )
                                            )
                                            Icon(
                                                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (isSelected) primary else Color.White.copy(alpha = 0.85f),
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .size(20.dp)
                                            )
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                items(activeItems, key = { it.key }) { item ->
                                    val isSelected = !item.isDirectory && selectedUriLookup.containsKey(item.uri.toString())
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSelected) primary.copy(alpha = 0.14f) else Color.Transparent)
                                            .clickable { handleItemClick(item) }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (item.isDirectory) {
                                            Icon(
                                                imageVector = Icons.Rounded.Folder,
                                                contentDescription = null,
                                                tint = primary,
                                                modifier = Modifier.size(34.dp)
                                            )
                                        } else {
                                            ExplorerFileThumb(
                                                item = item,
                                                cornerRadius = 8.dp,
                                                showBadgeOverlay = true,
                                                modifier = Modifier.size(40.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val meta = buildList {
                                                if (!item.isDirectory) add(fmt(item.sizeBytes))
                                                if (item.folderPath.isNotBlank()) add(item.folderPath)
                                            }.joinToString(" · ")
                                            if (meta.isNotBlank()) {
                                                Text(
                                                    text = meta,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (mode == EditorExplorerPickMode.CLIPS && !item.isDirectory) {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (isSelected) primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Sticky Bottom Action Bar (for Multi-select Clips or Export Folder)
                if (mode == EditorExplorerPickMode.CLIPS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedClipUris.isNotEmpty()) {
                            TextButton(onClick = {
                                selectedUriLookup.clear()
                                selectedClipUris = emptyList()
                            }) {
                                Text("Clear")
                            }
                        } else {
                            TextButton(onClick = onDismiss) {
                                Text("Cancel")
                            }
                        }
                        Button(
                            enabled = selectedClipUris.isNotEmpty(),
                            onClick = { onPickClips(selectedClipUris) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("editor_picker_confirm_clips")
                        ) {
                            Text(
                                text = when (selectedClipUris.size) {
                                    0 -> "Select clips"
                                    1 -> "Add 1 clip"
                                    else -> "Add ${selectedClipUris.size} clips"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else if (mode == EditorExplorerPickMode.EXPORT_FOLDER) {
                    val activeFolderPath = (location as? InPickerLocation.Folder)?.path
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { onSelectExportFolder(null) },
                            modifier = Modifier.testTag("editor_picker_reset_export_folder")
                        ) {
                            Text("Default")
                        }
                        Button(
                            enabled = !activeFolderPath.isNullOrBlank(),
                            onClick = { onSelectExportFolder(activeFolderPath) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("editor_picker_confirm_export_folder")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Use this folder", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        }
    }

    if (showNewFolderDialog) {
        val targetFolder = (location as? InPickerLocation.Folder)
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("New folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    placeholder = { Text("Folder name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newFolderName.isNotBlank() && targetFolder != null,
                    onClick = {
                        val parent = targetFolder ?: return@TextButton
                        val created = DirectStorageHelper.createFolder(parent.path, newFolderName).getOrNull()
                        if (created != null) {
                            location = parent.copy(path = created.absolutePath)
                            folderRefreshTick++
                        }
                        showNewFolderDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PickerCategoryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
