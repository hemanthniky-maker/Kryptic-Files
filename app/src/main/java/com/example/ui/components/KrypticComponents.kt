package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.MetadataTag
import com.example.ui.theme.KrypticMonoStyle
import com.example.ui.theme.LogoCanvasBlack
import kotlin.math.cos
import kotlin.math.sin

/**
 * Calm obsidian backdrop with a soft, wide radial glow behind the focal point.
 */
@Composable
fun AmbientObsidianBackdrop(
    modifier: Modifier = Modifier,
    glowCenterYFraction: Float = 0.24f,
    glowRadiusFraction: Float = 0.72f,
    glowColor: Color = MaterialTheme.colorScheme.primary,
    glowAlpha: Float = 0.10f,
    content: @Composable () -> Unit
) {
    val backgroundColor = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .drawBehind {
                val center = Offset(size.width * 0.5f, size.height * glowCenterYFraction)
                val radius = size.maxDimension * glowRadiusFraction
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = glowAlpha),
                            glowColor.copy(alpha = glowAlpha * 0.22f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }
    ) {
        content()
    }
}

/**
 * Borderless, seamless Kryptic Dysmantle sigil emblem on pure black.
 */
@Composable
fun KrypticLogoBadge(
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(size * 0.28f)
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(LogoCanvasBlack),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.kryptic_logo),
            contentDescription = stringResource(id = R.string.cd_app_logo),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(size * 0.09f)
        )
    }
}

/**
 * Unified top header shared across all 3 root tabs (Explorer, Editor, Dismantle)
 * so the Kryptic Dysmantle logo stays locked at the exact same coordinates.
 */
@Composable
fun KrypticTabHeader(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KrypticLogoBadge(
            size = 30.dp,
            shape = RoundedCornerShape(9.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        actions()
    }
}

/**
 * Clean borderless metric item for stream telemetry.
 */
@Composable
fun SpecMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accentValue: Boolean = false
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = KrypticMonoStyle.copy(fontWeight = FontWeight.SemiBold),
            color = if (accentValue) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Soft tonal pill chip for metadata tags without heavy borders.
 */
@Composable
fun MetadataTagChip(
    tag: MetadataTag,
    modifier: Modifier = Modifier,
    strikethrough: Boolean = false
) {
    val containerColor by animateColorAsState(
        targetValue = when {
            strikethrough -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
            tag.isAiOrProvenance -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
            tag.isHighlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tag_container"
    )
    val contentColor = when {
        strikethrough -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        tag.isAiOrProvenance -> MaterialTheme.colorScheme.onErrorContainer
        tag.isHighlighted -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor
    ) {
        Text(
            text = tag.key,
            style = MaterialTheme.typography.labelMedium.copy(
                textDecoration = if (strikethrough) TextDecoration.LineThrough else TextDecoration.None
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun StatusPillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = contentColor
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MetadataTagDetailRow(
    tag: MetadataTag,
    modifier: Modifier = Modifier
) {
    val accentColor = when {
        tag.isAiOrProvenance -> MaterialTheme.colorScheme.error
        tag.isHighlighted -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = tag.key,
                style = KrypticMonoStyle.copy(fontWeight = FontWeight.SemiBold),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = tag.value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = tag.scope.label.lowercase().replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
    }
}

@Composable
fun VerifiedCleanBanner(
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AnimatedVerificationCheck(
                size = 34.dp,
                color = MaterialTheme.colorScheme.tertiary
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(id = R.string.status_clean_verified),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.82f)
                )
            }
        }
    }
}

/**
 * Celebratory expanding halo + path-drawn animated checkmark on verification completion.
 */
@Composable
fun AnimatedVerificationCheck(
    size: Dp = 36.dp,
    color: Color = MaterialTheme.colorScheme.tertiary,
    modifier: Modifier = Modifier
) {
    val progress = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val ripple = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
        )
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        ripple.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
        )
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val baseR = minOf(w, h) * 0.42f

            // Expanding celebratory ring ripple
            if (ripple.value < 1f) {
                drawCircle(
                    color = color.copy(alpha = (1f - ripple.value) * 0.55f),
                    radius = baseR * (0.85f + ripple.value * 0.72f),
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Solid filled core circle
            val circleScale = (progress.value * 1.6f).coerceAtMost(1f)
            drawCircle(
                color = color.copy(alpha = 0.18f + circleScale * 0.12f),
                radius = baseR * circleScale,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = color,
                radius = baseR * circleScale,
                center = Offset(cx, cy),
                style = Stroke(width = 2.2.dp.toPx())
            )

            // Animated checkmark stroke
            val checkFrac = ((progress.value - 0.25f) / 0.75f).coerceIn(0f, 1f)
            if (checkFrac > 0f) {
                val fullPath = Path().apply {
                    moveTo(w * 0.29f, h * 0.52f)
                    lineTo(w * 0.44f, h * 0.67f)
                    lineTo(w * 0.72f, h * 0.36f)
                }
                val pm = androidx.compose.ui.graphics.PathMeasure()
                pm.setPath(fullPath, false)
                val outPath = Path()
                pm.getSegment(0f, pm.length * checkFrac, outPath, true)
                drawPath(
                    path = outPath,
                    color = color,
                    style = Stroke(
                        width = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}

/**
 * Calm morphing contained loading indicator built with Compose Canvas.
 */
@Composable
fun ExpressiveContainedLoader(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    indicatorColor: Color = MaterialTheme.colorScheme.primary
) {
    val infiniteTransition = rememberInfiniteTransition(label = "expressive_loader")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing)
        ),
        label = "loader_rotation"
    )
    val lobePulse by infiniteTransition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "loader_lobe"
    )

    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = containerColor
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.24f)) {
            val radius = this.size.minDimension / 2f
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val path = Path()
            val lobes = 6
            val steps = 72
            val phaseRad = Math.toRadians(rotation.toDouble())

            for (i in 0..steps) {
                val angle = (i.toDouble() / steps.toDouble()) * Math.PI * 2.0
                val wave = cos(lobes * angle).toFloat()
                val r = radius * (0.82f + lobePulse * wave)
                val x = cx + r * cos(angle + phaseRad).toFloat()
                val y = cy + r * sin(angle + phaseRad).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path = path, color = indicatorColor)
        }
    }
}

/**
 * Multi-layer cinema-grade orbital progress engine:
 * - Precision 60-tick dial that lights up progressively
 * - Rotating radar sheen arc
 * - Dual-harmonic wavy active progress track
 * - Glowing leading comet head + drifting micro sparks
 */
@Composable
fun KrypticProgressOrb(
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    val clamped = progress.coerceIn(0f, 1f)
    val infiniteTransition = rememberInfiniteTransition(label = "kryptic_orb")

    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing)
        ),
        label = "wave_phase"
    )

    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing)
        ),
        label = "radar_sweep"
    )

    val breath by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breath"
    )

    val sparkDrift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing)
        ),
        label = "spark_drift"
    )

    Canvas(modifier = modifier) {
        val minDim = this.size.minDimension
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f

        val strokePx = 8.5.dp.toPx()
        val dialRadius = minDim * 0.485f
        val ringRadius = minDim * 0.405f
        val innerHaloRadius = minDim * (0.31f + breath * 0.03f)

        // 1. Soft inner breathing energy glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.16f + breath * 0.10f),
                    accentColor.copy(alpha = 0.04f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = innerHaloRadius * 1.45f
            ),
            radius = innerHaloRadius * 1.45f,
            center = Offset(cx, cy)
        )

        // 2. Subtle rotating radar comet arc behind the dial
        val radarTopLeft = Offset(cx - dialRadius * 0.94f, cy - dialRadius * 0.94f)
        val radarSize = androidx.compose.ui.geometry.Size(dialRadius * 1.88f, dialRadius * 1.88f)
        drawArc(
            color = accentColor.copy(alpha = 0.18f),
            startAngle = sweepAngle - 50f,
            sweepAngle = 50f,
            useCenter = false,
            topLeft = radarTopLeft,
            size = radarSize,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            color = accentColor.copy(alpha = 0.35f),
            startAngle = sweepAngle - 12f,
            sweepAngle = 12f,
            useCenter = false,
            topLeft = radarTopLeft,
            size = radarSize,
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
        )

        // 3. Precision 60-tick outer dial (progressively illuminated)
        val totalTicks = 60
        for (i in 0 until totalTicks) {
            val frac = i.toFloat() / totalTicks.toFloat()
            val angle = -Math.PI / 2.0 + frac * Math.PI * 2.0
            val isMajor = i % 5 == 0
            val tickLen = if (isMajor) 8.dp.toPx() else 4.dp.toPx()
            val rOuter = dialRadius
            val rInner = dialRadius - tickLen
            val isLit = frac <= clamped
            val tickColor = if (isLit) {
                accentColor.copy(alpha = if (isMajor) 0.95f else 0.58f)
            } else {
                trackColor.copy(alpha = if (isMajor) 0.9f else 0.45f)
            }
            drawLine(
                color = tickColor,
                start = Offset(cx + rInner * cos(angle).toFloat(), cy + rInner * sin(angle).toFloat()),
                end = Offset(cx + rOuter * cos(angle).toFloat(), cy + rOuter * sin(angle).toFloat()),
                strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // 4. Base muted ring track
        drawCircle(
            color = trackColor.copy(alpha = 0.72f),
            radius = ringRadius,
            center = Offset(cx, cy),
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )

        // 5. Active dual-harmonic wavy progress arc + luminous glow halo
        if (clamped > 0.002f) {
            val ampPx = if (clamped in 0.01f..0.99f) 3.4.dp.toPx() else 0f
            val sweepRad = clamped * (Math.PI * 2.0)
            val startRad = -Math.PI / 2.0
            val segments = (180 * clamped).toInt().coerceAtLeast(14)
            val wavePath = Path()
            var headX = cx
            var headY = cy - ringRadius

            for (i in 0..segments) {
                val frac = i.toFloat() / segments.toFloat()
                val angle = startRad + frac * sweepRad
                val primaryWave = sin(angle * 10.0 - wavePhase).toFloat()
                val secondaryWave = 0.35f * sin(angle * 18.0 + wavePhase * 1.5).toFloat()
                val r = ringRadius + ampPx * (primaryWave + secondaryWave)
                val x = cx + r * cos(angle).toFloat()
                val y = cy + r * sin(angle).toFloat()
                if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                if (i == segments) {
                    headX = x
                    headY = y
                }
            }

            // Soft outer glow stroke under active wave
            drawPath(
                path = wavePath,
                color = accentColor.copy(alpha = 0.25f),
                style = Stroke(
                    width = strokePx * 2.2f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
            // Crisp primary wave stroke
            drawPath(
                path = wavePath,
                color = accentColor,
                style = Stroke(
                    width = strokePx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // 6. Luminous comet head at leading progress tip
            val tipHaloR = 14.dp.toPx() + breath * 5.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.9f),
                        accentColor.copy(alpha = 0.55f),
                        Color.Transparent
                    ),
                    center = Offset(headX, headY),
                    radius = tipHaloR
                ),
                radius = tipHaloR,
                center = Offset(headX, headY)
            )
            drawCircle(
                color = Color.White,
                radius = 4.2.dp.toPx(),
                center = Offset(headX, headY)
            )

            // 7. Gentle orbiting energy sparks trailing the active arc
            val sparkCount = 6
            val headAngle = startRad + sweepRad
            for (s in 0 until sparkCount) {
                val t = (sparkDrift + s.toFloat() / sparkCount.toFloat()) % 1f
                val lagAngle = headAngle - t * (0.65 + s * 0.08)
                val radialOffset = sin(t * Math.PI * 2.0 + s).toFloat() * 11.dp.toPx()
                val sr = ringRadius + radialOffset
                val sx = cx + sr * cos(lagAngle).toFloat()
                val sy = cy + sr * sin(lagAngle).toFloat()
                val alpha = ((1f - t) * 0.72f).coerceIn(0f, 1f)
                drawCircle(
                    color = accentColor.copy(alpha = alpha),
                    radius = (1.6f + (1f - t) * 2.2f).dp.toPx(),
                    center = Offset(sx, sy)
                )
            }
        }
    }
}

/**
 * Clean 3-stage animated horizontal progress stepper: Strip -> Verify -> Save.
 */
@Composable
fun ProcessingStageStepper(
    activeStage: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val stages = listOf("Strip", "Verify", "Save")
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        stages.forEachIndexed { index, label ->
            val completed = index < activeStage
            val active = index == activeStage
            val barColor by animateColorAsState(
                targetValue = when {
                    completed || active -> accentColor
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "stage_color_$index"
            )
            val labelColor by animateColorAsState(
                targetValue = when {
                    active -> MaterialTheme.colorScheme.onBackground
                    completed -> accentColor
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "stage_label_$index"
            )
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    val fillFraction by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = when {
                            completed -> 1f
                            active -> 0.6f
                            else -> 0f
                        },
                        animationSpec = spring(dampingRatio = 0.8f, stiffness = 140f),
                        label = "stage_fill_$index"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fillFraction)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(barColor)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = labelColor
                )
            }
        }
    }
}
