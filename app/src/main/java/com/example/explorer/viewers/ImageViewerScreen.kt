package com.example.explorer.viewers

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import com.example.explorer.storage.DirectSaveHelper
import com.example.explorer.ui.DeleteChoiceDialog
import com.example.explorer.utilities.ImageOutputFormat
import com.example.explorer.utilities.ImageProcessOptions
import com.example.explorer.utilities.ImageUtilitiesRepository
import com.example.model.ExplorerItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ImageViewerScreen(
    items: List<ExplorerItem>,
    initialIndex: Int,
    onBack: () -> Unit,
    onShare: (Uri) -> Unit,
    onEditImage: (ExplorerItem) -> Unit,
    onInfo: ((ExplorerItem) -> Unit)? = null,
    onDelete: ((ExplorerItem) -> Unit)? = null,
    onOpenExternally: ((ExplorerItem) -> Unit)? = null,
    onMoveToTrash: ((ExplorerItem) -> Unit)? = null,
    imageUtilitiesRepository: ImageUtilitiesRepository? = null,
    onFilesChanged: (() -> Unit)? = null,
    onNotify: ((String) -> Unit)? = null,
    readOnlyPreview: Boolean = false
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val imageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(SvgDecoder.Factory())
            }
            .build()
    }

    var itemList by remember(items) { mutableStateOf(items) }
    val safeInitial = initialIndex.coerceIn(0, (itemList.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { itemList.size.coerceAtLeast(1) })
    val currentIndex = pagerState.currentPage.coerceIn(0, (itemList.size - 1).coerceAtLeast(0))

    var scale by remember(pagerState.settledPage) { mutableFloatStateOf(1f) }
    var offset by remember(pagerState.settledPage) { mutableStateOf(Offset.Zero) }
    var rotation by remember(pagerState.settledPage) { mutableFloatStateOf(0f) }
    var slideshowActive by remember { mutableStateOf(false) }
    var showChrome by remember { mutableStateOf(true) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showConvertDialog by remember { mutableStateOf(false) }
    var exifRows by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val active = itemList.getOrNull(currentIndex)
    if (active == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    LaunchedEffect(slideshowActive, itemList.size) {
        if (!slideshowActive || itemList.size <= 1) return@LaunchedEffect
        while (slideshowActive) {
            delay(3200L)
            val next = (pagerState.currentPage + 1) % itemList.size
            pagerState.animateScrollToPage(next)
        }
    }

    fun clampOffset(raw: Offset, s: Float): Offset {
        if (s <= 1.01f || containerSize.width == 0 || containerSize.height == 0) return Offset.Zero
        val maxX = (containerSize.width * (s - 1f)) / 2f
        val maxY = (containerSize.height * (s - 1f)) / 2f
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = scale <= 1.02f,
            beyondViewportPageCount = 1,
            key = { idx -> itemList.getOrNull(idx)?.key ?: "empty_$idx" },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val pageItem = itemList.getOrNull(page) ?: return@HorizontalPager
            val isCurrentPage = page == pagerState.currentPage
            val pageScale = if (isCurrentPage) scale else 1f
            val pageOffset = if (isCurrentPage) offset else Offset.Zero
            val pageRotation = if (isCurrentPage) rotation else 0f

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(pageItem.key) {
                        detectTapGestures(
                            onTap = { showChrome = !showChrome },
                            onDoubleTap = { tap ->
                                if (scale > 1.25f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    val targetScale = 2.5f
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val shifted = (center - tap) * (targetScale - 1f)
                                    scale = targetScale
                                    offset = clampOffset(shifted, targetScale)
                                }
                            }
                        )
                    }
                    .pointerInput(pageItem.key) {
                        // Pinch zoom + single-finger pan when zoomed; leaves single-finger swipes to HorizontalPager at 1x
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val pointerCount = event.changes.count { it.pressed }
                                if (pointerCount >= 2 || scale > 1.02f) {
                                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                    val nextOffset = if (nextScale > 1.02f) {
                                        clampOffset(offset + pan, nextScale)
                                    } else Offset.Zero
                                    if (nextScale != scale || nextOffset != offset) {
                                        scale = nextScale
                                        offset = nextOffset
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = pageItem.uri,
                    imageLoader = imageLoader,
                    contentDescription = pageItem.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = pageScale
                            scaleY = pageScale
                            translationX = pageOffset.x
                            translationY = pageOffset.y
                            rotationZ = pageRotation
                        }
                )
            }
        }

        // Smooth vertical gradient top overlay (no harsh horizontal band cutting across zoomed photos)
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.62f),
                                Color.Black.copy(alpha = 0.22f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("image_viewer_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Text(
                        text = if (itemList.size > 1) "${currentIndex + 1} / ${itemList.size}" else active.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    if (onInfo != null) {
                        IconButton(onClick = { onInfo(active) }, modifier = Modifier.testTag("image_viewer_info")) {
                            Icon(Icons.Rounded.Info, contentDescription = "File info", tint = Color.White)
                        }
                    }
                }
            }
        }

        // Smooth vertical gradient bottom overlay
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.34f),
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ViewerBottomAction(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        onClick = { onShare(active.uri) }
                    )
                    if (!readOnlyPreview) {
                        ViewerBottomAction(
                            icon = Icons.Rounded.Edit,
                            label = "Edit",
                            onClick = { onEditImage(active) },
                            modifier = Modifier.testTag("image_viewer_edit")
                        )
                    }
                    if (!readOnlyPreview && (onDelete != null || onMoveToTrash != null)) {
                        ViewerBottomAction(
                            icon = Icons.Rounded.DeleteOutline,
                            label = "Delete",
                            onClick = { confirmDelete = true },
                            modifier = Modifier.testTag("image_viewer_delete")
                        )
                    }
                    Box {
                        ViewerBottomAction(
                            icon = Icons.Rounded.MoreVert,
                            label = "More",
                            onClick = { moreMenuOpen = true }
                        )
                        DropdownMenu(
                            expanded = moreMenuOpen,
                            onDismissRequest = { moreMenuOpen = false },
                            offset = DpOffset(x = (-10).dp, y = 4.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Rotate 90°") },
                                onClick = {
                                    moreMenuOpen = false
                                    rotation = (rotation + 90f) % 360f
                                }
                            )
                            if (itemList.size > 1) {
                                DropdownMenuItem(
                                    text = { Text(if (slideshowActive) "Stop slideshow" else "Slideshow") },
                                    onClick = {
                                        moreMenuOpen = false
                                        slideshowActive = !slideshowActive
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Next photo") },
                                    onClick = {
                                        moreMenuOpen = false
                                        scope.launch {
                                            pagerState.animateScrollToPage((currentIndex + 1) % itemList.size)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Previous photo") },
                                    onClick = {
                                        moreMenuOpen = false
                                        val prev = if (currentIndex == 0) itemList.lastIndex else currentIndex - 1
                                        scope.launch { pagerState.animateScrollToPage(prev) }
                                    }
                                )
                            }
                            if (imageUtilitiesRepository != null) {
                                if (!readOnlyPreview) {
                                    DropdownMenuItem(
                                        text = { Text("Convert / Compress") },
                                        onClick = {
                                            moreMenuOpen = false
                                            showConvertDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Set as wallpaper") },
                                        onClick = {
                                            moreMenuOpen = false
                                            scope.launch {
                                                imageUtilitiesRepository.setWallpaper(active.uri)
                                                    .onSuccess { onNotify?.invoke("Wallpaper updated") }
                                                    .onFailure { onNotify?.invoke(it.message ?: "Failed") }
                                            }
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("EXIF metadata") },
                                    onClick = {
                                        moreMenuOpen = false
                                        scope.launch {
                                            exifRows = imageUtilitiesRepository.readExifMetadata(active.uri)
                                        }
                                    }
                                )
                            }
                            if (!readOnlyPreview && onOpenExternally != null) {
                                DropdownMenuItem(
                                    text = { Text("Open with") },
                                    onClick = {
                                        moreMenuOpen = false
                                        onOpenExternally(active)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete && (onDelete != null || onMoveToTrash != null)) {
        DeleteChoiceDialog(
            title = "Delete \"${active.name}\"?",
            onDismiss = { confirmDelete = false },
            onMoveToTrash = onMoveToTrash?.let { cb ->
                {
                    confirmDelete = false
                    cb(active)
                    val updated = itemList.filterNot { it.key == active.key }
                    itemList = updated
                    if (updated.isEmpty()) onBack()
                    else {
                        val target = currentIndex.coerceIn(0, updated.lastIndex)
                        scope.launch { pagerState.scrollToPage(target) }
                    }
                }
            },
            onDeletePermanently = onDelete?.let { cb ->
                {
                    confirmDelete = false
                    cb(active)
                    val updated = itemList.filterNot { it.key == active.key }
                    itemList = updated
                    if (updated.isEmpty()) onBack()
                    else {
                        val target = currentIndex.coerceIn(0, updated.lastIndex)
                        scope.launch { pagerState.scrollToPage(target) }
                    }
                }
            }
        )
    }

    if (showConvertDialog && imageUtilitiesRepository != null) {
        var fmt by remember { mutableStateOf(ImageOutputFormat.JPEG) }
        var quality by remember { mutableIntStateOf(82) }
        var maxDim by remember { mutableStateOf("") }
        var rot by remember { mutableIntStateOf(0) }
        var cropSq by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showConvertDialog = false },
            title = { Text("Convert / Compress") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ImageOutputFormat.entries.forEach { f ->
                            FilterChip(selected = fmt == f, onClick = { fmt = f }, label = { Text(f.label) })
                        }
                    }
                    Text("Quality: $quality%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = quality.toFloat(), onValueChange = { quality = it.toInt() }, valueRange = 20f..100f)
                    OutlinedTextField(
                        value = maxDim,
                        onValueChange = { maxDim = it.filter(Char::isDigit) },
                        label = { Text("Max dimension px (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Center square crop", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = cropSq, onCheckedChange = { cropSq = it })
                    }
                    TextButton(onClick = { rot = (rot + 90) % 360 }) {
                        Text("Rotate: ${rot}°")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showConvertDialog = false
                    scope.launch {
                        val opts = ImageProcessOptions(
                            format = fmt,
                            quality = quality,
                            maxDimensionPx = maxDim.toIntOrNull() ?: 0,
                            rotationDegrees = rot,
                            cropCenterSquare = cropSq
                        )
                        val targetDir = DirectSaveHelper.resolveTargetDir(context, active.uri)
                        imageUtilitiesRepository.processImage(active.uri, active.name, opts)
                            .onSuccess { outFile ->
                                DirectSaveHelper.copyFileToLocalDir(context, outFile, targetDir, outFile.name)
                                    .onSuccess { saved ->
                                        runCatching { outFile.delete() }
                                        onFilesChanged?.invoke()
                                        onNotify?.invoke("Saved ${saved.name} to ${DirectSaveHelper.displayFolderName(targetDir)}")
                                    }
                                    .onFailure { onNotify?.invoke(it.message ?: "Save failed") }
                            }
                            .onFailure { onNotify?.invoke(it.message ?: "Convert failed") }
                    }
                }) { Text("Save Copy") }
            },
            dismissButton = { TextButton(onClick = { showConvertDialog = false }) { Text("Cancel") } }
        )
    }

    exifRows?.let { rows ->
        AlertDialog(
            onDismissRequest = { exifRows = null },
            title = { Text("EXIF Metadata") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (rows.isEmpty()) {
                        Text("No EXIF metadata found.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        rows.forEach { (k, v) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(k, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(v, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { exifRows = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun ViewerBottomAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}
