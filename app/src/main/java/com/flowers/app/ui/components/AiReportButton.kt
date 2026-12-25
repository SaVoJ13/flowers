package com.flowers.app.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.flowers.app.FlowersApplication
import com.flowers.app.R
import com.flowers.app.data.local.entity.CatalogPlantEntity
import com.flowers.app.data.report.AiReport
import com.flowers.app.data.report.AiReportRepository
import com.flowers.app.data.report.ReportReason
import com.flowers.app.data.report.ReportResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object ReportTexts {
    const val BUTTON = "Поскаржитися на відповідь ШІ"
    const val TITLE = "Поскаржитися на відповідь ШІ"
    const val REASON_HINT = "Що не так?"
    const val COMMENT_LABEL = "Коментар (необов'язково)"
    const val PRIVACY =
        "Не вказуйте особисті дані. Буде надіслано текст картки, обрану причину й версію застосунку. " +
            "Скарги зберігаються 12 місяців."
    const val SEND = "Надіслати"
    const val CANCEL = "Скасувати"
    const val CLOSE = "Закрити"
}

/** Кнопка «Поскаржитися на відповідь ШІ» біля ШІ-картки (TASK-027). Не виводить із застосунку. */
@Composable
fun AiReportButton(plant: CatalogPlantEntity, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as FlowersApplication
    AiReportButtonInternal(
        modifier = modifier,
        buildReport = { reason, comment, appVersion ->
            val pods = runCatching { app.repository.getPodsForSpecies(plant.id).first() }
                .getOrDefault(emptyList())
            AiReport.forPlantCard(plant, pods, reason, comment, appVersion)
        }
    )
}

/** Кнопка «Поскаржитися на відповідь ШІ» для ШІ-чату та фото-діагностики (P0-3). */
@Composable
fun AiReportButton(
    feature: String,
    plantQuery: String,
    responseText: String,
    modifier: Modifier = Modifier
) {
    AiReportButtonInternal(
        modifier = modifier,
        buildReport = { reason, comment, appVersion ->
            when (feature) {
                AiReport.FEATURE_PLANT_CHAT -> AiReport.forChatMessage(
                    plantName = plantQuery,
                    responseText = responseText,
                    reason = reason,
                    comment = comment,
                    appVersion = appVersion
                )
                AiReport.FEATURE_PHOTO_DIAGNOSIS -> AiReport.forDiagnosis(
                    plantName = plantQuery,
                    diagnosisSummary = responseText,
                    reason = reason,
                    comment = comment,
                    appVersion = appVersion
                )
                else -> AiReport(
                    plantQuery = plantQuery.trim().take(AiReport.MAX_PLANT_QUERY).ifEmpty { "?" },
                    responseText = responseText.trim().take(AiReport.MAX_RESPONSE).ifEmpty { "?" },
                    reason = reason,
                    comment = comment.trim().take(AiReport.MAX_COMMENT),
                    appVersion = appVersion.take(AiReport.MAX_APP_VERSION).ifEmpty { "?" },
                    feature = feature
                )
            }
        }
    )
}

@Composable
private fun AiReportButtonInternal(
    buildReport: suspend (reason: ReportReason, comment: String, appVersion: String) -> AiReport,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    TextButton(
        onClick = { open = true },
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Text(stringResource(R.string.report_button), style = MaterialTheme.typography.labelSmall)
    }
    if (open) AiReportDialog(buildReport = buildReport, onDismiss = { open = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiReportDialog(
    buildReport: suspend (reason: ReportReason, comment: String, appVersion: String) -> AiReport,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as FlowersApplication
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf(ReportReason.WRONG) }
    var comment by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }
    var queued by remember { mutableStateOf(false) }
    // Один ID документа на діалог: повторне надсилання не створює дубль (TASK-048).
    val docId = remember { app.aiReportRepository.newReportId() }

    // Панель знизу стискається над клавіатурою: вміст прокручується, кнопки лишаються видимими.
    ModalBottomSheet(
        onDismissRequest = { if (!sending) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
                Column(Modifier.imePadding().padding(horizontal = 24.dp).padding(bottom = 16.dp)) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        Text(
                            stringResource(R.string.report_title),
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                        if (sent) {
                            Text(
                                stringResource(
                                    if (queued) R.string.report_msg_queued else R.string.report_msg_thanks
                                )
                            )
                        } else {
                            Text(stringResource(R.string.report_reason_hint), style = MaterialTheme.typography.labelLarge)
                            Column(Modifier.selectableGroup()) {
                                ReportReason.entries.forEach { r ->
                                    val reasonLabel = when (r) {
                                        ReportReason.WRONG -> stringResource(R.string.report_reason_wrong)
                                        ReportReason.DANGEROUS -> stringResource(R.string.report_reason_dangerous)
                                        ReportReason.OFFENSIVE -> stringResource(R.string.report_reason_offensive)
                                        ReportReason.OTHER -> stringResource(R.string.report_reason_other)
                                    }
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .selectable(
                                                selected = reason == r,
                                                enabled = !sending,
                                                onClick = { reason = r },
                                                role = Role.RadioButton
                                            ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = reason == r, onClick = null, enabled = !sending)
                                        Text(reasonLabel, modifier = Modifier.padding(start = 8.dp))
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = comment,
                                onValueChange = { if (it.length <= AiReport.MAX_COMMENT) comment = it },
                                label = { Text(stringResource(R.string.report_comment_label)) },
                                enabled = !sending,
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                            Text(
                                stringResource(R.string.report_privacy),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                            message?.let {
                                Text(
                                    it,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) {
                        if (!sent) {
                            TextButton(enabled = !sending, onClick = onDismiss) {
                                Text(stringResource(R.string.today_water_dialog_cancel))
                            }
                        }
                        if (sent) {
                            TextButton(onClick = onDismiss) { Text(stringResource(R.string.report_close)) }
                        } else {
                            TextButton(
                                enabled = !sending,
                                onClick = {
                                    if (sending) return@TextButton
                                    sending = true
                                    message = null
                                    scope.launch {
                                        val report = buildReport(reason, comment, appVersion(context))
                                        when (val r = app.aiReportRepository.submit(docId, report)) {
                                            ReportResult.Sent -> sent = true
                                            ReportResult.Queued -> { queued = true; sent = true }
                                            is ReportResult.Failed -> message = context.getString(R.string.report_msg_failed)
                                        }
                                        sending = false
                                    }
                                }
                            ) { Text(if (sending) "…" else stringResource(R.string.report_send)) }
                        }
                    }
                }
    }
}

private fun appVersion(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
} catch (e: Exception) {
    "?"
}
