package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EditorExporter
import com.example.explorer.storage.DirectSaveHelper
import com.example.explorer.ui.InAppFolderPickerDialog
import com.example.model.EditorAudioTrack
import com.example.model.EditorClip
import com.example.model.EditorColorGrade
import com.example.model.EditorColorPresets
import com.example.model.EditorExportSettings
import com.example.model.EditorExportState
import com.example.model.EditorProject
import com.example.model.EditorTextOverlay
import com.example.model.EditorToolTab
import com.example.model.ExportFps
import com.example.model.ExportResolution
import com.example.ui.theme.KrypticMonoStyle
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun KrypticEditorToolBottomRail(
    activeTool: EditorToolTab,
    onSelectTool: (EditorToolTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        KrypticEditorToolRailItem(EditorToolTab.EDIT, Icons.Rounded.Edit, activeTool == EditorToolTab.EDIT) {
            onSelectTool(EditorToolTab.EDIT)
        }
        KrypticEditorToolRailItem(EditorToolTab.TRANSFORM, Icons.Rounded.OpenWith, activeTool == EditorToolTab.TRANSFORM) {
            onSelectTool(EditorToolTab.TRANSFORM)
        }
        KrypticEditorToolRailItem(EditorToolTab.STYLE, Icons.Rounded.Palette, activeTool == EditorToolTab.STYLE) {
            onSelectTool(EditorToolTab.STYLE)
        }
        KrypticEditorToolRailItem(EditorToolTab.TEXT, Icons.Rounded.Title, activeTool == EditorToolTab.TEXT) {
            onSelectTool(EditorToolTab.TEXT)
        }
        KrypticEditorToolRailItem(EditorToolTab.AUDIO, Icons.Rounded.GraphicEq, activeTool == EditorToolTab.AUDIO) {
            onSelectTool(EditorToolTab.AUDIO)
        }
    }
}

@Composable
private fun KrypticEditorToolRailItem(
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
            .padding(horizontal = 8.dp)
            .testTag("editor_tool_${tab.name.lowercase(Locale.US)}"),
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
fun KrypticEditorToolPanelContent(
    tool: EditorToolTab,
    project: EditorProject,
    activeClip: EditorClip?,
    activeAudioClip: EditorAudioTrack?,
    activeText: EditorTextOverlay?,
    reversingClipIds: Set<String> = emptySet(),
    onOpenExpandedSheet: (subTabIndex: Int) -> Unit,
    onClearSubSelection: () -> Unit,
    onSetActiveTool: (EditorToolTab) -> Unit,
    onPickClips: () -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteClip: () -> Unit,
    onNudgeTimelineItem: (Long) -> Unit,
    onToggleReverse: () -> Unit,
    onUnlinkClip: (String) -> Unit,
    onUnlinkAudio: (String) -> Unit,
    onApplyPreset: (EditorColorGrade) -> Unit,
    onResetActiveClipTransform: () -> Unit,
    onResetActiveTextTransform: () -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onSelectText: (String?) -> Unit,
    onAddTextRequest: () -> Unit,
    onEditTextRequest: (EditorTextOverlay) -> Unit,
    onPickSrt: () -> Unit,
    onApplyStyleToAllSubtitles: (String) -> Unit,
    onDuplicateText: (String) -> Unit,
    onDeleteText: (String) -> Unit,
    onToggleClipMute: () -> Unit,
    onPickAudioTrack: () -> Unit,
    onSelectAudioClip: (String?) -> Unit,
    onDuplicateAudioClip: (String) -> Unit,
    onToggleAudioTrackMute: (String) -> Unit,
    onDeleteAudioTrack: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val linkedAudio = remember(activeClip?.id, activeClip?.linkGroupId, project.audioTracks) {
        activeClip?.linkGroupId?.let { gid ->
            project.audioTracks.firstOrNull { it.linkGroupId == gid }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .animateContentSize()
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        when (tool) {
            EditorToolTab.EDIT -> when {
                activeAudioClip != null -> CompactAudioQuickRow(
                    project = project,
                    audio = activeAudioClip,
                    onDone = onClearSubSelection,
                    onToggleMute = { onToggleAudioTrackMute(activeAudioClip.id) },
                    onOpenExpandedSheet = onOpenExpandedSheet,
                    onUnlink = { onUnlinkAudio(activeAudioClip.id) },
                    onDuplicate = { onDuplicateAudioClip(activeAudioClip.id) },
                    onNudge = onNudgeTimelineItem,
                    onPickAudioTrack = onPickAudioTrack,
                    onDelete = { onDeleteAudioTrack(activeAudioClip.id) }
                )

                activeText != null -> CompactTextQuickRow(
                    project = project,
                    activeText = activeText,
                    onDone = onClearSubSelection,
                    onEditText = { onEditTextRequest(activeText) },
                    onOpenExpandedSheet = onOpenExpandedSheet,
                    onNudge = onNudgeTimelineItem,
                    onPickSrt = onPickSrt,
                    onApplyStyleToAllSubtitles = { onApplyStyleToAllSubtitles(activeText.id) },
                    onDuplicate = { onDuplicateText(activeText.id) },
                    onAddNew = onAddTextRequest,
                    onDelete = { onDeleteText(activeText.id) }
                )

                activeClip != null -> {
                    val isLocked = project.isTrackLocked(activeClip.trackId)
                    val isReversing = activeClip.id in reversingClipIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isLocked) LockedTrackPill()
                        CompactToolAction(Icons.Rounded.ContentCut, "Split", onSplit, "editor_split_button")
                        if (activeClip.isImage) {
                            CompactToolTogglePill(
                                label = String.format(Locale.US, "Dur %.1fs", activeClip.effectiveDurationMs / 1000f),
                                icon = Icons.Rounded.Timer,
                                selected = false,
                                onClick = { onOpenExpandedSheet(0) },
                                testTag = "editor_open_duration_sheet"
                            )
                            CompactToolTogglePill(
                                label = "Fades",
                                icon = Icons.Rounded.Gradient,
                                selected = activeClip.fadeInMs > 0L || activeClip.fadeOutMs > 0L,
                                onClick = { onOpenExpandedSheet(1) },
                                testTag = "editor_open_fades_sheet"
                            )
                        } else {
                            CompactToolTogglePill(
                                label = "Trim ${formatShortTime(activeClip.trimStartMs)}-${formatShortTime(activeClip.trimEndMs)}",
                                icon = Icons.Rounded.ContentCut,
                                selected = activeClip.trimStartMs > 0L || activeClip.trimEndMs < activeClip.sourceDurationMs,
                                onClick = { onOpenExpandedSheet(0) },
                                testTag = "editor_open_trim_sheet"
                            )
                            CompactToolTogglePill(
                                label = String.format(Locale.US, "%.2gx", activeClip.speed),
                                icon = Icons.Rounded.Speed,
                                selected = abs(activeClip.speed - 1f) > 0.02f,
                                onClick = { onOpenExpandedSheet(1) },
                                testTag = "editor_open_speed_sheet"
                            )
                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isReversing, onClick = onToggleReverse)
                                    .testTag("editor_reverse_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = if (activeClip.isReversed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = CircleShape,
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (isReversing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(13.dp),
                                                strokeWidth = 1.8.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Icon(
                                                Icons.Rounded.FastRewind,
                                                contentDescription = "Reverse clip",
                                                tint = if (activeClip.isReversed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Text(
                                            text = when {
                                                isReversing -> "Reversing…"
                                                activeClip.isReversed -> "Reversed ✓"
                                                else -> "Reverse"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (activeClip.isReversed) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (activeClip.isReversed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            CompactToolTogglePill(
                                label = "Fades",
                                icon = Icons.Rounded.Gradient,
                                selected = activeClip.fadeInMs > 0L || activeClip.fadeOutMs > 0L,
                                onClick = { onOpenExpandedSheet(2) },
                                testTag = "editor_open_fades_sheet"
                            )
                        }
                        CompactToolAction(
                            icon = Icons.Rounded.OpenWith,
                            label = "Transform",
                            onClick = { onSetActiveTool(EditorToolTab.TRANSFORM) },
                            testTag = "editor_edit_to_transform",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        CompactToolAction(Icons.Rounded.ContentCopy, "Copy", onDuplicate, "editor_duplicate_button")
                        if (activeClip.linkGroupId != null) {
                            CompactToolAction(
                                icon = Icons.Rounded.LinkOff,
                                label = "Unlink",
                                onClick = { onUnlinkClip(activeClip.id) },
                                testTag = "editor_unlink_clip",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        CompactToolAction(Icons.AutoMirrored.Rounded.ArrowBack, "-0.1s", { onNudgeTimelineItem(-100L) }, "editor_move_left")
                        CompactToolAction(Icons.AutoMirrored.Rounded.ArrowForward, "+0.1s", { onNudgeTimelineItem(100L) }, "editor_move_right")
                        CompactToolAction(
                            icon = Icons.Rounded.Delete,
                            label = "Delete",
                            onClick = onDeleteClip,
                            testTag = "editor_delete_clip",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }

                else -> NeutralQuickActionBar(
                    onPickClips = onPickClips,
                    onPickAudioTrack = onPickAudioTrack,
                    onAddText = onAddTextRequest,
                    onPickSrt = onPickSrt
                )
            }

            EditorToolTab.TRANSFORM -> when {
                activeText != null -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactToolAction(Icons.Rounded.Edit, "Edit Text", { onEditTextRequest(activeText) }, "editor_transform_edit_text", tint = MaterialTheme.colorScheme.primary)
                    CompactToolTogglePill(
                        label = "XY ${(activeText.normalizedX * 100).roundToInt()}/${(activeText.normalizedY * 100).roundToInt()}%",
                        icon = Icons.Rounded.OpenWith,
                        selected = !activeText.isTransformDefault,
                        onClick = { onOpenExpandedSheet(0) },
                        testTag = "editor_text_open_transform_sheet"
                    )
                    CompactToolTogglePill(
                        label = String.format(Locale.US, "%.2fx · %+.0f°", activeText.scale, activeText.rotationDeg),
                        icon = Icons.Rounded.ZoomIn,
                        selected = abs(activeText.scale - 1f) > 0.02f || abs(activeText.rotationDeg) > 0.5f,
                        onClick = { onOpenExpandedSheet(0) }
                    )
                    CompactToolAction(Icons.AutoMirrored.Rounded.ArrowBack, "-0.1s", { onNudgeTimelineItem(-100L) }, "editor_text_nudge_left")
                    CompactToolAction(Icons.AutoMirrored.Rounded.ArrowForward, "+0.1s", { onNudgeTimelineItem(100L) }, "editor_text_nudge_right")
                    if (!activeText.isTransformDefault) {
                        CompactToolAction(
                            icon = Icons.Rounded.Refresh,
                            label = "Reset",
                            onClick = onResetActiveTextTransform,
                            testTag = "editor_reset_text_transform",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                activeAudioClip != null -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactToolTogglePill(
                        label = "Start ${formatShortTime(activeAudioClip.startOffsetMs)}",
                        icon = Icons.Rounded.Schedule,
                        selected = false,
                        onClick = { onOpenExpandedSheet(2) },
                        testTag = "editor_audio_open_offset_sheet"
                    )
                    CompactToolAction(Icons.AutoMirrored.Rounded.ArrowBack, "-0.1s", { onNudgeTimelineItem(-100L) }, "editor_aud_nudge_left")
                    CompactToolAction(Icons.AutoMirrored.Rounded.ArrowForward, "+0.1s", { onNudgeTimelineItem(100L) }, "editor_aud_nudge_right")
                }

                activeClip != null -> {
                    val isLocked = project.isTrackLocked(activeClip.trackId)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isLocked) LockedTrackPill()
                        CompactToolTogglePill(
                            label = "Pos",
                            icon = Icons.Rounded.OpenWith,
                            selected = abs(activeClip.offsetXFraction) > 0.01f || abs(activeClip.offsetYFraction) > 0.01f,
                            onClick = { onOpenExpandedSheet(0) },
                            testTag = "editor_open_position_sheet"
                        )
                        CompactToolTogglePill(
                            label = String.format(Locale.US, "%.2fx · %+.0f°", activeClip.scale, activeClip.freeRotationDeg),
                            icon = Icons.Rounded.ZoomIn,
                            selected = abs(activeClip.scale - 1f) > 0.02f || abs(activeClip.freeRotationDeg) > 0.5f,
                            onClick = { onOpenExpandedSheet(1) },
                            testTag = "editor_open_scale_angle_sheet"
                        )
                        CompactToolAction(Icons.Rounded.Rotate90DegreesCw, "${activeClip.rotationDeg}°", onRotate90, "editor_rotate")
                        CompactToolAction(Icons.Rounded.Flip, if (activeClip.flipH) "Flip H ✓" else "Flip H", onFlipH, "editor_flip_h")
                        CompactToolAction(Icons.Rounded.Flip, if (activeClip.flipV) "Flip V ✓" else "Flip V", onFlipV, "editor_flip_v")
                        CompactToolTogglePill(
                            label = "${(activeClip.opacity * 100).roundToInt()}%",
                            icon = Icons.Rounded.Opacity,
                            selected = activeClip.opacity < 0.99f,
                            onClick = { onOpenExpandedSheet(2) },
                            testTag = "editor_open_opacity_sheet"
                        )
                        CompactToolTogglePill(
                            label = "Ratio ${project.aspectRatio.label}",
                            icon = Icons.Rounded.AspectRatio,
                            selected = false,
                            onClick = { onOpenExpandedSheet(2) },
                            testTag = "editor_open_ratio_sheet"
                        )
                        if (!activeClip.isTransformDefault || activeClip.opacity < 0.99f) {
                            CompactToolAction(
                                icon = Icons.Rounded.Refresh,
                                label = "Reset",
                                onClick = onResetActiveClipTransform,
                                testTag = "editor_reset_transform",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                else -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactToolTogglePill(
                        label = "Canvas ${project.aspectRatio.label}",
                        icon = Icons.Rounded.AspectRatio,
                        selected = false,
                        onClick = { onOpenExpandedSheet(0) },
                        testTag = "editor_open_aspect_sheet"
                    )
                }
            }

            EditorToolTab.STYLE -> when {
                activeText != null -> CompactTextQuickRow(
                    project = project,
                    activeText = activeText,
                    onDone = onClearSubSelection,
                    onEditText = { onEditTextRequest(activeText) },
                    onOpenExpandedSheet = onOpenExpandedSheet,
                    onNudge = onNudgeTimelineItem,
                    onPickSrt = onPickSrt,
                    onApplyStyleToAllSubtitles = { onApplyStyleToAllSubtitles(activeText.id) },
                    onDuplicate = { onDuplicateText(activeText.id) },
                    onAddNew = onAddTextRequest,
                    onDelete = { onDeleteText(activeText.id) }
                )

                activeAudioClip != null -> CompactAudioQuickRow(
                    project = project,
                    audio = activeAudioClip,
                    onDone = onClearSubSelection,
                    onToggleMute = { onToggleAudioTrackMute(activeAudioClip.id) },
                    onOpenExpandedSheet = onOpenExpandedSheet,
                    onUnlink = { onUnlinkAudio(activeAudioClip.id) },
                    onDuplicate = { onDuplicateAudioClip(activeAudioClip.id) },
                    onNudge = onNudgeTimelineItem,
                    onPickAudioTrack = onPickAudioTrack,
                    onDelete = { onDeleteAudioTrack(activeAudioClip.id) }
                )

                activeClip != null -> {
                    val grade = activeClip.colorGrade
                    val hasWb = abs(grade.warmth) > 0.01f || abs(grade.tint) > 0.01f || abs(grade.saturation - 1f) > 0.01f
                    val hasHsl = grade.normalizedBands().any { !it.isNeutral }
                    val hasDetail = grade.sharpen > 0.01f || grade.vignette > 0.01f
                    val hasAdjust = abs(grade.brightness) > 0.01f || abs(grade.contrast - 1f) > 0.01f ||
                        abs(grade.highlights) > 0.01f || abs(grade.shadows) > 0.01f

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactToolTogglePill(
                            label = "Adjust",
                            icon = Icons.Rounded.Tune,
                            selected = hasAdjust,
                            onClick = { onOpenExpandedSheet(0) },
                            testTag = "editor_open_style_adjust"
                        )
                        CompactToolTogglePill(
                            label = "White balance",
                            icon = Icons.Rounded.WbSunny,
                            selected = hasWb,
                            onClick = { onOpenExpandedSheet(1) },
                            testTag = "editor_open_style_wb"
                        )
                        CompactToolTogglePill(
                            label = "HSL",
                            icon = Icons.Rounded.Palette,
                            selected = hasHsl,
                            onClick = { onOpenExpandedSheet(2) },
                            testTag = "editor_open_style_hsl"
                        )
                        CompactToolTogglePill(
                            label = "Detail",
                            icon = Icons.Rounded.AutoFixHigh,
                            selected = hasDetail,
                            onClick = { onOpenExpandedSheet(3) },
                            testTag = "editor_open_style_detail"
                        )
                        CompactToolTogglePill(
                            label = "Presets",
                            selected = !grade.isNeutral && grade.presetName != "Custom",
                            onClick = { onOpenExpandedSheet(4) },
                            testTag = "editor_open_style_presets"
                        )
                        EditorColorPresets.all.forEach { preset ->
                            CompactToolTogglePill(
                                label = preset.presetName,
                                selected = grade.presetName == preset.presetName,
                                onClick = { onApplyPreset(preset) }
                            )
                        }
                        if (!grade.isNeutral) {
                            IconButton(onClick = { onApplyPreset(EditorColorGrade()) }) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "Reset color",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                else -> NeutralQuickActionBar(
                    onPickClips = onPickClips,
                    onPickAudioTrack = onPickAudioTrack,
                    onAddText = onAddTextRequest,
                    onPickSrt = onPickSrt
                )
            }

            EditorToolTab.TEXT -> if (activeText != null) {
                CompactTextQuickRow(
                    project = project,
                    activeText = activeText,
                    onDone = onClearSubSelection,
                    onEditText = { onEditTextRequest(activeText) },
                    onOpenExpandedSheet = onOpenExpandedSheet,
                    onNudge = onNudgeTimelineItem,
                    onPickSrt = onPickSrt,
                    onApplyStyleToAllSubtitles = { onApplyStyleToAllSubtitles(activeText.id) },
                    onDuplicate = { onDuplicateText(activeText.id) },
                    onAddNew = onAddTextRequest,
                    onDelete = { onDeleteText(activeText.id) }
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactToolAction(Icons.Rounded.Add, "Add Text", onAddTextRequest, "editor_add_text_button", tint = MaterialTheme.colorScheme.primary)
                    CompactToolAction(Icons.Rounded.Subtitles, "Import SRT", onPickSrt, "editor_import_srt_button", tint = MaterialTheme.colorScheme.secondary)
                    project.textOverlays.forEach { ov ->
                        CompactToolTogglePill(
                            label = ov.text.take(14),
                            icon = Icons.Rounded.Title,
                            selected = false,
                            onClick = { onSelectText(ov.id) }
                        )
                    }
                }
            }

            EditorToolTab.AUDIO -> {
                val resolvedAudio = activeAudioClip ?: linkedAudio
                when {
                    resolvedAudio != null -> CompactAudioQuickRow(
                        project = project,
                        audio = resolvedAudio,
                        onDone = if (activeAudioClip != null) onClearSubSelection else null,
                        onToggleMute = { onToggleAudioTrackMute(resolvedAudio.id) },
                        onOpenExpandedSheet = onOpenExpandedSheet,
                        onUnlink = { onUnlinkAudio(resolvedAudio.id) },
                        onDuplicate = { onDuplicateAudioClip(resolvedAudio.id) },
                        onNudge = onNudgeTimelineItem,
                        onPickAudioTrack = onPickAudioTrack,
                        onDelete = { onDeleteAudioTrack(resolvedAudio.id) }
                    )

                    activeClip != null && !activeClip.hasDetachedAudio -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactToolAction(
                            icon = Icons.Rounded.Add,
                            label = "Import Audio",
                            onClick = onPickAudioTrack,
                            testTag = "editor_add_audio_button",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        if (activeClip.hasAudio && !activeClip.isImage) {
                            IconButton(
                                onClick = onToggleClipMute,
                                modifier = Modifier.testTag("editor_clip_mute")
                            ) {
                                Icon(
                                    imageVector = if (activeClip.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Toggle clip audio mute",
                                    tint = if (activeClip.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            CompactToolTogglePill(
                                label = if (activeClip.muted) "Muted" else "Clip Vol ${(activeClip.volume * 100f).roundToInt()}%",
                                icon = Icons.Rounded.GraphicEq,
                                selected = !activeClip.muted && abs(activeClip.volume - 1f) > 0.02f,
                                onClick = { onOpenExpandedSheet(0) },
                                testTag = "editor_open_clip_volume_sheet"
                            )
                        } else {
                            Text(
                                text = if (activeClip.isImage) "Photo clip has no audio · Tap Import Audio" else "Video clip has no audio stream",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }

                    else -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactToolAction(
                            icon = Icons.Rounded.Add,
                            label = "Import Audio",
                            onClick = onPickAudioTrack,
                            testTag = "editor_add_audio_button",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        project.audioTracks.forEach { track ->
                            CompactToolTogglePill(
                                label = track.displayName.take(14),
                                icon = Icons.Rounded.GraphicEq,
                                selected = false,
                                onClick = { onSelectAudioClip(track.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KrypticEditorTextInputDialogs(
    showAddTextDialog: Boolean,
    editingTextTarget: EditorTextOverlay?,
    onDismissAddText: () -> Unit,
    onDismissEditText: () -> Unit,
    onAddText: (String) -> Unit,
    onSaveEditedText: (String, String) -> Unit
) {
    if (showAddTextDialog) {
        var draft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissAddText,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Add Text Overlay") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(120) },
                    label = { Text("Title or caption") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (draft.isNotBlank()) onAddText(draft)
                        onDismissAddText()
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = onDismissAddText) { Text("Cancel") }
            }
        )
    }

    if (editingTextTarget != null) {
        var editDraft by remember(editingTextTarget.id) { mutableStateOf(editingTextTarget.text) }
        AlertDialog(
            onDismissRequest = onDismissEditText,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Edit Text") },
            text = {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = { editDraft = it.take(120) },
                    label = { Text("Title or caption") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = editDraft.isNotBlank(),
                    onClick = {
                        val cleaned = editDraft.trim()
                        if (cleaned.isNotBlank()) {
                            onSaveEditedText(editingTextTarget.id, cleaned)
                        }
                        onDismissEditText()
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = onDismissEditText) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CompactAudioQuickRow(
    project: EditorProject,
    audio: EditorAudioTrack,
    onDone: (() -> Unit)?,
    onToggleMute: () -> Unit,
    onOpenExpandedSheet: (Int) -> Unit,
    onUnlink: () -> Unit,
    onDuplicate: () -> Unit,
    onNudge: (Long) -> Unit,
    onPickAudioTrack: () -> Unit,
    onDelete: () -> Unit
) {
    val isAudioTrackLocked = project.isTrackLocked(audio.trackId)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (onDone != null) {
            CompactToolAction(
                icon = Icons.Rounded.Check,
                label = "Done",
                onClick = onDone,
                testTag = "editor_audio_done",
                tint = MaterialTheme.colorScheme.tertiary
            )
        }
        if (isAudioTrackLocked) LockedTrackPill()
        IconButton(onClick = onToggleMute) {
            Icon(
                if (audio.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "Mute audio clip",
                tint = if (audio.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(18.dp)
            )
        }
        CompactToolTogglePill(
            label = if (audio.muted) "Muted" else "Vol ${(audio.volume * 100).roundToInt()}%",
            icon = Icons.Rounded.GraphicEq,
            selected = !audio.muted && abs(audio.volume - 1f) > 0.02f,
            onClick = { onOpenExpandedSheet(0) },
            testTag = "editor_open_audio_level_sheet"
        )
        CompactToolTogglePill(
            label = "Trim ${formatShortTime(audio.trimStartMs)}-${formatShortTime(audio.trimEndMs)}",
            icon = Icons.Rounded.ContentCut,
            selected = audio.trimStartMs > 0L || audio.trimEndMs < audio.durationMs,
            onClick = { onOpenExpandedSheet(1) },
            testTag = "editor_open_audio_trim_sheet"
        )
        CompactToolTogglePill(
            label = "Pos ${formatShortTime(audio.startOffsetMs)}",
            icon = Icons.Rounded.Schedule,
            selected = false,
            onClick = { onOpenExpandedSheet(2) },
            testTag = "editor_open_audio_pos_sheet"
        )
        CompactToolTogglePill(
            label = "Fades",
            icon = Icons.Rounded.Gradient,
            selected = audio.fadeInMs > 0L || audio.fadeOutMs > 0L,
            onClick = { onOpenExpandedSheet(3) },
            testTag = "editor_open_audio_fades_sheet"
        )
        if (audio.linkGroupId != null) {
            CompactToolAction(
                icon = Icons.Rounded.LinkOff,
                label = "Unlink",
                onClick = onUnlink,
                testTag = "editor_unlink_audio",
                tint = MaterialTheme.colorScheme.primary
            )
        }
        CompactToolAction(Icons.Rounded.Add, "Import", onPickAudioTrack, "editor_add_audio_button")
        CompactToolAction(Icons.Rounded.ContentCopy, "Copy", onDuplicate, "editor_duplicate_audio")
        CompactToolAction(Icons.AutoMirrored.Rounded.ArrowBack, "-0.1s", { onNudge(-100L) }, "editor_audio_nudge_left")
        CompactToolAction(Icons.AutoMirrored.Rounded.ArrowForward, "+0.1s", { onNudge(100L) }, "editor_audio_nudge_right")
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = "Delete audio clip",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun CompactTextQuickRow(
    project: EditorProject,
    activeText: EditorTextOverlay,
    onDone: () -> Unit,
    onEditText: () -> Unit,
    onOpenExpandedSheet: (Int) -> Unit,
    onNudge: (Long) -> Unit,
    onPickSrt: () -> Unit,
    onApplyStyleToAllSubtitles: () -> Unit,
    onDuplicate: () -> Unit,
    onAddNew: () -> Unit,
    onDelete: () -> Unit
) {
    val isTextTrackLocked = project.isTrackLocked(activeText.trackId)
    val subCount = remember(project.textOverlays) {
        project.textOverlays.count {
            it.isSubtitle || it.trackId == EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompactToolAction(
            icon = Icons.Rounded.Check,
            label = "Done",
            onClick = onDone,
            testTag = "editor_text_done",
            tint = MaterialTheme.colorScheme.secondary
        )
        if (isTextTrackLocked) LockedTrackPill()
        CompactToolAction(
            icon = Icons.Rounded.Edit,
            label = "Edit",
            onClick = onEditText,
            testTag = "editor_edit_text_button",
            tint = MaterialTheme.colorScheme.primary
        )
        CompactToolTogglePill(
            label = "Transform",
            icon = Icons.Rounded.OpenWith,
            selected = !activeText.isTransformDefault,
            onClick = { onOpenExpandedSheet(0) },
            testTag = "editor_open_text_transform_sheet"
        )
        CompactToolTogglePill(
            label = "Time",
            icon = Icons.Rounded.Schedule,
            selected = false,
            onClick = { onOpenExpandedSheet(1) },
            testTag = "editor_open_text_time_sheet"
        )
        CompactToolTogglePill(
            label = "Colors",
            icon = Icons.Rounded.Palette,
            swatchColor = Color(activeText.colorHex),
            selected = false,
            onClick = { onOpenExpandedSheet(2) },
            testTag = "editor_open_text_color_sheet"
        )
        CompactToolTogglePill(
            label = if (activeText.hasBackgroundPill) "Pill" else "Pill Off",
            selected = activeText.hasBackgroundPill,
            onClick = { onOpenExpandedSheet(3) },
            testTag = "editor_open_text_pill_sheet"
        )
        if (activeText.isSubtitle || subCount > 1) {
            CompactToolAction(
                icon = Icons.Rounded.Subtitles,
                label = "Apply All Subs",
                onClick = onApplyStyleToAllSubtitles,
                testTag = "editor_apply_all_subs",
                tint = MaterialTheme.colorScheme.primary
            )
        }
        CompactToolAction(Icons.AutoMirrored.Rounded.ArrowBack, "-0.1s", { onNudge(-100L) }, "editor_text_left")
        CompactToolAction(Icons.AutoMirrored.Rounded.ArrowForward, "+0.1s", { onNudge(100L) }, "editor_text_right")
        CompactToolAction(Icons.Rounded.Subtitles, "Import SRT", onPickSrt, "editor_import_srt_button")
        CompactToolAction(Icons.Rounded.ContentCopy, "Copy", onDuplicate, "editor_duplicate_text")
        CompactToolAction(Icons.Rounded.Add, "New", onAddNew, "editor_add_text_button")
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = "Delete text",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun NeutralQuickActionBar(
    onPickClips: () -> Unit,
    onPickAudioTrack: () -> Unit,
    onAddText: () -> Unit,
    onPickSrt: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompactToolAction(
            icon = Icons.Rounded.MovieCreation,
            label = "Add Clip",
            onClick = onPickClips,
            testTag = "editor_neutral_add_clip",
            tint = MaterialTheme.colorScheme.primary
        )
        CompactToolAction(
            icon = Icons.Rounded.MusicNote,
            label = "Import Audio",
            onClick = onPickAudioTrack,
            testTag = "editor_neutral_add_audio",
            tint = MaterialTheme.colorScheme.tertiary
        )
        CompactToolAction(
            icon = Icons.Rounded.Title,
            label = "Add Text",
            onClick = onAddText,
            testTag = "editor_neutral_add_text",
            tint = MaterialTheme.colorScheme.secondary
        )
        CompactToolAction(
            icon = Icons.Rounded.Subtitles,
            label = "Import SRT",
            onClick = onPickSrt,
            testTag = "editor_neutral_import_srt"
        )
    }
}

@Composable
private fun LockedTrackPill() {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
        Text("Locked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun selectedPrimaryChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.primary,
    selectedLeadingIconColor = MaterialTheme.colorScheme.primary
)

@Composable
private fun CompactToolAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = CircleShape,
            modifier = Modifier.height(34.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CompactToolTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    swatchColor: Color? = null,
    testTag: String? = null
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = bg,
            shape = CircleShape,
            modifier = Modifier.height(34.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (icon != null && swatchColor == null) {
                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1
                )
                if (swatchColor != null) {
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactLabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    onReset: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val safeStart = range.start
    val safeEnd = range.endInclusive.coerceAtLeast(safeStart + 0.001f)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, style = KrypticMonoStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.primary)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Slider(
                value = value.coerceIn(safeStart, safeEnd),
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                valueRange = safeStart..safeEnd,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
            )
            if (onReset != null) {
                IconButton(onClick = onReset) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reset $label",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KrypticEditorExportBottomSheet(
    project: EditorProject,
    settings: EditorExportSettings,
    exportState: EditorExportState,
    onUpdateSettings: ((EditorExportSettings) -> EditorExportSettings) -> Unit,
    onStartExport: () -> Unit,
    onCancelExport: () -> Unit,
    onDismiss: () -> Unit,
    onOpenUri: (Uri) -> Unit,
    onShareUri: (Uri) -> Unit,
    onSendToDismantle: (Uri) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showFolderPicker by remember { mutableStateOf(false) }

    val (estW, estH) = remember(project, settings) {
        EditorExporter.estimateOutputDimensions(project, settings)
    }
    val destLabel = remember(settings.exportFolderPath) {
        settings.exportFolderPath?.let { path ->
            val f = File(path)
            if (f.exists()) DirectSaveHelper.displayFolderName(f) else "Movies/Kryptic Files"
        } ?: "Movies/Kryptic Files"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (exportState) {
                EditorExportState.Idle -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Export Video", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "$estW × $estH · Saves to $destLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showFolderPicker = true }) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = "Choose export folder",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Text("Resolution", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportResolution.entries.forEach { res ->
                            FilterChip(
                                selected = settings.resolution == res,
                                onClick = { onUpdateSettings { it.copy(resolution = res) } },
                                label = { Text(res.label) },
                                colors = selectedPrimaryChipColors()
                            )
                        }
                    }

                    Text("Frame rate", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportFps.entries.forEach { fps ->
                            FilterChip(
                                selected = settings.fps == fps,
                                onClick = { onUpdateSettings { it.copy(fps = fps) } },
                                label = { Text(fps.label) },
                                colors = selectedPrimaryChipColors()
                            )
                        }
                    }

                    if (!settings.useHardwareEncoder) {
                        CompactLabeledSlider(
                            label = "Quality (CRF — lower is sharper)",
                            valueText = "CRF ${settings.crf}",
                            value = settings.crf.toFloat(),
                            range = 14f..28f,
                            onValueChange = { v -> onUpdateSettings { it.copy(crf = v.roundToInt()) } }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hardware Encoder", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = if (settings.useHardwareEncoder) "Fast device MediaCodec bitrate" else "Software libx264 (CRF quality)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.useHardwareEncoder,
                            onCheckedChange = { checked -> onUpdateSettings { it.copy(useHardwareEncoder = checked) } }
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Strip Metadata", style = MaterialTheme.typography.labelLarge)
                                    Text("Remove EXIF, chapters & provenance tags", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(
                                checked = settings.stripMetadata,
                                onCheckedChange = { checked -> onUpdateSettings { it.copy(stripMetadata = checked) } }
                            )
                        }
                    }

                    Button(
                        onClick = onStartExport,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("editor_start_export_button")
                    ) {
                        Text("Render MP4", fontWeight = FontWeight.SemiBold)
                    }
                }

                is EditorExportState.Rendering -> {
                    Text("Rendering Video…", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(exportState.stage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LinearProgressIndicator(
                        progress = { exportState.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${(exportState.progress * 100f).roundToInt()}%",
                        style = KrypticMonoStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedButton(
                        onClick = onCancelExport,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Cancel Export")
                    }
                }

                is EditorExportState.Completed -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(28.dp))
                        Column {
                            Text("Export Complete", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${exportState.displayName} · ${exportState.destinationLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { onOpenUri(exportState.outputUri) }, shape = CircleShape, modifier = Modifier.weight(1f).height(48.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open")
                        }
                        OutlinedButton(onClick = { onShareUri(exportState.outputUri) }, shape = CircleShape, modifier = Modifier.weight(1f).height(48.dp)) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                    OutlinedButton(
                        onClick = { onSendToDismantle(exportState.outputUri) },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Inspect in Dismantle")
                    }
                    Button(
                        onClick = onDismiss,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Done")
                    }
                }

                is EditorExportState.Failed -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(28.dp))
                        Text("Export Failed", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = exportState.message,
                            style = KrypticMonoStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Button(
                        onClick = onStartExport,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Retry Export")
                    }
                }
            }
        }
    }

    if (showFolderPicker) {
        val startDir = remember(settings.exportFolderPath) {
            val custom = settings.exportFolderPath?.let { File(it) }
            if (custom != null && custom.exists() && custom.isDirectory) custom
            else {
                @Suppress("DEPRECATION")
                File(
                    android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES),
                    "Kryptic Files"
                ).takeIf { it.exists() } ?: DirectSaveHelper.defaultDownloadsDir()
            }
        }
        InAppFolderPickerDialog(
            title = "Export folder",
            initialDir = startDir,
            confirmLabel = "Use folder",
            onDismiss = { showFolderPicker = false },
            onSelectFolder = { dir ->
                showFolderPicker = false
                onUpdateSettings { it.copy(exportFolderPath = dir.absolutePath) }
            }
        )
    }
}
