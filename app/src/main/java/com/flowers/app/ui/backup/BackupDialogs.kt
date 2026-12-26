package com.flowers.app.ui.backup

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.flowers.app.R
import com.flowers.app.data.backup.BackupPreviewInfo
import com.flowers.app.data.backup.RestoreStage
import com.flowers.app.ui.theme.AccentAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun restoreStageLabel(stage: RestoreStage): String {
    return when (stage) {
        RestoreStage.CHECKING_ARCHIVE -> stringResource(R.string.backup_stage_checking_archive)
        RestoreStage.CHECKING_DATABASE -> stringResource(R.string.backup_stage_checking_database)
        RestoreStage.PREPARING_RESTORE -> stringResource(R.string.backup_stage_preparing_restore)
        RestoreStage.RESTORING_COLLECTION -> stringResource(R.string.backup_stage_restoring_collection)
        RestoreStage.COPYING_PHOTOS -> stringResource(R.string.backup_stage_copying_photos)
        RestoreStage.FINALIZING -> stringResource(R.string.backup_stage_finalizing)
    }
}

/** Applies to new backups only; archives made with a shorter password still open. */
private const val MIN_BACKUP_PASSWORD_LENGTH = 8

@Composable
fun BackupExportDialog(
    onDismiss: () -> Unit,
    onConfirmAndPickLocation: (password: CharArray?) -> Unit
) {
    var usePassword by remember { mutableStateOf(true) }
    var passwordText by remember { mutableStateOf("") }
    var confirmText by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val errShort = stringResource(R.string.backup_export_err_short)
    val errMismatch = stringResource(R.string.backup_export_err_mismatch)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.backup_export_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            usePassword = !usePassword
                            validationError = null
                        }
                        .padding(vertical = 4.dp)
                ) {
                    Checkbox(
                        checked = usePassword,
                        onCheckedChange = {
                            usePassword = it
                            validationError = null
                        },
                        modifier = Modifier.testTag("chk_backup_password")
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.backup_export_protect_password),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!usePassword) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.backup_export_unencrypted_info),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("txt_unencrypted_backup_info")
                            )
                        }
                    }
                }

                if (usePassword) {
                    OutlinedTextField(
                        value = passwordText,
                        onValueChange = {
                            passwordText = it
                            validationError = null
                        },
                        label = { Text(stringResource(R.string.backup_export_password_label)) },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = stringResource(R.string.backup_export_show_password)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_export_password")
                    )

                    OutlinedTextField(
                        value = confirmText,
                        onValueChange = {
                            confirmText = it
                            validationError = null
                        },
                        label = { Text(stringResource(R.string.backup_export_password_confirm_label)) },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_export_password_confirm")
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AccentAmber.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = AccentAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.backup_export_forgot_password_warning),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (usePassword) {
                        if (passwordText.length < MIN_BACKUP_PASSWORD_LENGTH) {
                            validationError = errShort
                            return@Button
                        }
                        if (passwordText != confirmText) {
                            validationError = errMismatch
                            return@Button
                        }
                        val chars = passwordText.toCharArray()
                        passwordText = ""
                        confirmText = ""
                        onConfirmAndPickLocation(chars)
                    } else {
                        onConfirmAndPickLocation(null)
                    }
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_export_pick_location")
            ) {
                Text(stringResource(R.string.backup_export_btn_pick_location))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.backup_cancel))
            }
        }
    )
}

@Composable
fun BackupPasswordPromptDialog(
    fileName: String,
    errorMessage: String?,
    isAuthError: Boolean = false,
    onDismiss: () -> Unit,
    onSubmitPassword: (CharArray) -> Unit
) {
    var passwordText by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val resolvedError = when {
        !errorMessage.isNullOrBlank() -> errorMessage
        isAuthError -> stringResource(R.string.backup_pw_prompt_wrong)
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.backup_pw_prompt_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.backup_pw_prompt_file, fileName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = passwordText,
                    onValueChange = { passwordText = it },
                    label = { Text(stringResource(R.string.backup_pw_prompt_label)) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(R.string.backup_export_show_password)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_restore_password")
                )
                if (!resolvedError.isNullOrBlank()) {
                    Text(
                        text = resolvedError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chars = passwordText.toCharArray()
                    passwordText = ""
                    onSubmitPassword(chars)
                },
                enabled = passwordText.isNotEmpty(),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_submit_restore_password")
            ) {
                Text(stringResource(R.string.backup_pw_prompt_open))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.backup_cancel))
            }
        }
    )
}

@Composable
fun BackupPreviewDialog(
    fileName: String,
    previewInfo: BackupPreviewInfo,
    onCancel: () -> Unit,
    onConfirmReplaceAndRestore: () -> Unit
) {
    val dateFormatted = remember(previewInfo.manifest.createdAtEpochMs) {
        SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.getDefault())
            .format(Date(previewInfo.manifest.createdAtEpochMs))
    }
    val counts = previewInfo.snapshotInfo.counts

    AlertDialog(
        onDismissRequest = onCancel,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.testTag("dialog_backup_preview"),
        title = {
            Text(
                text = stringResource(R.string.backup_preview_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.backup_pw_prompt_file, fileName),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(R.string.backup_preview_created, dateFormatted),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = if (previewInfo.wasEncrypted) {
                        stringResource(R.string.backup_preview_encrypted)
                    } else {
                        stringResource(R.string.backup_preview_unencrypted)
                    },
                    style = MaterialTheme.typography.bodySmall
                )

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.backup_preview_contents_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.backup_preview_plants, counts.plants),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(R.string.backup_preview_care, counts.careEvents),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(R.string.backup_preview_chat, counts.chatMessages),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(R.string.backup_preview_photos, previewInfo.manifest.counts.photoFiles),
                    style = MaterialTheme.typography.bodySmall
                )

                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.backup_preview_replace_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.testTag("txt_restore_replace_warning")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmReplaceAndRestore,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_confirm_replace_restore")
            ) {
                Text(stringResource(R.string.backup_preview_btn_replace))
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_cancel_restore_preview")
            ) {
                Text(stringResource(R.string.backup_cancel))
            }
        }
    )
}

@Composable
fun BackupProgressDialog(
    title: String,
    subtitle: String,
    processed: Int = 0,
    total: Int = 0,
    indeterminate: Boolean = true
) {
    val progressA11y = stringResource(R.string.backup_progress_a11y)
    AlertDialog(
        onDismissRequest = {},
        shape = RoundedCornerShape(24.dp),
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                if (indeterminate || total <= 0) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                        strokeWidth = 4.dp,
                        modifier = Modifier
                            .size(44.dp)
                            .semantics { contentDescription = progressA11y }
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { (processed.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = progressA11y }
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {}
    )
}

@Composable
fun BackupResultDialog(
    title: String,
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    isWarning: Boolean = false
) {
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val warningTint = if (isDarkTheme) AccentAmber else Color(0xFF9E5200)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = when {
                    isError -> Icons.Default.ErrorOutline
                    isWarning -> Icons.Default.Warning
                    else -> Icons.Default.CheckCircle
                },
                contentDescription = null,
                tint = when {
                    isError -> MaterialTheme.colorScheme.error
                    isWarning -> warningTint
                    else -> MaterialTheme.colorScheme.primary
                }
            )
        },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.backup_result_ok))
            }
        }
    )
}
