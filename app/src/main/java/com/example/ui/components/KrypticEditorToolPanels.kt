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
import androidx.compose.material.icons.rounded.ChevronLeft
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
import androidx.compose.material.icons.rounded.GroupWork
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
import com.example.model.EditorSheetType
import com.example.model.EditorTextOverlay
import com.example.model.EditorToolTab
import com.example.model.EditorTrackType
import com.example.model.ExportFps
import com.example.model.ExportResolution
import com.example.model.timelineItemKey
import com.example.ui.theme.KrypticMonoStyle
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun KrypticEditorToolBottomRail(
    project: EditorProject,
    activeClip: EditorClip?,
    activeAudioClip: EditorAudioTrack?,
    activeText: EditorTextOverlay?,
    activeSheet: EditorSheetType?,
    isToolSheetExpanded: Boolean,
    reversingClipIds: Set<String>,
    onDeselect: () -> Unit,
    onOpenSheet: (EditorSheetType) -> Unit,
    onLockedTap: () -> Unit,
    // Create bar actions (nothing selected)
    onPickClips: () -> Unit,
    onPickAudioTrack: () -> Unit,
    onAddText: () -> Unit,
    onPickSrt: () -> Unit,
    // Instant actions (keep timeline visible)
    onSplit: () -> Unit,
    onDuplicateClip: () -> Unit,
    onDeleteClip: () -> Unit,
    onToggleReverse: () -> Unit,
    onUnlinkClip: (String) -> Unit,
    onToggleAudioMute: (String) -> Unit,
    onUnlinkAudio: (String) -> Unit,
    onDuplicateAudio: (String) -> Unit,
    onDeleteAudio: (String) -> Unit,
    onEditText: (EditorTextOverlay) -> Unit,
    onDuplicateText: (String) -> Unit,
    onDeleteText: (String) -> Unit,
    // Multi-selection & cross-track grouping
    selectedTimelineKeys: Set<String> = emptySet(),
    onGroupSelected: () -> Unit = {},
    onUngroupSelected: () -> Unit = {},
    onDeleteSelected: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val bgColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val isMultiSelect = selectedTimelineKeys.size >= 2
    val hasGroupedSelection = remember(project, selectedTimelineKeys, activeClip?.groupId, activeAudioClip?.groupId, activeText?.groupId) {
        if (isMultiSelect) {
            project.clips.any { timelineItemKey(EditorTrackType.VIDEO, it.id) in selectedTimelineKeys && it.groupId != null } ||
                project.audioTracks.any { timelineItemKey(EditorTrackType.AUDIO, it.id) in selectedTimelineKeys && it.groupId != null } ||
                project.textOverlays.any { timelineItemKey(EditorTrackType.TEXT, it.id) in selectedTimelineKeys && it.groupId != null }
        } else {
            activeClip?.groupId != null || activeAudioClip?.groupId != null || activeText?.groupId != null
        }
    }
    val isLocked = remember(project, activeClip?.trackId, activeAudioClip?.trackId, activeText?.trackId, isMultiSelect) {
        if (isMultiSelect) {
            false
        } else {
            when {
                activeClip != null -> project.isTrackLocked(activeClip.trackId)
                activeAudioClip != null -> project.isTrackLocked(activeAudioClip.trackId)
                activeText != null -> project.isTrackLocked(activeText.trackId)
                else -> false
            }
        }
    }

    val barGuard: (() -> Unit) -> () -> Unit = { action ->
        { if (isLocked) onLockedTap() else action() }
    }

    when {
        !isMultiSelect && activeClip == null && activeAudioClip == null && activeText == null -> {
            // Mode 0: Create Bar (4 evenly spaced items, zero scroll, zero dead dimmed buttons)
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(bgColor),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DynamicBarItem(
                    label = "Media",
                    icon = Icons.Rounded.MovieCreation,
                    selected = false,
                    dimmed = false,
                    testTag = "bar_create_media",
                    onClick = onPickClips
                )
                DynamicBarItem(
                    label = "Audio",
                    icon = Icons.Rounded.GraphicEq,
                    selected = false,
                    dimmed = false,
                    testTag = "bar_create_audio",
                    onClick = onPickAudioTrack
                )
                DynamicBarItem(
                    label = "Text",
                    icon = Icons.Rounded.Title,
                    selected = false,
                    dimmed = false,
                    testTag = "bar_create_text",
                    onClick = onAddText
                )
                DynamicBarItem(
                    label = "Subtitles",
                    icon = Icons.Rounded.Subtitles,
                    selected = false,
                    dimmed = false,
                    testTag = "bar_create_subtitles",
                    onClick = onPickSrt
                )
            }
        }

        isMultiSelect -> {
            // Multi-select bar mode: deselect, count badge, Group, optional Ungroup, Delete selected
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(bgColor),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(48.dp)
                        .clickable(onClick = onDeselect)
                        .testTag("bar_back_deselect"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "Clear selection",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .testTag("bar_multi_count")
                ) {
                    Text(
                        text = "${selectedTimelineKeys.size} selected",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DynamicBarItem(
                        label = "Group",
                        icon = Icons.Rounded.GroupWork,
                        selected = false,
                        dimmed = false,
                        testTag = "bar_multi_group",
                        onClick = onGroupSelected
                    )
                    if (hasGroupedSelection) {
                        DynamicBarItem(
                            label = "Ungroup",
                            icon = Icons.Rounded.LinkOff,
                            selected = false,
                            dimmed = false,
                            testTag = "bar_multi_ungroup",
                            onClick = onUngroupSelected
                        )
                    }
                    DynamicBarItem(
                        label = "Delete (${selectedTimelineKeys.size})",
                        icon = Icons.Rounded.Delete,
                        selected = false,
                        dimmed = false,
                        testTag = "bar_multi_delete",
                        onClick = onDeleteSelected,
                        isDestructive = true
                    )
                }
            }
        }

        else -> {
            // Context-specific dynamic bar with pinned "‹" deselect button on the left
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(bgColor),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(48.dp)
                        .clickable(onClick = onDeselect)
                        .testTag("bar_back_deselect"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "Deselect",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }

                if (isLocked) {
                    Box(
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            .padding(horizontal = 5.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Track locked",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when {
                        activeClip != null && !activeClip.isImage -> {
                            // Mode 1: Video clip selected
                            val isReversing = activeClip.id in reversingClipIds
                            DynamicBarItem("Split", Icons.Rounded.ContentCut, false, isLocked, "bar_split", barGuard(onSplit))
                            DynamicBarItem("Speed", Icons.Rounded.Speed, isToolSheetExpanded && activeSheet == EditorSheetType.SPEED, isLocked, "bar_speed", barGuard { onOpenSheet(EditorSheetType.SPEED) }, hasDot = activeClip.isSpeedModified)
                            DynamicBarItem("Color", Icons.Rounded.Palette, isToolSheetExpanded && activeSheet == EditorSheetType.COLOR, isLocked, "bar_color", barGuard { onOpenSheet(EditorSheetType.COLOR) }, hasDot = activeClip.isColorModified)
                            DynamicBarItem("Transform", Icons.Rounded.OpenWith, isToolSheetExpanded && activeSheet == EditorSheetType.TRANSFORM, isLocked, "bar_transform", barGuard { onOpenSheet(EditorSheetType.TRANSFORM) }, hasDot = !activeClip.isTransformDefault)
                            DynamicBarItem("Audio", Icons.AutoMirrored.Rounded.VolumeUp, isToolSheetExpanded && activeSheet == EditorSheetType.AUDIO, isLocked, "bar_audio", barGuard { onOpenSheet(EditorSheetType.AUDIO) }, hasDot = activeClip.isAudioModified)
                            DynamicBarItem("Fades", Icons.Rounded.Gradient, isToolSheetExpanded && activeSheet == EditorSheetType.FADES, isLocked, "bar_fades", barGuard { onOpenSheet(EditorSheetType.FADES) }, hasDot = activeClip.isFadesModified)
                            DynamicBarItem("Trim", Icons.Rounded.Timer, isToolSheetExpanded && activeSheet == EditorSheetType.TRIM, isLocked, "bar_trim", barGuard { onOpenSheet(EditorSheetType.TRIM) }, hasDot = activeClip.isTrimModified)
                            DynamicBarItem(
                                label = when {
                                    isReversing -> "Rev…"
                                    activeClip.isReversed -> "Reversed"
                                    else -> "Reverse"
                                },
                                icon = Icons.Rounded.FastRewind,
                                selected = activeClip.isReversed,
                                dimmed = isLocked,
                                isBusy = isReversing,
                                testTag = "bar_reverse",
                                onClick = barGuard { if (!isReversing) onToggleReverse() }
                            )
                            if (activeClip.linkGroupId != null) {
                                DynamicBarItem("Unlink", Icons.Rounded.LinkOff, false, isLocked, "bar_unlink", barGuard { onUnlinkClip(activeClip.id) })
                            }
                            if (activeClip.groupId != null) {
                                DynamicBarItem("Ungroup", Icons.Rounded.GroupWork, false, isLocked, "bar_ungroup", barGuard(onUngroupSelected))
                            }
                            DynamicBarItem("Duplicate", Icons.Rounded.ContentCopy, false, isLocked, "bar_duplicate", barGuard(onDuplicateClip))
                            DynamicBarItem("Delete", Icons.Rounded.Delete, false, isLocked, "bar_delete", barGuard(onDeleteClip), isDestructive = true)
                        }

                        activeClip != null && activeClip.isImage -> {
                            // Mode 2: Photo clip selected (no video-only Speed/Reverse/Audio/Unlink)
                            DynamicBarItem("Split", Icons.Rounded.ContentCut, false, isLocked, "bar_split", barGuard(onSplit))
                            DynamicBarItem("Duration", Icons.Rounded.Schedule, isToolSheetExpanded && activeSheet == EditorSheetType.DURATION, isLocked, "bar_duration", barGuard { onOpenSheet(EditorSheetType.DURATION) }, hasDot = activeClip.isDurationModified)
                            DynamicBarItem("Color", Icons.Rounded.Palette, isToolSheetExpanded && activeSheet == EditorSheetType.COLOR, isLocked, "bar_color", barGuard { onOpenSheet(EditorSheetType.COLOR) }, hasDot = activeClip.isColorModified)
                            DynamicBarItem("Transform", Icons.Rounded.OpenWith, isToolSheetExpanded && activeSheet == EditorSheetType.TRANSFORM, isLocked, "bar_transform", barGuard { onOpenSheet(EditorSheetType.TRANSFORM) }, hasDot = !activeClip.isTransformDefault)
                            DynamicBarItem("Fades", Icons.Rounded.Gradient, isToolSheetExpanded && activeSheet == EditorSheetType.FADES, isLocked, "bar_fades", barGuard { onOpenSheet(EditorSheetType.FADES) }, hasDot = activeClip.isFadesModified)
                            if (activeClip.groupId != null) {
                                DynamicBarItem("Ungroup", Icons.Rounded.GroupWork, false, isLocked, "bar_ungroup", barGuard(onUngroupSelected))
                            }
                            DynamicBarItem("Duplicate", Icons.Rounded.ContentCopy, false, isLocked, "bar_duplicate", barGuard(onDuplicateClip))
                            DynamicBarItem("Delete", Icons.Rounded.Delete, false, isLocked, "bar_delete", barGuard(onDeleteClip), isDestructive = true)
                        }

                        activeAudioClip != null -> {
                            // Mode 3: Audio clip selected (includes Split and Speed)
                            DynamicBarItem("Split", Icons.Rounded.ContentCut, false, isLocked, "bar_audio_split", barGuard(onSplit))
                            DynamicBarItem("Speed", Icons.Rounded.Speed, isToolSheetExpanded && activeSheet == EditorSheetType.SPEED, isLocked, "bar_audio_speed", barGuard { onOpenSheet(EditorSheetType.SPEED) }, hasDot = activeAudioClip.isSpeedModified)
                            DynamicBarItem("Volume", Icons.AutoMirrored.Rounded.VolumeUp, isToolSheetExpanded && activeSheet == EditorSheetType.AUDIO, isLocked, "bar_audio_volume", barGuard { onOpenSheet(EditorSheetType.AUDIO) }, hasDot = activeAudioClip.isVolumeModified)
                            DynamicBarItem("Fades", Icons.Rounded.Gradient, isToolSheetExpanded && activeSheet == EditorSheetType.FADES, isLocked, "bar_audio_fades", barGuard { onOpenSheet(EditorSheetType.FADES) }, hasDot = activeAudioClip.isFadesModified)
                            DynamicBarItem("Trim", Icons.Rounded.Timer, isToolSheetExpanded && activeSheet == EditorSheetType.TRIM, isLocked, "bar_audio_trim", barGuard { onOpenSheet(EditorSheetType.TRIM) }, hasDot = activeAudioClip.isTrimModified)
                            if (activeAudioClip.linkGroupId != null) {
                                DynamicBarItem("Unlink", Icons.Rounded.LinkOff, false, isLocked, "bar_audio_unlink", barGuard { onUnlinkAudio(activeAudioClip.id) })
                            }
                            if (activeAudioClip.groupId != null) {
                                DynamicBarItem("Ungroup", Icons.Rounded.GroupWork, false, isLocked, "bar_ungroup", barGuard(onUngroupSelected))
                            }
                            DynamicBarItem(
                                label = if (activeAudioClip.muted) "Unmute" else "Mute",
                                icon = if (activeAudioClip.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                selected = activeAudioClip.muted,
                                dimmed = isLocked,
                                testTag = "bar_audio_mute",
                                onClick = barGuard { onToggleAudioMute(activeAudioClip.id) }
                            )
                            DynamicBarItem("Duplicate", Icons.Rounded.ContentCopy, false, isLocked, "bar_audio_duplicate", barGuard { onDuplicateAudio(activeAudioClip.id) })
                            DynamicBarItem("Delete", Icons.Rounded.Delete, false, isLocked, "bar_audio_delete", barGuard { onDeleteAudio(activeAudioClip.id) }, isDestructive = true)
                        }

                        activeText != null -> {
                            // Mode 4: Text or Subtitle (.srt) selected (Split supported; no Speed for static text)
                            DynamicBarItem("Split", Icons.Rounded.ContentCut, false, isLocked, "bar_text_split", barGuard(onSplit))
                            DynamicBarItem("Edit", Icons.Rounded.Edit, false, isLocked, "bar_text_edit", barGuard { onEditText(activeText) })
                            DynamicBarItem("Style", Icons.Rounded.Palette, isToolSheetExpanded && activeSheet == EditorSheetType.TEXT_STYLE, isLocked, "bar_text_style", barGuard { onOpenSheet(EditorSheetType.TEXT_STYLE) }, hasDot = activeText.isStyleModified)
                            DynamicBarItem("Transform", Icons.Rounded.OpenWith, isToolSheetExpanded && activeSheet == EditorSheetType.TEXT_TRANSFORM, isLocked, "bar_text_transform", barGuard { onOpenSheet(EditorSheetType.TEXT_TRANSFORM) }, hasDot = !activeText.isTransformDefault)
                            DynamicBarItem("Timing", Icons.Rounded.Schedule, isToolSheetExpanded && activeSheet == EditorSheetType.TEXT_TIMING, isLocked, "bar_text_timing", barGuard { onOpenSheet(EditorSheetType.TEXT_TIMING) })
                            if (activeText.groupId != null) {
                                DynamicBarItem("Ungroup", Icons.Rounded.GroupWork, false, isLocked, "bar_ungroup", barGuard(onUngroupSelected))
                            }
                            DynamicBarItem("Duplicate", Icons.Rounded.ContentCopy, false, isLocked, "bar_text_duplicate", barGuard { onDuplicateText(activeText.id) })
                            DynamicBarItem("Delete", Icons.Rounded.Delete, false, isLocked, "bar_text_delete", barGuard { onDeleteText(activeText.id) }, isDestructive = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicBarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    dimmed: Boolean,
    testTag: String,
    onClick: () -> Unit,
    hasDot: Boolean = false,
    isBusy: Boolean = false,
    isDestructive: Boolean = false
) {
    val contentAlpha = if (dimmed) 0.38f else 1f
    val baseTint = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = contentAlpha)
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
    }
    val labelColor = when {
        selected -> MaterialTheme.colorScheme.primary
        isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = contentAlpha)
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
    }

    Column(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 1.8.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = baseTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (hasDot && !selected && !isBusy) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 1.dp, end = 4.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = labelColor,
            maxLines = 1
        )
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


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KrypticEditorExportBottomSheet(
    project: EditorProject,
    settings: EditorExportSettings,
    exportState: EditorExportState,
    onUpdateSettings: ((EditorExportSettings) -> EditorExportSettings) -> Unit,
    onChooseExportFolder: () -> Unit,
    onStartExport: () -> Unit,
    onCancelExport: () -> Unit,
    onDismiss: () -> Unit,
    onOpenUri: (Uri) -> Unit,
    onShareUri: (Uri) -> Unit,
    onSendToDismantle: (Uri) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                        IconButton(onClick = onChooseExportFolder, modifier = Modifier.testTag("export_choose_folder_button")) {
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
}

@Composable
private fun selectedPrimaryChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.primary,
    selectedLeadingIconColor = MaterialTheme.colorScheme.primary
)

@Composable
private fun CompactLabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = KrypticMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
    }
}

