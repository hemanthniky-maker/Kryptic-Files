package com.example.explorer.archives

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.MicroTypeBadge
import com.example.explorer.storage.DirectSaveHelper
import com.example.explorer.ui.InAppFilePickerDialog
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

@Composable
fun ArchivesScreen(
    archiveRepository: ArchiveRepository,
    initialArchiveUri: Uri? = null,
    initialArchiveName: String = "",
    initialCreateUris: List<Pair<Uri, String>> = emptyList(),
    onBack: () -> Unit,
    onFilesChanged: () -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentFile by remember { mutableStateOf<File?>(null) }
    var currentName by remember { mutableStateOf(initialArchiveName) }
    var inspection by remember { mutableStateOf<ArchiveInspection?>(null) }
    var password by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showCreateDialog by remember { mutableStateOf(initialCreateUris.isNotEmpty()) }
    var createSourceUris by remember { mutableStateOf(initialCreateUris) }
    var renameTarget by remember { mutableStateOf<ArchiveEntryInfo?>(null) }
    var pendingCreatedFile by remember { mutableStateOf<File?>(null) }
    var showPasswordDialog by remember { mutableStateOf(false) }

    suspend fun inspectFile(file: File, pwd: String = password) {
        isBusy = true
        val result = archiveRepository.inspectArchive(file, pwd)
        inspection = result
        isBusy = false
        if (result.isPasswordRequired) showPasswordDialog = true
    }

    LaunchedEffect(initialArchiveUri) {
        if (initialArchiveUri != null) {
            isBusy = true
            runCatching {
                val staged = archiveRepository.stageToTemp(
                    initialArchiveUri,
                    initialArchiveName.ifBlank { "archive.zip" }
                )
                currentFile = staged
                currentName = initialArchiveName.ifBlank { staged.name }
                inspectFile(staged)
            }.onFailure {
                isBusy = false
                onShowMessage(it.message ?: "Unable to open archive")
            }
        }
    }

    var activeFilePicker by remember { mutableStateOf<String?>(null) } // "OPEN" or "CREATE"

    suspend fun extractDirectlyToLocalFolder() {
        val archiveFile = currentFile ?: return
        isBusy = true
        val parentDir = DirectSaveHelper.resolveTargetDir(context, initialArchiveUri)
        val folderStem = currentName.ifBlank { archiveFile.name }
            .replace(Regex("""\.(tar\.gz|tgz|zip|7z|rar|tar)$""", RegexOption.IGNORE_CASE), "")
            .ifBlank { "extracted" }
        val destDir = DirectSaveHelper.uniqueDir(parentDir, folderStem)
        val res = archiveRepository.extractArchive(
            file = archiveFile,
            destDir = destDir,
            selectedPaths = selectedPaths,
            password = password
        )
        res.onSuccess { extractedCount ->
            val created = withContext(Dispatchers.IO) {
                destDir.walkTopDown().filter { it.isFile }.toList()
            }
            DirectSaveHelper.scanFiles(context, created)
            onFilesChanged()
            onShowMessage("Extracted $extractedCount file(s) to ${DirectSaveHelper.displayFolderName(parentDir)}/${destDir.name}")
        }.onFailure {
            runCatching { destDir.deleteRecursively() }
            onShowMessage(it.message ?: "Extraction failed")
        }
        isBusy = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("archives_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = currentName.ifBlank { "Archives" },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { activeFilePicker = "OPEN" },
                modifier = Modifier.testTag("archives_open_button")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Open archive")
            }
            IconButton(
                onClick = { activeFilePicker = "CREATE" },
                modifier = Modifier.testTag("archives_create_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create archive")
            }
        }

        if (isBusy) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (currentFile == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        Icons.Rounded.Archive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text("ZIP · 7Z · TAR · GZ · RAR4", style = KrypticMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { activeFilePicker = "OPEN" }) {
                            Text("Open")
                        }
                        Button(onClick = { activeFilePicker = "CREATE" }) {
                            Text("Create")
                        }
                    }
                }
            }
        } else {
            val info = inspection
            if (info?.isRar5Unsupported == true) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(info.message ?: "RAR5 requires an external app.", style = MaterialTheme.typography.bodyMedium)
                        initialArchiveUri?.let { uri ->
                            Button(onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "application/vnd.rar")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    })
                                }
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open Externally")
                            }
                        }
                    }
                }
            } else {
                val entries = info?.entries.orEmpty()
                val isZip = info?.format == ArchiveFormat.ZIP

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (info?.message != null && entries.isEmpty()) {
                        item {
                            Text(
                                text = info.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    items(entries, key = { it.path }) { entry ->
                        val checked = entry.path in selectedPaths
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .clickable {
                                    selectedPaths = if (checked) selectedPaths - entry.path else selectedPaths + entry.path
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedPaths = if (checked) selectedPaths - entry.path else selectedPaths + entry.path
                                }
                            )
                            if (entry.isDirectory) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.path, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!entry.isDirectory) {
                                    Text(
                                        text = ExplorerFormatters.formatSize(context, entry.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (entry.isEncrypted) {
                                Icon(Icons.Rounded.Lock, contentDescription = "Encrypted", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            if (!entry.isDirectory) {
                                MicroTypeBadge(archiveRepository.badgeFor(entry.path))
                            }
                            if (isZip && !entry.isDirectory) {
                                IconButton(onClick = { renameTarget = entry }) {
                                    Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Rename entry", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = {
                                    val file = currentFile ?: return@IconButton
                                    scope.launch {
                                        archiveRepository.removeZipEntry(file, entry.path, password)
                                            .onSuccess {
                                                inspectFile(file)
                                                onShowMessage("Entry removed")
                                            }
                                            .onFailure { onShowMessage(it.message ?: "Remove failed") }
                                    }
                                }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete entry", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Bottom Extract Bar
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 0.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedPaths.isEmpty()) "${entries.size} entries" else "${selectedPaths.size} selected",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (isZip && initialArchiveUri != null) {
                            OutlinedButton(onClick = {
                                val f = currentFile ?: return@OutlinedButton
                                scope.launch {
                                    archiveRepository.copyFileToSafUri(f, initialArchiveUri)
                                        .onSuccess { onShowMessage("Archive updated") }
                                        .onFailure { onShowMessage(it.message ?: "Could not save back") }
                                }
                            }) {
                                Text("Save")
                            }
                        }
                        Button(
                            onClick = { scope.launch { extractDirectlyToLocalFolder() } },
                            modifier = Modifier.testTag("archives_extract_button")
                        ) {
                            Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (selectedPaths.isEmpty()) "Extract All" else "Extract")
                        }
                    }
                }
            }
        }
    }

    if (showPasswordDialog) {
        var pwdDraft by remember { mutableStateOf(password) }
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("Archive Password") },
            text = {
                OutlinedTextField(
                    value = pwdDraft,
                    onValueChange = { pwdDraft = it },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    password = pwdDraft
                    showPasswordDialog = false
                    currentFile?.let { file -> scope.launch { inspectFile(file, pwdDraft) } }
                }) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (renameTarget != null) {
        val target = renameTarget!!
        var newName by remember(target.path) { mutableStateOf(target.path) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Entry") },
            text = {
                OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    val file = currentFile ?: return@Button
                    renameTarget = null
                    scope.launch {
                        archiveRepository.renameZipEntry(file, target.path, newName.trim(), password)
                            .onSuccess {
                                inspectFile(file)
                                onShowMessage("Renamed")
                            }
                            .onFailure { onShowMessage(it.message ?: "Rename failed") }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showCreateDialog) {
        CreateArchiveDialog(
            sourceCount = createSourceUris.size,
            onDismiss = { showCreateDialog = false },
            onCreate = { options ->
                showCreateDialog = false
                scope.launch {
                    isBusy = true
                    val targetDir = DirectSaveHelper.resolveTargetDir(context, createSourceUris.map { it.first })
                    archiveRepository.createArchiveFromUris(createSourceUris, options)
                        .onSuccess { outFile ->
                            DirectSaveHelper.copyFileToLocalDir(context, outFile, targetDir, outFile.name)
                                .onSuccess { saved ->
                                    runCatching { outFile.delete() }
                                    onFilesChanged()
                                    onShowMessage("Saved ${saved.name} to ${DirectSaveHelper.displayFolderName(targetDir)}")
                                    if (initialCreateUris.isNotEmpty()) onBack()
                                }
                                .onFailure { onShowMessage(it.message ?: "Save failed") }
                        }
                        .onFailure { onShowMessage(it.message ?: "Archive creation failed") }
                    isBusy = false
                }
            }
        )
    }

    activeFilePicker?.let { mode ->
        InAppFilePickerDialog(
            title = if (mode == "OPEN") "Open archive" else "Select files to archive",
            allowMultiple = mode != "OPEN",
            allowedExtensions = if (mode == "OPEN") setOf("zip", "7z", "tar", "gz", "tgz", "rar", "cbz", "cbr") else null,
            onDismiss = { activeFilePicker = null },
            onConfirmFiles = { files ->
                activeFilePicker = null
                if (files.isEmpty()) return@InAppFilePickerDialog
                if (mode == "OPEN") {
                    val picked = files.first()
                    scope.launch {
                        isBusy = true
                        runCatching {
                            val staged = archiveRepository.stageToTemp(Uri.fromFile(picked), picked.name)
                            currentFile = staged
                            currentName = picked.name
                            selectedPaths = emptySet()
                            inspectFile(staged, "")
                        }.onFailure {
                            isBusy = false
                            onShowMessage(it.message ?: "Failed to load archive")
                        }
                    }
                } else {
                    createSourceUris = files.map { Uri.fromFile(it) to it.name }
                    showCreateDialog = true
                }
            }
        )
    }
}

@Composable
private fun CreateArchiveDialog(
    sourceCount: Int,
    onDismiss: () -> Unit,
    onCreate: (CreateArchiveOptions) -> Unit
) {
    var name by remember { mutableStateOf("archive_${System.currentTimeMillis() / 1000}") }
    var format by remember { mutableStateOf(ArchiveFormat.ZIP) }
    var password by remember { mutableStateOf("") }
    var level by remember { mutableIntStateOf(5) }
    var splitMb by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Archive ($sourceCount files)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(ArchiveFormat.ZIP, ArchiveFormat.SEVEN_Z, ArchiveFormat.TAR, ArchiveFormat.TAR_GZ).forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = { format = fmt },
                            label = { Text(fmt.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (format == ArchiveFormat.ZIP) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password (optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Compression: $level / 9", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = level.toFloat(),
                        onValueChange = { level = it.toInt() },
                        valueRange = 0f..9f,
                        steps = 8
                    )
                    OutlinedTextField(
                        value = splitMb,
                        onValueChange = { splitMb = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Split size MB (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onCreate(
                    CreateArchiveOptions(
                        outputName = name,
                        format = format,
                        password = password,
                        compressionLevel = level,
                        splitSizeMb = splitMb.toIntOrNull() ?: 0
                    )
                )
            }) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun copyDirToSaf(
    context: android.content.Context,
    dir: File,
    treeUri: Uri,
    parentDocId: String
) {
    val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
    dir.listFiles()?.forEach { child ->
        if (child.isDirectory) {
            val newDir = DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                child.name
            ) ?: return@forEach
            copyDirToSaf(context, child, treeUri, DocumentsContract.getDocumentId(newDir))
        } else {
            val mime = ExplorerFormatters.guessMimeType(child.name)
            val newFile = DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                mime,
                child.name
            ) ?: return@forEach
            context.contentResolver.openOutputStream(newFile)?.use { out ->
                FileInputStream(child).use { it.copyTo(out, 64 * 1024) }
            }
        }
    }
}
