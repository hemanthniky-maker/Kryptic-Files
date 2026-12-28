package com.example.explorer.viewers

import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.formatTimecode
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.delay

@Composable
fun VideoPlayerScreen(
    uri: Uri,
    title: String,
    onBack: () -> Unit,
    onEditInTab2: (Uri) -> Unit,
    onOpenWith: (() -> Unit)? = null,
    onMoveToTrash: (() -> Unit)? = null,
    onCopyTo: (() -> Unit)? = null,
    onMoveTo: (() -> Unit)? = null,
    onMoveToVault: (() -> Unit)? = null,
    onDeletePermanently: (() -> Unit)? = null,
    onFileInfo: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val activity = context as? Activity

    var subtitleUri by remember { mutableStateOf<Uri?>(null) }
    var speed by remember { mutableFloatStateOf(1f) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(1L) }
    var showControls by remember { mutableStateOf(true) }
    var overflowOpen by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }

    val srtPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { picked ->
        if (picked != null) subtitleUri = picked
    }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }

    LaunchedEffect(uri, subtitleUri) {
        val prevPos = player.currentPosition.coerceAtLeast(0L)
        val itemBuilder = MediaItem.Builder().setUri(uri)
        subtitleUri?.let { sub ->
            val subConfig = MediaItem.SubtitleConfiguration.Builder(sub)
                .setMimeType(MimeTypes.APPLICATION_SUBRIP)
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
            .pointerInput(Unit) {
                detectTapGestures(onTap = { showControls = !showControls })
            }
    ) {
        // Full-bleed edge-to-edge video surface
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.editor_player_view, null, false) as PlayerView).apply {
                    this.player = player
                    this.useController = false
                }
            },
            update = { pv -> if (pv.player !== player) pv.player = player },
            modifier = Modifier.fillMaxSize()
        )

        // Minimal transparent top bar matching reference (< on left, ⋮ menu on right)
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)
                        )
                    )
                    .height(64.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("video_player_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                Box {
                    IconButton(onClick = { overflowOpen = true }, modifier = Modifier.testTag("video_player_more")) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = Color.White)
                    }
                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit in Editor", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) },
                            onClick = {
                                overflowOpen = false
                                onEditInTab2(uri)
                            }
                        )
                        if (onOpenWith != null) {
                            DropdownMenuItem(
                                text = { Text("Open with") },
                                onClick = { overflowOpen = false; onOpenWith() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (subtitleUri != null) "Change subtitles" else "Load subtitles (SRT)") },
                            onClick = {
                                overflowOpen = false
                                srtPicker.launch(arrayOf("application/x-subrip", "text/plain", "*/*"))
                            }
                        )
                        if (onMoveToTrash != null) {
                            DropdownMenuItem(
                                text = { Text("Move to Trash") },
                                onClick = { overflowOpen = false; onMoveToTrash() }
                            )
                        }
                        if (onMoveTo != null) {
                            DropdownMenuItem(
                                text = { Text("Move to") },
                                onClick = { overflowOpen = false; onMoveTo() }
                            )
                        }
                        if (onCopyTo != null) {
                            DropdownMenuItem(
                                text = { Text("Copy to") },
                                onClick = { overflowOpen = false; onCopyTo() }
                            )
                        }
                        if (onMoveToVault != null) {
                            DropdownMenuItem(
                                text = { Text("Move to Safe folder") },
                                onClick = { overflowOpen = false; onMoveToVault() }
                            )
                        }
                        if (onDeletePermanently != null) {
                            DropdownMenuItem(
                                text = { Text("Delete permanently", color = MaterialTheme.colorScheme.error) },
                                onClick = { overflowOpen = false; confirmDelete = true }
                            )
                        }
                        if (onFileInfo != null) {
                            DropdownMenuItem(
                                text = { Text("File info") },
                                onClick = { overflowOpen = false; onFileInfo() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Playback speed  ·  ${speed}x") },
                            onClick = { overflowOpen = false; showSpeedDialog = true }
                        )
                    }
                }
            }
        }

        // Minimal floating bottom controls matching reference
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                        onValueChange = { player.seekTo(it.toLong()) },
                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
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
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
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

    if (confirmDelete && onDeletePermanently != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete video?") },
            text = { Text("\"$title\" will be permanently removed.") },
            confirmButton = {
                TextButton(
                    onClick = { confirmDelete = false; onDeletePermanently() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}
