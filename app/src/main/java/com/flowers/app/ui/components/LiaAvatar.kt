package com.flowers.app.ui.components

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.flowers.app.R
import com.flowers.app.ui.theme.CalmCoachColors

/**
 * Visual states of the LIA botanical presence symbol.
 */
enum class LiaPresenceState {
    Idle,
    Thinking,
    Success,
    Caution,
    Offline
}

/**
 * Detects whether system animations / Reduce Motion are disabled at OS level.
 */
@Composable
fun rememberReduceMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Native Compose botanical symbol for LIA:
 * a calm glowing sprout with two leaves and delicate leaf veins.
 * No face, no eyes, no cartoon features; respects system Reduce Motion.
 */
@Composable
fun LiaAvatar(
    state: LiaPresenceState = LiaPresenceState.Idle,
    size: Dp = 44.dp,
    reduceMotion: Boolean = rememberReduceMotionEnabled(),
    showHalo: Boolean = true,
    modifier: Modifier = Modifier
) {
    val stateDescription = when (state) {
        LiaPresenceState.Idle -> stringResource(R.string.lia_state_idle_cd)
        LiaPresenceState.Thinking -> stringResource(R.string.lia_state_thinking_cd)
        LiaPresenceState.Success -> stringResource(R.string.lia_state_success_cd)
        LiaPresenceState.Caution -> stringResource(R.string.lia_state_caution_cd)
        LiaPresenceState.Offline -> stringResource(R.string.lia_state_offline_cd)
    }

    val animateInfinitely = !reduceMotion && state != LiaPresenceState.Offline && state != LiaPresenceState.Success
    val infiniteTransition = rememberInfiniteTransition(label = "lia_presence")

    // Slow breathing for Idle (5s cycle), gentle pulse for Caution (2.6s), vein shimmer for Thinking (1.8s)
    val breathPhase by if (animateInfinitely && state == LiaPresenceState.Idle) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "lia_breath"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    }

    val thinkingPhase by if (animateInfinitely && state == LiaPresenceState.Thinking) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "lia_thinking"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }

    val cautionPulse by if (animateInfinitely && state == LiaPresenceState.Caution) {
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.9f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "lia_caution"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    }

    // Success state briefly opens the leaves wider
    val successSpread by animateFloatAsState(
        targetValue = if (state == LiaPresenceState.Success) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 450, easing = FastOutSlowInEasing),
        label = "lia_success_spread"
    )

    val leafSwingDeg = when {
        reduceMotion || state == LiaPresenceState.Offline -> 0f
        state == LiaPresenceState.Success -> 7f * successSpread
        state == LiaPresenceState.Idle -> (breathPhase - 0.5f) * 3.2f
        else -> 0f
    }

    val baseGreen = when (state) {
        LiaPresenceState.Offline -> Color(0xFF8A9188)
        LiaPresenceState.Caution -> CalmCoachColors.CautionAmber
        else -> CalmCoachColors.DeepForestGreen
    }
    val lightLeafFill = when (state) {
        LiaPresenceState.Offline -> Color(0xFFB5BBB3)
        LiaPresenceState.Caution -> Color(0xFFE7B67D)
        else -> Color(0xFF7CA35F)
    }
    val highlightLeafFill = when (state) {
        LiaPresenceState.Offline -> Color(0xFFC8CCC6)
        LiaPresenceState.Caution -> Color(0xFFF4D5A9)
        else -> Color(0xFFB3CE8F)
    }
    val haloColor = when (state) {
        LiaPresenceState.Offline -> Color.Transparent
        LiaPresenceState.Caution -> CalmCoachColors.CautionAmber.copy(alpha = cautionPulse * 0.35f)
        LiaPresenceState.Thinking -> Color(0xFF9EC478).copy(alpha = 0.35f)
        LiaPresenceState.Success -> Color(0xFF8BBF68).copy(alpha = 0.35f)
        LiaPresenceState.Idle -> Color(0xFF9EC478).copy(alpha = 0.16f + breathPhase * 0.14f)
    }

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = stateDescription },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val center = Offset(w / 2f, h * 0.56f)

            // Soft botanical aura
            if (showHalo && haloColor != Color.Transparent) {
                val radius = w * (0.48f + (if (state == LiaPresenceState.Idle && !reduceMotion) breathPhase * 0.04f else 0f))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(haloColor, haloColor.copy(alpha = 0.08f), Color.Transparent),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }

            // Glowing seed base at the stem root
            val seedCenter = Offset(w * 0.5f, h * 0.77f)
            val seedAlpha = if (state == LiaPresenceState.Offline) 0.35f else 0.85f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFF8E1).copy(alpha = seedAlpha),
                        lightLeafFill.copy(alpha = seedAlpha * 0.6f),
                        Color.Transparent
                    ),
                    center = seedCenter,
                    radius = w * 0.16f
                ),
                radius = w * 0.16f,
                center = seedCenter
            )

            // Stem
            val stemPath = Path().apply {
                moveTo(w * 0.50f, h * 0.78f)
                quadraticTo(w * 0.49f, h * 0.62f, w * 0.50f, h * 0.49f)
            }
            drawPath(
                path = stemPath,
                color = baseGreen,
                style = Stroke(width = w * 0.042f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Left leaf (smaller, calm)
            rotate(degrees = -leafSwingDeg, pivot = Offset(w * 0.50f, h * 0.58f)) {
                val leftLeaf = Path().apply {
                    moveTo(w * 0.50f, h * 0.58f)
                    cubicTo(w * 0.34f, h * 0.56f, w * 0.22f, h * 0.44f, w * 0.24f, h * 0.30f)
                    cubicTo(w * 0.38f, h * 0.30f, w * 0.48f, h * 0.42f, w * 0.50f, h * 0.58f)
                    close()
                }
                drawPath(
                    path = leftLeaf,
                    brush = Brush.linearGradient(
                        colors = listOf(highlightLeafFill, lightLeafFill, baseGreen),
                        start = Offset(w * 0.24f, h * 0.30f),
                        end = Offset(w * 0.50f, h * 0.58f)
                    )
                )
                drawPath(
                    path = leftLeaf,
                    color = Color(0xFFFFFBF0).copy(alpha = if (state == LiaPresenceState.Offline) 0.2f else 0.55f),
                    style = Stroke(width = w * 0.018f, cap = StrokeCap.Round)
                )
                // Central vein + two side veins
                val veinAlpha = if (state == LiaPresenceState.Thinking && !reduceMotion) {
                    0.45f + 0.55f * kotlin.math.sin(thinkingPhase * Math.PI).toFloat()
                } else {
                    0.55f
                }
                val veinColor = Color(0xFFFFFBE8).copy(alpha = if (state == LiaPresenceState.Offline) 0.2f else veinAlpha)
                val leftVein = Path().apply {
                    moveTo(w * 0.48f, h * 0.56f)
                    quadraticTo(w * 0.37f, h * 0.46f, w * 0.28f, h * 0.34f)
                }
                drawPath(leftVein, color = veinColor, style = Stroke(width = w * 0.016f, cap = StrokeCap.Round))
                drawLine(
                    color = veinColor.copy(alpha = veinColor.alpha * 0.7f),
                    start = Offset(w * 0.39f, h * 0.47f),
                    end = Offset(w * 0.32f, h * 0.47f),
                    strokeWidth = w * 0.012f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = veinColor.copy(alpha = veinColor.alpha * 0.7f),
                    start = Offset(w * 0.35f, h * 0.42f),
                    end = Offset(w * 0.37f, h * 0.35f),
                    strokeWidth = w * 0.012f,
                    cap = StrokeCap.Round
                )
            }

            // Right leaf (primary, slightly taller)
            rotate(degrees = leafSwingDeg, pivot = Offset(w * 0.50f, h * 0.52f)) {
                val rightLeaf = Path().apply {
                    moveTo(w * 0.50f, h * 0.53f)
                    cubicTo(w * 0.52f, h * 0.34f, w * 0.64f, h * 0.22f, w * 0.79f, h * 0.22f)
                    cubicTo(w * 0.79f, h * 0.38f, w * 0.68f, h * 0.50f, w * 0.50f, h * 0.53f)
                    close()
                }
                drawPath(
                    path = rightLeaf,
                    brush = Brush.linearGradient(
                        colors = listOf(highlightLeafFill, lightLeafFill, baseGreen),
                        start = Offset(w * 0.79f, h * 0.22f),
                        end = Offset(w * 0.50f, h * 0.53f)
                    )
                )
                drawPath(
                    path = rightLeaf,
                    color = Color(0xFFFFFBF0).copy(alpha = if (state == LiaPresenceState.Offline) 0.2f else 0.55f),
                    style = Stroke(width = w * 0.018f, cap = StrokeCap.Round)
                )
                val veinAlphaRight = if (state == LiaPresenceState.Thinking && !reduceMotion) {
                    0.45f + 0.55f * kotlin.math.cos(thinkingPhase * Math.PI).toFloat().let { kotlin.math.abs(it) }
                } else {
                    0.55f
                }
                val veinColorRight = Color(0xFFFFFBE8).copy(alpha = if (state == LiaPresenceState.Offline) 0.2f else veinAlphaRight)
                val rightVein = Path().apply {
                    moveTo(w * 0.52f, h * 0.51f)
                    quadraticTo(w * 0.64f, h * 0.38f, w * 0.75f, h * 0.26f)
                }
                drawPath(rightVein, color = veinColorRight, style = Stroke(width = w * 0.016f, cap = StrokeCap.Round))
                drawLine(
                    color = veinColorRight.copy(alpha = veinColorRight.alpha * 0.7f),
                    start = Offset(w * 0.60f, h * 0.42f),
                    end = Offset(w * 0.69f, h * 0.41f),
                    strokeWidth = w * 0.012f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = veinColorRight.copy(alpha = veinColorRight.alpha * 0.7f),
                    start = Offset(w * 0.65f, h * 0.36f),
                    end = Offset(w * 0.63f, h * 0.28f),
                    strokeWidth = w * 0.012f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
