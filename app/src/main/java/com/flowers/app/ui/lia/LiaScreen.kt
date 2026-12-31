package com.flowers.app.ui.lia

import androidx.compose.material.icons.filled.Pets
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.graphics.graphicsLayer
import com.flowers.app.ui.components.rememberReduceMotionEnabled
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.flowers.app.BuildConfig
import com.flowers.app.R
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.data.remote.AiErrorMapper
import com.flowers.app.data.report.AiReport
import com.flowers.app.domain.ReminderCalculator
import com.flowers.app.ui.chat.ChatCameraCaptureManager
import com.flowers.app.ui.chat.ChatMessageUiItem
import com.flowers.app.ui.chat.PendingChatPhotoOrigin
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.flowers.app.data.preferences.UserPreferences
import com.flowers.app.data.worker.LiaFollowUpReminders
import com.flowers.app.data.worker.NotificationHelper
import com.flowers.app.domain.lia.LiaEmotion
import com.flowers.app.domain.lia.LiaStyleRequest
import com.flowers.app.domain.lia.LiaTopic
import com.flowers.app.domain.lia.LiaTopicKind
import com.flowers.app.domain.lia.LiaTopics
import com.flowers.app.domain.lia.RecoveryPlan
import com.flowers.app.domain.lia.RecoveryStepStatus
import com.flowers.app.domain.lia.hasExplanation
import com.flowers.app.ui.components.AiDisclaimerText
import com.flowers.app.ui.components.AiReportButton
import com.flowers.app.ui.components.ConfidenceBadge
import com.flowers.app.ui.components.FlowersPrimaryPillButton
import com.flowers.app.ui.components.LiaAvatar
import com.flowers.app.ui.components.LiaPresenceState
import com.flowers.app.ui.components.SafetyNotice
import com.flowers.app.ui.components.toPresenceState
import com.flowers.app.ui.components.calmCardSurfaceColor
import com.flowers.app.ui.components.calmForestColor
import com.flowers.app.ui.components.calmMutedSurfaceColor
import com.flowers.app.ui.components.calmSageContainerColor
import com.flowers.app.ui.components.rememberResolvedPlantPhoto
import com.flowers.app.ui.theme.CalmCoachColors
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiaScreen(
    viewModel: LiaViewModel,
    onNavigateToAddPlant: () -> Unit,
    onNavigateToDiagnosis: (Long) -> Unit,
    onNavigateToPlant: (Long) -> Unit = {},
    onBack: (() -> Unit)? = null,
    onPoison: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val reactions = rememberLiaReactionController()
    val entrance = rememberLiaMessageEntranceTracker()

    var showPlantPickerSheet by remember { mutableStateOf(false) }
    var showPhotoSourceSheet by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var pendingCameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    val cameraManager = remember { ChatCameraCaptureManager() }

    DisposableEffect(Unit) {
        onDispose {
            cameraManager.cleanUpActiveSession()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.attachPhoto(uri, context, PendingChatPhotoOrigin.GALLERY)
            reactions.react(LiaChatReaction.Interested)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val path = pendingCameraPath
        pendingCameraPath = null
        if (success && !path.isNullOrBlank()) {
            val file = File(path)
            if (file.exists() && file.length() > 0L) {
                viewModel.attachPhoto(file, PendingChatPhotoOrigin.CAMERA)
                reactions.react(LiaChatReaction.Interested)
            }
        } else if (!path.isNullOrBlank()) {
            File(path).delete()
        }
    }

    LaunchedEffect(uiState.messageItems.size) {
        if (uiState.messageItems.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messageItems.lastIndex)
        }
    }
    LaunchedEffect(uiState.isLoading) {
        if (!uiState.isLoading) entrance.prime(uiState.messageItems.map { it.message.id })
    }

    val actionDoneMsg = stringResource(R.string.lia_action_reminder_moved)
    val momentFailedMsg = stringResource(R.string.moment_save_failed)
    val styleSavedMsg = uiState.styleSaved?.let {
        stringResource(if (BuildConfig.NEW_NAV) R.string.style_saved_garden else R.string.style_saved)
    }
    LaunchedEffect(uiState.styleSaved) {
        if (styleSavedMsg != null) {
            viewModel.consumeStyleSaved()
            snackbarHostState.showSnackbar(styleSavedMsg)
        }
    }
    LaunchedEffect(uiState.momentSaveFailed) {
        if (uiState.momentSaveFailed) {
            viewModel.consumeMomentSaveFailed()
            snackbarHostState.showSnackbar(momentFailedMsg)
        }
    }
    val reduceMotion = rememberReduceMotionEnabled()
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    Scaffold(
        modifier = Modifier.liaChatBackdrop(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            LiaHeaderSection(
                totalPlantCount = uiState.totalPlantCount,
                liaState = resolveLiaHeaderState(
                    base = uiState.liaState,
                    reaction = reactions.current,
                    isTyping = uiState.draftText.isNotBlank() && !uiState.isSending
                ),
                selectedPlant = uiState.selectedPlant,
                hasMessages = uiState.messageItems.isNotEmpty(),
                compact = isImeVisible,
                onSelectPlantClick = {
                    if (uiState.plants.isNotEmpty()) {
                        showPlantPickerSheet = true
                    }
                },
                onClearHistoryClick = { showClearHistoryDialog = true },
                onBack = onBack,
                onPoison = onPoison
            )

            // Connection / Error banner (Offline, Rate limit, App Check / API error, Unavailable)
            if (uiState.connectionIssue != LiaConnectionIssue.NONE) {
                LiaConnectionIssueBanner(
                    issue = uiState.connectionIssue,
                    rawErrorMessage = uiState.errorMessage,
                    onDismiss = { viewModel.dismissError() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Повернення до теми: не більше одного банера за відкриття застосунку.
            val topic = uiState.topic
            var lastTopic by remember { mutableStateOf(topic) }
            LaunchedEffect(topic) { if (topic != null) lastTopic = topic }
            AnimatedVisibility(
                visible = topic != null && !isImeVisible,
                enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(260)) + expandVertically(tween(320)),
                exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(180)) + shrinkVertically(tween(240))
            ) {
                lastTopic?.let { shown ->
                    val discuss = stringResource(R.string.topic_discuss_draft, shown.detail)
                    LiaTopicBanner(
                        topic = shown,
                        onTakePhoto = { if (viewModel.answerTopic()) showPhotoSourceSheet = true },
                        onDiscuss = { viewModel.answerTopic(discuss) },
                        onView = { viewModel.closeTopic(); onNavigateToPlant(shown.plantId) },
                        onLater = { viewModel.postponeTopic() },
                        onStop = { viewModel.closeTopic() },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }

            // Pending recovery plan proposal (requires user confirmation)
            val activePlan = uiState.activeRecoveryPlan?.takeIf { it.plantId == uiState.selectedPlant?.id }
            val planChange = uiState.pendingPlanChange?.takeIf { it.plantId == uiState.selectedPlant?.id }
            if (planChange != null) {
                val proposal = (planChange as? LiaPendingPlanChange.Proposal)?.proposal
                val label = when (planChange) {
                    is LiaPendingPlanChange.Finish -> R.string.lia_plan_finish_early
                    is LiaPendingPlanChange.Proposal -> if (planChange.existingPlan == null) {
                        R.string.lia_plan_accept
                    } else R.string.lia_plan_update
                }
                RecoveryPlanProposalCard(
                    title = proposal?.title.orEmpty().ifBlank { stringResource(label) },
                    reason = proposal?.reason.orEmpty(),
                    steps = proposal?.steps?.map { it.description }.orEmpty(),
                    confirmLabel = stringResource(label),
                    enabled = !uiState.isSending,
                    onConfirm = { viewModel.acceptRecoveryPlanProposal() },
                    onDismiss = { viewModel.dismissRecoveryPlanProposal() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Active recovery plan card
            if (activePlan != null && planChange == null) {
                RecoveryPlanCard(
                    plan = activePlan,
                    onCompleteStep = { stepId ->
                        viewModel.completeRecoveryStep(stepId)
                        reactions.react(LiaChatReaction.Pleased)
                    },
                    onSkipStep = { stepId ->
                        viewModel.skipRecoveryStep(stepId)
                        reactions.react(LiaChatReaction.Interested)
                    },
                    onFinishEarly = { viewModel.finishRecoveryPlanEarly() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Main content: No plants OR Chat timeline
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    uiState.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    uiState.plants.isEmpty() -> {
                        LiaNoPlantsEmptyState(onAddPlantClick = onNavigateToAddPlant)
                    }

                    uiState.messageItems.isEmpty() -> {
                        LiaEmptyConversationState(selectedPlant = uiState.selectedPlant)
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("lia_messages_list"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(uiState.messageItems, key = { it.message.id }) { item ->
                                val insight = uiState.insightsByMessageId[item.message.id]
                                val plantName = uiState.selectedPlant?.customName.orEmpty()
                                val hasToxicityNotice = !uiState.selectedPlant?.toxicityInfo.isNullOrBlank()

                                val fromUser = item.message.role == MessageRole.USER
                                val animateIn = remember(item.message.id) {
                                    entrance.shouldAnimate(item.message.id, item.message.timestamp, System.currentTimeMillis())
                                }
                                Box(
                                    Modifier
                                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                        .liaMessageEntrance(animate = animateIn, fromUser = fromUser)
                                ) {
                                if (fromUser) {
                                    LiaUserMessageBubble(
                                        item = item,
                                        onRetryClick = { viewModel.retryMessage(item.message.id) }
                                    )
                                } else {
                                    LiaAssistantCard(
                                        item = item,
                                        insight = insight,
                                        plantName = plantName,
                                        showSafetyNotice = (hasToxicityNotice && (insight?.isCaution == true)) ||
                                            !insight?.safetyNotice.isNullOrBlank(),
                                        isToxic = uiState.selectedPlant?.toxicityInfo?.let { info ->
                                            val lower = info.lowercase(Locale.ROOT)
                                            lower.contains("токсич") || lower.contains("toxic") ||
                                                lower.contains("giftig") || lower.contains("tóxic")
                                        } ?: false,
                                        actionCompleted = uiState.actionFeedbackMessageId == item.message.id,
                                        ratedHelpful = uiState.ratedMessageIds[item.message.id],
                                        onRateHelpful = { helpful ->
                                            viewModel.markReplyHelpful(item.message.id, helpful)
                                            reactions.react(if (helpful) LiaChatReaction.Pleased else LiaChatReaction.Reconsidering)
                                        },
                                        onActionClick = { action ->
                                            viewModel.executeSuggestedAction(
                                                messageId = item.message.id,
                                                action = action,
                                                onOpenPhotoDiagnosis = onNavigateToDiagnosis,
                                                onActionLogged = {
                                                    reactions.react(LiaChatReaction.Encouraged)
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar(actionDoneMsg)
                                                    }
                                                }
                                            )
                                        }
                                    )
                                }
                                }
                            }

                            uiState.dossierNotes.forEach { note ->
                                item(key = "lia_dossier_note_${note.id}") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth().testTag("lia_dossier_note")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.dossier_noted, note.text),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { viewModel.removeDossierNote(note.id) },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) { Text(stringResource(R.string.dossier_remove)) }
                                    }
                                }
                            }

                            val cardFix = uiState.pendingCardCorrection?.takeIf {
                                it.plantId == uiState.selectedPlant?.id && it.plantCreatedAt == uiState.selectedPlant?.createdAt
                            }
                            if (cardFix != null) {
                                item(key = "lia_card_correction") {
                                    CardCorrectionCard(
                                        correction = cardFix.correction,
                                        onAccept = { viewModel.acceptCardCorrection() },
                                        onDecline = { viewModel.dismissCardCorrection() }
                                    )
                                }
                            }

                            val moment = uiState.pendingMoment?.takeIf {
                                it.plantId == uiState.selectedPlant?.id && it.plantCreatedAt == uiState.selectedPlant?.createdAt
                            }
                            val savedMomentPlantId = uiState.savedMomentPlantId?.takeIf { it == uiState.selectedPlant?.id }
                            val styleOffer = uiState.pendingStyle?.takeIf {
                                it.plantId == uiState.selectedPlant?.id && it.plantCreatedAt == uiState.selectedPlant?.createdAt
                            }
                            if (styleOffer != null && moment == null) {
                                item(key = "lia_style_offer") {
                                    StyleOfferCard(
                                        request = styleOffer.request,
                                        plantName = uiState.selectedPlant?.customName.orEmpty(),
                                        onAccept = { viewModel.acceptStyle() },
                                        onDecline = { viewModel.declineStyle() }
                                    )
                                }
                            }
                            if (moment != null) {
                                item(key = "lia_moment_offer") {
                                    MomentOfferCard(
                                        plantName = uiState.selectedPlant?.customName.orEmpty(),
                                        text = moment.text,
                                        onAccept = { viewModel.acceptMomentProposal() },
                                        onDecline = { viewModel.dismissMomentProposal() }
                                    )
                                }
                            } else if (savedMomentPlantId != null) {
                                item(key = "lia_moment_saved") {
                                    val savedId = savedMomentPlantId
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("lia_moment_saved")) {
                                        Text(
                                            text = stringResource(R.string.moment_saved),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(
                                            onClick = { onNavigateToPlant(savedId) },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) { Text(stringResource(R.string.moment_saved_view)) }
                                    }
                                    if (uiState.followOffer != null && NotificationHelper.hasNotificationPermission(context) &&
                                        remember { UserPreferences(context) }.notificationsEnabled
                                    ) {
                                        TextButton(
                                            onClick = {
                                                viewModel.followSavedMoment()?.let {
                                                    LiaFollowUpReminders.schedule(
                                                        context, it.plantId, it.momentId, it.key,
                                                        LiaTopics.FOLLOW_UP_DELAY_MS
                                                    )
                                                }
                                            },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                                .testTag("lia_follow_moment")
                                        ) { Text(stringResource(R.string.topic_follow_yes)) }
                                    }
                                }
                            }

                            if (uiState.isSending) {
                                item(key = "lia_thinking_indicator") {
                                    LiaThinkingIndicator(
                                        plantName = uiState.selectedPlant?.customName.orEmpty(),
                                        modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Disclaimer + Quick prompts + Input bar when at least one plant exists
            if (uiState.plants.isNotEmpty()) {
                val quickYellow = stringResource(R.string.lia_quick_yellow_leaves)
                val quickLight = stringResource(R.string.lia_quick_check_light)
                val quickPlan = stringResource(R.string.lia_quick_care_plan)

                AiDisclaimerText(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )

                if (uiState.messageItems.isEmpty() && !isImeVisible) LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("lia_quick_prompts")
                ) {
                    item {
                        LiaQuickPromptChip(
                            icon = Icons.Default.Eco,
                            label = quickYellow,
                            enabled = !uiState.isSending,
                            onClick = { viewModel.sendQuickPrompt(quickYellow) }
                        )
                    }
                    item {
                        LiaQuickPromptChip(
                            icon = Icons.Default.WbSunny,
                            label = quickLight,
                            enabled = !uiState.isSending,
                            onClick = { viewModel.sendQuickPrompt(quickLight) }
                        )
                    }
                    item {
                        LiaQuickPromptChip(
                            icon = Icons.AutoMirrored.Filled.ListAlt,
                            label = quickPlan,
                            enabled = !uiState.isSending,
                            onClick = { viewModel.sendQuickPrompt(quickPlan) }
                        )
                    }
                }

                // Pending photo preview chip
                val pendingPhoto = uiState.pendingPhoto
                if (pendingPhoto != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = calmSageContainerColor(),
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AsyncImage(
                                    model = pendingPhoto.previewFile ?: pendingPhoto.previewUri,
                                    contentDescription = stringResource(R.string.chat_photo_preview_desc),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Text(
                                    text = stringResource(R.string.chat_add_photo),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = { viewModel.removeAttachedPhoto() },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.chat_remove_photo)
                                )
                            }
                        }
                    }
                }

                // Input bar
                LiaInputBar(
                    text = uiState.draftText,
                    onTextChange = { viewModel.updateDraftText(it) },
                    isSending = uiState.isSending,
                    canSend = (uiState.draftText.isNotBlank() || uiState.hasPendingPhoto) && !uiState.isSending,
                    onAttachPhotoClick = { showPhotoSourceSheet = true },
                    onSendClick = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        viewModel.sendMessage()
                    }
                )
            }
        }
    }

    // Plant Context Selector Sheet
    if (showPlantPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPlantPickerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.lia_select_plant),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
                uiState.plants.forEach { plant ->
                    val isSelected = plant.id == uiState.selectedPlant?.id
                    val photoModel = rememberResolvedPlantPhoto(plant.photoUri)
                    Surface(
                        onClick = {
                            viewModel.selectPlant(plant.id)
                            showPlantPickerSheet = false
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) calmSageContainerColor() else calmMutedSurfaceColor(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .defaultMinSize(minHeight = 56.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(calmCardSurfaceColor()),
                                contentAlignment = Alignment.Center
                            ) {
                                if (photoModel != null) {
                                    AsyncImage(
                                        model = photoModel,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Eco,
                                        contentDescription = null,
                                        tint = calmForestColor()
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = plant.customName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!plant.speciesName.isNullOrBlank()) {
                                    Text(
                                        text = plant.speciesName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = calmForestColor()
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Photo source sheet (Camera or Gallery)
    if (showPhotoSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPhotoSourceSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.chat_add_photo),
                    style = MaterialTheme.typography.titleLarge
                )
                Surface(
                    onClick = {
                        showPhotoSourceSheet = false
                        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                        val session = cameraManager.prepareCapture(dir)
                        pendingCameraPath = session.file.absolutePath
                        val uri = runCatching {
                            FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                session.file
                            )
                        }.getOrNull()
                        if (uri != null) {
                            cameraLauncher.launch(uri)
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = calmMutedSurfaceColor(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = calmForestColor())
                        Text(stringResource(R.string.chat_take_photo), style = MaterialTheme.typography.titleMedium)
                    }
                }
                Surface(
                    onClick = {
                        showPhotoSourceSheet = false
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = calmMutedSurfaceColor(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = calmForestColor())
                        Text(stringResource(R.string.chat_choose_gallery), style = MaterialTheme.typography.titleMedium)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.chat_clear_dialog_title)) },
            text = {
                Text(stringResource(R.string.chat_clear_dialog_message) + "\n\n" + stringResource(R.string.moment_clear_chat_note))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearHistoryDialog = false
                        viewModel.clearHistory()
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.chat_clear_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearHistoryDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.chat_dialog_cancel))
                }
            }
        )
    }
}

@Composable
private fun LiaHeaderSection(
    totalPlantCount: Int,
    liaState: LiaPresenceState,
    selectedPlant: PlantEntity?,
    hasMessages: Boolean,
    compact: Boolean,
    onSelectPlantClick: () -> Unit,
    onClearHistoryClick: () -> Unit,
    onBack: (() -> Unit)? = null,
    onPoison: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("lia_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.chat_navigate_back))
                }
            }
            if (totalPlantCount > 0) {
                TextButton(
                    onClick = onSelectPlantClick,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.testTag("lia_plant_context_selector")
                ) {
                    Text(
                        text = selectedPlant?.customName ?: stringResource(R.string.lia_select_plant),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.lia_change_plant_cd),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LiaAvatar(state = liaState, size = if (compact) 56.dp else 84.dp)
            Text(
                text = stringResource(R.string.lia_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
            if (onPoison != null) {
                IconButton(onClick = onPoison, modifier = Modifier.testTag("chat_poison")) {
                    Icon(Icons.Default.Pets, stringResource(R.string.poison_menu), tint = MaterialTheme.colorScheme.error)
                }
            }
            if (hasMessages) {
                IconButton(onClick = onClearHistoryClick) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.chat_clear_history),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LiaConnectionIssueBanner(
    issue: LiaConnectionIssue,
    rawErrorMessage: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val text = when (issue) {
        LiaConnectionIssue.OFFLINE -> stringResource(R.string.lia_offline_banner)
        LiaConnectionIssue.RATE_LIMIT -> stringResource(R.string.lia_rate_limit_banner)
        LiaConnectionIssue.APP_CHECK_OR_API -> rawErrorMessage?.let { AiErrorMapper.localize(context, it) }
            ?: stringResource(R.string.ai_err_app_check)
        LiaConnectionIssue.UNAVAILABLE -> rawErrorMessage?.let { AiErrorMapper.localize(context, it) }
            ?: stringResource(R.string.lia_unavailable_banner)
        LiaConnectionIssue.NONE -> ""
    }
    val icon = if (issue == LiaConnectionIssue.OFFLINE) Icons.Default.CloudOff else Icons.Default.ErrorOutline
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val containerColor = if (issue == LiaConnectionIssue.APP_CHECK_OR_API) {
        MaterialTheme.colorScheme.errorContainer
    } else if (isDark) {
        CalmCoachColors.DarkCautionAmberContainer
    } else {
        CalmCoachColors.CautionAmberContainer
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag("lia_connection_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = null)
            }
        }
    }
}

@Composable
private fun LiaNoPlantsEmptyState(onAddPlantClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.lia_no_plants_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.lia_no_plants_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        FlowersPrimaryPillButton(
            text = stringResource(R.string.today_add_button),
            onClick = onAddPlantClick
        )
    }
}

@Composable
private fun LiaEmptyConversationState(selectedPlant: PlantEntity?) {
    val greetingText = if (selectedPlant != null) {
        val isDue = ReminderCalculator.isDue(selectedPlant.nextCheckDate)
        val lastWatered = selectedPlant.lastWateredDate
        when {
            isDue -> stringResource(R.string.lia_greeting_due, selectedPlant.customName)
            lastWatered != null -> {
                val days = java.util.concurrent.TimeUnit.MILLISECONDS.toDays(
                    (System.currentTimeMillis() - lastWatered).coerceAtLeast(0L)
                ).toInt()
                stringResource(R.string.lia_greeting_watered_recent, selectedPlant.customName, days)
            }
            else -> stringResource(R.string.lia_greeting_calm, selectedPlant.customName)
        }
    } else {
        stringResource(R.string.lia_empty_subtitle)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = calmCardSurfaceColor().copy(alpha = LIA_REPLY_CARD_ALPHA),
            border = BorderStroke(0.5.dp, CalmCoachColors.SoftDivider),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = calmSageContainerColor(),
                        modifier = Modifier.size(96.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        LiaAvatar(
                            state = if (selectedPlant != null && ReminderCalculator.isDue(selectedPlant.nextCheckDate)) {
                                LiaPresenceState.Curious
                            } else {
                                LiaPresenceState.Idle
                            },
                            size = 76.dp,
                            showHalo = false
                        )
                    }
                }
                Text(
                    text = greetingText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LiaThinkingIndicator(plantName: String, modifier: Modifier = Modifier) {
    LiaThinkingRow(
        text = if (plantName.isNotBlank()) {
            stringResource(R.string.lia_thinking_plant, plantName)
        } else {
            stringResource(R.string.lia_state_thinking_cd)
        },
        modifier = modifier
    )
}

@Composable
private fun LiaUserMessageBubble(
    item: ChatMessageUiItem,
    onRetryClick: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp),
            color = calmSageContainerColor().copy(alpha = LIA_USER_BUBBLE_ALPHA),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (item.hasPhoto && item.isPhotoAvailable) {
                    AsyncImage(
                        model = File(item.primaryPhoto!!.filePath),
                        contentDescription = stringResource(R.string.chat_message_photo_content_desc),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    if (item.message.content.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
                if (item.message.content.isNotBlank()) {
                    Text(
                        text = item.message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (item.message.status == MessageStatus.SENDING) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp)
                Text(
                    text = stringResource(R.string.chat_status_sending),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (item.message.status == MessageStatus.ERROR) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val localizedErr = item.message.errorMessage?.let { AiErrorMapper.localize(context, it) }
                    ?: stringResource(R.string.chat_status_error)
                Text(
                    text = localizedErr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                TextButton(
                    onClick = onRetryClick,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("lia_retry_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.chat_retry))
                }
            }
        }
    }
}

@Composable
private fun LiaAssistantCard(
    item: ChatMessageUiItem,
    insight: LiaReplyInsight?,
    plantName: String,
    showSafetyNotice: Boolean,
    isToxic: Boolean,
    actionCompleted: Boolean,
    ratedHelpful: Boolean? = null,
    onRateHelpful: (Boolean) -> Unit = {},
    onActionClick: (LiaSuggestedAction) -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = calmCardSurfaceColor().copy(alpha = LIA_REPLY_CARD_ALPHA)),
        // No shadow: under a translucent card it shows through as a grey inner rectangle.
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = if (isDark) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else BorderStroke(0.5.dp, CalmCoachColors.SoftDivider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .defaultMinSize(minHeight = 96.dp)
                    .background(calmForestColor().copy(alpha = 0.7f))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = calmSageContainerColor(),
                        modifier = Modifier.size(84.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            LiaAvatar(
                                state = insight?.emotion?.toPresenceState()
                                    ?: if (insight?.isCaution == true) LiaPresenceState.Concerned else LiaPresenceState.Idle,
                                size = 68.dp,
                                showHalo = false
                            )
                        }
                    }
                    Text(
                        text = item.message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (insight != null) {
                    ConfidenceBadge(level = insight.confidence)
                }

                if (showSafetyNotice) {
                    SafetyNotice(toxic = isToxic)
                }

                val action = insight?.suggestedAction
                if (action != null) {
                    val (actionIcon, actionLabelRes) = when (action) {
                        LiaSuggestedAction.REMIND_LATER -> Icons.Default.Schedule to R.string.lia_action_remind_later
                        LiaSuggestedAction.OPEN_PHOTO_DIAGNOSIS -> Icons.Default.CameraAlt to R.string.lia_action_photo_diagnosis
                    }
                    Button(
                        onClick = { onActionClick(action) },
                        enabled = !actionCompleted || action == LiaSuggestedAction.OPEN_PHOTO_DIAGNOSIS,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CalmCoachColors.DeepForestGreen,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("lia_suggested_action_button")
                    ) {
                        val showDone = actionCompleted && action != LiaSuggestedAction.OPEN_PHOTO_DIAGNOSIS
                        val donePop = rememberLiaPopScale(showDone)
                        Crossfade(targetState = showDone, animationSpec = tween(220), label = "lia_action_done") { done ->
                            Icon(
                                imageVector = if (done) Icons.Default.Check else actionIcon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp).graphicsLayer { scaleX = donePop; scaleY = donePop }
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(actionLabelRes),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AiReportButton(
                        feature = AiReport.FEATURE_PLANT_CHAT,
                        plantQuery = plantName,
                        responseText = item.message.content,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onRateHelpful(true) },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            val upPop = rememberLiaPopScale(ratedHelpful == true)
                            Icon(
                                imageVector = Icons.Default.ThumbUp,
                                contentDescription = stringResource(R.string.lia_helpful_cd),
                                tint = animatedLiaTint(if (ratedHelpful == true) calmForestColor() else MaterialTheme.colorScheme.onSurfaceVariant),
                                modifier = Modifier.size(18.dp).graphicsLayer { scaleX = upPop; scaleY = upPop }
                            )
                        }
                        IconButton(
                            onClick = { onRateHelpful(false) },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            val downPop = rememberLiaPopScale(ratedHelpful == false)
                            Icon(
                                imageVector = Icons.Default.ThumbDown,
                                contentDescription = stringResource(R.string.lia_not_helpful_cd),
                                tint = animatedLiaTint(if (ratedHelpful == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant),
                                modifier = Modifier.size(18.dp).graphicsLayer { scaleX = downPop; scaleY = downPop }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiaQuickPromptChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = calmMutedSurfaceColor(),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = calmForestColor(),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LiaInputBar(
    text: String,
    onTextChange: (String) -> Unit,
    isSending: Boolean,
    canSend: Boolean,
    onAttachPhotoClick: () -> Unit,
    onSendClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = calmCardSurfaceColor(),
        shadowElevation = 2.dp,
        border = BorderStroke(0.5.dp, CalmCoachColors.SoftDivider),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onAttachPhotoClick,
                enabled = !isSending,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("lia_attach_photo_button")
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = stringResource(R.string.chat_add_photo),
                    tint = calmForestColor()
                )
            }

            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.lia_input_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = false,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send
                ),
                keyboardActions = KeyboardActions(
                    onSend = { if (canSend) onSendClick() }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("lia_input_field")
            )

            Surface(
                onClick = { if (canSend) onSendClick() },
                enabled = canSend,
                shape = CircleShape,
                color = if (canSend) CalmCoachColors.DeepForestGreen else calmMutedSurfaceColor(),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("lia_send_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = calmForestColor()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.chat_send_button),
                            tint = if (canSend) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiaTopicBanner(
    topic: LiaTopic,
    onTakePhoto: () -> Unit,
    onDiscuss: () -> Unit,
    onView: () -> Unit,
    onLater: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val date = remember(topic.atMillis) {
        android.text.format.DateUtils.formatDateTime(
            context, topic.atMillis,
            android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_NO_YEAR
        )
    }
    val message = when (topic.kind) {
        LiaTopicKind.DAMAGE -> stringResource(R.string.topic_damage, date, topic.detail)
        LiaTopicKind.NEW_LEAF -> stringResource(R.string.topic_new_leaf, date, topic.detail)
        LiaTopicKind.STALE_PHOTO -> stringResource(R.string.topic_stale_photo, topic.detail)
        LiaTopicKind.ANNIVERSARY -> stringResource(R.string.topic_anniversary, topic.detail)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = calmSageContainerColor(),
        modifier = modifier.fillMaxWidth().testTag("lia_topic_banner")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LiaAvatar(state = LiaEmotion.CURIOUS.toPresenceState(), size = 48.dp, showHalo = false)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = topic.plantName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                @Composable
                fun action(label: Int, onClick: () -> Unit) {
                    TextButton(onClick = onClick, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                        Text(stringResource(label))
                    }
                }
                if (topic.kind == LiaTopicKind.ANNIVERSARY) action(R.string.topic_view, onView)
                else action(R.string.lia_proactive_take_photo, onTakePhoto)
                if (topic.kind == LiaTopicKind.DAMAGE) action(R.string.topic_discuss, onDiscuss)
                if (topic.kind != LiaTopicKind.ANNIVERSARY) action(R.string.lia_proactive_later, onLater)
                action(R.string.topic_stop, onStop)
            }
        }
    }
}

@Composable
private fun RecoveryPlanProposalCard(
    title: String,
    reason: String,
    steps: List<String>,
    confirmLabel: String,
    enabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = calmCardSurfaceColor(),
        border = BorderStroke(1.dp, calmForestColor().copy(alpha = 0.25f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lia_plan_proposal_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (reason.isNotBlank()) {
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (steps.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())
                ) {
                    steps.forEachIndexed { idx, step ->
                        Text(
                            text = "${idx + 1}. $step",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.lia_plan_decline))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onConfirm,
                    enabled = enabled,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CalmCoachColors.DeepForestGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(confirmLabel)
                }
            }
        }
    }
}

/** Пропозиція виправити картку: дані змінюються лише після «Виправити». */
@Composable
private fun CardCorrectionCard(correction: com.flowers.app.domain.lia.LiaCardCorrection, onAccept: () -> Unit, onDecline: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = calmCardSurfaceColor(),
        border = BorderStroke(1.dp, calmForestColor().copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth().testTag("lia_card_correction")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.card_correction_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            correction.species?.let { Text(stringResource(R.string.card_correction_species, it), style = MaterialTheme.typography.bodyMedium) }
            correction.name?.let { Text(stringResource(R.string.card_correction_name, it), style = MaterialTheme.typography.bodyMedium) }
            correction.room?.let { Text(stringResource(R.string.card_correction_room, it), style = MaterialTheme.typography.bodyMedium) }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAccept,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CalmCoachColors.DeepForestGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text(stringResource(R.string.card_correction_accept)) }
                OutlinedButton(
                    onClick = onDecline,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text(stringResource(R.string.moment_offer_decline), color = calmForestColor()) }
            }
        }
    }
}

/** Пропозиція запису в щоденник (CR-002): нічого не зберігається без «Запам'ятати». */
@Composable
private fun StyleOfferCard(request: LiaStyleRequest, plantName: String, onAccept: () -> Unit, onDecline: () -> Unit) {
    val title = when (request) {
        LiaStyleRequest.SHORTER -> stringResource(R.string.style_offer_shorter)
        LiaStyleRequest.NO_JOKES -> stringResource(R.string.style_offer_no_jokes)
        LiaStyleRequest.STOP_REMINDERS -> stringResource(R.string.style_offer_stop_reminders, plantName)
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = calmCardSurfaceColor(),
        border = BorderStroke(1.dp, calmForestColor().copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth().testTag("lia_style_offer")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAccept,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CalmCoachColors.DeepForestGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text(stringResource(R.string.style_offer_yes)) }
                OutlinedButton(
                    onClick = onDecline,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text(stringResource(R.string.style_offer_no), color = calmForestColor()) }
            }
        }
    }
}

@Composable
private fun MomentOfferCard(plantName: String, text: String, onAccept: () -> Unit, onDecline: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = calmCardSurfaceColor(),
        border = BorderStroke(1.dp, calmForestColor().copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth().testTag("lia_moment_offer")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.moment_offer_title, plantName),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAccept,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CalmCoachColors.DeepForestGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text(stringResource(R.string.moment_offer_accept)) }
                OutlinedButton(
                    onClick = onDecline,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text(stringResource(R.string.moment_offer_decline), color = calmForestColor()) }
            }
        }
    }
}

@Composable
private fun RecoveryPlanCard(
    plan: RecoveryPlan,
    onCompleteStep: (String) -> Unit,
    onSkipStep: (String) -> Unit,
    onFinishEarly: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Після затвердження план згорнутий, щоб не закривати чат; розгортається за потреби.
    var expanded by remember(plan.id) { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = calmCardSurfaceColor(),
        border = BorderStroke(0.5.dp, CalmCoachColors.SoftDivider),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lia_active_plan_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.lia_plan_active_title, plan.completedStepsCount, plan.steps.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (expanded) {
                    TextButton(
                        onClick = onFinishEarly,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(stringResource(R.string.lia_plan_finish_early))
                    }
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("lia_plan_toggle")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(if (expanded) R.string.lia_plan_collapse else R.string.lia_plan_expand),
                        tint = calmForestColor()
                    )
                }
            }
            LiaPlanProgressSegments(statuses = plan.steps.map { it.status })
            if (expanded) Column(
                modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())
            ) {
            plan.steps.forEach { step ->
                val isDone = step.status == RecoveryStepStatus.COMPLETED
                val isSkipped = step.status == RecoveryStepStatus.SKIPPED
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    var stepOpen by remember(step.id) { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                            .then(
                                if (step.hasExplanation) Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable(
                                        onClickLabel = stringResource(R.string.lia_plan_step_more),
                                        role = androidx.compose.ui.semantics.Role.Button
                                    ) { stepOpen = !stepOpen }
                                    .semantics { stateDescription = if (stepOpen) "▲" else "▼" }
                                    .testTag("lia_plan_step_${step.id}")
                                else Modifier
                            ),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = step.description.ifBlank { stringResource(R.string.lia_plan_missing_step_description) },
                            style = MaterialTheme.typography.bodySmall,
                            textDecoration = if (isDone || isSkipped) TextDecoration.LineThrough else null,
                            color = if (isDone || isSkipped) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )
                        if (step.hasExplanation) {
                            if (!stepOpen) {
                                Text(
                                    text = stringResource(R.string.lia_plan_step_more),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = calmForestColor()
                                )
                            } else {
                                listOf(
                                    R.string.lia_plan_step_why to step.why,
                                    R.string.lia_plan_step_expected to step.expected,
                                    R.string.lia_plan_step_review to step.reviewIf
                                ).forEach { (label, text) ->
                                    if (!text.isNullOrBlank()) {
                                        Text(
                                            text = stringResource(label) + " " + text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (!isDone && !isSkipped) {
                        Row {
                            TextButton(
                                onClick = { onSkipStep(step.id) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(stringResource(R.string.lia_plan_skip_step))
                            }
                            IconButton(
                                onClick = { onCompleteStep(step.id) },
                                enabled = step.description.isNotBlank(),
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = step.description,
                                    tint = calmForestColor()
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}
