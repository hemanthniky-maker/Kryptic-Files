package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.graphics.ColorFilter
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
import androidx.compose.ui.unit.Dp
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
import com.example.model.EditorTrackType
import com.example.model.EditorUiState
import com.example.ui.components.AmbientObsidianBackdrop
import com.example.ui.components.EditorExportBottomSheet
import com.example.ui.components.EditorTimeline
import com.example.ui.components.EditorToolPanelContent
import com.example.ui.components.KrypticTabHeader
import com.example.ui.components.formatShortTime
import com.example.ui.components.formatTimecode
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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
    onSelectAudioClip: (String?) -> Unit,
    onSelectText: (String?) -> Unit,
    onClearSubSelection: () -> Unit,
    onSetActiveTool: (EditorToolTab) -> Unit,
    onToggleSnap: () -> Unit,
    onSetPlayheadMs: (Long) -> Unit,
    @Suppress("UNUSED_PARAMETER") onStepPlayhead: (Long) -> Unit,
    onTogglePlaying: () -> Unit,
    onSetPlaying: (Boolean) -> Unit,
    onTogglePreviewMuted: () -> Unit,
    onSetZoom: (Float) -> Unit,
    onTrimClipByDelta: (String, Boolean, Long) -> Unit,
    onResetClipTrim: (String) -> Unit,
    onTrimActive: (Long, Long) -> Unit,
    onMoveVideoClip: (String, String, Long) -> Unit,
    onSetImageDuration: (Long, Boolean) -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDuplicateClipById: (String) -> Unit,
    onDeleteClip: () -> Unit,
    onDeleteClipById: (String) -> Unit,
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
    onDuplicateText: (String) -> Unit,
    onUpdateText: (String, Boolean, (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onTrimTextByDelta: (String, Boolean, Long) -> Unit,
    onMoveTextOverlay: (String, String, Long, Long?) -> Unit,
    onDeleteText: (String) -> Unit,
    onSetClipVolume: (Float) -> Unit,
    onToggleClipMute: () -> Unit,
    onToggleClipMuteById: (String) -> Unit,
    onTrimAudioClip: (String, Long, Long) -> Unit,
    onTrimAudioClipByDelta: (String, Boolean, Long) -> Unit,
    onResetAudioClipTrim: (String) -> Unit,
    onMoveAudioClip: (String, String, Long) -> Unit,
    onDuplicateAudioClip: (String) -> Unit,
    onUpdateAudioTrack: (String, Boolean, (EditorAudioTrack) -> EditorAudioTrack) -> Unit,
    onToggleAudioTrackMute: (String) -> Unit,
    onDeleteAudioTrack: (String) -> Unit,
    onAddTrack: (EditorTrackType) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onToggleTrackVisibility: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onToggleTrackLock: (String) -> Unit,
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
    // One ExoPlayer per VIDEO track so overlapping tracks (e.g., V2 over V1) and timeline gaps scrub smoothly
    val trackPlayers = remember { mutableStateMapOf<String, ExoPlayer>() }
    val loadedClipKeyPerTrack = remember { mutableMapOf<String, String>() }
    val lastAppliedSpeedPerTrack = remember { mutableMapOf<String, Float>() }
    val lastSeekAtPerTrack = remember { mutableMapOf<String, Long>() }
    val lastSeekTargetPerTrack = remember { mutableMapOf<String, Long>() }
    val extraAudioPlayers = remember { mutableStateMapOf<String, ExoPlayer>() }
    val lastSeekAtPerAudio = remember { mutableMapOf<String, Long>() }
    val lastSeekTargetPerAudio = remember { mutableMapOf<String, Long>() }

    DisposableEffect(Unit) {
        onDispose {
            trackPlayers.values.forEach { runCatching { it.release() } }
            trackPlayers.clear()
            loadedClipKeyPerTrack.clear()
            lastAppliedSpeedPerTrack.clear()
            lastSeekAtPerTrack.clear()
            lastSeekTargetPerTrack.clear()
            extraAudioPlayers.values.forEach { runCatching { it.release() } }
            extraAudioPlayers.clear()
            lastSeekAtPerAudio.clear()
            lastSeekTargetPerAudio.clear()
        }
    }

    val videoTrackIdsKey = remember(project.videoTracks) {
        project.videoTracks.joinToString(",") { it.id }
    }
    LaunchedEffect(videoTrackIdsKey) {
        val currentIds = project.videoTracks.map { it.id }.toSet()
        val staleIds = trackPlayers.keys - currentIds
        staleIds.forEach { trackId ->
            trackPlayers.remove(trackId)?.release()
            loadedClipKeyPerTrack.remove(trackId)
            lastAppliedSpeedPerTrack.remove(trackId)
            lastSeekAtPerTrack.remove(trackId)
            lastSeekTargetPerTrack.remove(trackId)
        }
        currentIds.forEach { trackId ->
            if (!trackPlayers.containsKey(trackId)) {
                trackPlayers[trackId] = ExoPlayer.Builder(context).build().apply {
                    repeatMode = Player.REPEAT_MODE_OFF
                }
            }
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
            lastSeekAtPerAudio.remove(id)
            lastSeekTargetPerAudio.remove(id)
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

    val latestProject by rememberUpdatedState(project)
    val latestPlaying by rememberUpdatedState(uiState.isPlaying)
    val latestPlayhead by rememberUpdatedState(uiState.playheadMs)
    val latestPreviewMuted by rememberUpdatedState(uiState.isPreviewMuted)

    fun syncTrackPlayersAt(proj: EditorProject, atMs: Long, playing: Boolean, muted: Boolean) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val activeClips = if (atMs >= proj.totalDurationMs && proj.totalDurationMs > 0L) {
            proj.activeVisualClipsAt((atMs - 1L).coerceAtLeast(0L))
        } else {
            proj.activeVisualClipsAt(atMs)
        }
        val activeByTrack = activeClips.associateBy { it.trackId }

        proj.videoTracks.forEach { track ->
            val ep = trackPlayers[track.id] ?: return@forEach
            val clip = activeByTrack[track.id]
            if (clip == null || clip.isImage || !File(clip.cachePath).exists()) {
                if (ep.playWhenReady) ep.playWhenReady = false
                lastSeekAtPerTrack.remove(track.id)
                return@forEach
            }

            val key = "${clip.id}:${clip.cachePath}"
            val newlyLoaded = loadedClipKeyPerTrack[track.id] != key
            if (newlyLoaded) {
                loadedClipKeyPerTrack[track.id] = key
                lastAppliedSpeedPerTrack.remove(track.id)
                lastSeekAtPerTrack.remove(track.id)
                lastSeekTargetPerTrack.remove(track.id)
                ep.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(clip.cachePath))))
                ep.prepare()
            }

            val spd = clip.speed.coerceIn(0.25f, 4f)
            if (lastAppliedSpeedPerTrack[track.id] != spd) {
                ep.setPlaybackSpeed(spd)
                lastAppliedSpeedPerTrack[track.id] = spd
            }

            val localTimelineMs = (atMs - clip.timelineStartMs).coerceIn(0L, clip.effectiveDurationMs)
            val targetSrcMs = (clip.trimStartMs + (localTimelineMs * spd).toLong())
                .coerceIn(clip.trimStartMs, clip.trimEndMs)

            val lastSeekAt = lastSeekAtPerTrack[track.id] ?: 0L
            val lastTarget = lastSeekTargetPerTrack[track.id] ?: Long.MIN_VALUE
            val shouldSeek = if (newlyLoaded || (playing && lastSeekAt == 0L)) {
                true
            } else if (playing) {
                (nowElapsed - lastSeekAt > 650L) &&
                    ep.playbackState == Player.STATE_READY &&
                    abs(ep.currentPosition - targetSrcMs) > 260L
            } else {
                (abs(targetSrcMs - lastTarget) > 25L && nowElapsed - lastSeekAt > 80L) ||
                    (nowElapsed - lastSeekAt > 180L && abs(ep.currentPosition - targetSrcMs) > 90L)
            }
            if (shouldSeek) {
                ep.seekTo(targetSrcMs)
                lastSeekAtPerTrack[track.id] = nowElapsed
                lastSeekTargetPerTrack[track.id] = targetSrcMs
            }

            val fadeMult = computeFadeMultiplier(clip, localTimelineMs)
            ep.volume = if (muted || track.muted || clip.muted || !clip.hasAudio) {
                0f
            } else {
                (clip.volume.coerceIn(0f, 1.5f).coerceAtMost(1f) * fadeMult)
            }
            if (ep.playWhenReady != playing) {
                ep.playWhenReady = playing
            }
        }

        proj.audioTracks.forEach { audio ->
            val ap = extraAudioPlayers[audio.id] ?: return@forEach
            val inRange = playing && atMs >= audio.startOffsetMs && atMs < audio.timelineEndMs
            if (inRange && !proj.isTrackMuted(audio.trackId) && !audio.muted && !muted && audio.volume > 0.001f) {
                val localPos = (atMs - audio.startOffsetMs).coerceIn(0L, audio.trimmedDurationMs)
                val targetSrc = (audio.trimStartMs + localPos).coerceIn(audio.trimStartMs, audio.trimEndMs)
                val lastSeekAt = lastSeekAtPerAudio[audio.id] ?: 0L
                val driftSeek = (nowElapsed - lastSeekAt > 650L) &&
                    ap.playbackState == Player.STATE_READY &&
                    abs(ap.currentPosition - targetSrc) > 260L
                if (lastSeekAt == 0L || driftSeek) {
                    ap.seekTo(targetSrc)
                    lastSeekAtPerAudio[audio.id] = nowElapsed
                    lastSeekTargetPerAudio[audio.id] = targetSrc
                }
                val fadeMult = computeAudioFadeMultiplier(audio, localPos)
                ap.volume = (audio.volume.coerceIn(0f, 1f) * fadeMult)
                if (!ap.playWhenReady) ap.playWhenReady = true
            } else {
                if (ap.playWhenReady) ap.playWhenReady = false
                if (!playing && atMs in audio.startOffsetMs..audio.timelineEndMs) {
                    val localPos = (atMs - audio.startOffsetMs).coerceIn(0L, audio.trimmedDurationMs)
                    val targetSrc = (audio.trimStartMs + localPos).coerceIn(audio.trimStartMs, audio.trimEndMs)
                    val lastSeekAt = lastSeekAtPerAudio[audio.id] ?: 0L
                    val lastTarget = lastSeekTargetPerAudio[audio.id] ?: Long.MIN_VALUE
                    if ((abs(targetSrc - lastTarget) > 35L && nowElapsed - lastSeekAt > 90L) ||
                        (nowElapsed - lastSeekAt > 200L && abs(ap.currentPosition - targetSrc) > 120L)
                    ) {
                        ap.seekTo(targetSrc)
                        lastSeekAtPerAudio[audio.id] = nowElapsed
                        lastSeekTargetPerAudio[audio.id] = targetSrc
                    }
                } else {
                    lastSeekAtPerAudio.remove(audio.id)
                }
            }
        }
    }

    // Idle scrub synchronization
    LaunchedEffect(uiState.playheadMs, uiState.isPlaying, project, uiState.isPreviewMuted, videoTrackIdsKey) {
        if (!uiState.isPlaying) {
            syncTrackPlayersAt(project, uiState.playheadMs, playing = false, muted = uiState.isPreviewMuted)
        }
    }

    // Real-time master timeline clock for multi-track video + image + audio + gaps playback
    LaunchedEffect(uiState.isPlaying) {
        if (!uiState.isPlaying) {
            trackPlayers.values.forEach { it.playWhenReady = false }
            extraAudioPlayers.values.forEach { it.playWhenReady = false }
            lastSeekAtPerTrack.clear()
            lastSeekAtPerAudio.clear()
            return@LaunchedEffect
        }

        var cursorMs = latestPlayhead
        var lastTickNs = System.nanoTime()
        syncTrackPlayersAt(latestProject, cursorMs, playing = true, muted = latestPreviewMuted)

        while (latestPlaying) {
            delay(20L)
            val nowNs = System.nanoTime()
            val dtMs = ((nowNs - lastTickNs) / 1_000_000L).coerceIn(1L, 80L)
            lastTickNs = nowNs

            val proj = latestProject
            val total = proj.totalDurationMs
            if (total <= 0L) {
                onSetPlaying(false)
                break
            }

            cursorMs = (cursorMs + dtMs).coerceAtMost(total)
            onSetPlayheadMs(cursorMs)

            if (cursorMs >= total) {
                onSetPlaying(false)
                trackPlayers.values.forEach { it.playWhenReady = false }
                extraAudioPlayers.values.forEach { it.playWhenReady = false }
                break
            }

            syncTrackPlayersAt(proj, cursorMs, playing = true, muted = latestPreviewMuted)
        }
    }

    val topBarContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 4.dp),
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
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.aspectRatio.label} · ${formatShortTime(project.totalDurationMs)} · ${project.tracks.size} tracks${if (uiState.hasUnsavedChanges) " · Unsaved" else ""}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onOpenExportSheet,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .testTag("editor_export_button")
            ) {
                Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Export", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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
                        text = { Text("Add video or photo clips") },
                        onClick = {
                            showOverflowMenu = false
                            onPickClips()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null) },
                        text = { Text("Import audio file") },
                        onClick = {
                            showOverflowMenu = false
                            onPickAudioTrack()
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
            playheadMs = uiState.playheadMs,
            activeClipFallback = uiState.activeClip,
            activeTextId = uiState.activeTextId,
            isLoadingMedia = uiState.isLoadingMedia,
            trackPlayers = trackPlayers,
            onSelectText = onSelectText,
            onUpdateText = onUpdateText,
            onCommitContinuousEdit = onCommitContinuousEdit,
            modifier = stageMod
        )
    }

    val controlBar: @Composable () -> Unit = {
        MergedControlBar(
            playheadMs = uiState.playheadMs,
            totalDurationMs = project.totalDurationMs,
            isPlaying = uiState.isPlaying,
            isPreviewMuted = uiState.isPreviewMuted,
            snapEnabled = uiState.snapEnabled,
            canUndo = uiState.canUndo,
            canRedo = uiState.canRedo,
            onUndo = onUndo,
            onRedo = onRedo,
            onTogglePlaying = onTogglePlaying,
            onToggleSnap = onToggleSnap,
            onTogglePreviewMuted = onTogglePreviewMuted,
            onPickClips = onPickClips,
            onPickAudioTrack = onPickAudioTrack,
            onAddTextQuick = {
                onAddText("Title")
            },
            onAddTrack = onAddTrack
        )
    }

    val timelinePane: @Composable (Dp) -> Unit = { maxH ->
        EditorTimeline(
            project = project,
            activeClipId = uiState.activeClip?.id,
            activeAudioClipId = uiState.activeAudioClip?.id,
            activeTextId = uiState.activeTextId,
            playheadMs = uiState.playheadMs,
            zoomPxPerSec = uiState.timelineZoomPxPerSec,
            snapEnabled = uiState.snapEnabled,
            isPlaying = uiState.isPlaying,
            filmstrips = filmstrips,
            waveforms = waveforms,
            maxTracksHeight = maxH,
            onSeek = onSetPlayheadMs,
            onSelectClip = onSelectClip,
            onSelectAudioClip = { onSelectAudioClip(it) },
            onSelectText = { onSelectText(it) },
            onClearSubSelection = onClearSubSelection,
            onTrimClipByDelta = onTrimClipByDelta,
            onResetClipTrim = onResetClipTrim,
            onSplitAtPlayhead = onSplit,
            onDuplicateClip = onDuplicateClipById,
            onToggleClipMute = onToggleClipMuteById,
            onDeleteClip = onDeleteClipById,
            onMoveVideoClip = onMoveVideoClip,
            onTrimAudioClipByDelta = onTrimAudioClipByDelta,
            onResetAudioClipTrim = onResetAudioClipTrim,
            onDuplicateAudioClip = onDuplicateAudioClip,
            onToggleAudioTrackMute = onToggleAudioTrackMute,
            onDeleteAudioTrack = onDeleteAudioTrack,
            onMoveAudioClip = onMoveAudioClip,
            onTrimTextByDelta = onTrimTextByDelta,
            onUpdateText = onUpdateText,
            onDuplicateText = onDuplicateText,
            onDeleteText = onDeleteText,
            onMoveTextOverlay = onMoveTextOverlay,
            onCommitContinuousEdit = onCommitContinuousEdit,
            onAddTrack = onAddTrack,
            onRemoveTrack = onRemoveTrack,
            onToggleTrackVisibility = onToggleTrackVisibility,
            onToggleTrackMute = onToggleTrackMute,
            onToggleTrackLock = onToggleTrackLock,
            onZoomChange = onSetZoom
        )
    }

    val toolDockPane: @Composable (Modifier) -> Unit = { dockMod ->
        EditorToolPanelContent(
            tool = uiState.activeTool,
            project = project,
            activeClip = uiState.activeClip,
            activeAudioClip = uiState.activeAudioClip,
            activeText = uiState.activeText,
            onClearSubSelection = onClearSubSelection,
            onCommitContinuousEdit = onCommitContinuousEdit,
            onSplit = onSplit,
            onDuplicate = onDuplicate,
            onDeleteClip = onDeleteClip,
            onMoveClip = onMoveClip,
            onTrimActive = onTrimActive,
            onSetImageDuration = onSetImageDuration,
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
            onDuplicateText = onDuplicateText,
            onUpdateText = onUpdateText,
            onDeleteText = onDeleteText,
            onSetClipVolume = onSetClipVolume,
            onToggleClipMute = onToggleClipMute,
            onPickAudioTrack = onPickAudioTrack,
            onSelectAudioClip = onSelectAudioClip,
            onTrimAudioClip = onTrimAudioClip,
            onDuplicateAudioClip = onDuplicateAudioClip,
            onUpdateAudioTrack = onUpdateAudioTrack,
            onToggleAudioTrackMute = onToggleAudioTrackMute,
            onDeleteAudioTrack = onDeleteAudioTrack,
            modifier = dockMod
        )
    }

    val showBottomToolRail = uiState.activeAudioClip == null && uiState.activeText == null
    val bottomRail: @Composable () -> Unit = {
        if (showBottomToolRail) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorToolRailItem(EditorToolTab.TRIM, Icons.Rounded.ContentCut, uiState.activeTool == EditorToolTab.TRIM) { onSetActiveTool(EditorToolTab.TRIM) }
                if (uiState.activeClip?.isImage != true) {
                    EditorToolRailItem(EditorToolTab.SPEED, Icons.Rounded.Speed, uiState.activeTool == EditorToolTab.SPEED) { onSetActiveTool(EditorToolTab.SPEED) }
                }
                EditorToolRailItem(EditorToolTab.COLOR, Icons.Rounded.Palette, uiState.activeTool == EditorToolTab.COLOR) { onSetActiveTool(EditorToolTab.COLOR) }
                EditorToolRailItem(EditorToolTab.TRANSFORM, Icons.Rounded.AspectRatio, uiState.activeTool == EditorToolTab.TRANSFORM) { onSetActiveTool(EditorToolTab.TRANSFORM) }
                EditorToolRailItem(EditorToolTab.TEXT, Icons.Rounded.Title, uiState.activeTool == EditorToolTab.TEXT) { onSetActiveTool(EditorToolTab.TEXT) }
                EditorToolRailItem(EditorToolTab.AUDIO, Icons.Rounded.GraphicEq, uiState.activeTool == EditorToolTab.AUDIO) { onSetActiveTool(EditorToolTab.AUDIO) }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isLandscape = maxWidth >= 560.dp && maxHeight < maxWidth
        if (isLandscape) {
            Column(modifier = Modifier.fillMaxSize()) {
                topBarContent()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.45f)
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
                            .weight(0.55f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        timelinePane(180.dp)
                        toolDockPane(Modifier.fillMaxWidth())
                    }
                }
                bottomRail()
            }
        } else {
            // Portrait phone layout: timeline is the primary workspace, compact controls & clean preview
            val previewTargetHeight = (maxHeight * 0.31f).coerceIn(160.dp, 260.dp)
            val timelineMaxH = (maxHeight * 0.46f).coerceIn(160.dp, 340.dp)
            Column(modifier = Modifier.fillMaxSize()) {
                topBarContent()
                previewStage(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 156.dp, max = previewTargetHeight)
                )
                controlBar()
                Box(modifier = Modifier.weight(1f, fill = true)) {
                    timelinePane(timelineMaxH)
                }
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
    playheadMs: Long,
    totalDurationMs: Long,
    isPlaying: Boolean,
    isPreviewMuted: Boolean,
    snapEnabled: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePlaying: () -> Unit,
    onToggleSnap: () -> Unit,
    onTogglePreviewMuted: () -> Unit,
    onPickClips: () -> Unit,
    onPickAudioTrack: () -> Unit,
    onAddTextQuick: () -> Unit,
    onAddTrack: (EditorTrackType) -> Unit
) {
    var addMenuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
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
                    modifier = Modifier.size(20.dp),
                    tint = if (canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                )
            }
            IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("editor_redo")) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    modifier = Modifier.size(20.dp),
                    tint = if (canRedo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = formatTimecode(playheadMs),
                style = KrypticMonoStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurface
            )
            IconButton(onClick = onTogglePlaying, modifier = Modifier.testTag("editor_play_pause")) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Text(
                text = formatShortTime(totalDurationMs),
                style = KrypticMonoStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            // Optional Snap toggle with >= 48dp accessible hit box
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clickable(onClick = onToggleSnap)
                    .padding(horizontal = 4.dp)
                    .testTag("editor_snap_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = if (snapEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.border(
                        width = 1.dp,
                        color = if (snapEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(999.dp)
                    )
                ) {
                    Text(
                        text = if (snapEnabled) "Snap" else "Free",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = if (snapEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            IconButton(onClick = onTogglePreviewMuted, modifier = Modifier.testTag("editor_preview_mute")) {
                Icon(
                    imageVector = if (isPreviewMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Toggle preview mute",
                    modifier = Modifier.size(19.dp),
                    tint = if (isPreviewMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(onClick = { addMenuOpen = true }, modifier = Modifier.testTag("timeline_add_clip")) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        shape = CircleShape,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add media or track",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
                DropdownMenu(
                    expanded = addMenuOpen,
                    onDismissRequest = { addMenuOpen = false }
                ) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.MovieCreation, contentDescription = null) },
                        text = { Text("Add video or photo") },
                        onClick = {
                            addMenuOpen = false
                            onPickClips()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null) },
                        text = { Text("Import audio file") },
                        onClick = {
                            addMenuOpen = false
                            onPickAudioTrack()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null) },
                        text = { Text("Add text overlay") },
                        onClick = {
                            addMenuOpen = false
                            onAddTextQuick()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text("New Video track") },
                        onClick = {
                            addMenuOpen = false
                            onAddTrack(EditorTrackType.VIDEO)
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null) },
                        text = { Text("New Audio track") },
                        onClick = {
                            addMenuOpen = false
                            onAddTrack(EditorTrackType.AUDIO)
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null) },
                        text = { Text("New Text track") },
                        onClick = {
                            addMenuOpen = false
                            onAddTrack(EditorTrackType.TEXT)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorPreviewStage(
    project: EditorProject,
    playheadMs: Long,
    activeClipFallback: EditorClip?,
    activeTextId: String?,
    isLoadingMedia: Boolean,
    trackPlayers: Map<String, ExoPlayer>,
    onSelectText: (String?) -> Unit,
    onUpdateText: (String, Boolean, (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onCommitContinuousEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(Color.Black)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        val activeVisuals = remember(project, playheadMs) {
            if (playheadMs >= project.totalDurationMs && project.totalDurationMs > 0L) {
                project.activeVisualClipsAt((playheadMs - 1L).coerceAtLeast(0L))
            } else {
                project.activeVisualClipsAt(playheadMs)
            }
        }
        val ratioSourceClip = activeVisuals.lastOrNull() ?: activeClipFallback ?: project.clips.firstOrNull()
        val previewRatio = project.aspectRatio.ratio ?: run {
            val c = ratioSourceClip
            if (c != null && c.height > 0) {
                val rot = c.rotationDeg % 180 != 0
                val w = if (rot) c.height else c.width
                val h = if (rot) c.width else c.height
                (w.toFloat() / h.coerceAtLeast(1).toFloat()).coerceIn(0.45f, 2.2f)
            } else 9f / 16f
        }

        var stageSize by remember { mutableStateOf(IntSize.Zero) }
        var isDraggingText by remember { mutableStateOf(false) }
        var showSnapCenterGuide by remember { mutableStateOf(false) }
        val density = LocalDensity.current
        val primaryColor = MaterialTheme.colorScheme.primary
        val activeByTrackId = remember(activeVisuals) { activeVisuals.associateBy { it.trackId } }

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(previewRatio, matchHeightConstraintsFirst = previewRatio <= 1.25f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .onSizeChanged { stageSize = it }
        ) {
            // Render visible VIDEO tracks bottom-to-top so V2 overlays cleanly over V1, while gaps show black canvas
            project.videoTracks.forEach { track ->
                key(track.id) {
                    val clip = activeByTrackId[track.id]
                    val ep = trackPlayers[track.id]

                    val grade = clip?.colorGrade ?: EditorColorGrade()
                    val rotZ = (clip?.rotationDeg ?: 0).toFloat()
                    val isQuarterTurn = (clip?.rotationDeg ?: 0) % 180 != 0
                    val sX = if (clip?.flipH == true) -1f else 1f
                    val sY = if (clip?.flipV == true) -1f else 1f
                    val localEffMs = if (clip != null) {
                        (playheadMs - clip.timelineStartMs).coerceIn(0L, clip.effectiveDurationMs)
                    } else 0L
                    val fadeMult = clip?.let { computeFadeMultiplier(it, localEffMs) } ?: 1f
                    val alphaVal = if (clip != null && track.visible) {
                        (clip.opacity.coerceIn(0.15f, 1f) * fadeMult).coerceIn(0f, 1f)
                    } else 0f

                    val rotScale = remember(stageSize, clip?.width, clip?.height, isQuarterTurn) {
                        if (!isQuarterTurn || clip == null || stageSize.width <= 0 || stageSize.height <= 0) {
                            1f
                        } else {
                            val sw = stageSize.width.toFloat()
                            val sh = stageSize.height.toFloat()
                            val srcRatio = clip.width.coerceAtLeast(1).toFloat() / clip.height.coerceAtLeast(1).toFloat()
                            val rotRatio = clip.height.coerceAtLeast(1).toFloat() / clip.width.coerceAtLeast(1).toFloat()
                            val rawFitW = if (sw / sh > srcRatio) sh * srcRatio else sw
                            val targetW = if (sw / sh > rotRatio) sh * rotRatio else sw
                            val targetH = targetW / rotRatio.coerceAtLeast(0.01f)
                            if (rawFitW > 0f) (targetH / rawFitW).coerceIn(0.25f, 4f) else 1f
                        }
                    }

                    // Keep PlayerView mounted for each track and fade alpha cleanly during gaps or image clips
                    if (ep != null) {
                        var lastGradeCache by remember { mutableStateOf<EditorColorGrade?>(null) }
                        var cachedLayerPaint by remember { mutableStateOf<Paint?>(null) }
                        val showVideoView = clip != null && !clip.isImage && track.visible
                        val videoAlpha = if (showVideoView) alphaVal else 0f

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = sX
                                    scaleY = sY
                                    alpha = videoAlpha
                                }
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    (LayoutInflater.from(ctx).inflate(R.layout.editor_player_view, null, false) as PlayerView).apply {
                                        this.player = ep
                                    }
                                },
                                update = { pv ->
                                    if (pv.player !== ep) pv.player = ep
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
                    }

                    // Photo / Image clip renderer
                    if (clip != null && clip.isImage && track.visible) {
                        val imageBitmap by produceState<Bitmap?>(initialValue = null, clip.cachePath) {
                            value = withContext(Dispatchers.IO) {
                                decodeScaledBitmap(clip.cachePath, maxSide = 1280)
                            }
                        }
                        val bmp = imageBitmap
                        if (bmp != null) {
                            val composeColorFilter = remember(grade) {
                                if (grade.isNeutral) null
                                else ColorFilter.colorMatrix(
                                    androidx.compose.ui.graphics.ColorMatrix(buildAndroidColorMatrix(grade).array)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = sX
                                        scaleY = sY
                                        alpha = alphaVal
                                    }
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = clip.displayName,
                                    contentScale = ContentScale.Fit,
                                    colorFilter = composeColorFilter,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            rotationZ = rotZ
                                            scaleX = rotScale
                                            scaleY = rotScale
                                        }
                                )
                            }
                        }
                    }
                }
            }

            // Apply top active clip's vignette over visual layers
            val topClip = activeVisuals.lastOrNull()
            if (topClip != null && topClip.colorGrade.vignette > 0.02f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = (topClip.colorGrade.vignette * 0.72f).coerceIn(0f, 0.85f))
                            ),
                            radius = size.maxDimension * 0.72f
                        )
                    )
                }
            }

            // Center vertical & horizontal snap guides while dragging text overlays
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

            // Visible text track overlays ordered by track orderIndex
            if (stageSize.width > 0 && stageSize.height > 0) {
                val stageW = stageSize.width.toFloat()
                val stageH = stageSize.height.toFloat()
                val previewScale = minOf(stageW, stageH) / 360f
                val textTrackOrder = remember(project.textTracks) {
                    project.textTracks.associate { it.id to it.orderIndex }
                }
                val visibleTexts = project.textOverlays
                    .filter {
                        project.isTrackVisible(it.trackId) &&
                            playheadMs in it.startMs..it.endMs &&
                            it.text.isNotBlank()
                    }
                    .sortedBy { textTrackOrder[it.trackId] ?: 0 }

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
                            .padding(horizontal = 14.dp)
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
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(24.dp)
                .clip(CircleShape)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tab.label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.height(1.dp))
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
                                    text = "Pick videos & photos from Explore, layer multi-track audio & text, and strip metadata cleanly",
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
            text = { Text("Remove \"${draftToDelete.title}\" and its temporary cached clips? Your original files are untouched.") },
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

private fun decodeScaledBitmap(path: String, maxSide: Int): Bitmap? {
    val file = File(path)
    if (!file.exists()) return null
    return runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        var sample = 1
        while (opts.outWidth / sample > maxSide || opts.outHeight / sample > maxSide) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(path, decodeOpts)
    }.getOrNull()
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

private fun computeAudioFadeMultiplier(audio: EditorAudioTrack, localPosMs: Long): Float {
    val eff = audio.trimmedDurationMs.coerceAtLeast(1L)
    val inFactor = if (audio.fadeInMs > 50L) {
        (localPosMs.toFloat() / audio.fadeInMs.toFloat()).coerceIn(0f, 1f)
    } else 1f
    val outFactor = if (audio.fadeOutMs > 50L) {
        ((eff - localPosMs).toFloat() / audio.fadeOutMs.toFloat()).coerceIn(0f, 1f)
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
