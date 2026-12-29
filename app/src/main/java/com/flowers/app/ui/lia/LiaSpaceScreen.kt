package com.flowers.app.ui.lia

import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.filled.Pets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowers.app.R
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.remote.AiErrorMapper
import com.flowers.app.data.report.AiReport
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.flowers.app.ui.chat.ChatCameraCaptureManager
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
    onOpenChat: (LiaSpaceChat) -> Unit,
    onOpenSettings: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val chats by viewModel.chats.collectAsState()
    LiaJadeSpace(chats = chats, onNewChat = onNewChat, onOpenChat = onOpenChat, onOpenSettings = onOpenSettings, onBack = onBack)
}

@Composable
internal fun LiaSpaceChatRow(chat: LiaSpaceChat, onClick: () -> Unit) {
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
    onBack: () -> Unit,
    pinned: (@Composable () -> Unit)? = null,
    onPoison: (() -> Unit)? = null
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
    val photo by viewModel.photo.collectAsState()
    var choosingPhoto by remember { mutableStateOf(false) }
    var cameraPath by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val camera = remember { ChatCameraCaptureManager() }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.attachPhoto(uri)
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = cameraPath?.let { java.io.File(it) }
        cameraPath = null
        if (success && file != null && file.length() > 0L) viewModel.attachPhoto(file) else file?.delete()
    }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val entrance = rememberLiaMessageEntranceTracker()

    LaunchedEffect(Unit) { entrance.prime(messages.map { it.id }) }
    var initialScrollDone by remember { mutableStateOf(false) }
    LaunchedEffect(messages.size, busy) {
        val last = messages.size + (if (busy) 1 else 0) - 1
        if (last >= 0) {
            // History opens already at the end; only new messages scroll smoothly.
            if (initialScrollDone) listState.animateScrollToItem(last) else listState.scrollToItem(last)
            initialScrollDone = true
        }
    }
    Column(
        Modifier.fillMaxSize()
            .liaChatBackdrop()
            .statusBarsPadding()
            .imePadding()
            .testTag("lia_general_chat")
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.lia_space_back))
            }
            LiaAvatar(
                state = resolveLiaHeaderState(
                    base = when {
                        busy -> LiaPresenceState.Thinking
                        error != null -> LiaPresenceState.Uncertain
                        else -> LiaPresenceState.Idle
                    },
                    reaction = null,
                    isTyping = draft.isNotBlank() && !busy
                ),
                size = 80.dp
            )
            Text(stringResource(R.string.lia_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (onPoison != null) {
                IconButton(onClick = onPoison, modifier = Modifier.testTag("chat_poison")) {
                    Icon(Icons.Default.Pets, stringResource(R.string.poison_menu), tint = MaterialTheme.colorScheme.error)
                }
            }
            if (messages.isNotEmpty()) {
                IconButton(onClick = { confirmDelete = true }, enabled = !busy) {
                    Icon(Icons.Default.DeleteOutline, stringResource(R.string.chat_clear_history))
                }
            }
        }
        if (pinned != null) {
            // With the keyboard open only the call line stays, so the input is never pushed off the screen.
            val typing = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
            val pinnedScroll = rememberScrollState()
            // Typing shows the call line again, wherever the block was scrolled to.
            LaunchedEffect(typing) { if (typing) pinnedScroll.scrollTo(0) }
            // Stays above the conversation; scrolls on its own when the font is very large.
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = if (typing) 88.dp else (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.4f).dp)
                    .verticalScroll(pinnedScroll)
                    .padding(horizontal = 12.dp)
                    .testTag("lia_chat_pinned"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) { pinned() }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { message ->
                val fromUser = message.role == MessageRole.USER
                val colorScheme = MaterialTheme.colorScheme
                val animateIn = remember(message.id) {
                    entrance.shouldAnimate(message.id, message.timestamp, System.currentTimeMillis())
                }
                val bubbleColor = if (fromUser) {
                    colorScheme.secondaryContainer.copy(alpha = LIA_USER_BUBBLE_ALPHA)
                } else {
                    colorScheme.surface.copy(alpha = LIA_REPLY_CARD_ALPHA)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                        .liaMessageEntrance(animate = animateIn, fromUser = fromUser),
                    horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start,
                    verticalAlignment = Alignment.Bottom
                ) {
                    if (!fromUser) {
                        LiaAvatar(state = LiaPresenceState.Idle, size = 60.dp, showHalo = false)
                        Spacer(Modifier.width(6.dp))
                    }
                    Surface(
                        color = bubbleColor,
                        contentColor = if (fromUser) colorScheme.onSecondaryContainer else colorScheme.onSurface,
                        shape = if (fromUser) {
                            RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp)
                        } else {
                            RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 6.dp, bottomEnd = 18.dp)
                        },
                        modifier = if (fromUser) Modifier.widthIn(max = 300.dp) else Modifier.weight(1f)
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
            if (busy) {
                item(key = "lia_general_thinking") {
                    LiaThinkingRow(
                        text = stringResource(R.string.lia_state_thinking_cd),
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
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
        photo?.let { attached ->
            Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = attached.preview,
                    contentDescription = stringResource(R.string.chat_photo_preview_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = viewModel::dropPhoto, enabled = !busy) {
                    Icon(Icons.Default.Close, stringResource(R.string.chat_remove_photo))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = { choosingPhoto = true }, enabled = !busy, modifier = Modifier.testTag("lia_general_attach_photo")) {
                Icon(Icons.Default.CameraAlt, stringResource(R.string.chat_add_photo))
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { viewModel.draft.value = it.take(500) },
                enabled = !busy,
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.lia_input_placeholder)) },
                maxLines = 3
            )
            Button(onClick = viewModel::send, enabled = !busy && (draft.isNotBlank() || photo != null)) {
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
    if (choosingPhoto) {
        ModalBottomSheet(onDismissRequest = { choosingPhoto = false }) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    choosingPhoto = false
                    val file = camera.prepareCapture(
                        java.io.File(context.cacheDir, "camera"),
                        attachedFile = photo?.preview as? java.io.File
                    ).file
                    cameraPath = file.absolutePath
                    // Без застосунку камери launch кидає виняток.
                    runCatching {
                        takePicture.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.chat_take_photo)) }
                TextButton(onClick = {
                    choosingPhoto = false
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.chat_choose_gallery)) }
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
