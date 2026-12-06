package com.flowers.app.ui.diagnosis

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.flowers.app.R
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.flowers.app.data.remote.PlantHealthDiagnosisResponse
import com.flowers.app.ui.components.AiUnavailableBanner
import java.io.File

private val DiagnosisCardShape = RoundedCornerShape(20.dp)
private val DiagnosisPillShape = RoundedCornerShape(999.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlantDiagnosisScreen(
    viewModel: DiagnosisViewModel,
    onNavigateBack: () -> Unit,
    captureManager: CameraCaptureManager = remember { CameraCaptureManager() }
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    DisposableEffect(Unit) {
        onDispose {
            captureManager.cleanUpActiveSession()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val session = captureManager.activeSession
        val file = session?.file
        if (success && file != null && file.exists()) {
            val uri = try {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } catch (_: Exception) {
                null
            }
            if (uri != null) {
                // Фіксуємо конкретну сесію для callback'а, щоб запізнілий виклик
                // очистив тільки власний файл і не зачіпав нову сесію
                val sessionToClean = session
                viewModel.onPhotoSelected(
                    uri = uri,
                    context = context,
                    onProcessed = { captureManager.cleanUpSession(sessionToClean) }
                )
            } else {
                captureManager.cleanUpSession(session)
            }
        } else {
            captureManager.cleanUpSession(session)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onPhotoSelected(uri, context)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.diagnosis_title)) },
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
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header plant info
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val plantLabel = uiState.plant?.customName ?: stringResource(R.string.diagnosis_plant_fallback)
                        Text(
                            text = stringResource(R.string.diagnosis_header, plantLabel),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        uiState.plant?.speciesName?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (uiState.mode != DiagnosisMode.MODE_SELECTION) {
                        TextButton(onClick = { viewModel.resetToModeSelection() }) {
                            Text(stringResource(R.string.diagnosis_change_mode))
                        }
                    }
                }

                // ----------------------------------------------------
                // Режим 1: Вибір способу діагностики (Головне меню)
                // ----------------------------------------------------
                if (uiState.mode == DiagnosisMode.MODE_SELECTION) {
                    Text(
                        text = stringResource(R.string.diagnosis_choose_mode),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    // Картка 1: Фото-діагностика ШІ
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_photo_diagnosis")
                            .clickable { viewModel.selectMode(DiagnosisMode.PHOTO_DIAGNOSIS) },
                        shape = DiagnosisCardShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.PhotoCamera,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.diagnosis_photo_mode_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.diagnosis_photo_mode_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }

                    // Картка 2: Ручний вибір симптомів (Дерево рішень)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_manual_diagnosis")
                            .clickable { viewModel.selectMode(DiagnosisMode.MANUAL_SYMPTOMS) },
                        shape = DiagnosisCardShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.FormatListBulleted,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.diagnosis_manual_mode_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.diagnosis_manual_mode_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // ----------------------------------------------------
                // Режим 2: Фото-діагностика ШІ (TASK-055)
                // ----------------------------------------------------
                if (uiState.mode == DiagnosisMode.PHOTO_DIAGNOSIS) {
                    when (val step = uiState.photoStep) {
                        is PhotoDiagnosisStep.PickPhoto -> {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = DiagnosisCardShape,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        Icons.Default.PhotoCamera,
                                        contentDescription = null,
                                        modifier = Modifier.size(48.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = stringResource(R.string.diagnosis_take_photo_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(R.string.diagnosis_take_photo_desc),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(20.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                val cameraDir = File(context.cacheDir, "camera")
                                                val session = captureManager.prepareCapture(cameraDir)
                                                val uri = try {
                                                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", session.file)
                                                } catch (_: Exception) {
                                                    null
                                                }
                                                if (uri != null) {
                                                    cameraLauncher.launch(uri)
                                                } else {
                                                    captureManager.cleanUpSession(session)
                                                }
                                            },
                                            enabled = !uiState.isSaving,
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("btn_take_photo"),
                                            shape = DiagnosisPillShape
                                        ) {
                                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.add_plant_camera))
                                        }

                                        OutlinedButton(
                                            onClick = { galleryLauncher.launch("image/*") },
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("btn_pick_gallery"),
                                            shape = DiagnosisPillShape
                                        ) {
                                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.add_plant_gallery))
                                        }
                                    }
                                }
                            }
                        }

                        is PhotoDiagnosisStep.ProcessingPhoto -> {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = DiagnosisCardShape
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    CircularProgressIndicator()
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(stringResource(R.string.add_plant_processing_title), style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }

                        is PhotoDiagnosisStep.PreviewAndConfirm -> {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = DiagnosisCardShape
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = stringResource(R.string.diagnosis_preview_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    AsyncImage(
                                        model = step.photoFile,
                                        contentDescription = stringResource(R.string.diagnosis_preview_cd),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(240.dp)
                                            .clip(RoundedCornerShape(14.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = stringResource(R.string.diagnosis_preview_desc),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))

                                    Button(
                                        onClick = { viewModel.onConfirmAnalysis() },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("btn_confirm_analysis"),
                                        shape = DiagnosisPillShape
                                    ) {
                                        Text(stringResource(R.string.diagnosis_analyze_ai_cta))
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { viewModel.cancelActivePhotoOperation() },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("btn_cancel_photo"),
                                        shape = DiagnosisPillShape
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.diagnosis_choose_other_photo))
                                    }
                                }
                            }
                        }

                        is PhotoDiagnosisStep.AnalyzingWithAi -> {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = DiagnosisCardShape
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    CircularProgressIndicator()
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = stringResource(R.string.diagnosis_analyzing_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(R.string.diagnosis_analyzing_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    OutlinedButton(
                                        onClick = { viewModel.cancelActivePhotoOperation() },
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("btn_cancel_analysis"),
                                        shape = DiagnosisPillShape
                                    ) {
                                        Text(stringResource(R.string.today_water_dialog_cancel))
                                    }
                                }
                            }
                        }

                        is PhotoDiagnosisStep.Success -> {
                            PhotoDiagnosisResultView(
                                photoFile = step.photoFile,
                                diagnosis = step.diagnosis,
                                plantName = uiState.plant?.customName ?: "",
                                isSaving = uiState.isSaving,
                                saveErrorMessage = uiState.saveErrorMessage,
                                onSaveToHistory = { viewModel.savePhotoDiagnosisToHistory(onSaved = onNavigateBack) },
                                onTryAnotherPhoto = { viewModel.cancelActivePhotoOperation() }
                            )
                        }

                        is PhotoDiagnosisStep.Error -> {
                            val localizedErrorMsg = com.flowers.app.data.remote.AiErrorMapper.localize(
                                androidx.compose.ui.platform.LocalContext.current,
                                step.message
                            )
                            if (step.isOffline) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    AiUnavailableBanner(
                                        reasonText = localizedErrorMsg,
                                        onContinueWithoutAi = { viewModel.selectMode(DiagnosisMode.MANUAL_SYMPTOMS) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedButton(
                                        onClick = { viewModel.cancelActivePhotoOperation() },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("btn_retry_error"),
                                        shape = DiagnosisPillShape
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.add_plant_try_other_photo))
                                    }
                                }
                            } else {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = DiagnosisCardShape,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f))
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.diagnosis_error_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = localizedErrorMsg,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))

                                        Button(
                                            onClick = { viewModel.cancelActivePhotoOperation() },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("btn_retry_error"),
                                            shape = DiagnosisPillShape
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.add_plant_try_other_photo))
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedButton(
                                            onClick = { viewModel.selectMode(DiagnosisMode.MANUAL_SYMPTOMS) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 48.dp),
                                            shape = DiagnosisPillShape
                                        ) {
                                            Text(stringResource(R.string.diagnosis_switch_to_manual))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ----------------------------------------------------
                // Режим 3: Ручний аналіз симптомів (Дерево рішень)
                // ----------------------------------------------------
                if (uiState.mode == DiagnosisMode.MANUAL_SYMPTOMS) {
                    if (uiState.selectedCategory == null) {
                        Text(
                            text = stringResource(R.string.diagnosis_step1_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )

                        uiState.categories.forEach { category ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.onCategorySelected(category) },
                                shape = DiagnosisCardShape,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Spa, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = category.name_uk,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    } else if (uiState.selectedSymptom == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.diagnosis_step2_title, uiState.selectedCategory!!.name_uk),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            OutlinedButton(
                                onClick = { viewModel.resetSelection() },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                shape = DiagnosisPillShape
                            ) {
                                Text(stringResource(R.string.diagnosis_change_zone))
                            }
                        }

                        uiState.selectedCategory!!.symptoms.forEach { symptom ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.onSymptomSelected(symptom) },
                                shape = DiagnosisCardShape,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = symptom.name_uk,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    } else {
                        val result = uiState.result!!

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = DiagnosisCardShape,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(R.string.diagnosis_probable_cause),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = result.probableCause,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (result.contextNote != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = result.contextNote,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = result.explanation,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = DiagnosisCardShape,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(R.string.diagnosis_action_plan),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                result.actionPlan.forEachIndexed { index, step ->
                                    Row(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = step,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                viewModel.saveDiagnosisToJournal(onSaved = onNavigateBack)
                            },
                            enabled = !uiState.isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                            shape = DiagnosisPillShape
                        ) {
                            if (uiState.isSaving) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Default.BookmarkBorder, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.diagnosis_save_to_journal))
                            }
                        }

                        OutlinedButton(
                            onClick = { viewModel.resetSelection() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                            shape = DiagnosisPillShape
                        ) {
                            Text(stringResource(R.string.diagnosis_start_new))
                        }
                    }
                }

                // Загальний дисклеймер (завжди видимий унизу)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = DiagnosisCardShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.diagnosis_disclaimer_fallback),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

/**
 * Окремий composable для відображення картки результатів фото-діагностики ШІ.
 */
@Composable
fun PhotoDiagnosisResultView(
    photoFile: File,
    diagnosis: PlantHealthDiagnosisResponse,
    plantName: String = "",
    isSaving: Boolean,
    saveErrorMessage: String? = null,
    onSaveToHistory: () -> Unit,
    onTryAnotherPhoto: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Фотографія ураження
        AsyncImage(
            model = photoFile,
            contentDescription = stringResource(R.string.plant_detail_event_photo_cd),
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(DiagnosisCardShape),
            contentScale = ContentScale.Crop
        )

        // 1. Картка ймовірної причини з індикатором впевненості
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = DiagnosisCardShape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.diagnosis_probable_cause),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )

                    // Індикатор впевненості
                    val (badgeText, badgeColor) = when (diagnosis.confidence.uppercase()) {
                        "HIGH" -> stringResource(R.string.diagnosis_confidence_high) to MaterialTheme.colorScheme.primary
                        "LOW" -> stringResource(R.string.diagnosis_confidence_low) to MaterialTheme.colorScheme.error
                        else -> stringResource(R.string.diagnosis_confidence_medium) to MaterialTheme.colorScheme.tertiary
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("photo_diagnosis_confidence")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = diagnosis.probableCause,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("photo_diagnosis_probable_cause")
                )

                if (diagnosis.confidence.equals("HIGH", ignoreCase = true)) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.diagnosis_confidence_footnote),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. Видимі симптоми
        if (diagnosis.visibleSymptoms.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = DiagnosisCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.diagnosis_observed_symptoms),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    diagnosis.visibleSymptoms.forEach { symptom ->
                        Row(
                            modifier = Modifier.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("• ", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(text = symptom, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // 3. Альтернативні пояснення (особливо для MEDIUM і LOW)
        if (diagnosis.alternativeCauses.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = DiagnosisCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.diagnosis_alt_causes_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    diagnosis.alternativeCauses.forEach { alt ->
                        Row(
                            modifier = Modifier.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text("• ", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                            Text(text = alt, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        } else if (!diagnosis.confidence.equals("HIGH", ignoreCase = true)) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = DiagnosisCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.diagnosis_alt_explanations_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.diagnosis_alt_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Захисний шар безпеки (якщо виявлено потенційно небезпечні рекомендації від моделі)
        if (diagnosis.isSafetySanitized) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = DiagnosisCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.diagnosis_guardrail_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        // 4. Безпечний план дій
        if (diagnosis.firstAidSteps.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = DiagnosisCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.diagnosis_safe_first_aid),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    diagnosis.firstAidSteps.forEachIndexed { index, step ->
                        Row(
                            modifier = Modifier.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = step, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // 5. Повторний огляд
        if (diagnosis.followUpAdvice.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = DiagnosisCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.diagnosis_recheck_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = diagnosis.followUpAdvice, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // 6. Попередження + скарга на відповідь ШІ (P0-3)
        Text(
            text = diagnosis.preliminaryNotice,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        com.flowers.app.ui.components.AiReportButton(
            feature = com.flowers.app.data.report.AiReport.FEATURE_PHOTO_DIAGNOSIS,
            plantQuery = plantName,
            responseText = buildString {
                append(diagnosis.probableCause)
                if (diagnosis.firstAidSteps.isNotEmpty()) {
                    append("\n").append(diagnosis.firstAidSteps.joinToString("\n"))
                }
            },
            modifier = Modifier.testTag("btn_report_diagnosis")
        )

        // 7. Кнопки збереження та повтору
        Button(
            onClick = onSaveToHistory,
            enabled = !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("btn_save_diagnosis"),
            shape = DiagnosisPillShape
        ) {
            if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Icon(Icons.Default.BookmarkBorder, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.diagnosis_save_to_history))
            }
        }

        if (saveErrorMessage != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = DiagnosisCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = saveErrorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onTryAnotherPhoto,
            enabled = !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("btn_retry_photo"),
            shape = DiagnosisPillShape
        ) {
            Text(stringResource(R.string.add_plant_try_other_photo))
        }
    }
}
