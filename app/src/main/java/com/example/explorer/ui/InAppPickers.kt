package com.example.explorer.ui

import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.explorer.core.ExplorerFormatters
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerSourceKind
import java.io.File

private object PickerFolderHistory {
    var lastFileDir: File? = null
}

fun defaultStorageRoot(): File {
    @Suppress("DEPRECATION")
    return Environment.getExternalStorageDirectory()
}

private fun quickPickerLocations(root: File): List<Pair<String, File>> {
    val candidates = listOf(
        "Storage" to root,
        "Camera" to File(root, "${Environment.DIRECTORY_DCIM}/Camera"),
        "Movies" to File(root, Environment.DIRECTORY_MOVIES),
        "Downloads" to File(root, Environment.DIRECTORY_DOWNLOADS),
        "Music" to File(root, Environment.DIRECTORY_MUSIC)
    )
    return candidates.filter { (_, dir) -> dir.exists() && dir.isDirectory }
}

private fun File.toPickerItem(): ExplorerItem {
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

private fun friendlyFolderPath(dir: File): String {
    val root = defaultStorageRoot().absolutePath
    val abs = dir.absolutePath
    return when {
        abs == root -> "Internal storage"
        abs.startsWith("$root/") -> abs.removePrefix("$root/")
        else -> dir.name.ifBlank { abs }
    }
}

@Composable
private fun PickerQuickLocationRow(
    rootDir: File,
    currentDir: File,
    onSelectDir: (File) -> Unit
) {
    val shortcuts = remember(rootDir) { quickPickerLocations(rootDir) }
    if (shortcuts.size <= 1) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        shortcuts.forEach { (label, dir) ->
            val selected = currentDir.absolutePath == dir.absolutePath
            FilterChip(
                selected = selected,
                onClick = { onSelectDir(dir) },
                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    }
}

/**
 * In-app folder browser dialog used by the Photo Editor and Video Exporter so users always choose
 * and see the exact save folder without leaving Kryptic Files.
 */
@Composable
fun InAppFolderPickerDialog(
    title: String = "Save to folder",
    initialDir: File,
    confirmLabel: String = "Save here",
    onDismiss: () -> Unit,
    onSelectFolder: (File) -> Unit
) {
    val rootDir = remember { defaultStorageRoot() }
    var currentDir by remember(initialDir) {
        mutableStateOf(
            if (initialDir.exists() && initialDir.isDirectory && initialDir.canWrite()) initialDir
            else rootDir
        )
    }
    var refreshTick by remember { mutableStateOf(0) }
    var showNewFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    val folders = remember(currentDir, refreshTick) {
        runCatching {
            currentDir.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name.lowercase() }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    val canGoUp = currentDir.absolutePath != rootDir.absolutePath && currentDir.parentFile != null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.76f)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (canGoUp) {
                            currentDir = currentDir.parentFile ?: rootDir
                        } else {
                            onDismiss()
                        }
                    }) {
                        Icon(
                            if (canGoUp) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                            contentDescription = if (canGoUp) "Parent folder" else "Close"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = friendlyFolderPath(currentDir),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { newFolderName = ""; showNewFolder = true }) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New folder")
                    }
                }

                PickerQuickLocationRow(
                    rootDir = rootDir,
                    currentDir = currentDir,
                    onSelectDir = { currentDir = it }
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    if (folders.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No subfolders",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(folders, key = { it.absolutePath }) { folder ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { currentDir = folder }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { onSelectFolder(currentDir) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("folder_picker_confirm")
                    ) {
                        Text(confirmLabel, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showNewFolder) {
        AlertDialog(
            onDismissRequest = { showNewFolder = false },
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
                    enabled = newFolderName.isNotBlank(),
                    onClick = {
                        val safe = newFolderName.trim().replace('/', '_')
                        val target = File(currentDir, safe)
                        if (target.mkdirs() || target.exists()) {
                            currentDir = target
                            refreshTick++
                        }
                        showNewFolder = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolder = false }) { Text("Cancel") }
            }
        )
    }
}

/**
 * In-app multi-file picker dialog used by Private Vault / Editor so adding
 * files never leaves Kryptic Files for the external system document browser.
 */
@Composable
fun InAppFilePickerDialog(
    title: String = "Add files",
    allowMultiple: Boolean = true,
    allowedExtensions: Set<String>? = null,
    onDismiss: () -> Unit,
    onConfirmFiles: (List<File>) -> Unit
) {
    val context = LocalContext.current
    val rootDir = remember { defaultStorageRoot() }
    var currentDir by remember {
        mutableStateOf(
            PickerFolderHistory.lastFileDir?.takeIf { it.exists() && it.isDirectory } ?: rootDir
        )
    }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var filterQuery by remember { mutableStateOf("") }
    val normalizedExtensions = remember(allowedExtensions) {
        allowedExtensions?.map { it.trim().lowercase().removePrefix(".") }?.toSet()
    }

    val navigateTo: (File) -> Unit = { dir ->
        currentDir = dir
        PickerFolderHistory.lastFileDir = dir
    }

    val entries = remember(currentDir, normalizedExtensions, filterQuery) {
        val q = filterQuery.trim().lowercase()
        runCatching {
            val all = currentDir.listFiles()?.filter { !it.name.startsWith(".") }.orEmpty()
            val dirs = all.filter {
                it.isDirectory && (q.isEmpty() || it.name.lowercase().contains(q))
            }.sortedBy { it.name.lowercase() }
            val files = all.filter { file ->
                file.isFile &&
                    (normalizedExtensions == null ||
                        ExplorerFormatters.extensionOf(file.name) in normalizedExtensions) &&
                    (q.isEmpty() || file.name.lowercase().contains(q))
            }.sortedByDescending { it.lastModified() }
            dirs + files
        }.getOrDefault(emptyList())
    }

    val canGoUp = currentDir.absolutePath != rootDir.absolutePath && currentDir.parentFile != null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.84f)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (canGoUp) {
                            navigateTo(currentDir.parentFile ?: rootDir)
                        } else {
                            onDismiss()
                        }
                    }) {
                        Icon(
                            if (canGoUp) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                            contentDescription = if (canGoUp) "Parent folder" else "Close"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedPaths.isEmpty() || !allowMultiple) title else "${selectedPaths.size} selected",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = friendlyFolderPath(currentDir),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (canGoUp) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    }
                }

                PickerQuickLocationRow(
                    rootDir = rootDir,
                    currentDir = currentDir,
                    onSelectDir = navigateTo
                )

                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    singleLine = true,
                    placeholder = { Text("Filter this folder…", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (filterQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear filter", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    if (entries.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (filterQuery.isNotBlank()) "No matching files" else "Folder is empty",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(entries, key = { it.absolutePath }) { file ->
                            val isSelected = file.absolutePath in selectedPaths
                            val item = remember(file.absolutePath, file.lastModified()) { file.toPickerItem() }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                        else MaterialTheme.colorScheme.surfaceContainer
                                    )
                                    .clickable {
                                        if (file.isDirectory) {
                                            filterQuery = ""
                                            navigateTo(file)
                                        } else {
                                            selectedPaths = when {
                                                isSelected -> selectedPaths - file.absolutePath
                                                allowMultiple -> selectedPaths + file.absolutePath
                                                else -> setOf(file.absolutePath)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExplorerFileThumb(
                                    item = item,
                                    cornerRadius = 10.dp,
                                    showBadgeOverlay = false,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (file.isDirectory) "Folder"
                                        else ExplorerFormatters.formatSize(context, file.length()),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                if (!file.isDirectory) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = if (isSelected) "Selected" else "Not selected",
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Button(
                        enabled = selectedPaths.isNotEmpty(),
                        onClick = {
                            onConfirmFiles(selectedPaths.map { File(it) }.filter { it.exists() && it.isFile })
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("file_picker_confirm")
                    ) {
                        Text(
                            text = when {
                                !allowMultiple -> "Select"
                                selectedPaths.isEmpty() -> "Add"
                                else -> "Add (${selectedPaths.size})"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
