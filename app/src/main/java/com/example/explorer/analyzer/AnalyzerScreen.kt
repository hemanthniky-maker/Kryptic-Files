package com.example.explorer.analyzer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.MicroTypeBadge
import com.example.explorer.search.SearchRepository
import com.example.explorer.ui.DeleteChoiceDialog
import com.example.explorer.ui.dragSelectOnLongPress
import com.example.model.ExplorerItem
import com.example.model.ExplorerSourceKind
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.launch

private enum class AnalyzerTab(val label: String) {
    OVERVIEW("Overview"),
    LARGE("Large"),
    DUPLICATES("Duplicates"),
    EMPTY("Empty"),
    OLD("Old"),
    APKS("APKs"),
    DOWNLOADS("Downloads"),
    FOLDERS("Folders")
}

@Composable
fun AnalyzerScreen(
    analyzerRepository: AnalyzerRepository,
    searchRepository: SearchRepository,
    onBack: () -> Unit,
    onOpenItem: (ExplorerItem) -> Unit,
    onOpenFolderPath: (String) -> Unit = {},
    onMoveToTrash: ((List<ExplorerItem>) -> Unit)? = null,
    onDeleteItems: ((List<ExplorerItem>) -> Unit)? = null,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(AnalyzerTab.OVERVIEW) }
    var snapshot by remember { mutableStateOf<AnalyzerSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isScanningDuplicates by remember { mutableStateOf(false) }
    var dupProgressText by remember { mutableStateOf("") }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteItems by remember { mutableStateOf<List<ExplorerItem>>(emptyList()) }
    var refreshTick by remember { mutableIntStateOf(0) }

    BackHandler {
        when {
            selectedKeys.isNotEmpty() -> selectedKeys = emptySet()
            activeTab != AnalyzerTab.OVERVIEW -> activeTab = AnalyzerTab.OVERVIEW
            else -> onBack()
        }
    }

    LaunchedEffect(refreshTick) {
        isLoading = true
        snapshot = analyzerRepository.loadSnapshot()
        isLoading = false
    }

    fun rescanIndexAndAnalyze() {
        scope.launch {
            isLoading = true
            searchRepository.rebuildIndex()
            snapshot = analyzerRepository.loadSnapshot()
            isLoading = false
            onShowMessage("Storage scan updated")
        }
    }

    fun runDuplicateScan() {
        scope.launch {
            isScanningDuplicates = true
            dupProgressText = "0/0"
            val groups = analyzerRepository.findDuplicates { checked, total ->
                dupProgressText = "$checked/$total"
            }
            snapshot = snapshot?.copy(duplicateGroups = groups, isDuplicateScanDone = true)
            isScanningDuplicates = false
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
                onClick = onBack,
                modifier = Modifier.testTag("analyzer_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Storage Analyzer",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = ::rescanIndexAndAnalyze,
                modifier = Modifier.testTag("analyzer_rescan_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Rescan")
            }
        }

        // Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnalyzerTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = {
                        activeTab = tab
                        selectedKeys = emptySet()
                    },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        if (isLoading && snapshot == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            val data = snapshot ?: return@Column
            Box(modifier = Modifier.weight(1f)) {
                when (activeTab) {
                    AnalyzerTab.OVERVIEW -> OverviewTab(
                        data = data,
                        context = context,
                        onOpenCleanup = { activeTab = it }
                    )

                    AnalyzerTab.LARGE -> CleanupItemsList(
                        items = data.largeFiles,
                        emptyText = "No files over 50 MB indexed.",
                        selectedKeys = selectedKeys,
                        onToggleSelect = { key ->
                            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                        },
                        onSelectionChange = { selectedKeys = it },
                        onSelectAllToggle = {
                            val allKeys = data.largeFiles.mapTo(HashSet()) { it.key }
                            selectedKeys = if (allKeys.isNotEmpty() && selectedKeys.containsAll(allKeys)) {
                                selectedKeys - allKeys
                            } else {
                                selectedKeys + allKeys
                            }
                        },
                        onOpenItem = onOpenItem
                    )

                    AnalyzerTab.OLD -> CleanupItemsList(
                        items = data.oldFiles,
                        emptyText = "No files older than 6 months indexed.",
                        selectedKeys = selectedKeys,
                        onToggleSelect = { key ->
                            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                        },
                        onSelectionChange = { selectedKeys = it },
                        onSelectAllToggle = {
                            val allKeys = data.oldFiles.mapTo(HashSet()) { it.key }
                            selectedKeys = if (allKeys.isNotEmpty() && selectedKeys.containsAll(allKeys)) {
                                selectedKeys - allKeys
                            } else {
                                selectedKeys + allKeys
                            }
                        },
                        onOpenItem = onOpenItem
                    )

                    AnalyzerTab.APKS -> CleanupItemsList(
                        items = data.unusedApks,
                        emptyText = "No APK files indexed.",
                        selectedKeys = selectedKeys,
                        onToggleSelect = { key ->
                            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                        },
                        onSelectionChange = { selectedKeys = it },
                        onSelectAllToggle = {
                            val allKeys = data.unusedApks.mapTo(HashSet()) { it.key }
                            selectedKeys = if (allKeys.isNotEmpty() && selectedKeys.containsAll(allKeys)) {
                                selectedKeys - allKeys
                            } else {
                                selectedKeys + allKeys
                            }
                        },
                        onOpenItem = onOpenItem
                    )

                    AnalyzerTab.DOWNLOADS -> CleanupItemsList(
                        items = data.unnecessaryDownloads,
                        emptyText = "No old or large downloads indexed.",
                        selectedKeys = selectedKeys,
                        onToggleSelect = { key ->
                            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                        },
                        onSelectionChange = { selectedKeys = it },
                        onSelectAllToggle = {
                            val allKeys = data.unnecessaryDownloads.mapTo(HashSet()) { it.key }
                            selectedKeys = if (allKeys.isNotEmpty() && selectedKeys.containsAll(allKeys)) {
                                selectedKeys - allKeys
                            } else {
                                selectedKeys + allKeys
                            }
                        },
                        onOpenItem = onOpenItem
                    )

                    AnalyzerTab.EMPTY -> CleanupItemsList(
                        items = data.emptyFolders,
                        emptyText = "No empty folders found.",
                        selectedKeys = selectedKeys,
                        onToggleSelect = { key ->
                            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                        },
                        onSelectionChange = { selectedKeys = it },
                        onSelectAllToggle = {
                            val allKeys = data.emptyFolders.mapTo(HashSet()) { it.key }
                            selectedKeys = if (allKeys.isNotEmpty() && selectedKeys.containsAll(allKeys)) {
                                selectedKeys - allKeys
                            } else {
                                selectedKeys + allKeys
                            }
                        },
                        onOpenItem = onOpenItem
                    )

                    AnalyzerTab.FOLDERS -> {
                        if (data.folderSizes.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "No folders indexed yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(data.folderSizes, key = { it.folderPath }) { folder ->
                                    val canOpen = folder.absolutePath.isNotBlank()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                            .clickable(enabled = canOpen) {
                                                onOpenFolderPath(folder.absolutePath)
                                            }
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = folder.folderPath,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${folder.fileCount} files",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = ExplorerFormatters.formatSize(context, folder.bytes),
                                            style = KrypticMonoStyle,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (canOpen) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = "Open folder",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnalyzerTab.DUPLICATES -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isScanningDuplicates) {
                                        "Hashing $dupProgressText"
                                    } else {
                                        "${data.duplicateGroups.size} duplicate groups"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (data.duplicateGroups.isNotEmpty()) {
                                        val copyKeys = data.duplicateGroups.flatMap { it.items.drop(1) }.mapTo(HashSet()) { it.key }
                                        val allCopiesSelected = copyKeys.isNotEmpty() && selectedKeys.containsAll(copyKeys)
                                        TextButton(
                                            onClick = {
                                                selectedKeys = if (allCopiesSelected) {
                                                    selectedKeys - copyKeys
                                                } else {
                                                    selectedKeys + copyKeys
                                                }
                                            },
                                            modifier = Modifier.testTag("analyzer_select_duplicate_copies")
                                        ) {
                                            Text(if (allCopiesSelected) "Clear" else "Select copies")
                                        }
                                    }
                                    Button(
                                        onClick = ::runDuplicateScan,
                                        enabled = !isScanningDuplicates,
                                        modifier = Modifier.testTag("analyzer_scan_duplicates_button")
                                    ) {
                                        Text(if (data.isDuplicateScanDone) "Scan Again" else "Find Duplicates")
                                    }
                                }
                            }
                            if (data.duplicateGroups.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (data.isDuplicateScanDone) "No duplicate files found." else "Tap Find Duplicates to compare file hashes.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                val dupListState = rememberLazyListState()
                                val dupHaptics = LocalHapticFeedback.current
                                val dupFlatKeys = remember(data.duplicateGroups) {
                                    buildList {
                                        data.duplicateGroups.forEachIndexed { gi, group ->
                                            add(null) // group header
                                            group.items.forEach { add(it.key) }
                                            if (gi < data.duplicateGroups.lastIndex) add(null)
                                        }
                                    }
                                }
                                LazyColumn(
                                    state = dupListState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .dragSelectOnLongPress(
                                            listState = dupListState,
                                            itemKeysByIndex = dupFlatKeys,
                                            selectedKeys = selectedKeys,
                                            onSelectionChange = { selectedKeys = it },
                                            haptics = dupHaptics
                                        ),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    data.duplicateGroups.forEachIndexed { gIdx, group ->
                                        item(key = "duphdr_$gIdx") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${group.items.size} copies",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "Save ${ExplorerFormatters.formatSize(context, group.reclaimableBytes)}",
                                                    style = KrypticMonoStyle,
                                                    color = MaterialTheme.colorScheme.tertiary
                                                )
                                            }
                                        }
                                        items(group.items, key = { it.key }) { item ->
                                            val checked = item.key in selectedKeys
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                                        else MaterialTheme.colorScheme.surfaceContainerLow
                                                    )
                                                    .clickable {
                                                        selectedKeys = if (checked) selectedKeys - item.key else selectedKeys + item.key
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Checkbox(
                                                    checked = checked,
                                                    onCheckedChange = {
                                                        selectedKeys = if (checked) selectedKeys - item.key else selectedKeys + item.key
                                                    }
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = item.name,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = ExplorerFormatters.formatSize(context, item.sizeBytes),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                MicroTypeBadge(item.extensionBadge)
                                                Spacer(Modifier.width(4.dp))
                                            }
                                        }
                                        if (gIdx < data.duplicateGroups.lastIndex) {
                                            item(key = "dupspc_$gIdx") { Spacer(Modifier.height(6.dp)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Selection cleanup bar
            if (selectedKeys.isNotEmpty()) {
                val allItems = buildList {
                    addAll(data.largeFiles)
                    addAll(data.oldFiles)
                    addAll(data.unusedApks)
                    addAll(data.unnecessaryDownloads)
                    addAll(data.emptyFolders)
                    data.duplicateGroups.forEach { addAll(it.items) }
                }.distinctBy { it.key }
                val selectedItems = allItems.filter { it.key in selectedKeys }
                val reclaim = selectedItems.sumOf { it.sizeBytes }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "${selectedItems.size} selected",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = ExplorerFormatters.formatSize(context, reclaim),
                                style = KrypticMonoStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            onClick = { pendingDeleteItems = selectedItems },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.testTag("analyzer_delete_selected_button")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete")
                        }
                    }
                }
            }
        }
    }

    if (pendingDeleteItems.isNotEmpty()) {
        val targets = pendingDeleteItems
        DeleteChoiceDialog(
            title = if (targets.size == 1) "Delete \"${targets.first().name}\"?" else "Delete ${targets.size} items?",
            message = "Choose whether to move selected item(s) to Trash or permanently delete them from storage.",
            onDismiss = { pendingDeleteItems = emptyList() },
            onMoveToTrash = onMoveToTrash?.let { cb ->
                {
                    pendingDeleteItems = emptyList()
                    selectedKeys = emptySet()
                    cb(targets)
                    refreshTick++
                }
            },
            onDeletePermanently = {
                pendingDeleteItems = emptyList()
                selectedKeys = emptySet()
                if (onDeleteItems != null) {
                    onDeleteItems(targets)
                    refreshTick++
                } else {
                    scope.launch {
                        val deleted = analyzerRepository.deleteSafItems(targets)
                        searchRepository.rebuildIndex()
                        refreshTick++
                        onShowMessage("Deleted $deleted item(s)")
                    }
                }
            }
        )
    }
}

@Composable
private fun OverviewTab(
    data: AnalyzerSnapshot,
    context: android.content.Context,
    onOpenCleanup: (AnalyzerTab) -> Unit
) {
    val chartPalette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        Color(0xFF7B9CFF),
        Color(0xFFFF6B57),
        Color(0xFFC490FF),
        Color(0xFF9EA6B2)
    )

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Volumes
        items(data.volumes) { vol ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = vol.label,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = vol.type.replace('_', ' '),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (vol.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { vol.usedFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                        color = if (vol.usedFraction > 0.9f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Used ${ExplorerFormatters.formatSize(context, vol.usedBytes)}",
                            style = KrypticMonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Free ${ExplorerFormatters.formatSize(context, vol.availableBytes)} / ${ExplorerFormatters.formatSize(context, vol.totalBytes)}",
                            style = KrypticMonoStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    Text(
                        text = "Connect volume via SAF to analyze.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Category donut chart
        if (data.categories.isNotEmpty() && data.totalIndexedBytes > 0L) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Canvas(modifier = Modifier.size(116.dp)) {
                            val stroke = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Butt)
                            var startAngle = -90f
                            val total = data.totalIndexedBytes.toFloat().coerceAtLeast(1f)
                            data.categories.take(6).forEachIndexed { idx, stat ->
                                val sweep = (stat.bytes / total) * 360f
                                drawArc(
                                    color = chartPalette[idx % chartPalette.size],
                                    startAngle = startAngle,
                                    sweepAngle = sweep.coerceAtLeast(1.5f),
                                    useCenter = false,
                                    topLeft = Offset(8.dp.toPx(), 8.dp.toPx()),
                                    size = Size(size.width - 16.dp.toPx(), size.height - 16.dp.toPx()),
                                    style = stroke
                                )
                                startAngle += sweep
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = ExplorerFormatters.formatSize(context, data.totalIndexedBytes),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${data.totalIndexedFiles} indexed files",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    data.categories.take(6).forEachIndexed { idx, stat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(chartPalette[idx % chartPalette.size])
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stat.label, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${stat.count}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = ExplorerFormatters.formatSize(context, stat.bytes),
                                style = KrypticMonoStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Quick Cleanup Counters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CleanupSummaryRow("Large files (>50 MB)", data.largeFiles.size) { onOpenCleanup(AnalyzerTab.LARGE) }
                CleanupSummaryRow("Duplicate finder", data.duplicateGroups.size) { onOpenCleanup(AnalyzerTab.DUPLICATES) }
                CleanupSummaryRow("Empty folders", data.emptyFolders.size) { onOpenCleanup(AnalyzerTab.EMPTY) }
                CleanupSummaryRow("Old files (>6 mo)", data.oldFiles.size) { onOpenCleanup(AnalyzerTab.OLD) }
                CleanupSummaryRow("Unused APKs", data.unusedApks.size) { onOpenCleanup(AnalyzerTab.APKS) }
                CleanupSummaryRow("Downloads review", data.unnecessaryDownloads.size) { onOpenCleanup(AnalyzerTab.DOWNLOADS) }
            }
        }
    }
}

@Composable
private fun CleanupSummaryRow(
    label: String,
    count: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = "$count",
            style = KrypticMonoStyle.copy(fontWeight = FontWeight.SemiBold),
            color = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CleanupItemsList(
    items: List<ExplorerItem>,
    emptyText: String,
    selectedKeys: Set<String>,
    onToggleSelect: (String) -> Unit,
    onSelectionChange: (Set<String>) -> Unit,
    onSelectAllToggle: () -> Unit,
    onOpenItem: (ExplorerItem) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    if (items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    val allSelected = remember(items, selectedKeys) {
        items.isNotEmpty() && items.all { it.key in selectedKeys }
    }
    val itemKeys = remember(items) { items.map { it.key } }
    val isSelectionMode = selectedKeys.isNotEmpty()
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${items.size} item(s)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onSelectAllToggle,
                modifier = Modifier.testTag("analyzer_select_all_button")
            ) {
                Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (allSelected) "Clear all" else "Select all")
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .dragSelectOnLongPress(
                    listState = listState,
                    itemKeysByIndex = itemKeys,
                    selectedKeys = selectedKeys,
                    onSelectionChange = onSelectionChange,
                    haptics = haptics
                ),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items, key = { it.key }) { item ->
                val checked = item.key in selectedKeys
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                            else MaterialTheme.colorScheme.surfaceContainerLow
                        )
                        .combinedClickable(
                            onClick = {
                                if (isSelectionMode) onToggleSelect(item.key) else onOpenItem(item)
                            },
                            onLongClick = { onToggleSelect(item.key) }
                        )
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { onToggleSelect(item.key) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (item.isDirectory) "Folder" else "${ExplorerFormatters.formatSize(context, item.sizeBytes)} · ${ExplorerFormatters.formatRelativeDate(item.lastModifiedMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!item.isDirectory) {
                        Spacer(Modifier.width(8.dp))
                        MicroTypeBadge(item.extensionBadge)
                    }
                    Spacer(Modifier.width(8.dp))
                }
            }
        }
    }
}
