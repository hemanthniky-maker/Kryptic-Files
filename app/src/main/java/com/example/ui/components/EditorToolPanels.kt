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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.style.TextOverflow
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

private enum class TrimSubControl { NONE, TRIM_IN, TRIM_OUT, IMAGE_DURATION, IMAGE_FADES }
private enum class SpeedSubControl { NONE, CUSTOM_SPEED, FADE_IN, FADE_OUT }
private enum class FrameSubControl { NONE, RATIO, OPACITY }
private enum class TextSubControl { NONE, TIMING, SIZE, COLOR }
private enum class AudioSubControl { LEVEL, TRIM_IN, TRIM_OUT, OFFSET, FADES }

@Composable
fun EditorToolPanelContent(
    tool: EditorToolTab,
    project: EditorProject,
    activeClip: EditorClip?,
    activeAudioClip: EditorAudioTrack?,
    activeText: EditorTextOverlay?,
    onClearSubSelection: () -> Unit,
    onCommitContinuousEdit: () -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteClip: () -> Unit,
    onMoveClip: (Int) -> Unit,
    onTrimActive: (Long, Long) -> Unit,
    onSetImageDuration: (Long, Boolean) -> Unit,
    onSetSpeed: (Float, Boolean) -> Unit,
    onSetFades: (Long, Long) -> Unit,
    onApplyPreset: (EditorColorGrade) -> Unit,
    onUpdateGrade: ((EditorColorGrade) -> EditorColorGrade) -> Unit,
    onSetAspectRatio: (AspectRatioPreset) -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onSetOpacity: (Float) -> Unit,
    onSelectText: (String?) -> Unit,
    onAddText: (String) -> Unit,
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

    // Single expandable sub-control per tool so vertical height stays minimal on phones
    var trimSubControl by remember { mutableStateOf(TrimSubControl.NONE) }
    var speedSubControl by remember { mutableStateOf(SpeedSubControl.NONE) }
    var colorSubTab by remember { mutableIntStateOf(0) } // 0 = Presets, 1 = Adjust
    var adjustParamIndex by remember { mutableIntStateOf(-1) }
    var frameSubControl by remember { mutableStateOf(FrameSubControl.NONE) }
    var textSubControl by remember { mutableStateOf(TextSubControl.NONE) }
    var audioSubControl by remember { mutableStateOf(AudioSubControl.LEVEL) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .animateContentSize()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        when {
            activeAudioClip != null -> {
                val isAudioTrackLocked = project.isTrackLocked(activeAudioClip.trackId)
                val totalDur = maxOf(project.totalDurationMs, activeAudioClip.timelineEndMs, 4000L)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactToolAction(
                        icon = Icons.Rounded.Check,
                        label = "Done",
                        onClick = onClearSubSelection,
                        testTag = "editor_audio_done",
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    if (isAudioTrackLocked) {
                        LockedTrackPill()
                    }
                    IconButton(onClick = { onToggleAudioTrackMute(activeAudioClip.id) }) {
                        Icon(
                            if (activeAudioClip.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Mute audio clip",
                            tint = if (activeAudioClip.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    CompactToolTogglePill(
                        label = "Vol ${(activeAudioClip.volume * 100).roundToInt()}%",
                        selected = audioSubControl == AudioSubControl.LEVEL,
                        onClick = { audioSubControl = AudioSubControl.LEVEL }
                    )
                    CompactToolTogglePill(
                        label = "In ${formatShortTime(activeAudioClip.trimStartMs)}",
                        selected = audioSubControl == AudioSubControl.TRIM_IN,
                        onClick = { audioSubControl = AudioSubControl.TRIM_IN }
                    )
                    CompactToolTogglePill(
                        label = "Out ${formatShortTime(activeAudioClip.trimEndMs)}",
                        selected = audioSubControl == AudioSubControl.TRIM_OUT,
                        onClick = { audioSubControl = AudioSubControl.TRIM_OUT }
                    )
                    CompactToolTogglePill(
                        label = "Pos ${formatShortTime(activeAudioClip.startOffsetMs)}",
                        selected = audioSubControl == AudioSubControl.OFFSET,
                        onClick = { audioSubControl = AudioSubControl.OFFSET }
                    )
                    CompactToolTogglePill(
                        label = "Fades",
                        selected = audioSubControl == AudioSubControl.FADES,
                        onClick = { audioSubControl = AudioSubControl.FADES }
                    )
                    CompactToolAction(
                        icon = Icons.Rounded.ContentCopy,
                        label = "Duplicate",
                        onClick = { onDuplicateAudioClip(activeAudioClip.id) },
                        testTag = "editor_duplicate_audio"
                    )
                    CompactToolAction(
                        icon = Icons.Rounded.Add,
                        label = "Import",
                        onClick = onPickAudioTrack,
                        testTag = "editor_add_audio_button",
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    IconButton(onClick = { onDeleteAudioTrack(activeAudioClip.id) }) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Delete audio clip",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                when (audioSubControl) {
                    AudioSubControl.LEVEL -> CompactLabeledSlider(
                        label = "${activeAudioClip.displayName.take(22)} · Volume",
                        valueText = if (activeAudioClip.muted) "Muted" else "${(activeAudioClip.volume * 100).roundToInt()}%",
                        value = if (activeAudioClip.muted) 0f else activeAudioClip.volume,
                        range = 0f..1.5f,
                        onValueChange = { v ->
                            onUpdateAudioTrack(activeAudioClip.id, false) {
                                it.copy(volume = v, muted = v <= 0.001f)
                            }
                        },
                        onValueChangeFinished = onCommitContinuousEdit
                    )

                    AudioSubControl.TRIM_IN -> CompactLabeledSlider(
                        label = "Audio Trim In",
                        valueText = formatTimecode(activeAudioClip.trimStartMs),
                        value = activeAudioClip.trimStartMs.toFloat(),
                        range = 0f..(activeAudioClip.trimEndMs - 250L).coerceAtLeast(1L).toFloat(),
                        onValueChange = { v ->
                            onTrimAudioClip(activeAudioClip.id, v.roundToLong(), activeAudioClip.trimEndMs)
                        },
                        onValueChangeFinished = onCommitContinuousEdit
                    )

                    AudioSubControl.TRIM_OUT -> CompactLabeledSlider(
                        label = "Audio Trim Out",
                        valueText = formatTimecode(activeAudioClip.trimEndMs),
                        value = activeAudioClip.trimEndMs.toFloat(),
                        range = (activeAudioClip.trimStartMs + 250L).toFloat()..activeAudioClip.durationMs.toFloat(),
                        onValueChange = { v ->
                            onTrimAudioClip(activeAudioClip.id, activeAudioClip.trimStartMs, v.roundToLong())
                        },
                        onValueChangeFinished = onCommitContinuousEdit
                    )

                    AudioSubControl.OFFSET -> CompactLabeledSlider(
                        label = "Timeline Start",
                        valueText = formatTimecode(activeAudioClip.startOffsetMs),
                        value = activeAudioClip.startOffsetMs.toFloat(),
                        range = 0f..totalDur.toFloat(),
                        onValueChange = { v ->
                            onUpdateAudioTrack(activeAudioClip.id, false) {
                                it.copy(startOffsetMs = v.roundToLong())
                            }
                        },
                        onValueChangeFinished = onCommitContinuousEdit
                    )

                    AudioSubControl.FADES -> {
                        val maxFade = (activeAudioClip.trimmedDurationMs / 2000f).coerceAtLeast(0.5f)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactLabeledSlider(
                                label = "Fade In",
                                valueText = String.format(Locale.US, "%.1fs", activeAudioClip.fadeInMs / 1000f),
                                value = (activeAudioClip.fadeInMs / 1000f).coerceIn(0f, maxFade),
                                range = 0f..maxFade,
                                onValueChange = { v ->
                                    onUpdateAudioTrack(activeAudioClip.id, false) {
                                        it.copy(fadeInMs = (v * 1000f).roundToLong())
                                    }
                                },
                                onValueChangeFinished = onCommitContinuousEdit,
                                modifier = Modifier.weight(1f)
                            )
                            CompactLabeledSlider(
                                label = "Fade Out",
                                valueText = String.format(Locale.US, "%.1fs", activeAudioClip.fadeOutMs / 1000f),
                                value = (activeAudioClip.fadeOutMs / 1000f).coerceIn(0f, maxFade),
                                range = 0f..maxFade,
                                onValueChange = { v ->
                                    onUpdateAudioTrack(activeAudioClip.id, false) {
                                        it.copy(fadeOutMs = (v * 1000f).roundToLong())
                                    }
                                },
                                onValueChangeFinished = onCommitContinuousEdit,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            activeText != null -> {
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
                        onClick = onClearSubSelection,
                        testTag = "editor_text_done",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    if (isTextTrackLocked) {
                        LockedTrackPill()
                    }
                    CompactToolAction(
                        icon = Icons.Rounded.Edit,
                        label = "Edit",
                        onClick = { editingTextTarget = activeText },
                        testTag = "editor_edit_text_button",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    CompactToolTogglePill(
                        label = "Time",
                        icon = Icons.Rounded.Schedule,
                        selected = textSubControl == TextSubControl.TIMING,
                        onClick = {
                            textSubControl = if (textSubControl == TextSubControl.TIMING) TextSubControl.NONE else TextSubControl.TIMING
                        }
                    )
                    CompactToolTogglePill(
                        label = "${activeText.fontSizeSp.roundToInt()}sp",
                        icon = Icons.Rounded.FormatSize,
                        selected = textSubControl == TextSubControl.SIZE,
                        onClick = {
                            textSubControl = if (textSubControl == TextSubControl.SIZE) TextSubControl.NONE else TextSubControl.SIZE
                        }
                    )
                    CompactToolTogglePill(
                        label = "Color",
                        icon = Icons.Rounded.Palette,
                        swatchColor = Color(activeText.colorHex),
                        selected = textSubControl == TextSubControl.COLOR,
                        onClick = {
                            textSubControl = if (textSubControl == TextSubControl.COLOR) TextSubControl.NONE else TextSubControl.COLOR
                        }
                    )
                    CompactToolTogglePill(
                        label = if (activeText.hasBackgroundPill) "Pill" else "No Pill",
                        selected = activeText.hasBackgroundPill,
                        onClick = {
                            onUpdateText(activeText.id, true) { it.copy(hasBackgroundPill = !it.hasBackgroundPill) }
                        }
                    )
                    CompactToolAction(Icons.Rounded.ContentCopy, "Copy", { onDuplicateText(activeText.id) }, "editor_duplicate_text")
                    CompactToolAction(Icons.Rounded.Add, "New", { showAddTextDialog = true }, "editor_add_text_button")
                    IconButton(onClick = { onDeleteText(activeText.id) }) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Delete text",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                when (textSubControl) {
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
                                onValueChange = { v ->
                                    onUpdateText(activeText.id, false) { it.copy(startMs = v.roundToLong()) }
                                },
                                onValueChangeFinished = onCommitContinuousEdit,
                                modifier = Modifier.weight(1f)
                            )
                            CompactLabeledSlider(
                                label = "End",
                                valueText = formatShortTime(safeEnd),
                                value = safeEnd.toFloat(),
                                range = endRangeStart..endRangeEnd,
                                onValueChange = { v ->
                                    onUpdateText(activeText.id, false) { it.copy(endMs = v.roundToLong()) }
                                },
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
                        onValueChange = { v ->
                            onUpdateText(activeText.id, false) { it.copy(fontSizeSp = v) }
                        },
                        onValueChangeFinished = onCommitContinuousEdit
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
                                    .clickable {
                                        onUpdateText(activeText.id, true) { it.copy(colorHex = hex) }
                                    }
                            )
                        }
                    }

                    TextSubControl.NONE -> Unit
                }
            }

            else -> when (tool) {
            EditorToolTab.TRIM -> {
                if (activeClip == null) return@Column
                val isLocked = project.isTrackLocked(activeClip.trackId)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isLocked) {
                        LockedTrackPill()
                    }
                    CompactToolAction(Icons.Rounded.ContentCut, "Split", onSplit, "editor_split_button")
                    CompactToolAction(Icons.Rounded.ContentCopy, "Duplicate", onDuplicate, "editor_duplicate_button")
                    if (activeClip.isImage) {
                        CompactToolTogglePill(
                            label = String.format(Locale.US, "Dur %.1fs", activeClip.effectiveDurationMs / 1000f),
                            icon = Icons.Rounded.Timer,
                            selected = trimSubControl == TrimSubControl.IMAGE_DURATION,
                            onClick = {
                                trimSubControl = if (trimSubControl == TrimSubControl.IMAGE_DURATION) TrimSubControl.NONE else TrimSubControl.IMAGE_DURATION
                            }
                        )
                        CompactToolTogglePill(
                            label = "Fades",
                            selected = trimSubControl == TrimSubControl.IMAGE_FADES,
                            onClick = {
                                trimSubControl = if (trimSubControl == TrimSubControl.IMAGE_FADES) TrimSubControl.NONE else TrimSubControl.IMAGE_FADES
                            }
                        )
                    } else {
                        CompactToolTogglePill(
                            label = "In ${formatShortTime(activeClip.trimStartMs)}",
                            selected = trimSubControl == TrimSubControl.TRIM_IN,
                            onClick = {
                                trimSubControl = if (trimSubControl == TrimSubControl.TRIM_IN) TrimSubControl.NONE else TrimSubControl.TRIM_IN
                            }
                        )
                        CompactToolTogglePill(
                            label = "Out ${formatShortTime(activeClip.trimEndMs)}",
                            selected = trimSubControl == TrimSubControl.TRIM_OUT,
                            onClick = {
                                trimSubControl = if (trimSubControl == TrimSubControl.TRIM_OUT) TrimSubControl.NONE else TrimSubControl.TRIM_OUT
                            }
                        )
                    }
                    CompactToolAction(Icons.AutoMirrored.Rounded.ArrowBack, "Earlier", { onMoveClip(-1) }, "editor_move_left")
                    CompactToolAction(Icons.AutoMirrored.Rounded.ArrowForward, "Later", { onMoveClip(1) }, "editor_move_right")
                    CompactToolAction(
                        icon = Icons.Rounded.Delete,
                        label = "Delete",
                        onClick = onDeleteClip,
                        testTag = "editor_delete_clip",
                        tint = MaterialTheme.colorScheme.error
                    )
                }

                when (trimSubControl) {
                    TrimSubControl.TRIM_IN -> {
                        val maxTrimIn = (activeClip.trimEndMs - 250L).coerceAtLeast(1L).toFloat()
                        CompactLabeledSlider(
                            label = "Trim In",
                            valueText = formatTimecode(activeClip.trimStartMs),
                            value = activeClip.trimStartMs.toFloat(),
                            range = 0f..maxTrimIn,
                            onValueChange = { onTrimActive(it.roundToLong(), activeClip.trimEndMs) },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                    }

                    TrimSubControl.TRIM_OUT -> {
                        val minTrimOut = (activeClip.trimStartMs + 250L).toFloat()
                        val maxTrimOut = activeClip.sourceDurationMs.coerceAtLeast(activeClip.trimStartMs + 300L).toFloat()
                        CompactLabeledSlider(
                            label = "Trim Out",
                            valueText = formatTimecode(activeClip.trimEndMs),
                            value = activeClip.trimEndMs.toFloat(),
                            range = minTrimOut..maxTrimOut,
                            onValueChange = { onTrimActive(activeClip.trimStartMs, it.roundToLong()) },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                    }

                    TrimSubControl.IMAGE_DURATION -> {
                        CompactLabeledSlider(
                            label = "Photo Duration",
                            valueText = String.format(Locale.US, "%.1fs", activeClip.effectiveDurationMs / 1000f),
                            value = activeClip.effectiveDurationMs.toFloat(),
                            range = 500f..EditorClip.MAX_IMAGE_DURATION_MS.toFloat(),
                            onValueChange = { onSetImageDuration(it.roundToLong(), false) },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                    }

                    TrimSubControl.IMAGE_FADES -> {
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

                    TrimSubControl.NONE -> Unit
                }
            }

            EditorToolTab.SPEED -> {
                if (activeClip == null) return@Column
                val speeds = listOf(0.5f, 0.75f, 1f, 1.5f, 2f, 3f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!activeClip.isImage) {
                        CompactToolTogglePill(
                            label = String.format(Locale.US, "Speed %.2fx", activeClip.speed),
                            selected = speedSubControl == SpeedSubControl.CUSTOM_SPEED,
                            onClick = {
                                speedSubControl = if (speedSubControl == SpeedSubControl.CUSTOM_SPEED) SpeedSubControl.NONE else SpeedSubControl.CUSTOM_SPEED
                            }
                        )
                        speeds.forEach { spd ->
                            val selected = abs(activeClip.speed - spd) < 0.02f
                            CompactToolTogglePill(
                                label = String.format(Locale.US, "%.2gx", spd),
                                selected = selected,
                                onClick = { onSetSpeed(spd, true) }
                            )
                        }
                    } else {
                        CompactToolTogglePill(
                            label = String.format(Locale.US, "Duration %.1fs", activeClip.effectiveDurationMs / 1000f),
                            icon = Icons.Rounded.Timer,
                            selected = speedSubControl == SpeedSubControl.CUSTOM_SPEED,
                            onClick = {
                                speedSubControl = if (speedSubControl == SpeedSubControl.CUSTOM_SPEED) SpeedSubControl.NONE else SpeedSubControl.CUSTOM_SPEED
                            }
                        )
                    }
                    CompactToolTogglePill(
                        label = String.format(Locale.US, "Fade In %.1fs", activeClip.fadeInMs / 1000f),
                        selected = speedSubControl == SpeedSubControl.FADE_IN,
                        onClick = {
                            speedSubControl = if (speedSubControl == SpeedSubControl.FADE_IN) SpeedSubControl.NONE else SpeedSubControl.FADE_IN
                        }
                    )
                    CompactToolTogglePill(
                        label = String.format(Locale.US, "Fade Out %.1fs", activeClip.fadeOutMs / 1000f),
                        selected = speedSubControl == SpeedSubControl.FADE_OUT,
                        onClick = {
                            speedSubControl = if (speedSubControl == SpeedSubControl.FADE_OUT) SpeedSubControl.NONE else SpeedSubControl.FADE_OUT
                        }
                    )
                }

                val maxFadeSec = (activeClip.effectiveDurationMs / 2000f).coerceAtLeast(0.5f)
                when (speedSubControl) {
                    SpeedSubControl.CUSTOM_SPEED -> {
                        if (activeClip.isImage) {
                            CompactLabeledSlider(
                                label = "Photo Duration",
                                valueText = String.format(Locale.US, "%.1fs", activeClip.effectiveDurationMs / 1000f),
                                value = activeClip.effectiveDurationMs.toFloat(),
                                range = 500f..EditorClip.MAX_IMAGE_DURATION_MS.toFloat(),
                                onValueChange = { onSetImageDuration(it.roundToLong(), false) },
                                onValueChangeFinished = onCommitContinuousEdit
                            )
                        } else {
                            CompactLabeledSlider(
                                label = "Speed",
                                valueText = String.format(Locale.US, "%.2fx", activeClip.speed),
                                value = activeClip.speed,
                                range = 0.25f..4f,
                                onValueChange = { onSetSpeed(it, false) },
                                onValueChangeFinished = onCommitContinuousEdit
                            )
                        }
                    }

                    SpeedSubControl.FADE_IN -> CompactLabeledSlider(
                        label = "Fade In",
                        valueText = String.format(Locale.US, "%.1fs", activeClip.fadeInMs / 1000f),
                        value = (activeClip.fadeInMs / 1000f).coerceIn(0f, maxFadeSec),
                        range = 0f..maxFadeSec,
                        onValueChange = { onSetFades((it * 1000f).roundToLong(), activeClip.fadeOutMs) },
                        onValueChangeFinished = onCommitContinuousEdit
                    )

                    SpeedSubControl.FADE_OUT -> CompactLabeledSlider(
                        label = "Fade Out",
                        valueText = String.format(Locale.US, "%.1fs", activeClip.fadeOutMs / 1000f),
                        value = (activeClip.fadeOutMs / 1000f).coerceIn(0f, maxFadeSec),
                        range = 0f..maxFadeSec,
                        onValueChange = { onSetFades(activeClip.fadeInMs, (it * 1000f).roundToLong()) },
                        onValueChangeFinished = onCommitContinuousEdit
                    )

                    SpeedSubControl.NONE -> Unit
                }
            }

            EditorToolTab.COLOR -> {
                if (activeClip == null) return@Column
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
                        selected = colorSubTab == 0,
                        onClick = { colorSubTab = 0 }
                    )
                    CompactToolTogglePill(
                        label = "Adjust",
                        selected = colorSubTab == 1,
                        onClick = {
                            colorSubTab = 1
                            if (adjustParamIndex < 0) adjustParamIndex = 0
                        }
                    )
                    if (colorSubTab == 0) {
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

                if (colorSubTab == 1 && adjustParamIndex >= 0) {
                    when (adjustParamIndex) {
                        0 -> CompactLabeledSlider(
                            label = "Brightness",
                            valueText = String.format(Locale.US, "%+.2f", grade.brightness),
                            value = grade.brightness,
                            range = -0.4f..0.4f,
                            onValueChange = { v -> onUpdateGrade { it.copy(brightness = v, presetName = "Custom") } },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                        1 -> CompactLabeledSlider(
                            label = "Contrast",
                            valueText = String.format(Locale.US, "%.2f", grade.contrast),
                            value = grade.contrast,
                            range = 0.6f..1.7f,
                            onValueChange = { v -> onUpdateGrade { it.copy(contrast = v, presetName = "Custom") } },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                        2 -> CompactLabeledSlider(
                            label = "Saturation",
                            valueText = String.format(Locale.US, "%.2f", grade.saturation),
                            value = grade.saturation,
                            range = 0f..2f,
                            onValueChange = { v -> onUpdateGrade { it.copy(saturation = v, presetName = "Custom") } },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                        3 -> CompactLabeledSlider(
                            label = "Warmth",
                            valueText = String.format(Locale.US, "%+.2f", grade.warmth),
                            value = grade.warmth,
                            range = -1f..1f,
                            onValueChange = { v -> onUpdateGrade { it.copy(warmth = v, presetName = "Custom") } },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                        4 -> CompactLabeledSlider(
                            label = "Sharpen",
                            valueText = "${(grade.sharpen * 100).roundToInt()}%",
                            value = grade.sharpen,
                            range = 0f..1f,
                            onValueChange = { v -> onUpdateGrade { it.copy(sharpen = v, presetName = "Custom") } },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                        else -> CompactLabeledSlider(
                            label = "Vignette",
                            valueText = "${(grade.vignette * 100).roundToInt()}%",
                            value = grade.vignette,
                            range = 0f..1f,
                            onValueChange = { v -> onUpdateGrade { it.copy(vignette = v, presetName = "Custom") } },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                    }
                }
            }

            EditorToolTab.TRANSFORM -> {
                if (activeClip == null) return@Column
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactToolTogglePill(
                        label = "Ratio ${project.aspectRatio.label}",
                        selected = frameSubControl == FrameSubControl.RATIO,
                        onClick = {
                            frameSubControl = if (frameSubControl == FrameSubControl.RATIO) FrameSubControl.NONE else FrameSubControl.RATIO
                        }
                    )
                    CompactToolAction(Icons.Rounded.Rotate90DegreesCw, "${activeClip.rotationDeg}°", onRotate90, "editor_rotate")
                    CompactToolAction(Icons.Rounded.Flip, if (activeClip.flipH) "Flip H ✓" else "Flip H", onFlipH, "editor_flip_h")
                    CompactToolAction(Icons.Rounded.Flip, if (activeClip.flipV) "Flip V ✓" else "Flip V", onFlipV, "editor_flip_v")
                    CompactToolTogglePill(
                        label = "Opacity ${(activeClip.opacity * 100).roundToInt()}%",
                        icon = Icons.Rounded.Opacity,
                        selected = frameSubControl == FrameSubControl.OPACITY,
                        onClick = {
                            frameSubControl = if (frameSubControl == FrameSubControl.OPACITY) FrameSubControl.NONE else FrameSubControl.OPACITY
                        }
                    )
                }

                when (frameSubControl) {
                    FrameSubControl.RATIO -> Row(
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

                    FrameSubControl.OPACITY -> CompactLabeledSlider(
                        label = "Opacity",
                        valueText = "${(activeClip.opacity * 100).roundToInt()}%",
                        value = activeClip.opacity,
                        range = 0.15f..1f,
                        onValueChange = onSetOpacity,
                        onValueChangeFinished = onCommitContinuousEdit
                    )

                    FrameSubControl.NONE -> Unit
                }
            }

            EditorToolTab.TEXT -> {
                if (project.textOverlays.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Add title or caption to timeline",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Button(
                            onClick = { showAddTextDialog = true },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("editor_add_text_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Text", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        project.textOverlays.forEach { ov ->
                            CompactToolTogglePill(
                                label = ov.text.take(14),
                                icon = Icons.Rounded.Title,
                                selected = activeText?.id == ov.id,
                                onClick = { onSelectText(ov.id) }
                            )
                        }
                        CompactToolAction(Icons.Rounded.Add, "New", { showAddTextDialog = true }, "editor_add_text_button")
                    }
                }
            }

            EditorToolTab.AUDIO -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactToolTogglePill(
                        label = "Clip Audio",
                        selected = true,
                        onClick = { onSelectAudioClip(null) }
                    )
                    project.audioTracks.forEach { track ->
                        CompactToolTogglePill(
                            label = track.displayName.take(14),
                            icon = Icons.Rounded.GraphicEq,
                            selected = false,
                            onClick = { onSelectAudioClip(track.id) }
                        )
                    }
                    CompactToolAction(
                        icon = Icons.Rounded.Add,
                        label = "Import Audio",
                        onClick = onPickAudioTrack,
                        testTag = "editor_add_audio_button",
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }

                if (activeClip != null) {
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
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Text(
                                text = if (activeClip.isImage) "Photo clip has no audio · Import Audio above" else "Video clip has no audio stream",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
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
                .fillMaxWidth()
                .height(34.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorExportBottomSheet(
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
