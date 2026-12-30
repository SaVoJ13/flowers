package com.flowers.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.ui.components.LiaAvatar
import com.flowers.app.ui.today.TodayUiState
import com.flowers.app.ui.today.TodayViewModel

/** What the first-run tips point at, in the order they are shown (CR-006 N01, coins off). */
internal enum class TourTarget(val text: Int) {
    LIA(R.string.tip_lia),
    TODAY(R.string.tip_today),
    PLANTS(R.string.tip_plants),
    ASK(R.string.tip_ask),
    PROFILE(R.string.tip_profile),
    POISON(R.string.tip_poison)
}

internal object Intro {
    /** Not decided yet: a new person gets the introduction, an updating one a single hint. */
    const val UNSET = -1
    const val WINDOW = 0
    val FIRST_PLANT = TourTarget.entries.size + 1
    const val DONE = 100
}

internal val LocalTourAnchors = compositionLocalOf<SnapshotStateMap<TourTarget, Rect>?> { null }

internal fun Modifier.tourTarget(target: TourTarget): Modifier = composed {
    val anchors = LocalTourAnchors.current
    if (anchors == null) this else onGloballyPositioned { anchors[target] = it.boundsInRoot() }
}

/** The garden with the introduction on top while it is due. */
@Composable
internal fun GardenWithIntro(
    viewModel: TodayViewModel,
    preferences: UserPreferences,
    onAddPlant: () -> Unit,
    garden: @Composable () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var step by remember { mutableIntStateOf(preferences.introStep) }
    fun go(next: Int) {
        preferences.introStep = next
        step = next
    }
    val hasPlants = state.allPlants.isNotEmpty()
    LaunchedEffect(state.isLoading, step) {
        if (!state.isLoading && step == Intro.UNSET && !hasPlants) go(Intro.WINDOW)
    }

    when {
        step == Intro.DONE -> garden()
        state.isLoading -> garden()
        step == Intro.UNSET -> {
            garden()
            if (hasPlants) UpgradeHint(onDismiss = { go(Intro.DONE) }, onShow = { go(Intro.WINDOW) })
        }
        step == Intro.WINDOW -> LiaHello(onShow = { go(1) }, onSkip = { go(Intro.DONE) })
        step < Intro.FIRST_PLANT -> Tour(
            index = step - 1,
            onBack = { go(step - 1) },
            onNext = { go(if (step == TourTarget.entries.size && hasPlants) Intro.DONE else step + 1) },
            onSkip = { go(Intro.DONE) }
        )
        else -> {
            garden()
            AlertDialog(
                onDismissRequest = { go(Intro.DONE) },
                title = { Text(stringResource(R.string.intro_first_title)) },
                confirmButton = {
                    TextButton(onClick = { go(Intro.DONE); onAddPlant() }, modifier = Modifier.testTag("intro_add")) {
                        Text(stringResource(R.string.garden_add_plant))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { go(Intro.DONE) }, modifier = Modifier.testTag("intro_later")) {
                        Text(stringResource(R.string.intro_later))
                    }
                }
            )
        }
    }
}

@Composable
private fun UpgradeHint(onDismiss: () -> Unit, onShow: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { LiaAvatar(size = 72.dp) },
        text = { Text(stringResource(R.string.intro_hint)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.intro_done)) } },
        dismissButton = { TextButton(onClick = onShow) { Text(stringResource(R.string.intro_hint_show)) } }
    )
}

@Composable
internal fun LiaHello(onShow: () -> Unit, onSkip: () -> Unit) {
    Surface(Modifier.fillMaxSize().testTag("intro_window"), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LiaAvatar(size = 180.dp, greeting = true)
            Text(
                stringResource(R.string.intro_hello),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(stringResource(R.string.intro_body), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Button(onClick = onShow, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("intro_show")) {
                Text(stringResource(R.string.intro_show))
            }
            TextButton(onClick = onSkip, modifier = Modifier.testTag("intro_skip")) {
                Text(stringResource(R.string.intro_skip))
            }
        }
    }
}

/** One tip over a sample garden: nothing in the sample is saved or can be tapped. */
@Composable
internal fun Tour(index: Int, onBack: () -> Unit, onNext: () -> Unit, onSkip: () -> Unit) {
    val target = TourTarget.entries[index.coerceIn(0, TourTarget.entries.lastIndex)]
    val anchors = remember { mutableStateMapOf<TourTarget, Rect>() }
    val listState = rememberLazyListState()
    val sample = sampleGarden()
    var origin by remember { mutableStateOf(Offset.Zero) }
    BackHandler(onBack = onBack)

    LaunchedEffect(target) {
        listState.scrollToItem(
            when (target) {
                TourTarget.TODAY -> 3
                TourTarget.PLANTS -> 5
                // Past the end on purpose: the list stops at its last item, even before it was first laid out.
                TourTarget.POISON -> 100
                else -> 0
            }
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        Box(Modifier.clearAndSetSemantics {}) {
            CompositionLocalProvider(LocalTourAnchors provides anchors) {
                GardenContent(sample, {}, {}, {}, {}, {}, {}, {}, listState = listState)
            }
        }
        val hole = anchors[target]?.translate(-origin.x, -origin.y)
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        }) {
            val path = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(0f, 0f, size.width, size.height))
                if (hole != null) addRoundRect(RoundRect(hole.inflate(4.dp.toPx()), CornerRadius(20.dp.toPx())))
            }
            drawPath(path, Color.Black.copy(alpha = 0.62f))
        }
        // The tip sits on the half of the screen the highlighted part does not use.
        val atTop = hole != null && hole.center.y > constraints.maxHeight / 2f
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
                .heightIn(max = maxHeight / 2)
                .testTag("intro_tip")
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LiaAvatar(size = 56.dp)
                    Text(stringResource(target.text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
                Text(
                    stringResource(R.string.intro_counter, index + 1, TourTarget.entries.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("intro_next")) {
                    Text(stringResource(if (index == TourTarget.entries.lastIndex) R.string.intro_done else R.string.intro_next))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onSkip, modifier = Modifier.testTag("intro_skip")) {
                        Text(stringResource(R.string.intro_skip))
                    }
                    TextButton(onClick = onBack, modifier = Modifier.testTag("intro_prev")) {
                        Text(stringResource(R.string.chat_navigate_back))
                    }
                }
            }
        }
    }
}

@Composable
private fun sampleGarden(): TodayUiState {
    val first = stringResource(R.string.sample_plant_a)
    val second = stringResource(R.string.sample_plant_b)
    return remember(first, second) {
        val monstera = PlantEntity(id = -1L, customName = first)
        val ficus = PlantEntity(id = -2L, customName = second)
        TodayUiState(isLoading = false, duePlants = listOf(monstera), allPlants = listOf(monstera, ficus))
    }
}
