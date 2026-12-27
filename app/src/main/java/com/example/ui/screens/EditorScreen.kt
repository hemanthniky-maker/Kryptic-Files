package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.net.Uri
import android.os.Build
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.model.EditorColorGrade
import com.example.model.EditorDraftSummary
import com.example.model.EditorExportSettings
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

@Composable
fun EditorScreen(
    uiState: EditorUiState,
    filmstrips: Map<String, List<Bitmap>>,
    waveforms: Map<String, List<Float>>,
    onPickClips: () -> Unit,
    onPickAudioTrack: () -> Unit,
    onOpenDraft: (String) -> Unit,
    onDeleteDraft: (String) -> Unit,
    onSaveDraft: () -> Unit,
    onCloseProject: () -> Unit,
    onRenameProject: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectClip: (String) -> Unit,
    onSelectText: (String?) -> Unit,
    onSetActiveTool: (EditorToolTab) -> Unit,
    onSetPlayheadMs: (Long) -> Unit,
    onStepPlayhead: (Long) -> Unit,
    onTogglePlaying: () -> Unit,
    onSetPlaying: (Boolean) -> Unit,
    onTogglePreviewMuted: () -> Unit,
    onSetZoom: (Float) -> Unit,
    onTrimClip: (String, Long, Long, Boolean) -> Unit,
    onTrimActive: (Long, Long) -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteClip: () -> Unit,
    onMoveClip: (Int) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetFades: (Long, Long) -> Unit,
    onApplyPreset: (EditorColorGrade) -> Unit,
    onUpdateGrade: ((EditorColorGrade) -> EditorColorGrade) -> Unit,
    onSetAspectRatio: (AspectRatioPreset) -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onSetOpacity: (Float) -> Unit,
    onAddText: (String) -> Unit,
    onUpdateText: (String, (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onDeleteText: (String) -> Unit,
    onSetClipVolume: (Float) -> Unit,
    onToggleClipMute: () -> Unit,
    onUpdateAudioTrack: (String, (EditorAudioTrack) -> EditorAudioTrack) -> Unit,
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
            isLoading = uiState.isLoadingMedia,
            onNewProject = onPickClips,
            onOpenDraft = onOpenDraft,
            onDeleteDraft = onDeleteDraft,
            modifier = modifier
        )
        return
    }

    BackHandler {
        onCloseProject()
    }

    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    var loadedClipKey by remember { mutableStateOf<String?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }

    val currentPair = project.clipAtTimelineMs(uiState.playheadMs)
    val previewClip = currentPair?.first ?: uiState.activeClip
    val previewSourceMs = currentPair?.second ?: previewClip?.trimStartMs ?: 0L

    // Keep latest state accessible inside playback loop
    val latestProject by rememberUpdatedState(project)
    val latestPlaying by rememberUpdatedState(uiState.isPlaying)
    val latestPlayhead by rememberUpdatedState(uiState.playheadMs)

    // Sync loaded media item, speed, and volume
    LaunchedEffect(previewClip?.id, previewClip?.cachePath, previewClip?.speed, previewClip?.muted, previewClip?.volume, uiState.isPreviewMuted) {
        val clip = previewClip ?: return@LaunchedEffect
        val clipKey = "${clip.id}|${clip.cachePath}"
        if (loadedClipKey != clipKey && File(clip.cachePath).exists()) {
            loadedClipKey = clipKey
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(clip.cachePath))))
            player.prepare()
            player.seekTo(previewSourceMs.coerceIn(clip.trimStartMs, clip.trimEndMs))
        }
        player.setPlaybackSpeed(clip.speed.coerceIn(0.25f, 4f))
        player.volume = if (uiState.isPreviewMuted || clip.muted || !clip.hasAudio) 0f else clip.volume.coerceIn(0f, 1f)
    }

    // Sync play/pause + timeline-scrubbing seek
    LaunchedEffect(uiState.isPlaying) {
        player.playWhenReady = uiState.isPlaying
    }

    LaunchedEffect(uiState.playheadMs, uiState.isPlaying, loadedClipKey) {
        if (!uiState.isPlaying) {
            val drift = kotlin.math.abs(player.currentPosition - previewSourceMs)
            if (drift > 90L && previewClip != null) {
                player.seekTo(previewSourceMs.coerceIn(previewClip.trimStartMs, previewClip.trimEndMs))
            }
        }
    }

    // Playback progress ticker mapping clip-local position onto unified timeline
    LaunchedEffect(uiState.isPlaying) {
        if (!uiState.isPlaying) return@LaunchedEffect
        while (latestPlaying) {
            val proj = latestProject
            val active = proj.clipAtTimelineMs(latestPlayhead)?.first
            if (active == null) {
                onSetPlaying(false)
                break
            }
            val range = proj.clipRangeOnTimeline(active.id) ?: break
            val srcPos = player.currentPosition
            if (srcPos >= active.trimEndMs - 40L || player.playbackState == Player.STATE_ENDED) {
                val nextTimelineMs = range.second
                if (nextTimelineMs >= proj.totalDurationMs - 40L) {
                    onSetPlayheadMs(proj.totalDurationMs)
                    onSetPlaying(false)
                    player.playWhenReady = false
                    break
                } else {
                    onSetPlayheadMs(nextTimelineMs)
                }
            } else {
                val localEffective = ((srcPos - active.trimStartMs).coerceAtLeast(0L) / active.speed.coerceIn(0.25f, 4f)).toLong()
                onSetPlayheadMs((range.first + localEffective).coerceIn(range.first, range.second))
            }
            delay(45L)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top workspace toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCloseProject, modifier = Modifier.testTag("editor_back_button")) {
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
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.aspectRatio.label} · ${formatShortTime(project.totalDurationMs)}",
                    style = KrypticMonoStyle.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onUndo, enabled = uiState.canUndo, modifier = Modifier.testTag("editor_undo")) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo",
                    tint = if (uiState.canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                )
            }
            IconButton(onClick = onRedo, enabled = uiState.canRedo, modifier = Modifier.testTag("editor_redo")) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    tint = if (uiState.canRedo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                )
            }
            IconButton(onClick = onSaveDraft, modifier = Modifier.testTag("editor_save_draft")) {
                Icon(
                    Icons.Rounded.Bookmark,
                    contentDescription = "Save draft",
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }
            Button(
                onClick = onOpenExportSheet,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .padding(end = 6.dp)
                    .height(38.dp)
                    .testTag("editor_export_button")
            ) {
                Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Export", style = MaterialTheme.typography.labelMedium)
            }
        }

        // Media3 real-time preview stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black)
                .padding(horizontal = 12.dp, vertical = 6.dp),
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
            val sX = if (previewClip?.flipH == true) -1f else 1f
            val sY = if (previewClip?.flipV == true) -1f else 1f
            val alphaVal = (previewClip?.opacity ?: 1f).coerceIn(0.15f, 1f)

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(previewRatio, matchHeightConstraintsFirst = previewRatio <= 1.25f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black)
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
            ) {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.editor_player_view, null, false) as PlayerView).apply {
                            this.player = player
                        }
                    },
                    update = { pv ->
                        if (pv.player !== player) pv.player = player
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            if (grade.isNeutral) {
                                pv.setRenderEffect(null)
                            } else {
                                val cm = buildAndroidColorMatrix(grade)
                                pv.setRenderEffect(
                                    RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = rotZ
                            scaleX = sX
                            scaleY = sY
                            alpha = alphaVal
                        }
                )

                // Live vignette overlay approximation
                if (grade.vignette > 0.02f) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = (grade.vignette * 0.72f).coerceIn(0f, 0.85f))),
                                radius = size.maxDimension * 0.72f
                            )
                        )
                    }
                }

                // Live manual text overlays at current playhead
                val visibleTexts = project.textOverlays.filter {
                    uiState.playheadMs in it.startMs..it.endMs && it.text.isNotBlank()
                }
                visibleTexts.forEach { ov ->
                    val yAlign = when {
                        ov.normalizedY < 0.34f -> Alignment.TopCenter
                        ov.normalizedY > 0.66f -> Alignment.BottomCenter
                        else -> Alignment.Center
                    }
                    val topPad = if (yAlign == Alignment.TopCenter) 18.dp else 0.dp
                    val botPad = if (yAlign == Alignment.BottomCenter) 18.dp else 0.dp
                    Surface(
                        color = if (ov.hasBackgroundPill) Color.Black.copy(alpha = 0.72f) else Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(yAlign)
                            .padding(horizontal = 16.dp)
                            .padding(top = topPad, bottom = botPad)
                            .clickable { onSelectText(ov.id) }
                    ) {
                        Text(
                            text = ov.text,
                            color = Color(ov.colorHex),
                            fontSize = (ov.fontSizeSp * 0.68f).coerceIn(11f, 24f).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (uiState.isLoadingMedia) {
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

        // Transport bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${formatTimecode(uiState.playheadMs)} / ${formatTimecode(project.totalDurationMs)}",
                style = KrypticMonoStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onStepPlayhead(-1000L) }, modifier = Modifier.testTag("editor_step_back")) {
                    Icon(Icons.Rounded.FastRewind, contentDescription = "Back 1 second", tint = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(onClick = onTogglePlaying, modifier = Modifier.testTag("editor_play_pause")) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                IconButton(onClick = { onStepPlayhead(1000L) }, modifier = Modifier.testTag("editor_step_forward")) {
                    Icon(Icons.Rounded.FastForward, contentDescription = "Forward 1 second", tint = MaterialTheme.colorScheme.onSurface)
                }
            }

            IconButton(onClick = onTogglePreviewMuted, modifier = Modifier.testTag("editor_preview_mute")) {
                Icon(
                    imageVector = if (uiState.isPreviewMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Toggle preview mute",
                    tint = if (uiState.isPreviewMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Multi-track timeline
        EditorTimeline(
            project = project,
            activeClipId = uiState.activeClip?.id,
            activeTextId = uiState.activeTextId,
            playheadMs = uiState.playheadMs,
            zoomPxPerSec = uiState.timelineZoomPxPerSec,
            isPlaying = uiState.isPlaying,
            filmstrips = filmstrips,
            waveforms = waveforms,
            onSeek = onSetPlayheadMs,
            onSelectClip = onSelectClip,
            onSelectText = { onSelectText(it) },
            onTrimClip = onTrimClip,
            onAddClipClick = onPickClips,
            onZoomChange = onSetZoom
        )

        // Contextual tool controls panel
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            EditorToolPanelContent(
                tool = uiState.activeTool,
                project = project,
                activeClip = uiState.activeClip,
                activeText = uiState.activeText,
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
                onUpdateText = { id, fn -> onUpdateText(id, fn) },
                onDeleteText = onDeleteText,
                onSetClipVolume = onSetClipVolume,
                onToggleClipMute = onToggleClipMute,
                onPickAudioTrack = onPickAudioTrack,
                onUpdateAudioTrack = onUpdateAudioTrack,
                onDeleteAudioTrack = onDeleteAudioTrack
            )
        }

        // Bottom tool rail (strictly manual tools — no auto-captions, no AI cutout)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .border(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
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

    if (uiState.showExportSheet) {
        EditorExportBottomSheet(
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
}

@Composable
private fun EditorToolRailItem(
    tab: EditorToolTab,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("editor_tool_${tab.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(imageVector = icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(20.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = tint
        )
    }
}

@Composable
private fun EditorStudioHome(
    savedDrafts: List<EditorDraftSummary>,
    isLoading: Boolean,
    onNewProject: () -> Unit,
    onOpenDraft: (String) -> Unit,
    onDeleteDraft: (String) -> Unit,
    modifier: Modifier = Modifier
) {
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                shape = RoundedCornerShape(20.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.MovieCreation,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }

                            Text(
                                text = "New Project",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )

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
                    text = "SAVED DRAFTS",
                    style = KrypticMonoStyle.copy(fontSize = 11.sp, letterSpacing = 1.2.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(savedDrafts, key = { it.id }) { draft ->
                val dateLabel = remember(draft.updatedAtMs) {
                    SimpleDateFormat("MMM d · HH:mm", Locale.US).format(Date(draft.updatedAtMs))
                }
                Surface(
                    onClick = { onOpenDraft(draft.id) },
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_draft_${draft.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = draft.aspectRatioLabel,
                                    style = KrypticMonoStyle.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = draft.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${draft.clipCount} clip${if (draft.clipCount == 1) "" else "s"} · ${formatShortTime(draft.totalDurationMs)} · $dateLabel",
                                style = KrypticMonoStyle.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteDraft(draft.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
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
}

private fun buildAndroidColorMatrix(grade: EditorColorGrade): ColorMatrix {
    val result = ColorMatrix()

    // Saturation
    val sat = ColorMatrix().apply { setSaturation(grade.saturation.coerceIn(0f, 2f)) }
    result.postConcat(sat)

    // Contrast + Brightness + Warmth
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
