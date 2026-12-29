package com.example.explorer.transfer

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.MicroTypeBadge
import com.example.explorer.core.NetworkServerEntity
import com.example.explorer.storage.DirectSaveHelper
import com.example.explorer.ui.InAppFilePickerDialog
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private enum class TransferTab(val label: String) {
    WIFI("Wi-Fi QR"),
    SERVERS("FTP/SFTP/SMB"),
    HISTORY("History")
}

@Composable
fun TransferScreen(
    lanHttpServer: LanHttpServer,
    remoteClientRepository: RemoteClientRepository,
    onBack: () -> Unit,
    onFilesChanged: (File?) -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(TransferTab.WIFI) }
    val lanState by lanHttpServer.state.collectAsStateWithLifecycle()
    val servers by remoteClientRepository.serversFlow.collectAsStateWithLifecycle(emptyList())
    val history by remoteClientRepository.transfersFlow.collectAsStateWithLifecycle(emptyList())

    var activeServer by remember { mutableStateOf<NetworkServerEntity?>(null) }
    var remotePath by remember { mutableStateOf("/") }
    var remoteEntries by remember { mutableStateOf<List<RemoteEntry>>(emptyList()) }
    var isRemoteLoading by remember { mutableStateOf(false) }
    var showAddServerDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (activeServer != null) {
            activeServer = null
        } else {
            onBack()
        }
    }

    var activeFilePicker by remember { mutableStateOf<String?>(null) } // "LAN" or "REMOTE"

    fun openServer(server: NetworkServerEntity, path: String = server.basePath) {
        activeServer = server
        remotePath = path
        scope.launch {
            isRemoteLoading = true
            remoteClientRepository.listDirectory(server, path)
                .onSuccess { remoteEntries = it }
                .onFailure { onShowMessage(it.message ?: "Connection failed") }
            isRemoteLoading = false
        }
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
            IconButton(
                onClick = { if (activeServer != null) activeServer = null else onBack() },
                modifier = Modifier.testTag("transfer_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = activeServer?.alias ?: "Transfer",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (activeServer != null) {
                IconButton(onClick = { activeFilePicker = "REMOTE" }) {
                    Icon(Icons.Rounded.Upload, contentDescription = "Upload")
                }
            } else if (activeTab == TransferTab.SERVERS) {
                IconButton(
                    onClick = { showAddServerDialog = true },
                    modifier = Modifier.testTag("transfer_add_server_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add server")
                }
            }
        }

        if (activeServer != null) {
            val server = activeServer!!
            Text(
                text = "${server.protocol} · $remotePath",
                style = KrypticMonoStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            if (isRemoteLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(remoteEntries, key = { it.path }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .clickable {
                                    if (entry.isDirectory) {
                                        openServer(server, entry.path)
                                    } else {
                                        scope.launch {
                                            isRemoteLoading = true
                                            remoteClientRepository.downloadFile(server, entry.path, entry.name)
                                                .onSuccess { downloaded ->
                                                    DirectSaveHelper.scanFiles(context, listOf(downloaded))
                                                    onFilesChanged(downloaded)
                                                    onShowMessage("Saved to ${downloaded.name}")
                                                }
                                                .onFailure { onShowMessage(it.message ?: "Download failed") }
                                            isRemoteLoading = false
                                        }
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (entry.isDirectory) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!entry.isDirectory) {
                                    Text(
                                        ExplorerFormatters.formatSize(context, entry.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (!entry.isDirectory) {
                                MicroTypeBadge(ExplorerFormatters.badgeOf(false, entry.name))
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Rounded.Download, contentDescription = "Download", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TransferTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            when (activeTab) {
                TransferTab.WIFI -> {
                    val qrBitmap = remember(lanState.url) {
                        if (lanState.isRunning) lanHttpServer.generateQrBitmap(lanState.url, 440) else null
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Wifi,
                                    contentDescription = null,
                                    tint = if (lanState.isRunning) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                if (lanState.isRunning && qrBitmap != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(196.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White)
                                            .padding(8.dp)
                                    ) {
                                        Image(
                                            bitmap = qrBitmap.asImageBitmap(),
                                            contentDescription = "Wi-Fi transfer QR code",
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Text(
                                        text = lanState.url,
                                        style = KrypticMonoStyle.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                lanState.lastError?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(onClick = { activeFilePicker = "LAN" }) {
                                        Text("Add Files")
                                    }
                                    Button(
                                        onClick = { if (lanState.isRunning) lanHttpServer.stop() else lanHttpServer.start() },
                                        modifier = Modifier.testTag("wifi_server_toggle_button")
                                    ) {
                                        Text(if (lanState.isRunning) "Stop" else "Start Server")
                                    }
                                }
                            }
                        }

                        if (lanState.receivedCount > 0) {
                            item {
                                Text(
                                    text = "Received ${lanState.receivedCount} file(s) in LanReceived",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }

                        items(lanState.sharedFiles, key = { it.id }) { file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(file.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(ExplorerFormatters.formatSize(context, file.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                MicroTypeBadge(ExplorerFormatters.badgeOf(false, file.name))
                                IconButton(onClick = { lanHttpServer.removeSharedFile(file.id) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                TransferTab.SERVERS -> {
                    if (servers.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Button(onClick = { showAddServerDialog = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Server")
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(servers, key = { it.id }) { srv ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                        .clickable { openServer(srv) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MicroTypeBadge(srv.protocol)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(srv.alias, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${srv.host}:${srv.port}", style = KrypticMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { scope.launch { remoteClientRepository.deleteServer(srv.id) } }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete server", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                TransferTab.HISTORY -> {
                    if (history.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No transfers yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { scope.launch { remoteClientRepository.clearTransfers() } }) {
                                        Text("Clear")
                                    }
                                }
                            }
                            items(history, key = { it.id }) { rec ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MicroTypeBadge(rec.protocol)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rec.fileName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${rec.direction} · ${ExplorerFormatters.formatSize(context, rec.bytesTransferred)} · ${rec.status}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (rec.status == "FAILED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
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

    if (showAddServerDialog) {
        AddServerDialog(
            onDismiss = { showAddServerDialog = false },
            onSave = { alias, proto, host, port, user, pwd, path, share ->
                showAddServerDialog = false
                scope.launch {
                    remoteClientRepository.saveServer(
                        alias = alias,
                        protocol = proto,
                        host = host,
                        port = port,
                        username = user,
                        plainPassword = pwd,
                        basePath = path,
                        shareName = share
                    )
                    onShowMessage("Server saved")
                }
            }
        )
    }

    activeFilePicker?.let { mode ->
        InAppFilePickerDialog(
            title = if (mode == "LAN") "Share files over Wi-Fi" else "Upload file",
            allowMultiple = mode == "LAN",
            onDismiss = { activeFilePicker = null },
            onConfirmFiles = { files ->
                activeFilePicker = null
                if (files.isEmpty()) return@InAppFilePickerDialog
                if (mode == "LAN") {
                    files.forEach { f ->
                        lanHttpServer.addSharedFile(
                            LanSharedFile(
                                id = UUID.randomUUID().toString(),
                                name = f.name,
                                uri = Uri.fromFile(f),
                                mimeType = ExplorerFormatters.guessMimeType(f.name),
                                sizeBytes = f.length()
                            )
                        )
                    }
                } else {
                    val server = activeServer ?: return@InAppFilePickerDialog
                    val f = files.first()
                    scope.launch {
                        isRemoteLoading = true
                        remoteClientRepository.uploadFile(server, remotePath, Uri.fromFile(f), f.name, f.length())
                            .onSuccess {
                                onShowMessage("Uploaded ${f.name}")
                                remoteClientRepository.listDirectory(server, remotePath)
                                    .onSuccess { remoteEntries = it }
                            }
                            .onFailure { onShowMessage(it.message ?: "Upload failed") }
                        isRemoteLoading = false
                    }
                }
            }
        )
    }
}

@Composable
private fun AddServerDialog(
    onDismiss: () -> Unit,
    onSave: (alias: String, protocol: String, host: String, port: Int, user: String, pwd: String, path: String, share: String) -> Unit
) {
    var protocol by remember { mutableStateOf("SFTP") }
    var alias by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("22") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var basePath by remember { mutableStateOf("/") }
    var shareName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Network Server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("FTP", "SFTP", "SMB").forEach { proto ->
                        FilterChip(
                            selected = protocol == proto,
                            onClick = {
                                protocol = proto
                                port = when (proto) {
                                    "FTP" -> "21"
                                    "SFTP" -> "22"
                                    else -> "445"
                                }
                                basePath = if (proto == "SMB") "" else "/"
                            },
                            label = { Text(proto) }
                        )
                    }
                }
                OutlinedTextField(alias, { alias = it }, label = { Text("Name") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(host, { host = it }, label = { Text("Host / IP") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true, modifier = Modifier.width(84.dp))
                }
                OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true)
                OutlinedTextField(password, { password = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                if (protocol == "SMB") {
                    OutlinedTextField(shareName, { shareName = it }, label = { Text("Share Name") }, singleLine = true)
                }
                OutlinedTextField(basePath, { basePath = it }, label = { Text("Path") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (host.isNotBlank()) {
                        onSave(alias, protocol, host, port.toIntOrNull() ?: 22, username, password, basePath, shareName)
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
