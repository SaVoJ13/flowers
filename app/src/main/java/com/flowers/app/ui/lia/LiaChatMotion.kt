package com.flowers.app.ui.lia

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.flowers.app.R
import com.flowers.app.domain.lia.RecoveryStepStatus
import com.flowers.app.ui.components.LiaAvatar
import com.flowers.app.ui.components.LiaPresenceState
import com.flowers.app.ui.components.calmForestColor
import com.flowers.app.ui.components.calmMutedSurfaceColor
import com.flowers.app.ui.components.rememberReduceMotionEnabled
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* ------------------------------------------------------------------------------------------
 * Motion and reactions of LIA in chats (CR-001, ADR-028).
 * Everything here is presentation only: no data, AI or Room behaviour changes.
 * All motion is skipped when the system "remove animations" setting is on.
 * ------------------------------------------------------------------------------------------ */

/** Short-lived reactions LIA shows in the chat header after the person's actions. */
enum class LiaChatReaction(val state: LiaPresenceState, val durationMs: Long) {
    /**
     * The person rated a reply as helpful or finished a plan step. Shown as ENCOURAGED: DELIGHTED stays
     * reserved for real plant growth or confirmed recovery (LIA_PERSONA.md §4).
     */
    Pleased(LiaPresenceState.Encouraged, 1800L),
    /** A smaller positive moment, e.g. a suggested action was saved. */
    Encouraged(LiaPresenceState.Encouraged, 1600L),
    /** The reply did not help: LIA takes a moment to reconsider. */
    Reconsidering(LiaPresenceState.Thoughtful, 2200L),
    /** A photo was attached or a step was skipped: LIA looks with interest. */
    Interested(LiaPresenceState.Curious, 1600L)
}

/**
 * Header state priority: a running request or connection state from the view model wins,
 * then a short reaction, then "listening" while the person types, then the base state.
 */
fun resolveLiaHeaderState(
    base: LiaPresenceState,
    reaction: LiaChatReaction?,
    isTyping: Boolean
): LiaPresenceState = when {
    base == LiaPresenceState.Thinking || base == LiaPresenceState.Offline -> base
    reaction != null -> reaction.state
    isTyping -> LiaPresenceState.Curious
    else -> base
}

/** Holds the current short reaction; a new reaction replaces the previous one. */
@Stable
class LiaReactionController internal constructor(private val scope: CoroutineScope) {
    var current: LiaChatReaction? by mutableStateOf(null)
        private set
    private var job: Job? = null

    fun react(reaction: LiaChatReaction) {
        job?.cancel()
        current = reaction
        job = scope.launch {
            delay(reaction.durationMs)
            current = null
        }
    }
}

@Composable
fun rememberLiaReactionController(): LiaReactionController {
    val scope = rememberCoroutineScope()
    return remember(scope) { LiaReactionController(scope) }
}

/**
 * Decides which messages may play an entrance animation: only messages that arrive while the chat
 * is open. History that is already there when the chat opens, or items that scroll back into view,
 * appear without motion.
 */
class LiaMessageEntranceTracker {
    private val seen = HashSet<Any>()
    var primed: Boolean = false
        private set

    /** Records the history present when the chat opened. Later calls do nothing. */
    fun prime(existingIds: Collection<Any>) {
        if (primed) return
        seen.addAll(existingIds)
        primed = true
    }

    /** True exactly once for a message that appeared after [prime]. */
    fun shouldAnimate(id: Any): Boolean = primed && seen.add(id)

    /**
     * Same as [shouldAnimate], but also requires the message to be fresh. This guards against
     * history that loads after the chat screen has already been primed with an empty list.
     */
    fun shouldAnimate(id: Any, timestampMillis: Long, nowMillis: Long): Boolean =
        primed && (nowMillis - timestampMillis) in 0L..RECENT_MESSAGE_MS && seen.add(id)

    companion object {
        const val RECENT_MESSAGE_MS = 15_000L
    }
}

@Composable
fun rememberLiaMessageEntranceTracker(): LiaMessageEntranceTracker = remember { LiaMessageEntranceTracker() }

/**
 * Gentle entrance for a new chat message: fade, short rise and a slight grow from the speaker's side.
 * LIA's replies grow from the bottom-left, the person's messages from the bottom-right.
 */
fun Modifier.liaMessageEntrance(animate: Boolean, fromUser: Boolean): Modifier = composed {
    val reduceMotion = rememberReduceMotionEnabled()
    val run = animate && !reduceMotion
    val progress = remember { Animatable(if (run) 0f else 1f) }
    LaunchedEffect(run) {
        if (run) progress.animateTo(1f, tween(durationMillis = if (fromUser) 260 else 380, easing = FastOutSlowInEasing))
    }
    val rise = with(LocalDensity.current) { 18.dp.toPx() }
    graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * rise
        val scale = 0.94f + 0.06f * p
        scaleX = scale
        scaleY = scale
        transformOrigin = if (fromUser) TransformOrigin(1f, 1f) else TransformOrigin(0f, 1f)
    }
}

/** Small spring "pop" for a control the person just pressed (rating, action). */
@Composable
fun rememberLiaPopScale(active: Boolean): Float {
    val reduceMotion = rememberReduceMotionEnabled()
    var popped by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active && !reduceMotion) {
            popped = true
            delay(140)
            popped = false
        }
    }
    val scale by animateFloatAsState(
        targetValue = if (popped) 1.28f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "lia_pop"
    )
    return scale
}

/** Tint that eases between rating colours instead of jumping. */
@Composable
fun animatedLiaTint(target: Color): Color =
    animateColorAsState(targetValue = target, animationSpec = tween(220), label = "lia_tint").value

/**
 * LIA is thinking: the avatar unfolds its rosette, three soft dots breathe after the text,
 * and after a while the text changes to show the request is still alive.
 */
@Composable
fun LiaThinkingRow(
    text: String,
    modifier: Modifier = Modifier,
    avatarSize: androidx.compose.ui.unit.Dp = 72.dp
) {
    val reduceMotion = rememberReduceMotionEnabled()
    var longWait by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LIA_LONG_THINKING_MS)
        longWait = true
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = calmMutedSurfaceColor().copy(alpha = 0.78f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lia_thinking_row")
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiaAvatar(state = LiaPresenceState.Thinking, size = avatarSize, showHalo = false)
            Column(Modifier.weight(1f)) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (longWait) {
                    Text(
                        text = stringResource(R.string.lia_thinking_long),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.testTag("lia_thinking_long")
                    )
                }
            }
            LiaThinkingDots(reduceMotion)
        }
    }
}

internal const val LIA_LONG_THINKING_MS = 8_000L

@Composable
private fun LiaThinkingDots(reduceMotion: Boolean) {
    val forest = calmForestColor()
    if (reduceMotion) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(3) { Box(Modifier.size(6.dp).clip(CircleShape).background(forest.copy(alpha = 0.45f))) }
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "lia_dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1200, easing = androidx.compose.animation.core.LinearEasing), RepeatMode.Restart),
        label = "lia_dots_phase"
    )
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            // Each dot brightens and lifts slightly in turn.
            val d = ((phase - i + 3f) % 3f)
            val k = if (d < 1f) kotlin.math.sin(d * Math.PI).toFloat() else 0f
            Box(
                Modifier
                    .graphicsLayer { translationY = -3.dp.toPx() * k }
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(forest.copy(alpha = 0.3f + 0.6f * k))
            )
        }
    }
}

/** Segmented progress of a recovery plan: completed steps fill in with a soft ease. */
@Composable
fun LiaPlanProgressSegments(
    statuses: List<RecoveryStepStatus>,
    modifier: Modifier = Modifier
) {
    val forest = calmForestColor()
    val empty = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val skipped = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    Row(
        modifier = modifier.fillMaxWidth().testTag("lia_plan_progress"),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        statuses.forEach { status ->
            val target = when (status) {
                RecoveryStepStatus.COMPLETED -> forest
                RecoveryStepStatus.SKIPPED -> skipped
                else -> empty
            }
            val color by animateColorAsState(target, tween(450, easing = FastOutSlowInEasing), label = "lia_plan_segment")
            Box(
                Modifier
                    .weight(1f)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}
