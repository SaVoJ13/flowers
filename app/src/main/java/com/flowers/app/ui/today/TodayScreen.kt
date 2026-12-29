package com.flowers.app.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.saveable.rememberSaveable
import com.flowers.app.ui.components.LiaAvatar
import com.flowers.app.domain.ReminderCalculator
import java.text.DateFormat
import java.util.Date
import androidx.compose.material3.Surface
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.domain.SoilCheckAdvisor
import com.flowers.app.ui.components.ProfileButton
import com.flowers.app.ui.components.calmForestColor
import com.flowers.app.ui.components.calmSageContainerColor
import com.flowers.app.ui.plants.RoomLocationLocalizer
import kotlin.math.roundToInt
import com.flowers.app.ui.components.rememberResolvedPlantPhoto
import com.flowers.app.ui.theme.CalmCoachColors

private val PillShape = RoundedCornerShape(999.dp)

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onNavigateToAddPlant: () -> Unit,

    onNavigateToSettings: () -> Unit = {},
    onNavigateToLia: (Long?) -> Unit = {},
    onNavigateToPlants: () -> Unit = {},
    onNavigateToPlant: (Long) -> Unit = {}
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

    var completedExpanded by rememberSaveable { mutableStateOf(false) }
    var soilCheckTarget by remember { mutableStateOf<PlantEntity?>(null) }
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
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.nav_today),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (uiState.now > 0) {
                            Text(
                                text = rememberTodayDateLabel(uiState.now),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("today_date_label")
                            )
                        }
                    }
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
            } else {
                if (uiState.duePlants.isEmpty() && uiState.duePlanSteps.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.26f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().testTag("today_no_tasks")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    stringResource(if (uiState.completedToday.isEmpty()) R.string.today_no_tasks
                                        else R.string.today_finished),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                LiaAvatar(size = 64.dp)
                            }
                        }
                    }
                    val soil = uiState.upcomingPlants.minByOrNull { it.nextCheckDate }
                    val step = uiState.upcomingPlanSteps.firstOrNull()
                    val showStep = step != null && (soil == null || step.step.scheduledAtMillis < soil.nextCheckDate)
                    val plant = if (showStep) step?.plant else soil
                    if (plant != null) {
                        val date = if (showStep) requireNotNull(step).step.scheduledAtMillis else plant.nextCheckDate
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.today_next_task), style = MaterialTheme.typography.titleMedium)
                                val day = if (ReminderCalculator.normalizeToStartOfDay(date) ==
                                    ReminderCalculator.calculateSnoozeDate(1, uiState.now)
                                ) stringResource(R.string.today_tomorrow)
                                else DateFormat.getDateInstance(DateFormat.MEDIUM, context.resources.configuration.locales[0])
                                    .format(Date(date))
                                TodayTaskRow(
                                    plant = plant,
                                    action = if (showStep) requireNotNull(step).step.description
                                        else stringResource(R.string.today_due_action_check_soil),
                                    subtitle = "$day · ${plant.customName}",
                                    tag = "today_upcoming_task",
                                    onClick = { onNavigateToPlant(plant.id) }
                                )
                            }
                        }
                    } else if (uiState.allPlants.isNotEmpty()) {
                        item {
                            OutlinedButton(onClick = onNavigateToPlants) {
                                Text(stringResource(R.string.nav_plants))
                            }
                        }
                    }
                }
                if (uiState.allPlants.isEmpty()) {
                    item {
                        Button(onClick = onNavigateToAddPlant) {
                            Text(stringResource(R.string.today_add_button))
                        }
                    }
                }
                if (uiState.duePlants.isNotEmpty() || uiState.duePlanSteps.isNotEmpty()) {
                    item(key = "lia_today_note") { LiaTodayNote(uiState) }
                }
                if (uiState.duePlants.isNotEmpty()) {
                    item(key = "soil_header") {
                        TodaySectionHeader(stringResource(R.string.today_section_due, uiState.duePlants.size))
                    }
                }
                items(uiState.duePlants, key = { "soil_${it.id}" }) { plant ->
                    val enabled = plant.id !in uiState.processingPlantIds
                    DueSoilCard(
                        plant = plant,
                        now = uiState.now,
                        enabled = enabled,
                        onCheckSoil = { soilCheckTarget = plant },
                        onStillMoist = { viewModel.onSnoozeTwoDaysClicked(plant) }
                    )
                }
                if (uiState.duePlanSteps.isNotEmpty()) {
                    item(key = "plan_header") {
                        TodaySectionHeader(stringResource(R.string.today_section_lia_plan))
                    }
                }
                items(uiState.duePlanSteps, key = { "plan_${it.plant.id}_${it.step.id}" }) { task ->
                    TodayTaskRow(
                        plant = task.plant,
                        action = task.step.description,
                        subtitle = if (task.stepNumber > 0) {
                            stringResource(R.string.today_plan_step_progress, task.plant.customName, task.stepNumber, task.totalSteps)
                        } else {
                            task.plant.customName
                        },
                        tag = "today_plan_row",
                        onClick = { onNavigateToLia(task.plant.id) }
                    )
                }
                if (uiState.completedToday.isNotEmpty()) {
                    item {
                        Surface(
                            onClick = { completedExpanded = !completedExpanded },
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().testTag("today_completed_toggle")
                        ) {
                            Row(
                                Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(stringResource(R.string.today_completed), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Text(uiState.completedToday.size.toString())
                                Icon(if (completedExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
                            }
                        }
                    }
                    if (completedExpanded) {
                        items(uiState.completedToday) { completed ->
                            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                                val title = when (completed.eventType) {
                                    "WATER" -> R.string.plant_detail_event_water
                                    "CHECK_STATE" -> R.string.plant_detail_event_check_state
                                    "HEALTH_CHECK" -> R.string.plant_detail_event_health_check
                                    else -> R.string.plant_detail_event_other
                                }
                                Text(completed.description ?: stringResource(title), style = MaterialTheme.typography.titleSmall)
                                Text(completed.plant.customName, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    SoilCheckDialogs(viewModel, uiState, soilCheckTarget, onDismissTarget = { soilCheckTarget = null })
}

/** Soil check and watering confirmation, shared by Today and the CR-006 garden. */
@Composable
internal fun SoilCheckDialogs(
    viewModel: TodayViewModel,
    uiState: TodayUiState,
    soilCheckTarget: PlantEntity?,
    onDismissTarget: () -> Unit
) {
    val context = LocalContext.current
    // Soil Check choice dialog triggered by primary "Checked" button
    if (soilCheckTarget != null) {
        val plant: PlantEntity = soilCheckTarget
        val advice = remember(plant, context) { SoilCheckAdvisor.getSoilCheckAdvice(context, plant) }
        AlertDialog(
            onDismissRequest = { onDismissTarget() },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.plant_detail_soil_check_title)) },
            text = { Text(advice) },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissTarget()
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
                        onDismissTarget()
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
private fun rememberTodayDateLabel(now: Long): String {
    val context = LocalContext.current
    val locale = context.resources.configuration.locales[0]
    val day = ReminderCalculator.normalizeToStartOfDay(now)
    return remember(day, locale) {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
        java.text.SimpleDateFormat(pattern, locale).format(Date(day))
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }
}

@Composable
private fun TodaySectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 4.dp, start = 2.dp)
    )
}

/** LIA's short factual summary of the day (CR-001): only counts and plan progress from local data. */
@Composable
private fun LiaTodayNote(uiState: TodayUiState) {
    val soil = uiState.duePlants.size
    val steps = uiState.duePlanSteps.size
    val soilText = if (soil > 0) pluralStringResource(R.plurals.lia_today_soil_checks, soil, soil) else null
    val planText = if (steps > 0) {
        pluralStringResource(R.plurals.lia_today_plan_steps, steps, steps)
    } else {
        uiState.activePlans.singleOrNull()?.let {
            stringResource(R.string.lia_today_plan_progress, it.plant.customName, it.currentStep, it.totalSteps)
        }
    }
    val text = listOfNotNull(soilText, planText).joinToString(" ")
    if (text.isBlank()) return
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = calmSageContainerColor().copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().testTag("lia_today_note")
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiaAvatar(size = 52.dp, showHalo = false)
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DueSoilCard(
    plant: PlantEntity,
    now: Long,
    enabled: Boolean,
    onCheckSoil: () -> Unit,
    onStillMoist: () -> Unit
) {
    val photo = rememberResolvedPlantPhoto(plant.photoUri)
    val room = RoomLocationLocalizer.localizedRoomName(plant.roomLocation)
    val lastWatered = plant.lastWateredDate
    val wateredText = if (lastWatered != null && now > 0) {
        val days = ((ReminderCalculator.normalizeToStartOfDay(now) - ReminderCalculator.normalizeToStartOfDay(lastWatered)) / 86_400_000.0)
            .roundToInt().coerceAtLeast(0)
        if (days == 0) stringResource(R.string.today_last_watered_today)
        else pluralStringResource(R.plurals.today_last_watered_days, days, days)
    } else null
    val forest = calmForestColor()
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().testTag("today_soil_card_${plant.id}")
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(
                        enabled = enabled,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.today_due_action_check_soil),
                        onClick = onCheckSoil
                    )
                    .testTag("today_task_row"),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (photo != null) {
                        AsyncImage(
                            model = photo,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Default.Eco, contentDescription = null)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(plant.customName, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(room, wateredText).joinToString(" • "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Large fonts or narrow screens: stack the buttons so words are never split mid-word.
                val stack = LocalDensity.current.fontScale >= 1.25f || maxWidth < 325.dp
                val checkButton: @Composable (Modifier) -> Unit = { m ->
                    Button(
                        onClick = onCheckSoil,
                        enabled = enabled,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = forest),
                        modifier = m.defaultMinSize(minHeight = 48.dp).testTag("today_check_soil_${plant.id}")
                    ) {
                        Text(stringResource(R.string.today_due_action_check_soil), textAlign = TextAlign.Center)
                    }
                }
                val moistButton: @Composable (Modifier) -> Unit = { m ->
                    OutlinedButton(
                        onClick = onStillMoist,
                        enabled = enabled,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = m.defaultMinSize(minHeight = 48.dp).testTag("today_still_moist_${plant.id}")
                    ) {
                        Text(stringResource(R.string.today_due_action_still_moist), color = forest, textAlign = TextAlign.Center)
                    }
                }
                if (stack) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        checkButton(Modifier.fillMaxWidth())
                        moistButton(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        checkButton(Modifier.weight(1f))
                        moistButton(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayTaskRow(
    plant: PlantEntity,
    action: String,
    enabled: Boolean = true,
    subtitle: String = plant.customName,
    tag: String = "today_task_row",
    onClick: () -> Unit
) {
    val photo = rememberResolvedPlantPhoto(plant.photoUri)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (photo != null) {
                    AsyncImage(
                        model = photo,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Default.Eco, contentDescription = null)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(action, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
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

