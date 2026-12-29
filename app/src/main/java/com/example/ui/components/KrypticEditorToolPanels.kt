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
import androidx.compose.material.icons.rounded.FormatSize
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.model.AspectRatioPreset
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
import kotlin.math.roundToLong

private enum class EditSubControl { NONE, TRIM_IN, TRIM_OUT, IMAGE_DURATION, FADES, SPEED }
private enum class TransformSubControl { NONE, POSITION, SCALE, ANGLE, OPACITY, RATIO }
private enum class TextSubControl { NONE, TIMING, SIZE, COLOR, PILL }
private enum class AudioSubControl { LEVEL, TRIM_IN, TRIM_OUT, OFFSET, FADES }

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
    onClearSubSelection: () -> Unit,
    onSetActiveTool: (EditorToolTab) -> Unit,
    onCommitContinuousEdit: () -> Unit,
    onPickClips: () -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteClip: () -> Unit,
    onNudgeTimelineItem: (Long) -> Unit,
    onTrimActive: (Long, Long) -> Unit,
    onSetImageDuration: (Long, Boolean) -> Unit,
    onSetSpeed: (Float, Boolean) -> Unit,
    onToggleReverse: () -> Unit,
    onSetFades: (Long, Long) -> Unit,
    onUnlinkClip: (String) -> Unit,
    onUnlinkAudio: (String) -> Unit,
    onApplyPreset: (EditorColorGrade) -> Unit,
    onUpdateGrade: ((EditorColorGrade) -> EditorColorGrade) -> Unit,
    onSetAspectRatio: (AspectRatioPreset) -> Unit,
    onUpdateActiveClipTransform: (Boolean, (EditorClip) -> EditorClip) -> Unit,
    onResetActiveClipTransform: () -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onSetOpacity: (Float) -> Unit,
    onSelectText: (String?) -> Unit,
    onAddText: (String) -> Unit,
    onPickSrt: () -> Unit,
    onApplyStyleToAllSubtitles: (String) -> Unit,
    onDuplicateText: (String) -> Unit,
    onUpdateText: (String, Boolean, (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onDeleteText: (String) -> Unit,
    onSetClipVolume: (Float) -> Unit,
    onToggleClipMute: () -> Unit,
    onPickAudioTrack: () -> Unit,
    onSelectAudioClip: (String?) -> Unit,
    onTrimAudioClip: (String, Long, Long) -> Unit,
    onDuplicateAudioClip: (String) -> Unit,
    onUpdateAudioTrack: (String, Boolean, (EditorAudioTrack) -> EditorAudioTrack) -> Unit,
    onToggleAudioTrackMute: (String) -> Unit,
    onDeleteAudioTrack: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddTextDialog by remember { mutableStateOf(false) }
    var editingTextTarget by remember { mutableStateOf<EditorTextOverlay?>(null) }

    val selectionKey = Triple(activeClip?.id, activeAudioClip?.id, activeText?.id)
    var editSubControl by remember(selectionKey) { mutableStateOf(EditSubControl.NONE) }
    var transformSubControl by remember(selectionKey) { mutableStateOf(TransformSubControl.NONE) }
    var styleSubTab by remember(selectionKey) { mutableIntStateOf(0) } // 0 = Presets, 1 = Adjust
    var adjustParamIndex by remember(selectionKey) { mutableIntStateOf(-1) }
    var textSubControl by remember(selectionKey) { mutableStateOf(TextSubControl.NONE) }
    var audioSubControl by remember(selectionKey) { mutableStateOf(AudioSubControl.LEVEL) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .animateContentSize()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        when (tool) {
            EditorToolTab.EDIT -> {
                when {
                    activeAudioClip != null -> {
                        AudioEditControls(
                            project = project,
                            audio = activeAudioClip,
                            subControl = audioSubControl,
                            onSubControlChange = { audioSubControl = it },
                            onDone = onClearSubSelection,
                            onToggleMute = { onToggleAudioTrackMute(activeAudioClip.id) },
                            onUnlink = { onUnlinkAudio(activeAudioClip.id) },
                            onDuplicate = { onDuplicateAudioClip(activeAudioClip.id) },
                            onNudge = onNudgeTimelineItem,
                            onDelete = { onDeleteAudioTrack(activeAudioClip.id) },
                            onTrimAudioClip = onTrimAudioClip,
                            onUpdateAudioTrack = onUpdateAudioTrack,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                    }

                    activeText != null -> {
                        TextControlsSection(
                            project = project,
                            activeText = activeText,
                            subControl = textSubControl,
                            onSubControlChange = { textSubControl = it },
                            onDone = onClearSubSelection,
                            onEditText = { editingTextTarget = activeText },
                            onPickSrt = onPickSrt,
                            onAddNew = { showAddTextDialog = true },
                            onDuplicate = { onDuplicateText(activeText.id) },
                            onNudge = onNudgeTimelineItem,
                            onDelete = { onDeleteText(activeText.id) },
                            onUpdateText = onUpdateText,
                            onApplyStyleToAllSubtitles = onApplyStyleToAllSubtitles,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                    }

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
                                    selected = editSubControl == EditSubControl.IMAGE_DURATION,
                                    onClick = {
                                        editSubControl = if (editSubControl == EditSubControl.IMAGE_DURATION) EditSubControl.NONE else EditSubControl.IMAGE_DURATION
                                    }
                                )
                            } else {
                                CompactToolTogglePill(
                                    label = "In ${formatShortTime(activeClip.trimStartMs)}",
                                    selected = editSubControl == EditSubControl.TRIM_IN,
                                    onClick = {
                                        editSubControl = if (editSubControl == EditSubControl.TRIM_IN) EditSubControl.NONE else EditSubControl.TRIM_IN
                                    }
                                )
                                CompactToolTogglePill(
                                    label = "Out ${formatShortTime(activeClip.trimEndMs)}",
                                    selected = editSubControl == EditSubControl.TRIM_OUT,
                                    onClick = {
                                        editSubControl = if (editSubControl == EditSubControl.TRIM_OUT) EditSubControl.NONE else EditSubControl.TRIM_OUT
                                    }
                                )
                                CompactToolTogglePill(
                                    label = String.format(Locale.US, "%.2gx", activeClip.speed),
                                    icon = Icons.Rounded.Speed,
                                    selected = editSubControl == EditSubControl.SPEED,
                                    onClick = {
                                        editSubControl = if (editSubControl == EditSubControl.SPEED) EditSubControl.NONE else EditSubControl.SPEED
                                    }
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
                            }
                            CompactToolTogglePill(
                                label = "Fades",
                                selected = editSubControl == EditSubControl.FADES,
                                onClick = {
                                    editSubControl = if (editSubControl == EditSubControl.FADES) EditSubControl.NONE else EditSubControl.FADES
                                }
                            )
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

                        when (editSubControl) {
                            EditSubControl.TRIM_IN -> {
                                val maxTrimIn = (activeClip.trimEndMs - 250L).coerceAtLeast(1L).toFloat()
                                CompactLabeledSlider(
                                    label = "Trim In",
                                    valueText = formatTimecode(activeClip.trimStartMs),
                                    value = activeClip.trimStartMs.toFloat(),
                                    range = 0f..maxTrimIn,
                                    onValueChange = { onTrimActive(it.roundToLong(), activeClip.trimEndMs) },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (activeClip.trimStartMs > 0L) {
                                        {
                                            onTrimActive(0L, activeClip.trimEndMs)
                                            onCommitContinuousEdit()
                                        }
                                    } else null
                                )
                            }

                            EditSubControl.TRIM_OUT -> {
                                val minTrimOut = (activeClip.trimStartMs + 250L).toFloat()
                                val maxTrimOut = activeClip.sourceDurationMs.coerceAtLeast(activeClip.trimStartMs + 300L).toFloat()
                                CompactLabeledSlider(
                                    label = "Trim Out",
                                    valueText = formatTimecode(activeClip.trimEndMs),
                                    value = activeClip.trimEndMs.toFloat(),
                                    range = minTrimOut..maxTrimOut,
                                    onValueChange = { onTrimActive(activeClip.trimStartMs, it.roundToLong()) },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (activeClip.trimEndMs < activeClip.sourceDurationMs) {
                                        {
                                            onTrimActive(activeClip.trimStartMs, activeClip.sourceDurationMs)
                                            onCommitContinuousEdit()
                                        }
                                    } else null
                                )
                            }

                            EditSubControl.IMAGE_DURATION -> CompactLabeledSlider(
                                label = "Photo Duration",
                                valueText = String.format(Locale.US, "%.1fs", activeClip.effectiveDurationMs / 1000f),
                                value = activeClip.effectiveDurationMs.toFloat(),
                                range = 500f..EditorClip.MAX_IMAGE_DURATION_MS.toFloat(),
                                onValueChange = { onSetImageDuration(it.roundToLong(), false) },
                                onValueChangeFinished = onCommitContinuousEdit,
                                onReset = if (activeClip.effectiveDurationMs != 4_000L) {
                                    { onSetImageDuration(4_000L, true) }
                                } else null
                            )

                            EditSubControl.SPEED -> {
                                val speeds = listOf(0.5f, 0.75f, 1f, 1.5f, 2f, 3f)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    speeds.forEach { spd ->
                                        CompactToolTogglePill(
                                            label = String.format(Locale.US, "%.2gx", spd),
                                            selected = abs(activeClip.speed - spd) < 0.02f,
                                            onClick = { onSetSpeed(spd, true) }
                                        )
                                    }
                                }
                                CompactLabeledSlider(
                                    label = "Speed",
                                    valueText = String.format(Locale.US, "%.2fx", activeClip.speed),
                                    value = activeClip.speed,
                                    range = 0.25f..4f,
                                    onValueChange = { onSetSpeed(it, false) },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (abs(activeClip.speed - 1f) > 0.02f) {
                                        { onSetSpeed(1f, true) }
                                    } else null
                                )
                            }

                            EditSubControl.FADES -> {
                                val maxFadeSec = (activeClip.effectiveDurationMs / 2000f).coerceAtLeast(0.5f)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CompactLabeledSlider(
                                        label = "Fade In",
                                        valueText = String.format(Locale.US, "%.1fs", activeClip.fadeInMs / 1000f),
                                        value = (activeClip.fadeInMs / 1000f).coerceIn(0f, maxFadeSec),
                                        range = 0f..maxFadeSec,
                                        onValueChange = { onSetFades((it * 1000f).roundToLong(), activeClip.fadeOutMs) },
                                        onValueChangeFinished = onCommitContinuousEdit,
                                        modifier = Modifier.weight(1f)
                                    )
                                    CompactLabeledSlider(
                                        label = "Fade Out",
                                        valueText = String.format(Locale.US, "%.1fs", activeClip.fadeOutMs / 1000f),
                                        value = (activeClip.fadeOutMs / 1000f).coerceIn(0f, maxFadeSec),
                                        range = 0f..maxFadeSec,
                                        onValueChange = { onSetFades(activeClip.fadeInMs, (it * 1000f).roundToLong()) },
                                        onValueChangeFinished = onCommitContinuousEdit,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            EditSubControl.NONE -> Unit
                        }
                    }

                    else -> NeutralQuickActionBar(
                        onPickClips = onPickClips,
                        onPickAudioTrack = onPickAudioTrack,
                        onAddText = { showAddTextDialog = true },
                        onPickSrt = onPickSrt
                    )
                }
            }

            EditorToolTab.TRANSFORM -> {
                when {
                    activeText != null -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactToolTogglePill(
                                label = "Y ${(activeText.normalizedY * 100).roundToInt()}%",
                                icon = Icons.Rounded.OpenWith,
                                selected = transformSubControl == TransformSubControl.POSITION,
                                onClick = {
                                    transformSubControl = if (transformSubControl == TransformSubControl.POSITION) TransformSubControl.NONE else TransformSubControl.POSITION
                                }
                            )
                            CompactToolTogglePill(
                                label = "${activeText.fontSizeSp.roundToInt()}sp",
                                icon = Icons.Rounded.FormatSize,
                                selected = transformSubControl == TransformSubControl.SCALE,
                                onClick = {
                                    transformSubControl = if (transformSubControl == TransformSubControl.SCALE) TransformSubControl.NONE else TransformSubControl.SCALE
                                }
                            )
                            CompactToolAction(Icons.AutoMirrored.Rounded.ArrowBack, "-0.1s", { onNudgeTimelineItem(-100L) }, "editor_text_nudge_left")
                            CompactToolAction(Icons.AutoMirrored.Rounded.ArrowForward, "+0.1s", { onNudgeTimelineItem(100L) }, "editor_text_nudge_right")
                        }
                        when (transformSubControl) {
                            TransformSubControl.POSITION -> CompactLabeledSlider(
                                label = "Vertical Position",
                                valueText = "${(activeText.normalizedY * 100).roundToInt()}%",
                                value = activeText.normalizedY,
                                range = 0.10f..0.90f,
                                onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(normalizedY = v) } },
                                onValueChangeFinished = onCommitContinuousEdit,
                                onReset = if (abs(activeText.normalizedY - 0.78f) > 0.01f) {
                                    { onUpdateText(activeText.id, true) { it.copy(normalizedY = 0.78f) } }
                                } else null
                            )

                            TransformSubControl.SCALE -> CompactLabeledSlider(
                                label = "Text Size",
                                valueText = "${activeText.fontSizeSp.roundToInt()}sp",
                                value = activeText.fontSizeSp,
                                range = 14f..42f,
                                onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(fontSizeSp = v) } },
                                onValueChangeFinished = onCommitContinuousEdit,
                                onReset = if (abs(activeText.fontSizeSp - 22f) > 0.2f) {
                                    { onUpdateText(activeText.id, true) { it.copy(fontSizeSp = 22f) } }
                                } else null
                            )

                            else -> Unit
                        }
                    }

                    activeAudioClip != null -> {
                        val totalDur = maxOf(project.totalDurationMs, activeAudioClip.timelineEndMs, 4000L)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactToolAction(Icons.AutoMirrored.Rounded.ArrowBack, "-0.1s", { onNudgeTimelineItem(-100L) }, "editor_aud_nudge_left")
                            CompactToolAction(Icons.AutoMirrored.Rounded.ArrowForward, "+0.1s", { onNudgeTimelineItem(100L) }, "editor_aud_nudge_right")
                            CompactToolTogglePill(
                                label = "Start ${formatShortTime(activeAudioClip.startOffsetMs)}",
                                selected = true,
                                onClick = {}
                            )
                        }
                        CompactLabeledSlider(
                            label = "Timeline Start",
                            valueText = formatTimecode(activeAudioClip.startOffsetMs),
                            value = activeAudioClip.startOffsetMs.toFloat(),
                            range = 0f..totalDur.toFloat(),
                            onValueChange = { v ->
                                onUpdateAudioTrack(activeAudioClip.id, false) { it.copy(startOffsetMs = v.roundToLong()) }
                            },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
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
                                selected = transformSubControl == TransformSubControl.POSITION,
                                onClick = {
                                    transformSubControl = if (transformSubControl == TransformSubControl.POSITION) TransformSubControl.NONE else TransformSubControl.POSITION
                                }
                            )
                            CompactToolTogglePill(
                                label = String.format(Locale.US, "%.2fx", activeClip.scale),
                                selected = transformSubControl == TransformSubControl.SCALE,
                                onClick = {
                                    transformSubControl = if (transformSubControl == TransformSubControl.SCALE) TransformSubControl.NONE else TransformSubControl.SCALE
                                }
                            )
                            CompactToolTogglePill(
                                label = String.format(Locale.US, "%+.0f°", activeClip.freeRotationDeg),
                                selected = transformSubControl == TransformSubControl.ANGLE,
                                onClick = {
                                    transformSubControl = if (transformSubControl == TransformSubControl.ANGLE) TransformSubControl.NONE else TransformSubControl.ANGLE
                                }
                            )
                            CompactToolAction(Icons.Rounded.Rotate90DegreesCw, "${activeClip.rotationDeg}°", onRotate90, "editor_rotate")
                            CompactToolAction(Icons.Rounded.Flip, if (activeClip.flipH) "Flip H ✓" else "Flip H", onFlipH, "editor_flip_h")
                            CompactToolAction(Icons.Rounded.Flip, if (activeClip.flipV) "Flip V ✓" else "Flip V", onFlipV, "editor_flip_v")
                            CompactToolTogglePill(
                                label = "${(activeClip.opacity * 100).roundToInt()}%",
                                icon = Icons.Rounded.Opacity,
                                selected = transformSubControl == TransformSubControl.OPACITY,
                                onClick = {
                                    transformSubControl = if (transformSubControl == TransformSubControl.OPACITY) TransformSubControl.NONE else TransformSubControl.OPACITY
                                }
                            )
                            CompactToolTogglePill(
                                label = "Ratio ${project.aspectRatio.label}",
                                selected = transformSubControl == TransformSubControl.RATIO,
                                onClick = {
                                    transformSubControl = if (transformSubControl == TransformSubControl.RATIO) TransformSubControl.NONE else TransformSubControl.RATIO
                                }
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

                        when (transformSubControl) {
                            TransformSubControl.POSITION -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CompactLabeledSlider(
                                    label = "Pos X",
                                    valueText = "${(activeClip.offsetXFraction * 100f).roundToInt()}%",
                                    value = activeClip.offsetXFraction,
                                    range = -1f..1f,
                                    onValueChange = { v ->
                                        onUpdateActiveClipTransform(false) { it.copy(offsetXFraction = v) }
                                    },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (abs(activeClip.offsetXFraction) > 0.005f) {
                                        { onUpdateActiveClipTransform(true) { it.copy(offsetXFraction = 0f) } }
                                    } else null,
                                    modifier = Modifier.weight(1f)
                                )
                                CompactLabeledSlider(
                                    label = "Pos Y",
                                    valueText = "${(activeClip.offsetYFraction * 100f).roundToInt()}%",
                                    value = activeClip.offsetYFraction,
                                    range = -1f..1f,
                                    onValueChange = { v ->
                                        onUpdateActiveClipTransform(false) { it.copy(offsetYFraction = v) }
                                    },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (abs(activeClip.offsetYFraction) > 0.005f) {
                                        { onUpdateActiveClipTransform(true) { it.copy(offsetYFraction = 0f) } }
                                    } else null,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            TransformSubControl.SCALE -> CompactLabeledSlider(
                                label = "Scale",
                                valueText = String.format(Locale.US, "%.2fx", activeClip.scale),
                                value = activeClip.scale,
                                range = 0.20f..4.0f,
                                onValueChange = { v ->
                                    onUpdateActiveClipTransform(false) { it.copy(scale = v) }
                                },
                                onValueChangeFinished = onCommitContinuousEdit,
                                onReset = if (abs(activeClip.scale - 1f) > 0.01f) {
                                    { onUpdateActiveClipTransform(true) { it.copy(scale = 1f) } }
                                } else null
                            )

                            TransformSubControl.ANGLE -> CompactLabeledSlider(
                                label = "Rotation Angle",
                                valueText = String.format(Locale.US, "%+.1f°", activeClip.freeRotationDeg),
                                value = activeClip.freeRotationDeg,
                                range = -180f..180f,
                                onValueChange = { v ->
                                    onUpdateActiveClipTransform(false) { it.copy(freeRotationDeg = v) }
                                },
                                onValueChangeFinished = onCommitContinuousEdit,
                                onReset = if (abs(activeClip.freeRotationDeg) > 0.2f) {
                                    { onUpdateActiveClipTransform(true) { it.copy(freeRotationDeg = 0f) } }
                                } else null
                            )

                            TransformSubControl.OPACITY -> CompactLabeledSlider(
                                label = "Opacity",
                                valueText = "${(activeClip.opacity * 100).roundToInt()}%",
                                value = activeClip.opacity,
                                range = 0.15f..1f,
                                onValueChange = onSetOpacity,
                                onValueChangeFinished = onCommitContinuousEdit,
                                onReset = if (activeClip.opacity < 0.99f) {
                                    {
                                        onSetOpacity(1f)
                                        onCommitContinuousEdit()
                                    }
                                } else null
                            )

                            TransformSubControl.RATIO -> Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AspectRatioPreset.entries.forEach { preset ->
                                    CompactToolTogglePill(
                                        label = preset.label,
                                        selected = project.aspectRatio == preset,
                                        onClick = { onSetAspectRatio(preset) }
                                    )
                                }
                            }

                            TransformSubControl.NONE -> Unit
                        }
                    }

                    else -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AspectRatioPreset.entries.forEach { preset ->
                            CompactToolTogglePill(
                                label = preset.label,
                                selected = project.aspectRatio == preset,
                                onClick = { onSetAspectRatio(preset) }
                            )
                        }
                    }
                }
            }

            EditorToolTab.STYLE -> {
                when {
                    activeText != null -> {
                        val effectiveSub = if (textSubControl == TextSubControl.COLOR || textSubControl == TextSubControl.PILL) {
                            textSubControl
                        } else TextSubControl.COLOR
                        TextControlsSection(
                            project = project,
                            activeText = activeText,
                            subControl = effectiveSub,
                            onSubControlChange = { textSubControl = it },
                            onDone = onClearSubSelection,
                            onEditText = { editingTextTarget = activeText },
                            onPickSrt = onPickSrt,
                            onAddNew = { showAddTextDialog = true },
                            onDuplicate = { onDuplicateText(activeText.id) },
                            onNudge = onNudgeTimelineItem,
                            onDelete = { onDeleteText(activeText.id) },
                            onUpdateText = onUpdateText,
                            onApplyStyleToAllSubtitles = onApplyStyleToAllSubtitles,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                    }

                    activeAudioClip != null -> {
                        AudioEditControls(
                            project = project,
                            audio = activeAudioClip,
                            subControl = if (audioSubControl == AudioSubControl.FADES) AudioSubControl.FADES else AudioSubControl.LEVEL,
                            onSubControlChange = { audioSubControl = it },
                            onDone = onClearSubSelection,
                            onToggleMute = { onToggleAudioTrackMute(activeAudioClip.id) },
                            onUnlink = { onUnlinkAudio(activeAudioClip.id) },
                            onDuplicate = { onDuplicateAudioClip(activeAudioClip.id) },
                            onNudge = onNudgeTimelineItem,
                            onDelete = { onDeleteAudioTrack(activeAudioClip.id) },
                            onTrimAudioClip = onTrimAudioClip,
                            onUpdateAudioTrack = onUpdateAudioTrack,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                    }

                    activeClip != null -> {
                        val grade = activeClip.colorGrade
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompactToolTogglePill(
                                label = "Presets",
                                selected = styleSubTab == 0,
                                onClick = { styleSubTab = 0 }
                            )
                            CompactToolTogglePill(
                                label = "Adjust",
                                selected = styleSubTab == 1,
                                onClick = {
                                    styleSubTab = 1
                                    if (adjustParamIndex < 0) adjustParamIndex = 0
                                }
                            )
                            if (styleSubTab == 0) {
                                EditorColorPresets.all.forEach { preset ->
                                    CompactToolTogglePill(
                                        label = preset.presetName,
                                        selected = grade.presetName == preset.presetName,
                                        onClick = { onApplyPreset(preset) }
                                    )
                                }
                            } else {
                                val params = listOf("Bright", "Contrast", "Saturation", "Warmth", "Sharpen", "Vignette")
                                params.forEachIndexed { idx, label ->
                                    CompactToolTogglePill(
                                        label = label,
                                        selected = adjustParamIndex == idx,
                                        onClick = {
                                            adjustParamIndex = if (adjustParamIndex == idx) -1 else idx
                                        }
                                    )
                                }
                            }
                            IconButton(onClick = { onApplyPreset(EditorColorGrade()) }) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "Reset color",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (styleSubTab == 1 && adjustParamIndex >= 0) {
                            when (adjustParamIndex) {
                                0 -> CompactLabeledSlider(
                                    label = "Brightness",
                                    valueText = String.format(Locale.US, "%+.2f", grade.brightness),
                                    value = grade.brightness,
                                    range = -0.4f..0.4f,
                                    onValueChange = { v -> onUpdateGrade { it.copy(brightness = v, presetName = "Custom") } },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (abs(grade.brightness) > 0.005f) {
                                        {
                                            onUpdateGrade { it.copy(brightness = 0f, presetName = "Custom") }
                                            onCommitContinuousEdit()
                                        }
                                    } else null
                                )
                                1 -> CompactLabeledSlider(
                                    label = "Contrast",
                                    valueText = String.format(Locale.US, "%.2f", grade.contrast),
                                    value = grade.contrast,
                                    range = 0.6f..1.7f,
                                    onValueChange = { v -> onUpdateGrade { it.copy(contrast = v, presetName = "Custom") } },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (abs(grade.contrast - 1f) > 0.01f) {
                                        {
                                            onUpdateGrade { it.copy(contrast = 1f, presetName = "Custom") }
                                            onCommitContinuousEdit()
                                        }
                                    } else null
                                )
                                2 -> CompactLabeledSlider(
                                    label = "Saturation",
                                    valueText = String.format(Locale.US, "%.2f", grade.saturation),
                                    value = grade.saturation,
                                    range = 0f..2f,
                                    onValueChange = { v -> onUpdateGrade { it.copy(saturation = v, presetName = "Custom") } },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (abs(grade.saturation - 1f) > 0.01f) {
                                        {
                                            onUpdateGrade { it.copy(saturation = 1f, presetName = "Custom") }
                                            onCommitContinuousEdit()
                                        }
                                    } else null
                                )
                                3 -> CompactLabeledSlider(
                                    label = "Warmth",
                                    valueText = String.format(Locale.US, "%+.2f", grade.warmth),
                                    value = grade.warmth,
                                    range = -1f..1f,
                                    onValueChange = { v -> onUpdateGrade { it.copy(warmth = v, presetName = "Custom") } },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (abs(grade.warmth) > 0.01f) {
                                        {
                                            onUpdateGrade { it.copy(warmth = 0f, presetName = "Custom") }
                                            onCommitContinuousEdit()
                                        }
                                    } else null
                                )
                                4 -> CompactLabeledSlider(
                                    label = "Sharpen",
                                    valueText = "${(grade.sharpen * 100).roundToInt()}%",
                                    value = grade.sharpen,
                                    range = 0f..1f,
                                    onValueChange = { v -> onUpdateGrade { it.copy(sharpen = v, presetName = "Custom") } },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (grade.sharpen > 0.01f) {
                                        {
                                            onUpdateGrade { it.copy(sharpen = 0f, presetName = "Custom") }
                                            onCommitContinuousEdit()
                                        }
                                    } else null
                                )
                                else -> CompactLabeledSlider(
                                    label = "Vignette",
                                    valueText = "${(grade.vignette * 100).roundToInt()}%",
                                    value = grade.vignette,
                                    range = 0f..1f,
                                    onValueChange = { v -> onUpdateGrade { it.copy(vignette = v, presetName = "Custom") } },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (grade.vignette > 0.01f) {
                                        {
                                            onUpdateGrade { it.copy(vignette = 0f, presetName = "Custom") }
                                            onCommitContinuousEdit()
                                        }
                                    } else null
                                )
                            }
                        }
                    }

                    else -> NeutralQuickActionBar(
                        onPickClips = onPickClips,
                        onPickAudioTrack = onPickAudioTrack,
                        onAddText = { showAddTextDialog = true },
                        onPickSrt = onPickSrt
                    )
                }
            }

            EditorToolTab.TEXT -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactToolAction(Icons.Rounded.Add, "Add Text", { showAddTextDialog = true }, "editor_add_text_button", tint = MaterialTheme.colorScheme.primary)
                    CompactToolAction(Icons.Rounded.Subtitles, "Import SRT", onPickSrt, "editor_import_srt_button", tint = MaterialTheme.colorScheme.secondary)
                    project.textOverlays.forEach { ov ->
                        CompactToolTogglePill(
                            label = ov.text.take(14),
                            icon = Icons.Rounded.Title,
                            selected = activeText?.id == ov.id,
                            onClick = { onSelectText(ov.id) }
                        )
                    }
                }
                if (activeText != null) {
                    TextControlsSection(
                        project = project,
                        activeText = activeText,
                        subControl = textSubControl,
                        onSubControlChange = { textSubControl = it },
                        onDone = onClearSubSelection,
                        onEditText = { editingTextTarget = activeText },
                        onPickSrt = onPickSrt,
                        onAddNew = { showAddTextDialog = true },
                        onDuplicate = { onDuplicateText(activeText.id) },
                        onNudge = onNudgeTimelineItem,
                        onDelete = { onDeleteText(activeText.id) },
                        onUpdateText = onUpdateText,
                        onApplyStyleToAllSubtitles = onApplyStyleToAllSubtitles,
                        onCommitContinuousEdit = onCommitContinuousEdit
                    )
                }
            }

            EditorToolTab.AUDIO -> {
                val linkedAudio = remember(activeClip?.id, activeClip?.linkGroupId, project.audioTracks) {
                    activeClip?.linkGroupId?.let { gid ->
                        project.audioTracks.firstOrNull { it.linkGroupId == gid }
                    }
                }
                val resolvedAudio = activeAudioClip ?: linkedAudio

                Row(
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
                    if (activeClip != null && !activeClip.hasDetachedAudio) {
                        CompactToolTogglePill(
                            label = "Clip Audio",
                            selected = activeAudioClip == null,
                            onClick = { onSelectAudioClip(null) }
                        )
                    }
                    project.audioTracks.forEach { track ->
                        CompactToolTogglePill(
                            label = track.displayName.take(14),
                            icon = Icons.Rounded.GraphicEq,
                            selected = resolvedAudio?.id == track.id,
                            onClick = { onSelectAudioClip(track.id) }
                        )
                    }
                }

                when {
                    resolvedAudio != null -> {
                        AudioEditControls(
                            project = project,
                            audio = resolvedAudio,
                            subControl = audioSubControl,
                            onSubControlChange = { audioSubControl = it },
                            onDone = if (activeAudioClip != null) onClearSubSelection else null,
                            onToggleMute = { onToggleAudioTrackMute(resolvedAudio.id) },
                            onUnlink = { onUnlinkAudio(resolvedAudio.id) },
                            onDuplicate = { onDuplicateAudioClip(resolvedAudio.id) },
                            onNudge = onNudgeTimelineItem,
                            onDelete = { onDeleteAudioTrack(resolvedAudio.id) },
                            onTrimAudioClip = onTrimAudioClip,
                            onUpdateAudioTrack = onUpdateAudioTrack,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                    }

                    activeClip != null && !activeClip.hasDetachedAudio -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = onToggleClipMute,
                                enabled = activeClip.hasAudio && !activeClip.isImage,
                                modifier = Modifier.testTag("editor_clip_mute")
                            ) {
                                Icon(
                                    imageVector = if (activeClip.muted || !activeClip.hasAudio) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Toggle clip audio mute",
                                    tint = if (activeClip.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (activeClip.hasAudio && !activeClip.isImage) {
                                CompactLabeledSlider(
                                    label = "Clip Level",
                                    valueText = if (activeClip.muted) "Muted" else "${(activeClip.volume * 100).roundToInt()}%",
                                    value = if (activeClip.muted) 0f else activeClip.volume,
                                    range = 0f..1.5f,
                                    onValueChange = onSetClipVolume,
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    onReset = if (abs(activeClip.volume - 1f) > 0.02f || activeClip.muted) {
                                        {
                                            onSetClipVolume(1f)
                                            onCommitContinuousEdit()
                                        }
                                    } else null,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Text(
                                    text = if (activeClip.isImage) "Photo clip has no audio · Tap Import Audio above" else "Video clip has no audio stream",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = "Tap Import Audio or select an audio clip on the timeline",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp)
                        )
                    }
                }
            }
        }
    }

    if (showAddTextDialog) {
        var draft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTextDialog = false },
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
                        showAddTextDialog = false
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddTextDialog = false }) { Text("Cancel") }
            }
        )
    }

    val editTarget = editingTextTarget
    if (editTarget != null) {
        var editDraft by remember(editTarget.id) { mutableStateOf(editTarget.text) }
        AlertDialog(
            onDismissRequest = { editingTextTarget = null },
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
                            onUpdateText(editTarget.id, true) { it.copy(text = cleaned) }
                        }
                        editingTextTarget = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingTextTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AudioEditControls(
    project: EditorProject,
    audio: EditorAudioTrack,
    subControl: AudioSubControl,
    onSubControlChange: (AudioSubControl) -> Unit,
    onDone: (() -> Unit)?,
    onToggleMute: () -> Unit,
    onUnlink: () -> Unit,
    onDuplicate: () -> Unit,
    onNudge: (Long) -> Unit,
    onDelete: () -> Unit,
    onTrimAudioClip: (String, Long, Long) -> Unit,
    onUpdateAudioTrack: (String, Boolean, (EditorAudioTrack) -> EditorAudioTrack) -> Unit,
    onCommitContinuousEdit: () -> Unit
) {
    val isAudioTrackLocked = project.isTrackLocked(audio.trackId)
    val totalDur = maxOf(project.totalDurationMs, audio.timelineEndMs, 4000L)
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
            label = "Vol ${(audio.volume * 100).roundToInt()}%",
            selected = subControl == AudioSubControl.LEVEL,
            onClick = { onSubControlChange(AudioSubControl.LEVEL) }
        )
        CompactToolTogglePill(
            label = "In ${formatShortTime(audio.trimStartMs)}",
            selected = subControl == AudioSubControl.TRIM_IN,
            onClick = { onSubControlChange(AudioSubControl.TRIM_IN) }
        )
        CompactToolTogglePill(
            label = "Out ${formatShortTime(audio.trimEndMs)}",
            selected = subControl == AudioSubControl.TRIM_OUT,
            onClick = { onSubControlChange(AudioSubControl.TRIM_OUT) }
        )
        CompactToolTogglePill(
            label = "Pos ${formatShortTime(audio.startOffsetMs)}",
            selected = subControl == AudioSubControl.OFFSET,
            onClick = { onSubControlChange(AudioSubControl.OFFSET) }
        )
        CompactToolTogglePill(
            label = "Fades",
            selected = subControl == AudioSubControl.FADES,
            onClick = { onSubControlChange(AudioSubControl.FADES) }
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

    when (subControl) {
        AudioSubControl.LEVEL -> CompactLabeledSlider(
            label = "${audio.displayName.take(22)} · Volume",
            valueText = if (audio.muted) "Muted" else "${(audio.volume * 100).roundToInt()}%",
            value = if (audio.muted) 0f else audio.volume,
            range = 0f..1.5f,
            onValueChange = { v ->
                onUpdateAudioTrack(audio.id, false) { it.copy(volume = v, muted = v <= 0.001f) }
            },
            onValueChangeFinished = onCommitContinuousEdit,
            onReset = if (abs(audio.volume - 1f) > 0.02f || audio.muted) {
                { onUpdateAudioTrack(audio.id, true) { it.copy(volume = 1f, muted = false) } }
            } else null
        )

        AudioSubControl.TRIM_IN -> CompactLabeledSlider(
            label = "Audio Trim In",
            valueText = formatTimecode(audio.trimStartMs),
            value = audio.trimStartMs.toFloat(),
            range = 0f..(audio.trimEndMs - 250L).coerceAtLeast(1L).toFloat(),
            onValueChange = { v -> onTrimAudioClip(audio.id, v.roundToLong(), audio.trimEndMs) },
            onValueChangeFinished = onCommitContinuousEdit
        )

        AudioSubControl.TRIM_OUT -> CompactLabeledSlider(
            label = "Audio Trim Out",
            valueText = formatTimecode(audio.trimEndMs),
            value = audio.trimEndMs.toFloat(),
            range = (audio.trimStartMs + 250L).toFloat()..audio.durationMs.toFloat(),
            onValueChange = { v -> onTrimAudioClip(audio.id, audio.trimStartMs, v.roundToLong()) },
            onValueChangeFinished = onCommitContinuousEdit
        )

        AudioSubControl.OFFSET -> CompactLabeledSlider(
            label = "Timeline Start",
            valueText = formatTimecode(audio.startOffsetMs),
            value = audio.startOffsetMs.toFloat(),
            range = 0f..totalDur.toFloat(),
            onValueChange = { v -> onUpdateAudioTrack(audio.id, false) { it.copy(startOffsetMs = v.roundToLong()) } },
            onValueChangeFinished = onCommitContinuousEdit
        )

        AudioSubControl.FADES -> {
            val maxFade = (audio.trimmedDurationMs / 2000f).coerceAtLeast(0.5f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactLabeledSlider(
                    label = "Fade In",
                    valueText = String.format(Locale.US, "%.1fs", audio.fadeInMs / 1000f),
                    value = (audio.fadeInMs / 1000f).coerceIn(0f, maxFade),
                    range = 0f..maxFade,
                    onValueChange = { v ->
                        onUpdateAudioTrack(audio.id, false) { it.copy(fadeInMs = (v * 1000f).roundToLong()) }
                    },
                    onValueChangeFinished = onCommitContinuousEdit,
                    modifier = Modifier.weight(1f)
                )
                CompactLabeledSlider(
                    label = "Fade Out",
                    valueText = String.format(Locale.US, "%.1fs", audio.fadeOutMs / 1000f),
                    value = (audio.fadeOutMs / 1000f).coerceIn(0f, maxFade),
                    range = 0f..maxFade,
                    onValueChange = { v ->
                        onUpdateAudioTrack(audio.id, false) { it.copy(fadeOutMs = (v * 1000f).roundToLong()) }
                    },
                    onValueChangeFinished = onCommitContinuousEdit,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TextControlsSection(
    project: EditorProject,
    activeText: EditorTextOverlay,
    subControl: TextSubControl,
    onSubControlChange: (TextSubControl) -> Unit,
    onDone: () -> Unit,
    onEditText: () -> Unit,
    onPickSrt: () -> Unit,
    onAddNew: () -> Unit,
    onDuplicate: () -> Unit,
    onNudge: (Long) -> Unit,
    onDelete: () -> Unit,
    onUpdateText: (String, Boolean, (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onApplyStyleToAllSubtitles: (String) -> Unit,
    onCommitContinuousEdit: () -> Unit
) {
    val isTextTrackLocked = project.isTrackLocked(activeText.trackId)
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
            label = "Time",
            icon = Icons.Rounded.Schedule,
            selected = subControl == TextSubControl.TIMING,
            onClick = {
                onSubControlChange(if (subControl == TextSubControl.TIMING) TextSubControl.NONE else TextSubControl.TIMING)
            }
        )
        CompactToolTogglePill(
            label = "${activeText.fontSizeSp.roundToInt()}sp",
            icon = Icons.Rounded.FormatSize,
            selected = subControl == TextSubControl.SIZE,
            onClick = {
                onSubControlChange(if (subControl == TextSubControl.SIZE) TextSubControl.NONE else TextSubControl.SIZE)
            }
        )
        CompactToolTogglePill(
            label = "Color",
            icon = Icons.Rounded.Palette,
            swatchColor = Color(activeText.colorHex),
            selected = subControl == TextSubControl.COLOR,
            onClick = {
                onSubControlChange(if (subControl == TextSubControl.COLOR) TextSubControl.NONE else TextSubControl.COLOR)
            }
        )
        CompactToolTogglePill(
            label = if (activeText.hasBackgroundPill) "Pill" else "Pill Off",
            selected = subControl == TextSubControl.PILL,
            onClick = {
                onSubControlChange(if (subControl == TextSubControl.PILL) TextSubControl.NONE else TextSubControl.PILL)
            }
        )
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

    when (subControl) {
        TextSubControl.TIMING -> {
            val totalDur = maxOf(project.totalDurationMs, activeText.endMs, 4000L)
            val minSpan = 250L
            val safeEnd = activeText.endMs.coerceIn(minSpan, totalDur)
            val safeStart = activeText.startMs.coerceIn(0L, (safeEnd - minSpan).coerceAtLeast(0L))
            val startRangeEnd = (safeEnd - minSpan).coerceAtLeast(1L).toFloat()
            val endRangeStart = (safeStart + minSpan).coerceAtMost(totalDur).toFloat()
            val endRangeEnd = totalDur.toFloat().coerceAtLeast(endRangeStart + 1f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactLabeledSlider(
                    label = "Start",
                    valueText = formatShortTime(safeStart),
                    value = safeStart.toFloat(),
                    range = 0f..startRangeEnd,
                    onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(startMs = v.roundToLong()) } },
                    onValueChangeFinished = onCommitContinuousEdit,
                    modifier = Modifier.weight(1f)
                )
                CompactLabeledSlider(
                    label = "End",
                    valueText = formatShortTime(safeEnd),
                    value = safeEnd.toFloat(),
                    range = endRangeStart..endRangeEnd,
                    onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(endMs = v.roundToLong()) } },
                    onValueChangeFinished = onCommitContinuousEdit,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        TextSubControl.SIZE -> CompactLabeledSlider(
            label = "Text Size",
            valueText = "${activeText.fontSizeSp.roundToInt()}sp",
            value = activeText.fontSizeSp,
            range = 14f..42f,
            onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(fontSizeSp = v) } },
            onValueChangeFinished = onCommitContinuousEdit,
            onReset = if (abs(activeText.fontSizeSp - 22f) > 0.2f) {
                { onUpdateText(activeText.id, true) { it.copy(fontSizeSp = 22f) } }
            } else null
        )

        TextSubControl.COLOR -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(0xFFFFFFFFL, 0xFFFDA811L, 0xFF56D4C2L, 0xFFFF6B57L, 0xFF101012L).forEach { hex ->
                val selected = activeText.colorHex == hex
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                            shape = CircleShape
                        )
                        .clickable { onUpdateText(activeText.id, true) { it.copy(colorHex = hex) } }
                )
            }
        }

        TextSubControl.PILL -> {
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
                CompactToolTogglePill(
                    label = if (activeText.hasBackgroundPill) "Pill ON" else "Pill OFF",
                    selected = activeText.hasBackgroundPill,
                    onClick = {
                        onUpdateText(activeText.id, true) { it.copy(hasBackgroundPill = !it.hasBackgroundPill) }
                    }
                )
                if (activeText.hasBackgroundPill) {
                    listOf(
                        0xFF08080AL,
                        0xFF141820L,
                        0xFFFFFFFFL,
                        0xFFFDA811L,
                        0xFF0F3D37L,
                        0xFF4A1818L,
                        0xFF2B1B3DL
                    ).forEach { hex ->
                        val selected = activeText.pillColorHex == hex
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.28f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    onUpdateText(activeText.id, true) { it.copy(pillColorHex = hex) }
                                }
                        )
                    }
                }
                if (activeText.isSubtitle || subCount > 1) {
                    CompactToolAction(
                        icon = Icons.Rounded.Subtitles,
                        label = "Apply All Subs",
                        onClick = { onApplyStyleToAllSubtitles(activeText.id) },
                        testTag = "editor_apply_all_subs",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (activeText.hasBackgroundPill) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactLabeledSlider(
                        label = "Pill Opacity",
                        valueText = "${(activeText.pillOpacity * 100f).roundToInt()}%",
                        value = activeText.pillOpacity,
                        range = 0f..1f,
                        onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(pillOpacity = v) } },
                        onValueChangeFinished = onCommitContinuousEdit,
                        modifier = Modifier.weight(1f)
                    )
                    CompactLabeledSlider(
                        label = "Radius",
                        valueText = "${(activeText.pillCornerRadiusFactor * 100f).roundToInt()}%",
                        value = activeText.pillCornerRadiusFactor,
                        range = 0f..1f,
                        onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(pillCornerRadiusFactor = v) } },
                        onValueChangeFinished = onCommitContinuousEdit,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactLabeledSlider(
                        label = "H Pad",
                        valueText = String.format(Locale.US, "%.2fx", activeText.pillPaddingHFactor),
                        value = activeText.pillPaddingHFactor,
                        range = 0.1f..1.6f,
                        onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(pillPaddingHFactor = v) } },
                        onValueChangeFinished = onCommitContinuousEdit,
                        modifier = Modifier.weight(1f)
                    )
                    CompactLabeledSlider(
                        label = "V Pad",
                        valueText = String.format(Locale.US, "%.2fx", activeText.pillPaddingVFactor),
                        value = activeText.pillPaddingVFactor,
                        range = 0.05f..1.0f,
                        onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(pillPaddingVFactor = v) } },
                        onValueChangeFinished = onCommitContinuousEdit,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        TextSubControl.NONE -> Unit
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
    swatchColor: Color? = null
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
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
