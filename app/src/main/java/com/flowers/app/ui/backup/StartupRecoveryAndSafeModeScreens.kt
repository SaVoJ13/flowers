package com.flowers.app.ui.backup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.theme.AccentAmber
import kotlinx.coroutines.flow.Flow

@Composable
fun StartupRecoveryScreen() {
    BackHandler(enabled = true) {
        // Забороняємо вихід або обхід під час перевірки журналу відновлення
    }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_startup_recovery"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Завершуємо відновлення даних...",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Попередня операція відновлення була перервана. Застосунок перевіряє цілісність бази даних та фотографій. Будь ласка, не закривайте застосунок.",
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
                                text = "Безпечний режим відновлення",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Зміни колекції тимчасово заблоковані",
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
                shape = RoundedCornerShape(16.dp),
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
                                    "Недостатньо вільної пам'яті для завершення відновлення фотографій."
                                is SafeModeReason.RecoverableFailure ->
                                    "Відновлення не вдалося завершити."
                                is SafeModeReason.CriticalJournalOrDbFailure ->
                                    "Потрібна перевірка цілісності журналу відновлення."
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = reason.message,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("txt_safe_mode_reason")
                        )
                        Text(
                            text = "Ваші резервні файли збережені та не видалялися.",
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
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Як виправити:",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "1. Звільніть щонайменше $neededMb МБ на пристрої (фото, відео або кеш інших програм).\n2. Поверніться у Flowers і натисніть «Спробувати завершити відновлення».",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Button(
                onClick = onRetryRecovery,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("btn_safe_mode_retry")
            ) {
                Text("Спробувати завершити відновлення")
            }

            if (reason.isDbReadable) {
                OutlinedButton(
                    onClick = onOpenReadOnlyPlants,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_safe_mode_read_only")
                ) {
                    Text("Переглянути рослини (лише читання)")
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
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Мої рослини (лише читання)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Режим перегляду без змін", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("btn_read_only_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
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
                    text = "Список рослин порожній",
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
                        shape = RoundedCornerShape(14.dp),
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
                                        text = "Фото буде доступне після завершення відновлення",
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
