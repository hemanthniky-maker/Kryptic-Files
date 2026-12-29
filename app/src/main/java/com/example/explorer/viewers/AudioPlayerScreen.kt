package com.example.explorer.viewers

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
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
    val bitrate: String,
    val artwork: Bitmap? = null,
    val tintColor: Color? = null
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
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

    var activeQueue by remember(queue, uri, fallbackTitle) {
        mutableStateOf(if (queue.isNotEmpty()) queue else listOf(uri to fallbackTitle))
    }
    val initialIdx = remember(activeQueue, uri) {
        activeQueue.indexOfFirst { it.first == uri }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialIdx, pageCount = { activeQueue.size.coerceAtLeast(1) })

    val playlists by playlistDao.observePlaylists().collectAsStateWithLifecycle(initialValue = emptyList())
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    val playlistItems by (selectedPlaylistId?.let { playlistDao.observeItems(it) }
        ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsStateWithLifecycle(initialValue = emptyList())

    val metaCache = remember { mutableStateMapOf<Uri, AudioMetaInfo>() }
    var activeUri by remember(uri) { mutableStateOf(uri) }
    var activeFallbackTitle by remember(uri, fallbackTitle) { mutableStateOf(fallbackTitle) }

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var shuffleOn by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(1L) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragPosMs by remember { mutableLongStateOf(0L) }

    var showCreatePlaylist by remember { mutableStateOf(false) }
    var showStopDialog by remember { mutableStateOf(false) }
    var dontAskAgain by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }
    var showConvertDialog by remember { mutableStateOf(false) }
    var processingLabel by remember { mutableStateOf<String?>(null) }
    var bottomSheetTab by remember { mutableStateOf<String?>(null) } // "UP_NEXT" or "PLAYLISTS"

    var syncingFromPlayer by remember { mutableStateOf(false) }

    val activeMeta = metaCache[activeUri] ?: AudioMetaInfo(
        title = activeFallbackTitle.substringBeforeLast('.').ifBlank { activeFallbackTitle },
        artist = "Unknown artist",
        album = "",
        durationMs = 0L,
        bitrate = ""
    )

    val accentTarget = activeMeta.tintColor ?: MaterialTheme.colorScheme.primaryContainer
    val animatedTint by animateColorAsState(
        targetValue = accentTarget,
        animationSpec = tween(durationMillis = 550),
        label = "audio_bg_tint"
    )

    fun loadTrackMeta(targetUri: Uri, targetFallback: String) {
        if (metaCache.containsKey(targetUri)) return
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(context, targetUri)
                    val t = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?.takeIf { it.isNotBlank() }
                        ?: targetFallback.substringBeforeLast('.').ifBlank { targetFallback }
                    val a = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?.takeIf { it.isNotBlank() }
                        ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                            ?.takeIf { it.isNotBlank() }
                        ?: "Unknown artist"
                    val al = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
                    val d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    val br = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
                        ?.let { "${it / 1000L} kbps" }.orEmpty()
                    val artBytes = runCatching { mmr.embeddedPicture }.getOrNull()
                    val bmp = artBytes?.let { bytes ->
                        runCatching {
                            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                            var sample = 1
                            while (opts.outWidth / sample > 900 || opts.outHeight / sample > 900) sample *= 2
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                        }.getOrNull()
                    }
                    val dominant = bmp?.let { extractArtTint(it) }
                    AudioMetaInfo(t, a, al, d, br, bmp, dominant)
                } catch (_: Throwable) {
                    AudioMetaInfo(
                        targetFallback.substringBeforeLast('.').ifBlank { targetFallback },
                        "Unknown artist",
                        "",
                        0L,
                        ""
                    )
                } finally {
                    runCatching { mmr.release() }
                }
            }
            metaCache[targetUri] = loaded
            if (metaCache.size > 20) {
                val curIdx = activeQueue.indexOfFirst { it.first == activeUri }.coerceAtLeast(0)
                val keepUris = buildSet {
                    add(activeUri)
                    ((curIdx - 3).coerceAtLeast(0)..(curIdx + 3).coerceAtMost(activeQueue.lastIndex)).forEach { i ->
                        add(activeQueue[i].first)
                    }
                }
                metaCache.keys.filter { it !in keepUris }.take(metaCache.size - 16).forEach { k ->
                    metaCache.remove(k)
                }
            }
        }
    }

    LaunchedEffect(activeUri, activeFallbackTitle, activeQueue) {
        loadTrackMeta(activeUri, activeFallbackTitle)
        val idx = activeQueue.indexOfFirst { it.first == activeUri }
        if (idx >= 0) {
            activeQueue.getOrNull(idx - 1)?.let { loadTrackMeta(it.first, it.second) }
            activeQueue.getOrNull(idx + 1)?.let { loadTrackMeta(it.first, it.second) }
        }
    }

    // Swiping the album art pager switches the playing track
    LaunchedEffect(pagerState.settledPage, activeQueue) {
        val item = activeQueue.getOrNull(pagerState.settledPage) ?: return@LaunchedEffect
        if (item.first != activeUri) {
            activeUri = item.first
            activeFallbackTitle = item.second
            loadTrackMeta(item.first, item.second)
            if (!syncingFromPlayer) {
                controller?.let { mc ->
                    if (pagerState.settledPage in 0 until mc.mediaItemCount) {
                        mc.seekTo(pagerState.settledPage, 0L)
                        mc.play()
                    }
                }
            }
        }
    }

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

    DisposableEffect(Unit) {
        val token = SessionToken(context, ComponentName(context, AudioPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            val mc = runCatching { future.get() }.getOrNull()
            controller = mc
            mc?.let { player ->
                val alreadyPlaying = player.currentMediaItem?.localConfiguration?.uri == activeUri &&
                    player.mediaItemCount == activeQueue.size &&
                    activeQueue.isNotEmpty()
                if (!alreadyPlaying) {
                    val mediaItems = activeQueue.map { (qUri, qTitle) ->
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
                    player.setMediaItems(mediaItems, initialIdx, 0L)
                    player.prepare()
                    player.play()
                }
                isPlaying = player.isPlaying
                posMs = player.currentPosition.coerceAtLeast(0L)
                durMs = player.duration.takeIf { it > 0L } ?: durMs
                shuffleOn = player.shuffleModeEnabled
                repeatMode = player.repeatMode
                player.addListener(object : Player.Listener {
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val nextUri = mediaItem?.localConfiguration?.uri ?: return
                        activeUri = nextUri
                        activeFallbackTitle = mediaItem.mediaMetadata.title?.toString()
                            ?.takeIf { it.isNotBlank() } ?: fallbackTitle
                        val idx = activeQueue.indexOfFirst { it.first == nextUri }
                        if (idx >= 0 && idx != pagerState.currentPage) {
                            scope.launch {
                                syncingFromPlayer = true
                                try {
                                    pagerState.animateScrollToPage(idx)
                                } finally {
                                    syncingFromPlayer = false
                                }
                            }
                        }
                    }

                    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                        shuffleOn = shuffleModeEnabled
                    }

                    override fun onRepeatModeChanged(mode: Int) {
                        repeatMode = mode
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
            if (!isDraggingSlider) {
                posMs = mc.currentPosition.coerceAtLeast(0L)
            }
            durMs = mc.duration.takeIf { it > 0L } ?: activeMeta.durationMs.coerceAtLeast(1L)
            delay(250L)
        }
    }

    // Full-bleed YouTube Music-inspired dark artwork-tinted backdrop
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        animatedTint.copy(alpha = 0.58f),
                        animatedTint.copy(alpha = 0.24f),
                        Color(0xFF0D0D0F),
                        Color(0xFF08080A)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = ::handleBack) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize player",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (activeQueue.size > 1) {
                            "PLAYING ${pagerState.currentPage + 1} OF ${activeQueue.size}"
                        } else "NOW PLAYING",
                        style = KrypticMonoStyle.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    if (activeMeta.album.isNotBlank()) {
                        Text(
                            text = activeMeta.album,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { showCreatePlaylist = true }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "New playlist",
                        tint = Color.White
                    )
                }
                Box {
                    IconButton(onClick = { overflowOpen = true }) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = Color.White
                        )
                    }
                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false },
                        offset = DpOffset(x = (-10).dp, y = 4.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Up next") },
                            onClick = {
                                overflowOpen = false
                                bottomSheetTab = "UP_NEXT"
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Playlists") },
                            onClick = {
                                overflowOpen = false
                                bottomSheetTab = "PLAYLISTS"
                            }
                        )
                        if (mediaUtilitiesRepository != null) {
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

            Spacer(modifier = Modifier.weight(0.6f))

            // Swipeable large album artwork carousel
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 32.dp),
                pageSpacing = 18.dp,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                val (trackUri, trackTitle) = activeQueue[page]
                LaunchedEffect(trackUri) { loadTrackMeta(trackUri, trackTitle) }
                val artMeta = metaCache[trackUri]
                val artBitmap = artMeta?.artwork
                val cardTint = artMeta?.tintColor ?: MaterialTheme.colorScheme.primaryContainer

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF19191D),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .shadow(24.dp, RoundedCornerShape(22.dp), clip = false)
                ) {
                    if (artBitmap != null) {
                        Image(
                            bitmap = artBitmap.asImageBitmap(),
                            contentDescription = artMeta?.title ?: trackTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            cardTint.copy(alpha = 0.72f),
                                            Color(0xFF1D1D22),
                                            Color(0xFF101014)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (artMeta?.artist != null && artMeta.artist != "Unknown artist") {
                                    Icons.Rounded.Album
                                } else {
                                    Icons.Rounded.MusicNote
                                },
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(96.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.55f))

            // Track Title + Artist (YouTube Music left-aligned layout)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeMeta.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = activeMeta.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.74f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (activeMeta.bitrate.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.White.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = activeMeta.bitrate,
                                    style = KrypticMonoStyle.copy(fontSize = 9.sp),
                                    color = Color.White.copy(alpha = 0.82f),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                if (isPlaying) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = "Playing",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Progress Slider + Timecodes
            val shownPos = if (isDraggingSlider) dragPosMs else posMs
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
            ) {
                Slider(
                    value = shownPos.toFloat().coerceIn(0f, durMs.toFloat().coerceAtLeast(1f)),
                    onValueChange = {
                        isDraggingSlider = true
                        dragPosMs = it.toLong()
                    },
                    onValueChangeFinished = {
                        controller?.seekTo(dragPosMs)
                        posMs = dragPosMs
                        isDraggingSlider = false
                    },
                    valueRange = 0f..durMs.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        formatTimecode(shownPos),
                        style = KrypticMonoStyle.copy(fontSize = 11.sp),
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        formatTimecode(durMs),
                        style = KrypticMonoStyle.copy(fontSize = 11.sp),
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Transport Controls: Shuffle | Prev | Play/Pause | Next | Repeat
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    val next = !shuffleOn
                    shuffleOn = next
                    controller?.shuffleModeEnabled = next
                }) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (shuffleOn) Color.White else Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(24.dp)
                    )
                }
                IconButton(
                    onClick = {
                        val mc = controller
                        if (mc != null && mc.currentPosition > 3_000L) {
                            mc.seekTo(0L)
                        } else if (pagerState.currentPage > 0) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        } else {
                            mc?.seekToPrevious()
                        }
                    },
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Surface(
                    onClick = {
                        controller?.let { mc ->
                            if (mc.playbackState == Player.STATE_ENDED) mc.seekTo(0L)
                            if (mc.isPlaying) mc.pause() else mc.play()
                        }
                    },
                    color = Color.White,
                    shape = CircleShape,
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color(0xFF0E0E10),
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                IconButton(
                    onClick = {
                        if (pagerState.currentPage < activeQueue.lastIndex) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        } else {
                            controller?.seekToNext()
                        }
                    },
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
                IconButton(onClick = {
                    val next = when (repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    repeatMode = next
                    controller?.repeatMode = next
                }) {
                    Icon(
                        if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (repeatMode != Player.REPEAT_MODE_OFF) Color.White else Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.4f))

            // Bottom YouTube Music-style tab pills: UP NEXT | PLAYLISTS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Surface(
                    onClick = { bottomSheetTab = "UP_NEXT" },
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            "UP NEXT",
                            style = KrypticMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
                            color = Color.White
                        )
                    }
                }
                Surface(
                    onClick = { bottomSheetTab = "PLAYLISTS" },
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            "PLAYLISTS",
                            style = KrypticMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    // Bottom sheet for Up Next & Playlists
    bottomSheetTab?.let { tab ->
        ModalBottomSheet(
            onDismissRequest = { bottomSheetTab = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
            containerColor = Color(0xFF141418)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = tab == "UP_NEXT",
                        onClick = { bottomSheetTab = "UP_NEXT" },
                        label = { Text("Up next (${activeQueue.size})") }
                    )
                    FilterChip(
                        selected = tab == "PLAYLISTS",
                        onClick = { bottomSheetTab = "PLAYLISTS" },
                        label = { Text("Playlists (${playlists.size})") }
                    )
                }

                if (tab == "UP_NEXT") {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(activeQueue, key = { idx, p -> "${idx}_${p.first}" }) { idx, (tUri, tTitle) ->
                            val isCurrent = idx == pagerState.currentPage
                            val rowMeta = metaCache[tUri]
                            LaunchedEffect(tUri) { loadTrackMeta(tUri, tTitle) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isCurrent) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                                    .clickable {
                                        scope.launch { pagerState.animateScrollToPage(idx) }
                                        bottomSheetTab = null
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF24242A)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val bmp = rowMeta?.artwork
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rowMeta?.title ?: tTitle.substringBeforeLast('.').ifBlank { tTitle },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = rowMeta?.artist ?: "Unknown artist",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.65f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isCurrent && isPlaying) {
                                    Icon(
                                        Icons.Rounded.GraphicEq,
                                        contentDescription = "Playing",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = { showCreatePlaylist = true },
                            label = { Text("+ New") }
                        )
                        playlists.forEach { pl ->
                            FilterChip(
                                selected = selectedPlaylistId == pl.id,
                                onClick = { selectedPlaylistId = pl.id },
                                label = { Text(pl.name) }
                            )
                        }
                    }
                    selectedPlaylistId?.let { pid ->
                        TextButton(onClick = {
                            scope.launch {
                                playlistDao.upsertItem(
                                    PlaylistItemEntity(
                                        playlistId = pid,
                                        trackUri = activeUri.toString(),
                                        title = activeMeta.title,
                                        artist = activeMeta.artist,
                                        durationMs = activeMeta.durationMs,
                                        position = playlistItems.size
                                    )
                                )
                                onNotify?.invoke("Added to playlist")
                            }
                        }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add current track")
                        }
                    }
                    if (playlists.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "No playlists yet.",
                                color = Color.White.copy(alpha = 0.6f),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(playlistItems, key = { it.trackUri }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .clickable {
                                            val target = Uri.parse(item.trackUri)
                                            val plQueue = playlistItems.map { Uri.parse(it.trackUri) to it.title }
                                            val clickedIdx = plQueue.indexOfFirst { it.first.toString() == item.trackUri }.coerceAtLeast(0)
                                            activeQueue = plQueue.ifEmpty { listOf(target to item.title) }
                                            activeUri = target
                                            activeFallbackTitle = item.title
                                            controller?.let { mc ->
                                                val mediaItems = activeQueue.map { (qUri, qTitle) ->
                                                    MediaItem.Builder()
                                                        .setMediaId(qUri.toString())
                                                        .setUri(qUri)
                                                        .setMediaMetadata(MediaMetadata.Builder().setTitle(qTitle).build())
                                                        .build()
                                                }
                                                mc.setMediaItems(mediaItems, clickedIdx, 0L)
                                                mc.prepare()
                                                mc.play()
                                            }
                                            scope.launch { pagerState.scrollToPage(clickedIdx) }
                                            bottomSheetTab = null
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(item.artist, color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                    IconButton(onClick = {
                                        scope.launch { playlistDao.removeItem(item.playlistId, item.trackUri) }
                                    }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = Color.White.copy(alpha = 0.65f))
                                    }
                                }
                            }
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
                                PlaylistItemEntity(id, activeUri.toString(), activeMeta.title, activeMeta.artist, activeMeta.durationMs, 0)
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

private fun extractArtTint(bitmap: Bitmap): Color {
    return runCatching {
        val scaled = Bitmap.createScaledBitmap(bitmap, 16, 16, true)
        var r = 0L
        var g = 0L
        var b = 0L
        var count = 0L
        for (y in 0 until scaled.height) {
            for (x in 0 until scaled.width) {
                val px = scaled.getPixel(x, y)
                r += (px shr 16) and 0xFF
                g += (px shr 8) and 0xFF
                b += px and 0xFF
                count++
            }
        }
        if (scaled !== bitmap) scaled.recycle()
        if (count == 0L) return Color(0xFF282018)
        val raw = Color(
            red = (r / count).toInt().coerceIn(0, 255),
            green = (g / count).toInt().coerceIn(0, 255),
            blue = (b / count).toInt().coerceIn(0, 255)
        )
        // Darken overly bright covers so white text always maintains crisp contrast
        if (raw.luminance() > 0.45f) {
            Color(raw.red * 0.55f, raw.green * 0.55f, raw.blue * 0.55f, 1f)
        } else raw
    }.getOrDefault(Color(0xFF282018))
}
