package com.flowers.app.ui.lia

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.flowers.app.R
import com.flowers.app.ui.components.rememberReduceMotionEnabled
import kotlinx.coroutines.delay

internal val LiaJadeBackdrop = Color(0xFF0A211F)
internal val LiaJadeText = Color(0xFFE9F4E6)
private val jadeMuted = Color(0xFFC9DFD1)
private val jadeAction = Color(0xFFE5EFCE)
private val jadeLine = Color(0xFF55796C)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiaJadeSpace(
    chats: List<LiaSpaceChat>,
    onNewChat: () -> Unit,
    onOpenChat: (LiaSpaceChat) -> Unit
) {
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
    val windowController = ViewCompat.getWindowInsetsController(LocalView.current)
    DisposableEffect(windowController) {
        val oldStatus = windowController?.isAppearanceLightStatusBars
        val oldNavigation = windowController?.isAppearanceLightNavigationBars
        windowController?.isAppearanceLightStatusBars = false
        windowController?.isAppearanceLightNavigationBars = false
        onDispose {
            oldStatus?.let { windowController?.isAppearanceLightStatusBars = it }
            oldNavigation?.let { windowController?.isAppearanceLightNavigationBars = it }
        }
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
    } else rememberUpdatedState(0.35f)

    BoxWithConstraints(Modifier.fillMaxSize().background(LiaJadeBackdrop).testTag("lia_space")) {
        val compact = maxHeight < 320.dp * LocalDensity.current.fontScale
        Image(
            painter = painterResource(R.drawable.lia_jade_space),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop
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
                    0f to LiaJadeBackdrop.copy(alpha = 0.55f),
                    0.22f to Color.Transparent,
                    0.58f to Color.Transparent,
                    0.84f to LiaJadeBackdrop.copy(alpha = 0.85f),
                    1f to LiaJadeBackdrop
                )
                onDrawBehind {
                    val light = phase.value
                    val flash = if (motionEnabled) kotlin.math.sin(pulse.value * Math.PI).toFloat() else 0f
                    drawRect(leftReflection, alpha = 0.05f + 0.13f * (1f - light), blendMode = BlendMode.Screen)
                    drawRect(rightReflection, alpha = 0.05f + 0.16f * light + 0.18f * flash, blendMode = BlendMode.Screen)
                    drawRect(seedLight, alpha = 0.04f + 0.12f * light + 0.34f * flash, blendMode = BlendMode.Screen)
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
                        fontFamily = FontFamily.Serif,
                        color = LiaJadeText
                    )
                    Text(stringResource(R.string.lia_jade_caption), style = MaterialTheme.typography.bodySmall, color = jadeMuted)
                }
                if (!reducedMotion) {
                    Surface(shape = CircleShape, color = LiaJadeBackdrop.copy(alpha = 0.7f), border = androidx.compose.foundation.BorderStroke(1.dp, jadeLine)) {
                        IconButton(onClick = { paused = !paused }) {
                            Icon(
                                if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                stringResource(if (paused) R.string.lia_jade_resume else R.string.lia_jade_pause),
                                tint = LiaJadeText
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
                    colors = ButtonDefaults.buttonColors(containerColor = jadeAction, contentColor = Color(0xFF183526))
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.lia_space_new_chat), textAlign = TextAlign.Center)
                }
                OutlinedButton(
                    onClick = { historyOpen = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("lia_space_history"),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, jadeLine),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFF133631),
                        contentColor = LiaJadeText
                    )
                ) { Text(stringResource(R.string.lia_jade_previous_chats), textAlign = TextAlign.Center) }
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 31.dp), contentAlignment = Alignment.Center) {
                if (touched) Text(stringResource(R.string.lia_jade_greeting), style = MaterialTheme.typography.labelMedium, color = jadeMuted)
            }
        }
    }

    if (historyOpen) {
        val base = MaterialTheme.colorScheme
        MaterialTheme(colorScheme = base.copy(surface = Color(0xFF193A33), onSurface = LiaJadeText, onSurfaceVariant = jadeMuted)) {
            ModalBottomSheet(
                onDismissRequest = { historyOpen = false },
                containerColor = Color(0xFF102E2A),
                contentColor = LiaJadeText,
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
}
