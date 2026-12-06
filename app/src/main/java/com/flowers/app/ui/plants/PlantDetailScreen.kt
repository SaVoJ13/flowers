package com.flowers.app.ui.plants

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.flowers.app.R
import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.image.PhotoPathResolution
import com.flowers.app.data.image.PhotoScope
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.domain.SoilCheckAdvisor
import com.flowers.app.ui.components.AiDisclaimerText
import com.flowers.app.ui.components.AiReportButton
import com.flowers.app.ui.components.CareHistoryRow
import com.flowers.app.ui.components.CarePodCard
import com.flowers.app.ui.components.FlowersPrimaryPillButton
import com.flowers.app.ui.components.FlowersSurfaceCard
import com.flowers.app.ui.components.MissingPhotoPlaceholder
import com.flowers.app.ui.components.SafetyNotice
import com.flowers.app.ui.components.StatusDotWithLabel
import com.flowers.app.ui.theme.BotanicalSpeciesTextStyle
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

private val PillShape = RoundedCornerShape(999.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlantDetailScreen(
    plantId: Long,
    viewModel: PlantsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToDiagnosis: (Long) -> Unit,
    onNavigateToChat: (Long) -> Unit = {},
    onNavigateToEdit: ((Long) -> Unit)? = null
) {
    val stateFlow = remember(plantId) { viewModel.getPlantDetail(plantId) }
    val uiState by stateFlow.collectAsState()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showSoilCheckDialog by remember { mutableStateOf(false) }
    var showWaterConfirmDialog by remember { mutableStateOf(false) }
    var showPhotoPickerDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var cameraTempPath by rememberSaveable { mutableStateOf<String?>(null) }
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.updatePlantPhotoLocally(plantId, uri, context)
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val path = cameraTempPath
        cameraTempPath = null
        if (success && !path.isNullOrBlank()) {
            viewModel.updatePlantPhotoLocally(plantId, Uri.fromFile(File(path)), context)
        } else if (!path.isNullOrBlank()) {
            File(path).delete()
        }
    }

    val activeLocale = Locale.getDefault()
    val dateFormat = remember(activeLocale.toLanguageTag()) {
        SimpleDateFormat("d MMMM yyyy, HH:mm", activeLocale)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.plant?.customName ?: stringResource(R.string.plant_detail_title_fallback),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.chat_navigate_back)
                        )
                    }
                },
                actions = {
                    if (uiState.plant != null) {
                        if (onNavigateToEdit != null) {
                            IconButton(
                                onClick = { onNavigateToEdit(plantId) },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = stringResource(R.string.plant_detail_edit_cd)
                                )
                            }
                        }
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(R.string.plant_detail_delete_cd),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (uiState.plant == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.plant_detail_not_found), style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(16.dp))
                    FlowersPrimaryPillButton(
                        text = stringResource(R.string.plant_detail_back_to_plants),
                        onClick = onNavigateBack
                    )
                }
            }
        } else {
            val plant = uiState.plant!!
            PlantDetailContent(
                plant = plant,
                speciesNameUk = uiState.species?.nameUk ?: plant.speciesName,
                speciesNameLatin = uiState.species?.nameLatin ?: plant.botanicalName,
                speciesIsAi = uiState.species?.isAiGenerated ?: false,
                speciesToxic = uiState.species?.toxicToPets ?: false,
                species = uiState.species,
                pods = uiState.pods,
                events = uiState.events,
                dateFormat = dateFormat,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 32.dp
                ),
                onCheckSoilClick = { showSoilCheckDialog = true },
                onDiagnosisClick = { onNavigateToDiagnosis(plant.id) },
                onChatClick = { onNavigateToChat(plant.id) },
                onAddPhotoClick = { showPhotoPickerDialog = true }
            )
        }
    }

    // S07: Soil Check modal before any watering mutation
    if (showSoilCheckDialog && uiState.plant != null) {
        val plant = uiState.plant!!
        val soilContext = androidx.compose.ui.platform.LocalContext.current
        val advice = remember(plant, soilContext) { SoilCheckAdvisor.getSoilCheckAdvice(soilContext, plant) }
        AlertDialog(
            onDismissRequest = { showSoilCheckDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.plant_detail_soil_check_title)) },
            text = { Text(advice) },
            confirmButton = {
                Button(
                    onClick = {
                        showSoilCheckDialog = false
                        showWaterConfirmDialog = true
                    },
                    shape = PillShape,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.plant_detail_soil_dry_water))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showSoilCheckDialog = false
                        viewModel.snoozeSoilCheck(plant, 2)
                    },
                    shape = PillShape,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.plant_detail_soil_still_moist_2d))
                }
            }
        )
    }

    // S16: Local photo recovery chooser (Gallery or Camera, zero AI calls, preserves plant data)
    if (showPhotoPickerDialog && uiState.plant != null) {
        AlertDialog(
            onDismissRequest = { showPhotoPickerDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.plant_detail_update_photo_title)) },
            text = {
                Text(stringResource(R.string.plant_detail_update_photo_body))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPhotoPickerDialog = false
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = PillShape,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.chat_choose_gallery))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showPhotoPickerDialog = false
                        val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
                        val tempFile = File(cameraDir, "detail_camera_${System.currentTimeMillis()}.jpg")
                        cameraTempPath = tempFile.absolutePath
                        val uri = try {
                            FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                tempFile
                            )
                        } catch (_: Exception) {
                            null
                        }
                        if (uri != null) {
                            cameraLauncher.launch(uri)
                        }
                    },
                    shape = PillShape,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.chat_take_photo))
                }
            }
        )
    }

    // S08: Explicit watering confirmation dialog
    if (showWaterConfirmDialog && uiState.plant != null) {
        val plant = uiState.plant!!
        AlertDialog(
            onDismissRequest = { showWaterConfirmDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.today_water_dialog_title)) },
            text = {
                Text(
                    stringResource(R.string.today_water_dialog_body, plant.customName)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWaterConfirmDialog = false
                        viewModel.performWatering(plant)
                    },
                    shape = PillShape,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.today_water_dialog_confirm))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showWaterConfirmDialog = false },
                    shape = PillShape,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.today_water_dialog_cancel))
                }
            }
        )
    }

    if (showDeleteDialog && uiState.plant != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.plant_detail_delete_title)) },
            text = {
                Text(
                    stringResource(R.string.plant_detail_delete_body, uiState.plant!!.customName)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deletePlant(uiState.plant!!, onDeleted = onNavigateBack)
                    },
                    shape = PillShape,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.plant_detail_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.today_water_dialog_cancel))
                }
            }
        )
    }
}

@Composable
fun PlantDetailContent(
    plant: PlantEntity,
    speciesNameUk: String?,
    speciesNameLatin: String?,
    speciesIsAi: Boolean,
    speciesToxic: Boolean,
    species: com.flowers.app.data.local.entity.CatalogPlantEntity?,
    pods: List<com.flowers.app.data.local.entity.CarePodEntity>,
    events: List<CareEventEntity>,
    dateFormat: SimpleDateFormat,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onCheckSoilClick: () -> Unit,
    onDiagnosisClick: () -> Unit,
    onChatClick: () -> Unit,
    onAddPhotoClick: (() -> Unit)? = null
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

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val diffDays = remember(plant.nextCheckDate, today) {
        val targetDate = Instant.ofEpochMilli(plant.nextCheckDate).atZone(zone).toLocalDate()
        ChronoUnit.DAYS.between(today, targetDate)
    }
    val statusText = if (diffDays <= 0L) {
        stringResource(R.string.plant_detail_check_today)
    } else {
        stringResource(R.string.plant_detail_next_check_in_days, diffDays)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("plant_detail_list"),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // S06 Hero Photo OR S16 MissingPhotoPlaceholder
        item {
            if (photoModel != null) {
                AsyncImage(
                    model = photoModel,
                    contentDescription = plant.customName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(20.dp))
                )
            } else {
                MissingPhotoPlaceholder(onAddPhotoClick = onAddPhotoClick)
            }
        }

        // S06 Passport Card (D3 §3.5)
        item {
            FlowersSurfaceCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = plant.customName,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleSpecies = listOfNotNull(
                        speciesNameUk?.takeIf { it.isNotBlank() },
                        speciesNameLatin?.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")
                    if (subtitleSpecies.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = subtitleSpecies,
                            style = BotanicalSpeciesTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val lightLabel = when (plant.lightLevel.uppercase(Locale.ROOT)) {
                        "DIRECT" -> stringResource(R.string.light_level_direct)
                        "SHADE" -> stringResource(R.string.light_level_shade)
                        "INDIRECT" -> stringResource(R.string.light_level_indirect)
                        else -> plant.lightLevel
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val localizedRoom = RoomLocationLocalizer.localizedRoomName(plant.roomLocation)
                    val intervalText = stringResource(R.string.plant_detail_interval_every_days, plant.checkIntervalDays)
                    Text(
                        text = "$localizedRoom • $lightLabel • $intervalText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            StatusDotWithLabel(
                                label = statusText,
                                dotColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Quick Action Buttons (D3 §3.5: primary CTA + adaptive secondary pair)
        item {
            val fontScale = LocalDensity.current.fontScale
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowersPrimaryPillButton(
                    text = stringResource(R.string.today_due_action_check_soil),
                    onClick = onCheckSoilClick,
                    modifier = Modifier.fillMaxWidth()
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackVertically = maxWidth < 330.dp || fontScale >= 1.4f
                    if (stackVertically) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DiagnosisPillButton(onDiagnosisClick, Modifier.fillMaxWidth())
                            AskAiPillButton(onChatClick, Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DiagnosisPillButton(onDiagnosisClick, Modifier.weight(1f))
                            AskAiPillButton(onChatClick, Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Care Pods Carousel + обов'язковий SafetyNotice (P0-2: навіть коли species == null або pods.isEmpty())
        item {
            Column {
                if (pods.isNotEmpty()) {
                    Row(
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
                            text = stringResource(R.string.plant_detail_pods_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                species?.let { sp ->
                    if (speciesIsAi) {
                        AiDisclaimerText()
                        AiReportButton(sp)
                    }
                }
                SafetyNotice(toxic = species != null && !speciesIsAi && speciesToxic)
                if (pods.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(pods) { pod -> CarePodCard(pod = pod) }
                    }
                }
            }
        }

        // Care History Timeline
        item {
            Text(
                text = stringResource(R.string.plant_detail_history_title, events.size),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (events.isEmpty()) {
            item {
                FlowersSurfaceCard {
                    Text(
                        text = stringResource(R.string.plant_detail_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(events, key = { it.id }) { event ->
                CareEventItem(event = event, dateFormat = dateFormat)
            }
        }
    }
}

@Composable
private fun DiagnosisPillButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        shape = PillShape,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Icon(Icons.Default.MedicalServices, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.plant_detail_diagnose),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AskAiPillButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(
        onClick = onClick,
        shape = PillShape,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag("btn_ask_ai_chat")
    ) {
        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.plant_detail_ask_ai),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CareEventItem(
    event: CareEventEntity,
    dateFormat: SimpleDateFormat
) {
    val dateString = remember(event.timestamp, dateFormat) { dateFormat.format(Date(event.timestamp)) }
    val (icon, title) = when (event.eventType) {
        "WATER" -> Icons.Default.WaterDrop to stringResource(R.string.plant_detail_event_water)
        "DELAY" -> Icons.Default.Schedule to stringResource(R.string.plant_detail_event_delay)
        "SKIP" -> Icons.Default.SkipNext to stringResource(R.string.plant_detail_event_skip)
        "CHECK_STATE" -> Icons.Default.MedicalServices to stringResource(R.string.plant_detail_event_check_state)
        "HEALTH_CHECK" -> Icons.Default.CameraAlt to stringResource(R.string.plant_detail_event_health_check)
        else -> Icons.Default.Eco to stringResource(R.string.plant_detail_event_other)
    }

    FlowersSurfaceCard {
        Column(modifier = Modifier.padding(14.dp)) {
            CareHistoryRow(
                icon = icon,
                title = title,
                subtitle = dateString
            )
            if (!event.photoUri.isNullOrBlank()) {
                val context = LocalContext.current
                val resolver = remember(context) { AppPhotoPathResolver(context.filesDir) }
                val resolution = remember(event.photoUri, resolver) {
                    if (event.photoUri.startsWith("content://")) null
                    else resolver.resolve(event.photoUri, PhotoScope.PLANT_OR_DIAGNOSIS)
                }
                when {
                    event.photoUri.startsWith("content://") -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        AsyncImage(
                            model = event.photoUri,
                            contentDescription = stringResource(R.string.plant_detail_event_photo_cd),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    resolution is PhotoPathResolution.Resolved -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        AsyncImage(
                            model = resolution.file,
                            contentDescription = stringResource(R.string.plant_detail_event_photo_cd),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    resolution is PhotoPathResolution.Missing -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.plant_detail_event_photo_missing),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (!event.notes.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = event.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
