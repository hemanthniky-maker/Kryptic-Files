package com.example.explorer.viewers

import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.storage.DirectSaveHelper
import com.example.explorer.ui.DeleteChoiceDialog
import com.example.explorer.ui.InAppFilePickerDialog
import com.example.explorer.utilities.MediaUtilitiesRepository
import com.example.ui.components.formatTimecode
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun VideoPlayerScreen(
    uri: Uri,
    title: String,
    videoList: List<Pair<Uri, String>> = emptyList(),
    onBack: () -> Unit,
    onEditInTab2: (Uri) -> Unit,
    onOpenWith: ((Uri) -> Unit)? = null,
    onMoveToTrash: ((Uri, String) -> Unit)? = null,
    onCopyTo: ((Uri, String) -> Unit)? = null,
    onMoveTo: ((Uri, String) -> Unit)? = null,
    onMoveToVault: ((Uri, String) -> Unit)? = null,
    onDeletePermanently: ((Uri, String) -> Unit)? = null,
    onFileInfo: ((Uri, String) -> Unit)? = null,
    mediaUtilitiesRepository: MediaUtilitiesRepository? = null,
    onFilesChanged: (() -> Unit)? = null,
    onNotify: ((String) -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = context as? Activity

    val effectiveList = remember(videoList, uri, title) {
        if (videoList.isNotEmpty()) videoList else listOf(uri to title)
    }
    var activeUri by remember(uri) { mutableStateOf(uri) }
    var activeTitle by remember(uri, title) { mutableStateOf(title) }
    val activeIdx = remember(effectiveList, activeUri) {
        effectiveList.indexOfFirst { it.first == activeUri }.coerceAtLeast(0)
    }

    var subtitleUri by remember(activeUri) { mutableStateOf<Uri?>(null) }
    var showSrtPicker by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(1L) }
    var showControls by remember { mutableStateOf(true) }
    var overflowOpen by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showConvertDialog by remember { mutableStateOf(false) }
    var processingLabel by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }

    var videoScale by remember(activeUri) { mutableFloatStateOf(1f) }
    var videoOffset by remember(activeUri) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun switchVideo(delta: Int) {
        if (effectiveList.size <= 1) return
        val nextIdx = (activeIdx + delta).coerceIn(0, effectiveList.lastIndex)
        if (nextIdx != activeIdx) {
            val (nextUri, nextTitle) = effectiveList[nextIdx]
            activeUri = nextUri
            activeTitle = nextTitle
            positionMs = 0L
        }
    }

    fun clampOffset(raw: Offset, s: Float): Offset {
        if (s <= 1f || containerSize.width == 0 || containerSize.height == 0) return Offset.Zero
        val maxX = ((s - 1f) * containerSize.width) / 2f
        val maxY = ((s - 1f) * containerSize.height) / 2f
        return Offset(
            raw.x.coerceIn(-maxX, maxX),
            raw.y.coerceIn(-maxY, maxY)
        )
    }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }

    LaunchedEffect(activeUri, subtitleUri) {
        val prevPos = if (player.currentMediaItem?.localConfiguration?.uri == activeUri) {
            player.currentPosition.coerceAtLeast(0L)
        } else 0L
        val itemBuilder = MediaItem.Builder().setUri(activeUri)
        subtitleUri?.let { sub ->
            val subMime = if (sub.toString().lowercase().endsWith(".vtt")) {
                MimeTypes.TEXT_VTT
            } else {
                MimeTypes.APPLICATION_SUBRIP
            }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(sub)
                .setMimeType(subMime)
                .setLanguage("en")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            itemBuilder.setSubtitleConfigurations(listOf(subConfig))
        }
        player.setMediaItem(itemBuilder.build())
        player.prepare()
        if (prevPos > 0L) player.seekTo(prevPos)
    }

    LaunchedEffect(speed) {
        player.setPlaybackSpeed(speed)
    }

    LaunchedEffect(player) {
        while (true) {
            isPlaying = player.isPlaying
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.takeIf { it > 0L } ?: durationMs
            delay(200L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            player.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { showControls = !showControls },
                    onDoubleTap = { tapOffset ->
                        if (videoScale > 1.05f) {
                            videoScale = 1f
                            videoOffset = Offset.Zero
                        } else {
                            val target = 2f
                            val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                            val delta = (center - tapOffset) * (target - 1f) * 0.5f
                            videoScale = target
                            videoOffset = clampOffset(delta, target)
                        }
                    }
                )
            }
            .pointerInput(activeUri, effectiveList.size) {
                var accumDx = 0f
                var swiped = false
                awaitEachGesture {
                    accumDx = 0f
                    swiped = false
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val count = event.changes.count { it.pressed }
                        if (count >= 2) {
                            val z = event.calculateZoom()
                            val p = event.calculatePan()
                            val nextScale = (videoScale * z).coerceIn(1f, 4f)
                            val nextOffset = if (nextScale > 1.01f) {
                                clampOffset(videoOffset + p, nextScale)
                            } else {
                                Offset.Zero
                            }
                            videoScale = nextScale
                            videoOffset = nextOffset
                            event.changes.forEach { it.consume() }
                        } else if (videoScale > 1.02f && count == 1) {
                            val p = event.calculatePan()
                            if (p != Offset.Zero) {
                                videoOffset = clampOffset(videoOffset + p, videoScale)
                                event.changes.forEach { it.consume() }
                            }
                        } else if (count == 1 && effectiveList.size > 1 && !swiped) {
                            val p = event.calculatePan()
                            accumDx += p.x
                            if (kotlin.math.abs(accumDx) > 110f && kotlin.math.abs(p.x) > kotlin.math.abs(p.y)) {
                                swiped = true
                                switchVideo(if (accumDx < 0f) 1 else -1)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        // Full-bleed edge-to-edge video surface with zoom/pan
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.editor_player_view, null, false) as PlayerView).apply {
                    this.player = player
                    this.useController = false
                }
            },
            update = { pv -> if (pv.player !== player) pv.player = player },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = videoScale
                    scaleY = videoScale
                    translationX = videoOffset.x
                    translationY = videoOffset.y
                }
        )

        // Dark translucent top bar
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xEB0A0A0C))
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("video_player_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Text(
                        text = if (effectiveList.size > 1) "${activeIdx + 1}/${effectiveList.size} · $activeTitle" else activeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        IconButton(onClick = { overflowOpen = true }, modifier = Modifier.testTag("video_player_more")) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = overflowOpen,
                            onDismissRequest = { overflowOpen = false },
                            offset = DpOffset(x = (-10).dp, y = 4.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Edit in Editor", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    overflowOpen = false
                                    onEditInTab2(activeUri)
                                }
                            )
                        if (mediaUtilitiesRepository != null) {
                            DropdownMenuItem(
                                text = { Text("Compress video (H.264)") },
                                onClick = {
                                    overflowOpen = false
                                    player.pause()
                                    processingLabel = "Compressing video…"
                                    scope.launch {
                                        val ext = ExplorerFormatters.extensionOf(activeTitle).ifBlank { "mp4" }
                                        val res = mediaUtilitiesRepository.compressVideo(activeUri, ext, crf = 28)
                                        res.onSuccess { tmpFile ->
                                            try {
                                                val base = activeTitle.substringBeforeLast('.').ifBlank { "video" }
                                                val dir = DirectSaveHelper.resolveTargetDir(context, listOf(activeUri))
                                                val savedRes = DirectSaveHelper.copyFileToLocalDir(
                                                    context = context,
                                                    sourceFile = tmpFile,
                                                    targetDir = dir,
                                                    desiredName = "${base}_compressed.mp4"
                                                )
                                                savedRes.onSuccess { saved ->
                                                    onFilesChanged?.invoke()
                                                    onNotify?.invoke("Saved ${saved.name} to ${DirectSaveHelper.displayFolderName(dir)}")
                                                }.onFailure { err ->
                                                    onNotify?.invoke(err.message ?: "Save failed")
                                                }
                                            } finally {
                                                tmpFile.delete()
                                            }
                                        }.onFailure { err ->
                                            onNotify?.invoke(err.message ?: "Video compression failed")
                                        }
                                        processingLabel = null
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Convert format") },
                                onClick = {
                                    overflowOpen = false
                                    showConvertDialog = true
                                }
                            )
                        }
                        if (onOpenWith != null) {
                            DropdownMenuItem(
                                text = { Text("Open with") },
                                onClick = { overflowOpen = false; onOpenWith(activeUri) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (subtitleUri != null) "Change subtitles" else "Load subtitles (SRT)") },
                            onClick = {
                                overflowOpen = false
                                showSrtPicker = true
                            }
                        )
                        if (onMoveTo != null) {
                            DropdownMenuItem(
                                text = { Text("Move to") },
                                onClick = { overflowOpen = false; onMoveTo(activeUri, activeTitle) }
                            )
                        }
                        if (onCopyTo != null) {
                            DropdownMenuItem(
                                text = { Text("Copy to") },
                                onClick = { overflowOpen = false; onCopyTo(activeUri, activeTitle) }
                            )
                        }
                        if (onMoveToVault != null) {
                            DropdownMenuItem(
                                text = { Text("Move to Vault") },
                                onClick = { overflowOpen = false; onMoveToVault(activeUri, activeTitle) }
                            )
                        }
                        if (onMoveToTrash != null || onDeletePermanently != null) {
                            DropdownMenuItem(
                                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                onClick = { overflowOpen = false; confirmDelete = true }
                            )
                        }
                        if (onFileInfo != null) {
                            DropdownMenuItem(
                                text = { Text("File info") },
                                onClick = { overflowOpen = false; onFileInfo(activeUri, activeTitle) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Playback speed  ·  ${speed}x") },
                            onClick = { overflowOpen = false; showSpeedDialog = true }
                        )
                    }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(Color.White.copy(alpha = 0.14f))
                )
            }
        }

        // Dark translucent bottom player controls
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xEB0A0A0C))
                    .navigationBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(Color.White.copy(alpha = 0.14f))
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatTimecode(positionMs),
                        style = KrypticMonoStyle.copy(fontSize = 11.sp),
                        color = Color.White
                    )
                    Spacer(Modifier.width(10.dp))
                    SlimVideoSeekBar(
                        progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                        onSeekFraction = { frac ->
                            val targetMs = (frac * durationMs.toFloat()).toLong().coerceIn(0L, durationMs)
                            positionMs = targetMs
                            player.seekTo(targetMs)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = formatTimecode(durationMs),
                        style = KrypticMonoStyle.copy(fontSize = 11.sp),
                        color = Color.White
                    )
                    IconButton(
                        onClick = {
                            isLandscape = !isLandscape
                            activity?.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.ScreenRotation, contentDescription = "Rotate", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }

                // Centered -10s | Play/Pause | +10s
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L)) },
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(Icons.Rounded.Replay10, contentDescription = "Back 10 seconds", tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.width(24.dp))
                    Surface(
                        onClick = {
                            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                            if (player.isPlaying) player.pause() else player.play()
                        },
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier.size(62.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color(0xFF1A1412),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(24.dp))
                    IconButton(
                        onClick = { player.seekTo((player.currentPosition + 10_000L).coerceAtMost(durationMs)) },
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                }
                }
            }
        }
    }

    if (showSpeedDialog) {
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Playback speed") },
            text = {
                Column {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { s ->
                        TextButton(
                            onClick = { speed = s; showSpeedDialog = false },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${s}x",
                                color = if (kotlin.math.abs(speed - s) < 0.05f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (kotlin.math.abs(speed - s) < 0.05f) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text("Close") }
            }
        )
    }

    if (showConvertDialog && mediaUtilitiesRepository != null) {
        var targetExt by remember { mutableStateOf("mp3") }
        AlertDialog(
            onDismissRequest = { showConvertDialog = false },
            title = { Text("Convert media") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Saves the converted file directly in the same folder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("mp3", "m4a", "wav").forEach { fmt ->
                            FilterChip(
                                selected = targetExt == fmt,
                                onClick = { targetExt = fmt },
                                label = { Text(fmt.uppercase()) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("mp4", "mkv").forEach { fmt ->
                            FilterChip(
                                selected = targetExt == fmt,
                                onClick = { targetExt = fmt },
                                label = { Text(fmt.uppercase()) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = targetExt
                    showConvertDialog = false
                    player.pause()
                    processingLabel = "Converting to ${chosen.uppercase()}…"
                    scope.launch {
                        val srcExt = ExplorerFormatters.extensionOf(activeTitle).ifBlank { "mp4" }
                        val res = mediaUtilitiesRepository.convertMedia(activeUri, srcExt, chosen)
                        res.onSuccess { tmpFile ->
                            try {
                                val base = activeTitle.substringBeforeLast('.').ifBlank { "media" }
                                val dir = DirectSaveHelper.resolveTargetDir(context, listOf(activeUri))
                                val savedRes = DirectSaveHelper.copyFileToLocalDir(
                                    context = context,
                                    sourceFile = tmpFile,
                                    targetDir = dir,
                                    desiredName = "${base}.$chosen"
                                )
                                savedRes.onSuccess { saved ->
                                    onFilesChanged?.invoke()
                                    onNotify?.invoke("Saved ${saved.name} to ${DirectSaveHelper.displayFolderName(dir)}")
                                }.onFailure { err ->
                                    onNotify?.invoke(err.message ?: "Save failed")
                                }
                            } finally {
                                tmpFile.delete()
                            }
                        }.onFailure { err ->
                            onNotify?.invoke(err.message ?: "Conversion failed")
                        }
                        processingLabel = null
                    }
                }) { Text("Convert") }
            },
            dismissButton = {
                TextButton(onClick = { showConvertDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (processingLabel != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Working…") },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Text(processingLabel.orEmpty())
                }
            },
            confirmButton = {}
        )
    }

    if (confirmDelete && (onMoveToTrash != null || onDeletePermanently != null)) {
        DeleteChoiceDialog(
            title = "Delete \"$activeTitle\"?",
            onDismiss = { confirmDelete = false },
            onMoveToTrash = onMoveToTrash?.let { cb ->
                { confirmDelete = false; cb(activeUri, activeTitle) }
            },
            onDeletePermanently = onDeletePermanently?.let { cb ->
                { confirmDelete = false; cb(activeUri, activeTitle) }
            }
        )
    }

    if (showSrtPicker) {
        InAppFilePickerDialog(
            title = "Select subtitles (.srt / .vtt)",
            allowMultiple = false,
            allowedExtensions = setOf("srt", "vtt"),
            onDismiss = { showSrtPicker = false },
            onConfirmFiles = { files ->
                showSrtPicker = false
                files.firstOrNull()?.let { f ->
                    subtitleUri = Uri.fromFile(f)
                    onNotify?.invoke("Loaded ${f.name}")
                }
            }
        )
    }
}

/**
 * Hairline sleek seekbar with generous invisible 36.dp vertical touch target
 * and crisp thumb that gently expands while scrubbing.
 */
@Composable
private fun SlimVideoSeekBar(
    progress: Float,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress) }
    val shown = (if (dragging) dragFraction else progress).coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .height(36.dp)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    if (size.width > 0) {
                        onSeekFraction((pos.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { pos ->
                        dragging = true
                        if (size.width > 0) {
                            dragFraction = (pos.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSeekFraction(dragFraction)
                        }
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        if (size.width > 0) {
                            dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSeekFraction(dragFraction)
                        }
                    }
                )
            }
    ) {
        val trackHeight = 2.5.dp.toPx()
        val cy = size.height / 2f
        val thumbRadius = (if (dragging) 7.dp else 5.dp).toPx()
        val startX = thumbRadius
        val endX = (size.width - thumbRadius).coerceAtLeast(startX)
        val span = (endX - startX).coerceAtLeast(1f)
        val thumbX = startX + span * shown

        // Inactive track
        drawRoundRect(
            color = Color.White.copy(alpha = 0.30f),
            topLeft = Offset(startX, cy - trackHeight / 2f),
            size = Size(span, trackHeight),
            cornerRadius = CornerRadius(trackHeight, trackHeight)
        )
        // Active track
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(startX, cy - trackHeight / 2f),
            size = Size((thumbX - startX).coerceAtLeast(0f), trackHeight),
            cornerRadius = CornerRadius(trackHeight, trackHeight)
        )
        // Crisp thumb dot
        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = Offset(thumbX, cy)
        )
    }
}
