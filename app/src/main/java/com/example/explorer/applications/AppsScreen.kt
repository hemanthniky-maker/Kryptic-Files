package com.example.explorer.applications

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.MicroTypeBadge
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.launch

private enum class AppFilter(val label: String) { USER("User"), SYSTEM("System"), ALL("All") }
private enum class AppSort(val label: String) { NAME("Name"), SIZE("Size"), DATE("Date") }

@Composable
fun AppsScreen(
    appsRepository: AppsRepository,
    onBack: () -> Unit,
    onInspectApkUri: (Uri, String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var allApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var filter by remember { mutableStateOf(AppFilter.USER) }
    var sort by remember { mutableStateOf(AppSort.SIZE) }
    var query by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf<InstalledAppInfo?>(null) }

    LaunchedEffect(Unit) {
        isLoading = true
        allApps = appsRepository.listVisibleApps()
        isLoading = false
    }

    val pickApkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onInspectApkUri(uri, "package.apk")
        }
    }

    val displayed = remember(allApps, filter, sort, query) {
        val q = query.trim().lowercase()
        allApps.filter { app ->
            val matchFilter = when (filter) {
                AppFilter.USER -> !app.isSystemApp
                AppFilter.SYSTEM -> app.isSystemApp
                AppFilter.ALL -> true
            }
            val matchQuery = q.isBlank() ||
                app.appName.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            matchFilter && matchQuery
        }.let { list ->
            when (sort) {
                AppSort.NAME -> list.sortedBy { it.appName.lowercase() }
                AppSort.SIZE -> list.sortedByDescending { it.apkSizeBytes }
                AppSort.DATE -> list.sortedByDescending { it.installedAtMs }
            }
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("apps_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Apps (${displayed.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { pickApkLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                modifier = Modifier.testTag("apps_inspect_apk_button")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Inspect APK file")
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search apps") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppFilter.entries.forEach { f ->
                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
            }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = {
                    val values = AppSort.entries
                    sort = values[(values.indexOf(sort) + 1) % values.size]
                }
            ) {
                Text(sort.label, style = MaterialTheme.typography.labelMedium)
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(displayed, key = { it.packageName }) { app ->
                    val iconBmp = remember(app.packageName) {
                        runCatching { app.icon?.toBitmap(84, 84)?.asImageBitmap() }.getOrNull()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable { selectedApp = app }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (iconBmp != null) {
                            Image(
                                bitmap = iconBmp,
                                contentDescription = app.appName,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            Icon(
                                Icons.Rounded.Android,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.appName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${app.versionName} · ${ExplorerFormatters.formatSize(context, app.apkSizeBytes)}",
                                style = KrypticMonoStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        MicroTypeBadge("APK")
                    }
                }
            }
        }
    }

    selectedApp?.let { app ->
        AlertDialog(
            onDismissRequest = { selectedApp = null },
            title = { Text(app.appName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(app.packageName, style = KrypticMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Version: ${app.versionName}", style = MaterialTheme.typography.bodySmall)
                    Text("Size: ${ExplorerFormatters.formatSize(context, app.apkSizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("Installed: ${ExplorerFormatters.formatFullDate(app.installedAtMs)}", style = MaterialTheme.typography.bodySmall)
                    Text("Permissions (${app.permissions.size}):", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    app.permissions.take(25).forEach { perm ->
                        Text(perm.substringAfterLast('.'), style = KrypticMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    appsRepository.extractApkBackup(app)
                                        .onSuccess { onShowMessage("Backed up ${it.name}") }
                                        .onFailure { onShowMessage(it.message ?: "Backup failed") }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Backup") }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    appsRepository.shareApk(app)
                                        .onSuccess { context.startActivity(it) }
                                        .onFailure { onShowMessage(it.message ?: "Share failed") }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Share") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { appsRepository.openAppSettings(app.packageName) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Settings") }
                        if (!app.isSystemApp) {
                            OutlinedButton(
                                onClick = {
                                    selectedApp = null
                                    appsRepository.uninstallApp(app.packageName)
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Uninstall") }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    selectedApp = null
                    if (!appsRepository.launchApp(app.packageName)) {
                        onShowMessage("Cannot launch app")
                    }
                }) { Text("Launch") }
            },
            dismissButton = {
                TextButton(onClick = { selectedApp = null }) { Text("Close") }
            }
        )
    }
}
