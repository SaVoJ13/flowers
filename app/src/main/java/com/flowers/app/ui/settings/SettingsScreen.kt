package com.flowers.app.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.work.ExistingPeriodicWorkPolicy
import com.flowers.app.BuildConfig
import com.flowers.app.R
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.data.worker.NotificationHelper
import com.flowers.app.data.worker.ReminderScheduler
import com.flowers.app.ui.backup.BackupDialogState
import com.flowers.app.ui.backup.BackupExportDialog
import com.flowers.app.ui.backup.BackupOperationState
import com.flowers.app.ui.backup.BackupPasswordPromptDialog
import com.flowers.app.ui.backup.BackupPreviewDialog
import com.flowers.app.ui.backup.BackupProgressDialog
import com.flowers.app.ui.backup.BackupResultDialog
import com.flowers.app.ui.backup.BackupViewModel
import com.flowers.app.ui.backup.restoreStageLabel
import android.widget.Toast
import androidx.compose.runtime.rememberCoroutineScope
import com.flowers.app.data.analytics.LiaCostLedger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    userPreferences: UserPreferences,
    backupViewModel: BackupViewModel? = null,
    onApplyLanguage: ((String) -> Unit)? = null,
    onNavigateBack: (() -> Unit)? = null,
    liaCostLedger: LiaCostLedger? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var notificationsEnabled by remember { mutableStateOf(userPreferences.notificationsEnabled) }
    var selectedLanguageTag by remember {
        mutableStateOf(AppLanguageManager.getCurrentLanguageTag(context, userPreferences))
    }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showModelDialog by remember { mutableStateOf(false) }
    var selectedModel by remember { mutableStateOf(com.flowers.app.data.remote.GeminiModelChoice.current) }
    var hasNotificationPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    var permissionDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotificationPermission = isGranted
        if (isGranted) {
            notificationsEnabled = true
            userPreferences.notificationsEnabled = true
            permissionDenied = false
            ReminderScheduler.scheduleDailyReminder(context, ExistingPeriodicWorkPolicy.UPDATE)
        } else {
            notificationsEnabled = false
            userPreferences.notificationsEnabled = false
            permissionDenied = true
            ReminderScheduler.cancelDailyReminder(context)
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val grantedNow = NotificationHelper.hasNotificationPermission(context)
                hasNotificationPermission = grantedNow
                if (grantedNow) {
                    permissionDenied = false
                    if (notificationsEnabled) {
                        ReminderScheduler.syncSchedule(context, userPreferences)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    if (onNavigateBack != null) {
                        androidx.compose.material3.IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("settings_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.chat_navigate_back)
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
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Language Card
            val currentLanguageOption = AppLanguageManager.options.firstOrNull { it.tag == selectedLanguageTag }
                ?: AppLanguageManager.options.first()
            val currentLanguageLabel = currentLanguageOption.nativeLabel
                ?: stringResource(R.string.settings_language_system)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { showLanguageDialog = true }
                    .testTag("settings_language_row"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) 0.dp else 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_language_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = currentLanguageLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    TextButton(
                        onClick = { showLanguageDialog = true },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(stringResource(R.string.settings_language_change))
                    }
                }
            }

            // 2. AI Generator Info Card (Firebase App Check)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) 0.dp else 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.settings_ai_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = stringResource(R.string.settings_app_check_protected),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.settings_ai_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 3. Notifications card
            Card(
                modifier = Modifier.fillMaxWidth().testTag("settings_lia_style_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    var shortOn by remember { mutableStateOf(userPreferences.liaShortAnswers) }
                    var noJokesOn by remember { mutableStateOf(userPreferences.liaNoJokes) }
                    var remindersReset by remember { mutableStateOf(false) }
                    Text(
                        stringResource(R.string.settings_lia_style_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.settings_lia_style_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LiaNotifToggleRow(
                        label = stringResource(R.string.settings_lia_style_short),
                        checked = shortOn,
                        onCheckedChange = { shortOn = it; userPreferences.liaShortAnswers = it }
                    )
                    LiaNotifToggleRow(
                        label = stringResource(R.string.settings_lia_style_no_jokes),
                        checked = noJokesOn,
                        onCheckedChange = { noJokesOn = it; userPreferences.liaNoJokes = it }
                    )
                    TextButton(
                        onClick = {
                            (context.applicationContext as com.flowers.app.FlowersApplication).liaTopicMemory.resetMutes()
                            remindersReset = true
                        },
                        enabled = !remindersReset,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(stringResource(if (remindersReset) R.string.settings_lia_style_reminders_done else R.string.settings_lia_style_reminders))
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) 0.dp else 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(stringResource(R.string.settings_notifications_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = stringResource(R.string.settings_notifications_schedule),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = notificationsEnabled && hasNotificationPermission,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !NotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        notificationsEnabled = true
                                        userPreferences.notificationsEnabled = true
                                        permissionDenied = false
                                        ReminderScheduler.scheduleDailyReminder(context, ExistingPeriodicWorkPolicy.UPDATE)
                                    }
                                } else {
                                    notificationsEnabled = false
                                    userPreferences.notificationsEnabled = false
                                    permissionDenied = false
                                    ReminderScheduler.cancelDailyReminder(context)
                                }
                            },
                            modifier = Modifier.testTag("switch_notifications_enabled")
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.settings_notifications_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (notificationsEnabled && hasNotificationPermission) {
                        var recoveryStepOn by remember { mutableStateOf(userPreferences.notifRecoveryStepEnabled) }
                        var controlPhotoOn by remember { mutableStateOf(userPreferences.notifControlPhotoEnabled) }
                        var newGrowthOn by remember { mutableStateOf(userPreferences.notifNewGrowthEnabled) }
                        var postActionOn by remember { mutableStateOf(userPreferences.notifPostActionEnabled) }
                        var quietHoursOn by remember { mutableStateOf(userPreferences.quietHoursEnabled) }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.settings_lia_notif_categories),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LiaNotifToggleRow(
                            label = stringResource(R.string.settings_lia_notif_recovery),
                            checked = recoveryStepOn,
                            onCheckedChange = {
                                recoveryStepOn = it
                                userPreferences.notifRecoveryStepEnabled = it
                            }
                        )
                        LiaNotifToggleRow(
                            label = stringResource(R.string.settings_lia_notif_photo),
                            checked = controlPhotoOn,
                            onCheckedChange = {
                                controlPhotoOn = it
                                userPreferences.notifControlPhotoEnabled = it
                            }
                        )
                        LiaNotifToggleRow(
                            label = stringResource(R.string.settings_lia_notif_growth),
                            checked = newGrowthOn,
                            onCheckedChange = {
                                newGrowthOn = it
                                userPreferences.notifNewGrowthEnabled = it
                            }
                        )
                        LiaNotifToggleRow(
                            label = stringResource(R.string.settings_lia_notif_post_action),
                            checked = postActionOn,
                            onCheckedChange = {
                                postActionOn = it
                                userPreferences.notifPostActionEnabled = it
                            }
                        )
                        LiaNotifToggleRow(
                            label = stringResource(R.string.settings_lia_notif_quiet_hours),
                            checked = quietHoursOn,
                            onCheckedChange = {
                                quietHoursOn = it
                                userPreferences.quietHoursEnabled = it
                            }
                        )
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (permissionDenied) {
                                stringResource(R.string.settings_notifications_denied)
                            } else {
                                stringResource(R.string.settings_notifications_rationale)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (permissionDenied) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = { openNotificationSettings(context) },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_open_notification_settings")
                        ) {
                            Text(stringResource(R.string.settings_notifications_open))
                        }
                    }
                }
            }

            // 4. Privacy Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) 0.dp else 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(stringResource(R.string.settings_privacy_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.settings_privacy_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (backupViewModel != null) {
                BackupSettingsSection(backupViewModel = backupViewModel)
            }

            if (liaCostLedger != null) {
                LiaCostExportButton(liaCostLedger)
            }

            // 5. App info
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(stringResource(R.string.settings_about_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall)
                    if (BuildConfig.DEBUG) {
                        TextButton(
                            onClick = { showModelDialog = true },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("settings_ai_model")
                        ) {
                            Text("Модель Лії (тест): " + selectedModel.removePrefix("gemini-"))
                        }
                    }
                    Text(stringResource(R.string.settings_about_license), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.settings_about_developer), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    if (BuildConfig.DEBUG && showModelDialog) {
        AlertDialog(
            onDismissRequest = { showModelDialog = false },
            title = { Text("Модель Лії (для тестів)") },
            text = {
                Column {
                    com.flowers.app.data.remote.GeminiModelChoice.options.forEach { option ->
                        TextButton(
                            onClick = {
                                userPreferences.aiModel = option.id
                                com.flowers.app.data.remote.GeminiModelChoice.select(option.id)
                                selectedModel = option.id
                                showModelDialog = false
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text((if (option.id == selectedModel) "● " else "○ ") + option.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showModelDialog = false }) { Text("Закрити") } }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(text = stringResource(R.string.settings_language_dialog_title))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppLanguageManager.options.forEach { option ->
                        val optionLabel = option.nativeLabel
                            ?: stringResource(R.string.settings_language_system)
                        val optionTagKey = option.tag.ifBlank { "system" }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable {
                                    selectedLanguageTag = option.tag
                                    showLanguageDialog = false
                                    if (onApplyLanguage != null) {
                                        onApplyLanguage(option.tag)
                                    } else {
                                        AppLanguageManager.setAppLanguage(
                                            context = context,
                                            userPreferences = userPreferences,
                                            tag = option.tag
                                        )
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                                .testTag("language_option_$optionTagKey"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedLanguageTag == option.tag,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = optionLabel,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showLanguageDialog = false },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.settings_language_cancel))
                }
            }
        )
    }
}

private fun openNotificationSettings(context: Context) {
    val notificationIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(notificationIntent)
    }.onFailure {
        runCatching { context.startActivity(fallbackIntent) }
    }
}

@Composable
private fun BackupSettingsSection(
    backupViewModel: BackupViewModel
) {
    val uiState by backupViewModel.uiState.collectAsState()

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        backupViewModel.onExportDestinationPicked(uri)
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        backupViewModel.onRestoreArchivePicked(uri)
    }

    val isOperationBusy = uiState.operationState is BackupOperationState.Exporting ||
        uiState.operationState is BackupOperationState.Restoring

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_backup_restore"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) 0.dp else 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.backup_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.backup_card_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.backup_card_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { backupViewModel.openExportDialog() },
                enabled = !isOperationBusy,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_create_backup")
            ) {
                Text(stringResource(R.string.backup_btn_create))
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { restoreLauncher.launch(arrayOf("*/*")) },
                enabled = !isOperationBusy,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_restore_backup")
            ) {
                Text(stringResource(R.string.backup_btn_restore))
            }
        }
    }

    when (val dialog = uiState.dialogState) {
        BackupDialogState.None -> Unit
        BackupDialogState.ExportConfig -> {
            BackupExportDialog(
                onDismiss = { backupViewModel.dismissDialog() },
                onConfirmAndPickLocation = { password ->
                    backupViewModel.prepareExportPassword(password)
                    val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    exportLauncher.launch("flowers_backup_$dateStamp.flwbak")
                }
            )
        }
        is BackupDialogState.InspectingArchive -> {
            BackupProgressDialog(
                title = stringResource(R.string.backup_inspecting_title),
                subtitle = restoreStageLabel(dialog.stage),
                indeterminate = true
            )
        }
        is BackupDialogState.PasswordPrompt -> {
            BackupPasswordPromptDialog(
                fileName = dialog.fileName,
                errorMessage = dialog.errorMessage,
                isAuthError = dialog.isAuthError,
                onDismiss = { backupViewModel.dismissDialog() },
                onSubmitPassword = { chars -> backupViewModel.submitRestorePassword(chars) }
            )
        }
        is BackupDialogState.PreviewConfirmation -> {
            BackupPreviewDialog(
                fileName = dialog.fileName,
                previewInfo = dialog.previewInfo,
                onCancel = { backupViewModel.dismissDialog() },
                onConfirmReplaceAndRestore = { backupViewModel.confirmRestoreFromPreview() }
            )
        }
        is BackupDialogState.InspectionError -> {
            BackupResultDialog(
                title = stringResource(R.string.backup_result_inspect_error_title),
                message = dialog.message,
                isError = true,
                onDismiss = { backupViewModel.dismissDialog() }
            )
        }
    }

    when (val op = uiState.operationState) {
        BackupOperationState.Idle -> Unit
        is BackupOperationState.Exporting -> {
            val subtitle = when {
                op.isEncryptingPhase -> stringResource(R.string.backup_stage_export_encrypting)
                op.totalEntries > 0 -> stringResource(
                    R.string.backup_stage_export_packing,
                    op.processedEntries,
                    op.totalEntries
                )
                else -> stringResource(R.string.backup_stage_export_preparing)
            }
            BackupProgressDialog(
                title = stringResource(R.string.backup_exporting_title),
                subtitle = subtitle,
                processed = op.processedEntries,
                total = op.totalEntries,
                indeterminate = op.isEncryptingPhase || op.totalEntries <= 0
            )
        }
        is BackupOperationState.ExportSuccess -> {
            val hasSkippedPhotos = op.missingPhotosSkipped > 0 || op.invalidPhotosSkipped > 0
            BackupResultDialog(
                title = if (hasSkippedPhotos) {
                    stringResource(R.string.backup_result_export_partial_title)
                } else {
                    stringResource(R.string.backup_result_export_success_title)
                },
                message = if (hasSkippedPhotos) {
                    stringResource(
                        R.string.backup_result_export_partial_msg,
                        op.manifest.counts.plants,
                        op.manifest.counts.careEvents,
                        op.stagedPhotosCount,
                        op.manifest.counts.chatMessages,
                        op.missingPhotosSkipped,
                        op.invalidPhotosSkipped
                    )
                } else {
                    stringResource(
                        R.string.backup_result_export_success_msg,
                        op.manifest.counts.plants,
                        op.manifest.counts.careEvents,
                        op.stagedPhotosCount,
                        op.manifest.counts.chatMessages
                    )
                },
                isError = false,
                isWarning = hasSkippedPhotos,
                onDismiss = { backupViewModel.dismissOperationResult() }
            )
        }
        is BackupOperationState.Restoring -> {
            BackupProgressDialog(
                title = stringResource(R.string.backup_restoring_title),
                subtitle = restoreStageLabel(op.stage),
                indeterminate = true
            )
        }
        is BackupOperationState.RestoreSuccess -> {
            BackupResultDialog(
                title = stringResource(R.string.backup_result_restore_success_title),
                message = stringResource(
                    R.string.backup_result_restore_success_msg,
                    op.restoredCounts.plants,
                    op.restoredCounts.careEvents,
                    op.restoredPhotosCount,
                    op.restoredCounts.chatMessages
                ),
                isError = false,
                onDismiss = { backupViewModel.dismissOperationResult() }
            )
        }
        is BackupOperationState.Error -> {
            BackupResultDialog(
                title = stringResource(R.string.backup_result_error_title),
                message = op.message,
                isError = true,
                onDismiss = { backupViewModel.dismissOperationResult() }
            )
        }
    }
}

@Composable
private fun LiaNotifToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun LiaCostExportButton(ledger: LiaCostLedger) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use(ledger::export)
                    ?: throw java.io.IOException("No export destination")
                    R.string.lia_cost_export_saved
                } catch (_: java.io.IOException) {
                    R.string.lia_cost_export_failed
                } catch (_: SecurityException) {
                    R.string.lia_cost_export_failed
                }
            }
            Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
        }
    }

    OutlinedButton(
        onClick = { launcher.launch("flowers-lia-costs.csv") },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.lia_cost_export))
    }
}
