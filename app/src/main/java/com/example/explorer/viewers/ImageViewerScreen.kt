package com.example.explorer.viewers

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import com.example.model.ExplorerItem
import kotlinx.coroutines.delay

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
    onMoveToTrash: ((ExplorerItem) -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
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
    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, (itemList.size - 1).coerceAtLeast(0))) }
    var scale by remember(currentIndex) { mutableFloatStateOf(1f) }
    var offset by remember(currentIndex) { mutableStateOf(Offset.Zero) }
    var rotation by remember(currentIndex) { mutableFloatStateOf(0f) }
    var slideshowActive by remember { mutableStateOf(false) }
    var showChrome by remember { mutableStateOf(true) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val active = itemList.getOrNull(currentIndex)
    if (active == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    LaunchedEffect(slideshowActive, itemList.size) {
        if (!slideshowActive || itemList.size <= 1) return@LaunchedEffect
        while (slideshowActive) {
            delay(3200L)
            currentIndex = (currentIndex + 1) % itemList.size
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { showChrome = !showChrome })
            }
    ) {
        AsyncImage(
            model = active.uri,
            imageLoader = imageLoader,
            contentDescription = active.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(currentIndex) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = nextScale
                        offset = if (nextScale > 1.02f) offset + pan else Offset.Zero
                    }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                    rotationZ = rotation
                }
        )

        // Clean top bar matching reference (<  39/1,241   i)
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(Color.Black.copy(alpha = 0.65f))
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

        // Clean bottom action bar matching reference (Share | Edit | Delete | More)
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ViewerBottomAction(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    onClick = { onShare(active.uri) }
                )
                ViewerBottomAction(
                    icon = Icons.Rounded.Edit,
                    label = "Edit",
                    onClick = { onEditImage(active) },
                    modifier = Modifier.testTag("image_viewer_edit")
                )
                if (onDelete != null) {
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
                    DropdownMenu(expanded = moreMenuOpen, onDismissRequest = { moreMenuOpen = false }) {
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
                                    currentIndex = (currentIndex + 1) % itemList.size
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Previous photo") },
                                onClick = {
                                    moreMenuOpen = false
                                    currentIndex = if (currentIndex == 0) itemList.lastIndex else currentIndex - 1
                                }
                            )
                        }
                        if (onOpenExternally != null) {
                            DropdownMenuItem(
                                text = { Text("Open with") },
                                onClick = {
                                    moreMenuOpen = false
                                    onOpenExternally(active)
                                }
                            )
                        }
                        if (onMoveToTrash != null) {
                            DropdownMenuItem(
                                text = { Text("Move to Trash") },
                                onClick = {
                                    moreMenuOpen = false
                                    onMoveToTrash(active)
                                    val updated = itemList.filterNot { it.key == active.key }
                                    itemList = updated
                                    if (updated.isEmpty()) onBack()
                                    else currentIndex = currentIndex.coerceIn(0, updated.lastIndex)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete photo?") },
            text = { Text("\"${active.name}\" will be permanently removed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete(active)
                        val updated = itemList.filterNot { it.key == active.key }
                        itemList = updated
                        if (updated.isEmpty()) onBack()
                        else currentIndex = currentIndex.coerceIn(0, updated.lastIndex)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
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
