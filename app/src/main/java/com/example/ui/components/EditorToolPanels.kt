package com.example.ui.components

import android.net.Uri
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
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun EditorToolPanelContent(
    tool: EditorToolTab,
    project: EditorProject,
    activeClip: EditorClip?,
    activeText: EditorTextOverlay?,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteClip: () -> Unit,
    onMoveClip: (Int) -> Unit,
    onTrimActive: (Long, Long) -> Unit,
    onSetSpeed: (Float) -> Unit,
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
    onUpdateText: (String, (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onDeleteText: (String) -> Unit,
    onSetClipVolume: (Float) -> Unit,
    onToggleClipMute: () -> Unit,
    onPickAudioTrack: () -> Unit,
    onUpdateAudioTrack: (String, (EditorAudioTrack) -> EditorAudioTrack) -> Unit,
    onDeleteAudioTrack: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    var showAddTextDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (tool) {
            EditorToolTab.TRIM -> {
                if (activeClip == null) return@Column
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactToolAction(Icons.Rounded.ContentCut, "Split", onSplit, "editor_split_button")
                    CompactToolAction(Icons.Rounded.ContentCopy, "Duplicate", onDuplicate, "editor_duplicate_button")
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

                LabeledSlider(
                    label = "Trim In",
                    valueText = formatTimecode(activeClip.trimStartMs),
                    value = activeClip.trimStartMs.toFloat(),
                    range = 0f..(activeClip.trimEndMs - 250L).coerceAtLeast(1L).toFloat(),
                    onValueChange = { onTrimActive(it.roundToLong(), activeClip.trimEndMs) }
                )
                LabeledSlider(
                    label = "Trim Out",
                    valueText = formatTimecode(activeClip.trimEndMs),
                    value = activeClip.trimEndMs.toFloat(),
                    range = (activeClip.trimStartMs + 250L).toFloat()..activeClip.sourceDurationMs.coerceAtLeast(activeClip.trimStartMs + 300L).toFloat(),
                    onValueChange = { onTrimActive(activeClip.trimStartMs, it.roundToLong()) }
                )
            }

            EditorToolTab.SPEED -> {
                if (activeClip == null) return@Column
                val speeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    speeds.forEach { spd ->
                        val selected = kotlin.math.abs(activeClip.speed - spd) < 0.02f
                        FilterChip(
                            selected = selected,
                            onClick = { onSetSpeed(spd) },
                            label = {
                                Text(
                                    text = String.format(Locale.US, "%.2gx", spd),
                                    style = KrypticMonoStyle.copy(fontSize = 11.sp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
                LabeledSlider(
                    label = "Speed",
                    valueText = String.format(Locale.US, "%.2fx", activeClip.speed),
                    value = activeClip.speed,
                    range = 0.25f..4f,
                    onValueChange = onSetSpeed
                )
                val maxFadeSec = (activeClip.effectiveDurationMs / 2000f).coerceAtLeast(0.5f)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledSlider(
                        label = "Fade In",
                        valueText = String.format(Locale.US, "%.1fs", activeClip.fadeInMs / 1000f),
                        value = (activeClip.fadeInMs / 1000f).coerceIn(0f, maxFadeSec),
                        range = 0f..maxFadeSec,
                        onValueChange = { onSetFades((it * 1000f).roundToLong(), activeClip.fadeOutMs) },
                        modifier = Modifier.weight(1f)
                    )
                    LabeledSlider(
                        label = "Fade Out",
                        valueText = String.format(Locale.US, "%.1fs", activeClip.fadeOutMs / 1000f),
                        value = (activeClip.fadeOutMs / 1000f).coerceIn(0f, maxFadeSec),
                        range = 0f..maxFadeSec,
                        onValueChange = { onSetFades(activeClip.fadeInMs, (it * 1000f).roundToLong()) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            EditorToolTab.COLOR -> {
                if (activeClip == null) return@Column
                val grade = activeClip.colorGrade
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorColorPresets.all.forEach { preset ->
                        val selected = grade.presetName == preset.presetName
                        FilterChip(
                            selected = selected,
                            onClick = { onApplyPreset(preset) },
                            label = { Text(preset.presetName, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                    IconButton(onClick = { onApplyPreset(EditorColorGrade()) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset color", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                LabeledSlider(
                    label = "Brightness",
                    valueText = String.format(Locale.US, "%+.2f", grade.brightness),
                    value = grade.brightness,
                    range = -0.4f..0.4f,
                    onValueChange = { v -> onUpdateGrade { it.copy(brightness = v, presetName = "Custom") } }
                )
                LabeledSlider(
                    label = "Contrast",
                    valueText = String.format(Locale.US, "%.2f", grade.contrast),
                    value = grade.contrast,
                    range = 0.6f..1.7f,
                    onValueChange = { v -> onUpdateGrade { it.copy(contrast = v, presetName = "Custom") } }
                )
                LabeledSlider(
                    label = "Saturation",
                    valueText = String.format(Locale.US, "%.2f", grade.saturation),
                    value = grade.saturation,
                    range = 0f..2f,
                    onValueChange = { v -> onUpdateGrade { it.copy(saturation = v, presetName = "Custom") } }
                )
                LabeledSlider(
                    label = "Warmth",
                    valueText = String.format(Locale.US, "%+.2f", grade.warmth),
                    value = grade.warmth,
                    range = -1f..1f,
                    onValueChange = { v -> onUpdateGrade { it.copy(warmth = v, presetName = "Custom") } }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledSlider("Sharpen", "${(grade.sharpen * 100).roundToInt()}%", grade.sharpen, 0f..1f, { v ->
                        onUpdateGrade { it.copy(sharpen = v, presetName = "Custom") }
                    }, Modifier.weight(1f))
                    LabeledSlider("Vignette", "${(grade.vignette * 100).roundToInt()}%", grade.vignette, 0f..1f, { v ->
                        onUpdateGrade { it.copy(vignette = v, presetName = "Custom") }
                    }, Modifier.weight(1f))
                }
            }

            EditorToolTab.TRANSFORM -> {
                if (activeClip == null) return@Column
                Text(
                    text = "CANVAS ASPECT RATIO",
                    style = KrypticMonoStyle.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AspectRatioPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = project.aspectRatio == preset,
                            onClick = { onSetAspectRatio(preset) },
                            label = { Text(preset.label, style = KrypticMonoStyle.copy(fontSize = 11.sp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactToolAction(Icons.Rounded.Rotate90DegreesCw, "Rotate ${activeClip.rotationDeg}°", onRotate90, "editor_rotate")
                    CompactToolAction(Icons.Rounded.Flip, if (activeClip.flipH) "Flip H ✓" else "Flip H", onFlipH, "editor_flip_h")
                    CompactToolAction(Icons.Rounded.Flip, if (activeClip.flipV) "Flip V ✓" else "Flip V", onFlipV, "editor_flip_v")
                }
                LabeledSlider(
                    label = "Opacity",
                    valueText = "${(activeClip.opacity * 100).roundToInt()}%",
                    value = activeClip.opacity,
                    range = 0.15f..1f,
                    onValueChange = onSetOpacity
                )
            }

            EditorToolTab.TEXT -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MANUAL TEXT OVERLAYS",
                        style = KrypticMonoStyle.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { showAddTextDialog = true },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("editor_add_text_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Text")
                    }
                }

                if (project.textOverlays.isEmpty()) {
                    Text(
                        text = "Add titles or lower thirds manually — rendered directly into your MP4.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        project.textOverlays.forEach { ov ->
                            FilterChip(
                                selected = activeText?.id == ov.id,
                                onClick = { onSelectText(ov.id) },
                                leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                label = {
                                    Text(
                                        text = ov.text.take(18),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }

                    activeText?.let { ov ->
                        val maxDur = project.totalDurationMs.coerceAtLeast(1000L).toFloat()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Selected: \"${ov.text}\"",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onDeleteText(ov.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete text", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LabeledSlider("Start", formatShortTime(ov.startMs), ov.startMs.toFloat(), 0f..(ov.endMs - 300L).coerceAtLeast(1L).toFloat(), { v ->
                                onUpdateText(ov.id) { it.copy(startMs = v.roundToLong()) }
                            }, Modifier.weight(1f))
                            LabeledSlider("End", formatShortTime(ov.endMs), ov.endMs.toFloat(), (ov.startMs + 300L).toFloat()..maxDur.coerceAtLeast(ov.startMs + 400f), { v ->
                                onUpdateText(ov.id) { it.copy(endMs = v.roundToLong()) }
                            }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LabeledSlider("Size", "${ov.fontSizeSp.roundToInt()}sp", ov.fontSizeSp, 14f..42f, { v ->
                                onUpdateText(ov.id) { it.copy(fontSizeSp = v) }
                            }, Modifier.weight(1f))
                            LabeledSlider("Y Pos", "${(ov.normalizedY * 100).roundToInt()}%", ov.normalizedY, 0.14f..0.88f, { v ->
                                onUpdateText(ov.id) { it.copy(normalizedY = v) }
                            }, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                listOf(0xFFFFFFFFL, 0xFFFDA811L, 0xFF56D4C2L, 0xFFFF6B57L, 0xFF101012L).forEach { hex ->
                                    val selected = ov.colorHex == hex
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(Color(hex))
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                                                shape = CircleShape
                                            )
                                            .clickable { onUpdateText(ov.id) { it.copy(colorHex = hex) } }
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Pill BG", style = MaterialTheme.typography.labelMedium)
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = ov.hasBackgroundPill,
                                    onCheckedChange = { checked -> onUpdateText(ov.id) { it.copy(hasBackgroundPill = checked) } }
                                )
                            }
                        }
                    }
                }
            }

            EditorToolTab.AUDIO -> {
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
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MIXED AUDIO TRACKS",
                        style = KrypticMonoStyle.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onPickAudioTrack,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("editor_add_audio_button")
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Track")
                    }
                }

                project.audioTracks.forEach { track ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = track.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = {
                                    onUpdateAudioTrack(track.id) { it.copy(muted = !it.muted) }
                                }) {
                                    Icon(
                                        if (track.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = "Mute audio track",
                                        tint = if (track.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                                    )
                                }
                                IconButton(onClick = { onDeleteAudioTrack(track.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove audio track", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            LabeledSlider(
                                label = "Level",
                                valueText = "${(track.volume * 100).roundToInt()}%",
                                value = track.volume,
                                range = 0f..1.5f,
                                onValueChange = { v -> onUpdateAudioTrack(track.id) { it.copy(volume = v, muted = v <= 0.001f) } }
                            )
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
            title = { Text("Add Text Overlay") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(120) },
                    label = { Text("Title or note") },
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
}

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
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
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
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, style = KrypticMonoStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.height(34.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorExportBottomSheet(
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (exportState) {
                EditorExportState.Idle -> {
                    Text("Export Video", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Renders on-device with FFmpeg and saves to Movies/Kryptic Dysmantle.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text("RESOLUTION", style = KrypticMonoStyle.copy(fontSize = 10.sp, letterSpacing = 1.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportResolution.entries.forEach { res ->
                            FilterChip(
                                selected = settings.resolution == res,
                                onClick = { onUpdateSettings { it.copy(resolution = res) } },
                                label = { Text(res.label, style = KrypticMonoStyle.copy(fontSize = 11.sp)) }
                            )
                        }
                    }

                    Text("FRAME RATE", style = KrypticMonoStyle.copy(fontSize = 10.sp, letterSpacing = 1.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportFps.entries.forEach { fps ->
                            FilterChip(
                                selected = settings.fps == fps,
                                onClick = { onUpdateSettings { it.copy(fps = fps) } },
                                label = { Text(fps.label, style = KrypticMonoStyle.copy(fontSize = 11.sp)) }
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
                            Text("Uses h264_mediacodec with libx264 fallback", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                    Text("Export & Dismantle", style = MaterialTheme.typography.labelLarge)
                                    Text("Strip metadata & verify cleanly in Dismantle", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(
                                checked = settings.stripMetadataViaDismantle,
                                onCheckedChange = { checked -> onUpdateSettings { it.copy(stripMetadataViaDismantle = checked) } }
                            )
                        }
                    }

                    Button(
                        onClick = onStartExport,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("editor_start_export_button")
                    ) {
                        Text(if (settings.stripMetadataViaDismantle) "Export & Dismantle" else "Render MP4")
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
                            Text(exportState.displayName, style = KrypticMonoStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { onOpenUri(exportState.outputUri) }, modifier = Modifier.weight(1f).height(48.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open")
                        }
                        OutlinedButton(onClick = { onShareUri(exportState.outputUri) }, modifier = Modifier.weight(1f).height(48.dp)) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                    Button(
                        onClick = { onSendToDismantle(exportState.outputUri) },
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open in Dismantle")
                    }
                }

                is EditorExportState.Failed -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(28.dp))
                        Text("Export Failed", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = exportState.message,
                            style = KrypticMonoStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Button(onClick = onStartExport, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("Retry Export")
                    }
                }
            }
        }
    }
}
