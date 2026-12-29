package com.example.explorer.applications

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.search.ExplorerCategory
import com.example.explorer.search.SearchRepository
import com.example.explorer.ui.ApkItemRow
import com.example.explorer.ui.DeleteChoiceDialog
import com.example.explorer.ui.SelectionOverflowTopBar
import com.example.explorer.ui.dragSelectOnLongPress
import com.example.model.ExplorerItem
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AppFilter(val label: String) {
    INSTALLED("Installed"),
    SYSTEM("System"),
    APKS("APKs")
}

private enum class AppSort(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    DATE("Date")
}

@Composable
fun AppsScreen(
    appsRepository: AppsRepository,
    searchRepository: SearchRepository? = null,
    showHidden: Boolean = false,
    refreshSignal: Int = 0,
    onBack: () -> Unit,
    onInspectApkUri: (Uri, String) -> Unit,
    onInstallApk: ((ExplorerItem) -> Unit)? = null,
    onZipItems: ((List<ExplorerItem>) -> Unit)? = null,
    onMoveToTrash: ((List<ExplorerItem>) -> Unit)? = null,
    onDeleteItems: ((List<ExplorerItem>) -> Unit)? = null,
    onShowProperties: ((ExplorerItem) -> Unit)? = null,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val apkListState = rememberLazyListState()

    var allApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var apkFiles by remember { mutableStateOf<List<ExplorerItem>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(true) }
    var filter by remember { mutableStateOf(AppFilter.INSTALLED) }
    var sort by remember { mutableStateOf(AppSort.NAME) }
    var sortAscending by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var topMenuOpen by remember { mutableStateOf(false) }
    var selectedApp by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var selectedApkKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBulkDeleteApks by remember { mutableStateOf(false) }
    val isApkSelectionMode = filter == AppFilter.APKS && selectedApkKeys.isNotEmpty()

    BackHandler {
        if (isApkSelectionMode) {
            selectedApkKeys = emptySet()
        } else {
            onBack()
        }
    }

    LaunchedEffect(Unit) {
        isLoadingApps = true
        val loadedApps = appsRepository.listVisibleApps()
        if (loadedApps.isNotEmpty() || allApps.isEmpty()) {
            allApps = loadedApps
        }
        isLoadingApps = false
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    val refreshed = appsRepository.listVisibleApps()
                    if (refreshed.isNotEmpty() || allApps.isEmpty()) {
                        allApps = refreshed
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(searchRepository, showHidden, refreshSignal) {
        if (searchRepository != null) {
            val loadedApks = searchRepository.loadCategoryItems(ExplorerCategory.APKS, showHidden)
            apkFiles = loadedApks
            val validKeys = loadedApks.mapTo(HashSet()) { it.key }
            if (selectedApkKeys.isNotEmpty()) {
                selectedApkKeys = selectedApkKeys.intersect(validKeys)
            }
        }
    }

    val displayedApps = remember(allApps, filter, sort, sortAscending, query) {
        if (filter == AppFilter.APKS) return@remember emptyList()
        val q = query.trim().lowercase()
        val base = allApps.filter { app ->
            val matchFilter = when (filter) {
                AppFilter.INSTALLED -> !app.isSystemApp
                AppFilter.SYSTEM -> app.isSystemApp
                AppFilter.APKS -> false
            }
            val matchQuery = q.isBlank() ||
                app.appName.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            matchFilter && matchQuery
        }
        val comp = when (sort) {
            AppSort.NAME -> compareBy<InstalledAppInfo> { it.appName.lowercase() }
            AppSort.SIZE -> compareBy<InstalledAppInfo> { it.apkSizeBytes }
            AppSort.DATE -> compareBy<InstalledAppInfo> { it.installedAtMs }
        }
        if (sortAscending) base.sortedWith(comp) else base.sortedWith(comp.reversed())
    }

    val displayedApks = remember(apkFiles, filter, sort, sortAscending, query) {
        if (filter != AppFilter.APKS) return@remember emptyList()
        val q = query.trim().lowercase()
        val base = apkFiles.filter { item ->
            q.isBlank() || item.name.lowercase().contains(q)
        }
        val comp = when (sort) {
            AppSort.NAME -> compareBy<ExplorerItem> { it.name.lowercase() }
            AppSort.SIZE -> compareBy<ExplorerItem> { it.sizeBytes }
            AppSort.DATE -> compareBy<ExplorerItem> { it.lastModifiedMs }
        }
        if (sortAscending) base.sortedWith(comp) else base.sortedWith(comp.reversed())
    }

    val selectedApkItems = remember(displayedApks, selectedApkKeys) {
        displayedApks.filter { it.key in selectedApkKeys }
    }

    val count = if (filter == AppFilter.APKS) displayedApks.size else displayedApps.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (isApkSelectionMode) {
            val allApksSelected = displayedApks.isNotEmpty() && selectedApkItems.size >= displayedApks.size
            val singleApk = selectedApkItems.singleOrNull()
            SelectionOverflowTopBar(
                selectedCount = selectedApkItems.size,
                allSelected = allApksSelected,
                singleSelectedItem = singleApk,
                onClose = { selectedApkKeys = emptySet() },
                onSelectAllToggle = {
                    selectedApkKeys = if (allApksSelected) emptySet() else displayedApks.mapTo(HashSet()) { it.key }
                },
                onCompress = onZipItems?.let { cb ->
                    {
                        val list = selectedApkItems
                        selectedApkKeys = emptySet()
                        cb(list)
                    }
                },
                onDeletePermanently = { confirmBulkDeleteApks = true },
                onInfo = singleApk?.let { s ->
                    onShowProperties?.let { cb ->
                        { selectedApkKeys = emptySet(); cb(s) }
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
                IconButton(onClick = onBack, modifier = Modifier.testTag("apps_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Apps ($count)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                Box {
                    IconButton(onClick = { topMenuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Sort options")
                    }
                    DropdownMenu(
                        expanded = topMenuOpen,
                        onDismissRequest = { topMenuOpen = false },
                        offset = DpOffset(x = (-10).dp, y = 4.dp)
                    ) {
                        if (filter == AppFilter.APKS && displayedApks.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Select all") },
                                onClick = {
                                    topMenuOpen = false
                                    selectedApkKeys = displayedApks.mapTo(HashSet()) { it.key }
                                }
                            )
                        }
                        Text(
                            text = "Sort by",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                        AppSort.entries.forEach { sf ->
                            val active = sort == sf
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (active) "${sf.label} ${if (sortAscending) "↑" else "↓"}" else sf.label,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    topMenuOpen = false
                                    if (sort == sf) sortAscending = !sortAscending
                                    else {
                                        sort = sf
                                        sortAscending = sf == AppSort.NAME
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Sleek borderless pill search bar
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
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = if (filter == AppFilter.APKS) "Search APK files" else "Search apps",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppFilter.entries.forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = {
                        filter = f
                        if (f != AppFilter.APKS) selectedApkKeys = emptySet()
                    },
                    label = { Text(f.label) }
                )
            }
        }

        if (isLoadingApps && filter != AppFilter.APKS && allApps.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (filter == AppFilter.APKS) {
            if (displayedApks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No APK files found.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val apkKeys = remember(displayedApks) { displayedApks.map { it.key } }
                LazyColumn(
                    state = apkListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelectOnLongPress(
                            listState = apkListState,
                            itemKeysByIndex = apkKeys,
                            selectedKeys = selectedApkKeys,
                            onSelectionChange = { selectedApkKeys = it },
                            haptics = haptics
                        ),
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(displayedApks, key = { it.key }) { item ->
                        val isSelected = item.key in selectedApkKeys
                        ApkItemRow(
                            item = item,
                            selected = isSelected,
                            isSelectionMode = isApkSelectionMode,
                            onClick = {
                                if (isApkSelectionMode) {
                                    selectedApkKeys = if (isSelected) selectedApkKeys - item.key else selectedApkKeys + item.key
                                } else {
                                    onInspectApkUri(item.uri, item.name)
                                }
                            },
                            onLongClick = {},
                            onSelect = { selectedApkKeys = selectedApkKeys + item.key },
                            onInstall = { (onInstallApk ?: { onInspectApkUri(it.uri, it.name) })(item) },
                            onCompress = { onZipItems?.invoke(listOf(item)) },
                            onTrash = { onMoveToTrash?.invoke(listOf(item)) },
                            onDeletePermanently = { onDeleteItems?.invoke(listOf(item)) },
                            onInfo = { onShowProperties?.invoke(item) }
                        )
                    }
                }
            }
        } else if (displayedApps.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No apps found.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 6.dp, end = 8.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(displayedApps, key = { it.packageName }) { app ->
                    val iconBmp by produceState<ImageBitmap?>(initialValue = null, app.packageName) {
                        value = withContext(Dispatchers.Default) {
                            runCatching { app.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Transparent)
                            .clickable { selectedApp = app }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val bmp = iconBmp
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = app.appName,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Android,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.appName,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${app.versionName} · ${ExplorerFormatters.formatSize(context, app.apkSizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    selectedApp?.let { app ->
        AlertDialog(
            onDismissRequest = { selectedApp = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(24.dp),
            title = { Text(app.appName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(app.packageName, style = KrypticMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Version: ${app.versionName}", style = MaterialTheme.typography.bodySmall)
                    Text("Size: ${ExplorerFormatters.formatSize(context, app.apkSizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("Installed: ${ExplorerFormatters.formatFullDate(app.installedAtMs)}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        if (!app.isSystemApp) {
                            OutlinedButton(
                                onClick = {
                                    selectedApp = null
                                    appsRepository.openAppSettings(app.packageName)
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Uninstall", color = MaterialTheme.colorScheme.error) }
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
                }) { Text("Open") }
            }
        )
    }

    if (confirmBulkDeleteApks) {
        val targets = selectedApkItems
        DeleteChoiceDialog(
            title = if (targets.size == 1) "Delete \"${targets.first().name}\"?" else "Delete ${targets.size} APKs?",
            onDismiss = { confirmBulkDeleteApks = false },
            onMoveToTrash = onMoveToTrash?.let { cb ->
                {
                    confirmBulkDeleteApks = false
                    selectedApkKeys = emptySet()
                    cb(targets)
                }
            },
            onDeletePermanently = onDeleteItems?.let { cb ->
                {
                    confirmBulkDeleteApks = false
                    selectedApkKeys = emptySet()
                    cb(targets)
                }
            }
        )
    }
}
