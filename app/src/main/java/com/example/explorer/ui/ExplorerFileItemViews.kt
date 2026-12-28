package com.example.explorer.ui

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.ExplorerRepository
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.storage.FileProperties
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val previewBitmapCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

private suspend fun loadRichThumbnail(context: Context, item: ExplorerItem): Bitmap? {
    if (item.isDirectory) return null
    val key = "rich_${item.key}_${item.lastModifiedMs}"
    previewBitmapCache.get(key)?.let { return it }

    val bmp: Bitmap? = withContext(Dispatchers.IO) {
        when (item.fileType) {
            ExplorerFileType.VIDEO -> {
                ExplorerRepository.loadThumbnail(context, item)
            }
            ExplorerFileType.AUDIO -> {
                val retriever = MediaMetadataRetriever()
                try {
                    if (item.uri.scheme == "file" && item.uri.path != null) {
                        retriever.setDataSource(item.uri.path)
                    } else {
                        retriever.setDataSource(context, item.uri)
                    }
                    val bytes = retriever.embeddedPicture
                    if (bytes != null && bytes.isNotEmpty()) {
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } else null
                } catch (_: Throwable) {
                    null
                } finally {
                    runCatching { retriever.release() }
                }
            }
            ExplorerFileType.APK -> {
                runCatching {
                    val path = if (item.uri.scheme == "file") item.uri.path else null
                    if (!path.isNullOrBlank() && File(path).exists()) {
                        val pm = context.packageManager
                        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(0))
                        } else {
                            @Suppress("DEPRECATION")
                            pm.getPackageArchiveInfo(path, 0)
                        }
                        val appInfo = info?.applicationInfo ?: return@runCatching null
                        appInfo.sourceDir = path
                        appInfo.publicSourceDir = path
                        appInfo.loadIcon(pm).toBitmap(128, 128)
                    } else null
                }.getOrNull()
            }
            ExplorerFileType.DOCUMENT -> {
                val isPdf = item.extensionBadge.equals("PDF", ignoreCase = true) ||
                    item.mimeType == "application/pdf" ||
                    item.name.endsWith(".pdf", ignoreCase = true)
                if (!isPdf) return@withContext null
                runCatching {
                    val pfd: ParcelFileDescriptor? = if (item.uri.scheme == "file" && item.uri.path != null) {
                        ParcelFileDescriptor.open(File(item.uri.path!!), ParcelFileDescriptor.MODE_READ_ONLY)
                    } else {
                        context.contentResolver.openFileDescriptor(item.uri, "r")
                    }
                    pfd?.use { descriptor ->
                        PdfRenderer(descriptor).use { renderer ->
                            if (renderer.pageCount <= 0) return@runCatching null
                            renderer.openPage(0).use { page ->
                                val targetW = 220
                                val scale = targetW.toFloat() / page.width.coerceAtLeast(1)
                                val targetH = (page.height * scale).toInt().coerceIn(120, 340)
                                val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                                out.eraseColor(AndroidColor.WHITE)
                                page.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                out
                            }
                        }
                    }
                }.getOrNull()
            }
            else -> null
        }
    }

    if (bmp != null) {
        previewBitmapCache.put(key, bmp)
    }
    return bmp
}

private fun fileTypeFallbackIcon(item: ExplorerItem): ImageVector = when {
    item.isDirectory -> Icons.Rounded.Folder
    item.fileType == ExplorerFileType.IMAGE -> Icons.Rounded.Image
    item.fileType == ExplorerFileType.VIDEO -> Icons.Rounded.Videocam
    item.fileType == ExplorerFileType.AUDIO -> Icons.Rounded.AudioFile
    item.fileType == ExplorerFileType.APK -> Icons.Rounded.Android
    item.fileType == ExplorerFileType.ARCHIVE -> Icons.Rounded.FolderZip
    item.fileType == ExplorerFileType.DOCUMENT -> Icons.Rounded.Description
    else -> Icons.Rounded.InsertDriveFile
}

@Composable
fun ExplorerFileThumb(
    item: ExplorerItem,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    showBadgeOverlay: Boolean = false
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(cornerRadius)
    val shouldLoadRich = !item.isDirectory && !item.isImage && (
        item.isVideo ||
            item.fileType == ExplorerFileType.AUDIO ||
            item.fileType == ExplorerFileType.APK ||
            item.name.endsWith(".pdf", ignoreCase = true) ||
            item.mimeType == "application/pdf"
        )

    var richBmp by remember(item.key, item.lastModifiedMs) {
        mutableStateOf(
            if (shouldLoadRich) previewBitmapCache.get("rich_${item.key}_${item.lastModifiedMs}") else null
        )
    }

    LaunchedEffect(item.key, item.lastModifiedMs, shouldLoadRich) {
        if (shouldLoadRich && richBmp == null) {
            richBmp = loadRichThumbnail(context, item)
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        when {
            item.isImage -> {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.uri)
                        .crossfade(true)
                        .size(320)
                        .build(),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            richBmp != null -> {
                Image(
                    bitmap = richBmp!!.asImageBitmap(),
                    contentDescription = item.name,
                    contentScale = if (item.fileType == ExplorerFileType.APK) ContentScale.Fit else ContentScale.Crop,
                    modifier = if (item.fileType == ExplorerFileType.APK) {
                        Modifier.fillMaxSize().padding(6.dp)
                    } else {
                        Modifier.fillMaxSize()
                    }
                )
                if (item.isVideo) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            else -> {
                Icon(
                    imageVector = fileTypeFallbackIcon(item),
                    contentDescription = item.name,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        if (showBadgeOverlay && !item.isDirectory && item.extensionBadge.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = item.extensionBadge.take(4).uppercase(),
                    color = Color.White,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun GridColumnsMenuButton(
    viewMode: ExplorerViewMode,
    gridColumns: Int,
    onSetViewMode: (ExplorerViewMode) -> Unit,
    onSetGridColumns: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("view_grid_columns_button")
        ) {
            Icon(
                imageVector = if (viewMode == ExplorerViewMode.LIST) {
                    Icons.Rounded.GridView
                } else {
                    Icons.AutoMirrored.Rounded.ViewList
                },
                contentDescription = "Layout & grid size",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("List view") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ViewList, contentDescription = null) },
                trailingIcon = {
                    if (viewMode == ExplorerViewMode.LIST) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                },
                onClick = {
                    onSetViewMode(ExplorerViewMode.LIST)
                    expanded = false
                }
            )
            listOf(2, 3, 4).forEach { cols ->
                DropdownMenuItem(
                    text = { Text("Grid · $cols columns") },
                    leadingIcon = { Icon(Icons.Rounded.GridView, contentDescription = null) },
                    trailingIcon = {
                        if (viewMode == ExplorerViewMode.GRID && gridColumns == cols) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    onClick = {
                        onSetGridColumns(cols)
                        onSetViewMode(ExplorerViewMode.GRID)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun CollectionSelectionTopBar(
    selectedCount: Int,
    totalCount: Int,
    onClose: () -> Unit,
    onToggleSelectAll: () -> Unit
) {
    val allSelected = totalCount > 0 && selectedCount >= totalCount
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose, modifier = Modifier.testTag("collection_selection_close")) {
            Icon(Icons.Rounded.Close, contentDescription = "Cancel selection")
        }
        Text(
            text = "$selectedCount selected",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.weight(1f)
        )
        TextButton(
            onClick = onToggleSelectAll,
            modifier = Modifier.testTag("collection_select_all_button")
        ) {
            Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (allSelected) "Clear" else "Select all")
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionListRow(
    item: ExplorerItem,
    selected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val context = LocalContext.current
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Not selected",
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(22.dp)
            )
        }

        ExplorerFileThumb(
            item = item,
            cornerRadius = 10.dp,
            showBadgeOverlay = false,
            modifier = Modifier.size(56.dp)
        )

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${ExplorerFormatters.formatSize(context, item.sizeBytes)} · ${ExplorerFormatters.formatRelativeDate(item.lastModifiedMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }

        if (!isSelectionMode) {
            IconButton(onClick = onMoreClick) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Actions",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionGridTile(
    item: ExplorerItem,
    selected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val context = LocalContext.current
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .then(
                if (selected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            ExplorerFileThumb(
                item = item,
                cornerRadius = 8.dp,
                showBadgeOverlay = true,
                modifier = Modifier.fillMaxSize()
            )
            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (selected) "Selected" else "Not selected",
                        tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = ExplorerFormatters.formatSize(context, item.sizeBytes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CollectionSelectionBar(
    selectedItems: List<ExplorerItem>,
    onEdit: ((ExplorerItem) -> Unit)? = null,
    onCopy: ((List<ExplorerItem>) -> Unit)? = null,
    onCut: ((List<ExplorerItem>) -> Unit)? = null,
    onZip: ((List<ExplorerItem>) -> Unit)? = null,
    onShare: ((List<Uri>) -> Unit)? = null,
    onTrash: ((List<ExplorerItem>) -> Unit)? = null,
    onDelete: ((List<ExplorerItem>) -> Unit)? = null,
    onImagesToPdf: ((List<ExplorerItem>) -> Unit)? = null,
    onMergePdfs: ((List<ExplorerItem>) -> Unit)? = null,
    onBatchConvertImages: ((List<ExplorerItem>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (selectedItems.isEmpty()) return
    var confirmDelete by remember { mutableStateOf(false) }

    val singleEditable = selectedItems.singleOrNull()?.takeIf { it.isImage || it.isVideo }
    val selectedImages = remember(selectedItems) { selectedItems.filter { it.isImage } }
    val selectedPdfs = remember(selectedItems) {
        selectedItems.filter { !it.isDirectory && (it.name.endsWith(".pdf", ignoreCase = true) || it.mimeType == "application/pdf") }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (singleEditable != null && onEdit != null) {
                SelectionActionPill(
                    icon = Icons.Rounded.Edit,
                    label = "Edit",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = { onEdit(singleEditable) }
                )
            }
            if (onCopy != null) {
                SelectionActionPill(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Copy",
                    onClick = { onCopy(selectedItems) }
                )
            }
            if (onCut != null) {
                SelectionActionPill(
                    icon = Icons.Rounded.ContentCut,
                    label = "Move",
                    onClick = { onCut(selectedItems) }
                )
            }
            if (onZip != null) {
                SelectionActionPill(
                    icon = Icons.Rounded.FolderZip,
                    label = "Zip",
                    onClick = { onZip(selectedItems) }
                )
            }
            if (selectedImages.isNotEmpty() && selectedImages.size == selectedItems.size && onImagesToPdf != null) {
                SelectionActionPill(
                    icon = Icons.Rounded.PictureAsPdf,
                    label = "To PDF",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = { onImagesToPdf(selectedImages) }
                )
            }
            if (selectedImages.size >= 2 && selectedImages.size == selectedItems.size && onBatchConvertImages != null) {
                SelectionActionPill(
                    icon = Icons.Rounded.Transform,
                    label = "Convert",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = { onBatchConvertImages(selectedImages) }
                )
            }
            if (selectedPdfs.size >= 2 && selectedPdfs.size == selectedItems.size && onMergePdfs != null) {
                SelectionActionPill(
                    icon = Icons.Rounded.PictureAsPdf,
                    label = "Merge PDF",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = { onMergePdfs(selectedPdfs) }
                )
            }
            if (onShare != null) {
                SelectionActionPill(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    onClick = { onShare(selectedItems.map { it.uri }) }
                )
            }
            if (onTrash != null || onDelete != null) {
                SelectionActionPill(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { confirmDelete = true }
                )
            }
        }
    }

    if (confirmDelete && (onTrash != null || onDelete != null)) {
        DeleteChoiceDialog(
            title = if (selectedItems.size == 1) "Delete \"${selectedItems.first().name}\"?" else "Delete ${selectedItems.size} items?",
            message = "Choose whether to move selected item(s) to Trash or permanently delete them from storage.",
            onDismiss = { confirmDelete = false },
            onMoveToTrash = onTrash?.let { cb ->
                {
                    confirmDelete = false
                    cb(selectedItems)
                }
            },
            onDeletePermanently = onDelete?.let { cb ->
                {
                    confirmDelete = false
                    cb(selectedItems)
                }
            }
        )
    }
}

@Composable
fun DeleteChoiceDialog(
    title: String,
    message: String = "",
    onDismiss: () -> Unit,
    onMoveToTrash: (() -> Unit)? = null,
    onDeletePermanently: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (message.isNotBlank()) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onMoveToTrash != null) {
                    Surface(
                        onClick = onMoveToTrash,
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_choice_move_to_trash")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Move to Trash",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (onDeletePermanently != null) {
                    Surface(
                        onClick = onDeletePermanently,
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_choice_permanent")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Rounded.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Delete permanently",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
fun KrypticConfirmDeleteDialog(
    title: String,
    confirmLabel: String = "Delete permanently",
    message: String = "",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = if (message.isNotBlank()) {
            {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else null,
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_permanent_delete_button")
            ) {
                Text(confirmLabel, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun SelectionActionPill(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
fun ExplorerFilePropertiesDialog(
    props: FileProperties,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(props.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PropertyLine("Path", props.path)
                PropertyLine("Type", props.mimeType.ifBlank { if (props.isDirectory) "Folder" else "File" })
                PropertyLine(
                    "Size",
                    if (props.isDirectory) "${props.childCount} item(s)"
                    else ExplorerFormatters.formatSize(context, props.sizeBytes)
                )
                PropertyLine("Modified", ExplorerFormatters.formatRelativeDate(props.lastModifiedMs))
                PropertyLine("Source", props.sourceKind.name)
                PropertyLine("Writable", if (props.isWritable) "Yes" else "Read-only")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun PropertyLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun ExplorerQuickActionsDialog(
    item: ExplorerItem,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onZip: () -> Unit,
    onInfo: () -> Unit,
    onTrash: () -> Unit,
    onDelete: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        DeleteChoiceDialog(
            title = "Delete \"${item.name}\"?",
            onDismiss = { confirmDelete = false },
            onMoveToTrash = {
                confirmDelete = false
                onDismiss()
                onTrash()
            },
            onDeletePermanently = {
                confirmDelete = false
                onDismiss()
                onDelete()
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                QuickActionRow(icon = Icons.Rounded.InsertDriveFile, label = "Open") { onDismiss(); onOpen() }
                if (onEdit != null) {
                    QuickActionRow(
                        icon = Icons.Rounded.Edit,
                        label = if (item.isVideo) "Edit in Editor" else "Edit image",
                        tint = MaterialTheme.colorScheme.primary
                    ) { onDismiss(); onEdit() }
                }
                QuickActionRow(icon = Icons.Rounded.Share, label = "Share") { onDismiss(); onShare() }
                QuickActionRow(icon = Icons.Rounded.ContentCopy, label = "Copy") { onDismiss(); onCopy() }
                QuickActionRow(icon = Icons.Rounded.ContentCut, label = "Move") { onDismiss(); onCut() }
                QuickActionRow(icon = Icons.Rounded.FolderZip, label = "Compress to ZIP") { onDismiss(); onZip() }
                QuickActionRow(icon = Icons.AutoMirrored.Rounded.DriveFileMove, label = "File info") { onDismiss(); onInfo() }
                QuickActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete",
                    tint = MaterialTheme.colorScheme.error
                ) { confirmDelete = true }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun QuickActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = tint)
    }
}
