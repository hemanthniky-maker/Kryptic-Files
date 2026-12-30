package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.model.EditorProject
import com.example.model.EditorTextOverlay
import com.example.model.EditorTransitionType
import com.example.ui.theme.KrypticMonoStyle
import androidx.compose.ui.graphics.vector.ImageVector
import java.util.Locale
import kotlin.math.roundToLong

data class TimelineGapKey(
    val trackId: String,
    val startMs: Long,
    val endMs: Long
)

/**
 * Clickable empty gap strictly between two consecutive clips on a track.
 * Tapping selects the gap and opens a grey dashed bounding box + "Close gap" context menu.
 */
@Composable
fun TimelineGapOverlay(
    gapKey: TimelineGapKey,
    startDp: Dp,
    widthDp: Dp,
    isSelected: Boolean,
    isLocked: Boolean,
    onSelectGap: () -> Unit,
    onDismissGap: () -> Unit,
    onCloseGap: (rippleAllTracks: Boolean) -> Unit
) {
    val dashStroke = remember {
        Stroke(
            width = 3f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        )
    }
    val gapSecText = remember(gapKey) {
        val sec = (gapKey.endMs - gapKey.startMs).coerceAtLeast(0L) / 1000f
        String.format(Locale.US, "%.1fs", sec)
    }

    Box(
        modifier = Modifier
            .offset(x = startDp)
            .width(widthDp.coerceAtLeast(8.dp))
            .fillMaxHeight()
            .then(
                if (isSelected) {
                    Modifier.drawBehind {
                        drawRoundRect(
                            color = Color(0xFF9AA0A6).copy(alpha = 0.16f),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                        drawRoundRect(
                            color = Color(0xFFBDC1C6).copy(alpha = 0.9f),
                            cornerRadius = CornerRadius(12f, 12f),
                            style = dashStroke
                        )
                    }
                } else Modifier
            )
            .clickable(enabled = !isLocked) { onSelectGap() }
            .testTag("timeline_gap_${gapKey.trackId}_${gapKey.startMs}")
    ) {
        if (isSelected && widthDp >= 28.dp) {
            Surface(
                color = Color(0xFF202124).copy(alpha = 0.92f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = gapSecText,
                    style = KrypticMonoStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.SemiBold),
                    color = Color(0xFFE8EAED),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        DropdownMenu(
            expanded = isSelected,
            onDismissRequest = onDismissGap
        ) {
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.CloseFullscreen, contentDescription = null) },
                text = { Text("Close gap ($gapSecText)") },
                onClick = {
                    onDismissGap()
                    onCloseGap(false)
                }
            )
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.UnfoldLess, contentDescription = null) },
                text = { Text("Ripple all tracks") },
                onClick = {
                    onDismissGap()
                    onCloseGap(true)
                }
            )
        }
    }
}

/**
 * Diamond transition connector sitting directly on the seam between two flush video clips.
 * Tapping opens a compact floating transition picker pill anchored at the seam.
 */
@Composable
fun TimelineTransitionSeamConnector(
    clipId: String,
    seamCenterDp: Dp,
    currentType: EditorTransitionType,
    currentDurationMs: Long,
    isLocked: Boolean,
    primary: Color,
    onApplyTransition: (EditorTransitionType, Long, Boolean) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var draftDurationMs by remember(clipId, currentDurationMs) {
        mutableFloatStateOf(currentDurationMs.coerceIn(200L, 1_500L).toFloat())
    }
    val hasTransition = currentType != EditorTransitionType.NONE

    Box(
        modifier = Modifier
            .offset(x = seamCenterDp - 24.dp)
            .width(48.dp)
            .fillMaxHeight(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(enabled = !isLocked) { expanded = true }
                .testTag("timeline_transition_seam_$clipId"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .rotate(45f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        if (hasTransition) primary else Color(0xFF1F222A)
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (hasTransition) Color(0xFF1F1400) else Color(0xFF9AA0A6).copy(alpha = 0.85f),
                        shape = RoundedCornerShape(4.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = if (hasTransition) "Edit ${currentType.label} transition" else "Add transition",
                    tint = if (hasTransition) Color(0xFF1F1400) else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier
                        .rotate(-45f)
                        .size(10.dp)
                )
            }
        }

        if (expanded) {
            Popup(
                alignment = Alignment.TopCenter,
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .widthIn(min = 240.dp, max = 308.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .testTag("transition_picker_pill")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Transition",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = String.format(Locale.US, "%.1fs", draftDurationMs / 1000f),
                                style = KrypticMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                color = primary
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EditorTransitionType.entries.forEach { t ->
                                FilterChip(
                                    selected = currentType == t,
                                    onClick = {
                                        onApplyTransition(t, draftDurationMs.roundToLong(), false)
                                    },
                                    label = { Text(t.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = primary.copy(alpha = 0.22f),
                                        selectedLabelColor = primary
                                    )
                                )
                            }
                        }

                        if (currentType != EditorTransitionType.NONE) {
                            Slider(
                                value = draftDurationMs.coerceIn(200f, 1500f),
                                onValueChange = { draftDurationMs = it },
                                onValueChangeFinished = {
                                    onApplyTransition(currentType, draftDurationMs.roundToLong(), false)
                                },
                                valueRange = 200f..1500f,
                                colors = SliderDefaults.colors(
                                    thumbColor = primary,
                                    activeTrackColor = primary
                                )
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    onApplyTransition(currentType, draftDurationMs.roundToLong(), true)
                                    expanded = false
                                }
                            ) {
                                Text("Apply all", color = primary, fontSize = 12.sp)
                            }
                            TextButton(onClick = { expanded = false }) {
                                Text("Done", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Draws diagonal translucent fade-in / fade-out ramps directly over a clip,
 * plus optional top-corner drag handles when selected & wide enough OR when the Fades sheet is open.
 */
@Composable
fun TimelineFadeOverlayAndHandles(
    itemId: String,
    widthDp: Dp,
    durationMs: Long,
    fadeInMs: Long,
    fadeOutMs: Long,
    accentColor: Color,
    showHandles: Boolean,
    enlargeHandles: Boolean,
    pxPerMsProvider: () -> Float,
    onFadesChange: (Long, Long) -> Unit,
    onFadesCommit: () -> Unit
) {
    val latestFadeIn by rememberUpdatedState(fadeInMs)
    val latestFadeOut by rememberUpdatedState(fadeOutMs)
    val latestDuration by rememberUpdatedState(durationMs.coerceAtLeast(1L))
    val latestOnFadesChange by rememberUpdatedState(onFadesChange)
    val latestOnCommit by rememberUpdatedState(onFadesCommit)

    var draggingIn by remember(itemId) { mutableStateOf(false) }
    var draggingOut by remember(itemId) { mutableStateOf(false) }
    var dragAccumPx by remember(itemId) { mutableFloatStateOf(0f) }

    val safeDur = durationMs.coerceAtLeast(1L).toFloat()
    val inFrac = (fadeInMs / safeDur).coerceIn(0f, 0.5f)
    val outFrac = (fadeOutMs / safeDur).coerceIn(0f, 0.5f)

    Box(modifier = Modifier.fillMaxSize()) {
        // Always visualize existing fade curves on clip thumbnail/waveform
        if (inFrac > 0.004f || outFrac > 0.004f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (inFrac > 0.004f) {
                    val xEnd = w * inFrac
                    val ramp = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(xEnd, 0f)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(ramp, color = Color.Black.copy(alpha = 0.45f), style = Fill)
                    drawLine(
                        color = accentColor.copy(alpha = 0.95f),
                        start = Offset(0f, h),
                        end = Offset(xEnd, 0f),
                        strokeWidth = 2.dp.toPx()
                    )
                }
                if (outFrac > 0.004f) {
                    val xStart = w * (1f - outFrac)
                    val ramp = Path().apply {
                        moveTo(xStart, 0f)
                        lineTo(w, 0f)
                        lineTo(w, h)
                        close()
                    }
                    drawPath(ramp, color = Color.Black.copy(alpha = 0.45f), style = Fill)
                    drawLine(
                        color = accentColor.copy(alpha = 0.95f),
                        start = Offset(xStart, 0f),
                        end = Offset(w, h),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
        }

        // Live duration badge while dragging fade handles
        if (draggingIn || draggingOut) {
            val activeMs = if (draggingIn) fadeInMs else fadeOutMs
            Surface(
                color = Color.Black.copy(alpha = 0.85f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .align(if (draggingIn) Alignment.TopStart else Alignment.TopEnd)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%s %.1fs", if (draggingIn) "In" else "Out", activeMs / 1000f),
                    style = KrypticMonoStyle.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        if (showHandles) {
            val handleHitW = if (enlargeHandles) 36.dp else 30.dp
            val handleHitH = if (enlargeHandles) 28.dp else 24.dp
            val boxW = if (enlargeHandles) 26.dp else 22.dp
            val boxH = if (enlargeHandles) 18.dp else 16.dp
            val dotVisual = if (enlargeHandles) 9.dp else 7.dp
            val cornerGap = 4.dp
            val inOffsetX = (widthDp * inFrac).coerceIn(cornerGap, (widthDp * 0.5f - boxW / 2f).coerceAtLeast(cornerGap))
            val outOffsetX = (widthDp * outFrac).coerceIn(cornerGap, (widthDp * 0.5f - boxW / 2f).coerceAtLeast(cornerGap))

            // Top-left Fade In boxed handle (visually and physically separated from lower trim handle)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (inOffsetX - (handleHitW - boxW) / 2f).coerceAtLeast(0.dp), y = 0.dp)
                    .width(handleHitW)
                    .height(handleHitH)
                    .pointerInput(itemId) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                draggingIn = true
                                dragAccumPx = 0f
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragAccumPx += dragAmount
                                val pxMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val deltaMs = (dragAccumPx / pxMs).toLong()
                                if (kotlin.math.abs(deltaMs) >= 15L) {
                                    dragAccumPx = 0f
                                    val maxF = latestDuration / 2L
                                    val next = (latestFadeIn + deltaMs).coerceIn(0L, maxF)
                                    latestOnFadesChange(next, latestFadeOut)
                                }
                            },
                            onDragEnd = {
                                draggingIn = false
                                dragAccumPx = 0f
                                latestOnCommit()
                            },
                            onDragCancel = {
                                draggingIn = false
                                dragAccumPx = 0f
                                latestOnCommit()
                            }
                        )
                    }
                    .testTag("fade_in_handle_$itemId"),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .width(boxW)
                        .height(boxH)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (draggingIn) accentColor else Color.Black.copy(alpha = 0.78f))
                        .border(1.2.dp, accentColor, RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(dotVisual)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }

            // Top-right Fade Out boxed handle (visually and physically separated from lower trim handle)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = -(outOffsetX - (handleHitW - boxW) / 2f).coerceAtLeast(0.dp), y = 0.dp)
                    .width(handleHitW)
                    .height(handleHitH)
                    .pointerInput(itemId) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                draggingOut = true
                                dragAccumPx = 0f
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragAccumPx += dragAmount
                                val pxMs = pxPerMsProvider().coerceAtLeast(0.001f)
                                val deltaMs = (-dragAccumPx / pxMs).toLong()
                                if (kotlin.math.abs(deltaMs) >= 15L) {
                                    dragAccumPx = 0f
                                    val maxF = latestDuration / 2L
                                    val next = (latestFadeOut + deltaMs).coerceIn(0L, maxF)
                                    latestOnFadesChange(latestFadeIn, next)
                                }
                            },
                            onDragEnd = {
                                draggingOut = false
                                dragAccumPx = 0f
                                latestOnCommit()
                            },
                            onDragCancel = {
                                draggingOut = false
                                dragAccumPx = 0f
                                latestOnCommit()
                            }
                        )
                    }
                    .testTag("fade_out_handle_$itemId"),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .width(boxW)
                        .height(boxH)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (draggingOut) accentColor else Color.Black.copy(alpha = 0.78f))
                        .border(1.2.dp, accentColor, RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(dotVisual)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }
        }
    }
}

/**
 * Non-modal floating contextual action bar opened when long-pressing a timeline clip, audio, or text.
 * Does NOT use a modal Popup so tapping any other clip immediately adds it to multi-selection
 * (and automatically closes this bar once 2+ items are selected).
 */
@Composable
fun TimelineNonModalContextBar(
    project: EditorProject,
    targetKey: String,
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDismiss: () -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onDuplicateClip: (String) -> Unit,
    onUnlinkClip: (String) -> Unit,
    onToggleClipMute: (String) -> Unit,
    onResetClipTrim: (String) -> Unit,
    onDeleteClip: (String) -> Unit,
    onDuplicateAudio: (String) -> Unit,
    onUnlinkAudio: (String) -> Unit,
    onToggleAudioMute: (String) -> Unit,
    onResetAudioTrim: (String) -> Unit,
    onDeleteAudio: (String) -> Unit,
    onEditText: (EditorTextOverlay) -> Unit,
    onDuplicateText: (String) -> Unit,
    onToggleTextPill: (EditorTextOverlay) -> Unit,
    onDeleteText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val typePrefix = targetKey.substringBefore(':', "")
    val itemId = targetKey.substringAfter(':', "")
    val accent = when (typePrefix) {
        "audio" -> tertiary
        "text" -> secondary
        else -> primary
    }

    val videoClip = if (typePrefix == "video") project.clips.firstOrNull { it.id == itemId } else null
    val audioClip = if (typePrefix == "audio") project.audioTracks.firstOrNull { it.id == itemId } else null
    val textOv = if (typePrefix == "text") project.textOverlays.firstOrNull { it.id == itemId } else null
    if (videoClip == null && audioClip == null && textOv == null) return

    val locked = when {
        videoClip != null -> project.isTrackLocked(videoClip.trackId)
        audioClip != null -> project.isTrackLocked(audioClip.trackId)
        textOv != null -> project.isTrackLocked(textOv.trackId)
        else -> false
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .testTag("timeline_context_action_bar")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tap other clips to multi-select",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    color = accent,
                    modifier = Modifier.padding(start = 6.dp)
                )
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .testTag("timeline_context_close"),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close menu",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    videoClip != null -> {
                        ContextBarPill("Split", Icons.Rounded.ContentCut, enabled = !locked, onClick = onSplitAtPlayhead)
                        ContextBarPill("Duplicate", Icons.Rounded.ContentCopy, enabled = !locked) { onDuplicateClip(videoClip.id) }
                        if (videoClip.linkGroupId != null) {
                            ContextBarPill("Unlink", Icons.Rounded.LinkOff, tint = tertiary, enabled = !locked) { onUnlinkClip(videoClip.id) }
                        }
                        if (!videoClip.isImage && videoClip.hasAudio) {
                            ContextBarPill(
                                label = if (videoClip.muted) "Unmute" else "Mute",
                                icon = if (videoClip.muted) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                enabled = !locked
                            ) { onToggleClipMute(videoClip.id) }
                        }
                        val canReset = if (videoClip.isImage) videoClip.effectiveDurationMs != 4_000L
                        else videoClip.trimStartMs > 0L || videoClip.trimEndMs < videoClip.sourceDurationMs
                        if (canReset) {
                            ContextBarPill(
                                label = if (videoClip.isImage) "Reset 4s" else "Reset trim",
                                icon = Icons.Rounded.Refresh,
                                enabled = !locked
                            ) { onResetClipTrim(videoClip.id) }
                        }
                        ContextBarPill(
                            label = "Delete",
                            icon = Icons.Rounded.DeleteOutline,
                            tint = MaterialTheme.colorScheme.error,
                            enabled = !locked
                        ) { onDeleteClip(videoClip.id) }
                    }
                    audioClip != null -> {
                        ContextBarPill("Split", Icons.Rounded.ContentCut, enabled = !locked, onClick = onSplitAtPlayhead)
                        ContextBarPill("Duplicate", Icons.Rounded.ContentCopy, enabled = !locked) { onDuplicateAudio(audioClip.id) }
                        if (audioClip.linkGroupId != null) {
                            ContextBarPill("Unlink", Icons.Rounded.LinkOff, tint = tertiary, enabled = !locked) { onUnlinkAudio(audioClip.id) }
                        }
                        ContextBarPill(
                            label = if (audioClip.muted) "Unmute" else "Mute",
                            icon = if (audioClip.muted) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            enabled = !locked
                        ) { onToggleAudioMute(audioClip.id) }
                        if (audioClip.trimStartMs > 0L || audioClip.trimEndMs < audioClip.durationMs) {
                            ContextBarPill("Reset trim", Icons.Rounded.Refresh, enabled = !locked) { onResetAudioTrim(audioClip.id) }
                        }
                        ContextBarPill(
                            label = "Delete",
                            icon = Icons.Rounded.DeleteOutline,
                            tint = MaterialTheme.colorScheme.error,
                            enabled = !locked
                        ) { onDeleteAudio(audioClip.id) }
                    }
                    textOv != null -> {
                        ContextBarPill("Split", Icons.Rounded.ContentCut, enabled = !locked, onClick = onSplitAtPlayhead)
                        ContextBarPill("Edit", Icons.Rounded.Edit, enabled = !locked) { onEditText(textOv) }
                        ContextBarPill("Duplicate", Icons.Rounded.ContentCopy, enabled = !locked) { onDuplicateText(textOv.id) }
                        ContextBarPill(
                            label = if (textOv.hasBackgroundPill) "Hide pill" else "Show pill",
                            icon = Icons.Rounded.Title,
                            enabled = !locked
                        ) { onToggleTextPill(textOv) }
                        ContextBarPill(
                            label = "Delete",
                            icon = Icons.Rounded.DeleteOutline,
                            tint = MaterialTheme.colorScheme.error,
                            enabled = !locked
                        ) { onDeleteText(textOv.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextBarPill(
    label: String,
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.38f
    Box(
        modifier = Modifier
            .height(48.dp)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.82f),
            shape = RoundedCornerShape(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint.copy(alpha = alpha),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = tint.copy(alpha = alpha),
                    maxLines = 1
                )
            }
        }
    }
}
