package com.flowers.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity

@Composable
private fun SimplePage(title: String, tag: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).testTag(tag),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.chat_navigate_back))
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }
        content()
        Spacer(Modifier.heightIn(min = 16.dp))
    }
}

@Composable
private fun MenuRow(icon: ImageVector, text: String, tag: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        }
    }
}

/** CR-006: everything that is not daily care. No account or coins until they are switched on. */
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onChats: () -> Unit,
    onSettings: () -> Unit,
    onLiaSettings: () -> Unit,
    onPoison: () -> Unit,
    onHowItWorks: () -> Unit
) = SimplePage(stringResource(R.string.garden_profile), "profile_screen", onBack) {
    MenuRow(Icons.AutoMirrored.Filled.Chat, stringResource(R.string.garden_load_more), "profile_chats", onChats)
    MenuRow(Icons.Default.Settings, stringResource(R.string.profile_settings), "profile_settings", onSettings)
    MenuRow(Icons.Default.Eco, stringResource(R.string.profile_lia), "profile_lia", onLiaSettings)
    MenuRow(Icons.Default.Info, stringResource(R.string.profile_how), "profile_how", onHowItWorks)
    PoisonEntry(stringResource(R.string.poison_menu), onPoison)
}

/** The four instructions shown on the poisoning screen and pinned above the poisoning chat (N10). */
@Composable
internal fun PoisonInstructions() {
    listOf(R.string.poison_call, R.string.poison_emergency, R.string.poison_keep, R.string.poison_no_vomit)
        .forEachIndexed { index, text ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (index == 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
                contentColor = if (index == 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(text),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
}

/**
 * Works offline and without any wait: the instructions are in the app. Plant safety is never
 * guessed here; without a checked source every plant is treated as dangerous.
 */
@Composable
fun PoisonScreen(plants: List<PlantEntity>, onBack: () -> Unit, onTellLia: () -> Unit) =
    SimplePage(stringResource(R.string.poison_title), "poison_screen", onBack) {
        Text(stringResource(R.string.poison_button), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        PoisonInstructions()
        if (plants.isNotEmpty()) {
            Text(stringResource(R.string.poison_which), style = MaterialTheme.typography.titleMedium)
            plants.forEach { plant ->
                Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(listOfNotNull(plant.customName, plant.speciesName?.takeIf { it.isNotBlank() }).joinToString(" · "), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.poison_unknown), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Button(onClick = onTellLia, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("poison_tell_lia")) {
            Text(stringResource(R.string.poison_ask_lia))
        }
    }
