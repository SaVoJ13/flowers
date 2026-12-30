package com.flowers.app.ui.plants

import com.flowers.app.ui.home.PoisonEntry
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalConfiguration
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.flowers.app.BuildConfig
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
import com.flowers.app.ui.components.FlowersPrimaryPillButton
import com.flowers.app.ui.components.FlowersSurfaceCard
import com.flowers.app.ui.components.GrowthHistoryPhoto
import com.flowers.app.ui.components.GrowthHistoryRow
import com.flowers.app.ui.components.SafetyNotice
import com.flowers.app.ui.components.calmCardSurfaceColor
import com.flowers.app.ui.theme.BotanicalSpeciesTextStyle
import com.flowers.app.ui.theme.CalmCoachColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.flowers.app.domain.lia.LiaMoment
import androidx.compose.material3.OutlinedTextField

private val PillShape = RoundedCornerShape(999.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlantDetailScreen(
    plantId: Long,
    viewModel: PlantsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToDiagnosis: (Long) -> Unit,
    onNavigateToChat: (Long) -> Unit = {},
    onNavigateToEdit: ((Long) -> Unit)? = null,
    onPoison: (() -> Unit)? = null
) {
    val stateFlow = remember(plantId) { viewModel.getPlantDetail(plantId) }
    val uiState by stateFlow.collectAsState()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showSoilCheckDialog by remember { mutableStateOf(false) }
    var showWaterConfirmDialog by remember { mutableStateOf(false) }
    var showPhotoPickerDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val momentFailedMsg = stringResource(R.string.moment_save_failed)
    val momentFailedToast = { Toast.makeText(context, momentFailedMsg, Toast.LENGTH_SHORT).show() }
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
            val file = File(path)
            viewModel.updatePlantPhotoLocally(plantId, Uri.fromFile(file), context, temporarySource = file)
        } else if (!path.isNullOrBlank()) {
            File(path).delete()
        }
    }

    val activeLocale = Locale.getDefault()
    val dateFormat = remember(activeLocale.toLanguageTag()) {
        SimpleDateFormat("d MMMM yyyy, HH:mm", activeLocale)
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val backgroundColor = when {
        isDark -> CalmCoachColors.DarkBackground
        BuildConfig.NEW_NAV -> MaterialTheme.colorScheme.background
        else -> CalmCoachColors.WarmIvoryBackground
    }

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
                onMomentEdit = { id, text -> viewModel.editMoment(id, text) { momentFailedToast() } },
                onMomentDelete = { id -> viewModel.deleteMoment(id) { momentFailedToast() } },
                contentPadding = PaddingValues(
                    bottom = innerPadding.calculateBottomPadding() + 32.dp
                ),
                onPoisonClick = onPoison,
                onCheckSoilClick = { showSoilCheckDialog = true },
                onDiagnosisClick = { onNavigateToDiagnosis(plant.id) },
                onChatClick = { onNavigateToChat(plant.id) },
                onAddPhotoClick = { showPhotoPickerDialog = true },
                onBackClick = onNavigateBack,
                onEditClick = onNavigateToEdit?.let { edit -> { edit(plant.id) } },
                onDeleteClick = { showDeleteDialog = true }
            )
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

@OptIn(ExperimentalMaterial3Api::class)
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
    onMomentEdit: ((Long, String) -> Unit)? = null,
    onMomentDelete: ((Long) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(bottom = 24.dp),
    onCheckSoilClick: () -> Unit,
    onDiagnosisClick: () -> Unit,
    onChatClick: () -> Unit,
    onAddPhotoClick: (() -> Unit)? = null,
    onBackClick: () -> Unit = {},
    onEditClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null,
    onPoisonClick: (() -> Unit)? = null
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

    val photoHeight = (LocalConfiguration.current.screenHeightDp * 0.45f).dp
    val isPhalaenopsis = listOf(speciesNameLatin, plant.botanicalName, species?.nameLatin)
        .any { it?.trim()?.substringBefore(' ')?.equals("Phalaenopsis", ignoreCase = true) == true }
    val wateringAdvice = plant.wateringAdvice?.trim()?.takeIf { it.isNotEmpty() }
        ?: SoilCheckAdvisor.getSoilCheckAdvice(context, plant)
    val fact = if (isPhalaenopsis) {
        // NYBG Phalaenopsis guide: https://libguides.nybg.org/phalaenopsis
        stringResource(R.string.plant_detail_phalaenopsis_fact)
    } else {
        plant.description?.trim()?.takeIf { it.isNotEmpty() }
    }

    var showPlantMenu by remember { mutableStateOf(false) }
    var showCareHistory by rememberSaveable(plant.id) { mutableStateOf(false) }
    var showGrowthHistory by rememberSaveable(plant.id) { mutableStateOf(false) }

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
                    .height(photoHeight)
                    .background(CalmCoachColors.DeepForestGreen)
            ) {
                if (heroPhotoModel != null) {
                    AsyncImage(
                        model = heroPhotoModel,
                        contentDescription = plant.customName,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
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

                    if (onEditClick != null || onAddPhotoClick != null || onDeleteClick != null) Box {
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

        // Name and species.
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
            }
        }

        item { DossierBlock(plant) }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlantDetailAction(
                        label = stringResource(R.string.plant_detail_ask_ai),
                        icon = Icons.Default.Eco,
                        tag = "plant_detail_ask_lia_button",
                        onClick = onChatClick,
                        modifier = Modifier.weight(1f)
                    )
                    PlantDetailAction(
                        label = stringResource(R.string.plant_detail_photo_short),
                        icon = Icons.Default.CameraAlt,
                        tag = "plant_detail_diagnosis_button",
                        onClick = onDiagnosisClick,
                        modifier = Modifier.weight(1f)
                    )
                }
                PlantHistoryAction(
                    label = stringResource(R.string.plant_detail_care_history),
                    tag = "plant_detail_care_history_button",
                    onClick = { showCareHistory = true }
                )
                PlantHistoryAction(
                    label = stringResource(R.string.plant_detail_growth_history),
                    tag = "plant_detail_growth_history_button",
                    expanded = showGrowthHistory,
                    onClick = { showGrowthHistory = !showGrowthHistory }
                )
            }
        }

        if (showGrowthHistory) {
            item {
                GrowthHistoryRow(
                    photos = growthPhotos,
                    onAddPhotoClick = onAddPhotoClick,
                    modifier = Modifier.padding(horizontal = 16.dp).testTag("plant_detail_growth_history")
                )
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.plant_detail_lia_tips), style = MaterialTheme.typography.titleLarge)
                PlantDetailInfo(stringResource(R.string.plant_detail_stat_watering), wateringAdvice)
                if (isPhalaenopsis) {
                    PlantDetailInfo(
                        stringResource(R.string.plant_detail_stat_light),
                        stringResource(R.string.plant_detail_phalaenopsis_light)
                    )
                }
                TextButton(
                    onClick = onCheckSoilClick,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        .testTag("plant_detail_add_observation_button")
                ) {
                    Text(stringResource(R.string.plant_detail_start_check))
                }
            }
        }

        if (fact != null) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(stringResource(R.string.plant_detail_facts), style = MaterialTheme.typography.titleLarge)
                    FlowersSurfaceCard {
                        Text(fact, modifier = Modifier.padding(14.dp))
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.plant_detail_safety), style = MaterialTheme.typography.titleLarge)
                FlowersSurfaceCard {
                    SafetyNotice(toxic = speciesToxic, modifier = Modifier.padding(14.dp))
                }
                if (onPoisonClick != null) PoisonEntry(stringResource(R.string.poison_button), onPoisonClick)
            }
        }
    }

    if (showCareHistory) {
        ModalBottomSheet(
            onDismissRequest = { showCareHistory = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.75f)
                    .testTag("plant_detail_care_history_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = stringResource(R.string.plant_detail_history_title, events.size),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                if (events.isEmpty()) {
                    item { Text(stringResource(R.string.plant_detail_history_empty)) }
                } else {
                    items(events, key = { it.id }) { event ->
                        CareEventItem(event = event, dateFormat = dateFormat, onMomentEdit = onMomentEdit, onMomentDelete = onMomentDelete)
                    }
                }
            }
        }
    }
}

@Composable
fun CareEventItem(
    event: CareEventEntity,
    dateFormat: SimpleDateFormat,
    onMomentEdit: ((Long, String) -> Unit)? = null,
    onMomentDelete: ((Long) -> Unit)? = null
) {
    val isMoment = event.eventType == LiaMoment.EVENT_TYPE
    var menuOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val dateString = remember(event.timestamp, dateFormat) { dateFormat.format(Date(event.timestamp)) }
    val (icon, title) = when (event.eventType) {
        "WATER" -> Icons.Default.WaterDrop to stringResource(R.string.plant_detail_event_water)
        "DELAY" -> Icons.Default.Schedule to stringResource(R.string.plant_detail_event_delay)
        "SKIP" -> Icons.Default.SkipNext to stringResource(R.string.plant_detail_event_skip)
        "CHECK_STATE" -> Icons.Default.MedicalServices to stringResource(R.string.plant_detail_event_check_state)
        "HEALTH_CHECK" -> Icons.Default.CameraAlt to stringResource(R.string.plant_detail_event_health_check)
        LiaMoment.EVENT_TYPE -> Icons.Default.AutoAwesome to event.notes.orEmpty()
        com.flowers.app.domain.lia.LiaPlanCompletion.EVENT_TYPE ->
            Icons.Default.CheckCircle to stringResource(R.string.plant_detail_event_plan_summary)
        else -> Icons.Default.Eco to stringResource(R.string.plant_detail_event_other)
    }

    if (editing && onMomentEdit != null) {
        MomentEditDialog(
            initial = event.notes.orEmpty(),
            onSave = { onMomentEdit(event.id, it); editing = false },
            onDismiss = { editing = false }
        )
    }
    if (deleting && onMomentDelete != null) {
        MomentDeleteDialog(
            onConfirm = { onMomentDelete(event.id); deleting = false },
            onDismiss = { deleting = false }
        )
    }

    FlowersSurfaceCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CareHistoryRow(
                    icon = icon,
                    title = title,
                    subtitle = if (isMoment) stringResource(R.string.plant_detail_event_moment_subtitle, dateString) else dateString,
                    modifier = Modifier.weight(1f)
                )
                if (isMoment && onMomentEdit != null && onMomentDelete != null) {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.moment_menu_cd))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.moment_menu_edit)) },
                                onClick = { menuOpen = false; editing = true }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.moment_menu_delete)) },
                                onClick = { menuOpen = false; deleting = true }
                            )
                        }
                    }
                }
            }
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
            if (!isMoment && !event.notes.isNullOrBlank()) {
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

@Composable
private fun MomentEditDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val clean = LiaMoment.normalize(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.moment_edit_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(LiaMoment.MAX_TEXT_CHARS) },
                supportingText = { Text("${text.length}/${LiaMoment.MAX_TEXT_CHARS}") },
                minLines = 2
            )
        },
        confirmButton = {
            TextButton(onClick = { clean?.let(onSave) }, enabled = clean != null) {
                Text(stringResource(R.string.moment_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.moment_cancel)) } }
    )
}

@Composable
private fun MomentDeleteDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.moment_delete_title)) },
        text = { Text(stringResource(R.string.moment_delete_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.moment_menu_delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.moment_cancel)) } }
    )
}

@Composable
private fun PlantDetailAction(
    label: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 48.dp).testTag(tag),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

@Composable
private fun PlantHistoryAction(
    label: String,
    tag: String,
    expanded: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null
            )
        }
    }
}

@Composable
private fun PlantDetailInfo(title: String, text: String) {
    FlowersSurfaceCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
