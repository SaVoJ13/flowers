package com.flowers.app.ui.backup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Security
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.theme.AccentAmber
import kotlinx.coroutines.flow.Flow

@Composable
fun StartupRecoveryScreen() {
    BackHandler(enabled = true) {
        // Забороняємо вихід або обхід під час перевірки журналу відновлення
    }
    val recoveryA11y = stringResource(R.string.startup_recovery_a11y)

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_startup_recovery"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                strokeWidth = 4.dp,
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = recoveryA11y }
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.startup_recovery_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.startup_recovery_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafeModeScreen(
    reason: SafeModeReason,
    onRetryRecovery: () -> Unit,
    onOpenReadOnlyPlants: () -> Unit
) {
    BackHandler(enabled = true) {
        // Неможливо обійти безпечний режим через системну кнопку Назад
    }

    Scaffold(
        modifier = Modifier.testTag("screen_safe_mode"),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.safe_mode_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.safe_mode_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                colors = CardDefaults.cardColors(
                    containerColor = if (reason is SafeModeReason.CriticalJournalOrDbFailure) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        AccentAmber.copy(alpha = 0.14f)
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (reason is SafeModeReason.CriticalJournalOrDbFailure) {
                            MaterialTheme.colorScheme.error
                        } else {
                            AccentAmber
                        }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = when (reason) {
                                is SafeModeReason.InsufficientSpace ->
                                    stringResource(R.string.safe_mode_reason_insufficient_space)
                                is SafeModeReason.RecoverableFailure ->
                                    stringResource(R.string.safe_mode_reason_recoverable)
                                is SafeModeReason.CriticalJournalOrDbFailure ->
                                    stringResource(R.string.safe_mode_reason_critical)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (reason is SafeModeReason.InsufficientSpace) {
                            if (reason.requiredBytes > 0L && reason.availableBytes >= 0L) {
                                val neededMb = ((reason.requiredBytes + (1024L * 1024L - 1L)) / (1024L * 1024L)).coerceAtLeast(1L)
                                val availableMb = (reason.availableBytes / (1024L * 1024L)).coerceAtLeast(0L)
                                Text(
                                    text = stringResource(R.string.safe_mode_space_details, neededMb, availableMb),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.testTag("txt_safe_mode_reason")
                                )
                            }
                        } else if (reason.message.isNotBlank()) {
                            Text(
                                text = com.flowers.app.data.remote.AiErrorMapper.localize(androidx.compose.ui.platform.LocalContext.current, reason.message),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.testTag("txt_safe_mode_reason")
                            )
                        }
                        Text(
                            text = stringResource(R.string.safe_mode_files_preserved),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (reason is SafeModeReason.InsufficientSpace) {
                val neededMb = ((reason.requiredBytes + (1024L * 1024L - 1L)) / (1024L * 1024L)).coerceAtLeast(1L)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                    elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) 0.dp else 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.safe_mode_how_to_fix_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.safe_mode_how_to_fix_body, neededMb),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Button(
                onClick = onRetryRecovery,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_safe_mode_retry")
            ) {
                Text(stringResource(R.string.safe_mode_btn_retry))
            }

            if (reason.isDbReadable) {
                OutlinedButton(
                    onClick = onOpenReadOnlyPlants,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_safe_mode_read_only")
                ) {
                    Text(stringResource(R.string.safe_mode_btn_read_only))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadOnlyPlantsPreview(
    plantsFlow: Flow<List<PlantEntity>>,
    onNavigateBack: () -> Unit
) {
    val plants by plantsFlow.collectAsState(initial = emptyList())

    BackHandler {
        onNavigateBack()
    }

    Scaffold(
        modifier = Modifier.testTag("screen_read_only_plants"),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.read_only_plants_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.read_only_plants_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("btn_read_only_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.chat_navigate_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (plants.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.read_only_plants_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(plants, key = { it.id }) { plant ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        border = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Eco,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = plant.customName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = plant.speciesName ?: plant.roomLocation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!plant.photoUri.isNullOrBlank()) {
                                    Text(
                                        text = stringResource(R.string.read_only_photo_placeholder),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
