package com.flowers.app.ui.plants

import android.net.Uri
import com.flowers.app.domain.SpeciesCorrection
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import com.flowers.app.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.flowers.app.data.local.entity.CatalogPlantEntity
import com.flowers.app.data.repository.FlowersRepository
import com.flowers.app.ui.components.AiUnavailableBanner
import com.flowers.app.ui.components.FlowersOutlinedPillButton
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditPlantScreen(
    plantId: Long?,
    viewModel: PlantsViewModel,
    repository: FlowersRepository,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val isEditMode = plantId != null && plantId != 0L

    if (isEditMode) {
        EditPlantContent(
            plantId = plantId!!,
            viewModel = viewModel,
            repository = repository,
            onNavigateBack = onNavigateBack
        )
    } else {
        AddPlantPhotoFlowContent(
            viewModel = viewModel,
            onNavigateBack = onNavigateBack
        )
    }
}

/**
 * Flowers 2.0: Додавання рослини за фото з ШІ-розпізнаванням та ручним підтвердженням (TASK-053).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPlantPhotoFlowContent(
    viewModel: PlantsViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val addPlantState by viewModel.addPlantUiState.collectAsState()

    // Тимчасовий файл поточної зйомки (шлях переживає поворот екрана). Для кожної зйомки новий,
    // щоб запізніле прибирання попередньої не зачепило новий знімок.
    var cameraTempPath by rememberSaveable { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = cameraTempPath?.let { File(it) }
        cameraTempPath = null
        if (success && file != null) {
            viewModel.onPhotoSelectedWithoutAi(Uri.fromFile(file), context, temporarySource = file)
        } else {
            file?.delete()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onPhotoSelectedWithoutAi(uri, context)
        }
    }

    // Системна кнопка «Назад»
    BackHandler {
        if (addPlantState !is AddPlantUiState.Idle) {
            viewModel.resetAddPlantFlow(discardPhoto = true)
        } else {
            onNavigateBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (addPlantState) {
                            is AddPlantUiState.Confirmation -> stringResource(R.string.add_plant_title_confirm)
                            is AddPlantUiState.AnalyzingWithAi -> stringResource(R.string.add_plant_title_recognizing)
                            is AddPlantUiState.ProcessingPhoto -> stringResource(R.string.add_plant_title_processing)
                            else -> stringResource(R.string.add_plant_title_new)
                        }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (addPlantState !is AddPlantUiState.Idle) {
                                viewModel.resetAddPlantFlow(discardPhoto = true)
                            } else {
                                onNavigateBack()
                            }
                        }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.chat_navigate_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val state = addPlantState) {
                is AddPlantUiState.Idle -> {
                    AddPlantSourceSelection(
                        onCameraClick = {
                            val file = File(context.cacheDir, "camera/camera_temp_${System.currentTimeMillis()}.jpg")
                            file.parentFile?.mkdirs()
                            val uri = try {
                                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                            } catch (_: Exception) {
                                null
                            }
                            if (uri != null) {
                                cameraTempPath = file.absolutePath
                                cameraLauncher.launch(uri)
                            }
                        },
                        onGalleryClick = {
                            galleryLauncher.launch("image/*")
                        },
                        onManualClick = {
                            viewModel.onManualEntryRequested()
                        }
                    )
                }

                is AddPlantUiState.ProcessingPhoto -> {
                    ProgressStateView(
                        title = stringResource(R.string.add_plant_processing_title),
                        subtitle = stringResource(R.string.add_plant_processing_subtitle),
                        onCancel = { viewModel.resetAddPlantFlow(discardPhoto = true) }
                    )
                }

                is AddPlantUiState.AnalyzingWithAi -> {
                    ProgressStateView(
                        title = stringResource(R.string.add_plant_analyzing_title),
                        subtitle = stringResource(R.string.add_plant_analyzing_subtitle),
                        onCancel = { viewModel.resetAddPlantFlow(discardPhoto = true) }
                    )
                }

                is AddPlantUiState.NotAPlantError -> {
                    ErrorStateView(
                        icon = Icons.Default.Warning,
                        title = stringResource(R.string.add_plant_not_plant_title),
                        message = com.flowers.app.data.remote.AiErrorMapper.localize(androidx.compose.ui.platform.LocalContext.current, state.message),
                        primaryButtonText = stringResource(R.string.add_plant_try_other_photo),
                        onPrimaryClick = { viewModel.resetAddPlantFlow(discardPhoto = true) },
                        secondaryButtonText = stringResource(R.string.add_plant_fill_manually),
                        onSecondaryClick = { viewModel.onManualEntryRequested(state.photoFile) }
                    )
                }

                is AddPlantUiState.ErrorFallback -> {
                    val localizedMsg = com.flowers.app.data.remote.AiErrorMapper.localize(
                        androidx.compose.ui.platform.LocalContext.current,
                        state.message
                    )
                    if (state.isOffline) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(20.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            AiUnavailableBanner(
                                reasonText = localizedMsg,
                                onContinueWithoutAi = { viewModel.onManualEntryRequested(state.photoFile) }
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            FlowersOutlinedPillButton(
                                text = stringResource(R.string.add_plant_try_other_photo),
                                onClick = { viewModel.resetAddPlantFlow(discardPhoto = true) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        ErrorStateView(
                            icon = Icons.Default.Warning,
                            title = stringResource(R.string.add_plant_ai_error_title),
                            message = localizedMsg,
                            primaryButtonText = stringResource(R.string.add_plant_fill_manually),
                            onPrimaryClick = { viewModel.onManualEntryRequested(state.photoFile) },
                            secondaryButtonText = stringResource(R.string.add_plant_try_other_photo),
                            onSecondaryClick = { viewModel.resetAddPlantFlow(discardPhoto = true) }
                        )
                    }
                }

                is AddPlantUiState.Confirmation -> {
                    // A new recognition result must refill the form, even if the "analyzing"
                    // state was too short to be drawn.
                    key(state.identification.nameUk, state.identification.nameLatin) {
                        PlantConfirmationForm(
                            state = state,
                            viewModel = viewModel,
                            onSave = { name, species, botanical, room, light, interval, advice, soil, toxicity, confidence, isAi ->
                                // Людина вписала інший вид, а латинська назва лишилася від розпізнаного.
                                val renamed = state.identification.nameLatin.isNotBlank() &&
                                    botanical.trim() == state.identification.nameLatin.trim() &&
                                    SpeciesCorrection.changed(state.identification.nameUk, species)
                                viewModel.savePlant(
                                    plantId = null,
                                    customName = name,
                                    speciesId = null,
                                    roomLocation = room,
                                    lightLevel = light,
                                    checkIntervalDays = interval,
                                    photoUri = state.photoFile?.takeIf { it.exists() && it.isFile && it.length() > 0 }?.absolutePath,
                                    speciesName = species,
                                    botanicalName = if (renamed) "" else botanical,
                                    description = if (renamed) null else state.identification.description,
                                    wateringAdvice = if (renamed) SpeciesCorrection.keepIfEdited(advice, state.identification.wateringAdvice) else advice,
                                    soilType = if (renamed) SpeciesCorrection.keepIfEdited(soil, state.identification.soilType) else soil,
                                    toxicityInfo = if (renamed) "UNKNOWN" else toxicity,
                                    aiConfidence = confidence,
                                    isAiGenerated = isAi,
                                    onSaved = onNavigateBack
                                )
                            },
                            onCancel = {
                                viewModel.resetAddPlantFlow(discardPhoto = true)
                                onNavigateBack()
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Екран вибору джерела фото або ручного введення.
 */
@Composable
private fun AddPlantSourceSelection(
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onManualClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.add_plant_source_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = stringResource(R.string.add_plant_source_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                onClick = onCameraClick,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 130.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = stringResource(R.string.add_plant_camera),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.add_plant_camera),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Card(
                onClick = onGalleryClick,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 130.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = stringResource(R.string.add_plant_gallery),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.add_plant_gallery),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        TextButton(
            onClick = onManualClick,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.add_plant_manual_no_photo),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

/**
 * Індикатор стану обробки/розпізнавання.
 */
@Composable
private fun ProgressStateView(
    title: String,
    subtitle: String,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(56.dp),
            strokeWidth = 4.dp
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(32.dp))
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
        ) {
            Text(stringResource(R.string.today_water_dialog_cancel))
        }
    }
}

/**
 * Відображення помилки або відсутності мережі з можливістю продовжити вручну.
 */
@Composable
private fun ErrorStateView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    primaryButtonText: String,
    onPrimaryClick: () -> Unit,
    secondaryButtonText: String,
    onSecondaryClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = onPrimaryClick,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(primaryButtonText)
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onSecondaryClick,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(secondaryButtonText)
        }
    }
}

/**
 * Екран обов'язкового підтвердження картки рослини Flowers 2.0 (TASK-053).
 */
@Composable
private fun PlantConfirmationForm(
    state: AddPlantUiState.Confirmation,
    viewModel: PlantsViewModel,
    onSave: (
        customName: String,
        speciesName: String,
        botanicalName: String,
        roomLocation: String,
        lightLevel: String,
        checkIntervalDays: Int,
        wateringAdvice: String,
        soilType: String,
        toxicityInfo: String,
        aiConfidence: String,
        isAiGenerated: Boolean
    ) -> Unit,
    onCancel: () -> Unit
) {
    val isSaving by viewModel.isSaving.collectAsState()
    var hasSwitchedToAlternative by rememberSaveable { mutableStateOf(false) }

    val defaultPlantName = stringResource(R.string.add_plant_default_name)
    val initialDraft = remember(state) { if (state.isOfflineFallback) viewModel.pendingDraft else null }
    var customName by rememberSaveable {
        mutableStateOf(
            initialDraft?.customName?.takeIf { it.isNotBlank() }
                ?: state.identification.nameUk.ifBlank { defaultPlantName }
        )
    }
    var speciesName by rememberSaveable { mutableStateOf(initialDraft?.speciesName ?: state.identification.nameUk) }
    var botanicalName by rememberSaveable { mutableStateOf(initialDraft?.botanicalName ?: state.identification.nameLatin) }
    var roomLocation by rememberSaveable { mutableStateOf(initialDraft?.roomLocation ?: RoomLocationLocalizer.DEFAULT_ROOM_KEY) }
    var lightLevel by rememberSaveable { mutableStateOf(initialDraft?.lightLevel ?: state.identification.lightLevel) }
    var checkIntervalDays by rememberSaveable {
        mutableFloatStateOf((initialDraft?.checkIntervalDays ?: state.identification.defaultCheckIntervalDays).toFloat())
    }
    var wateringAdvice by rememberSaveable { mutableStateOf(initialDraft?.wateringAdvice ?: state.identification.wateringAdvice.orEmpty()) }
    var soilType by rememberSaveable { mutableStateOf(initialDraft?.soilType ?: state.identification.soilType.orEmpty()) }
    var toxicityInfo by rememberSaveable { mutableStateOf(initialDraft?.toxicityInfo ?: (state.identification.toxicityInfo ?: "UNKNOWN")) }

    LaunchedEffect(
        customName,
        speciesName,
        botanicalName,
        roomLocation,
        lightLevel,
        checkIntervalDays,
        wateringAdvice,
        soilType,
        toxicityInfo
    ) {
        viewModel.updatePendingDraft(
            AddPlantDraft(
                customName = customName,
                speciesName = speciesName,
                botanicalName = botanicalName,
                roomLocation = roomLocation,
                lightLevel = lightLevel,
                checkIntervalDays = checkIntervalDays.toInt(),
                wateringAdvice = wateringAdvice,
                soilType = soilType,
                toxicityInfo = toxicityInfo
            )
        )
    }

    val commonRooms = RoomLocationLocalizer.standardRooms

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        // 1. Попередній перегляд фото (якщо фото є) + добровільне AI-розпізнавання (S05)
        if (state.photoFile != null && state.photoFile.exists() && state.photoFile.isFile && state.photoFile.length() > 0) {
            AsyncImage(
                model = state.photoFile,
                contentDescription = stringResource(R.string.add_plant_photo_cd),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(20.dp)),
                contentScale = ContentScale.Crop
            )
            if (state.isOfflineFallback) {
                OutlinedButton(
                    onClick = { viewModel.identifyPendingPhotoWithAi() },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("identify_photo_ai_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.add_plant_identify_ai))
                }
            }
        }

        // 2. Бейдж впевненості ШІ
        ConfidenceBadge(
            confidence = if (hasSwitchedToAlternative) "LOW" else state.identification.confidence,
            isOffline = state.isOfflineFallback,
            isAlternative = hasSwitchedToAlternative
        )

        // 3. Альтернативні варіанти виду (якщо є)
        if (state.identification.alternativeSpecies.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.add_plant_candidates_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.identification.alternativeSpecies.forEach { alt ->
                        FilterChip(
                            selected = speciesName == alt,
                            onClick = {
                                if (speciesName != alt) {
                                    speciesName = alt
                                    if (customName == state.identification.nameUk || customName == defaultPlantName) {
                                        customName = alt
                                    }
                                    // Безпека: при виборі іншого виду скидаємо залежні рекомендації попереднього виду
                                    botanicalName = ""
                                    wateringAdvice = ""
                                    soilType = ""
                                    toxicityInfo = "UNKNOWN"
                                    hasSwitchedToAlternative = true
                                }
                            },
                            label = { Text(alt) }
                        )
                    }
                }

                if (hasSwitchedToAlternative) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.add_plant_candidate_reset_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }

        // 4. Назва вазона
        OutlinedTextField(
            value = customName,
            onValueChange = { customName = it },
            label = { Text(stringResource(R.string.add_plant_field_custom_name)) },
            placeholder = { Text(stringResource(R.string.add_plant_field_custom_name_hint)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        // 5. Вид та ботанічна назва
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = speciesName,
                onValueChange = { speciesName = it },
                label = { Text(stringResource(R.string.add_plant_field_species)) },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = botanicalName,
                onValueChange = { botanicalName = it },
                label = { Text(stringResource(R.string.add_plant_field_latin)) },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

        // 6. Розташування (кімната)
        Text(
            text = stringResource(R.string.add_plant_field_room),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            commonRooms.forEach { room ->
                FilterChip(
                    selected = roomLocation == room,
                    onClick = { roomLocation = room },
                    label = { Text(RoomLocationLocalizer.localizedRoomName(room)) }
                )
            }
        }

        // 7. Освітлення
        Text(
            text = stringResource(R.string.add_plant_field_light),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = lightLevel == "SHADE",
                onClick = { lightLevel = "SHADE" },
                label = { Text(stringResource(R.string.light_level_shade)) }
            )
            FilterChip(
                selected = lightLevel == "INDIRECT",
                onClick = { lightLevel = "INDIRECT" },
                label = { Text(stringResource(R.string.light_level_indirect)) }
            )
            FilterChip(
                selected = lightLevel == "DIRECT",
                onClick = { lightLevel = "DIRECT" },
                label = { Text(stringResource(R.string.light_level_direct)) }
            )
        }

        // 8. Інтервал перевірки ґрунту
        Text(
            text = stringResource(R.string.add_plant_interval_label, checkIntervalDays.toInt()),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Slider(
            value = checkIntervalDays,
            onValueChange = { checkIntervalDays = it },
            valueRange = 3f..21f,
            steps = 17,
            modifier = Modifier.fillMaxWidth()
        )

        // 9. Рекомендації ШІ + обов'язковий SafetyNotice (ADR-014 / P0-2: токсичність не генерується ШІ)
        if (wateringAdvice.isNotBlank() || soilType.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.add_plant_care_tips_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (wateringAdvice.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.add_plant_care_watering, wateringAdvice),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (soilType.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.add_plant_care_soil, soilType),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        com.flowers.app.ui.components.SafetyNotice(toxic = false)

        Spacer(modifier = Modifier.height(4.dp))

        // 10. Кнопки збереження та скасування (із захистом від повторних натискань)
        Button(
            onClick = {
                if (customName.isNotBlank() && !isSaving) {
                    onSave(
                        customName.trim(),
                        speciesName.trim(),
                        botanicalName.trim(),
                        roomLocation,
                        lightLevel,
                        checkIntervalDays.toInt(),
                        wateringAdvice.trim(),
                        soilType.trim(),
                        toxicityInfo.trim(),
                        if (hasSwitchedToAlternative) "LOW" else state.identification.confidence,
                        !state.isOfflineFallback && !hasSwitchedToAlternative
                    )
                }
            },
            enabled = customName.isNotBlank() && !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp),
            shape = RoundedCornerShape(999.dp)
        ) {
            Text(
                text = if (isSaving) stringResource(R.string.add_plant_saving) else stringResource(R.string.add_plant_save_cta),
                style = MaterialTheme.typography.titleMedium
            )
        }

        OutlinedButton(
            onClick = onCancel,
            enabled = !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            shape = RoundedCornerShape(999.dp)
        ) {
            Text(stringResource(R.string.today_water_dialog_cancel))
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ConfidenceBadge(
    confidence: String,
    isOffline: Boolean,
    isAlternative: Boolean = false
) {
    val (text, containerColor, contentColor, icon) = when {
        isAlternative -> Quadruple(
            stringResource(R.string.add_plant_badge_manual_alt),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Default.Info
        )
        isOffline -> Quadruple(
            stringResource(R.string.add_plant_badge_manual_offline),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.Info
        )
        confidence.equals("HIGH", ignoreCase = true) -> Quadruple(
            stringResource(R.string.add_plant_badge_conf_high),
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Default.CheckCircle
        )
        confidence.equals("MEDIUM", ignoreCase = true) -> Quadruple(
            stringResource(R.string.add_plant_badge_conf_medium),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Default.Warning
        )
        else -> Quadruple(
            stringResource(R.string.add_plant_badge_conf_low),
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Default.Info
        )
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

/**
 * Редагування існуючої рослини (сумісність із Flowers 1.0).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditPlantContent(
    plantId: Long,
    viewModel: PlantsViewModel,
    repository: FlowersRepository,
    onNavigateBack: () -> Unit
) {
    val catalogPlants by repository.getAllCatalogPlants().collectAsState(initial = emptyList())
    val isSaving by viewModel.isSaving.collectAsState()

    var customName by remember { mutableStateOf("") }
    var selectedSpecies by remember { mutableStateOf<CatalogPlantEntity?>(null) }
    var speciesText by remember { mutableStateOf("") }
    var savedSpeciesText by remember { mutableStateOf("") }
    var savedSpeciesId by remember { mutableStateOf<String?>(null) }
    var roomLocation by remember { mutableStateOf(RoomLocationLocalizer.DEFAULT_ROOM_KEY) }
    var lightLevel by remember { mutableStateOf("INDIRECT") }
    var checkIntervalDays by remember { mutableFloatStateOf(7f) }
    var isExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(plantId, catalogPlants) {
        val plant = repository.getPlantById(plantId)
        if (plant != null) {
            customName = plant.customName
            roomLocation = plant.roomLocation
            lightLevel = plant.lightLevel
            checkIntervalDays = plant.checkIntervalDays.toFloat()
            speciesText = plant.speciesName.orEmpty()
            savedSpeciesText = plant.speciesName.orEmpty()
            savedSpeciesId = plant.speciesId
            if (plant.speciesId != null) {
                selectedSpecies = catalogPlants.find { it.id == plant.speciesId }
                    ?: repository.getCatalogPlantById(plant.speciesId)
            }
        }
    }

    val commonRooms = RoomLocationLocalizer.standardRooms

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.edit_plant_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.chat_navigate_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = customName,
                onValueChange = { customName = it },
                label = { Text(stringResource(R.string.add_plant_field_custom_name)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            ExposedDropdownMenuBox(
                expanded = isExpanded,
                onExpandedChange = { isExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = selectedSpecies?.let { "${it.nameUk} (${it.nameLatin})" } ?: "",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.edit_plant_species_label)) },
                    placeholder = { Text(stringResource(R.string.edit_plant_species_placeholder)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isExpanded) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = isExpanded,
                    onDismissRequest = { isExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_plant_species_custom)) },
                        onClick = {
                            selectedSpecies = null
                            isExpanded = false
                        }
                    )
                    catalogPlants.forEach { species ->
                        DropdownMenuItem(
                            text = { Text("${species.nameUk} (${species.nameLatin})") },
                            onClick = {
                                selectedSpecies = species
                                if (customName.isBlank()) {
                                    customName = species.nameUk
                                }
                                checkIntervalDays = species.defaultCheckIntervalDays.toFloat()
                                isExpanded = false
                            }
                        )
                    }
                }
            }

            if (selectedSpecies == null) {
                OutlinedTextField(
                    value = speciesText,
                    onValueChange = { speciesText = it },
                    label = { Text(stringResource(R.string.add_plant_field_species)) },
                    modifier = Modifier.fillMaxWidth().testTag("edit_species_field"),
                    singleLine = true
                )
            }

            Text(
                text = stringResource(R.string.add_plant_field_room),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                commonRooms.forEach { room ->
                    FilterChip(
                        selected = roomLocation == room,
                        onClick = { roomLocation = room },
                        label = { Text(RoomLocationLocalizer.localizedRoomName(room)) }
                    )
                }
            }

            Text(
                text = stringResource(R.string.add_plant_field_light),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = lightLevel == "SHADE",
                    onClick = { lightLevel = "SHADE" },
                    label = { Text(stringResource(R.string.light_level_shade)) }
                )
                FilterChip(
                    selected = lightLevel == "INDIRECT",
                    onClick = { lightLevel = "INDIRECT" },
                    label = { Text(stringResource(R.string.light_level_indirect)) }
                )
                FilterChip(
                    selected = lightLevel == "DIRECT",
                    onClick = { lightLevel = "DIRECT" },
                    label = { Text(stringResource(R.string.light_level_direct)) }
                )
            }

            Text(
                text = stringResource(R.string.add_plant_interval_label, checkIntervalDays.toInt()),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Slider(
                value = checkIntervalDays,
                onValueChange = { checkIntervalDays = it },
                valueRange = 3f..21f,
                steps = 17,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    if (customName.isNotBlank() && !isSaving) {
                        val catalog = selectedSpecies?.takeIf { it.id != savedSpeciesId }
                        val newSpecies = catalog?.nameUk
                            ?: speciesText.trim().takeIf { selectedSpecies == null && SpeciesCorrection.changed(savedSpeciesText, it) }
                        viewModel.savePlant(
                            plantId = plantId,
                            // Новий вид: латинська назва й поради старого виду більше не діють.
                            speciesName = newSpecies,
                            botanicalName = newSpecies?.let { catalog?.nameLatin.orEmpty() },
                            description = newSpecies?.let { "" },
                            wateringAdvice = newSpecies?.let { "" },
                            soilType = newSpecies?.let { "" },
                            toxicityInfo = newSpecies?.let {
                                if (catalog != null && !catalog.isAiGenerated && catalog.toxicToPets) "Токсична для тварин (за каталогом)" else "UNKNOWN"
                            },
                            customName = customName.trim(),
                            speciesId = selectedSpecies?.id,
                            roomLocation = roomLocation,
                            lightLevel = lightLevel,
                            checkIntervalDays = checkIntervalDays.toInt(),
                            photoUri = null,
                            onSaved = onNavigateBack
                        )
                    }
                },
                enabled = customName.isNotBlank() && !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = if (isSaving) stringResource(R.string.add_plant_saving) else stringResource(R.string.edit_plant_save_cta),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
