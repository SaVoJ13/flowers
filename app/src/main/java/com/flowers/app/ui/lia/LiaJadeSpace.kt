package com.flowers.app.ui.lia

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.flowers.app.R
import com.flowers.app.ui.components.calmForestColor
import com.flowers.app.ui.components.calmMutedSurfaceColor
import com.flowers.app.ui.components.rememberReduceMotionEnabled
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiaJadeSpace(
    chats: List<LiaSpaceChat>,
    onNewChat: () -> Unit,
    onOpenChat: (LiaSpaceChat) -> Unit
) {
    val baseColor = liaBackdropBaseColor()
    val dark = baseColor.luminance() < 0.5f
    val colors = MaterialTheme.colorScheme
    val forest = calmForestColor()
    val reducedMotion = rememberReduceMotionEnabled()
    var paused by rememberSaveable { mutableStateOf(false) }
    var historyOpen by rememberSaveable { mutableStateOf(false) }
    var touchCount by remember { mutableIntStateOf(0) }
    var touched by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var foreground by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            foreground = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val motionEnabled = foreground && !paused && !reducedMotion && !historyOpen
    val pulse = remember { Animatable(0f) }
    var lastAnimatedTouch by remember { mutableIntStateOf(0) }
    LaunchedEffect(touchCount, motionEnabled) {
        val newTouch = touchCount != lastAnimatedTouch
        lastAnimatedTouch = touchCount
        pulse.snapTo(0f)
        if (!newTouch || !motionEnabled) return@LaunchedEffect
        pulse.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(touchCount) {
        if (touchCount == 0) return@LaunchedEffect
        touched = true
        delay(1700)
        touched = false
    }
    val phase = if (motionEnabled) {
        rememberInfiniteTransition(label = "jade light").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(5600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "ambient reflections"
        )
    } else rememberUpdatedState(0.5f)

    BoxWithConstraints(Modifier.fillMaxSize().background(baseColor).testTag("lia_space")) {
        val compact = maxHeight < 320.dp * LocalDensity.current.fontScale
        val layerAlpha = if (dark) 0.72f else 0.90f
        val sway = if (motionEnabled) (phase.value - 0.5f) * 2f else 0f
        val leftLeafRotation = sway * 1.45f
        val rightLeafRotation = -sway * 1.15f
        val flash = if (motionEnabled) kotlin.math.sin(pulse.value * Math.PI).toFloat() else 0f
        val baseGlowAlpha = if (motionEnabled) (0.65f + 0.35f * phase.value + 0.20f * flash).coerceAtMost(1f) else 0.80f

        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val imgScale = maxOf(boxW / 941f, boxH / 1672f)
        val drawnW = 941f * imgScale
        val drawnH = 1672f * imgScale
        val offsetX = (boxW - drawnW) * 0.5f
        val offsetY = (boxH - drawnH) * 0.5f
        val leftOrigin = TransformOrigin(
            pivotFractionX = (offsetX + 0.4759f * drawnW) / boxW,
            pivotFractionY = (offsetY + 0.5013f * drawnH) / boxH
        )
        val rightOrigin = TransformOrigin(
            pivotFractionX = (offsetX + 0.5112f * drawnW) / boxW,
            pivotFractionY = (offsetY + 0.5008f * drawnH) / boxH
        )
        val forkSplitX = offsetX + 0.494f * drawnW
        val forkCenter = Offset(offsetX + 0.494f * drawnW, offsetY + 0.501f * drawnH)
        val leafMaxRadius = 0.56f * drawnW

        // Layer 3: Stem with attachment points
        Image(
            painter = painterResource(R.drawable.lia_layer_stem),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
            alpha = layerAlpha
        )

        // Layer 1 + Left Vein Highlight: Left leaf rotating around its stem attachment point
        Box(
            Modifier.matchParentSize().graphicsLayer {
                rotationZ = leftLeafRotation
                transformOrigin = leftOrigin
            }
        ) {
            Image(
                painter = painterResource(R.drawable.lia_layer_left_leaf),
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                alpha = layerAlpha
            )
            LiaLeafVeinHighlight(
                clipLeftHalf = true,
                forkSplitX = forkSplitX,
                forkCenter = forkCenter,
                maxRadius = leafMaxRadius,
                pulseProgress = if (motionEnabled) pulse.value else 0f,
                flash = flash,
                baseAlpha = layerAlpha
            )
        }

        // Layer 2 + Right Vein Highlight: Right leaf rotating around its stem attachment point
        Box(
            Modifier.matchParentSize().graphicsLayer {
                rotationZ = rightLeafRotation
                transformOrigin = rightOrigin
            }
        ) {
            Image(
                painter = painterResource(R.drawable.lia_layer_right_leaf),
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                alpha = layerAlpha
            )
            LiaLeafVeinHighlight(
                clipLeftHalf = false,
                forkSplitX = forkSplitX,
                forkCenter = forkCenter,
                maxRadius = leafMaxRadius,
                pulseProgress = if (motionEnabled) pulse.value else 0f,
                flash = flash,
                baseAlpha = layerAlpha
            )
        }

        // Layer 5: Warm glow at the base of the stem
        Image(
            painter = painterResource(R.drawable.lia_layer_base_glow),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
            alpha = baseGlowAlpha
        )
        Box(
            Modifier.matchParentSize().drawWithCache {
                val leftReflection = Brush.radialGradient(
                    listOf(Color(0xFFACF9BA), Color.Transparent),
                    center = Offset(size.width * 0.21f, size.height * 0.39f),
                    radius = size.width * 0.38f
                )
                val rightReflection = Brush.radialGradient(
                    listOf(Color(0xFFD8FFC7), Color.Transparent),
                    center = Offset(size.width * 0.76f, size.height * 0.30f),
                    radius = size.width * 0.48f
                )
                val seedLight = Brush.radialGradient(
                    listOf(Color(0xFFFFDB83), Color.Transparent),
                    center = Offset(size.width * 0.49f, size.height * 0.63f),
                    radius = size.width * 0.20f
                )
                val vignette = Brush.verticalGradient(
                    0f to baseColor,
                    0.29f to Color.Transparent,
                    0.62f to Color.Transparent,
                    0.93f to baseColor,
                    1f to baseColor
                )
                onDrawBehind {
                    val light = phase.value
                    val flash = if (motionEnabled) kotlin.math.sin(pulse.value * Math.PI).toFloat() else 0f
                    drawRect(leftReflection, alpha = 0.025f + 0.08f * (1f - light), blendMode = BlendMode.Screen)
                    drawRect(rightReflection, alpha = 0.025f + 0.10f * light + 0.10f * flash, blendMode = BlendMode.Screen)
                    drawRect(seedLight, alpha = 0.025f + 0.08f * light + 0.26f * flash, blendMode = BlendMode.Screen)
                    drawRect(vignette)
                }
            }
        )
        val contentModifier = if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier
        Column(Modifier.fillMaxSize().statusBarsPadding().then(contentModifier).padding(horizontal = 20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.lia_title),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground
                    )
                    Text(stringResource(R.string.lia_jade_caption), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                if (!reducedMotion) {
                    Surface(shape = CircleShape, color = baseColor, border = BorderStroke(1.dp, colors.outlineVariant)) {
                        IconButton(onClick = { paused = !paused }) {
                            Icon(
                                if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                stringResource(if (paused) R.string.lia_jade_resume else R.string.lia_jade_pause),
                                tint = colors.onSurface
                            )
                        }
                    }
                }
            }
            val touchLabel = stringResource(R.string.lia_jade_touch)
            val touchArea = if (compact) Modifier.height(56.dp) else Modifier.weight(1f)
            Box(
                touchArea.fillMaxWidth()
                    .semantics { contentDescription = touchLabel }
                    .clickable(interactionSource = null, indication = null, role = Role.Button, onClickLabel = touchLabel) { touchCount += 1 }
                    .testTag("lia_jade_touch")
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onNewChat,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("lia_space_new_chat"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = forest, contentColor = colors.onPrimary)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.lia_space_new_chat), textAlign = TextAlign.Center)
                }
                OutlinedButton(
                    onClick = { historyOpen = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("lia_space_history"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.outline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = baseColor,
                        contentColor = forest
                    )
                ) {
                    Icon(Icons.Default.History, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.lia_jade_previous_chats), textAlign = TextAlign.Center)
                }
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 31.dp), contentAlignment = Alignment.Center) {
                if (touched) Text(stringResource(R.string.lia_jade_greeting), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
        }
    }

    if (historyOpen) {
        ModalBottomSheet(
            onDismissRequest = { historyOpen = false },
            containerColor = calmMutedSurfaceColor(),
            contentColor = colors.onSurface,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 600.dp).testTag("lia_space_history_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.lia_jade_previous_chats), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = { historyOpen = false }) {
                            Icon(Icons.Default.Close, stringResource(R.string.chat_dialog_cancel))
                        }
                    }
                }
                if (chats.isEmpty()) item { Text(stringResource(R.string.lia_space_empty)) }
                items(chats) { chat ->
                    LiaSpaceChatRow(chat) {
                        historyOpen = false
                        onOpenChat(chat)
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.LiaLeafVeinHighlight(
    clipLeftHalf: Boolean,
    forkSplitX: Float,
    forkCenter: Offset,
    maxRadius: Float,
    pulseProgress: Float,
    flash: Float,
    baseAlpha: Float
) {
    val restingAlpha = 0.30f * baseAlpha
    // Resting soft veins
    Image(
        painter = painterResource(R.drawable.lia_layer_vein_highlight),
        contentDescription = null,
        modifier = Modifier
            .matchParentSize()
            .drawWithContent {
                if (clipLeftHalf) clipRect(right = forkSplitX) { this@drawWithContent.drawContent() }
                else clipRect(left = forkSplitX) { this@drawWithContent.drawContent() }
            },
        contentScale = ContentScale.Crop,
        alpha = restingAlpha
    )
    // Touch-triggered highlight wave gliding along the veins
    if (flash > 0.01f) {
        Image(
            painter = painterResource(R.drawable.lia_layer_vein_highlight),
            contentDescription = null,
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    if (clipLeftHalf) clipRect(right = forkSplitX) { this@drawWithContent.drawContent() }
                    else clipRect(left = forkSplitX) { this@drawWithContent.drawContent() }
                    val waveRadius = (maxRadius * (0.15f + 0.95f * pulseProgress)).coerceAtLeast(1f)
                    val band = Brush.radialGradient(
                        0.0f to Color.White.copy(alpha = 0.15f * flash),
                        0.55f to Color.White.copy(alpha = 0.65f * flash),
                        0.82f to Color.White.copy(alpha = 1.0f * flash),
                        1.0f to Color.Transparent,
                        center = forkCenter,
                        radius = waveRadius
                    )
                    drawRect(brush = band, blendMode = BlendMode.DstIn)
                },
            contentScale = ContentScale.Crop,
            alpha = (0.78f * baseAlpha).coerceAtMost(1f)
        )
    }
}
