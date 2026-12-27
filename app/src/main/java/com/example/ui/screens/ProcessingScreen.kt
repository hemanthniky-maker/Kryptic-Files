package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CleaningOptions
import com.example.model.ProcessingProgress
import com.example.model.formatDurationMs
import com.example.ui.components.AmbientObsidianBackdrop
import com.example.ui.components.KrypticProgressOrb
import com.example.ui.components.ProcessingStageStepper
import com.example.ui.theme.KrypticMonoStyle

@Composable
fun ProcessingScreen(
    progress: ProcessingProgress,
    options: CleaningOptions,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCancelConfirm by remember { mutableStateOf(false) }

    BackHandler {
        showCancelConfirm = true
    }

    val animatedProgress by animateFloatAsState(
        targetValue = progress.percent.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 95f),
        label = "clean_progress"
    )
    val percentInt = (animatedProgress * 100f).toInt().coerceIn(0, 100)

    val activeStage = when {
        progress.stageMessage.contains("Saving", ignoreCase = true) ||
            progress.stageMessage.contains("complete", ignoreCase = true) -> 2
        progress.stageMessage.contains("Verif", ignoreCase = true) -> 1
        else -> 0
    }

    // Smoothly shift accent from amber into forensic teal as verification/save nears completion
    val accentColor by animateColorAsState(
        targetValue = if (activeStage >= 1 || animatedProgress >= 0.95f) {
            MaterialTheme.colorScheme.tertiary
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "orb_accent"
    )

    val pulse = rememberInfiniteTransition(label = "sigil_pulse")
    val sigilAlpha by pulse.animateFloat(
        initialValue = 0.06f,
        targetValue = 0.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sigil_alpha"
    )
    val sigilScale by pulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sigil_scale"
    )

    AmbientObsidianBackdrop(
        modifier = modifier,
        glowCenterYFraction = 0.42f,
        glowRadiusFraction = 0.68f + animatedProgress * 0.12f,
        glowColor = accentColor,
        glowAlpha = 0.12f + animatedProgress * 0.08f
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 460.dp)
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.weight(0.75f))

                // Mode / batch header
                Text(
                    text = if (progress.totalCount > 1) {
                        "Video ${progress.currentIndex + 1} of ${progress.totalCount}"
                    } else {
                        "${options.mode.label} mode" +
                            if (options.removeAudio) " • Audio removed" else ""
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Cinema-grade multi-layer orbital progress engine
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(252.dp)
                ) {
                    // Subtle breathing sigil watermark behind percentage
                    Image(
                        painter = painterResource(id = R.drawable.kryptic_logo),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(116.dp)
                            .scale(sigilScale)
                            .alpha(sigilAlpha)
                    )

                    KrypticProgressOrb(
                        progress = animatedProgress,
                        accentColor = accentColor,
                        modifier = Modifier.size(252.dp)
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // Smooth odometer-style rolling percentage readout
                        AnimatedContent(
                            targetState = percentInt,
                            transitionSpec = {
                                (slideInVertically(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ) { it / 3 } + fadeIn(tween(150))) togetherWith
                                    (slideOutVertically { -it / 3 } + fadeOut(tween(120)))
                            },
                            label = "percent_odometer"
                        ) { pct ->
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontFamily = KrypticMonoStyle.fontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        if (progress.speedLabel.isNotBlank()) {
                            Text(
                                text = progress.speedLabel,
                                style = KrypticMonoStyle,
                                color = accentColor
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(30.dp))

                // Animated stage message transition
                AnimatedContent(
                    targetState = progress.stageMessage,
                    transitionSpec = {
                        (slideInVertically(
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        ) { it / 2 } + fadeIn(tween(240))) togetherWith
                            (slideOutVertically { -it / 2 } + fadeOut(tween(180)))
                    },
                    label = "stage_text"
                ) { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = progress.currentFileName.ifBlank { "Processing..." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )

                if (progress.totalDurationMs > 0L) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "${formatDurationMs(progress.processedMs)} / ${formatDurationMs(progress.totalDurationMs)}",
                        style = KrypticMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    )
                }

                Spacer(modifier = Modifier.height(34.dp))

                // Connected 3-stage morphing stepper
                ProcessingStageStepper(
                    activeStage = activeStage,
                    accentColor = accentColor,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.weight(0.95f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TextButton(
                        onClick = onCancel,
                        shape = CircleShape,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("cancel_processing_button")
                    ) {
                        Text(
                            text = stringResource(id = R.string.action_cancel),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }

    if (showCancelConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelConfirm = false },
            title = { Text("Cancel cleaning?") },
            text = { Text("The active job will stop and temporary cache files will be deleted.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelConfirm = false
                        onCancel()
                    }
                ) {
                    Text("Cancel Job", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirm = false }) {
                    Text("Keep Running")
                }
            }
        )
    }
}
