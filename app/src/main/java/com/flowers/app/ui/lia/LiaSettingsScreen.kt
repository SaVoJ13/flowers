package com.flowers.app.ui.lia

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.flowers.app.R
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.data.worker.NotificationHelper

/** Усе, що налаштовується саме для Лії: стиль відповідей і її сповіщення. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiaSettingsScreen(
    userPreferences: UserPreferences,
    onResetReminders: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onNavigateBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    fun notificationsOn() =
        userPreferences.notificationsEnabled && NotificationHelper.hasNotificationPermission(context)
    var notifications by remember { mutableStateOf(notificationsOn()) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) notifications = notificationsOn()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var shortOn by remember { mutableStateOf(userPreferences.liaShortAnswers) }
    var noJokesOn by remember { mutableStateOf(userPreferences.liaNoJokes) }
    var remindersReset by remember { mutableStateOf(false) }
    var recoveryOn by remember { mutableStateOf(userPreferences.notifRecoveryStepEnabled) }
    var photoOn by remember { mutableStateOf(userPreferences.notifControlPhotoEnabled) }
    var growthOn by remember { mutableStateOf(userPreferences.notifNewGrowthEnabled) }
    var postActionOn by remember { mutableStateOf(userPreferences.notifPostActionEnabled) }
    var quietOn by remember { mutableStateOf(userPreferences.quietHoursEnabled) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lia_settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.chat_navigate_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("lia_settings")
        ) {
            SectionTitle(stringResource(R.string.settings_lia_style_title))
            Text(
                stringResource(R.string.settings_lia_style_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ToggleRow(stringResource(R.string.settings_lia_style_short), shortOn) {
                shortOn = it; userPreferences.liaShortAnswers = it
            }
            ToggleRow(stringResource(R.string.settings_lia_style_no_jokes), noJokesOn) {
                noJokesOn = it; userPreferences.liaNoJokes = it
            }
            TextButton(
                onClick = { onResetReminders(); remindersReset = true },
                enabled = !remindersReset,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(if (remindersReset) R.string.settings_lia_style_reminders_done else R.string.settings_lia_style_reminders))
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))
            SectionTitle(stringResource(R.string.settings_lia_notif_categories))
            if (notifications) {
                ToggleRow(stringResource(R.string.settings_lia_notif_recovery), recoveryOn) {
                    recoveryOn = it; userPreferences.notifRecoveryStepEnabled = it
                }
                ToggleRow(stringResource(R.string.settings_lia_notif_photo), photoOn) {
                    photoOn = it; userPreferences.notifControlPhotoEnabled = it
                }
                ToggleRow(stringResource(R.string.settings_lia_notif_growth), growthOn) {
                    growthOn = it; userPreferences.notifNewGrowthEnabled = it
                }
                ToggleRow(stringResource(R.string.settings_lia_notif_post_action), postActionOn) {
                    postActionOn = it; userPreferences.notifPostActionEnabled = it
                }
                ToggleRow(stringResource(R.string.settings_lia_notif_quiet_hours), quietOn) {
                    quietOn = it; userPreferences.quietHoursEnabled = it
                }
            } else {
                Text(
                    stringResource(R.string.lia_settings_notif_off),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onOpenAppSettings,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("lia_settings_open_app")
                ) {
                    Text(stringResource(R.string.lia_settings_open_app))
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

/** Увесь рядок є перемикачем, щоб екранний диктор читав назву разом зі станом. */
@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}
