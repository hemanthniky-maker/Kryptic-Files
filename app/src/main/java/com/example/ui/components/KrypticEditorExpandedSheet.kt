package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EditorAudioTrack
import com.example.model.EditorClip
import com.example.model.EditorColorGrade
import com.example.model.EditorColorPresets
import com.example.model.EditorProject
import com.example.model.EditorSheetType
import com.example.model.EditorTextOverlay
import com.example.model.HslBandShift
import com.example.ui.theme.KrypticMonoStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun KrypticEditorExpandedToolSheet(
    sheet: EditorSheetType,
    subTabIndex: Int,
    onSelectSubTab: (Int) -> Unit,
    project: EditorProject,
    activeClip: EditorClip?,
    activeAudioClip: EditorAudioTrack?,
    activeText: EditorTextOverlay?,
    reversingClipIds: Set<String>,
    onDone: () -> Unit,
    onCommitContinuousEdit: () -> Unit,
    onEditTextRequest: (EditorTextOverlay) -> Unit,
    onTrimActive: (Long, Long) -> Unit,
    onResetClipTrim: (String) -> Unit,
    onSetImageDuration: (Long, Boolean) -> Unit,
    onSetSpeed: (Float, Boolean) -> Unit,
    onToggleReverse: () -> Unit,
    onSetFades: (Long, Long) -> Unit,
    onApplyPreset: (EditorColorGrade) -> Unit,
    onUpdateGrade: ((EditorColorGrade) -> EditorColorGrade) -> Unit,
    onApplyGradeToAllClips: () -> Unit,
    onUpdateActiveClipTransform: (Boolean, (EditorClip) -> EditorClip) -> Unit,
    onResetActiveClipTransform: () -> Unit,
    onResetActiveTextTransform: () -> Unit,
    onResetSpeed: () -> Unit = {},
    onResetColor: () -> Unit = {},
    onResetAudio: () -> Unit = {},
    onResetFades: () -> Unit = {},
    onResetTextStyle: () -> Unit = {},
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onSetOpacity: (Float) -> Unit,
    onApplyStyleToAllSubtitles: (String) -> Unit,
    onUpdateText: (String, Boolean, (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onSetClipVolume: (Float) -> Unit,
    onToggleClipMute: () -> Unit,
    onTrimAudioClip: (String, Long, Long) -> Unit,
    onUpdateAudioTrack: (String, Boolean, (EditorAudioTrack) -> EditorAudioTrack) -> Unit,
    onToggleAudioTrackMute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    val sheetBg = MaterialTheme.colorScheme.surfaceContainerLow
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    val linkedAudio = remember(activeClip?.id, activeClip?.linkGroupId, project.audioTracks) {
        activeClip?.linkGroupId?.let { gid ->
            project.audioTracks.firstOrNull { it.linkGroupId == gid }
        }
    }
    val resolvedAudio = activeAudioClip ?: linkedAudio

    val tabTitles: List<String> = when (sheet) {
        EditorSheetType.COLOR -> listOf("Adjust", "White balance", "HSL", "Detail", "Presets")
        EditorSheetType.TRANSFORM -> listOf("Position", "Scale & Angle", "Opacity")
        EditorSheetType.TEXT_STYLE -> listOf("Fonts", "Colors", "Pill Style")
        EditorSheetType.TRIM -> if (resolvedAudio != null && activeAudioClip != null) listOf("Trim", "Position") else emptyList()
        EditorSheetType.SPEED,
        EditorSheetType.DURATION,
        EditorSheetType.AUDIO,
        EditorSheetType.FADES,
        EditorSheetType.TEXT_TRANSFORM,
        EditorSheetType.TEXT_TIMING -> emptyList()
    }
    val safeTabIdx = if (tabTitles.isEmpty()) 0 else subTabIndex.coerceIn(0, tabTitles.lastIndex)

    val canResetCurrentSheet: (() -> Unit)? = when (sheet) {
        EditorSheetType.SPEED -> when {
            activeClip != null && activeClip.isSpeedModified -> onResetSpeed
            activeAudioClip != null && activeAudioClip.isSpeedModified -> onResetSpeed
            else -> null
        }
        EditorSheetType.COLOR -> if (activeClip != null && activeClip.isColorModified) onResetColor else null
        EditorSheetType.TRANSFORM -> if (activeClip != null && !activeClip.isTransformDefault) onResetActiveClipTransform else null
        EditorSheetType.AUDIO -> when {
            activeAudioClip != null && activeAudioClip.isVolumeModified -> onResetAudio
            activeClip != null && activeClip.isAudioModified -> onResetAudio
            else -> null
        }
        EditorSheetType.FADES -> when {
            activeAudioClip != null && activeAudioClip.isFadesModified -> onResetFades
            activeClip != null && activeClip.isFadesModified -> onResetFades
            else -> null
        }
        EditorSheetType.TRIM -> when {
            activeAudioClip != null && activeAudioClip.isTrimModified -> { { onResetClipTrim(activeAudioClip.id) } }
            activeClip != null && activeClip.isTrimModified -> { { onResetClipTrim(activeClip.id) } }
            else -> null
        }
        EditorSheetType.DURATION -> if (activeClip != null && activeClip.isDurationModified) { { onSetImageDuration(4_000L, true) } } else null
        EditorSheetType.TEXT_STYLE -> if (activeText != null && activeText.isStyleModified) onResetTextStyle else null
        EditorSheetType.TEXT_TRANSFORM -> if (activeText != null && !activeText.isTransformDefault) onResetActiveTextTransform else null
        EditorSheetType.TEXT_TIMING -> null
    }

    Surface(
        color = sheetBg,
        shape = sheetShape,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, outlineVariant.copy(alpha = 0.25f), sheetShape)
            .testTag("editor_expanded_tool_sheet")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top grip bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(outlineVariant.copy(alpha = 0.65f))
                )
            }

            // Contextual Header Row + Done checkmark
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                when {
                    sheet == EditorSheetType.COLOR && activeClip != null -> {
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onApplyGradeToAllClips)
                                .padding(horizontal = 6.dp)
                                .testTag("editor_apply_grade_all_clips"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Apply adjustments to all clips",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = onSurfaceVariant
                            )
                        }
                    }

                    sheet == EditorSheetType.TRANSFORM && activeClip != null -> {
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onResetActiveClipTransform)
                                .padding(horizontal = 6.dp)
                                .testTag("editor_sheet_reset_transform"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = onSurfaceVariant, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Reset transform & opacity",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = onSurfaceVariant
                            )
                        }
                    }

                    sheet == EditorSheetType.TEXT_STYLE && activeText != null -> {
                        val subCount = remember(project.textOverlays) {
                            project.textOverlays.count {
                                it.isSubtitle || it.trackId == EditorTextOverlay.DEFAULT_SUBTITLE_TRACK_ID
                            }
                        }
                        if (activeText.isSubtitle || subCount > 1) {
                            Row(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onApplyStyleToAllSubtitles(activeText.id) }
                                    .padding(horizontal = 6.dp)
                                    .testTag("editor_sheet_apply_all_subs"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.RadioButtonUnchecked, contentDescription = null, tint = onSurfaceVariant, modifier = Modifier.size(16.dp))
                                Text("Apply style to all subtitles", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = onSurfaceVariant)
                            }
                        } else {
                            Text(
                                text = "Text Style",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                color = onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                        }
                    }

                    sheet == EditorSheetType.TEXT_TRANSFORM && activeText != null -> {
                        if (!activeText.isTransformDefault) {
                            Row(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onResetActiveTextTransform)
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = primary, modifier = Modifier.size(15.dp))
                                Text("Reset text position", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = primary)
                            }
                        } else {
                            Text(
                                text = "Text Transform",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                color = onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                        }
                    }

                    else -> {
                        Text(
                            text = sheet.label,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                            color = onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (canResetCurrentSheet != null && sheet != EditorSheetType.TRANSFORM && sheet != EditorSheetType.TEXT_TRANSFORM) {
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = canResetCurrentSheet)
                                .padding(horizontal = 8.dp)
                                .testTag("editor_sheet_reset_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reset ${sheet.label}",
                                tint = primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = primary
                            )
                        }
                    }
                    IconButton(
                        onClick = onDone,
                        modifier = Modifier.testTag("editor_expanded_sheet_done")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Done",
                            tint = onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Underlined Sub-Tab Row
            if (tabTitles.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabTitles.forEachIndexed { idx, title ->
                        val selected = idx == safeTabIdx
                        Column(
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { onSelectSubTab(idx) }
                                .padding(horizontal = 2.dp)
                                .testTag("editor_sheet_tab_${title.lowercase(Locale.US).replace(" ", "_")}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (selected) onSurface else onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(2.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(if (selected) onSurface else Color.Transparent)
                            )
                        }
                    }
                }
                HorizontalDivider(color = outlineVariant.copy(alpha = 0.2f))
            } else {
                HorizontalDivider(color = outlineVariant.copy(alpha = 0.16f))
            }

            // Scrollable Slider / Studio Controls Body (Fonts tab manages its own LazyColumn scroll)
            val isFontPickerTab = sheet == EditorSheetType.TEXT_STYLE && safeTabIdx == 0
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(if (isFontPickerTab) Modifier else Modifier.verticalScroll(rememberScrollState()))
                    .padding(horizontal = 16.dp, vertical = if (isFontPickerTab) 8.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (isFontPickerTab) 8.dp else 14.dp)
            ) {
                when (sheet) {
                    EditorSheetType.COLOR -> if (activeClip != null) {
                        ExpandedStyleContent(
                            subTab = safeTabIdx,
                            clip = activeClip,
                            onApplyPreset = onApplyPreset,
                            onUpdateGrade = onUpdateGrade,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                    }

                    EditorSheetType.TRANSFORM -> if (activeClip != null) {
                        ExpandedTransformContent(
                            subTab = safeTabIdx,
                            clip = activeClip,
                            onUpdateTransform = onUpdateActiveClipTransform,
                            onRotate90 = onRotate90,
                            onFlipH = onFlipH,
                            onFlipV = onFlipV,
                            onSetOpacity = onSetOpacity,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                    }

                    EditorSheetType.SPEED -> when {
                        activeClip != null && !activeClip.isImage -> ExpandedEditContent(
                            subTab = 1,
                            clip = activeClip,
                            isReversing = activeClip.id in reversingClipIds,
                            onTrimActive = onTrimActive,
                            onResetClipTrim = { onResetClipTrim(activeClip.id) },
                            onSetImageDuration = onSetImageDuration,
                            onSetSpeed = onSetSpeed,
                            onToggleReverse = onToggleReverse,
                            onSetFades = onSetFades,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                        activeAudioClip != null -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f).forEach { preset ->
                                    SheetPillButton(
                                        label = String.format(Locale.US, "%.2gx", preset),
                                        selected = abs(activeAudioClip.speed - preset) < 0.02f,
                                        onClick = { onSetSpeed(preset, true) }
                                    )
                                }
                            }
                            KrypticSheetSlider(
                                label = "Playback Speed",
                                valueText = String.format(Locale.US, "%.2fx", activeAudioClip.speed),
                                value = activeAudioClip.speed,
                                range = 0.25f..4f,
                                isCenterZero = false,
                                onValueChange = { v -> onSetSpeed(v, false) },
                                onValueChangeFinished = onCommitContinuousEdit,
                                onReset = { onSetSpeed(1f, true) }
                            )
                        }
                        else -> Unit
                    }

                    EditorSheetType.DURATION -> if (activeClip != null && activeClip.isImage) {
                        ExpandedEditContent(
                            subTab = 0,
                            clip = activeClip,
                            isReversing = false,
                            onTrimActive = onTrimActive,
                            onResetClipTrim = { onResetClipTrim(activeClip.id) },
                            onSetImageDuration = onSetImageDuration,
                            onSetSpeed = onSetSpeed,
                            onToggleReverse = onToggleReverse,
                            onSetFades = onSetFades,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                    }

                    EditorSheetType.TRIM -> when {
                        activeAudioClip != null -> ExpandedAudioContent(
                            subTab = if (safeTabIdx == 0) 1 else 2,
                            project = project,
                            audio = activeAudioClip,
                            onToggleMute = { onToggleAudioTrackMute(activeAudioClip.id) },
                            onTrimAudioClip = onTrimAudioClip,
                            onUpdateAudioTrack = onUpdateAudioTrack,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                        activeClip != null && !activeClip.isImage -> ExpandedEditContent(
                            subTab = 0,
                            clip = activeClip,
                            isReversing = activeClip.id in reversingClipIds,
                            onTrimActive = onTrimActive,
                            onResetClipTrim = { onResetClipTrim(activeClip.id) },
                            onSetImageDuration = onSetImageDuration,
                            onSetSpeed = onSetSpeed,
                            onToggleReverse = onToggleReverse,
                            onSetFades = onSetFades,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                        else -> Unit
                    }

                    EditorSheetType.FADES -> when {
                        activeAudioClip != null -> ExpandedAudioContent(
                            subTab = 3,
                            project = project,
                            audio = activeAudioClip,
                            onToggleMute = { onToggleAudioTrackMute(activeAudioClip.id) },
                            onTrimAudioClip = onTrimAudioClip,
                            onUpdateAudioTrack = onUpdateAudioTrack,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                        activeClip != null -> ExpandedFadeSliders(
                            fadeInMs = activeClip.fadeInMs,
                            fadeOutMs = activeClip.fadeOutMs,
                            maxDurationMs = activeClip.effectiveDurationMs,
                            onSetFades = onSetFades,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                        else -> Unit
                    }

                    EditorSheetType.AUDIO -> when {
                        resolvedAudio != null -> ExpandedAudioContent(
                            subTab = 0,
                            project = project,
                            audio = resolvedAudio,
                            onToggleMute = { onToggleAudioTrackMute(resolvedAudio.id) },
                            onTrimAudioClip = onTrimAudioClip,
                            onUpdateAudioTrack = onUpdateAudioTrack,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                        activeClip != null && !activeClip.hasDetachedAudio -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onToggleClipMute,
                                    enabled = activeClip.hasAudio && !activeClip.isImage
                                ) {
                                    Icon(
                                        imageVector = if (activeClip.muted || !activeClip.hasAudio) {
                                            Icons.AutoMirrored.Rounded.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Rounded.VolumeUp
                                        },
                                        contentDescription = "Toggle clip audio mute",
                                        tint = if (activeClip.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                if (activeClip.hasAudio && !activeClip.isImage) {
                                    KrypticSheetSlider(
                                        label = "Clip Volume",
                                        valueText = if (activeClip.muted) "Muted" else "${(activeClip.volume * 100f).roundToInt()}%",
                                        value = if (activeClip.muted) 0f else activeClip.volume,
                                        range = 0f..1.5f,
                                        isCenterZero = false,
                                        onValueChange = onSetClipVolume,
                                        onValueChangeFinished = onCommitContinuousEdit,
                                        onReset = {
                                            onSetClipVolume(1f)
                                            onCommitContinuousEdit()
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Text(
                                        text = if (activeClip.isImage) "Photo clips have no embedded audio" else "This video clip has no audio stream",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = onSurfaceVariant
                                    )
                                }
                            }
                        }
                        else -> Unit
                    }

                    EditorSheetType.TEXT_STYLE -> if (activeText != null) {
                        ExpandedTextContent(
                            subTab = when (safeTabIdx) {
                                0 -> 4 // Fonts (206 bundled Google Fonts)
                                1 -> 2 // Colors (Full-spectrum HSV)
                                else -> 3 // Pill Style
                            },
                            project = project,
                            activeText = activeText,
                            onEditTextRequest = { onEditTextRequest(activeText) },
                            onUpdateText = onUpdateText,
                            onResetTransform = onResetActiveTextTransform,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                    }

                    EditorSheetType.TEXT_TRANSFORM -> if (activeText != null) {
                        ExpandedTextContent(
                            subTab = 0,
                            project = project,
                            activeText = activeText,
                            onEditTextRequest = { onEditTextRequest(activeText) },
                            onUpdateText = onUpdateText,
                            onResetTransform = onResetActiveTextTransform,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                    }

                    EditorSheetType.TEXT_TIMING -> if (activeText != null) {
                        ExpandedTextContent(
                            subTab = 1,
                            project = project,
                            activeText = activeText,
                            onEditTextRequest = { onEditTextRequest(activeText) },
                            onUpdateText = onUpdateText,
                            onResetTransform = onResetActiveTextTransform,
                            onCommitContinuousEdit = onCommitContinuousEdit
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedStyleContent(
    subTab: Int,
    clip: EditorClip,
    onApplyPreset: (EditorColorGrade) -> Unit,
    onUpdateGrade: ((EditorColorGrade) -> EditorColorGrade) -> Unit,
    onCommitContinuousEdit: () -> Unit
) {
    val grade = clip.colorGrade
    when (subTab) {
        0 -> { // Adjust (Exposure, Clarity/Contrast, Highlights, Shadows matching screenshot 2 left)
            KrypticSheetSlider(
                label = "Exposure",
                valueText = String.format(Locale.US, "%d", (grade.brightness * 100f).roundToInt()),
                value = grade.brightness * 100f,
                range = -50f..50f,
                isCenterZero = true,
                zeroPoint = 0f,
                onValueChange = { v -> onUpdateGrade { it.copy(brightness = v / 100f, presetName = "Custom") } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onUpdateGrade { it.copy(brightness = 0f, presetName = "Custom") }
                    onCommitContinuousEdit()
                }
            )
            KrypticSheetSlider(
                label = "Contrast",
                valueText = String.format(Locale.US, "%d", ((grade.contrast - 1f) * 100f).roundToInt()),
                value = (grade.contrast - 1f) * 100f,
                range = -50f..80f,
                isCenterZero = true,
                zeroPoint = 0f,
                onValueChange = { v -> onUpdateGrade { it.copy(contrast = 1f + v / 100f, presetName = "Custom") } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onUpdateGrade { it.copy(contrast = 1f, presetName = "Custom") }
                    onCommitContinuousEdit()
                }
            )
            KrypticSheetSlider(
                label = "Highlights",
                valueText = String.format(Locale.US, "%d", (grade.highlights * 100f).roundToInt()),
                value = grade.highlights * 100f,
                range = -100f..100f,
                isCenterZero = true,
                zeroPoint = 0f,
                onValueChange = { v -> onUpdateGrade { it.copy(highlights = v / 100f, presetName = "Custom") } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onUpdateGrade { it.copy(highlights = 0f, presetName = "Custom") }
                    onCommitContinuousEdit()
                }
            )
            KrypticSheetSlider(
                label = "Shadows",
                valueText = String.format(Locale.US, "%d", (grade.shadows * 100f).roundToInt()),
                value = grade.shadows * 100f,
                range = -100f..100f,
                isCenterZero = true,
                zeroPoint = 0f,
                onValueChange = { v -> onUpdateGrade { it.copy(shadows = v / 100f, presetName = "Custom") } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onUpdateGrade { it.copy(shadows = 0f, presetName = "Custom") }
                    onCommitContinuousEdit()
                }
            )
        }

        1 -> { // White balance
            KrypticSheetSlider(
                label = "Temperature",
                valueText = String.format(Locale.US, "%d", (grade.warmth * 100f).roundToInt()),
                value = grade.warmth * 100f,
                range = -100f..100f,
                isCenterZero = true,
                zeroPoint = 0f,
                onValueChange = { v -> onUpdateGrade { it.copy(warmth = v / 100f, presetName = "Custom") } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onUpdateGrade { it.copy(warmth = 0f, presetName = "Custom") }
                    onCommitContinuousEdit()
                }
            )
            KrypticSheetSlider(
                label = "Tint",
                valueText = String.format(Locale.US, "%d", (grade.tint * 100f).roundToInt()),
                value = grade.tint * 100f,
                range = -100f..100f,
                isCenterZero = true,
                zeroPoint = 0f,
                onValueChange = { v -> onUpdateGrade { it.copy(tint = v / 100f, presetName = "Custom") } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onUpdateGrade { it.copy(tint = 0f, presetName = "Custom") }
                    onCommitContinuousEdit()
                }
            )
            KrypticSheetSlider(
                label = "Saturation",
                valueText = String.format(Locale.US, "%d", ((grade.saturation - 1f) * 100f).roundToInt()),
                value = (grade.saturation - 1f) * 100f,
                range = -100f..100f,
                isCenterZero = true,
                zeroPoint = 0f,
                onValueChange = { v -> onUpdateGrade { it.copy(saturation = 1f + v / 100f, presetName = "Custom") } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onUpdateGrade { it.copy(saturation = 1f, presetName = "Custom") }
                    onCommitContinuousEdit()
                }
            )
        }

        2 -> { // HSL (8 swatches + Rainbow Hue, Sat, Lum gradient tracks matching screenshot 2 right)
            var selectedBandIdx by remember { mutableIntStateOf(0) }
            val bands = grade.normalizedBands()
            val band = bands[selectedBandIdx]
            val bandSwatchColor = Color(HslBandShift.swatchHexes[selectedBandIdx])

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HslBandShift.swatchHexes.forEachIndexed { idx, hex ->
                    val isSelected = idx == selectedBandIdx
                    val isModified = !bands[idx].isNeutral
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (isSelected) Modifier.border(2.dp, Color.White, RoundedCornerShape(8.dp))
                                else if (isModified) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                                else Modifier
                            )
                            .clickable { selectedBandIdx = idx }
                            .padding(3.dp)
                            .testTag("hsl_swatch_${idx}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(hex))
                        )
                    }
                }
            }

            fun updateCurrentBand(transform: (HslBandShift) -> HslBandShift) {
                onUpdateGrade { g ->
                    val nextBands = g.normalizedBands().toMutableList()
                    nextBands[selectedBandIdx] = transform(nextBands[selectedBandIdx])
                    g.copy(hslBands = nextBands, presetName = "Custom")
                }
            }

            KrypticSheetSlider(
                label = "Hue · ${HslBandShift.bandNames[selectedBandIdx]}",
                valueText = String.format(Locale.US, "%d", (band.hue * 100f).roundToInt()),
                value = band.hue * 100f,
                range = -100f..100f,
                isCenterZero = true,
                trackGradient = Brush.horizontalGradient(
                    listOf(
                        Color(0xFFFF00E6L),
                        Color(0xFFFF2424L),
                        Color(0xFFFF8200L),
                        Color(0xFFFFEA00L),
                        Color(0xFF00FA32L),
                        Color(0xFF00F6FFL),
                        Color(0xFF1432FFL),
                        Color(0xFFFF00E6L)
                    )
                ),
                onValueChange = { v -> updateCurrentBand { it.copy(hue = v / 100f) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    updateCurrentBand { it.copy(hue = 0f) }
                    onCommitContinuousEdit()
                }
            )
            KrypticSheetSlider(
                label = "Saturation",
                valueText = String.format(Locale.US, "%d", (band.saturation * 100f).roundToInt()),
                value = band.saturation * 100f,
                range = -100f..100f,
                isCenterZero = true,
                trackGradient = Brush.horizontalGradient(listOf(Color(0xFF6B6B72L), bandSwatchColor)),
                onValueChange = { v -> updateCurrentBand { it.copy(saturation = v / 100f) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    updateCurrentBand { it.copy(saturation = 0f) }
                    onCommitContinuousEdit()
                }
            )
            KrypticSheetSlider(
                label = "Luminance",
                valueText = String.format(Locale.US, "%d", (band.luminance * 100f).roundToInt()),
                value = band.luminance * 100f,
                range = -100f..100f,
                isCenterZero = true,
                trackGradient = Brush.horizontalGradient(listOf(Color(0xFF0B0B0EL), Color.White)),
                onValueChange = { v -> updateCurrentBand { it.copy(luminance = v / 100f) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    updateCurrentBand { it.copy(luminance = 0f) }
                    onCommitContinuousEdit()
                }
            )
        }

        3 -> { // Detail
            KrypticSheetSlider(
                label = "Clarity & Sharpen",
                valueText = String.format(Locale.US, "%d", (grade.sharpen * 100f).roundToInt()),
                value = grade.sharpen * 100f,
                range = 0f..100f,
                isCenterZero = false,
                onValueChange = { v -> onUpdateGrade { it.copy(sharpen = v / 100f, presetName = "Custom") } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onUpdateGrade { it.copy(sharpen = 0f, presetName = "Custom") }
                    onCommitContinuousEdit()
                }
            )
            KrypticSheetSlider(
                label = "Vignette",
                valueText = String.format(Locale.US, "%d", (grade.vignette * 100f).roundToInt()),
                value = grade.vignette * 100f,
                range = 0f..100f,
                isCenterZero = false,
                onValueChange = { v -> onUpdateGrade { it.copy(vignette = v / 100f, presetName = "Custom") } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onUpdateGrade { it.copy(vignette = 0f, presetName = "Custom") }
                    onCommitContinuousEdit()
                }
            )
            SheetPillButton(
                label = "Reset All Adjustments",
                icon = Icons.Rounded.Refresh,
                selected = false,
                onClick = { onApplyPreset(EditorColorGrade()) }
            )
        }

        else -> { // Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EditorColorPresets.all.forEach { preset ->
                    SheetPillButton(
                        label = preset.presetName,
                        selected = grade.presetName == preset.presetName,
                        onClick = { onApplyPreset(preset) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedEditContent(
    subTab: Int,
    clip: EditorClip,
    isReversing: Boolean,
    onTrimActive: (Long, Long) -> Unit,
    onResetClipTrim: () -> Unit,
    onSetImageDuration: (Long, Boolean) -> Unit,
    onSetSpeed: (Float, Boolean) -> Unit,
    onToggleReverse: () -> Unit,
    onSetFades: (Long, Long) -> Unit,
    onCommitContinuousEdit: () -> Unit
) {
    if (clip.isImage) {
        when (subTab) {
            0 -> KrypticSheetSlider(
                label = "Photo Duration",
                valueText = String.format(Locale.US, "%.1fs", clip.effectiveDurationMs / 1000f),
                value = clip.effectiveDurationMs.toFloat(),
                range = 500f..EditorClip.MAX_IMAGE_DURATION_MS.toFloat(),
                isCenterZero = false,
                onValueChange = { onSetImageDuration(it.roundToLong(), false) },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = { onSetImageDuration(4_000L, true) }
            )

            else -> ExpandedFadeSliders(
                fadeInMs = clip.fadeInMs,
                fadeOutMs = clip.fadeOutMs,
                maxDurationMs = clip.effectiveDurationMs,
                onSetFades = onSetFades,
                onCommitContinuousEdit = onCommitContinuousEdit
            )
        }
        return
    }

    when (subTab) {
        0 -> { // Trim
            val maxTrimIn = (clip.trimEndMs - 250L).coerceAtLeast(1L).toFloat()
            KrypticSheetSlider(
                label = "Trim In",
                valueText = formatTimecode(clip.trimStartMs),
                value = clip.trimStartMs.toFloat(),
                range = 0f..maxTrimIn,
                isCenterZero = false,
                onValueChange = { onTrimActive(it.roundToLong(), clip.trimEndMs) },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onTrimActive(0L, clip.trimEndMs)
                    onCommitContinuousEdit()
                }
            )
            val minTrimOut = (clip.trimStartMs + 250L).toFloat()
            val maxTrimOut = clip.sourceDurationMs.coerceAtLeast(clip.trimStartMs + 300L).toFloat()
            KrypticSheetSlider(
                label = "Trim Out",
                valueText = formatTimecode(clip.trimEndMs),
                value = clip.trimEndMs.toFloat(),
                range = minTrimOut..maxTrimOut,
                isCenterZero = false,
                onValueChange = { onTrimActive(clip.trimStartMs, it.roundToLong()) },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onTrimActive(clip.trimStartMs, clip.sourceDurationMs)
                    onCommitContinuousEdit()
                }
            )
            if (clip.trimStartMs > 0L || clip.trimEndMs < clip.sourceDurationMs) {
                SheetPillButton(label = "Reset Trim", icon = Icons.Rounded.Refresh, selected = false, onClick = onResetClipTrim)
            }
        }

        1 -> { // Speed + Reverse
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(0.5f, 0.75f, 1f, 1.5f, 2f, 3f).forEach { spd ->
                    SheetPillButton(
                        label = String.format(Locale.US, "%.2gx", spd),
                        selected = abs(clip.speed - spd) < 0.02f,
                        onClick = { onSetSpeed(spd, true) }
                    )
                }
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isReversing, onClick = onToggleReverse)
                        .testTag("editor_sheet_reverse"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = if (clip.isReversed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = CircleShape,
                        modifier = Modifier.height(36.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isReversing) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.8.dp, color = MaterialTheme.colorScheme.primary)
                            } else {
                                Icon(Icons.Rounded.FastRewind, contentDescription = "Reverse", tint = if (clip.isReversed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(15.dp))
                            }
                            Text(
                                text = when {
                                    isReversing -> "Reversing…"
                                    clip.isReversed -> "Reversed ✓"
                                    else -> "Reverse"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (clip.isReversed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            KrypticSheetSlider(
                label = "Playback Speed",
                valueText = String.format(Locale.US, "%.2fx", clip.speed),
                value = clip.speed,
                range = 0.25f..4f,
                isCenterZero = true,
                zeroPoint = 1f,
                onValueChange = { onSetSpeed(it, false) },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = { onSetSpeed(1f, true) }
            )
        }

        else -> ExpandedFadeSliders(
            fadeInMs = clip.fadeInMs,
            fadeOutMs = clip.fadeOutMs,
            maxDurationMs = clip.effectiveDurationMs,
            onSetFades = onSetFades,
            onCommitContinuousEdit = onCommitContinuousEdit
        )
    }
}

@Composable
private fun ExpandedTransformContent(
    subTab: Int,
    clip: EditorClip,
    onUpdateTransform: (Boolean, (EditorClip) -> EditorClip) -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onSetOpacity: (Float) -> Unit,
    onCommitContinuousEdit: () -> Unit
) {
    when (subTab) {
        0 -> { // Position
            KrypticSheetSlider(
                label = "Horizontal Position (X)",
                valueText = String.format(Locale.US, "%+d%%", (clip.offsetXFraction * 100f).roundToInt()),
                value = clip.offsetXFraction,
                range = -1f..1f,
                isCenterZero = true,
                zeroPoint = 0f,
                onValueChange = { v -> onUpdateTransform(false) { it.copy(offsetXFraction = v) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = { onUpdateTransform(true) { it.copy(offsetXFraction = 0f) } }
            )
            KrypticSheetSlider(
                label = "Vertical Position (Y)",
                valueText = String.format(Locale.US, "%+d%%", (clip.offsetYFraction * 100f).roundToInt()),
                value = clip.offsetYFraction,
                range = -1f..1f,
                isCenterZero = true,
                zeroPoint = 0f,
                onValueChange = { v -> onUpdateTransform(false) { it.copy(offsetYFraction = v) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = { onUpdateTransform(true) { it.copy(offsetYFraction = 0f) } }
            )
        }

        1 -> { // Scale & Angle
            KrypticSheetSlider(
                label = "Scale",
                valueText = String.format(Locale.US, "%.2fx", clip.scale),
                value = clip.scale,
                range = 0.20f..4.0f,
                isCenterZero = true,
                zeroPoint = 1f,
                onValueChange = { v -> onUpdateTransform(false) { it.copy(scale = v) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = { onUpdateTransform(true) { it.copy(scale = 1f) } }
            )
            KrypticSheetSlider(
                label = "Rotation Angle",
                valueText = String.format(Locale.US, "%+.1f°", clip.freeRotationDeg),
                value = clip.freeRotationDeg,
                range = -180f..180f,
                isCenterZero = true,
                zeroPoint = 0f,
                onValueChange = { v -> onUpdateTransform(false) { it.copy(freeRotationDeg = v) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = { onUpdateTransform(true) { it.copy(freeRotationDeg = 0f) } }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetPillButton(label = "Rotate ${clip.rotationDeg}°", icon = Icons.Rounded.Rotate90DegreesCw, selected = clip.rotationDeg != 0, onClick = onRotate90, testTag = "editor_rotate")
                SheetPillButton(label = if (clip.flipH) "Flip H ✓" else "Flip H", icon = Icons.Rounded.Flip, selected = clip.flipH, onClick = onFlipH, testTag = "editor_flip_h")
                SheetPillButton(label = if (clip.flipV) "Flip V ✓" else "Flip V", icon = Icons.Rounded.Flip, selected = clip.flipV, onClick = onFlipV, testTag = "editor_flip_v")
            }
        }

        else -> { // Opacity only (Canvas aspect ratio lives exclusively in Top Bar Project Settings)
            KrypticSheetSlider(
                label = "Opacity",
                valueText = "${(clip.opacity * 100f).roundToInt()}%",
                value = clip.opacity,
                range = 0.15f..1f,
                isCenterZero = false,
                onValueChange = onSetOpacity,
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = {
                    onSetOpacity(1f)
                    onCommitContinuousEdit()
                }
            )
        }
    }
}

@Composable
private fun ExpandedTextContent(
    subTab: Int,
    project: EditorProject,
    activeText: EditorTextOverlay,
    onEditTextRequest: () -> Unit,
    onUpdateText: (String, Boolean, (EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onResetTransform: () -> Unit,
    onCommitContinuousEdit: () -> Unit
) {
    when (subTab) {
        0 -> { // Free Transform (Pos X, Pos Y, Scale, Angle, Font Size)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetPillButton(label = "Edit Text", icon = Icons.Rounded.Edit, selected = false, onClick = onEditTextRequest)
                if (!activeText.isTransformDefault) {
                    SheetPillButton(label = "Reset Transform", icon = Icons.Rounded.Refresh, selected = false, onClick = onResetTransform)
                }
            }
            KrypticSheetSlider(
                label = "Horizontal Position (X)",
                valueText = "${(activeText.normalizedX * 100f).roundToInt()}%",
                value = activeText.normalizedX,
                range = 0.08f..0.92f,
                isCenterZero = true,
                zeroPoint = 0.5f,
                onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(normalizedX = v) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = { onUpdateText(activeText.id, true) { it.copy(normalizedX = 0.5f) } }
            )
            KrypticSheetSlider(
                label = "Vertical Position (Y)",
                valueText = "${(activeText.normalizedY * 100f).roundToInt()}%",
                value = activeText.normalizedY,
                range = 0.08f..0.92f,
                isCenterZero = true,
                zeroPoint = 0.5f,
                onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(normalizedY = v) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = { onUpdateText(activeText.id, true) { it.copy(normalizedY = 0.78f) } }
            )
            KrypticSheetSlider(
                label = "Scale",
                valueText = String.format(Locale.US, "%.2fx", activeText.scale),
                value = activeText.scale,
                range = 0.4f..3.0f,
                isCenterZero = true,
                zeroPoint = 1f,
                onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(scale = v) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = { onUpdateText(activeText.id, true) { it.copy(scale = 1f) } }
            )
            KrypticSheetSlider(
                label = "Rotation Angle",
                valueText = String.format(Locale.US, "%+.0f°", activeText.rotationDeg),
                value = activeText.rotationDeg,
                range = -180f..180f,
                isCenterZero = true,
                zeroPoint = 0f,
                onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(rotationDeg = v) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = { onUpdateText(activeText.id, true) { it.copy(rotationDeg = 0f) } }
            )
            KrypticSheetSlider(
                label = "Base Font Size",
                valueText = "${activeText.fontSizeSp.roundToInt()}sp",
                value = activeText.fontSizeSp,
                range = 10f..64f,
                isCenterZero = false,
                onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(fontSizeSp = v) } },
                onValueChangeFinished = onCommitContinuousEdit,
                onReset = { onUpdateText(activeText.id, true) { it.copy(fontSizeSp = 22f) } }
            )
        }

        1 -> { // Timing
            val totalDur = maxOf(project.totalDurationMs, activeText.endMs, 4000L)
            val minSpan = 250L
            val safeEnd = activeText.endMs.coerceIn(minSpan, totalDur)
            val safeStart = activeText.startMs.coerceIn(0L, (safeEnd - minSpan).coerceAtLeast(0L))
            val startRangeEnd = (safeEnd - minSpan).coerceAtLeast(1L).toFloat()
            val endRangeStart = (safeStart + minSpan).coerceAtMost(totalDur).toFloat()
            val endRangeEnd = totalDur.toFloat().coerceAtLeast(endRangeStart + 1f)

            KrypticSheetSlider(
                label = "Start Time",
                valueText = formatTimecode(safeStart),
                value = safeStart.toFloat(),
                range = 0f..startRangeEnd,
                isCenterZero = false,
                onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(startMs = v.roundToLong()) } },
                onValueChangeFinished = onCommitContinuousEdit
            )
            KrypticSheetSlider(
                label = "End Time",
                valueText = formatTimecode(safeEnd),
                value = safeEnd.toFloat(),
                range = endRangeStart..endRangeEnd,
                isCenterZero = false,
                onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(endMs = v.roundToLong()) } },
                onValueChangeFinished = onCommitContinuousEdit
            )
        }

        4 -> { // Fonts (206 bundled Google Fonts)
            KrypticFontPicker(
                selectedFontKey = activeText.fontKey,
                onSelectFont = { key ->
                    onUpdateText(activeText.id, true) { it.copy(fontKey = key) }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        2 -> { // Full-spectrum Colors for both Text and Background Pill
            KrypticFullSpectrumColorPicker(
                label = "Text Color",
                colorHex = activeText.colorHex,
                presetHexes = listOf(0xFFFFFFFFL, 0xFFFDA811L, 0xFF56D4C2L, 0xFFFF6B57L, 0xFF101012L, 0xFFFFE564L),
                showAlphaSlider = false,
                onColorChange = { hex, rec -> onUpdateText(activeText.id, rec) { it.copy(colorHex = hex) } },
                onCommit = onCommitContinuousEdit
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
            SheetPillButton(
                label = if (activeText.hasBackgroundPill) "Background Pill ON" else "Background Pill OFF",
                selected = activeText.hasBackgroundPill,
                onClick = { onUpdateText(activeText.id, true) { it.copy(hasBackgroundPill = !it.hasBackgroundPill) } }
            )
            if (activeText.hasBackgroundPill) {
                KrypticFullSpectrumColorPicker(
                    label = "Background Pill Color",
                    colorHex = activeText.pillColorHex,
                    presetHexes = listOf(0xFF08080AL, 0xFF141820L, 0xFFFFFFFFL, 0xFFFDA811L, 0xFF0F3D37L, 0xFF4A1818L, 0xFF2B1B3DL),
                    showAlphaSlider = true,
                    alphaValue = activeText.pillOpacity,
                    onAlphaChange = { a -> onUpdateText(activeText.id, false) { it.copy(pillOpacity = a) } },
                    onColorChange = { hex, rec -> onUpdateText(activeText.id, rec) { it.copy(pillColorHex = hex) } },
                    onCommit = onCommitContinuousEdit
                )
            }
        }

        else -> { // Pill Style
            SheetPillButton(
                label = if (activeText.hasBackgroundPill) "Background Pill Enabled" else "Enable Background Pill",
                selected = activeText.hasBackgroundPill,
                onClick = { onUpdateText(activeText.id, true) { it.copy(hasBackgroundPill = !it.hasBackgroundPill) } }
            )
            if (activeText.hasBackgroundPill) {
                KrypticSheetSlider(
                    label = "Pill Opacity",
                    valueText = "${(activeText.pillOpacity * 100f).roundToInt()}%",
                    value = activeText.pillOpacity,
                    range = 0f..1f,
                    isCenterZero = false,
                    onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(pillOpacity = v) } },
                    onValueChangeFinished = onCommitContinuousEdit,
                    onReset = { onUpdateText(activeText.id, true) { it.copy(pillOpacity = 0.75f) } }
                )
                KrypticSheetSlider(
                    label = "Corner Radius",
                    valueText = "${(activeText.pillCornerRadiusFactor * 100f).roundToInt()}%",
                    value = activeText.pillCornerRadiusFactor,
                    range = 0f..1f,
                    isCenterZero = false,
                    onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(pillCornerRadiusFactor = v) } },
                    onValueChangeFinished = onCommitContinuousEdit,
                    onReset = { onUpdateText(activeText.id, true) { it.copy(pillCornerRadiusFactor = 0.36f) } }
                )
                KrypticSheetSlider(
                    label = "Horizontal Padding",
                    valueText = String.format(Locale.US, "%.2fx", activeText.pillPaddingHFactor),
                    value = activeText.pillPaddingHFactor,
                    range = 0.1f..1.6f,
                    isCenterZero = false,
                    onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(pillPaddingHFactor = v) } },
                    onValueChangeFinished = onCommitContinuousEdit,
                    onReset = { onUpdateText(activeText.id, true) { it.copy(pillPaddingHFactor = 0.55f) } }
                )
                KrypticSheetSlider(
                    label = "Vertical Padding",
                    valueText = String.format(Locale.US, "%.2fx", activeText.pillPaddingVFactor),
                    value = activeText.pillPaddingVFactor,
                    range = 0.05f..1.0f,
                    isCenterZero = false,
                    onValueChange = { v -> onUpdateText(activeText.id, false) { it.copy(pillPaddingVFactor = v) } },
                    onValueChangeFinished = onCommitContinuousEdit,
                    onReset = { onUpdateText(activeText.id, true) { it.copy(pillPaddingVFactor = 0.28f) } }
                )
            }
        }
    }
}

@Composable
private fun ExpandedAudioContent(
    subTab: Int,
    project: EditorProject,
    audio: EditorAudioTrack,
    onToggleMute: () -> Unit,
    onTrimAudioClip: (String, Long, Long) -> Unit,
    onUpdateAudioTrack: (String, Boolean, (EditorAudioTrack) -> EditorAudioTrack) -> Unit,
    onCommitContinuousEdit: () -> Unit
) {
    val totalDur = maxOf(project.totalDurationMs, audio.timelineEndMs, 4000L)
    when (subTab) {
        0 -> { // Level
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleMute) {
                    Icon(
                        imageVector = if (audio.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Mute audio track",
                        tint = if (audio.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                    )
                }
                KrypticSheetSlider(
                    label = "Track Volume",
                    valueText = if (audio.muted) "Muted" else "${(audio.volume * 100f).roundToInt()}%",
                    value = if (audio.muted) 0f else audio.volume,
                    range = 0f..1.5f,
                    isCenterZero = false,
                    onValueChange = { v -> onUpdateAudioTrack(audio.id, false) { it.copy(volume = v, muted = v <= 0.001f) } },
                    onValueChangeFinished = onCommitContinuousEdit,
                    onReset = { onUpdateAudioTrack(audio.id, true) { it.copy(volume = 1f, muted = false) } },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        1 -> { // Trim
            KrypticSheetSlider(
                label = "Audio Trim In",
                valueText = formatTimecode(audio.trimStartMs),
                value = audio.trimStartMs.toFloat(),
                range = 0f..(audio.trimEndMs - 250L).coerceAtLeast(1L).toFloat(),
                isCenterZero = false,
                onValueChange = { v -> onTrimAudioClip(audio.id, v.roundToLong(), audio.trimEndMs) },
                onValueChangeFinished = onCommitContinuousEdit
            )
            KrypticSheetSlider(
                label = "Audio Trim Out",
                valueText = formatTimecode(audio.trimEndMs),
                value = audio.trimEndMs.toFloat(),
                range = (audio.trimStartMs + 250L).toFloat()..audio.durationMs.toFloat(),
                isCenterZero = false,
                onValueChange = { v -> onTrimAudioClip(audio.id, audio.trimStartMs, v.roundToLong()) },
                onValueChangeFinished = onCommitContinuousEdit
            )
        }

        2 -> { // Position
            KrypticSheetSlider(
                label = "Timeline Start Offset",
                valueText = formatTimecode(audio.startOffsetMs),
                value = audio.startOffsetMs.toFloat(),
                range = 0f..totalDur.toFloat(),
                isCenterZero = false,
                onValueChange = { v -> onUpdateAudioTrack(audio.id, false) { it.copy(startOffsetMs = v.roundToLong()) } },
                onValueChangeFinished = onCommitContinuousEdit
            )
        }

        else -> { // Fades
            val maxFadeSec = (audio.trimmedDurationMs / 2000f).coerceAtLeast(0.5f)
            KrypticSheetSlider(
                label = "Fade In",
                valueText = String.format(Locale.US, "%.1fs", audio.fadeInMs / 1000f),
                value = (audio.fadeInMs / 1000f).coerceIn(0f, maxFadeSec),
                range = 0f..maxFadeSec,
                isCenterZero = false,
                onValueChange = { v -> onUpdateAudioTrack(audio.id, false) { it.copy(fadeInMs = (v * 1000f).roundToLong()) } },
                onValueChangeFinished = onCommitContinuousEdit
            )
            KrypticSheetSlider(
                label = "Fade Out",
                valueText = String.format(Locale.US, "%.1fs", audio.fadeOutMs / 1000f),
                value = (audio.fadeOutMs / 1000f).coerceIn(0f, maxFadeSec),
                range = 0f..maxFadeSec,
                isCenterZero = false,
                onValueChange = { v -> onUpdateAudioTrack(audio.id, false) { it.copy(fadeOutMs = (v * 1000f).roundToLong()) } },
                onValueChangeFinished = onCommitContinuousEdit
            )
        }
    }
}

@Composable
private fun ExpandedFadeSliders(
    fadeInMs: Long,
    fadeOutMs: Long,
    maxDurationMs: Long,
    onSetFades: (Long, Long) -> Unit,
    onCommitContinuousEdit: () -> Unit
) {
    val maxFadeSec = (maxDurationMs / 2000f).coerceAtLeast(0.5f)
    KrypticSheetSlider(
        label = "Fade In",
        valueText = String.format(Locale.US, "%.1fs", fadeInMs / 1000f),
        value = (fadeInMs / 1000f).coerceIn(0f, maxFadeSec),
        range = 0f..maxFadeSec,
        isCenterZero = false,
        onValueChange = { v -> onSetFades((v * 1000f).roundToLong(), fadeOutMs) },
        onValueChangeFinished = onCommitContinuousEdit,
        onReset = {
            onSetFades(0L, fadeOutMs)
            onCommitContinuousEdit()
        }
    )
    KrypticSheetSlider(
        label = "Fade Out",
        valueText = String.format(Locale.US, "%.1fs", fadeOutMs / 1000f),
        value = (fadeOutMs / 1000f).coerceIn(0f, maxFadeSec),
        range = 0f..maxFadeSec,
        isCenterZero = false,
        onValueChange = { v -> onSetFades(fadeInMs, (v * 1000f).roundToLong()) },
        onValueChangeFinished = onCommitContinuousEdit,
        onReset = {
            onSetFades(fadeInMs, 0L)
            onCommitContinuousEdit()
        }
    )
}

@Composable
private fun ExpandedClipActionStrip(
    clip: EditorClip,
    isReversing: Boolean,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleReverse: () -> Unit,
    onUnlink: () -> Unit,
    onNudge: (Long) -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SheetPillButton("Split", Icons.Rounded.ContentCut, false, onSplit, testTag = "editor_split_button")
        SheetPillButton("Copy", Icons.Rounded.ContentCopy, false, onDuplicate, testTag = "editor_duplicate_button")
        if (!clip.isImage) {
            SheetPillButton(
                label = when {
                    isReversing -> "Reversing…"
                    clip.isReversed -> "Reversed ✓"
                    else -> "Reverse"
                },
                icon = Icons.Rounded.FastRewind,
                selected = clip.isReversed,
                onClick = { if (!isReversing) onToggleReverse() },
                testTag = "editor_reverse_button"
            )
        }
        if (clip.linkGroupId != null) {
            SheetPillButton("Unlink", Icons.Rounded.LinkOff, false, onUnlink, testTag = "editor_unlink_clip")
        }
        SheetPillButton("-0.1s", Icons.AutoMirrored.Rounded.ArrowBack, false, { onNudge(-100L) }, testTag = "editor_move_left")
        SheetPillButton("+0.1s", Icons.AutoMirrored.Rounded.ArrowForward, false, { onNudge(100L) }, testTag = "editor_move_right")
        SheetPillButton(
            label = "Delete",
            icon = Icons.Rounded.Delete,
            selected = false,
            onClick = onDelete,
            contentColor = MaterialTheme.colorScheme.error,
            testTag = "editor_delete_clip"
        )
    }
}

@Composable
private fun ExpandedTextActionStrip(
    onEditText: () -> Unit,
    onAddNew: () -> Unit,
    onPickSrt: () -> Unit,
    onDuplicate: () -> Unit,
    onNudge: (Long) -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SheetPillButton("Edit Text", Icons.Rounded.Edit, false, onEditText, testTag = "editor_edit_text_button")
        SheetPillButton("Copy", Icons.Rounded.ContentCopy, false, onDuplicate, testTag = "editor_duplicate_text")
        SheetPillButton("-0.1s", Icons.AutoMirrored.Rounded.ArrowBack, false, { onNudge(-100L) }, testTag = "editor_text_nudge_left")
        SheetPillButton("+0.1s", Icons.AutoMirrored.Rounded.ArrowForward, false, { onNudge(100L) }, testTag = "editor_text_nudge_right")
        SheetPillButton("Add Text", Icons.Rounded.Add, false, onAddNew, testTag = "editor_add_text_button")
        SheetPillButton("Import SRT", Icons.Rounded.Subtitles, false, onPickSrt, testTag = "editor_import_srt_button")
        SheetPillButton(
            label = "Delete",
            icon = Icons.Rounded.Delete,
            selected = false,
            onClick = onDelete,
            contentColor = MaterialTheme.colorScheme.error,
            testTag = "editor_delete_text"
        )
    }
}

@Composable
private fun ExpandedAudioActionStrip(
    audio: EditorAudioTrack,
    onPickAudioTrack: () -> Unit,
    onUnlink: () -> Unit,
    onDuplicate: () -> Unit,
    onNudge: (Long) -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SheetPillButton("Import", Icons.Rounded.Add, false, onPickAudioTrack, testTag = "editor_add_audio_button")
        SheetPillButton("Copy", Icons.Rounded.ContentCopy, false, onDuplicate, testTag = "editor_duplicate_audio")
        if (audio.linkGroupId != null) {
            SheetPillButton("Unlink", Icons.Rounded.LinkOff, false, onUnlink, testTag = "editor_unlink_audio")
        }
        SheetPillButton("-0.1s", Icons.AutoMirrored.Rounded.ArrowBack, false, { onNudge(-100L) }, testTag = "editor_audio_nudge_left")
        SheetPillButton("+0.1s", Icons.AutoMirrored.Rounded.ArrowForward, false, { onNudge(100L) }, testTag = "editor_audio_nudge_right")
        SheetPillButton(
            label = "Delete",
            icon = Icons.Rounded.Delete,
            selected = false,
            onClick = onDelete,
            contentColor = MaterialTheme.colorScheme.error,
            testTag = "editor_delete_audio"
        )
    }
}

@Composable
private fun ExpandedTextBrowser(
    project: EditorProject,
    onAddTextRequest: () -> Unit,
    onPickSrt: () -> Unit,
    onSelectText: (String?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SheetPillButton("Add Text", Icons.Rounded.Add, true, onAddTextRequest, testTag = "editor_add_text_button")
        SheetPillButton("Import SRT", Icons.Rounded.Subtitles, false, onPickSrt, testTag = "editor_import_srt_button")
    }
    if (project.textOverlays.isEmpty()) {
        Text(
            text = "No text overlays yet. Adding text or importing an SRT file will create a text track on the timeline.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Text(
            text = "Existing text & subtitles:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            project.textOverlays.forEach { ov ->
                SheetPillButton(
                    label = ov.text.take(18),
                    icon = Icons.Rounded.Title,
                    selected = false,
                    onClick = { onSelectText(ov.id) }
                )
            }
        }
    }
}

@Composable
private fun ExpandedAudioBrowser(
    project: EditorProject,
    onPickAudioTrack: () -> Unit,
    onSelectAudioClip: (String?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SheetPillButton("Import Audio", Icons.Rounded.Add, true, onPickAudioTrack, testTag = "editor_add_audio_button")
    }
    if (project.audioTracks.isEmpty()) {
        Text(
            text = "No separate audio clips yet. Import a music track or voiceover to layer it on the timeline.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Text(
            text = "Audio clips on timeline:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            project.audioTracks.forEach { tr ->
                SheetPillButton(
                    label = tr.displayName.take(18),
                    icon = Icons.Rounded.GraphicEq,
                    selected = false,
                    onClick = { onSelectAudioClip(tr.id) }
                )
            }
        }
    }
}

@Composable
private fun SheetSelectionPrompt(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SheetPillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    selected: Boolean,
    onClick: () -> Unit,
    contentColor: Color? = null,
    testTag: String? = null
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = contentColor ?: if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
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
            modifier = Modifier.height(36.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Custom dark studio slider matching Screenshot 2:
 * - Label on left, tabular value on right (tap value to reset if [onReset] is provided)
 * - Slim track with either solid amber fill (center-zero or start-to-thumb) or custom gradient brush
 * - Solid white 16.dp circular thumb + full 48.dp minimum vertical touch zone
 */
@Composable
fun KrypticSheetSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    isCenterZero: Boolean,
    zeroPoint: Float = 0f,
    trackGradient: Brush? = null,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    onReset: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val minV = range.start
    val maxV = range.endInclusive.coerceAtLeast(minV + 0.001f)
    val span = (maxV - minV).coerceAtLeast(0.001f)
    val frac = ((value - minV) / span).coerceIn(0f, 1f)
    val zeroFrac = ((zeroPoint - minV) / span).coerceIn(0f, 1f)

    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val accent = MaterialTheme.colorScheme.primary
    val trackMuted = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val valueColor = if (abs(value - zeroPoint) > span * 0.01f && isCenterZero) accent else MaterialTheme.colorScheme.onSurface

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                color = labelColor
            )
            Box(
                modifier = Modifier
                    .then(
                        if (onReset != null) Modifier.clickable(onClick = onReset) else Modifier
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Text(
                    text = valueText,
                    style = KrypticMonoStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                    color = valueColor
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .minimumInteractiveComponentSize()
                .pointerInput(minV, maxV) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val padPx = 10.dp.toPx()
                        val usableW = (size.width - padPx * 2f).coerceAtLeast(1f)
                        fun dispatchX(x: Float) {
                            val u = ((x - padPx) / usableW).coerceIn(0f, 1f)
                            latestOnChange(minV + u * span)
                        }

                        var totalDx = 0f
                        var totalDy = 0f
                        var lockedHorizontal = false
                        var yieldedToScroll = false
                        var lifted = false

                        // Wait past touchSlop before claiming gesture so vertical drags scroll the sheet
                        while (true) {
                            val event = awaitPointerEvent()
                            val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (ch == null || !ch.pressed) {
                                lifted = true
                                break
                            }
                            val step = ch.position - ch.previousPosition
                            totalDx += step.x
                            totalDy += step.y
                            if (abs(totalDx) >= touchSlop || abs(totalDy) >= touchSlop) {
                                if (abs(totalDy) > abs(totalDx) * 1.1f) {
                                    yieldedToScroll = true
                                } else {
                                    lockedHorizontal = true
                                    ch.consume()
                                    dispatchX(ch.position.x)
                                }
                                break
                            }
                        }

                        if (yieldedToScroll) return@awaitEachGesture

                        if (lifted) {
                            // Clean quick tap directly sets slider position
                            dispatchX(down.position.x)
                            latestOnFinished?.invoke()
                            return@awaitEachGesture
                        }

                        if (lockedHorizontal) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                if (ch == null || !ch.pressed) {
                                    latestOnFinished?.invoke()
                                    break
                                }
                                ch.consume()
                                dispatchX(ch.position.x)
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pad = 10.dp.toPx()
                val trackW = (size.width - pad * 2f).coerceAtLeast(1f)
                val cy = size.height / 2f
                val trackH = 3.5.dp.toPx()
                val topY = cy - trackH / 2f
                val thumbX = pad + frac * trackW

                if (trackGradient != null) {
                    drawRoundRect(
                        brush = trackGradient,
                        topLeft = Offset(pad, topY),
                        size = Size(trackW, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                } else {
                    drawRoundRect(
                        color = trackMuted,
                        topLeft = Offset(pad, topY),
                        size = Size(trackW, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                    if (isCenterZero) {
                        val zeroX = pad + zeroFrac * trackW
                        drawLine(
                            color = Color.White.copy(alpha = 0.38f),
                            start = Offset(zeroX, cy - 5.dp.toPx()),
                            end = Offset(zeroX, cy + 5.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx()
                        )
                        val startX = minOf(zeroX, thumbX)
                        val fillW = abs(thumbX - zeroX)
                        if (fillW > 1f) {
                            drawRoundRect(
                                color = accent,
                                topLeft = Offset(startX, topY),
                                size = Size(fillW, trackH),
                                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                            )
                        }
                    } else {
                        val fillW = (thumbX - pad).coerceAtLeast(0f)
                        if (fillW > 1f) {
                            drawRoundRect(
                                color = accent,
                                topLeft = Offset(pad, topY),
                                size = Size(fillW, trackH),
                                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                            )
                        }
                    }
                }

                // Crisp white circular thumb with subtle dark ring for contrast on bright tracks
                val thumbR = 8.dp.toPx()
                drawCircle(
                    color = Color.Black.copy(alpha = 0.35f),
                    radius = thumbR + 1.dp.toPx(),
                    center = Offset(thumbX, cy + 0.5.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = thumbR,
                    center = Offset(thumbX, cy)
                )
            }
        }
    }
}
