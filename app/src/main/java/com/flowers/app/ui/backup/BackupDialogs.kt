package com.flowers.app.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.flowers.app.data.backup.BackupPreviewInfo
import com.flowers.app.ui.theme.AccentAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupExportDialog(
    onDismiss: () -> Unit,
    onConfirmAndPickLocation: (password: CharArray?) -> Unit
) {
    var usePassword by remember { mutableStateOf(false) }
    var passwordText by remember { mutableStateOf("") }
    var confirmText by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Створити резервну копію", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = usePassword,
                        onCheckedChange = {
                            usePassword = it
                            validationError = null
                        },
                        modifier = Modifier.testTag("chk_backup_password")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Захистити копію паролем (AES-256)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                if (usePassword) {
                    OutlinedTextField(
                        value = passwordText,
                        onValueChange = {
                            passwordText = it
                            validationError = null
                        },
                        label = { Text("Пароль (мін. 4 символи)") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Показати пароль"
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
                        label = { Text("Підтвердження пароля") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_export_password_confirm")
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AccentAmber.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = AccentAmber
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Забутий пароль неможливо відновити. Без нього копію не вдасться відкрити.",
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
                        if (passwordText.length < 4) {
                            validationError = "Пароль має містити щонайменше 4 символи"
                            return@Button
                        }
                        if (passwordText != confirmText) {
                            validationError = "Паролі не збігаються"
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
                modifier = Modifier.testTag("btn_export_pick_location")
            ) {
                Text("Обрати місце")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Скасувати")
            }
        }
    )
}

@Composable
fun BackupPasswordPromptDialog(
    fileName: String,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmitPassword: (CharArray) -> Unit
) {
    var passwordText by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Введіть пароль копії", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Файл: $fileName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = passwordText,
                    onValueChange = { passwordText = it },
                    label = { Text("Пароль") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Показати пароль"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_restore_password")
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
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
                modifier = Modifier.testTag("btn_submit_restore_password")
            ) {
                Text("Відкрити")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Скасувати")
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
        modifier = Modifier.testTag("dialog_backup_preview"),
        title = { Text("Підтвердження відновлення", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Файл: $fileName", style = MaterialTheme.typography.bodySmall)
                Text("Створено: $dateFormatted", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = if (previewInfo.wasEncrypted) "Захист: Зашифровано паролем" else "Захист: Без пароля",
                    style = MaterialTheme.typography.bodySmall
                )

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Вміст резервної копії:",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text("• Рослин у колекції: ${counts.plants}", style = MaterialTheme.typography.bodySmall)
                Text("• Подій догляду: ${counts.careEvents}", style = MaterialTheme.typography.bodySmall)
                Text("• Повідомлень AI-чату: ${counts.chatMessages}", style = MaterialTheme.typography.bodySmall)
                Text("• Фотографій: ${previewInfo.manifest.counts.photoFiles}", style = MaterialTheme.typography.bodySmall)

                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "УВАГА: Поточна колекція рослин, історія догляду, фото та чати на цьому пристрої будуть ПОВНІСТЮ ЗАМІНЕНІ даними з цієї копії.",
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
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.testTag("btn_confirm_replace_restore")
            ) {
                Text("Замінити та відновити")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.testTag("btn_cancel_restore_preview")
            ) {
                Text("Скасувати")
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
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (indeterminate || total <= 0) {
                    CircularProgressIndicator(modifier = Modifier.padding(vertical = 8.dp))
                } else {
                    LinearProgressIndicator(
                        progress = { (processed.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)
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
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("btn_backup_result_ok")
            ) {
                Text("Гаразд")
            }
        }
    )
}
