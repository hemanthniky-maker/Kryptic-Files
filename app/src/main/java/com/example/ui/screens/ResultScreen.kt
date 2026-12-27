package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.CleanedVideoResult
import com.example.model.DriveUploadState
import com.example.ui.components.AmbientObsidianBackdrop
import com.example.ui.components.KrypticLogoBadge
import com.example.ui.components.MetadataTagChip
import com.example.ui.components.VerifiedCleanBanner
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.delay

@Composable
fun ResultScreen(
    results: List<CleanedVideoResult>,
    showDeletePopup: Boolean,
    deletableCount: Int,
    drivePendingCount: Int,
    isUploadingToDrive: Boolean,
    onAutoPromptDelete: () -> Unit,
    onOpenDeletePopup: () -> Unit,
    onDismissDeletePopup: () -> Unit,
    onConfirmDeleteOriginals: () -> Unit,
    onUploadAllToDrive: () -> Unit,
    onUploadSingleToDrive: (String) -> Unit,
    onOpenDriveLink: (String) -> Unit,
    onShareUri: (Uri) -> Unit,
    onShareAll: (List<Uri>) -> Unit,
    onOpenUri: (Uri) -> Unit,
    onCleanAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onCleanAnother)

    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        revealed = true
        // Let the celebration checkmark animate before offering to delete the original
        delay(950L)
        onAutoPromptDelete()
    }

    val succeededResults = results.filter { it.succeeded }
    val succeededUris = succeededResults.mapNotNull { it.outputUri }
    val allVerifiedClean = succeededResults.isNotEmpty() && succeededResults.all { res ->
        val after = res.afterInfo
        after != null &&
            after.isVerifiedClean &&
            (!res.removedAudio || !after.hasAudio)
    }

    AmbientObsidianBackdrop(
        modifier = modifier,
        glowCenterYFraction = 0.12f,
        glowRadiusFraction = 0.65f,
        glowColor = if (allVerifiedClean) {
            MaterialTheme.colorScheme.tertiary
        } else {
            MaterialTheme.colorScheme.primary
        },
        glowAlpha = 0.12f
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Spacer(modifier = Modifier.height(14.dp))

                    AnimatedVisibility(
                        visible = revealed,
                        enter = fadeIn() + slideInVertically(
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        ) { -it / 4 }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            KrypticLogoBadge(size = 48.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (succeededResults.size == results.size) "Done" else "Finished",
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = stringResource(id = R.string.saved_location_label),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (succeededResults.isNotEmpty()) {
                        AnimatedVisibility(
                            visible = revealed,
                            enter = fadeIn() + scaleIn(
                                initialScale = 0.94f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessLow
                                )
                            )
                        ) {
                            VerifiedCleanBanner(
                                subtitle = if (allVerifiedClean) {
                                    "ffprobe confirmed tags, chapters & extra streams removed."
                                } else {
                                    "Saved ${succeededResults.size} of ${results.size} videos to gallery."
                                }
                            )
                        }
                    }

                    results.forEachIndexed { idx, result ->
                        AnimatedVisibility(
                            visible = revealed,
                            enter = fadeIn() + slideInVertically(
                                animationSpec = spring(
                                    dampingRatio = 0.85f,
                                    stiffness = Spring.StiffnessLow
                                )
                            ) { (it / 3) + (idx * 24) }
                        ) {
                            VerificationResultCard(
                                result = result,
                                onShare = { result.outputUri?.let(onShareUri) },
                                onPreview = { result.outputUri?.let(onOpenUri) },
                                onUploadDrive = { onUploadSingleToDrive(result.id) },
                                onOpenDrive = onOpenDriveLink
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.background.copy(alpha = 0f),
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                                    MaterialTheme.colorScheme.background
                                )
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (succeededUris.isNotEmpty()) {
                            Button(
                                onClick = {
                                    if (succeededUris.size == 1) onShareUri(succeededUris.first())
                                    else onShareAll(succeededUris)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .testTag("share_primary_button"),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = stringResource(id = R.string.cd_share_video),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (succeededUris.size > 1) {
                                        "Share ${succeededUris.size} Videos"
                                    } else {
                                        stringResource(id = R.string.action_share_all)
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }

                            if (drivePendingCount > 0 || isUploadingToDrive) {
                                OutlinedButton(
                                    onClick = onUploadAllToDrive,
                                    enabled = !isUploadingToDrive,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("upload_drive_all_button"),
                                    shape = CircleShape,
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudUpload,
                                        contentDescription = stringResource(id = R.string.cd_upload_drive),
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = when {
                                            isUploadingToDrive -> "Uploading to Google Drive..."
                                            drivePendingCount > 1 -> "Upload $drivePendingCount to Drive"
                                            else -> stringResource(id = R.string.action_upload_drive)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (deletableCount > 0) {
                                TextButton(
                                    onClick = onOpenDeletePopup,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("delete_original_trigger_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (deletableCount > 1) "Delete originals" else "Delete original",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            TextButton(
                                onClick = onCleanAnother,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("clean_another_button")
                            ) {
                                Text(
                                    text = stringResource(id = R.string.action_clean_another),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeletePopup) {
        DeleteOriginalVideoDialog(
            targetNames = results
                .filter { it.succeeded && !it.originalDeleted && it.sourceUri != null }
                .map { it.sourceName },
            onKeep = onDismissDeletePopup,
            onDelete = onConfirmDeleteOriginals
        )
    }
}

@Composable
private fun DeleteOriginalVideoDialog(
    targetNames: List<String>,
    onKeep: () -> Unit,
    onDelete: () -> Unit
) {
    Dialog(
        onDismissRequest = onKeep,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { visible = true }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + scaleIn(
                initialScale = 0.88f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 400.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 6.dp
            ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                }

                Text(
                    text = if (targetNames.size > 1) {
                        "Delete original videos?"
                    } else {
                        "Delete original video?"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Your cleaned copy is already verified and saved in Movies/Kryptic Dysmantle. You can remove the original file to keep only the clean version.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (targetNames.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        targetNames.take(3).forEach { name ->
                            Text(
                                text = name,
                                style = KrypticMonoStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (targetNames.size > 3) {
                            Text(
                                text = "+ ${targetNames.size - 3} more",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Button(
                    onClick = onDelete,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_delete_original_button"),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp)
                ) {
                    Text(
                        text = if (targetNames.size > 1) {
                            "Delete ${targetNames.size} originals"
                        } else {
                            "Delete original"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }

                TextButton(
                    onClick = onKeep,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("keep_original_button")
                ) {
                    Text(
                        text = "Keep original",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerificationResultCard(
    result: CleanedVideoResult,
    onShare: () -> Unit,
    onPreview: () -> Unit,
    onUploadDrive: () -> Unit,
    onOpenDrive: (String) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (result.succeeded) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.ErrorOutline
                    },
                    contentDescription = null,
                    tint = if (result.succeeded) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = result.outputDisplayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(result.modeUsed.label)
                            if (result.modeUsed.id == "balanced") {
                                append(if (result.usedHardwareEncoder) " • MediaCodec" else " • libx264")
                            }
                            if (result.removedAudio) append(" • Audio stripped")
                            if (result.elapsedMs > 0L) {
                                append(" • ${"%.1f".format(result.elapsedMs / 1000.0)}s")
                            }
                            if (result.originalDeleted) append(" • Original deleted")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!result.succeeded) {
                Text(
                    text = result.errorMessage ?: "Processing failed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                val before = result.beforeInfo
                val after = result.afterInfo

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ComparisonRow(
                        label = "Tags",
                        beforeValue = "${before.highlightedTagCount}",
                        afterValue = if (after != null) "${after.highlightedTagCount}" else "—",
                        isGood = (after?.highlightedTagCount ?: 0) == 0
                    )
                    ComparisonRow(
                        label = "AI / C2PA",
                        beforeValue = if (before.hasAiProvenanceTags) "Detected" else "None",
                        afterValue = if (after?.hasAiProvenanceTags == true) "Present" else "Clean",
                        isGood = after?.hasAiProvenanceTags != true
                    )
                    ComparisonRow(
                        label = "Audio",
                        beforeValue = if (before.hasAudio) (before.audioCodec?.uppercase() ?: "On") else "None",
                        afterValue = when {
                            after == null -> "—"
                            result.removedAudio && !after.hasAudio -> "Removed"
                            after.hasAudio -> after.audioCodec?.uppercase() ?: "Kept"
                            else -> "None"
                        },
                        isGood = !result.removedAudio || after?.hasAudio == false
                    )
                    ComparisonRow(
                        label = "Size",
                        beforeValue = before.fileSizeLabel,
                        afterValue = after?.fileSizeLabel ?: "—",
                        isGood = true
                    )
                }

                if (before.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        before.tags.take(8).forEach { tag ->
                            MetadataTagChip(tag = tag, strikethrough = true)
                        }
                    }
                }

                // Google Drive live progress or status feedback
                when (val driveState = result.driveUploadState) {
                    is DriveUploadState.Uploading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Uploading to Drive...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${(driveState.progress * 100f).toInt()}%",
                                    style = KrypticMonoStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { driveState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        }
                    }

                    is DriveUploadState.Failed -> {
                        Text(
                            text = driveState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    else -> Unit
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Per-video Drive upload/open action
                    when (val driveState = result.driveUploadState) {
                        is DriveUploadState.Uploaded -> {
                            TextButton(
                                onClick = {
                                    driveState.webViewLink?.let(onOpenDrive)
                                },
                                modifier = Modifier.testTag("open_drive_${result.id.take(6)}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDone,
                                    contentDescription = stringResource(id = R.string.action_open_drive),
                                    modifier = Modifier.size(17.dp),
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(id = R.string.action_open_drive),
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }

                        is DriveUploadState.Uploading -> {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        else -> {
                            TextButton(
                                onClick = onUploadDrive,
                                enabled = result.outputUri != null,
                                modifier = Modifier.testTag("upload_drive_${result.id.take(6)}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudUpload,
                                    contentDescription = stringResource(id = R.string.cd_upload_drive),
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(stringResource(id = R.string.action_drive_short))
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onPreview,
                            enabled = result.outputUri != null,
                            modifier = Modifier.testTag("preview_video_${result.id.take(6)}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(id = R.string.cd_open_video),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play")
                        }
                        TextButton(
                            onClick = onShare,
                            enabled = result.outputUri != null,
                            modifier = Modifier.testTag("share_video_${result.id.take(6)}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(id = R.string.cd_share_video),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(id = R.string.action_share))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonRow(
    label: String,
    beforeValue: String,
    afterValue: String,
    isGood: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = beforeValue,
                style = KrypticMonoStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = afterValue,
                style = KrypticMonoStyle.copy(fontWeight = FontWeight.Bold),
                color = if (isGood) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.error
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
