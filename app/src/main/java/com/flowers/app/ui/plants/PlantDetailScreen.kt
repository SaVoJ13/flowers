package com.flowers.app.ui.plants

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WaterDamage
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.flowers.app.R
import com.flowers.app.data.image.AppPhotoPathResolver
import com.flowers.app.data.image.PhotoPathResolution
import com.flowers.app.data.image.PhotoScope
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.CarePodEntity
import com.flowers.app.data.local.entity.CatalogPlantEntity
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.domain.SoilCheckAdvisor
import com.flowers.app.ui.components.CareHistoryRow
import com.flowers.app.ui.components.ConfidenceLevel
import com.flowers.app.ui.components.FlowersPrimaryPillButton
import com.flowers.app.ui.components.FlowersSurfaceCard
import com.flowers.app.ui.components.GrowthHistoryPhoto
import com.flowers.app.ui.components.GrowthHistoryRow
import com.flowers.app.ui.components.LiaInsightCard
import com.flowers.app.ui.components.LiaPresenceState
import com.flowers.app.ui.components.SafetyNotice
import com.flowers.app.ui.components.calmCardSurfaceColor
import com.flowers.app.ui.components.calmForestColor
import com.flowers.app.ui.components.calmMutedSurfaceColor
import com.flowers.app.ui.components.calmSageContainerColor
import com.flowers.app.ui.components.calmSageTextColor
import com.flowers.app.ui.theme.BotanicalSpeciesTextStyle
import com.flowers.app.ui.theme.CalmCoachColors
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
    var showObservationSheet by remember { mutableStateOf(false) }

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

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val backgroundColor = if (isDark) CalmCoachColors.DarkBackground else CalmCoachColors.WarmIvoryBackground

    Scaffold(
        containerColor = backgroundColor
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
                speciesIsAi = uiState.species?.isAiGenerated ?: plant.isAiGenerated,
                speciesToxic = uiState.species?.toxicToPets ?: (plant.toxicityInfo?.contains("токсич", ignoreCase = true) == true),
                species = uiState.species,
                pods = uiState.pods,
                events = uiState.events,
                dateFormat = dateFormat,
                contentPadding = PaddingValues(
                    bottom = innerPadding.calculateBottomPadding() + 32.dp
                ),
                onCheckSoilClick = { showObservationSheet = true },
                onDiagnosisClick = { onNavigateToDiagnosis(plant.id) },
                onChatClick = { onNavigateToChat(plant.id) },
                onAddPhotoClick = { showPhotoPickerDialog = true },
                onBackClick = onNavigateBack,
                onEditClick = onNavigateToEdit?.let { edit -> { edit(plant.id) } },
                onDeleteClick = { showDeleteDialog = true }
            )
        }
    }

    // Observation action sheet triggered by "Додати спостереження"
    if (showObservationSheet && uiState.plant != null) {
        val plant = uiState.plant!!
        ModalBottomSheet(
            onDismissRequest = { showObservationSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.plant_detail_observation_sheet_title),
                    style = MaterialTheme.typography.titleLarge
                )
                ObservationOptionRow(
                    icon = Icons.Default.WaterDrop,
                    label = stringResource(R.string.plant_detail_obs_soil_check),
                    onClick = {
                        showObservationSheet = false
                        showSoilCheckDialog = true
                    }
                )
                ObservationOptionRow(
                    icon = Icons.Default.CameraAlt,
                    label = stringResource(R.string.plant_detail_obs_photo_diag),
                    onClick = {
                        showObservationSheet = false
                        onNavigateToDiagnosis(plant.id)
                    }
                )
                ObservationOptionRow(
                    icon = Icons.Default.AutoAwesome,
                    label = stringResource(R.string.plant_detail_obs_ask_lia),
                    onClick = {
                        showObservationSheet = false
                        onNavigateToChat(plant.id)
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // S07: Soil Check modal before any watering mutation
    if (showSoilCheckDialog && uiState.plant != null) {
        val plant = uiState.plant!!
        val advice = remember(plant, context) { SoilCheckAdvisor.getSoilCheckAdvice(context, plant) }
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

    // S16: Local photo recovery chooser
    if (showPhotoPickerDialog && uiState.plant != null) {
        AlertDialog(
            onDismissRequest = { showPhotoPickerDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.plant_detail_update_photo_title)) },
            text = { Text(stringResource(R.string.plant_detail_update_photo_body)) },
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
            text = { Text(stringResource(R.string.today_water_dialog_body, plant.customName)) },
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
            text = { Text(stringResource(R.string.plant_detail_delete_body, uiState.plant!!.customName)) },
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
private fun ObservationOptionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = calmMutedSurfaceColor(),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = calmForestColor())
            Text(text = label, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun PlantDetailContent(
    plant: PlantEntity,
    speciesNameUk: String?,
    speciesNameLatin: String?,
    speciesIsAi: Boolean,
    speciesToxic: Boolean,
    species: CatalogPlantEntity?,
    pods: List<CarePodEntity>,
    events: List<CareEventEntity>,
    dateFormat: SimpleDateFormat,
    contentPadding: PaddingValues = PaddingValues(bottom = 24.dp),
    onCheckSoilClick: () -> Unit,
    onDiagnosisClick: () -> Unit,
    onChatClick: () -> Unit,
    onAddPhotoClick: (() -> Unit)? = null,
    onBackClick: () -> Unit = {},
    onEditClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val resolver = remember(context) { AppPhotoPathResolver(context.filesDir) }

    fun resolvePhoto(uri: String?): Any? {
        return when {
            uri.isNullOrBlank() -> null
            uri.startsWith("content://") -> uri
            else -> (resolver.resolve(uri, PhotoScope.PLANT_OR_DIAGNOSIS) as? PhotoPathResolution.Resolved)?.file
        }
    }

    val heroPhotoModel = remember(plant.photoUri, resolver) { resolvePhoto(plant.photoUri) }
    val growthPhotos = remember(plant.photoUri, plant.createdAt, events, resolver) {
        val list = mutableListOf<GrowthHistoryPhoto>()
        events.filter { !it.photoUri.isNullOrBlank() }
            .sortedBy { it.timestamp }
            .forEach { event ->
                val resolved = resolvePhoto(event.photoUri)
                if (resolved != null) {
                    list.add(
                        GrowthHistoryPhoto(
                            id = "event_${event.id}",
                            photoModel = resolved,
                            timestamp = event.timestamp,
                            label = event.notes
                        )
                    )
                }
            }
        if (heroPhotoModel != null && list.none { it.photoModel == heroPhotoModel }) {
            list.add(
                0,
                GrowthHistoryPhoto(
                    id = "plant_${plant.id}",
                    photoModel = heroPhotoModel,
                    timestamp = plant.createdAt,
                    label = plant.customName
                )
            )
        }
        list
    }

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val diffDays = remember(plant.nextCheckDate, today) {
        val targetDate = Instant.ofEpochMilli(plant.nextCheckDate).atZone(zone).toLocalDate()
        ChronoUnit.DAYS.between(today, targetDate)
    }
    val isDue = diffDays <= 0L
    val shortStatus = if (isDue) {
        stringResource(R.string.calm_today_status_check)
    } else {
        stringResource(R.string.calm_today_status_ok)
    }

    var showPlantMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("plant_detail_list"),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1 & 2. Large photo at top with Back + Local plant menu overlaid
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(276.dp)
                    .background(CalmCoachColors.DeepForestGreen)
            ) {
                if (heroPhotoModel != null) {
                    AsyncImage(
                        model = heroPhotoModel,
                        contentDescription = plant.customName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF345E33), Color(0xFF1F3B20))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Eco,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.25f),
                            modifier = Modifier.size(96.dp)
                        )
                    }
                }

                // Subtle top scrim for icon buttons
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.36f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onBackClick,
                        shape = CircleShape,
                        color = calmCardSurfaceColor().copy(alpha = 0.92f),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("plant_detail_back_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.chat_navigate_back),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Box {
                        Surface(
                            onClick = { showPlantMenu = true },
                            shape = CircleShape,
                            color = calmCardSurfaceColor().copy(alpha = 0.92f),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("plant_detail_menu_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.plant_detail_menu_cd),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showPlantMenu,
                            onDismissRequest = { showPlantMenu = false }
                        ) {
                            if (onEditClick != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.plant_detail_edit_cd)) },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = {
                                        showPlantMenu = false
                                        onEditClick()
                                    }
                                )
                            }
                            if (onAddPhotoClick != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.plant_detail_update_photo_title)) },
                                    leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null) },
                                    onClick = {
                                        showPlantMenu = false
                                        onAddPhotoClick()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.plant_detail_diagnose)) },
                                leadingIcon = { Icon(Icons.Default.MedicalServices, contentDescription = null) },
                                onClick = {
                                    showPlantMenu = false
                                    onDiagnosisClick()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.plant_detail_ask_ai)) },
                                leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                                onClick = {
                                    showPlantMenu = false
                                    onChatClick()
                                }
                            )
                            if (onDeleteClick != null) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.plant_detail_delete_cd),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showPlantMenu = false
                                        onDeleteClick()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Under photo: Name, scientific name, short status
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = plant.customName,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val scientific = speciesNameLatin?.takeIf { it.isNotBlank() }
                    ?: speciesNameUk?.takeIf { it.isNotBlank() }
                if (!scientific.isNullOrBlank()) {
                    Text(
                        text = scientific,
                        style = BotanicalSpeciesTextStyle,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Surface(
                    shape = PillShape,
                    color = calmSageContainerColor()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Eco,
                            contentDescription = null,
                            tint = calmSageTextColor(),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = shortStatus,
                            style = MaterialTheme.typography.labelLarge,
                            color = calmSageTextColor()
                        )
                    }
                }
            }
        }

        // 4. Single Primary Action: "Додати спостереження"
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                Button(
                    onClick = onCheckSoilClick,
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CalmCoachColors.DeepForestGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("plant_detail_add_observation_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.plant_detail_add_observation),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 5. Compact status row: Watering, Light, Humidity
        item {
            val wateringValue = if (isDue) {
                stringResource(R.string.plant_detail_stat_watering_due)
            } else {
                stringResource(R.string.plant_detail_stat_watering_on_time)
            }
            val lightValue = when (plant.lightLevel.uppercase(Locale.ROOT)) {
                "DIRECT" -> stringResource(R.string.light_level_direct)
                "SHADE" -> stringResource(R.string.light_level_shade)
                else -> stringResource(R.string.plant_detail_stat_light_ok)
            }
            val humidityValue = stringResource(R.string.plant_detail_stat_humidity_comfort)
            val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = calmCardSurfaceColor()),
                border = if (isDark) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else BorderStroke(0.5.dp, CalmCoachColors.SoftDivider),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isDark) 0.dp else 1.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactStatColumn(
                        icon = Icons.Default.WaterDrop,
                        iconTint = calmForestColor(),
                        label = stringResource(R.string.plant_detail_stat_watering),
                        value = wateringValue,
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        modifier = Modifier.height(34.dp),
                        color = CalmCoachColors.SoftDivider
                    )
                    CompactStatColumn(
                        icon = Icons.Default.WbSunny,
                        iconTint = CalmCoachColors.CautionAmber,
                        label = stringResource(R.string.plant_detail_stat_light),
                        value = lightValue,
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        modifier = Modifier.height(34.dp),
                        color = CalmCoachColors.SoftDivider
                    )
                    CompactStatColumn(
                        icon = Icons.Default.WaterDamage,
                        iconTint = calmForestColor(),
                        label = stringResource(R.string.plant_detail_stat_humidity),
                        value = humidityValue,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 6. LIA Insight Card
        item {
            val confidence = when (plant.aiConfidence?.uppercase(Locale.ROOT)) {
                "HIGH" -> ConfidenceLevel.HIGH
                "MEDIUM" -> ConfidenceLevel.MEDIUM
                "LOW" -> ConfidenceLevel.LOW
                else -> if (speciesIsAi) ConfidenceLevel.MEDIUM else null
            }
            val recommendation = plant.wateringAdvice?.takeIf { it.isNotBlank() }
                ?: if (isDue) {
                    stringResource(R.string.plant_detail_lia_insight_due)
                } else {
                    stringResource(R.string.plant_detail_lia_insight_stable)
                }

            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                LiaInsightCard(
                    title = stringResource(R.string.plant_detail_lia_insight_title),
                    body = recommendation,
                    confidence = confidence,
                    liaState = if (isDue) LiaPresenceState.Caution else LiaPresenceState.Idle,
                    modifier = Modifier.testTag("plant_detail_lia_insight")
                )
            }
        }

        // 7. Growth History with real local user photos and empty state
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.plant_detail_growth_history),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                GrowthHistoryRow(
                    photos = growthPhotos,
                    onAddPhotoClick = onAddPhotoClick,
                    modifier = Modifier.testTag("plant_detail_growth_history")
                )
            }
        }

        // Safety Notice (if toxic or unverified)
        if (speciesToxic || !plant.toxicityInfo.isNullOrBlank()) {
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    FlowersSurfaceCard {
                        SafetyNotice(
                            toxic = speciesToxic,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }

        // Care Log Events
        if (events.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.plant_detail_history_title, events.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            items(events, key = { it.id }) { event ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    CareEventItem(event = event, dateFormat = dateFormat)
                }
            }
        }
    }
}

@Composable
private fun CompactStatColumn(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(calmSageContainerColor().copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
