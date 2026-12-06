package com.flowers.app.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.flowers.app.R
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.image.PhotoPathResolution
import com.flowers.app.data.image.PhotoScope
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.domain.SoilCheckAdvisor
import com.flowers.app.ui.components.CarePodCard
import com.flowers.app.ui.components.FlowersOutlinedPillButton
import com.flowers.app.ui.components.FlowersPrimaryPillButton
import com.flowers.app.ui.components.FlowersSurfaceCard
import com.flowers.app.ui.theme.HeroScrimForest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PillShape = RoundedCornerShape(999.dp)

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onNavigateToAddPlant: () -> Unit,
    onNavigateToPlantDetail: (Long) -> Unit,
    onNavigateToDiagnosis: (Long) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onScreenResumed()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeLocale = Locale.getDefault()
    val todayDateFormatted = remember(activeLocale.toLanguageTag()) {
        SimpleDateFormat("EEEE, d MMMM", activeLocale).format(Date())
            .replaceFirstChar { it.uppercase(activeLocale) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            // S01 Botanical Hero Header
            item {
                BotanicalHeroHeader(
                    dateFormatted = todayDateFormatted,
                    dueCount = uiState.duePlants.size,
                    onAddPlantClicked = onNavigateToAddPlant
                )
            }

            // Section 1: Due Today
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.today_section_due, uiState.duePlants.size),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            if (uiState.isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (uiState.duePlants.isEmpty()) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        EmptyTodayCard(
                            hasAnyPlants = uiState.upcomingPlants.isNotEmpty(),
                            onAddPlantClicked = onNavigateToAddPlant
                        )
                    }
                }
            } else {
                items(uiState.duePlants, key = { it.id }) { plant ->
                    val isProcessing = uiState.processingPlantIds.contains(plant.id)
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        DuePlantCard(
                            plant = plant,
                            isProcessing = isProcessing,
                            onWaterClicked = { viewModel.onWaterClicked(plant) },
                            onSnoozeTwoDaysClicked = { viewModel.onSnoozeTwoDaysClicked(plant) },
                            onSnoozeCustomClicked = { days -> viewModel.onSnoozeClicked(plant, days) },
                            onSkipClicked = { viewModel.onSkipClicked(plant) },
                            onDiagnosisClicked = { onNavigateToDiagnosis(plant.id) },
                            onCardClicked = { onNavigateToPlantDetail(plant.id) }
                        )
                    }
                }
            }

            // Section 2: General Beginner Care Pods
            if (uiState.generalPods.isNotEmpty()) {
                item {
                    Column(modifier = Modifier.padding(top = 4.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lightbulb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.today_section_tips),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(uiState.generalPods) { pod ->
                                CarePodCard(pod = pod)
                            }
                        }
                    }
                }
            }

            // Section 3: Upcoming plants
            if (uiState.upcomingPlants.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.today_section_upcoming, uiState.upcomingPlants.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                items(uiState.upcomingPlants, key = { it.id }) { plant ->
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        UpcomingPlantCard(
                            plant = plant,
                            onCardClicked = { onNavigateToPlantDetail(plant.id) }
                        )
                    }
                }
            }
        }
    }

    // S08: Explicit confirmation dialog for actual watering
    if (uiState.plantToConfirmWatering != null) {
        val plant = uiState.plantToConfirmWatering!!
        AlertDialog(
            onDismissRequest = { viewModel.onWaterConfirmationDismissed() },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.WaterDrop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            },
            title = {
                Text(
                    text = stringResource(R.string.today_water_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.today_water_dialog_body, plant.customName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onWaterConfirmed() },
                    shape = PillShape,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("confirm_water_button")
                ) {
                    Text(
                        text = stringResource(R.string.today_water_dialog_confirm),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { viewModel.onWaterConfirmationDismissed() },
                    shape = PillShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("cancel_water_button")
                ) {
                    Text(
                        text = stringResource(R.string.today_water_dialog_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        )
    }
}

@Composable
private fun BotanicalHeroHeader(
    dateFormatted: String,
    dueCount: Int,
    onAddPlantClicked: () -> Unit
) {
    val subtitle = if (dueCount <= 0) {
        stringResource(R.string.today_hero_all_good, dateFormatted)
    } else {
        pluralStringResource(R.plurals.today_hero_due_attention, dueCount, dateFormatted, dueCount)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 148.dp)
            .wrapContentHeight()
            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        HeroScrimForest.copy(alpha = 0.94f),
                        HeroScrimForest.copy(alpha = 0.84f),
                        Color(0xFF2E5E33)
                    )
                )
            )
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.today_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    onClick = onAddPlantClicked,
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("today_add_plant_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.today_add_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f)
            )
        }
    }
}

@Composable
fun DuePlantCard(
    plant: PlantEntity,
    isProcessing: Boolean,
    onWaterClicked: () -> Unit,
    onSnoozeTwoDaysClicked: () -> Unit,
    onSnoozeCustomClicked: (Int) -> Unit,
    onSkipClicked: () -> Unit,
    onDiagnosisClicked: () -> Unit,
    onCardClicked: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    val adaptiveAdvice = remember(plant, context) {
        SoilCheckAdvisor.getSoilCheckAdvice(context, plant)
    }

    FlowersSurfaceCard(
        modifier = Modifier
            .semantics {
                onClick(label = plant.customName) {
                    onCardClicked()
                    true
                }
            }
            .pointerInput(plant.id) {
                detectTapGestures(onTap = { onCardClicked() })
            }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                val context = LocalContext.current
                val resolver = remember(context) { AppPhotoPathResolver(context.filesDir) }
                val photoModel: Any? = remember(plant.photoUri, resolver) {
                    val uri = plant.photoUri
                    when {
                        uri.isNullOrBlank() -> null
                        uri.startsWith("content://") -> uri
                        else -> (resolver.resolve(uri, PhotoScope.PLANT_OR_DIAGNOSIS) as? PhotoPathResolution.Resolved)?.file
                    }
                }
                if (photoModel != null) {
                    AsyncImage(
                        model = photoModel,
                        contentDescription = plant.customName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Eco,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plant.customName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val speciesOrRoom = buildString {
                        append(com.flowers.app.ui.plants.RoomLocationLocalizer.displayName(context, plant.roomLocation))
                        val species = plant.speciesName ?: plant.botanicalName
                        if (!species.isNullOrBlank()) {
                            append(" • ")
                            append(species)
                        }
                    }
                    Text(
                        text = speciesOrRoom,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.today_card_options_cd))
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.today_action_skip_cycle)) },
                                onClick = {
                                    showMenu = false
                                    onSkipClicked()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.today_action_snooze_1d)) },
                                onClick = {
                                    showMenu = false
                                    onSnoozeCustomClicked(1)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.today_action_snooze_3d)) },
                                onClick = {
                                    showMenu = false
                                    onSnoozeCustomClicked(3)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.today_action_diagnose)) },
                                onClick = {
                                    showMenu = false
                                    onDiagnosisClicked()
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Adaptive Advice Box (zero decorative emojis)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("advice_box_${plant.id}")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lightbulb,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(top = 2.dp)
                    )
                    Text(
                        text = adaptiveAdvice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("advice_text_${plant.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // D3 §3.4: Adaptive WATER vs DELAY actions (stack to Column on <325dp or fontScale >= 1.25x)
            val fontScale = LocalDensity.current.fontScale
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val useVerticalStack = maxWidth < 325.dp || fontScale >= 1.25f
                if (useVerticalStack) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CheckSoilActionButton(
                            plantId = plant.id,
                            isProcessing = isProcessing,
                            onClick = onWaterClicked,
                            modifier = Modifier.fillMaxWidth()
                        )
                        SnoozeActionButton(
                            plantId = plant.id,
                            isProcessing = isProcessing,
                            onClick = onSnoozeTwoDaysClicked,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CheckSoilActionButton(
                            plantId = plant.id,
                            isProcessing = isProcessing,
                            onClick = onWaterClicked,
                            modifier = Modifier.weight(1.22f)
                        )
                        SnoozeActionButton(
                            plantId = plant.id,
                            isProcessing = isProcessing,
                            onClick = onSnoozeTwoDaysClicked,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckSoilActionButton(
    plantId: Long,
    isProcessing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val checkSoilLabel = stringResource(R.string.today_due_action_check_soil)
    Button(
        onClick = onClick,
        enabled = !isProcessing,
        shape = PillShape,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag("water_button_$plantId")
            .semantics { contentDescription = checkSoilLabel },
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Text(
            text = checkSoilLabel,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SnoozeActionButton(
    plantId: Long,
    isProcessing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stillMoistLabel = stringResource(R.string.today_due_action_still_moist)
    OutlinedButton(
        onClick = onClick,
        enabled = !isProcessing,
        shape = PillShape,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag("snooze_button_$plantId")
            .semantics { contentDescription = stillMoistLabel }
    ) {
        Text(
            text = stillMoistLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun UpcomingPlantCard(
    plant: PlantEntity,
    onCardClicked: () -> Unit
) {
    val activeLocale = Locale.getDefault()
    val dateFormat = remember(activeLocale.toLanguageTag()) { SimpleDateFormat("d MMMM", activeLocale) }
    val nextDate = remember(plant.nextCheckDate, activeLocale.toLanguageTag()) { dateFormat.format(Date(plant.nextCheckDate)) }
    val darkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                onClick(label = plant.customName) {
                    onCardClicked()
                    true
                }
            }
            .pointerInput(plant.id) {
                detectTapGestures(onTap = { onCardClicked() })
            },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (darkTheme) 0.dp else 1.dp),
        border = if (darkTheme) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Eco,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = plant.customName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val upcomingContext = androidx.compose.ui.platform.LocalContext.current
                Text(
                    text = com.flowers.app.ui.plants.RoomLocationLocalizer.displayName(upcomingContext, plant.roomLocation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = PillShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = nextDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun EmptyTodayCard(
    hasAnyPlants: Boolean,
    onAddPlantClicked: () -> Unit
) {
    FlowersSurfaceCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (hasAnyPlants) Icons.Default.CheckCircle else Icons.Default.Eco,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (hasAnyPlants) stringResource(R.string.today_all_checked_title) else stringResource(R.string.empty_plants_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasAnyPlants)
                    stringResource(R.string.today_all_checked_body)
                else
                    stringResource(R.string.today_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!hasAnyPlants) {
                Spacer(modifier = Modifier.height(16.dp))
                FlowersPrimaryPillButton(
                    text = stringResource(R.string.empty_plants_add_first),
                    onClick = onAddPlantClicked
                )
            }
        }
    }
}
