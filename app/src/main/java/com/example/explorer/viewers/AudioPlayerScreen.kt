package com.example.explorer.viewers

import android.content.ComponentName
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.explorer.core.AudioPlaylistEntity
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.PlaylistDao
import com.example.explorer.core.PlaylistItemEntity
import com.example.explorer.storage.DirectSaveHelper
import com.example.explorer.utilities.MediaUtilitiesRepository
import com.example.ui.components.formatTimecode
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class AudioMetaInfo(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val bitrate: String
)

@Composable
fun AudioPlayerScreen(
    uri: Uri,
    fallbackTitle: String,
    playlistDao: PlaylistDao,
    onBack: () -> Unit,
    audioBackBehavior: String = "ASK",
    onSaveAudioBackBehavior: ((String) -> Unit)? = null,
    queue: List<Pair<Uri, String>> = emptyList(),
    mediaUtilitiesRepository: MediaUtilitiesRepository? = null,
    onFilesChanged: (() -> Unit)? = null,
    onNotify: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val playlists by playlistDao.observePlaylists().collectAsStateWithLifecycle(initialValue = emptyList())
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    val playlistItems by (selectedPlaylistId?.let { playlistDao.observeItems(it) }
        ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsStateWithLifecycle(initialValue = emptyList())

    var activeUri by remember(uri) { mutableStateOf(uri) }
    var activeFallbackTitle by remember(uri, fallbackTitle) { mutableStateOf(fallbackTitle) }
    var meta by remember(activeUri) {
        mutableStateOf(AudioMetaInfo(activeFallbackTitle, "Unknown Artist", "", 0L, ""))
    }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(1L) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var showStopDialog by remember { mutableStateOf(false) }
    var dontAskAgain by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }
    var showConvertDialog by remember { mutableStateOf(false) }
    var processingLabel by remember { mutableStateOf<String?>(null) }

    fun stopAndExit() {
        controller?.let { mc ->
            runCatching {
                mc.stop()
                mc.clearMediaItems()
            }
        }
        onBack()
    }

    fun handleBack() {
        val playingNow = controller?.isPlaying == true
        if (!playingNow) {
            onBack()
            return
        }
        when (audioBackBehavior) {
            "ALWAYS_STOP" -> stopAndExit()
            "KEEP_PLAYING" -> onBack()
            else -> {
                dontAskAgain = false
                showStopDialog = true
            }
        }
    }

    BackHandler(onBack = ::handleBack)

    LaunchedEffect(activeUri) {
        meta = withContext(Dispatchers.IO) {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, activeUri)
                val t = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: activeFallbackTitle
                val a = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
                val al = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
                val d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val br = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
                    ?.let { "${it / 1000L} kbps" }.orEmpty()
                AudioMetaInfo(t, a, al, d, br)
            } catch (_: Throwable) {
                AudioMetaInfo(activeFallbackTitle, "Unknown Artist", "", 0L, "")
            } finally {
                runCatching { mmr.release() }
            }
        }
    }

    DisposableEffect(Unit) {
        val token = SessionToken(context, ComponentName(context, AudioPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            val mc = runCatching { future.get() }.getOrNull()
            controller = mc
            mc?.let { player ->
                val effectiveQueue = if (queue.isNotEmpty()) queue else listOf(uri to fallbackTitle)
                val mediaItems = effectiveQueue.map { (qUri, qTitle) ->
                    MediaItem.Builder()
                        .setMediaId(qUri.toString())
                        .setUri(qUri)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(qTitle)
                                .build()
                        )
                        .build()
                }
                val startIdx = effectiveQueue.indexOfFirst { it.first == uri }.coerceAtLeast(0)
                player.setMediaItems(mediaItems, startIdx, 0L)
                player.prepare()
                player.play()
                player.addListener(object : Player.Listener {
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val nextUri = mediaItem?.localConfiguration?.uri ?: return
                        activeUri = nextUri
                        activeFallbackTitle = mediaItem.mediaMetadata.title?.toString()
                            ?.takeIf { it.isNotBlank() } ?: fallbackTitle
                    }
                })
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            MediaController.releaseFuture(future)
        }
    }

    LaunchedEffect(controller) {
        val mc = controller ?: return@LaunchedEffect
        while (true) {
            isPlaying = mc.isPlaying
            posMs = mc.currentPosition.coerceAtLeast(0L)
            durMs = mc.duration.takeIf { it > 0L } ?: meta.durationMs.coerceAtLeast(1L)
            delay(250L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = ::handleBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(
                text = "Audio",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { showCreatePlaylist = true }) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "New playlist", tint = MaterialTheme.colorScheme.primary)
            }
            if (mediaUtilitiesRepository != null) {
                Box {
                    IconButton(onClick = { overflowOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = MaterialTheme.colorScheme.onBackground)
                    }
                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Convert format") },
                            onClick = {
                                overflowOpen = false
                                showConvertDialog = true
                            }
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.size(132.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                }
            }
            Text(
                text = meta.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOf(meta.artist, meta.album, meta.bitrate).filter { it.isNotBlank() }.joinToString(" · "),
                style = KrypticMonoStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Slider(
                value = posMs.toFloat().coerceIn(0f, durMs.toFloat()),
                onValueChange = { controller?.seekTo(it.toLong()) },
                valueRange = 0f..durMs.toFloat().coerceAtLeast(1f)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTimecode(posMs), style = KrypticMonoStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatTimecode(durMs), style = KrypticMonoStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                IconButton(onClick = { controller?.seekToPrevious() }) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(32.dp))
                }
                Surface(
                    onClick = {
                        controller?.let { mc ->
                            if (mc.playbackState == Player.STATE_ENDED) mc.seekTo(0L)
                            if (mc.isPlaying) mc.pause() else mc.play()
                        }
                    },
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                IconButton(onClick = { controller?.seekToNext() }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(32.dp))
                }
            }
        }

        // Playlists section
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PLAYLISTS",
                        style = KrypticMonoStyle.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    selectedPlaylistId?.let { pid ->
                        TextButton(onClick = {
                            scope.launch {
                                playlistDao.upsertItem(
                                    PlaylistItemEntity(
                                        playlistId = pid,
                                        trackUri = activeUri.toString(),
                                        title = meta.title,
                                        artist = meta.artist,
                                        durationMs = meta.durationMs,
                                        position = playlistItems.size
                                    )
                                )
                            }
                        }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Current")
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    playlists.forEach { pl ->
                        FilterChip(
                            selected = selectedPlaylistId == pl.id,
                            onClick = { selectedPlaylistId = pl.id },
                            label = { Text(pl.name) }
                        )
                    }
                }
            }
            items(playlistItems, key = { it.trackUri }) { item ->
                Surface(
                    onClick = {
                        val target = Uri.parse(item.trackUri)
                        activeUri = target
                        activeFallbackTitle = item.title
                        controller?.let { mc ->
                            mc.setMediaItem(
                                MediaItem.Builder()
                                    .setUri(target)
                                    .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setArtist(item.artist).build())
                                    .build()
                            )
                            mc.prepare()
                            mc.play()
                        }
                    },
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        IconButton(onClick = {
                            scope.launch { playlistDao.removeItem(item.playlistId, item.trackUri) }
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showStopDialog) {
        AlertDialog(
            onDismissRequest = { showStopDialog = false },
            title = { Text("Stop playing?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Audio is currently playing. Do you want to stop it when leaving?")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { dontAskAgain = !dontAskAgain }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = dontAskAgain,
                            onCheckedChange = { dontAskAgain = it }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Don't ask again", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (dontAskAgain) onSaveAudioBackBehavior?.invoke("ALWAYS_STOP")
                    showStopDialog = false
                    stopAndExit()
                }) {
                    Text("Stop & Exit")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (dontAskAgain) onSaveAudioBackBehavior?.invoke("KEEP_PLAYING")
                    showStopDialog = false
                    onBack()
                }) {
                    Text("Keep playing")
                }
            }
        )
    }

    if (showConvertDialog && mediaUtilitiesRepository != null) {
        var targetExt by remember { mutableStateOf("mp3") }
        AlertDialog(
            onDismissRequest = { showConvertDialog = false },
            title = { Text("Convert audio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Saves the converted track directly in the same folder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("mp3", "m4a", "wav").forEach { fmt ->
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
                    processingLabel = "Converting to ${chosen.uppercase()}…"
                    scope.launch {
                        val srcExt = ExplorerFormatters.extensionOf(activeFallbackTitle).ifBlank { "mp3" }
                        val res = mediaUtilitiesRepository.convertMedia(activeUri, srcExt, chosen)
                        res.onSuccess { tmpFile ->
                            val base = activeFallbackTitle.substringBeforeLast('.').ifBlank { "audio" }
                            val dir = DirectSaveHelper.resolveTargetDir(context, listOf(activeUri))
                            val savedRes = DirectSaveHelper.copyFileToLocalDir(
                                context = context,
                                sourceFile = tmpFile,
                                targetDir = dir,
                                desiredName = "${base}.$chosen"
                            )
                            tmpFile.delete()
                            savedRes.onSuccess { saved ->
                                onFilesChanged?.invoke()
                                onNotify?.invoke("Saved ${saved.name} to ${DirectSaveHelper.displayFolderName(dir)}")
                            }.onFailure { err ->
                                onNotify?.invoke(err.message ?: "Save failed")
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

    if (showCreatePlaylist) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Playlist name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = name.trim()
                    if (clean.isNotBlank()) {
                        val id = UUID.randomUUID().toString()
                        scope.launch {
                            playlistDao.upsertPlaylist(AudioPlaylistEntity(id, clean))
                            playlistDao.upsertItem(
                                PlaylistItemEntity(id, activeUri.toString(), meta.title, meta.artist, meta.durationMs, 0)
                            )
                            selectedPlaylistId = id
                        }
                    }
                    showCreatePlaylist = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel") } }
        )
    }
}
