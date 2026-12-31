package com.flowers.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.components.LiaAvatar
import com.flowers.app.ui.components.calmForestColor
import com.flowers.app.ui.components.calmSageContainerColor
import com.flowers.app.ui.components.rememberResolvedPlantPhoto
import com.flowers.app.ui.plants.RoomLocationLocalizer
import com.flowers.app.ui.today.SoilCheckDialogs
import com.flowers.app.ui.today.TodayUiState
import com.flowers.app.ui.today.TodayViewModel
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/** What LIA's card on the garden talks about: the first that applies (SCENARIOS N02). */
internal sealed class GardenCard {
    data class PlanStep(val plant: PlantEntity, val description: String) : GardenCard()
    data class SoilCheck(val plant: PlantEntity) : GardenCard()
    object Calm : GardenCard()
    object NoPlants : GardenCard()
}

internal fun gardenCard(state: TodayUiState): GardenCard {
    state.duePlanSteps.firstOrNull()?.let { return GardenCard.PlanStep(it.plant, it.step.description) }
    state.duePlants.firstOrNull()?.let { return GardenCard.SoilCheck(it) }
    return if (state.allPlants.isEmpty()) GardenCard.NoPlants else GardenCard.Calm
}

/** One column when two would squeeze the text: large system font or a very narrow screen. */
internal fun gardenColumns(fontScale: Float, widthDp: Int): Int = if (fontScale >= 1.3f || widthDp < 340) 1 else 2

/** SCENARIOS N02: search, and rooms when there are several, once the garden has more than six plants. */
internal const val GARDEN_FILTER_FROM = 7

internal fun gardenRooms(plants: List<PlantEntity>): List<String> = plants.map { it.roomLocation }.distinct().sorted()

internal fun gardenFilter(plants: List<PlantEntity>, query: String, room: String?): List<PlantEntity> {
    val q = query.trim()
    return plants.filter { plant ->
        (room == null || plant.roomLocation == room) && (q.isEmpty() ||
            plant.customName.contains(q, ignoreCase = true) ||
            plant.roomLocation.contains(q, ignoreCase = true) ||
            plant.speciesName?.contains(q, ignoreCase = true) == true)
    }
}

/** CR-006: one home for the day's care and all plants, with LIA one tap away. */
@Composable
fun GardenScreen(
    viewModel: TodayViewModel,
    onAddPlant: () -> Unit,
    onProfile: () -> Unit,
    onPoison: () -> Unit,
    onPlant: (Long) -> Unit,
    onAskLia: () -> Unit,
    onAskAboutPlant: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onScreenResumed()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var soilCheckTarget by remember { mutableStateOf<PlantEntity?>(null) }
    GardenContent(state, onAddPlant, onProfile, onPoison, onPlant, onAskLia, onAskAboutPlant, onCheckSoil = { soilCheckTarget = it })
    SoilCheckDialogs(viewModel, state, soilCheckTarget, onDismissTarget = { soilCheckTarget = null })
}

/** The garden itself, separate from its data source so it can be tested with any state. */
@Composable
internal fun GardenContent(
    state: TodayUiState,
    onAddPlant: () -> Unit,
    onProfile: () -> Unit,
    onPoison: () -> Unit,
    onPlant: (Long) -> Unit,
    onAskLia: () -> Unit,
    onAskAboutPlant: (Long) -> Unit,
    onCheckSoil: (PlantEntity) -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    var cameraChoice by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var pickedRoom by rememberSaveable { mutableStateOf<String?>(null) }
    val filterable = state.allPlants.size >= GARDEN_FILTER_FROM
    val rooms = gardenRooms(state.allPlants)
    // A room that no longer exists (plant moved or removed) must not leave the garden empty.
    val room = pickedRoom?.takeIf { filterable && rooms.size > 1 && it in rooms }
    val shownPlants = if (filterable) gardenFilter(state.allPlants, query, room) else state.allPlants
    // While searching, keep the field at the top so the results are not hidden behind the keyboard.
    // Items above it: header, LIA's card, today's tasks with their title, and the plants title.
    val tasks = state.duePlants.size + state.duePlanSteps.size
    val filterIndex = 3 + if (tasks > 0) tasks + 1 else 0
    LaunchedEffect(query) {
        if (filterable && query.isNotEmpty()) listState.animateScrollToItem(filterIndex)
    }
    val columns = gardenColumns(LocalDensity.current.fontScale, LocalConfiguration.current.screenWidthDp)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { Box(Modifier.tourTarget(TourTarget.ASK)) { AskBar(onAsk = onAskLia, onCamera = { cameraChoice = true }) } }
    ) { inner ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner).imePadding().testTag("garden_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.garden_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onProfile, modifier = Modifier.tourTarget(TourTarget.PROFILE).testTag("garden_profile")) {
                        Icon(Icons.Default.Person, stringResource(R.string.garden_profile), tint = calmForestColor())
                    }
                }
            }
            if (state.isLoading) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                val card = gardenCard(state)
                item(key = "lia_card") {
                    LiaCard(card, Modifier.tourTarget(TourTarget.LIA)) {
                        when (card) {
                            is GardenCard.PlanStep -> onAskAboutPlant(card.plant.id)
                            is GardenCard.SoilCheck -> onAskAboutPlant(card.plant.id)
                            GardenCard.Calm -> onAskLia()
                            GardenCard.NoPlants -> onAddPlant()
                        }
                    }
                }
                if (state.duePlants.isNotEmpty() || state.duePlanSteps.isNotEmpty()) {
                    item(key = "today_header") { SectionTitle(stringResource(R.string.garden_today)) }
                    state.duePlants.forEach { plant ->
                        item(key = "soil_${plant.id}") {
                            Box(if (plant === state.duePlants.first()) Modifier.tourTarget(TourTarget.TODAY) else Modifier) { TaskCard(
                                plant = plant,
                                text = stringResource(R.string.today_due_action_check_soil),
                                action = stringResource(R.string.garden_check),
                                enabled = plant.id !in state.processingPlantIds,
                                onOpen = { onPlant(plant.id) },
                                onAction = { onCheckSoil(plant) }
                            ) }
                        }
                    }
                    state.duePlanSteps.forEach { task ->
                        item(key = "step_${task.plant.id}_${task.step.id}") {
                            TaskCard(
                                plant = task.plant,
                                text = task.step.description,
                                action = null,
                                enabled = true,
                                onOpen = { onAskAboutPlant(task.plant.id) },
                                onAction = {}
                            )
                        }
                    }
                }
                if (state.allPlants.isEmpty()) {
                    item(key = "empty_add") {
                        Button(onClick = onAddPlant, modifier = Modifier.fillMaxWidth().testTag("garden_add_first")) {
                            Text(stringResource(R.string.garden_add_plant))
                        }
                    }
                } else {
                    item(key = "plants_header") { SectionTitle(stringResource(R.string.garden_plants)) }
                    val dueIds = state.duePlants.mapTo(HashSet()) { it.id }
                    if (filterable) {
                        item(key = "plant_filter") {
                            PlantFilter(query, { query = it }, if (rooms.size > 1) rooms else emptyList(), room) { pickedRoom = it }
                        }
                        if (shownPlants.isEmpty()) {
                            item(key = "plant_filter_empty") {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(stringResource(R.string.plants_search_empty_title))
                                    TextButton(onClick = { query = ""; pickedRoom = null }) {
                                        Text(stringResource(R.string.plants_search_show_all))
                                    }
                                }
                            }
                        }
                    }
                    // null is the "add plant" tile at the end of the grid.
                    (shownPlants + null).chunked(columns).forEachIndexed { index, row ->
                        item(key = "row_${index}_${row.firstOrNull()?.id}") {
                            Row(
                                if (index == 0) Modifier.tourTarget(TourTarget.PLANTS) else Modifier,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                row.forEach { plant ->
                                    Box(Modifier.weight(1f)) {
                                        if (plant == null) AddTile(onAddPlant)
                                        else PlantTile(plant, due = plant.id in dueIds) { onPlant(plant.id) }
                                    }
                                }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
            item(key = "poison") { Box(Modifier.tourTarget(TourTarget.POISON)) { PoisonEntry(stringResource(R.string.poison_button), onPoison) } }
        }
    }

    if (cameraChoice) {
        AlertDialog(
            onDismissRequest = { cameraChoice = false },
            title = { Text(stringResource(R.string.garden_camera)) },
            confirmButton = {
                TextButton(onClick = { cameraChoice = false; onAskLia() }) {
                    Text(stringResource(R.string.garden_ask_about_photo))
                }
            },
            dismissButton = {
                TextButton(onClick = { cameraChoice = false; onAddPlant() }) {
                    Text(stringResource(R.string.garden_add_plant))
                }
            }
        )
    }
}

@Composable
private fun PlantFilter(query: String, onQuery: (String) -> Unit, rooms: List<String>, room: String?, onRoom: (String?) -> Unit) {
    Column {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text(stringResource(R.string.plants_search_placeholder)) },
            singleLine = true,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier.fillMaxWidth().testTag("garden_search")
        )
        if (rooms.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = room == null, onClick = { onRoom(null) }, label = { Text(stringResource(R.string.plants_filter_all)) }) }
                items(rooms) { name ->
                    FilterChip(
                        selected = room == name,
                        onClick = { onRoom(name) },
                        label = { Text(RoomLocationLocalizer.localizedRoomName(name), maxLines = 1) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun LiaCard(card: GardenCard, modifier: Modifier, onClick: () -> Unit) {
    val (title, body) = when (card) {
        is GardenCard.PlanStep -> stringResource(R.string.garden_card_step_title, card.plant.customName) to card.description
        is GardenCard.SoilCheck -> stringResource(R.string.garden_card_soil_title) to card.plant.customName
        GardenCard.Calm -> stringResource(R.string.garden_card_calm_title) to stringResource(R.string.garden_card_calm_body)
        GardenCard.NoPlants -> stringResource(R.string.garden_card_empty_title) to stringResource(R.string.garden_card_empty_body)
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = calmSageContainerColor(),
        modifier = modifier.fillMaxWidth().testTag("garden_lia_card")
    ) {
        val glow = Modifier.drawBehind {
            val center = Offset(size.width * 0.16f, size.height / 2f)
            val radius = size.width * 0.34f
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3C9), Color.Transparent), center, radius), radius, center)
        }
        Row(glow.padding(start = 8.dp, top = 14.dp, end = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            LiaAvatar(size = 92.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = calmForestColor())
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun PlantPhoto(plant: PlantEntity, modifier: Modifier, corner: Dp = 14.dp) {
    val model = rememberResolvedPlantPhoto(plant.photoUri)
    Box(modifier.clip(RoundedCornerShape(corner)), contentAlignment = Alignment.Center) {
        Surface(color = calmSageContainerColor(), modifier = Modifier.fillMaxSize()) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Eco, contentDescription = null, tint = calmForestColor())
            }
        }
        if (model != null) {
            AsyncImage(model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun TaskCard(plant: PlantEntity, text: String, action: String?, enabled: Boolean, onOpen: () -> Unit, onAction: () -> Unit) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag("garden_task")
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlantPhoto(plant, Modifier.size(56.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(plant.customName, style = MaterialTheme.typography.titleMedium)
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (action != null) {
                Button(
                    onClick = onAction,
                    enabled = enabled,
                    modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp).testTag("garden_check_button")
                ) { Text(action) }
            }
        }
    }
}

@Composable
private fun PlantTile(plant: PlantEntity, due: Boolean, onClick: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val locale = context.resources.configuration.locales[0]
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag("garden_plant_tile")
    ) {
        Column {
            PlantPhoto(plant, Modifier.fillMaxWidth().aspectRatio(1f / 1.08f), corner = 0.dp)
            Column(Modifier.padding(12.dp)) {
                Text(plant.customName, style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        due -> stringResource(R.string.garden_check_today)
                        isTomorrow(plant.nextCheckDate) -> stringResource(R.string.garden_check_tomorrow)
                        else -> stringResource(R.string.garden_next_check, shortDate(plant.nextCheckDate, locale))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun Long.asLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

internal fun isTomorrow(time: Long, today: LocalDate = LocalDate.now()): Boolean = time.asLocalDate() == today.plusDays(1)

/** Day and month; the year only for a date about a year away or more, or already in another year. */
internal fun shortDate(time: Long, locale: Locale, today: LocalDate = LocalDate.now()): String {
    val date = time.asLocalDate()
    val near = date.year == today.year || (date.isAfter(today) && date.isBefore(today.plusMonths(11)))
    val skeleton = if (near) "dMMM" else "dMMMy"
    return SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(Date(time))
}

@Composable
private fun AddTile(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = calmSageContainerColor(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp).testTag("garden_add_tile")
    ) {
        Column(
            Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text(stringResource(R.string.garden_add_plant))
        }
    }
}

@Composable
internal fun PoisonEntry(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth().testTag("poison_entry")
    ) {
        Row(Modifier.padding(16.dp).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Pets, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun AskBar(onAsk: () -> Unit, onCamera: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp))
                    .clickable(onClick = onAsk).testTag("garden_ask_bar")
            ) {
                Box(contentAlignment = Alignment.CenterStart) {
                    Text(
                        stringResource(R.string.garden_ask_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Surface(shape = CircleShape, color = calmForestColor(), modifier = Modifier.size(52.dp)) {
                IconButton(onClick = onCamera, modifier = Modifier.testTag("garden_camera")) {
                    Icon(Icons.Default.CameraAlt, stringResource(R.string.garden_camera), tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}
