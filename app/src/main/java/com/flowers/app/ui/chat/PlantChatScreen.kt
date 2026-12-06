package com.flowers.app.ui.chat

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.flowers.app.R
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.ui.components.AiDisclaimerText
import com.flowers.app.ui.components.AiUnavailableBanner
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Сесія захоплення знімка камерою для персонального ШІ-чату.
 */
data class ChatCameraCaptureSession(
    val file: File,
    val sessionId: Long = System.currentTimeMillis()
)

/**
 * Менеджер життєвого циклу тимчасових файлів камери для персонального ШІ-чату.
 * Забезпечує безпечне створення унікального тимчасового файлу в кеші та
 * своєчасне очищення без зачіпання файлів діагностики чи збережених фотографій Room.
 */
class ChatCameraCaptureManager {
    var activeSession: ChatCameraCaptureSession? = null
        private set

    fun prepareCapture(
        baseDir: File,
        attachedFile: File? = null,
        activeSavingFile: File? = null
    ): ChatCameraCaptureSession {
        baseDir.mkdirs()
        val currentFile = activeSession?.file
        if (currentFile != null && currentFile != attachedFile && currentFile != activeSavingFile) {
            cleanUpFile(currentFile, attachedFile, activeSavingFile)
        }
        val uniqueFileName = "chat_cam_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"
        val file = File(baseDir, uniqueFileName)
        val session = ChatCameraCaptureSession(file = file)
        activeSession = session
        return session
    }

    fun cleanUpFile(
        targetFile: File?,
        attachedFile: File? = null,
        activeSavingFile: File? = null
    ) {
        if (targetFile == null || targetFile == attachedFile || targetFile == activeSavingFile) return
        try {
            if (targetFile.exists() && targetFile.isFile) {
                targetFile.delete()
            }
        } catch (_: Throwable) {}
        if (activeSession?.file == targetFile) {
            activeSession = null
        }
    }

    fun cleanUpSession(
        session: ChatCameraCaptureSession?,
        attachedFile: File? = null,
        activeSavingFile: File? = null
    ) {
        if (session == null) return
        cleanUpFile(session.file, attachedFile, activeSavingFile)
    }

    fun cleanUpActiveSession(
        attachedFile: File? = null,
        activeSavingFile: File? = null
    ) {
        cleanUpSession(activeSession, attachedFile, activeSavingFile)
    }
}

/**
 * Головний екран персонального ШІ-чату рослини (TASK-056 / PR №47).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlantChatScreen(
    viewModel: ChatViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToPlants: () -> Unit = onNavigateBack,
    captureManager: ChatCameraCaptureManager = remember { ChatCameraCaptureManager() }
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var inputText by rememberSaveable { mutableStateOf("") }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var showPhotoSourceSheet by rememberSaveable { mutableStateOf(false) }
    var fullscreenPhotoModel by remember { mutableStateOf<Any?>(null) }
    var attachedCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var inFlightCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var activeSavingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.isSending, uiState.isPreparingPhoto) {
        if (!uiState.isSending && !uiState.isPreparingPhoto) {
            activeSavingCameraFilePath = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val activity = context.findActivity()
            val isChangingConfig = activity?.isChangingConfigurations == true
            // Не видаляємо файл під час повороту екрана чи активного збереження/надсилання
            if (!isChangingConfig && !uiState.isSending && !uiState.isPreparingPhoto) {
                val inFlightFile = inFlightCameraFilePath?.let { File(it) }
                val savingFile = activeSavingCameraFilePath?.let { File(it) }
                captureManager.cleanUpFile(inFlightFile, activeSavingFile = savingFile)

                // При виході з чату без відправлення прибираємо невикористані тимчасові фото
                val attachedFile = attachedCameraFilePath?.let { File(it) }
                captureManager.cleanUpFile(attachedFile, activeSavingFile = savingFile)
            }
        }
    }

    // Фото з камери
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val inFlightFile = inFlightCameraFilePath?.let { File(it) } ?: captureManager.activeSession?.file
        val attachedFile = attachedCameraFilePath?.let { File(it) }
        val savingFile = activeSavingCameraFilePath?.let { File(it) }

        if (success && inFlightFile != null && inFlightFile.exists() && inFlightFile.length() > 0L) {
            // Нове фото успішно зроблено: очищуємо старий файл камери, якщо він відрізняється і не є активним файлом збереження
            if (attachedFile != null && attachedFile != inFlightFile && attachedFile != savingFile) {
                captureManager.cleanUpFile(attachedFile, attachedFile = null, activeSavingFile = savingFile)
            }
            attachedCameraFilePath = inFlightFile.absolutePath
            inFlightCameraFilePath = null
            viewModel.attachPhoto(inFlightFile)
        } else {
            // Зйомку скасовано або вона незавершена: видаляємо ТІЛЬКИ in-flight файл, якщо він не є файлом активного збереження
            captureManager.cleanUpFile(inFlightFile, attachedFile = attachedFile, activeSavingFile = savingFile)
            inFlightCameraFilePath = null
        }
    }

    // Фото з галереї
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val savingFile = activeSavingCameraFilePath?.let { File(it) }
            // Очищаємо невикористані файли камери, якщо вони не задіяні в активному збереженні
            val attachedFile = attachedCameraFilePath?.let { File(it) }
            captureManager.cleanUpFile(attachedFile, activeSavingFile = savingFile)
            if (attachedFile != savingFile) {
                attachedCameraFilePath = null
            }

            val inFlightFile = inFlightCameraFilePath?.let { File(it) }
            captureManager.cleanUpFile(inFlightFile, activeSavingFile = savingFile)
            inFlightCameraFilePath = null

            viewModel.attachPhoto(uri, context)
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    PlantChatContent(
        uiState = uiState,
        inputText = inputText,
        onInputTextChange = { if (it.length <= ChatViewModel.MAX_QUESTION_LENGTH) inputText = it },
        onSendMessage = {
            val textToSend = inputText.trim()
            val submittedDraft = inputText
            if (textToSend.isNotEmpty() || uiState.hasPendingPhoto) {
                val cameraFileToClean = if (uiState.pendingPhoto?.origin == com.flowers.app.ui.chat.PendingChatPhotoOrigin.CAMERA) {
                    uiState.selectedPhotoFile ?: attachedCameraFilePath?.let { File(it) }
                } else {
                    attachedCameraFilePath?.let { File(it) }
                }
                activeSavingCameraFilePath = cameraFileToClean?.absolutePath
                viewModel.sendMessage(textToSend) {
                    // Виправлення 1: Очищаємо поле вводу ТІЛЬКИ якщо воно досі містить саме ту чернетку, яку відправив користувач
                    if (inputText == submittedDraft) {
                        inputText = ""
                    }
                    // Виправлення 2: Після успішного збереження в Room видаляємо лише відповідний тимчасовий файл камери
                    if (cameraFileToClean != null) {
                        captureManager.cleanUpFile(cameraFileToClean)
                    }
                    if (attachedCameraFilePath == cameraFileToClean?.absolutePath) {
                        attachedCameraFilePath = null
                    }
                    activeSavingCameraFilePath = null
                }
            }
        },
        onAddPhotoClick = { showPhotoSourceSheet = true },
        onRemovePendingPhoto = {
            viewModel.removeAttachedPhoto()
            val attachedFile = attachedCameraFilePath?.let { File(it) }
            val savingFile = activeSavingCameraFilePath?.let { File(it) }
            captureManager.cleanUpFile(attachedFile, activeSavingFile = savingFile)
            if (attachedFile != savingFile) {
                attachedCameraFilePath = null
            }
        },
        onRetryMessage = { messageId -> viewModel.retryMessage(messageId) },
        onClearChatClick = { showClearDialog = true },
        onNavigateBack = onNavigateBack,
        onNavigateToPlants = onNavigateToPlants,
        onPhotoClick = { photoModel -> fullscreenPhotoModel = photoModel },
        onDismissError = { viewModel.clearError() }
    )

    // Діалог підтвердження очищення історії
    if (showClearDialog) {
        ClearChatConfirmationDialog(
            onConfirm = {
                showClearDialog = false
                viewModel.clearChat()
            },
            onDismiss = { showClearDialog = false }
        )
    }

    // Меню вибору джерела фотографії
    if (showPhotoSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPhotoSourceSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.chat_add_photo),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // Зробити фото
                Surface(
                    onClick = {
                        showPhotoSourceSheet = false
                        val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
                        val attachedFile = attachedCameraFilePath?.let { File(it) }
                        val savingFile = activeSavingCameraFilePath?.let { File(it) }
                        val session = captureManager.prepareCapture(
                            baseDir = cameraDir,
                            attachedFile = attachedFile,
                            activeSavingFile = savingFile
                        )
                        inFlightCameraFilePath = session.file.absolutePath
                        val uri = try {
                            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", session.file)
                        } catch (_: Exception) {
                            null
                        }
                        if (uri != null) {
                            cameraLauncher.launch(uri)
                        } else {
                            captureManager.cleanUpFile(session.file, attachedFile = attachedFile, activeSavingFile = savingFile)
                            inFlightCameraFilePath = null
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("opt_take_photo"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = stringResource(R.string.chat_take_photo),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Вибрати з галереї
                Surface(
                    onClick = {
                        showPhotoSourceSheet = false
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("opt_choose_gallery"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = stringResource(R.string.chat_choose_gallery),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Повноекранний перегляд фотографії
    if (fullscreenPhotoModel != null) {
        FullscreenPhotoViewer(
            photoModel = fullscreenPhotoModel!!,
            onDismiss = { fullscreenPhotoModel = null }
        )
    }
}

/**
 * Діалог підтвердження очищення історії персонального ШІ-чату.
 */
@Composable
fun ClearChatConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.chat_clear_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = stringResource(R.string.chat_clear_dialog_message),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("btn_confirm_clear_chat")
            ) {
                Text(
                    text = stringResource(R.string.chat_clear_dialog_confirm),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("btn_cancel_clear_chat")
            ) {
                Text(text = stringResource(R.string.chat_dialog_cancel))
            }
        }
    )
}

/**
 * Безстанковий компонент UI персонального ШІ-чату для легкого тестування та прев'ю.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlantChatContent(
    uiState: ChatUiState,
    inputText: String,
    onInputTextChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onAddPhotoClick: () -> Unit,
    onRemovePendingPhoto: () -> Unit,
    onRetryMessage: (Long) -> Unit,
    onClearChatClick: () -> Unit,
    onNavigateBack: () -> Unit,
    onPhotoClick: (Any) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToPlants: () -> Unit = onNavigateBack
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var hasInitialScrolled by remember { mutableStateOf(false) }
    var previousMessageCount by remember { mutableIntStateOf(uiState.messageItems.size) }
    var userSentMessage by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Автоматичне позиціонування та прокручування списку:
    // Відповідь асистента позиціонується на початку видимої зони, щоб бути в центрі уваги користувача
    LaunchedEffect(uiState.messageItems.size) {
        val currentCount = uiState.messageItems.size
        if (currentCount > 0) {
            if (!hasInitialScrolled) {
                listState.scrollToItem(currentCount)
                hasInitialScrolled = true
            } else if (currentCount > previousMessageCount) {
                val layoutInfo = listState.layoutInfo
                val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val isNearBottom = !listState.canScrollForward || lastVisibleIndex >= layoutInfo.totalItemsCount - 3
                val shouldScroll = userSentMessage || isNearBottom

                if (shouldScroll) {
                    val lastMessage = uiState.messageItems.lastOrNull()?.message
                    // Прокручуємо безпосередньо до бульбашки відповіді (currentCount у LazyColumn),
                    // щоб початок відповіді був у центрі уваги і користувач бачив її одразу без гортання
                    listState.animateScrollToItem(index = currentCount, scrollOffset = 0)
                    if (lastMessage?.role == MessageRole.MODEL) {
                        userSentMessage = false
                    }
                }
            }
        }
        previousMessageCount = currentCount
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.chat_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        uiState.plant?.let { plant ->
                            Text(
                                text = plant.customName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("btn_chat_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.chat_navigate_back)
                        )
                    }
                },
                actions = {
                    if (uiState.plant != null) {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("btn_chat_more_options")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.chat_more_options)
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_clear_history)) },
                                onClick = {
                                    showMenu = false
                                    onClearChatClick()
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = null
                                    )
                                },
                                modifier = Modifier.testTag("menu_item_clear_history")
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (uiState.plant != null) {
                ChatBottomComposer(
                    inputText = inputText,
                    onInputTextChange = onInputTextChange,
                    onSendMessage = {
                        userSentMessage = true
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onSendMessage()
                    },
                    onAddPhotoClick = onAddPhotoClick,
                    onRemovePendingPhoto = onRemovePendingPhoto,
                    pendingPhoto = uiState.pendingPhoto,
                    isPreparingPhoto = uiState.isPreparingPhoto,
                    isSending = uiState.isSending,
                    photoErrorMessage = uiState.photoErrorMessage?.let {
                        com.flowers.app.data.remote.AiErrorMapper.localize(androidx.compose.ui.platform.LocalContext.current, it)
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    )
                }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (uiState.plant != null) {
                    AiDisclaimerText(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                if (!uiState.errorMessage.isNullOrBlank()) {
                    AiUnavailableBanner(
                        reasonText = com.flowers.app.data.remote.AiErrorMapper.localize(
                            androidx.compose.ui.platform.LocalContext.current,
                            uiState.errorMessage
                        ),
                        onContinueWithoutAi = onDismissError,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                // Початкове завантаження
                uiState.isLoading && uiState.plant == null && uiState.messageItems.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("loading_chat"),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                // Видалена рослина
                !uiState.isLoading && uiState.plant == null -> {
                    PlantDeletedState(
                        onReturnToPlants = onNavigateToPlants,
                        modifier = Modifier.testTag("view_plant_deleted")
                    )
                }

                // Порожня історія чату
                uiState.messageItems.isEmpty() -> {
                    EmptyChatHistoryState(
                        plantName = uiState.plant?.customName ?: "",
                        modifier = Modifier.testTag("view_chat_empty_state")
                    )
                }

                // Список повідомлень
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp)
                            .testTag("list_chat_messages"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        items(
                            items = uiState.messageItems,
                            key = { it.message.id }
                        ) { item ->
                            ChatMessageBubble(
                                item = item,
                                plantName = uiState.plant?.customName ?: "",
                                onPhotoClick = onPhotoClick,
                                onRetryMessage = onRetryMessage
                            )
                        }

                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
                }
            }
        }
    }
}

/**
 * Бульбашка окремого повідомлення в історії (користувача або асистента).
 */
@Composable
fun ChatMessageBubble(
    item: ChatMessageUiItem,
    plantName: String = "",
    onPhotoClick: (Any) -> Unit,
    onRetryMessage: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val isUser = item.message.role == MessageRole.USER
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val formattedTime = remember(item.message.timestamp) {
        timeFormat.format(Date(item.message.timestamp))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("chat_bubble_${item.message.id}"),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                // Фотографія повідомлення
                if (item.hasPhoto) {
                    when {
                        item.isPhotoAvailable -> {
                            val availableFile = (item.photoAvailability as? com.flowers.app.data.image.ChatPhotoAvailability.Available)?.file
                            val photoTarget = availableFile ?: item.primaryPhoto?.filePath
                            if (photoTarget != null) {
                                AsyncImage(
                                    model = photoTarget,
                                    contentDescription = stringResource(R.string.chat_message_photo_content_desc),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onPhotoClick(photoTarget) }
                                        .testTag("img_chat_photo_${item.message.id}")
                                )
                                if (item.message.content.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            }
                        }
                        item.isPhotoMissing -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .testTag("view_missing_photo_${item.message.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.BrokenImage,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = stringResource(R.string.chat_photo_missing),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (item.message.content.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }

                // Текст повідомлення
                if (item.message.content.isNotBlank()) {
                    Text(
                        text = item.message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isUser) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Час та індикатор статусу
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (isUser) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        }
                    )

                    if (isUser) {
                        Spacer(modifier = Modifier.width(4.dp))
                        when (item.message.status) {
                            MessageStatus.SENDING -> {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = stringResource(R.string.chat_status_sending),
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                )
                            }
                            MessageStatus.ERROR -> {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = stringResource(R.string.chat_status_error),
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                            MessageStatus.SENT -> {
                                // Звичайне надіслане повідомлення
                            }
                        }
                    }
                }
            }
        }

        // Кнопка скарги на відповідь ШІ (P0-3)
        if (!isUser && item.message.status == MessageStatus.SENT && item.message.content.isNotBlank()) {
            com.flowers.app.ui.components.AiReportButton(
                feature = com.flowers.app.data.report.AiReport.FEATURE_PLANT_CHAT,
                plantQuery = plantName,
                responseText = item.message.content,
                modifier = Modifier.testTag("btn_report_chat_${item.message.id}")
            )
        }

        // Блок помилки та кнопка Retry для невдалих повідомлень
        if (isUser && item.message.status == MessageStatus.ERROR) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = stringResource(R.string.chat_status_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { onRetryMessage(item.message.id) },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_retry_${item.message.id}"),
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.chat_retry),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

/**
 * Нижній композер введення повідомлення та вибору фотографій.
 */
@Composable
fun ChatBottomComposer(
    inputText: String,
    onInputTextChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onAddPhotoClick: () -> Unit,
    onRemovePendingPhoto: () -> Unit,
    pendingPhoto: PendingChatPhoto?,
    isPreparingPhoto: Boolean,
    isSending: Boolean,
    photoErrorMessage: String?,
    modifier: Modifier = Modifier
) {
    val canSend = (inputText.isNotBlank() || pendingPhoto != null) && !isSending && !isPreparingPhoto

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.navigationBars.union(WindowInsets.ime)
            ),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Попередній перегляд прикріпленого фото
            AnimatedVisibility(
                visible = pendingPhoto != null || isPreparingPhoto || photoErrorMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column(modifier = Modifier.padding(bottom = 8.dp)) {
                    if (pendingPhoto != null) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("view_pending_photo_preview"),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val model = pendingPhoto.previewFile ?: pendingPhoto.previewUri
                                AsyncImage(
                                    model = model,
                                    contentDescription = stringResource(R.string.chat_photo_preview_desc),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = pendingPhoto.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onRemovePendingPhoto,
                                    modifier = Modifier.testTag("btn_remove_pending_photo")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.chat_remove_photo)
                                    )
                                }
                            }
                        }
                    }

                    if (isPreparingPhoto) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.chat_preparing_photo),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (photoErrorMessage != null) {
                        Text(
                            text = photoErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                        )
                    }
                }
            }

            // Рядок введення та кнопок
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                // Кнопка вибору джерела фотографії «+»
                IconButton(
                    onClick = onAddPhotoClick,
                    enabled = !isSending && !isPreparingPhoto,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_add_photo")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.chat_add_photo),
                        tint = if (!isSending && !isPreparingPhoto) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        }
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Поле введення тексту
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputTextChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.chat_input_placeholder),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp, max = 140.dp)
                        .testTag("input_chat_message"),
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (canSend) {
                                onSendMessage()
                            }
                        }
                    )
                )

                Spacer(modifier = Modifier.width(4.dp))

                // Кнопка надсилання
                IconButton(
                    onClick = onSendMessage,
                    enabled = canSend,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_send_chat_message")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.chat_send_button),
                        tint = if (canSend) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        }
                    )
                }
            }
        }
    }
}

/**
 * Стан порожньої історії чату.
 */
@Composable
fun EmptyChatHistoryState(
    plantName: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Spa,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.chat_empty_history_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.chat_empty_history_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Стан видаленої рослини.
 */
@Composable
fun PlantDeletedState(
    onReturnToPlants: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.chat_plant_deleted_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.chat_plant_deleted_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            OutlinedButton(
                onClick = onReturnToPlants,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_return_to_plants")
            ) {
                Text(text = stringResource(R.string.chat_return_to_plants))
            }
        }
    }
}

/**
 * Повноекранний діалог перегляду фотографії з підтримкою масштабування та жесту панорамування.
 */
@Composable
fun FullscreenPhotoViewer(
    photoModel: Any,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("dialog_fullscreen_photo")
        ) {
            // Зображення з трансформаціями
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            if (scale > 1f) {
                                offset = Offset(
                                    x = offset.x + pan.x,
                                    y = offset.y + pan.y
                                )
                            } else {
                                offset = Offset.Zero
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = photoModel,
                    contentDescription = stringResource(R.string.chat_fullscreen_photo_content_desc),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
            }

            // Кнопка закриття у верхньому кутку
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    .testTag("btn_close_fullscreen_photo")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.chat_close_fullscreen_photo),
                    tint = Color.White
                )
            }
        }
    }
}
