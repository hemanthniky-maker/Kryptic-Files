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
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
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

private enum class TrimSubControl { NONE, TRIM_IN, TRIM_OUT }
private enum class SpeedSubControl { CUSTOM_SPEED, FADE_IN, FADE_OUT }
private enum class TextSubControl { NONE, TIMING, SIZE, COLOR }
private enum class AudioSubControl { LEVEL, OFFSET }

@Composable
fun EditorToolPanelContent(
    tool: EditorToolTab,
    project: EditorProject,
    activeClip: EditorClip?,
    activeText: EditorTextOverlay?,
    onCommitContinuousEdit: () -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteClip: () -> Unit,
    onMoveClip: (Int) -> Unit,
    onTrimActive: (Long, Long) -> Unit,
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
    onUpdateText: (String, Boolean, (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onDeleteText: (String) -> Unit,
    onSetClipVolume: (Float) -> Unit,
    onToggleClipMute: () -> Unit,
    onPickAudioTrack: () -> Unit,
    onUpdateAudioTrack: (String, Boolean, (EditorAudioTrack) -> EditorAudioTrack) -> Unit,
    onToggleAudioTrackMute: (String) -> Unit,
    onDeleteAudioTrack: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddTextDialog by remember { mutableStateOf(false) }
    var editingTextTarget by remember { mutableStateOf<EditorTextOverlay?>(null) }

    // Compact single-focus sub-states so only ONE control group shows at a time on phones
    var trimSubControl by remember { mutableStateOf(TrimSubControl.NONE) }
    var speedSubControl by remember { mutableStateOf(SpeedSubControl.CUSTOM_SPEED) }
    var colorSubTab by remember { mutableIntStateOf(0) } // 0 = Presets, 1 = Adjust
    var adjustParamIndex by remember { mutableIntStateOf(0) }
    var showOpacitySlider by remember { mutableStateOf(false) }
    var textSubControl by remember { mutableStateOf(TextSubControl.NONE) }
    var selectedAudioTrackId by remember(project.audioTracks) {
        mutableStateOf(project.audioTracks.firstOrNull()?.id)
    }
    var audioSubControl by remember { mutableStateOf(AudioSubControl.LEVEL) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .animateContentSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (tool) {
            EditorToolTab.TRIM -> {
                if (activeClip == null) return@Column
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactToolAction(Icons.Rounded.ContentCut, "Split", onSplit, "editor_split_button")
                    CompactToolAction(Icons.Rounded.ContentCopy, "Duplicate", onDuplicate, "editor_duplicate_button")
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

                val maxTrimIn = (activeClip.trimEndMs - 250L).coerceAtLeast(1L).toFloat()
                val minTrimOut = (activeClip.trimStartMs + 250L).toFloat()
                val maxTrimOut = activeClip.sourceDurationMs.coerceAtLeast(activeClip.trimStartMs + 300L).toFloat()
                when (trimSubControl) {
                    TrimSubControl.TRIM_IN -> LabeledSlider(
                        label = "Trim In",
                        valueText = formatTimecode(activeClip.trimStartMs),
                        value = activeClip.trimStartMs.toFloat(),
                        range = 0f..maxTrimIn,
                        onValueChange = { onTrimActive(it.roundToLong(), activeClip.trimEndMs) },
                        onValueChangeFinished = onCommitContinuousEdit
                    )

                    TrimSubControl.TRIM_OUT -> LabeledSlider(
                        label = "Trim Out",
                        valueText = formatTimecode(activeClip.trimEndMs),
                        value = activeClip.trimEndMs.toFloat(),
                        range = minTrimOut..maxTrimOut,
                        onValueChange = { onTrimActive(activeClip.trimStartMs, it.roundToLong()) },
                        onValueChangeFinished = onCommitContinuousEdit
                    )

                    TrimSubControl.NONE -> Unit
                }
            }

            EditorToolTab.SPEED -> {
                if (activeClip == null) return@Column
                val speeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = speedSubControl == SpeedSubControl.CUSTOM_SPEED,
                        onClick = { speedSubControl = SpeedSubControl.CUSTOM_SPEED },
                        label = {
                            Text(
                                text = String.format(Locale.US, "Speed %.2fx", activeClip.speed),
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = selectedPrimaryChipColors()
                    )
                    FilterChip(
                        selected = speedSubControl == SpeedSubControl.FADE_IN,
                        onClick = { speedSubControl = SpeedSubControl.FADE_IN },
                        label = {
                            Text(
                                text = String.format(Locale.US, "Fade In %.1fs", activeClip.fadeInMs / 1000f),
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = selectedPrimaryChipColors()
                    )
                    FilterChip(
                        selected = speedSubControl == SpeedSubControl.FADE_OUT,
                        onClick = { speedSubControl = SpeedSubControl.FADE_OUT },
                        label = {
                            Text(
                                text = String.format(Locale.US, "Fade Out %.1fs", activeClip.fadeOutMs / 1000f),
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = selectedPrimaryChipColors()
                    )
                    speeds.forEach { spd ->
                        val selected = abs(activeClip.speed - spd) < 0.02f
                        FilterChip(
                            selected = selected,
                            onClick = {
                                speedSubControl = SpeedSubControl.CUSTOM_SPEED
                                onSetSpeed(spd, true)
                            },
                            label = {
                                Text(
                                    text = String.format(Locale.US, "%.2gx", spd),
                                    style = KrypticMonoStyle.copy(fontSize = 11.sp)
                                )
                            },
                            colors = selectedPrimaryChipColors()
                        )
                    }
                }

                val maxFadeSec = (activeClip.effectiveDurationMs / 2000f).coerceAtLeast(0.5f)
                when (speedSubControl) {
                    SpeedSubControl.CUSTOM_SPEED -> LabeledSlider(
                        label = "Playback Speed",
                        valueText = String.format(Locale.US, "%.2fx", activeClip.speed),
                        value = activeClip.speed,
                        range = 0.25f..4f,
                        onValueChange = { onSetSpeed(it, false) },
                        onValueChangeFinished = onCommitContinuousEdit
                    )

                    SpeedSubControl.FADE_IN -> LabeledSlider(
                        label = "Fade In",
                        valueText = String.format(Locale.US, "%.1fs", activeClip.fadeInMs / 1000f),
                        value = (activeClip.fadeInMs / 1000f).coerceIn(0f, maxFadeSec),
                        range = 0f..maxFadeSec,
                        onValueChange = { onSetFades((it * 1000f).roundToLong(), activeClip.fadeOutMs) },
                        onValueChangeFinished = onCommitContinuousEdit
                    )

                    SpeedSubControl.FADE_OUT -> LabeledSlider(
                        label = "Fade Out",
                        valueText = String.format(Locale.US, "%.1fs", activeClip.fadeOutMs / 1000f),
                        value = (activeClip.fadeOutMs / 1000f).coerceIn(0f, maxFadeSec),
                        range = 0f..maxFadeSec,
                        onValueChange = { onSetFades(activeClip.fadeInMs, (it * 1000f).roundToLong()) },
                        onValueChangeFinished = onCommitContinuousEdit
                    )
                }
            }

            EditorToolTab.COLOR -> {
                if (activeClip == null) return@Column
                val grade = activeClip.colorGrade

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = colorSubTab == 0,
                            onClick = { colorSubTab = 0 },
                            label = { Text("Presets") },
                            colors = selectedPrimaryChipColors()
                        )
                        FilterChip(
                            selected = colorSubTab == 1,
                            onClick = { colorSubTab = 1 },
                            label = { Text("Adjust") },
                            colors = selectedPrimaryChipColors()
                        )
                    }
                    IconButton(onClick = { onApplyPreset(EditorColorGrade()) }) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Reset color",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (colorSubTab == 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorColorPresets.all.forEach { preset ->
                            val selected = grade.presetName == preset.presetName
                            FilterChip(
                                selected = selected,
                                onClick = { onApplyPreset(preset) },
                                label = { Text(preset.presetName, style = MaterialTheme.typography.labelMedium) },
                                colors = selectedPrimaryChipColors()
                            )
                        }
                    }
                } else {
                    val params = listOf("Bright", "Contrast", "Saturation", "Warmth", "Sharpen", "Vignette")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        params.forEachIndexed { idx, label ->
                            FilterChip(
                                selected = adjustParamIndex == idx,
                                onClick = { adjustParamIndex = idx },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                colors = selectedPrimaryChipColors()
                            )
                        }
                    }
                    when (adjustParamIndex) {
                        0 -> LabeledSlider(
                            label = "Brightness",
                            valueText = String.format(Locale.US, "%+.2f", grade.brightness),
                            value = grade.brightness,
                            range = -0.4f..0.4f,
                            onValueChange = { v -> onUpdateGrade { it.copy(brightness = v, presetName = "Custom") } },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                        1 -> LabeledSlider(
                            label = "Contrast",
                            valueText = String.format(Locale.US, "%.2f", grade.contrast),
                            value = grade.contrast,
                            range = 0.6f..1.7f,
                            onValueChange = { v -> onUpdateGrade { it.copy(contrast = v, presetName = "Custom") } },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                        2 -> LabeledSlider(
                            label = "Saturation",
                            valueText = String.format(Locale.US, "%.2f", grade.saturation),
                            value = grade.saturation,
                            range = 0f..2f,
                            onValueChange = { v -> onUpdateGrade { it.copy(saturation = v, presetName = "Custom") } },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                        3 -> LabeledSlider(
                            label = "Warmth",
                            valueText = String.format(Locale.US, "%+.2f", grade.warmth),
                            value = grade.warmth,
                            range = -1f..1f,
                            onValueChange = { v -> onUpdateGrade { it.copy(warmth = v, presetName = "Custom") } },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                        4 -> LabeledSlider(
                            label = "Sharpen",
                            valueText = "${(grade.sharpen * 100).roundToInt()}%",
                            value = grade.sharpen,
                            range = 0f..1f,
                            onValueChange = { v -> onUpdateGrade { it.copy(sharpen = v, presetName = "Custom") } },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                        else -> LabeledSlider(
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AspectRatioPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = project.aspectRatio == preset,
                            onClick = { onSetAspectRatio(preset) },
                            label = { Text(preset.label) },
                            colors = selectedPrimaryChipColors()
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactToolAction(Icons.Rounded.Rotate90DegreesCw, "Rotate ${activeClip.rotationDeg}°", onRotate90, "editor_rotate")
                    CompactToolAction(Icons.Rounded.Flip, if (activeClip.flipH) "Flip H ✓" else "Flip H", onFlipH, "editor_flip_h")
                    CompactToolAction(Icons.Rounded.Flip, if (activeClip.flipV) "Flip V ✓" else "Flip V", onFlipV, "editor_flip_v")
                    CompactToolTogglePill(
                        label = "Opacity ${(activeClip.opacity * 100).roundToInt()}%",
                        icon = Icons.Rounded.Opacity,
                        selected = showOpacitySlider,
                        onClick = { showOpacitySlider = !showOpacitySlider }
                    )
                }
                if (showOpacitySlider) {
                    LabeledSlider(
                        label = "Opacity",
                        valueText = "${(activeClip.opacity * 100).roundToInt()}%",
                        value = activeClip.opacity,
                        range = 0.15f..1f,
                        onValueChange = onSetOpacity,
                        onValueChangeFinished = onCommitContinuousEdit
                    )
                }
            }

            EditorToolTab.TEXT -> {
                if (project.textOverlays.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "Text overlays",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Add a caption, then drag it on the preview",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { showAddTextDialog = true },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("editor_add_text_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Text")
                        }
                    }
                } else {
                    val selectedOv = activeText ?: project.textOverlays.first()

                    // Compact overlay switcher + Add pill when multiple overlays exist, or single compact header
                    if (project.textOverlays.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            project.textOverlays.forEach { ov ->
                                FilterChip(
                                    selected = selectedOv.id == ov.id,
                                    onClick = { onSelectText(ov.id) },
                                    leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = {
                                        Text(
                                            text = ov.text.take(18),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = selectedPrimaryChipColors()
                                )
                            }
                            CompactToolAction(Icons.Rounded.Add, "New", { showAddTextDialog = true }, "editor_add_text_button")
                        }
                    }

                    // Single-row scrollable action pills (keeps Text panel ~56dp tall until user expands one parameter)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { editingTextTarget = selectedOv },
                            color = MaterialTheme.colorScheme.onSurface,
                            contentColor = MaterialTheme.colorScheme.surface,
                            shape = CircleShape,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("editor_edit_text_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit text", modifier = Modifier.size(16.dp))
                                Text("Edit Text", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        CompactToolTogglePill(
                            label = "Timing",
                            icon = Icons.Rounded.Schedule,
                            selected = textSubControl == TextSubControl.TIMING,
                            onClick = {
                                textSubControl = if (textSubControl == TextSubControl.TIMING) TextSubControl.NONE else TextSubControl.TIMING
                            }
                        )
                        CompactToolTogglePill(
                            label = "Size ${selectedOv.fontSizeSp.roundToInt()}sp",
                            icon = Icons.Rounded.FormatSize,
                            selected = textSubControl == TextSubControl.SIZE,
                            onClick = {
                                textSubControl = if (textSubControl == TextSubControl.SIZE) TextSubControl.NONE else TextSubControl.SIZE
                            }
                        )
                        CompactToolTogglePill(
                            label = "Color",
                            icon = Icons.Rounded.Palette,
                            swatchColor = Color(selectedOv.colorHex),
                            selected = textSubControl == TextSubControl.COLOR,
                            onClick = {
                                textSubControl = if (textSubControl == TextSubControl.COLOR) TextSubControl.NONE else TextSubControl.COLOR
                            }
                        )
                        CompactToolTogglePill(
                            label = if (selectedOv.hasBackgroundPill) "Pill On" else "Pill Off",
                            selected = selectedOv.hasBackgroundPill,
                            onClick = {
                                onUpdateText(selectedOv.id, true) { it.copy(hasBackgroundPill = !it.hasBackgroundPill) }
                            }
                        )
                        if (project.textOverlays.size == 1) {
                            CompactToolAction(Icons.Rounded.Add, "Add", { showAddTextDialog = true }, "editor_add_text_button")
                        }
                        IconButton(onClick = { onDeleteText(selectedOv.id) }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Delete text",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    // Expanded single sub-control
                    when (textSubControl) {
                        TextSubControl.TIMING -> {
                            val totalDur = project.totalDurationMs.coerceAtLeast(300L)
                            val minSpan = 250L.coerceAtMost(totalDur)
                            val safeEnd = selectedOv.endMs.coerceIn(minSpan, totalDur)
                            val safeStart = selectedOv.startMs.coerceIn(0L, (safeEnd - minSpan).coerceAtLeast(0L))
                            val startRangeEnd = (safeEnd - minSpan).coerceAtLeast(1L).toFloat()
                            val endRangeStart = (safeStart + minSpan).coerceAtMost(totalDur).toFloat()
                            val endRangeEnd = totalDur.toFloat().coerceAtLeast(endRangeStart + 1f)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                LabeledSlider(
                                    label = "Start",
                                    valueText = formatShortTime(safeStart),
                                    value = safeStart.toFloat(),
                                    range = 0f..startRangeEnd,
                                    onValueChange = { v ->
                                        onUpdateText(selectedOv.id, false) { it.copy(startMs = v.roundToLong()) }
                                    },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    modifier = Modifier.weight(1f)
                                )
                                LabeledSlider(
                                    label = "End",
                                    valueText = formatShortTime(safeEnd),
                                    value = safeEnd.toFloat(),
                                    range = endRangeStart..endRangeEnd,
                                    onValueChange = { v ->
                                        onUpdateText(selectedOv.id, false) { it.copy(endMs = v.roundToLong()) }
                                    },
                                    onValueChangeFinished = onCommitContinuousEdit,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        TextSubControl.SIZE -> LabeledSlider(
                            label = "Text Size",
                            valueText = "${selectedOv.fontSizeSp.roundToInt()}sp",
                            value = selectedOv.fontSizeSp,
                            range = 14f..42f,
                            onValueChange = { v ->
                                onUpdateText(selectedOv.id, false) { it.copy(fontSizeSp = v) }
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
                                val selected = selectedOv.colorHex == hex
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            onUpdateText(selectedOv.id, true) { it.copy(colorHex = hex) }
                                        }
                                )
                            }
                        }

                        TextSubControl.NONE -> Unit
                    }
                }
            }

            EditorToolTab.AUDIO -> {
                // Single unified source selector row: [Clip Audio] + added tracks + [+ Track]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedAudioTrackId == null,
                        onClick = { selectedAudioTrackId = null },
                        label = { Text("Clip Audio") },
                        colors = selectedPrimaryChipColors()
                    )
                    project.audioTracks.forEach { track ->
                        FilterChip(
                            selected = selectedAudioTrackId == track.id,
                            onClick = { selectedAudioTrackId = track.id },
                            leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = {
                                Text(
                                    text = track.displayName.take(16),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = selectedPrimaryChipColors()
                        )
                    }
                    CompactToolAction(
                        icon = Icons.Rounded.Add,
                        label = "Add Track",
                        onClick = onPickAudioTrack,
                        testTag = "editor_add_audio_button"
                    )
                }

                val selectedExtra = project.audioTracks.firstOrNull { it.id == selectedAudioTrackId }
                if (selectedExtra == null) {
                    if (activeClip != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(onClick = onToggleClipMute, modifier = Modifier.testTag("editor_clip_mute")) {
                                Icon(
                                    imageVector = if (activeClip.muted || !activeClip.hasAudio) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Toggle clip audio mute",
                                    tint = if (activeClip.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                                )
                            }
                            LabeledSlider(
                                label = "Clip Volume",
                                valueText = if (activeClip.muted) "Muted" else "${(activeClip.volume * 100).roundToInt()}%",
                                value = if (activeClip.muted) 0f else activeClip.volume,
                                range = 0f..1.5f,
                                onValueChange = onSetClipVolume,
                                onValueChangeFinished = onCommitContinuousEdit,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    val totalDur = project.totalDurationMs.coerceAtLeast(300L)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(onClick = { onToggleAudioTrackMute(selectedExtra.id) }) {
                            Icon(
                                if (selectedExtra.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Mute audio track",
                                tint = if (selectedExtra.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                            )
                        }
                        FilterChip(
                            selected = audioSubControl == AudioSubControl.LEVEL,
                            onClick = { audioSubControl = AudioSubControl.LEVEL },
                            label = { Text("Level ${(selectedExtra.volume * 100).roundToInt()}%") },
                            colors = selectedPrimaryChipColors()
                        )
                        FilterChip(
                            selected = audioSubControl == AudioSubControl.OFFSET,
                            onClick = { audioSubControl = AudioSubControl.OFFSET },
                            label = { Text("Start ${formatShortTime(selectedExtra.startOffsetMs)}") },
                            colors = selectedPrimaryChipColors()
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            onDeleteAudioTrack(selectedExtra.id)
                            selectedAudioTrackId = null
                        }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Remove audio track",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (audioSubControl == AudioSubControl.LEVEL) {
                        LabeledSlider(
                            label = "Track Level",
                            valueText = if (selectedExtra.muted) "Muted" else "${(selectedExtra.volume * 100).roundToInt()}%",
                            value = if (selectedExtra.muted) 0f else selectedExtra.volume,
                            range = 0f..1.5f,
                            onValueChange = { v ->
                                onUpdateAudioTrack(selectedExtra.id, false) {
                                    it.copy(volume = v, muted = v <= 0.001f)
                                }
                            },
                            onValueChangeFinished = onCommitContinuousEdit
                        )
                    } else {
                        LabeledSlider(
                            label = "Start Time",
                            valueText = formatShortTime(selectedExtra.startOffsetMs),
                            value = selectedExtra.startOffsetMs.toFloat(),
                            range = 0f..(totalDur - 200L).coerceAtLeast(1L).toFloat(),
                            onValueChange = { v ->
                                onUpdateAudioTrack(selectedExtra.id, false) {
                                    it.copy(startOffsetMs = v.roundToLong())
                                }
                            },
                            onValueChangeFinished = onCommitContinuousEdit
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
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = CircleShape,
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(17.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = tint)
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
    Surface(
        onClick = onClick,
        color = bg,
        shape = CircleShape,
        modifier = Modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null && swatchColor == null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(17.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
            if (swatchColor != null) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                )
            }
        }
    }
}

@Composable
private fun LabeledSlider(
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
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            modifier = Modifier.fillMaxWidth()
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
                        LabeledSlider(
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
