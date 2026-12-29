package com.flowers.app.ui.lia

import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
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
import com.flowers.app.ui.components.LiaAvatar
import com.flowers.app.ui.components.LiaPresenceState
import com.flowers.app.ui.components.calmForestColor
import com.flowers.app.ui.components.calmMutedSurfaceColor
import com.flowers.app.ui.components.rememberReduceMotionEnabled
import kotlinx.coroutines.delay


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiaJadeSpace(
    chats: List<LiaSpaceChat>,
    onNewChat: () -> Unit,
    onOpenChat: (LiaSpaceChat) -> Unit,
    onOpenSettings: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val baseColor = liaBackdropBaseColor()
    val dark = baseColor.luminance() < 0.5f
    val colors = MaterialTheme.colorScheme
    val forest = calmForestColor()
    val reducedMotion = rememberReduceMotionEnabled()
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
    val motionEnabled = foreground && !reducedMotion && !historyOpen
    LaunchedEffect(touchCount) {
        if (touchCount == 0) return@LaunchedEffect
        touched = true
        delay(1700)
        touched = false
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(baseColor).testTag("lia_space")) {
        val compact = maxHeight < 320.dp * LocalDensity.current.fontScale
        val liaSize = (maxWidth * 0.46f).coerceIn(140.dp, 220.dp)
        // Soft light behind LIA: "light glass" backdrop (CR-001).
        Box(
            Modifier.matchParentSize().drawWithCache {
                val sage = Brush.radialGradient(
                    listOf(Color(0xFFD8EBCB).copy(alpha = if (dark) 0.10f else 0.75f), Color.Transparent),
                    center = Offset(size.width * 0.18f, size.height * 0.22f),
                    radius = size.width * 0.62f
                )
                val fresh = Brush.radialGradient(
                    listOf(Color(0xFFE9F1D6).copy(alpha = if (dark) 0.08f else 0.85f), Color.Transparent),
                    center = Offset(size.width * 0.86f, size.height * 0.36f),
                    radius = size.width * 0.55f
                )
                val warm = Brush.radialGradient(
                    listOf(Color(0xFFFFF1CF).copy(alpha = if (dark) 0.06f else 0.55f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.32f),
                    radius = size.width * 0.42f
                )
                onDrawBehind {
                    drawRect(sage)
                    drawRect(fresh)
                    drawRect(warm)
                }
            }
        )
        val contentModifier = if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier
        Column(Modifier.fillMaxSize().statusBarsPadding().then(contentModifier).padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Top) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("lia_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.chat_navigate_back), tint = forest)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.lia_title),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground
                    )
                    Text(stringResource(R.string.lia_jade_caption), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("lia_space_settings")) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.lia_settings_title), tint = forest)
                }
            }
            val touchLabel = stringResource(R.string.lia_jade_touch)
            val touchArea = if (compact) Modifier.height(56.dp) else Modifier.weight(1f)
            Box(
                touchArea.fillMaxWidth()
                    .semantics { contentDescription = touchLabel }
                    .clickable(interactionSource = null, indication = null, role = Role.Button, onClickLabel = touchLabel) { touchCount += 1 }
                    .testTag("lia_jade_touch"),
                contentAlignment = Alignment.Center
            ) {
                LiaAvatar(
                    state = if (touched) LiaPresenceState.Delighted else LiaPresenceState.Idle,
                    size = if (compact) 48.dp else liaSize,
                    reduceMotion = !motionEnabled
                )
            }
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
