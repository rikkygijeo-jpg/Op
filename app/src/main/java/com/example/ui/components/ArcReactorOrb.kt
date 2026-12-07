package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.JarvisPhase
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldNominal

@Composable
fun ArcReactorOrb(
    phase: JarvisPhase,
    micAmplitude: Float,
    handsFreeEnabled: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 172.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "reactor_spin")

    val slowRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_ring_rotation"
    )

    val fastRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_ring_rotation"
    )

    val idlePulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_pulse"
    )

    val smoothAmp by animateFloatAsState(
        targetValue = micAmplitude,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "mic_amplitude"
    )

    val coreColor by animateColorAsState(
        targetValue = when (phase) {
            JarvisPhase.STANDBY -> ArcCyan
            JarvisPhase.LISTENING -> EmeraldNominal
            JarvisPhase.PROCESSING, JarvisPhase.EXECUTING -> AmberPulse
            JarvisPhase.SPEAKING -> ArcBlue
            JarvisPhase.ERROR -> CrimsonAlert
        },
        animationSpec = tween(260),
        label = "core_color"
    )

    val statusText = when (phase) {
        JarvisPhase.STANDBY -> if (handsFreeEnabled) "TAP TO ENGAGE" else "STANDBY"
        JarvisPhase.LISTENING -> "LISTENING"
        JarvisPhase.PROCESSING -> "PROCESSING"
        JarvisPhase.EXECUTING -> "EXECUTING"
        JarvisPhase.SPEAKING -> "SPEAKING"
        JarvisPhase.ERROR -> "ATTENTION"
    }

    val centerIcon = when (phase) {
        JarvisPhase.STANDBY -> Icons.Filled.Mic
        JarvisPhase.LISTENING -> Icons.Filled.GraphicEq
        JarvisPhase.PROCESSING, JarvisPhase.EXECUTING -> Icons.Filled.Bolt
        JarvisPhase.SPEAKING -> Icons.AutoMirrored.Filled.VolumeUp
        JarvisPhase.ERROR -> Icons.Filled.WarningAmber
    }

    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(orbSize)
                .clip(CircleShape)
                .background(Color.Transparent)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = coreColor),
                    role = Role.Button,
                    onClick = onTap
                )
                .semantics {
                    contentDescription = "Jarvis voice reactor, status $statusText. Tap to toggle voice."
                }
                .testTag("arc_reactor_button")
        ) {
            Canvas(modifier = Modifier.size(orbSize)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = size.minDimension / 2f

                val activePulse = when (phase) {
                    JarvisPhase.LISTENING -> 0.88f + (smoothAmp * 0.22f)
                    JarvisPhase.SPEAKING -> idlePulse * 1.04f
                    JarvisPhase.PROCESSING, JarvisPhase.EXECUTING -> idlePulse * 1.02f
                    else -> idlePulse
                }

                // Ambient radial glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            coreColor.copy(alpha = 0.28f),
                            coreColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxRadius * activePulse.coerceAtMost(1.1f)
                    ),
                    radius = maxRadius,
                    center = center
                )

                // Outer segmented HUD ring
                val outerRadius = maxRadius * 0.86f
                val outerSpeedFactor = if (phase == JarvisPhase.PROCESSING || phase == JarvisPhase.EXECUTING) 2.5f else 1f
                rotate(degrees = (slowRotation * outerSpeedFactor) % 360f, pivot = center) {
                    val arcSize = Size(outerRadius * 2f, outerRadius * 2f)
                    val topLeft = Offset(center.x - outerRadius, center.y - outerRadius)
                    val segments = listOf(0f to 68f, 90f to 68f, 180f to 68f, 270f to 68f)
                    segments.forEach { (start, sweep) ->
                        drawArc(
                            color = coreColor.copy(alpha = 0.75f),
                            startAngle = start,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // Mid counter-rotating ring
                val midRadius = maxRadius * (0.68f + smoothAmp * 0.06f)
                rotate(degrees = fastRotation, pivot = center) {
                    val arcSize = Size(midRadius * 2f, midRadius * 2f)
                    val topLeft = Offset(center.x - midRadius, center.y - midRadius)
                    val segments = listOf(15f to 95f, 135f to 95f, 255f to 95f)
                    segments.forEach { (start, sweep) ->
                        drawArc(
                            color = coreColor.copy(alpha = 0.48f),
                            startAngle = start,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // Inner glowing core circle
                val coreRadius = maxRadius * (0.44f + smoothAmp * 0.08f)
                drawCircle(
                    color = coreColor.copy(alpha = 0.16f),
                    radius = coreRadius,
                    center = center
                )
                drawCircle(
                    color = coreColor.copy(alpha = 0.88f),
                    radius = coreRadius,
                    center = center,
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }

            Icon(
                imageVector = centerIcon,
                contentDescription = null,
                tint = coreColor,
                modifier = Modifier.size(34.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = statusText,
            style = MaterialTheme.typography.labelMedium,
            color = coreColor
        )
    }
}
