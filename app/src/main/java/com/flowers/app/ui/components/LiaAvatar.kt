package com.flowers.app.ui.components

import android.graphics.BitmapFactory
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
import androidx.compose.foundation.Image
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.flowers.app.BuildConfig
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

/** Below this size the face is too small to read, so LIA is drawn as a plain glass leaf. */
val LiaFaceMinSize: Dp = 28.dp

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

/** Colours of the glass leaf for one presence state. */
private data class LiaLeafPalette(
    val light: Color,
    val mid: Color,
    val deep: Color,
    val vein: Float,
    val seed: Float
)

private fun paletteFor(state: LiaPresenceState): LiaLeafPalette = when (state) {
    LiaPresenceState.Offline -> LiaLeafPalette(Color(0xFFE4E6E2), Color(0xFFBDC2BA), Color(0xFF8A9188), 0.35f, 0.3f)
    LiaPresenceState.Uncertain -> LiaLeafPalette(Color(0xFFE6EBE3), Color(0xFFB6C3B1), Color(0xFF6F8A70), 0.5f, 0.55f)
    LiaPresenceState.Concerned -> LiaLeafPalette(Color(0xFFF6EBD6), Color(0xFFCFC58C), Color(0xFF7F8A4A), 0.7f, 0.8f)
    LiaPresenceState.Encouraged -> LiaLeafPalette(Color(0xFFEEF8E6), Color(0xFFA0D592), Color(0xFF3F8F48), 0.85f, 0.9f)
    LiaPresenceState.Delighted -> LiaLeafPalette(Color(0xFFF2FAEA), Color(0xFFB2DCA6), Color(0xFF4E9655), 0.9f, 1f)
    else -> LiaLeafPalette(Color(0xFFEAF5E2), Color(0xFFA9D3A0), Color(0xFF4E9655), 0.8f, 0.85f)
}

/**
 * LIA — a single glass leaf with a calm face, light veins and a glowing seed (CR-001, ADR-028).
 * While thinking, pale leaves unfold behind her as a slowly turning rosette.
 * Supports all 7 emotional states, Thinking, Offline, Reduce Motion and TalkBack.
 * The face is hidden below [LiaFaceMinSize] or when [showFace] is false.
 */
@Composable
fun LiaAvatar(
    state: LiaPresenceState = LiaPresenceState.Idle,
    size: Dp = 44.dp,
    reduceMotion: Boolean = rememberReduceMotionEnabled(),
    showHalo: Boolean = true,
    modifier: Modifier = Modifier,
    showFace: Boolean = size >= LiaFaceMinSize,
    greeting: Boolean = false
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

    if (BuildConfig.NEW_NAV) {
        val pose = if (greeting) "hello" else liaPose(normalizedState)
        LiaPicture(pose, stateDescription, size, normalizedState == LiaPresenceState.Offline, modifier)
        return
    }

    val animateInfinitely = !reduceMotion && normalizedState != LiaPresenceState.Offline
    val infiniteTransition = rememberInfiniteTransition(label = "lia_presence")

    // Slow breathing sway for calm states.
    val breathPhase by if (animateInfinitely && (normalizedState == LiaPresenceState.Idle || normalizedState == LiaPresenceState.Encouraged)) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "lia_breath"
        )
    } else {
        remember { mutableFloatStateOf(0.5f) }
    }

    // Light flowing along the veins and the rosette turning.
    val flowPhase by if (animateInfinitely && (normalizedState == LiaPresenceState.Thinking || normalizedState == LiaPresenceState.Thoughtful)) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (normalizedState == LiaPresenceState.Thinking) 9000 else 12000,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "lia_flow"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    // Restrained pulse for Concerned (amber) and Uncertain (neutral).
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

    val shortMs = if (reduceMotion) 0 else 450
    val rosette by animateFloatAsState(
        targetValue = when (normalizedState) {
            LiaPresenceState.Thinking -> 1f
            LiaPresenceState.Thoughtful -> 0.45f
            else -> 0f
        },
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 600, easing = FastOutSlowInEasing),
        label = "lia_rosette"
    )
    val delighted by animateFloatAsState(
        targetValue = if (normalizedState == LiaPresenceState.Delighted) 1f else 0f,
        animationSpec = tween(durationMillis = shortMs, easing = FastOutSlowInEasing),
        label = "lia_delighted"
    )
    val tilt by animateFloatAsState(
        targetValue = when (normalizedState) {
            LiaPresenceState.Curious -> -8f
            LiaPresenceState.Concerned -> 9f
            else -> 0f
        },
        animationSpec = tween(durationMillis = shortMs, easing = FastOutSlowInEasing),
        label = "lia_tilt"
    )

    val palette = paletteFor(normalizedState)
    val haloColor = when (normalizedState) {
        LiaPresenceState.Offline -> Color.Transparent
        LiaPresenceState.Concerned -> CalmCoachColors.CautionAmber.copy(alpha = pulsePhase * 0.30f)
        LiaPresenceState.Uncertain -> Color(0xFF9EA99B).copy(alpha = pulsePhase * 0.22f)
        LiaPresenceState.Encouraged -> Color(0xFF8BC36A).copy(alpha = 0.22f + breathPhase * 0.16f)
        LiaPresenceState.Delighted -> Color(0xFF93CC72).copy(alpha = 0.34f)
        LiaPresenceState.Thinking, LiaPresenceState.Thoughtful -> Color(0xFF9EC478).copy(alpha = 0.26f)
        else -> Color(0xFF9EC478).copy(alpha = 0.14f + breathPhase * 0.12f)
    }

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = stateDescription },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Drawing space is 120×120 units; the leaf spans x 7..93 (+10 offset) and y 8..113.
            val u = minOf(this.size.width, this.size.height) / 120f
            val ox = (this.size.width - 120f * u) / 2f + 10f * u
            val oy = (this.size.height - 120f * u) / 2f
            fun p(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)

            if (showHalo && haloColor != Color.Transparent) {
                val r = 56f * u
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(haloColor, haloColor.copy(alpha = haloColor.alpha * 0.3f), Color.Transparent),
                        center = p(50f, 60f),
                        radius = r
                    ),
                    radius = r,
                    center = p(50f, 60f)
                )
            }

            if (rosette > 0.01f) {
                drawRosette(::p, u, rosette, flowPhase * 360f)
            }

            val sway = when {
                reduceMotion -> 0f
                normalizedState == LiaPresenceState.Idle -> (breathPhase - 0.5f) * 5f
                normalizedState == LiaPresenceState.Encouraged -> (breathPhase - 0.5f) * 4f
                else -> 0f
            }
            val leafScale = 1f - 0.22f * rosette + 0.05f * delighted
            val lift = -5f * u * delighted
            val base = p(50f, 104f)

            withTransform({
                translate(top = lift)
                rotate(degrees = sway + tilt, pivot = base)
                scale(scaleX = leafScale, scaleY = leafScale, pivot = p(50f, 62f))
            }) {
                drawLeaf(::p, u, palette, normalizedState, flowPhase, reduceMotion)
                if (showFace) drawFace(::p, u, normalizedState)
            }

            // Glowing seed at the base.
            val seedR = (if (normalizedState == LiaPresenceState.Thinking) 13f else 10f) * u
            val seedAlpha = if (normalizedState == LiaPresenceState.Thinking && !reduceMotion) {
                0.7f + 0.3f * abs(sin(flowPhase * Math.PI * 6)).toFloat()
            } else {
                palette.seed
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFF8DC).copy(alpha = seedAlpha),
                        Color(0xFFFFD978).copy(alpha = seedAlpha * 0.8f),
                        Color.Transparent
                    ),
                    center = p(50f, 113f),
                    radius = seedR
                ),
                radius = seedR,
                center = p(50f, 113f)
            )
            drawCircle(Color(0xFFFFF6CF).copy(alpha = seedAlpha), radius = 2.3f * u, center = p(50f, 113f))

            if (delighted > 0.01f) {
                val c = p(50f, 4f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFF8D6).copy(alpha = 0.9f * delighted), Color(0xFFC5E1A5).copy(alpha = 0.3f * delighted), Color.Transparent),
                        center = c,
                        radius = 12f * u
                    ),
                    radius = 12f * u,
                    center = c
                )
            }
        }
    }
}

/** Which of the four drawn poses of LIA stands for a presence state. */
internal fun liaPose(state: LiaPresenceState): String = when (state) {
    LiaPresenceState.Delighted, LiaPresenceState.Success, LiaPresenceState.Encouraged -> "happy"
    LiaPresenceState.Thinking, LiaPresenceState.Thoughtful, LiaPresenceState.Curious,
    LiaPresenceState.Uncertain, LiaPresenceState.Concerned, LiaPresenceState.Caution -> "think"
    LiaPresenceState.Idle, LiaPresenceState.Offline -> "calm"
}

@Composable
private fun LiaPicture(pose: String, description: String, size: Dp, faded: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val picture = remember(pose) {
        context.assets.open("lia/$pose.webp").use { BitmapFactory.decodeStream(it) }.asImageBitmap()
    }
    Image(
        bitmap = picture,
        contentDescription = null,
        colorFilter = if (faded) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null,
        filterQuality = FilterQuality.Medium,
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description }
    )
}

private fun leafPath(p: (Float, Float) -> Offset): Path = Path().apply {
    val a = p(50f, 8f); val c1 = p(93f, 52f); val b = p(50f, 104f); val c2 = p(7f, 52f)
    moveTo(a.x, a.y)
    quadraticTo(c1.x, c1.y, b.x, b.y)
    quadraticTo(c2.x, c2.y, a.x, a.y)
    close()
}

private fun DrawScope.drawRosette(p: (Float, Float) -> Offset, u: Float, amount: Float, turnDeg: Float) {
    val pivot = p(50f, 60f)
    for (i in 0 until 5) {
        rotate(degrees = 36f + 72f * i + turnDeg, pivot = pivot) {
            val petal = Path().apply {
                val s = p(50f, 60f); val c1 = p(35f, 42f); val tip = p(50f, 18f); val c2 = p(65f, 42f)
                moveTo(s.x, s.y)
                quadraticTo(c1.x, c1.y, tip.x, tip.y)
                quadraticTo(c2.x, c2.y, s.x, s.y)
                close()
            }
            withTransform({ scale(amount, amount, pivot) }) {
                drawPath(
                    petal,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFE3F1DC).copy(alpha = 0.95f), Color(0xFF94C68E).copy(alpha = 0.85f)),
                        startY = p(0f, 18f).y,
                        endY = p(0f, 60f).y
                    )
                )
                drawPath(petal, color = Color.White.copy(alpha = 0.8f), style = Stroke(width = 0.8f * u))
            }
        }
    }
}

private fun DrawScope.drawLeaf(
    p: (Float, Float) -> Offset,
    u: Float,
    palette: LiaLeafPalette,
    state: LiaPresenceState,
    flowPhase: Float,
    reduceMotion: Boolean
) {
    // Stem
    drawLine(Color(0xFF5E9E62), p(50f, 102f), p(50f, 113f), strokeWidth = 2.6f * u, cap = StrokeCap.Round)

    val leaf = leafPath(p)
    drawPath(
        leaf,
        brush = Brush.linearGradient(
            colors = listOf(palette.light, palette.mid, palette.deep),
            start = p(35f, 8f),
            end = p(65f, 104f)
        )
    )
    drawPath(leaf, color = Color(0x5936703E), style = Stroke(width = 0.8f * u))

    // Glass highlights
    val shine = Path().apply {
        val a = p(50f, 14f); val c = p(31f, 36f); val b = p(31f, 58f); val c2 = p(38f, 34f); val d = p(50f, 18f)
        moveTo(a.x, a.y)
        quadraticTo(c.x, c.y, b.x, b.y)
        quadraticTo(c2.x, c2.y, d.x, d.y)
        close()
    }
    drawPath(shine, color = Color.White.copy(alpha = if (state == LiaPresenceState.Offline) 0.25f else 0.5f))
    val streak = Path().apply {
        val a = p(66f, 70f); val c = p(62f, 86f); val b = p(52f, 97f)
        moveTo(a.x, a.y)
        quadraticTo(c.x, c.y, b.x, b.y)
    }
    drawPath(streak, color = Color.White.copy(alpha = 0.35f), style = Stroke(width = 2f * u, cap = StrokeCap.Round))

    // Veins: the midrib breaks around the face area.
    val shimmer = if ((state == LiaPresenceState.Thinking || state == LiaPresenceState.Thoughtful) && !reduceMotion) {
        0.55f + 0.45f * abs(sin(flowPhase * Math.PI * 8)).toFloat()
    } else {
        1f
    }
    val vein = Color.White.copy(alpha = palette.vein * shimmer)
    val w = 1f * u
    drawLine(vein, p(50f, 16f), p(50f, 44f), strokeWidth = w, cap = StrokeCap.Round)
    drawLine(vein, p(50f, 74f), p(50f, 100f), strokeWidth = w, cap = StrokeCap.Round)
    fun curve(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float) {
        val path = Path().apply {
            val a = p(x0, y0); val c = p(cx, cy); val b = p(x1, y1)
            moveTo(a.x, a.y)
            quadraticTo(c.x, c.y, b.x, b.y)
        }
        drawPath(path, color = vein, style = Stroke(width = w, cap = StrokeCap.Round))
    }
    curve(50f, 84f, 41f, 79f, 35f, 72f)
    curve(50f, 92f, 59f, 87f, 65f, 80f)
    curve(50f, 30f, 44f, 27f, 40f, 22f)
    curve(50f, 36f, 57f, 33f, 61f, 28f)
}

private fun DrawScope.drawFace(p: (Float, Float) -> Offset, u: Float, state: LiaPresenceState) {
    val ink = Color(0xFF1F3D2A)
    fun arc(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float, width: Float = 1.7f) {
        val path = Path().apply {
            val a = p(x0, y0); val c = p(cx, cy); val b = p(x1, y1)
            moveTo(a.x, a.y)
            quadraticTo(c.x, c.y, b.x, b.y)
        }
        drawPath(path, color = ink, style = Stroke(width = width * u, cap = StrokeCap.Round))
    }
    fun eye(cx: Float, cy: Float, rx: Float, ry: Float) {
        drawOval(ink, topLeft = p(cx - rx, cy - ry), size = Size(2 * rx * u, 2 * ry * u))
        drawCircle(Color.White, radius = 1f * u, center = p(cx + 1f, cy - 1.4f))
    }

    when (state) {
        LiaPresenceState.Thinking, LiaPresenceState.Thoughtful -> {
            arc(39.5f, 57f, 42f, 55f, 44.5f, 57f, 1.8f)
            arc(55.5f, 57f, 58f, 55f, 60.5f, 57f, 1.8f)
            arc(46.5f, 65f, 50f, 66.5f, 53.5f, 65f, 1.5f)
        }
        LiaPresenceState.Delighted -> {
            arc(39f, 58f, 42f, 53f, 45f, 58f, 1.9f)
            arc(55f, 58f, 58f, 53f, 61f, 58f, 1.9f)
            val mouth = Path().apply {
                val a = p(44.5f, 63.5f); val c = p(50f, 71f); val b = p(55.5f, 63.5f); val c2 = p(50f, 66f)
                moveTo(a.x, a.y)
                quadraticTo(c.x, c.y, b.x, b.y)
                quadraticTo(c2.x, c2.y, a.x, a.y)
                close()
            }
            drawPath(mouth, color = ink)
        }
        LiaPresenceState.Concerned -> {
            eye(42f, 58f, 2.6f, 3.3f)
            eye(58f, 58f, 2.6f, 3.3f)
            drawLine(ink, p(38f, 51.5f), p(44.5f, 53.5f), strokeWidth = 1.5f * u, cap = StrokeCap.Round)
            drawLine(ink, p(62f, 51.5f), p(55.5f, 53.5f), strokeWidth = 1.5f * u, cap = StrokeCap.Round)
            arc(46f, 67f, 50f, 64f, 54f, 67f, 1.5f)
        }
        LiaPresenceState.Uncertain -> {
            eye(42f, 57f, 2.3f, 2.9f)
            eye(58f, 57f, 2.3f, 2.9f)
            drawLine(ink, p(46.5f, 65.5f), p(53.5f, 65.5f), strokeWidth = 1.5f * u, cap = StrokeCap.Round)
        }
        LiaPresenceState.Offline -> {
            drawLine(ink.copy(alpha = 0.6f), p(39.5f, 57f), p(44.5f, 57f), strokeWidth = 1.6f * u, cap = StrokeCap.Round)
            drawLine(ink.copy(alpha = 0.6f), p(55.5f, 57f), p(60.5f, 57f), strokeWidth = 1.6f * u, cap = StrokeCap.Round)
            drawLine(ink.copy(alpha = 0.6f), p(47f, 65.5f), p(53f, 65.5f), strokeWidth = 1.4f * u, cap = StrokeCap.Round)
        }
        LiaPresenceState.Curious -> {
            eye(42f, 56.5f, 2.9f, 3.8f)
            eye(58f, 56.5f, 2.9f, 3.8f)
            drawOval(ink, topLeft = p(48f, 63f), size = Size(4f * u, 4.2f * u))
        }
        else -> {
            eye(42f, 57f, 2.7f, 3.5f)
            eye(58f, 57f, 2.7f, 3.5f)
            arc(45.5f, 64.5f, 50f, 68f, 54.5f, 64.5f, 1.6f)
        }
    }

    if (state != LiaPresenceState.Offline && state != LiaPresenceState.Uncertain) {
        val blush = Color(0xFFF2A08A).copy(alpha = 0.45f)
        drawOval(blush, topLeft = p(32.9f, 61f), size = Size(7.2f * u, 4f * u))
        drawOval(blush, topLeft = p(59.9f, 61f), size = Size(7.2f * u, 4f * u))
    }
}
