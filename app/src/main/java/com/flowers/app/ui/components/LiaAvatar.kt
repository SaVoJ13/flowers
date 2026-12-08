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
import androidx.compose.runtime.mutableFloatStateOf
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
import com.flowers.app.domain.lia.LiaEmotion
import com.flowers.app.ui.theme.CalmCoachColors
import kotlin.math.abs
import kotlin.math.sin

/**
 * Visual presence states of LIA covering all 7 emotions + Thinking + Offline.
 */
enum class LiaPresenceState {
    Idle,       // CALM
    Curious,    // CURIOUS
    Concerned,  // CONCERNED
    Encouraged, // ENCOURAGED
    Delighted,  // DELIGHTED
    Thoughtful, // THOUGHTFUL
    Uncertain,  // UNCERTAIN
    Thinking,   // LOADING / THINKING
    Offline,    // OFFLINE
    // Legacy aliases mapped to semantic equivalents
    Success,
    Caution
}

fun LiaEmotion.toPresenceState(): LiaPresenceState = when (this) {
    LiaEmotion.CALM -> LiaPresenceState.Idle
    LiaEmotion.CURIOUS -> LiaPresenceState.Curious
    LiaEmotion.CONCERNED -> LiaPresenceState.Concerned
    LiaEmotion.ENCOURAGED -> LiaPresenceState.Encouraged
    LiaEmotion.DELIGHTED -> LiaPresenceState.Delighted
    LiaEmotion.THOUGHTFUL -> LiaPresenceState.Thoughtful
    LiaEmotion.UNCERTAIN -> LiaPresenceState.Uncertain
}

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
 * a glowing seed with two leaves and delicate light veins.
 * Supports all 7 emotional states, Thinking, Offline, Reduce Motion, and TalkBack.
 */
@Composable
fun LiaAvatar(
    state: LiaPresenceState = LiaPresenceState.Idle,
    size: Dp = 44.dp,
    reduceMotion: Boolean = rememberReduceMotionEnabled(),
    showHalo: Boolean = true,
    modifier: Modifier = Modifier
) {
    val normalizedState = when (state) {
        LiaPresenceState.Success -> LiaPresenceState.Delighted
        LiaPresenceState.Caution -> LiaPresenceState.Concerned
        else -> state
    }

    val stateDescription = when (normalizedState) {
        LiaPresenceState.Idle -> stringResource(R.string.lia_state_idle_cd)
        LiaPresenceState.Curious -> stringResource(R.string.lia_state_curious_cd)
        LiaPresenceState.Concerned, LiaPresenceState.Caution -> stringResource(R.string.lia_state_caution_cd)
        LiaPresenceState.Encouraged -> stringResource(R.string.lia_state_encouraged_cd)
        LiaPresenceState.Delighted, LiaPresenceState.Success -> stringResource(R.string.lia_state_success_cd)
        LiaPresenceState.Thoughtful -> stringResource(R.string.lia_state_thoughtful_cd)
        LiaPresenceState.Uncertain -> stringResource(R.string.lia_state_uncertain_cd)
        LiaPresenceState.Thinking -> stringResource(R.string.lia_state_thinking_cd)
        LiaPresenceState.Offline -> stringResource(R.string.lia_state_offline_cd)
    }

    val animateInfinitely = !reduceMotion &&
        normalizedState != LiaPresenceState.Offline &&
        normalizedState != LiaPresenceState.Delighted

    val infiniteTransition = rememberInfiniteTransition(label = "lia_presence")

    val breathPhase by if (animateInfinitely && (normalizedState == LiaPresenceState.Idle || normalizedState == LiaPresenceState.Encouraged)) {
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
        remember { mutableFloatStateOf(0.5f) }
    }

    val veinPhase by if (animateInfinitely && (normalizedState == LiaPresenceState.Thinking || normalizedState == LiaPresenceState.Thoughtful)) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (normalizedState == LiaPresenceState.Thinking) 1600 else 2800,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "lia_vein_flow"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val pulsePhase by if (animateInfinitely && (normalizedState == LiaPresenceState.Concerned || normalizedState == LiaPresenceState.Uncertain)) {
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "lia_pulse"
        )
    } else {
        remember { mutableFloatStateOf(0.5f) }
    }

    // One-shot short transitions for Delighted (open leaves + spark) and Curious (gentle tilt)
    val delightedSpread by animateFloatAsState(
        targetValue = if (normalizedState == LiaPresenceState.Delighted) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 450, easing = FastOutSlowInEasing),
        label = "lia_delighted_spread"
    )

    val curiousTilt by animateFloatAsState(
        targetValue = if (normalizedState == LiaPresenceState.Curious) 5f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 350, easing = FastOutSlowInEasing),
        label = "lia_curious_tilt"
    )

    val leafSwingDeg = when {
        reduceMotion || normalizedState == LiaPresenceState.Offline -> 0f
        normalizedState == LiaPresenceState.Delighted -> 8f * delightedSpread
        normalizedState == LiaPresenceState.Idle -> (breathPhase - 0.5f) * 3f
        else -> 0f
    }

    val baseGreen = when (normalizedState) {
        LiaPresenceState.Offline -> Color(0xFF8A9188)
        LiaPresenceState.Uncertain -> Color(0xFF6B7B69)
        LiaPresenceState.Concerned -> CalmCoachColors.CautionAmber
        LiaPresenceState.Encouraged -> Color(0xFF2F692C)
        else -> CalmCoachColors.DeepForestGreen
    }
    val lightLeafFill = when (normalizedState) {
        LiaPresenceState.Offline -> Color(0xFFB5BBB3)
        LiaPresenceState.Uncertain -> Color(0xFF9EA99B)
        LiaPresenceState.Concerned -> Color(0xFFE7B67D)
        LiaPresenceState.Encouraged -> Color(0xFF8BC36A)
        LiaPresenceState.Delighted -> Color(0xFF93CC72)
        else -> Color(0xFF7CA35F)
    }
    val highlightLeafFill = when (normalizedState) {
        LiaPresenceState.Offline -> Color(0xFFC8CCC6)
        LiaPresenceState.Uncertain -> Color(0xFFBCC4B9)
        LiaPresenceState.Concerned -> Color(0xFFF4D5A9)
        LiaPresenceState.Encouraged -> Color(0xFFC3DF9D)
        LiaPresenceState.Delighted -> Color(0xFFD2EBB0)
        else -> Color(0xFFB3CE8F)
    }
    val haloColor = when (normalizedState) {
        LiaPresenceState.Offline -> Color.Transparent
        LiaPresenceState.Concerned -> CalmCoachColors.CautionAmber.copy(alpha = pulsePhase * 0.34f)
        LiaPresenceState.Uncertain -> Color(0xFF9EA99B).copy(alpha = pulsePhase * 0.24f)
        LiaPresenceState.Encouraged -> Color(0xFF8BC36A).copy(alpha = 0.24f + breathPhase * 0.16f)
        LiaPresenceState.Delighted -> Color(0xFF93CC72).copy(alpha = 0.38f)
        LiaPresenceState.Thinking, LiaPresenceState.Thoughtful -> Color(0xFF9EC478).copy(alpha = 0.30f)
        else -> Color(0xFF9EC478).copy(alpha = 0.16f + breathPhase * 0.14f)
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

            if (showHalo && haloColor != Color.Transparent) {
                val radius = w * (0.48f + (if (!reduceMotion && normalizedState == LiaPresenceState.Idle) breathPhase * 0.04f else 0f))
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

            // Soft light spark above leaves in Delighted state
            if (normalizedState == LiaPresenceState.Delighted) {
                val sparkCenter = Offset(w * 0.50f, h * 0.19f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFF8D6).copy(alpha = 0.9f),
                            Color(0xFFC5E1A5).copy(alpha = 0.35f),
                            Color.Transparent
                        ),
                        center = sparkCenter,
                        radius = w * 0.14f
                    ),
                    radius = w * 0.14f,
                    center = sparkCenter
                )
            }

            // Glowing seed root (brighter during Thinking as energy rises)
            val seedCenter = Offset(w * 0.5f, h * 0.77f)
            val seedAlpha = when (normalizedState) {
                LiaPresenceState.Offline -> 0.32f
                LiaPresenceState.Uncertain -> 0.52f
                LiaPresenceState.Thinking -> 0.75f + 0.25f * sin(veinPhase * Math.PI).toFloat()
                else -> 0.85f
            }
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

            // Entire sprout rotates slightly in Curious state
            rotate(degrees = if (reduceMotion) 0f else curiousTilt, pivot = seedCenter) {
                val stemPath = Path().apply {
                    moveTo(w * 0.50f, h * 0.78f)
                    quadraticTo(w * 0.49f, h * 0.62f, w * 0.50f, h * 0.49f)
                }
                drawPath(
                    path = stemPath,
                    color = baseGreen,
                    style = Stroke(width = w * 0.042f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                val veinShimmer = if ((normalizedState == LiaPresenceState.Thinking || normalizedState == LiaPresenceState.Thoughtful) && !reduceMotion) {
                    0.45f + 0.55f * abs(sin(veinPhase * Math.PI)).toFloat()
                } else if (normalizedState == LiaPresenceState.Uncertain) {
                    0.35f
                } else {
                    0.58f
                }

                // Left leaf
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
                        color = Color(0xFFFFFBF0).copy(alpha = if (normalizedState == LiaPresenceState.Offline) 0.2f else 0.55f),
                        style = Stroke(width = w * 0.018f, cap = StrokeCap.Round)
                    )
                    val veinColor = Color(0xFFFFFBE8).copy(alpha = if (normalizedState == LiaPresenceState.Offline) 0.2f else veinShimmer)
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

                // Right leaf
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
                        color = Color(0xFFFFFBF0).copy(alpha = if (normalizedState == LiaPresenceState.Offline) 0.2f else 0.55f),
                        style = Stroke(width = w * 0.018f, cap = StrokeCap.Round)
                    )
                    val veinColorRight = Color(0xFFFFFBE8).copy(alpha = if (normalizedState == LiaPresenceState.Offline) 0.2f else veinShimmer)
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
}
