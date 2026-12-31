package com.flowers.app.ui.lia

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.flowers.app.FlowersApplication
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.image.ImageProcessor
import com.flowers.app.data.image.ImageProfile
import com.flowers.app.data.image.ImageSource
import com.flowers.app.data.local.entity.MessageRole
import com.flowers.app.data.local.entity.MessageStatus
import com.flowers.app.data.local.dao.LiaConversationMessage
import com.flowers.app.data.remote.AiErrorMapper
import com.flowers.app.data.remote.PlantChatResult
import com.flowers.app.domain.lia.LiaContextLine
import com.flowers.app.domain.lia.LiaConversationContext
import com.flowers.app.domain.lia.LiaStyle
import com.flowers.app.domain.lia.LiaGardenPlant
import com.flowers.app.domain.lia.LiaEmotionFacts
import com.flowers.app.domain.lia.LiaPersonaEngine
import com.flowers.app.domain.lia.LiaReplyGuard
import com.flowers.app.domain.lia.LiaPoisoning
import com.flowers.app.domain.lia.LiaResponseValidator
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

internal data class LiaSpaceChat(
    val title: String,
    val excerpt: String,
    val timestamp: Long,
    val plantId: Long? = null,
    val conversationId: String? = null
)

/** Фото, вибране для наступної репліки: [preview] — Uri з галереї або файл камери. */
internal data class LiaSpacePhoto(val source: ImageSource, val preview: Any)

/** Позначка в історії: саме фото в загальному чаті не зберігається. */
internal const val LIA_PHOTO_MARK = "📷 "

internal class LiaSpaceViewModel(
    private val application: FlowersApplication,
    private val conversationId: String?,
    private val language: String
) : ViewModel() {
    private val dao = application.database.liaConversationDao()
    val chats = combine(dao.observePlantChats(), dao.observeConversations()) { plants, general ->
        (plants.map { LiaSpaceChat(it.title, it.excerpt, it.timestamp, plantId = it.plantId) } +
            general.map { LiaSpaceChat(it.title, it.excerpt, it.timestamp, conversationId = it.conversationId) })
            .sortedByDescending { it.timestamp }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val messages = conversationId?.let(dao::observeMessages)
        ?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
        ?: MutableStateFlow(emptyList())
    val draft = MutableStateFlow("")
    val photo = MutableStateFlow<LiaSpacePhoto?>(null)

    init {
        // Копії, що лишилися після закриття застосунку під час запиту.
        java.io.File(application.cacheDir, "lia_general").deleteRecursively()
    }

    fun attachPhoto(uri: android.net.Uri) {
        if (busy.value) return
        val resolver = application.contentResolver
        dropPhoto()
        photo.value = LiaSpacePhoto(ImageSource.ContentUri(uri) { resolver.openInputStream(it) }, uri)
    }

    fun attachPhoto(file: java.io.File) {
        if (busy.value || !file.isFile || file.length() <= 0L) return
        dropPhoto()
        photo.value = LiaSpacePhoto(ImageSource.FromFile(file), file)
    }

    /** Прибирає вибране фото разом із тимчасовим файлом камери. */
    fun dropPhoto() {
        (photo.value?.preview as? java.io.File)?.delete()
        photo.value = null
    }

    override fun onCleared() = dropPhoto()
    val source = MutableStateFlow<LiaSpaceChat?>(null)
    val chooseSource = MutableStateFlow(false)
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val sourceUnavailable = MutableStateFlow(false)

    /** Картки, записані миті й власні слова людини з чатів усіх рослин. */
    private suspend fun gardenMemory(): String {
        val db = application.database
        return LiaConversationContext.garden(
            db.plantDao().getAllActivePlants().firstOrNull().orEmpty().map { plant ->
                LiaGardenPlant(
                    name = plant.customName,
                    species = plant.speciesName ?: plant.botanicalName ?: "вид не визначено",
                    room = plant.roomLocation,
                    moments = application.dossierStore.entries(plant.id, plant.createdAt).map { "факт: ${it.text}" } +
                        db.careEventDao().getMoments(plant.id).mapNotNull { it.notes },
                    said = db.chatMessageDao().getLastSentMessages(plant.id, LiaConversationContext.MAX_RECENT)
                        .filter { it.role == MessageRole.USER && it.content.isNotBlank() }
                        .map { it.content }
                )
            }
        )
    }

    fun send() {
        val id = conversationId ?: return
        val attached = photo.value
        val typed = draft.value.trim()
        if ((typed.isEmpty() && attached == null) || busy.value) return
        val question = typed.ifEmpty { application.getString(com.flowers.app.R.string.lia_photo_question) }
        val available = chats.value.filter { it.conversationId != id }
        val selected = source.value
        if (selected == null && LiaConversationContext.asksForPriorChat(question)) {
            val match = available.singleOrNull { LiaConversationContext.matchesTitle(question, it.title) }
            if (match == null) {
                chooseSource.value = true
            } else {
                source.value = match
                sourceUnavailable.value = false
            }
            return
        }
        busy.value = true
        error.value = null
        sourceUnavailable.value = false
        viewModelScope.launch {
            var prepared: java.io.File? = null
            try {
                if (attached != null) {
                    // Зменшена копія без EXIF/GPS живе лише до кінця запиту.
                    prepared = ImageProcessor(application).process(
                        attached.source,
                        ImageProfile.ChatConsultation,
                        targetDirectory = java.io.File(application.cacheDir, "lia_general")
                    ).getOrNull()?.file
                    if (prepared == null) {
                        error.value = application.getString(com.flowers.app.R.string.lia_photo_failed)
                        return@launch
                    }
                }
                val current = dao.recentMessages(id, LiaConversationContext.MAX_RECENT)
                    .map { LiaContextLine(it.role, it.content) }
                val imported = when {
                    selected?.plantId != null -> application.database.chatMessageDao()
                        .getMessages(selected.plantId).filter { it.status == MessageStatus.SENT }
                        .map { LiaContextLine(it.role, it.content) }
                    selected?.conversationId != null -> dao.observeMessages(selected.conversationId).first()
                        .map { LiaContextLine(it.role, it.content) }
                    else -> emptyList()
                }
                if (selected != null && imported.isEmpty()) {
                    sourceUnavailable.value = true
                    source.value = null
                    return@launch
                }
                val gardenNames = application.database.plantDao().getAllActivePlants().firstOrNull().orEmpty()
                    .map { it.customName to listOfNotNull(it.speciesName, it.botanicalName).joinToString(" / ") }
                val poisonChat = runCatching { id in application.repository.userPreferences.poisonChats }.getOrDefault(false)
                var prompt = LiaConversationContext.build(
                    question, language, current, selected?.title, imported, garden = gardenMemory(),
                    hasPhoto = prepared != null,
                    style = runCatching {
                        application.repository.userPreferences.let { LiaStyle(it.liaShortAnswers, it.liaNoJokes) }
                    }.getOrDefault(LiaStyle()),
                    // Перше читання карток розбирає сотні кілобайтів — не на головному потоці.
                    reference = withContext(Dispatchers.IO) {
                        application.repository.liaReference(
                            primary = listOf(question),
                            language = language,
                            // Назву рослини кажуть один раз, а питають про неї ще кілька реплік.
                            earlier = com.flowers.app.domain.lia.LiaPlantCards.earlierQuestions(
                                current.filter { it.role == MessageRole.USER }.map { it.text }
                            ),
                            garden = gardenNames
                        )
                    }
                )
                if (poisonChat) {
                    val note = "\nЦя розмова відкрита з екрана «Отруєння»: хтось міг з'їсти рослину. Спершу скажи негайно телефонувати ветеринару або лікарю; не радь домашнє лікування."
                    prompt = prompt.copy(systemInstruction = prompt.systemInstruction + note, combinedPrompt = prompt.combinedPrompt + note)
                }
                when (val result = application.repository.sendLiaConversation(prompt, prepared)) {
                    is PlantChatResult.Success -> {
                        val parsed = LiaPersonaEngine.parseStructuredOrPlain(result.reply)
                        val checked = if (result.isSafetySanitized) null else LiaResponseValidator.validate(
                            parsed, LiaEmotionFacts(confidence = parsed.confidence), language
                        )
                        val canned = LiaResponseValidator.localizedSafeCareFallback(language)
                        val validated = checked?.response?.message ?: canned
                        val reply = LiaPoisoning.guard(
                            reply = LiaReplyGuard.apply(validated, question, language, current.isNotEmpty()),
                            question = question,
                            language = language,
                            replaced = checked == null || checked.isFallback || validated == canned,
                            earlier = current.filter { it.role == MessageRole.USER }.map { it.text },
                            poisonChat = poisonChat
                        )
                        val timestamp = System.currentTimeMillis()
                        val turnId = UUID.randomUUID().toString()
                        BackupRestoreLock.global.withWriteLock {
                            dao.insertTurn(listOf(
                                LiaConversationMessage("$turnId-user", id, MessageRole.USER, if (attached == null) question else LIA_PHOTO_MARK + question, timestamp),
                                LiaConversationMessage("$turnId-lia", id, MessageRole.MODEL, reply, timestamp + 1)
                            ))
                        }
                        draft.value = ""
                        source.value = null
                        dropPhoto()
                    }
                    is PlantChatResult.Offline -> error.value = result.message
                    is PlantChatResult.RateLimited -> error.value = result.message
                    is PlantChatResult.Timeout -> error.value = result.message
                    is PlantChatResult.InvalidResponse -> error.value = result.message
                    is PlantChatResult.ServiceError -> error.value = result.message
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error.value = AiErrorMapper.MSG_SERVER
            } finally {
                prepared?.delete()
                busy.value = false
            }
        }
    }

    fun deleteConversation(onDeleted: () -> Unit) {
        val id = conversationId ?: return
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                BackupRestoreLock.global.withWriteLock { dao.deleteConversation(id) }
                onDeleted()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error.value = AiErrorMapper.MSG_SERVER
            } finally {
                busy.value = false
            }
        }
    }

    companion object {
        fun factory(application: FlowersApplication, conversationId: String?, language: String) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LiaSpaceViewModel(application, conversationId, language) as T
            }
    }
}
