package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.net.Uri
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.model.AspectRatioPreset
import com.example.model.EditorAudioTrack
import com.example.model.EditorClip
import com.example.model.EditorColorGrade
import com.example.model.EditorDraftSummary
import com.example.model.EditorExportSettings
import com.example.model.EditorProject
import com.example.model.EditorTextOverlay
import com.example.model.EditorToolTab
import com.example.model.EditorUiState
import com.example.ui.components.AmbientObsidianBackdrop
import com.example.ui.components.EditorExportBottomSheet
import com.example.ui.components.EditorTimeline
import com.example.ui.components.EditorToolPanelContent
import com.example.ui.components.KrypticTabHeader
import com.example.ui.components.formatShortTime
import com.example.ui.components.formatTimecode
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    uiState: EditorUiState,
    filmstrips: Map<String, List<Bitmap>>,
    waveforms: Map<String, List<Float>>,
    draftThumbnails: Map<String, Bitmap>,
    onPickClips: () -> Unit,
    onPickAudioTrack: () -> Unit,
    onOpenDraft: (String) -> Unit,
    onDeleteDraft: (String) -> Unit,
    onSaveDraft: () -> Unit,
    onSaveAndCloseProject: () -> Unit,
    onDiscardAndCloseProject: () -> Unit,
    onRenameProject: (String) -> Unit,
    onCommitContinuousEdit: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectClip: (String) -> Unit,
    onSelectText: (String?) -> Unit,
    onSetActiveTool: (EditorToolTab) -> Unit,
    onSetPlayheadMs: (Long) -> Unit,
    @Suppress("UNUSED_PARAMETER") onStepPlayhead: (Long) -> Unit,
    onTogglePlaying: () -> Unit,
    onSetPlaying: (Boolean) -> Unit,
    onTogglePreviewMuted: () -> Unit,
    onSetZoom: (Float) -> Unit,
    onTrimClip: (String, Long, Long) -> Unit,
    onTrimActive: (Long, Long) -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteClip: () -> Unit,
    onMoveClip: (Int) -> Unit,
    onSetSpeed: (Float, Boolean) -> Unit,
    onSetFades: (Long, Long) -> Unit,
    onApplyPreset: (EditorColorGrade) -> Unit,
    onUpdateGrade: ((EditorColorGrade) -> EditorColorGrade) -> Unit,
    onSetAspectRatio: (AspectRatioPreset) -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onSetOpacity: (Float) -> Unit,
    onAddText: (String) -> Unit,
    onUpdateText: (String, Boolean, (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onDeleteText: (String) -> Unit,
    onSetClipVolume: (Float) -> Unit,
    onToggleClipMute: () -> Unit,
    onUpdateAudioTrack: (String, Boolean, (EditorAudioTrack) -> EditorAudioTrack) -> Unit,
    onToggleAudioTrackMute: (String) -> Unit,
    onDeleteAudioTrack: (String) -> Unit,
    onOpenExportSheet: () -> Unit,
    onDismissExportSheet: () -> Unit,
    onUpdateExportSettings: ((EditorExportSettings) -> EditorExportSettings) -> Unit,
    onStartExport: () -> Unit,
    onCancelExport: () -> Unit,
    onOpenUri: (Uri) -> Unit,
    onShareUri: (Uri) -> Unit,
    onSendToDismantle: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val project = uiState.project
    if (project == null) {
        EditorStudioHome(
            savedDrafts = uiState.savedDrafts,
            draftThumbnails = draftThumbnails,
            isLoading = uiState.isLoadingMedia,
            onNewProject = onPickClips,
            onOpenDraft = onOpenDraft,
            onDeleteDraft = onDeleteDraft,
            modifier = modifier
        )
        return
    }

    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    val handleExitRequest = {
        if (uiState.hasUnsavedChanges) {
            onSetPlaying(false)
            showExitConfirmDialog = true
        } else {
            onDiscardAndCloseProject()
        }
    }

    BackHandler {
        handleExitRequest()
    }

    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    val extraAudioPlayers = remember { mutableMapOf<String, ExoPlayer>() }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
            extraAudioPlayers.values.forEach { runCatching { it.release() } }
            extraAudioPlayers.clear()
        }
    }

    val audioTrackSignature = remember(project.audioTracks) {
        project.audioTracks.joinToString(";") { "${it.id}:${it.cachePath}" }
    }
    LaunchedEffect(audioTrackSignature) {
        val currentIds = project.audioTracks.map { it.id }.toSet()
        val stale = extraAudioPlayers.keys - currentIds
        stale.forEach { id ->
            extraAudioPlayers.remove(id)?.release()
        }
        project.audioTracks.forEach { track ->
            if (!extraAudioPlayers.containsKey(track.id) && File(track.cachePath).exists()) {
                val ap = ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(Uri.fromFile(File(track.cachePath))))
                    prepare()
                }
                extraAudioPlayers[track.id] = ap
            }
        }
    }

    var loadedPlaylistKey by remember { mutableStateOf<String?>(null) }
    var lastAppliedSpeed by remember { mutableStateOf<Float?>(null) }

    val currentPair = project.clipAtTimelineMs(uiState.playheadMs)
    val previewClip = currentPair?.first ?: uiState.activeClip
    val previewClipIndex = previewClip?.let { c -> project.clips.indexOfFirst { it.id == c.id } }?.coerceAtLeast(0) ?: 0
    val previewSourceMs = currentPair?.second ?: previewClip?.trimStartMs ?: 0L

    val latestProject by rememberUpdatedState(project)
    val latestPlaying by rememberUpdatedState(uiState.isPlaying)
    val latestPlayhead by rememberUpdatedState(uiState.playheadMs)
    val latestPreviewMuted by rememberUpdatedState(uiState.isPreviewMuted)

    val playlistKey = remember(project.clips) {
        project.clips.joinToString(";") { "${it.id}:${it.cachePath}:${it.trimStartMs}:${it.trimEndMs}" }
    }

    LaunchedEffect(playlistKey) {
        if (!latestPlaying && loadedPlaylistKey != null) {
            delay(80L)
        }
        if (loadedPlaylistKey != playlistKey) {
            val items = project.clips.filter { File(it.cachePath).exists() }.map { clip ->
                MediaItem.Builder()
                    .setUri(Uri.fromFile(File(clip.cachePath)))
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                            .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 200L))
                            .build()
                    )
                    .setMediaId(clip.id)
                    .build()
            }
            if (items.isNotEmpty()) {
                loadedPlaylistKey = playlistKey
                val clippedStart = previewClip?.let {
                    (previewSourceMs - it.trimStartMs).coerceIn(0L, it.trimmedSourceMs)
                } ?: 0L
                val safeIdx = previewClipIndex.coerceIn(0, items.lastIndex)
                player.setMediaItems(items, safeIdx, clippedStart)
                player.prepare()
                lastAppliedSpeed = null
            }
        }
    }

    LaunchedEffect(previewClip?.id, previewClip?.speed, previewClip?.muted, previewClip?.volume, uiState.isPreviewMuted) {
        val clip = previewClip ?: return@LaunchedEffect
        val spd = clip.speed.coerceIn(0.25f, 4f)
        if (lastAppliedSpeed != spd) {
            player.setPlaybackSpeed(spd)
            lastAppliedSpeed = spd
        }
        val localEffective = ((previewSourceMs - clip.trimStartMs).coerceAtLeast(0L) / spd).toLong()
        val fadeMult = computeFadeMultiplier(clip, localEffective)
        player.volume = if (uiState.isPreviewMuted || clip.muted || !clip.hasAudio) 0f
        else (clip.volume.coerceIn(0f, 1f) * fadeMult)
    }

    LaunchedEffect(uiState.isPlaying) {
        player.playWhenReady = uiState.isPlaying
        if (!uiState.isPlaying) {
            extraAudioPlayers.values.forEach { it.playWhenReady = false }
        }
    }

    LaunchedEffect(uiState.playheadMs, uiState.isPlaying, loadedPlaylistKey) {
        if (!uiState.isPlaying && previewClip != null) {
            val targetIdx = previewClipIndex.coerceIn(0, (player.mediaItemCount - 1).coerceAtLeast(0))
            val targetClippedPos = (previewSourceMs - previewClip.trimStartMs).coerceIn(0L, previewClip.trimmedSourceMs)
            val drift = abs(player.currentPosition - targetClippedPos)
            if (player.currentMediaItemIndex != targetIdx || drift > 75L) {
                if (player.mediaItemCount > targetIdx) {
                    player.seekTo(targetIdx, targetClippedPos)
                }
            }
            project.audioTracks.forEach { tr ->
                extraAudioPlayers[tr.id]?.let { ap ->
                    val trackPos = (uiState.playheadMs - tr.startOffsetMs).coerceIn(0L, tr.durationMs)
                    if (abs(ap.currentPosition - trackPos) > 120L) {
                        ap.seekTo(trackPos)
                    }
                }
            }
        }
    }

    LaunchedEffect(uiState.isPlaying) {
        if (!uiState.isPlaying) return@LaunchedEffect

        val startProj = latestProject
        val startPair = startProj.clipAtTimelineMs(latestPlayhead)
        if (startPair != null) {
            val (sClip, sSrcPos) = startPair
            val sIdx = startProj.clips.indexOfFirst { it.id == sClip.id }.coerceAtLeast(0)
            val sClippedPos = (sSrcPos - sClip.trimStartMs).coerceIn(0L, sClip.trimmedSourceMs)
            if (player.mediaItemCount > sIdx &&
                (player.currentMediaItemIndex != sIdx || abs(player.currentPosition - sClippedPos) > 120L)
            ) {
                player.seekTo(sIdx, sClippedPos)
            }
        }
        player.playWhenReady = true

        while (latestPlaying) {
            val proj = latestProject
            if (proj.clips.isEmpty()) {
                onSetPlaying(false)
                break
            }

            if (player.playbackState == Player.STATE_ENDED) {
                onSetPlayheadMs(proj.totalDurationMs)
                onSetPlaying(false)
                player.playWhenReady = false
                extraAudioPlayers.values.forEach { it.playWhenReady = false }
                break
            }

            val idx = player.currentMediaItemIndex.coerceIn(0, proj.clips.lastIndex)
            val active = proj.clips[idx]
            val spd = active.speed.coerceIn(0.25f, 4f)
            if (lastAppliedSpeed != spd) {
                player.setPlaybackSpeed(spd)
                lastAppliedSpeed = spd
            }

            val range = proj.clipRangeOnTimeline(active.id) ?: break
            val clippedPos = player.currentPosition.coerceIn(0L, active.trimmedSourceMs)
            val localEffective = (clippedPos / spd).toLong().coerceIn(0L, active.effectiveDurationMs)
            val unifiedMs = (range.first + localEffective).coerceIn(0L, proj.totalDurationMs)

            val fadeMult = computeFadeMultiplier(active, localEffective)
            player.volume = if (latestPreviewMuted || active.muted || !active.hasAudio) 0f
            else (active.volume.coerceIn(0f, 1f) * fadeMult)

            onSetPlayheadMs(unifiedMs)

            proj.audioTracks.forEach { track ->
                val ap = extraAudioPlayers[track.id] ?: return@forEach
                val inTrack = unifiedMs >= track.startOffsetMs && unifiedMs < (track.startOffsetMs + track.durationMs)
                if (inTrack && !track.muted && !latestPreviewMuted && track.volume > 0.001f) {
                    val desiredPos = (unifiedMs - track.startOffsetMs).coerceIn(0L, track.durationMs)
                    if (abs(ap.currentPosition - desiredPos) > 180L) {
                        ap.seekTo(desiredPos)
                    }
                    ap.volume = track.volume.coerceIn(0f, 1f)
                    if (!ap.playWhenReady) ap.playWhenReady = true
                } else if (ap.playWhenReady) {
                    ap.playWhenReady = false
                }
            }

            delay(33L)
        }
    }

    val topBarContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = handleExitRequest,
                modifier = Modifier.testTag("editor_back_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to drafts",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { showRenameDialog = true }
                    .padding(horizontal = 6.dp)
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.aspectRatio.label} · ${formatShortTime(project.totalDurationMs)}${if (uiState.hasUnsavedChanges) " · Unsaved" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onOpenExportSheet,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("editor_export_button")
            ) {
                Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Export", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }

            Box {
                IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier.testTag("editor_overflow_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                    offset = DpOffset(x = (-10).dp, y = 4.dp)
                ) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Bookmark, contentDescription = null) },
                        text = { Text("Save draft") },
                        onClick = {
                            showOverflowMenu = false
                            onSaveDraft()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text("Add video clips") },
                        onClick = {
                            showOverflowMenu = false
                            onPickClips()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                        text = { Text("Rename project") },
                        onClick = {
                            showOverflowMenu = false
                            showRenameDialog = true
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        text = { Text("Discard & close", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            showOverflowMenu = false
                            if (uiState.hasUnsavedChanges) {
                                showDiscardConfirmDialog = true
                            } else {
                                onDiscardAndCloseProject()
                            }
                        }
                    )
                }
            }
        }
    }

    val previewStage: @Composable (Modifier) -> Unit = { stageMod ->
        EditorPreviewStage(
            project = project,
            previewClip = previewClip,
            previewSourceMs = previewSourceMs,
            playheadMs = uiState.playheadMs,
            activeTextId = uiState.activeTextId,
            isLoadingMedia = uiState.isLoadingMedia,
            player = player,
            onSelectText = onSelectText,
            onUpdateText = onUpdateText,
            onCommitContinuousEdit = onCommitContinuousEdit,
            modifier = stageMod
        )
    }

    val controlBar: @Composable () -> Unit = {
        MergedControlBar(
            clipCount = project.clips.size,
            playheadMs = uiState.playheadMs,
            isPlaying = uiState.isPlaying,
            isPreviewMuted = uiState.isPreviewMuted,
            canUndo = uiState.canUndo,
            canRedo = uiState.canRedo,
            onUndo = onUndo,
            onRedo = onRedo,
            onTogglePlaying = onTogglePlaying,
            onTogglePreviewMuted = onTogglePreviewMuted,
            onAddClipClick = onPickClips
        )
    }

    val timelinePane: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { maxH ->
        EditorTimeline(
            project = project,
            activeClipId = uiState.activeClip?.id,
            activeTextId = uiState.activeTextId,
            playheadMs = uiState.playheadMs,
            zoomPxPerSec = uiState.timelineZoomPxPerSec,
            isPlaying = uiState.isPlaying,
            filmstrips = filmstrips,
            waveforms = waveforms,
            maxTracksHeight = maxH,
            onSeek = onSetPlayheadMs,
            onSelectClip = onSelectClip,
            onSelectText = { onSelectText(it) },
            onTrimClip = onTrimClip,
            onTrimCommit = onCommitContinuousEdit,
            onMoveAudioOffset = { trackId, offsetMs ->
                onUpdateAudioTrack(trackId, false) { it.copy(startOffsetMs = offsetMs) }
            },
            onAudioOffsetCommit = onCommitContinuousEdit,
            onZoomChange = onSetZoom
        )
    }

    val toolDockPane: @Composable (Modifier) -> Unit = { dockMod ->
        EditorToolPanelContent(
            tool = uiState.activeTool,
            project = project,
            activeClip = uiState.activeClip,
            activeText = uiState.activeText,
            onCommitContinuousEdit = onCommitContinuousEdit,
            onSplit = onSplit,
            onDuplicate = onDuplicate,
            onDeleteClip = onDeleteClip,
            onMoveClip = onMoveClip,
            onTrimActive = onTrimActive,
            onSetSpeed = onSetSpeed,
            onSetFades = onSetFades,
            onApplyPreset = onApplyPreset,
            onUpdateGrade = onUpdateGrade,
            onSetAspectRatio = onSetAspectRatio,
            onRotate90 = onRotate90,
            onFlipH = onFlipH,
            onFlipV = onFlipV,
            onSetOpacity = onSetOpacity,
            onSelectText = onSelectText,
            onAddText = onAddText,
            onUpdateText = onUpdateText,
            onDeleteText = onDeleteText,
            onSetClipVolume = onSetClipVolume,
            onToggleClipMute = onToggleClipMute,
            onPickAudioTrack = onPickAudioTrack,
            onUpdateAudioTrack = onUpdateAudioTrack,
            onToggleAudioTrackMute = onToggleAudioTrackMute,
            onDeleteAudioTrack = onDeleteAudioTrack,
            modifier = dockMod
        )
    }

    val bottomRail: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditorToolRailItem(EditorToolTab.TRIM, Icons.Rounded.ContentCut, uiState.activeTool == EditorToolTab.TRIM) { onSetActiveTool(EditorToolTab.TRIM) }
            EditorToolRailItem(EditorToolTab.SPEED, Icons.Rounded.Speed, uiState.activeTool == EditorToolTab.SPEED) { onSetActiveTool(EditorToolTab.SPEED) }
            EditorToolRailItem(EditorToolTab.COLOR, Icons.Rounded.Palette, uiState.activeTool == EditorToolTab.COLOR) { onSetActiveTool(EditorToolTab.COLOR) }
            EditorToolRailItem(EditorToolTab.TRANSFORM, Icons.Rounded.AspectRatio, uiState.activeTool == EditorToolTab.TRANSFORM) { onSetActiveTool(EditorToolTab.TRANSFORM) }
            EditorToolRailItem(EditorToolTab.TEXT, Icons.Rounded.Title, uiState.activeTool == EditorToolTab.TEXT) { onSetActiveTool(EditorToolTab.TEXT) }
            EditorToolRailItem(EditorToolTab.AUDIO, Icons.Rounded.GraphicEq, uiState.activeTool == EditorToolTab.AUDIO) { onSetActiveTool(EditorToolTab.AUDIO) }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isLandscape = maxWidth >= 560.dp && maxHeight < maxWidth
        if (isLandscape) {
            // Side-by-side landscape layout so preview never shrinks below usable height
            Column(modifier = Modifier.fillMaxSize()) {
                topBarContent()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.46f)
                            .fillMaxHeight()
                    ) {
                        previewStage(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        controlBar()
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.54f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        timelinePane(140.dp)
                        toolDockPane(Modifier.fillMaxWidth())
                    }
                }
                bottomRail()
            }
        } else {
            val previewMinHeight = if (maxHeight >= 660.dp) 220.dp else 160.dp
            val timelineMaxH = if (maxHeight >= 720.dp) 154.dp else 132.dp
            Column(modifier = Modifier.fillMaxSize()) {
                topBarContent()
                previewStage(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .heightIn(min = previewMinHeight)
                )
                controlBar()
                timelinePane(timelineMaxH)
                toolDockPane(Modifier.fillMaxWidth())
                bottomRail()
            }
        }
    }

    if (uiState.showExportSheet) {
        EditorExportBottomSheet(
            project = project,
            settings = uiState.exportSettings,
            exportState = uiState.exportState,
            onUpdateSettings = onUpdateExportSettings,
            onStartExport = onStartExport,
            onCancelExport = onCancelExport,
            onDismiss = onDismissExportSheet,
            onOpenUri = onOpenUri,
            onShareUri = onShareUri,
            onSendToDismantle = onSendToDismantle
        )
    }

    if (showRenameDialog) {
        var nameInput by remember(project.title) { mutableStateOf(project.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(40) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameProject(nameInput)
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showExitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showExitConfirmDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Unsaved changes") },
            text = { Text("Save your current edits to drafts before leaving?") },
            confirmButton = {
                Button(onClick = {
                    showExitConfirmDialog = false
                    onSaveAndCloseProject()
                }) {
                    Text("Save draft")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showExitConfirmDialog = false
                        onDiscardAndCloseProject()
                    }) {
                        Text("Discard", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { showExitConfirmDialog = false }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    if (showDiscardConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirmDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Discard unsaved edits?") },
            text = { Text("Your unsaved timeline changes will be lost. Saved drafts and original videos remain intact.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardConfirmDialog = false
                        onDiscardAndCloseProject()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MergedControlBar(
    clipCount: Int,
    playheadMs: Long,
    isPlaying: Boolean,
    isPreviewMuted: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePlaying: () -> Unit,
    onTogglePreviewMuted: () -> Unit,
    onAddClipClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.testTag("editor_undo")) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                )
            }
            IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("editor_redo")) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = formatTimecode(playheadMs),
                style = KrypticMonoStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            IconButton(onClick = onTogglePlaying, modifier = Modifier.testTag("editor_play_pause")) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            Text(
                text = "$clipCount clip${if (clipCount == 1) "" else "s"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onTogglePreviewMuted, modifier = Modifier.testTag("editor_preview_mute")) {
                Icon(
                    imageVector = if (isPreviewMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Toggle preview mute",
                    tint = if (isPreviewMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onAddClipClick, modifier = Modifier.testTag("timeline_add_clip")) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    shape = CircleShape,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add video clip",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorPreviewStage(
    project: EditorProject,
    previewClip: EditorClip?,
    previewSourceMs: Long,
    playheadMs: Long,
    activeTextId: String?,
    isLoadingMedia: Boolean,
    player: ExoPlayer,
    onSelectText: (String?) -> Unit,
    onUpdateText: (String, Boolean, (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onCommitContinuousEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(Color.Black)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        val previewRatio = project.aspectRatio.ratio ?: run {
            val c = previewClip
            if (c != null && c.height > 0) {
                val rot = c.rotationDeg % 180 != 0
                val w = if (rot) c.height else c.width
                val h = if (rot) c.width else c.height
                (w.toFloat() / h.coerceAtLeast(1).toFloat()).coerceIn(0.45f, 2.2f)
            } else 9f / 16f
        }
        val grade = previewClip?.colorGrade ?: EditorColorGrade()
        val rotZ = (previewClip?.rotationDeg ?: 0).toFloat()
        val isQuarterTurn = (previewClip?.rotationDeg ?: 0) % 180 != 0
        val sX = if (previewClip?.flipH == true) -1f else 1f
        val sY = if (previewClip?.flipV == true) -1f else 1f
        val localEffectiveMs = previewClip?.let { c ->
            ((previewSourceMs - c.trimStartMs).coerceAtLeast(0L) / c.speed.coerceIn(0.25f, 4f)).toLong()
        } ?: 0L
        val fadeMult = previewClip?.let { computeFadeMultiplier(it, localEffectiveMs) } ?: 1f
        val alphaVal = ((previewClip?.opacity ?: 1f).coerceIn(0.15f, 1f) * fadeMult).coerceIn(0f, 1f)

        var stageSize by remember { mutableStateOf(IntSize.Zero) }
        var isDraggingText by remember { mutableStateOf(false) }
        var showSnapCenterGuide by remember { mutableStateOf(false) }
        val density = LocalDensity.current

        // Compute uniform rotation scale so 90°/270° rotated clips fit the stage identically to FFmpeg export
        val rotScale = remember(stageSize, previewClip?.width, previewClip?.height, isQuarterTurn) {
            if (!isQuarterTurn || previewClip == null || stageSize.width <= 0 || stageSize.height <= 0) {
                1f
            } else {
                val sw = stageSize.width.toFloat()
                val sh = stageSize.height.toFloat()
                val srcRatio = previewClip.width.coerceAtLeast(1).toFloat() / previewClip.height.coerceAtLeast(1).toFloat()
                val rotRatio = previewClip.height.coerceAtLeast(1).toFloat() / previewClip.width.coerceAtLeast(1).toFloat()
                val rawFitW = if (sw / sh > srcRatio) sh * srcRatio else sw
                val targetW = if (sw / sh > rotRatio) sh * rotRatio else sw
                val targetH = targetW / rotRatio.coerceAtLeast(0.01f)
                if (rawFitW > 0f) (targetH / rawFitW).coerceIn(0.25f, 4f) else 1f
            }
        }

        // Cache Android 10/11 hardware-layer Paint across playback ticks when grade hasn't changed
        var lastGradeCache by remember { mutableStateOf<EditorColorGrade?>(null) }
        var cachedLayerPaint by remember { mutableStateOf<Paint?>(null) }
        val primaryColor = MaterialTheme.colorScheme.primary

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(previewRatio, matchHeightConstraintsFirst = previewRatio <= 1.25f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .onSizeChanged { stageSize = it }
        ) {
            // Outer Box applies screen-space flip AFTER inner AndroidView applies rotationZ, matching FFmpeg filter order
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = sX
                        scaleY = sY
                        alpha = alphaVal
                    }
            ) {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.editor_player_view, null, false) as PlayerView).apply {
                            this.player = player
                        }
                    },
                    update = { pv ->
                        if (pv.player !== player) pv.player = player
                        if (lastGradeCache != grade) {
                            lastGradeCache = grade
                            val cm = if (grade.isNeutral) null else buildAndroidColorMatrix(grade)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                pv.setRenderEffect(
                                    cm?.let { RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(it)) }
                                )
                            } else {
                                val targetView = findTextureView(pv) ?: pv
                                val nextPaint = cm?.let { Paint().apply { colorFilter = ColorMatrixColorFilter(it) } }
                                cachedLayerPaint = nextPaint
                                targetView.setLayerType(View.LAYER_TYPE_HARDWARE, nextPaint)
                            }
                        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && cachedLayerPaint != null) {
                            // Keep Paint attached without reallocating
                            val targetView = findTextureView(pv) ?: pv
                            if (targetView.layerType != View.LAYER_TYPE_HARDWARE) {
                                targetView.setLayerType(View.LAYER_TYPE_HARDWARE, cachedLayerPaint)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = rotZ
                            scaleX = rotScale
                            scaleY = rotScale
                        }
                )
            }

            if (grade.vignette > 0.02f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = (grade.vignette * 0.72f).coerceIn(0f, 0.85f))
                            ),
                            radius = size.maxDimension * 0.72f
                        )
                    )
                }
            }

            // Center vertical & horizontal snap guides while dragging a text overlay
            if (isDraggingText) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    drawLine(
                        color = primaryColor.copy(alpha = 0.5f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, size.height),
                        strokeWidth = 1.5f
                    )
                    if (showSnapCenterGuide) {
                        val cy = size.height / 2f
                        drawLine(
                            color = primaryColor.copy(alpha = 0.85f),
                            start = Offset(0f, cy),
                            end = Offset(size.width, cy),
                            strokeWidth = 2f
                        )
                    }
                }
            }

            // Live WYSIWYG text overlays — proportional corner radius + dashed selection box + vertical snap
            if (stageSize.width > 0 && stageSize.height > 0) {
                val stageW = stageSize.width.toFloat()
                val stageH = stageSize.height.toFloat()
                val previewScale = minOf(stageW, stageH) / 360f
                val visibleTexts = project.textOverlays.filter {
                    playheadMs in it.startMs..it.endMs && it.text.isNotBlank()
                }
                visibleTexts.forEach { ov ->
                    var overlayHeightPx by remember(ov.id) { mutableIntStateOf(0) }
                    val latestOv by rememberUpdatedState(ov)
                    val latestOnUpdateText by rememberUpdatedState(onUpdateText)
                    val latestCommit by rememberUpdatedState(onCommitContinuousEdit)
                    val isSelected = ov.id == activeTextId

                    val textPx = (ov.fontSizeSp * previewScale * 0.92f).coerceIn(11f, stageH * 0.14f)
                    val textSp = with(density) { textPx.toSp() }
                    val pillRadiusDp = with(density) { (textPx * 0.36f).toDp() }
                    val centerYPx = stageH * ov.normalizedY.coerceIn(0.10f, 0.90f)
                    val topYPx = (centerYPx - overlayHeightPx / 2f)
                        .coerceIn(stageH * 0.04f, (stageH - overlayHeightPx - stageH * 0.04f).coerceAtLeast(stageH * 0.04f))
                        .roundToInt()

                    val dashStroke = remember {
                        Stroke(width = 3.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f))
                    }

                    Surface(
                        color = if (ov.hasBackgroundPill) Color(0xBE08080A) else Color.Transparent,
                        shape = RoundedCornerShape(pillRadiusDp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset { IntOffset(0, topYPx) }
                            .padding(horizontal = 16.dp)
                            .onSizeChanged { overlayHeightPx = it.height }
                            .then(
                                if (isSelected) {
                                    Modifier.drawWithContent {
                                        drawContent()
                                        drawRoundRect(
                                            color = primaryColor,
                                            cornerRadius = CornerRadius(14f, 14f),
                                            style = dashStroke
                                        )
                                    }
                                } else Modifier
                            )
                            .pointerInput(ov.id, stageH) {
                                detectDragGestures(
                                    onDragStart = {
                                        onSelectText(ov.id)
                                        isDraggingText = true
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val cur = latestOv
                                        val deltaNorm = dragAmount.y / stageH.coerceAtLeast(1f)
                                        val rawNextY = (cur.normalizedY + deltaNorm).coerceIn(0.10f, 0.90f)
                                        val snapped = abs(rawNextY - 0.50f) < 0.025f
                                        showSnapCenterGuide = snapped
                                        val nextY = if (snapped) 0.50f else rawNextY
                                        latestOnUpdateText(cur.id, false) { it.copy(normalizedY = nextY) }
                                    },
                                    onDragEnd = {
                                        isDraggingText = false
                                        showSnapCenterGuide = false
                                        latestCommit()
                                    },
                                    onDragCancel = {
                                        isDraggingText = false
                                        showSnapCenterGuide = false
                                        latestCommit()
                                    }
                                )
                            }
                            .clickable { onSelectText(ov.id) }
                    ) {
                        Text(
                            text = ov.text,
                            color = Color(ov.colorHex),
                            fontSize = textSp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            lineHeight = textSp * 1.15f,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (isLoadingMedia) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun EditorToolRailItem(
    tab: EditorToolTab,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val labelColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(26.dp)
                .clip(CircleShape)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tab.label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = labelColor
        )
    }
}

@Composable
private fun EditorStudioHome(
    savedDrafts: List<EditorDraftSummary>,
    draftThumbnails: Map<String, Bitmap>,
    isLoading: Boolean,
    onNewProject: () -> Unit,
    onOpenDraft: (String) -> Unit,
    onDeleteDraft: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDeleteDraft by remember { mutableStateOf<EditorDraftSummary?>(null) }

    AmbientObsidianBackdrop(
        modifier = modifier,
        glowCenterYFraction = 0.04f,
        glowRadiusFraction = 0.5f,
        glowAlpha = 0.06f
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KrypticTabHeader(
                title = stringResource(id = R.string.nav_editor),
                modifier = Modifier.widthIn(max = 720.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.MovieCreation,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "New Video Project",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Trim, splice, color grade, and strip metadata cleanly",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Button(
                                onClick = onNewProject,
                                enabled = !isLoading,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("editor_new_project_button")
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Select Clips", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (savedDrafts.isNotEmpty()) {
                    item {
                        Text(
                            text = "Recent drafts",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                        )
                    }
                    items(savedDrafts, key = { it.id }) { draft ->
                        val dateLabel = remember(draft.updatedAtMs) {
                            SimpleDateFormat("MMM d · HH:mm", Locale.US).format(Date(draft.updatedAtMs))
                        }
                        val thumb = draftThumbnails[draft.id]
                        Surface(
                            onClick = { onOpenDraft(draft.id) },
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_draft_${draft.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (thumb != null) {
                                        Image(
                                            bitmap = thumb.asImageBitmap(),
                                            contentDescription = draft.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.9f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = Color(0xFF141416),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.MovieCreation,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = draft.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${draft.clipCount} clip${if (draft.clipCount == 1) "" else "s"} · ${formatShortTime(draft.totalDurationMs)} · ${draft.aspectRatioLabel} · $dateLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IconButton(onClick = { pendingDeleteDraft = draft }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete draft",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val draftToDelete = pendingDeleteDraft
    if (draftToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteDraft = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Delete draft?") },
            text = { Text("Remove \"${draftToDelete.title}\" and its temporary cached clips? Your original videos are untouched.") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteDraft = null
                        onDeleteDraft(draftToDelete.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDraft = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun computeFadeMultiplier(clip: EditorClip, localEffectiveMs: Long): Float {
    val eff = clip.effectiveDurationMs.coerceAtLeast(1L)
    val inFactor = if (clip.fadeInMs > 50L) {
        (localEffectiveMs.toFloat() / clip.fadeInMs.toFloat()).coerceIn(0f, 1f)
    } else 1f
    val outFactor = if (clip.fadeOutMs > 50L) {
        ((eff - localEffectiveMs).toFloat() / clip.fadeOutMs.toFloat()).coerceIn(0f, 1f)
    } else 1f
    return minOf(inFactor, outFactor)
}

private fun findTextureView(view: View): View? {
    if (view is android.view.TextureView) return view
    if (view is ViewGroup) {
        for (i in 0 until view.childCount) {
            val found = findTextureView(view.getChildAt(i))
            if (found != null) return found
        }
    }
    return null
}

private fun buildAndroidColorMatrix(grade: EditorColorGrade): ColorMatrix {
    val result = ColorMatrix()

    val sat = ColorMatrix().apply { setSaturation(grade.saturation.coerceIn(0f, 2f)) }
    result.postConcat(sat)

    val c = grade.contrast.coerceIn(0.5f, 1.8f)
    val b = (grade.brightness.coerceIn(-0.5f, 0.5f) * 255f)
    val t = (-0.5f * c + 0.5f) * 255f + b
    val w = grade.warmth.coerceIn(-1f, 1f) * 26f

    val bcw = ColorMatrix(
        floatArrayOf(
            c, 0f, 0f, 0f, t + w,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t - w,
            0f, 0f, 0f, 1f, 0f
        )
    )
    result.postConcat(bcw)
    return result
}
