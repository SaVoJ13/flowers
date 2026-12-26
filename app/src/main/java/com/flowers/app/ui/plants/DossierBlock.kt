package com.flowers.app.ui.plants

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.flowers.app.FlowersApplication
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.domain.lia.DossierEntry
import com.flowers.app.domain.lia.PlantDossier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/** Досьє Лії: що вона пам'ятає про цю рослину; кожен запис можна виправити чи видалити. */
@Composable
internal fun DossierBlock(plant: PlantEntity) {
    val store = (LocalContext.current.applicationContext as? FlowersApplication)?.dossierStore ?: return
    val entries by remember(plant.id, plant.createdAt) { store.observe(plant.id, plant.createdAt) }
        .collectAsState(initial = emptyList())
    if (entries.isEmpty()) return
    var expanded by rememberSaveable(plant.id) { mutableStateOf(false) }
    var editing by remember { mutableStateOf<DossierEntry?>(null) }
    val scope = rememberCoroutineScope()
    val date = remember { SimpleDateFormat("dd.MM.yy", Locale.getDefault()) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("plant_dossier")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.dossier_title, entries.size),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null
                )
            }
            if (expanded) entries.forEach { entry ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                        Text(entry.text, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(R.string.dossier_meta, entry.weight, date.format(Date(entry.updatedAtMillis))),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { editing = entry }) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.dossier_edit))
                    }
                    IconButton(onClick = { scope.launch { store.remove(entry.id) } }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.dossier_remove))
                    }
                }
            }
        }
    }

    editing?.let { entry ->
        var text by remember(entry.id) { mutableStateOf(entry.text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(R.string.dossier_edit)) },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it.take(PlantDossier.MAX_TEXT_CHARS) })
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { store.edit(entry.id, text) }
                    editing = null
                }) { Text(stringResource(R.string.dossier_save)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.dossier_cancel)) } }
        )
    }
}
