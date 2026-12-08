package com.flowers.app.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.domain.ReminderCalculator
import com.flowers.app.domain.SoilCheckAdvisor
import com.flowers.app.ui.components.CompactPlantCard
import com.flowers.app.ui.components.LiaPresenceState
import com.flowers.app.ui.components.PlantHero
import com.flowers.app.ui.components.PrimaryCareActionCard
import com.flowers.app.ui.components.ProfileButton
import com.flowers.app.ui.components.rememberResolvedPlantPhoto
import com.flowers.app.ui.theme.CalmCoachColors
import java.util.Calendar
import java.util.concurrent.TimeUnit

private val PillShape = RoundedCornerShape(999.dp)

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onNavigateToAddPlant: () -> Unit,
    onNavigateToPlantDetail: (Long) -> Unit,
    onNavigateToDiagnosis: (Long) -> Unit,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToLia: (Long?) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onScreenResumed()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val backgroundColor = if (isDark) CalmCoachColors.DarkBackground else CalmCoachColors.WarmIvoryBackground

    var soilCheckTarget by remember { mutableStateOf<PlantEntity?>(null) }
    var isActionDetailsExpanded by remember { mutableStateOf(false) }

    val greetingRes = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour in 5..11 -> R.string.calm_greeting_morning
            hour in 12..17 -> R.string.calm_greeting_day
            else -> R.string.calm_greeting_evening
        }
    }

    Scaffold(
        containerColor = backgroundColor
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 24.dp
            )
        ) {
            // 1. Compact greeting + Profile Avatar button (opens Settings)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(greetingRes),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    )
                    ProfileButton(onClick = onNavigateToSettings)
                }
            }

            if (uiState.isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (uiState.allPlants.isEmpty()) {
                // Empty state: calm welcome + single primary action to add first plant
                item {
                    PlantHero(
                        plantName = stringResource(R.string.app_name),
                        photoModel = null,
                        statusLabel = stringResource(R.string.calm_today_status_ok),
                        highlightFact = stringResource(R.string.calm_today_empty_subtitle),
                        height = 220.dp,
                        showLiaPresence = true,
                        liaState = LiaPresenceState.Idle,
                        onLiaClick = { onNavigateToLia(null) }
                    )
                }
                item {
                    PrimaryCareActionCard(
                        title = stringResource(R.string.calm_today_empty_title),
                        subtitle = stringResource(R.string.calm_today_empty_subtitle),
                        actionLabel = stringResource(R.string.today_add_button),
                        icon = Icons.Default.Add,
                        onActionClick = onNavigateToAddPlant
                    )
                }
            } else {
                val featuredPlant = uiState.featuredPlant ?: uiState.allPlants.first()
                val duePlant = uiState.duePlants.firstOrNull()
                val isFeaturedDue = ReminderCalculator.isDue(featuredPlant.nextCheckDate)

                // 2. Large Hero photo of main or last active plant + subtle LIA symbol
                item {
                    val featuredPhoto = rememberResolvedPlantPhoto(featuredPlant.photoUri)
                    val statusLabel = if (isFeaturedDue) {
                        stringResource(R.string.calm_today_status_check)
                    } else {
                        stringResource(R.string.calm_today_status_ok)
                    }
                    val highlightFact = buildHighlightFact(featuredPlant)
                    PlantHero(
                        plantName = featuredPlant.customName,
                        photoModel = featuredPhoto,
                        statusLabel = statusLabel,
                        highlightFact = highlightFact,
                        height = 248.dp,
                        showLiaPresence = true,
                        liaState = if (isFeaturedDue) LiaPresenceState.Caution else LiaPresenceState.Idle,
                        onLiaClick = { onNavigateToLia(featuredPlant.id) },
                        onHeroClick = { onNavigateToPlantDetail(featuredPlant.id) },
                        modifier = Modifier.testTag("today_plant_hero")
                    )
                }

                // 3. Single Primary Care Action visible above the fold
                item {
                    if (duePlant != null) {
                        val isProcessing = uiState.processingPlantIds.contains(duePlant.id)
                        val adaptiveAdvice = remember(duePlant, context) {
                            SoilCheckAdvisor.getSoilCheckAdvice(context, duePlant)
                        }
                        PrimaryCareActionCard(
                            title = stringResource(R.string.calm_today_action_title_check, duePlant.customName),
                            subtitle = stringResource(R.string.calm_today_action_subtitle_check),
                            actionLabel = stringResource(R.string.calm_today_action_btn_checked),
                            isProcessing = isProcessing,
                            icon = Icons.Default.WaterDrop,
                            detailsText = adaptiveAdvice,
                            isExpanded = isActionDetailsExpanded,
                            onToggleExpand = { isActionDetailsExpanded = !isActionDetailsExpanded },
                            onActionClick = { soilCheckTarget = duePlant },
                            modifier = Modifier.testTag("today_primary_action_card")
                        )
                    } else {
                        PrimaryCareActionCard(
                            title = stringResource(R.string.calm_today_action_title_all_calm),
                            subtitle = stringResource(R.string.calm_today_action_subtitle_all_calm),
                            actionLabel = stringResource(R.string.calm_today_action_btn_open_plant),
                            icon = Icons.Default.CheckCircle,
                            onActionClick = { onNavigateToPlantDetail(featuredPlant.id) },
                            modifier = Modifier.testTag("today_primary_action_card")
                        )
                    }
                }

                // 4. Compact horizontal "Мої рослини" list
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.calm_today_my_plants),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.testTag("today_my_plants_row")
                        ) {
                            items(uiState.allPlants, key = { it.id }) { plant ->
                                CompactPlantCard(
                                    plant = plant,
                                    onClick = { onNavigateToPlantDetail(plant.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Soil Check choice dialog triggered by primary "Checked" button
    if (soilCheckTarget != null) {
        val plant = soilCheckTarget!!
        val advice = remember(plant, context) { SoilCheckAdvisor.getSoilCheckAdvice(context, plant) }
        AlertDialog(
            onDismissRequest = { soilCheckTarget = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.plant_detail_soil_check_title)) },
            text = { Text(advice) },
            confirmButton = {
                Button(
                    onClick = {
                        soilCheckTarget = null
                        viewModel.onWaterClicked(plant)
                    },
                    shape = PillShape,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("soil_dry_water_button")
                ) {
                    Text(stringResource(R.string.plant_detail_soil_dry_water))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        soilCheckTarget = null
                        viewModel.onSnoozeTwoDaysClicked(plant)
                    },
                    shape = PillShape,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("soil_moist_snooze_button")
                ) {
                    Text(stringResource(R.string.plant_detail_soil_still_moist_2d))
                }
            }
        )
    }

    // Explicit confirmation dialog for actual watering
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
private fun buildHighlightFact(plant: PlantEntity): String {
    val lastWatered = plant.lastWateredDate
    if (lastWatered != null) {
        val days = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - lastWatered).coerceAtLeast(0L)).toInt()
        return if (days == 0) {
            stringResource(R.string.calm_today_fact_checked_recently)
        } else {
            stringResource(R.string.calm_today_fact_watered_days, days)
        }
    }
    return stringResource(R.string.calm_today_fact_ready_for_care)
}

@Deprecated("Replaced by Calm Coach PrimaryCareActionCard; kept for existing Compose UI test compatibility")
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
    val context = LocalContext.current
    val advice = remember(plant, context) { SoilCheckAdvisor.getSoilCheckAdvice(context, plant) }
    androidx.compose.material3.Card(
        onClick = onCardClicked,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = plant.customName, style = MaterialTheme.typography.titleLarge)
            Text(text = advice, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = onWaterClicked,
                enabled = !isProcessing,
                shape = PillShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("water_button_${plant.id}")
            ) {
                Text(stringResource(R.string.today_due_action_check_soil))
            }
            OutlinedButton(
                onClick = onSnoozeTwoDaysClicked,
                enabled = !isProcessing,
                shape = PillShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("snooze_button_${plant.id}")
            ) {
                Text(stringResource(R.string.today_due_action_still_moist))
            }
        }
    }
}

@Deprecated("Replaced by Calm Coach empty state; kept for existing Compose UI test compatibility")
@Composable
fun EmptyTodayCard(
    hasAnyPlants: Boolean,
    onAddPlantClicked: () -> Unit
) {
    androidx.compose.material3.Card(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(if (hasAnyPlants) R.string.today_all_checked_title else R.string.calm_today_empty_title),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = stringResource(if (hasAnyPlants) R.string.today_all_checked_body else R.string.today_empty_body),
                style = MaterialTheme.typography.bodyMedium
            )
            if (!hasAnyPlants) {
                Button(
                    onClick = onAddPlantClicked,
                    shape = PillShape,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.today_add_button))
                }
            }
        }
    }
}

@Deprecated("Replaced by CompactPlantCard; kept for existing Compose UI test compatibility")
@Composable
fun UpcomingPlantCard(
    plant: PlantEntity,
    onCardClicked: () -> Unit
) {
    androidx.compose.material3.Card(
        onClick = onCardClicked,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = plant.customName, style = MaterialTheme.typography.titleMedium)
            Text(text = plant.roomLocation, style = MaterialTheme.typography.bodySmall)
        }
    }
}

