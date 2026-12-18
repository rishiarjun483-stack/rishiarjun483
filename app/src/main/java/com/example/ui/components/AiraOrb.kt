package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AiMode
import com.example.domain.model.OrbState
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.VoidBlack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AiraOrb(
    orbState: OrbState,
    mode: AiMode,
    rmsLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 230.dp
) {
    val primary = mode.primaryAccent
    val secondary = mode.secondaryAccent

    val infiniteTransition = rememberInfiniteTransition(label = "aira_orb_anim")

    val slowOrbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "slow_orbit"
    )

    val fastOrbitAngle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fast_orbit"
    )

    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_scale"
    )

    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val animatedRms by animateFloatAsState(
        targetValue = when (orbState) {
            OrbState.LISTENING -> rmsLevel.coerceIn(0.12f, 1f)
            OrbState.SPEAKING -> 0.55f + 0.25f * sin(wavePhase)
            OrbState.THINKING -> 0.42f
            OrbState.IDLE -> 0.1f
        },
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 360f),
        label = "rms_spring"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(orbSize)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = primary),
                onClick = onClick
            )
            .testTag("aira_orb_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val minDim = size.minDimension
            val baseCoreRadius = minDim * 0.26f * breathScale * (1f + animatedRms * 0.12f)

            // 1. Deep atmospheric radial aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.34f + animatedRms * 0.18f),
                        secondary.copy(alpha = 0.22f + animatedRms * 0.12f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = minDim * 0.50f
                ),
                center = center,
                radius = minDim * 0.50f
            )

            // 2. Reactive pulse ripples for active voice/thinking states
            if (orbState != OrbState.IDLE) {
                val rippleRadius = minDim * (0.34f + animatedRms * 0.13f)
                drawCircle(
                    color = primary.copy(alpha = 0.28f),
                    radius = rippleRadius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = secondary.copy(alpha = 0.22f),
                    radius = rippleRadius * 1.12f,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // 3. Outer rotating neon arc ring
            val outerRingRadius = minDim * 0.39f
            val arcSpin = if (orbState == OrbState.THINKING) slowOrbitAngle * 2.5f else slowOrbitAngle
            rotate(degrees = arcSpin, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            primary,
                            secondary,
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRingRadius, center.y - outerRingRadius),
                    size = Size(outerRingRadius * 2f, outerRingRadius * 2f),
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 4. Counter-rotating inner plasma ring
            val midRingRadius = minDim * 0.33f
            rotate(degrees = fastOrbitAngle, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            secondary,
                            primary.copy(alpha = 0.9f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = 40f,
                    sweepAngle = 210f,
                    useCenter = false,
                    topLeft = Offset(center.x - midRingRadius, center.y - midRingRadius),
                    size = Size(midRingRadius * 2f, midRingRadius * 2f),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 5. Harmonic orbital telemetry nodes
            val dotCount = 12
            for (i in 0 until dotCount) {
                val angleRad = ((slowOrbitAngle * 0.5f) + i * (360f / dotCount)) * (PI / 180.0)
                val pulseOffset = if (orbState == OrbState.SPEAKING || orbState == OrbState.LISTENING) {
                    sin(wavePhase + i * 0.9f) * (4.dp.toPx() * animatedRms)
                } else {
                    0f
                }
                val r = minDim * 0.43f + pulseOffset
                val dx = center.x + (r * cos(angleRad)).toFloat()
                val dy = center.y + (r * sin(angleRad)).toFloat()
                drawCircle(
                    color = if (i % 2 == 0) primary.copy(alpha = 0.65f) else secondary.copy(alpha = 0.65f),
                    radius = if (i % 3 == 0) 2.5.dp.toPx() else 1.5.dp.toPx(),
                    center = Offset(dx, dy)
                )
            }

            // 6. Core luminous sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        StarlightWhite.copy(alpha = 0.95f),
                        primary.copy(alpha = 0.92f),
                        secondary.copy(alpha = 0.85f),
                        VoidBlack.copy(alpha = 0.90f)
                    ),
                    center = Offset(center.x - baseCoreRadius * 0.25f, center.y - baseCoreRadius * 0.25f),
                    radius = baseCoreRadius * 1.45f
                ),
                radius = baseCoreRadius,
                center = center
            )

            // 7. Inner crystalline rim
            drawCircle(
                color = StarlightWhite.copy(alpha = 0.45f),
                radius = baseCoreRadius,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }

        val centerIcon = when (orbState) {
            OrbState.IDLE -> Icons.Rounded.Mic
            OrbState.LISTENING -> Icons.Rounded.GraphicEq
            OrbState.THINKING -> Icons.Rounded.AutoAwesome
            OrbState.SPEAKING -> Icons.Rounded.VolumeUp
        }

        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(VoidBlack.copy(alpha = 0.36f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = centerIcon,
                contentDescription = stringResource(R.string.orb_cd),
                tint = StarlightWhite,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
