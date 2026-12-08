package com.flowers.app.ui.lia

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowers.app.R
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.remote.AiErrorMapper
import com.flowers.app.data.report.AiReport
import com.flowers.app.ui.components.AiDisclaimerText
import com.flowers.app.ui.components.AiReportButton
import com.flowers.app.ui.components.LiaAvatar
import com.flowers.app.ui.components.LiaPresenceState
import java.text.DateFormat
import java.util.Date

@Composable
internal fun LiaSpaceScreen(
    viewModel: LiaSpaceViewModel,
    onNewChat: () -> Unit,
    onOpenChat: (LiaSpaceChat) -> Unit
) {
    val chats by viewModel.chats.collectAsState()
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().testTag("lia_space"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)
    ) {
        item {
            val colors = MaterialTheme.colorScheme
            Column(
                modifier = Modifier.fillMaxWidth().background(
                    Brush.verticalGradient(listOf(colors.secondaryContainer.copy(alpha = 0.62f), colors.background)),
                    RoundedCornerShape(28.dp)
                ).padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LiaAvatar(state = LiaPresenceState.Idle, size = 172.dp)
                Text(stringResource(R.string.lia_title), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onNewChat, modifier = Modifier.fillMaxWidth().testTag("lia_space_new_chat")) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.lia_space_new_chat))
                }
            }
        }
        item { Text(stringResource(R.string.lia_space_chats), style = MaterialTheme.typography.titleLarge) }
        if (chats.isEmpty()) {
            item { Text(stringResource(R.string.lia_space_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(chats) { chat -> LiaSpaceChatRow(chat) { onOpenChat(chat) } }
    }
}

@Composable
private fun LiaSpaceChatRow(chat: LiaSpaceChat, onClick: () -> Unit) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val date = remember(chat.timestamp, configuration) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(chat.timestamp)) }
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(chat.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(chat.excerpt, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiaGeneralChatScreen(
    conversationId: String,
    viewModel: LiaSpaceViewModel,
    onBack: () -> Unit
) {
    val chats by viewModel.chats.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val draft by viewModel.draft.collectAsState()
    val source by viewModel.source.collectAsState()
    val choosing by viewModel.chooseSource.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val error by viewModel.error.collectAsState()
    val sourceUnavailable by viewModel.sourceUnavailable.collectAsState()
    var confirmDelete by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().testTag("lia_general_chat")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.lia_space_back))
            }
            LiaAvatar(state = if (busy) LiaPresenceState.Thinking else LiaPresenceState.Idle, size = 38.dp)
            Text(stringResource(R.string.lia_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (messages.isNotEmpty()) {
                IconButton(onClick = { confirmDelete = true }, enabled = !busy) {
                    Icon(Icons.Default.DeleteOutline, stringResource(R.string.chat_clear_history))
                }
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { message ->
                val fromUser = message.role == MessageRole.USER
                Surface(
                    color = if (fromUser) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(message.content)
                        if (!fromUser) AiReportButton(
                            feature = AiReport.FEATURE_PLANT_CHAT,
                            plantQuery = stringResource(R.string.lia_title),
                            responseText = message.content
                        )
                    }
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(AiErrorMapper.localize(context, it), Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.error) }
        if (sourceUnavailable) {
            Text(stringResource(R.string.lia_space_empty_source), Modifier.padding(horizontal = 12.dp))
        }
        AiDisclaimerText(Modifier.padding(horizontal = 12.dp))
        val selectedSource = source
        if (selectedSource == null) {
            TextButton(onClick = { viewModel.chooseSource.value = true }, enabled = !busy) {
                Text(stringResource(R.string.lia_space_add_context))
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(selectedSource.title, style = MaterialTheme.typography.labelLarge)
                    Text(selectedSource.excerpt, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { viewModel.source.value = null }, enabled = !busy) {
                    Icon(Icons.Default.Close, stringResource(R.string.lia_space_remove_context))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { viewModel.draft.value = it.take(500) },
                enabled = !busy,
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.lia_input_placeholder)) },
                maxLines = 3
            )
            Button(onClick = viewModel::send, enabled = !busy && draft.isNotBlank()) {
                Text(stringResource(R.string.chat_send_button))
            }
        }
    }
    if (choosing) {
        ModalBottomSheet(onDismissRequest = { viewModel.chooseSource.value = false }) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.65f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item { Text(stringResource(R.string.lia_space_choose_context), style = MaterialTheme.typography.titleLarge) }
                val sources = chats.filter { it.conversationId != conversationId }
                if (sources.isEmpty()) item { Text(stringResource(R.string.lia_space_empty)) }
                items(sources) { chat ->
                    LiaSpaceChatRow(chat) {
                        viewModel.source.value = chat
                        viewModel.sourceUnavailable.value = false
                        viewModel.chooseSource.value = false
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.chat_clear_history)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.deleteConversation(onBack)
                }) { Text(stringResource(R.string.chat_clear_history)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.chat_dialog_cancel)) }
            }
        )
    }
}
