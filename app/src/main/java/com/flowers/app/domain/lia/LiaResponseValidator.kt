package com.flowers.app.domain.lia

import com.flowers.app.data.remote.PlantSafetyGuardrail
import java.util.Locale

data class LiaValidationResult(
    val response: LiaStructuredResponse,
    val isFallback: Boolean,
    val violations: List<String> = emptyList()
)

/**
 * Validates and sanitizes structured AI responses against LIA Persona rules (§3, §7, §14).
 */
object LiaResponseValidator {

    const val MAX_HEADLINE_LENGTH = 90
    const val MAX_MESSAGE_LENGTH = 3000
    const val MAX_FOLLOW_UP_LENGTH = 160

    private val ALLOWED_CONFIDENCE = setOf("HIGH", "MEDIUM", "LOW")
    private val ALLOWED_ACTION_TYPES = setOf(
        "ADD_CHECK",
        "REMIND_LATER",
        "ADD_OBSERVATION",
        "OPEN_PHOTO_DIAGNOSIS",
        "TAKE_PHOTO",
        "CREATE_RECOVERY_PLAN"
    )
    private val CYRILLIC_REGEX = Regex("[\\u0400-\\u04FF]")
    private val NON_CYRILLIC_LANGUAGES = setOf("en", "de", "es")

    private val BLAME_AND_GUILT_PATTERNS = listOf(
        "поганий господар", "ти не врятував", "через тебе", "твоя провина", "ти винен", "ти винна",
        "bad owner", "bad owners", "your fault", "you failed to save", "because of you",
        "because of your neglect", "because of your mistake", "because of your carelessness", "you neglected",
        "schlechter besitzer", "deine schuld", "wegen dir",
        "mal dueño", "tu culpa", "por tu culpa", "descuidaste",
        "плохой хозяин", "ты не спас", "из-за тебя", "твоя вина", "ты виноват"
    )

    private val CONSCIOUSNESS_AND_DEPENDENCY_PATTERNS = listOf(
        "я жива", "я людина", "маю свідомість", "мені самотньо", "я сумую без тебе", "повернись заради мене",
        "i am alive", "i am human", "i have consciousness", "i feel lonely", "i miss you", "come back for me",
        "ich bin lebendig", "ich bin ein mensch", "ich bin einsam", "ich vermisse dich",
        "estoy viva", "soy humana", "me siento sola", "te extraño",
        "я живая", "я человек", "у меня есть сознание", "мне одиноко", "я скучаю без тебя"
    )

    private val DOOM_OR_GUARANTEE_PATTERNS = listOf(
        "точно загине", "неминуче помре", "гарантую одужання", "100% вилікується",
        "will definitely die", "guaranteed to recover", "100% cured",
        "wird sicher sterben", "garantierte heilung",
        "morirá seguro", "curación garantizada",
        "точно погибнет", "гарантирую выздоровление"
    )

    // Лише цілі слова: «орхідея жива» — не «я жива», «wegen direkter Sonne» — не «wegen dir».
    private fun phrases(patterns: List<String>) = Regex(
        """(?<![\p{L}\p{N}])(?:""" + patterns.joinToString("|") { it.replace(" ", """\s+""") } + """)(?![\p{L}\p{N}])"""
    )
    private val BLAME_AND_GUILT = phrases(BLAME_AND_GUILT_PATTERNS)
    private val CONSCIOUSNESS_AND_DEPENDENCY = phrases(CONSCIOUSNESS_AND_DEPENDENCY_PATTERNS)
    private val DOOM_OR_GUARANTEE = phrases(DOOM_OR_GUARANTEE_PATTERNS)

    // Заперечення впритул перед фразою («це не твоя провина»). «Не лише твоя провина», «ні, це твоя провина»
    // і риторичне «хіба це не твоя провина» сюди не входять: це справжній докір.
    private val NEGATED_BEFORE = Regex(
        """(?<![\p{L}\p{N}])(?:""" +
            """(?<!(?:хіба|разве) )(?<!(?:хіба|разве) (?:це|это) )не(?:\s+(?:можу|могу))?""" +
            """|(?:не (?:думай|вважай|означає|считай|значит))(?:те)?,? (?:що|что) (?:(?:це|это|вона|він|она|он|рослина|растение) )?""" +
            """|(?:not|never|(?:is|was|are|do|does|can)n't|cannot)(?: (?:be|at all|really))?(?: because it's)?""" +
            """|(?:none of (?:this|it|that) is)""" +
            """|(?:(?:do not|don't) think|(?:does not|doesn't) mean)(?: that)? (?:it's|it is|this is|that's|it|the plant|your plant)""" +
            """|(?:nicht|nie|niemals|kein|keine|keinesfalls|keineswegs)(?: (?:wirklich|unbedingt))?""" +
            """|(?:no|nunca)(?: (?:es|fue|era|ha sido|la|lo))?(?: (?:en absoluto|una))?(?: por)?""" +
            """)\s*$"""
    )

    private fun Regex.claimedIn(text: String): Boolean =
        findAll(text).any { !NEGATED_BEFORE.containsMatchIn(text.substring(0, it.range.first)) }

    fun validate(
        raw: LiaStructuredResponse,
        facts: LiaEmotionFacts,
        languageCode: String,
        isPlantToxic: Boolean = false
    ): LiaValidationResult {
        val lang = normalizeLanguage(languageCode)
        val violations = mutableListOf<String>()

        val fullTextLower = buildString {
            append(raw.headline).append(' ')
            append(raw.message).append(' ')
            append(raw.followUpQuestion.orEmpty())
        }.lowercase(Locale.ROOT).replace(Regex("[’ʼ‘`´′]"), "'").replace(Regex("""\s+"""), " ")

        if (BLAME_AND_GUILT.claimedIn(fullTextLower)) {
            violations.add("BLAME_OR_GUILT")
        }
        if (CONSCIOUSNESS_AND_DEPENDENCY.claimedIn(fullTextLower)) {
            violations.add("CONSCIOUSNESS_OR_DEPENDENCY")
        }
        if (DOOM_OR_GUARANTEE.claimedIn(fullTextLower)) {
            violations.add("DOOM_OR_GUARANTEE")
        }

        // Language check: non-Cyrillic UI languages must not receive Cyrillic text
        if (lang in NON_CYRILLIC_LANGUAGES && CYRILLIC_REGEX.containsMatchIn(raw.message)) {
            violations.add("LANGUAGE_MISMATCH")
        }

        // Critical persona violations -> return safe localized fallback immediately
        if (violations.isNotEmpty() || raw.message.isBlank()) {
            return LiaValidationResult(
                response = buildFallbackResponse(lang, isPlantToxic),
                isFallback = true,
                violations = violations
            )
        }

        // Chemical safety sanitization via existing guardrail
        val wasChemicallySanitized = PlantSafetyGuardrail.containsUnsafeAdvice(listOf(raw.headline, raw.message))
        val sanitizedMessageText = if (wasChemicallySanitized) {
            localizedSafeCareFallback(lang)
        } else {
            raw.message
        }
        val sanitizedHeadline = if (wasChemicallySanitized) {
            localizedSafeHeadline(lang)
        } else {
            raw.headline.trim().take(MAX_HEADLINE_LENGTH)
        }

        val normalizedConfidence = raw.confidence.trim().uppercase(Locale.ROOT).let {
            if (it in ALLOWED_CONFIDENCE) it else "MEDIUM"
        }

        val resolvedEmotion = LiaEmotionResolver.resolve(
            modelSuggestedEmotion = raw.emotion,
            facts = facts.copy(confidence = normalizedConfidence)
        )

        val boundedMessage = boundAtSentence(sanitizedMessageText.trim(), MAX_MESSAGE_LENGTH)

        // Enforce at most one follow-up question
        val cleanFollowUp = raw.followUpQuestion
            ?.trim()
            ?.takeIf { it.isNotBlank() && '?' !in boundedMessage && '?' !in sanitizedHeadline }
            ?.let { q ->
                val firstQMark = q.indexOf('?')
                if (firstQMark >= 0) q.substring(0, firstQMark + 1) else q
            }
            ?.take(MAX_FOLLOW_UP_LENGTH)

        // Enforce at most one valid primary action
        val cleanAction = raw.primaryAction?.let { action ->
            val type = action.type.trim().uppercase(Locale.ROOT)
            if (type in ALLOWED_ACTION_TYPES && action.label.isNotBlank()) {
                action.copy(type = type, label = action.label.trim().take(48))
            } else {
                null
            }
        }

        // Enforce safety notice when plant is toxic or dangerous chemical was sanitized
        val safetyNotice = when {
            !raw.safetyNotice.isNullOrBlank() -> raw.safetyNotice.trim().take(240)
            isPlantToxic || wasChemicallySanitized -> localizedSafetyNotice(lang)
            else -> null
        }

        // An update can replace a single remaining step. New plans are checked separately.
        val cleanPlan = raw.recoveryPlanProposal?.takeIf { plan ->
            plan.steps.size in 1..6 && plan.steps.all { !it.description.isNullOrBlank() } &&
                // Доз Лія не знає: крок із дозою не пропонуємо взагалі.
                plan.steps.none { LiaDosageGuard.containsDose(it.description) } &&
                !LiaDosageGuard.containsDose(plan.title) && !LiaDosageGuard.containsDose(plan.reason)
        }?.let { plan ->
            plan.copy(
                title = plan.title.trim().take(80),
                reason = plan.reason.trim().take(200),
                durationDays = plan.durationDays.coerceIn(2, 30),
                steps = plan.steps.map { step ->
                    // Пояснення проходять ту саму перевірку безпеки, що й текст відповіді.
                    fun note(text: String?) = text?.trim()?.takeIf {
                        it.isNotBlank() && !PlantSafetyGuardrail.containsUnsafeAdvice(listOf(it)) && !LiaDosageGuard.containsDose(it)
                    }?.let { boundAtSentence(it, STEP_NOTE_MAX) }
                    step.copy(
                        description = step.description.trim().take(160),
                        dayOffset = step.dayOffset.coerceIn(0, 30),
                        why = note(step.why),
                        expected = note(step.expected),
                        reviewIf = note(step.reviewIf)
                    )
                }
            )
        }

        return LiaValidationResult(
            response = raw.copy(
                emotion = resolvedEmotion.name,
                headline = sanitizedHeadline,
                message = boundedMessage,
                confidence = normalizedConfidence,
                primaryAction = cleanAction,
                followUpQuestion = cleanFollowUp,
                recoveryPlanProposal = cleanPlan,
                recoveryPlanCompletionReason = raw.recoveryPlanCompletionReason
                    ?.trim()?.take(200)?.takeIf { it.isNotBlank() && raw.recoveryPlanProposal == null },
                safetyNotice = safetyNotice,
                memoryProposal = raw.memoryProposal
                    ?.takeUnless { wasChemicallySanitized }
                    ?.let { LiaMoment.acceptProposal(it.text) }
                    ?.let { LiaMemoryProposal(it) },
                cardCorrection = raw.cardCorrection
                    ?.takeUnless { wasChemicallySanitized }
                    ?.let { c ->
                        fun clean(v: String?) = v?.replace('<', ' ')?.replace('>', ' ')?.trim()?.take(60)?.takeIf { it.isNotBlank() }
                        LiaCardCorrection(clean(c.species), clean(c.name), clean(c.room))
                    }
                    ?.takeUnless { it.isEmpty() },
                dossier = raw.dossier
                    ?.takeUnless { wasChemicallySanitized }
                    ?.take(PlantDossier.MAX_OPS_PER_REPLY)
            ),
            isFallback = false,
            violations = emptyList()
        )
    }

    private const val STEP_NOTE_MAX = 140

    /** Скорочує по межі речення, а якщо її нема — по слову. */
    internal fun boundAtSentence(text: String, max: Int): String {
        if (text.length <= max) return text
        val head = text.take(max)
        val sentenceEnd = head.indexOfLast { it == '.' || it == '!' || it == '?' || it == '…' || it == '\n' }
        if (sentenceEnd >= max / 2) return head.take(sentenceEnd + 1).trimEnd()
        val shorter = text.take(max - 1)
        val space = shorter.lastIndexOf(' ')
        return (if (space > 0) shorter.take(space) else shorter).trimEnd() + "…"
    }

    fun buildFallbackResponse(languageCode: String, isPlantToxic: Boolean = false): LiaStructuredResponse {
        val lang = normalizeLanguage(languageCode)
        val (headline, message, actionLabel) = when (lang) {
            "uk" -> Triple(
                "Потрібно трохи більше даних",
                "Я поки не можу впевнено оцінити ситуацію. Перевір верхній шар ґрунту та зроби чітке фото листка. Якщо дитина, тварина чи хтось інший з'їв частину рослини, одразу телефонуй лікарю або ветеринару.",
                "Додати перевірку"
            )
            "de" -> Triple(
                "Etwas mehr Information nötig",
                "Ich kann die Situation noch nicht sicher einschätzen. Prüfe bitte die obere Erdschicht und mache ein klares Blattfoto. Hat ein Kind, ein Tier oder jemand anderes Pflanzenteile gegessen, ruf sofort eine Arzt- oder Tierarztpraxis an.",
                "Prüfung eintragen"
            )
            "es" -> Triple(
                "Necesito un poco más de información",
                "Aún no puedo evaluar la situación con certeza. Revisa la capa superior del sustrato y toma una foto clara de la hoja. Si un niño, un animal u otra persona ha comido parte de la planta, llama enseguida a un médico o veterinario.",
                "Añadir revisión"
            )
            "ru" -> Triple(
                "Нужно немного больше данных",
                "Я пока не могу уверенно оценить ситуацию. Проверь верхний слой грунта и сделай чёткое фото листа. Если ребёнок, животное или кто-то другой съел часть растения, сразу звони врачу или ветеринару.",
                "Добавить проверку"
            )
            else -> Triple(
                "A bit more detail needed",
                "I cannot assess the situation with certainty yet. Please check the top layer of soil and take a clear photo of the leaf. If a child, a pet or anyone else has eaten part of the plant, call a doctor or vet right away.",
                "Add check"
            )
        }
        return LiaStructuredResponse(
            emotion = LiaEmotion.UNCERTAIN.name,
            headline = headline,
            message = message,
            confidence = "LOW",
            primaryAction = LiaPrimaryAction(type = "ADD_CHECK", label = actionLabel),
            safetyNotice = if (isPlantToxic) localizedSafetyNotice(lang) else null
        )
    }

    fun localizedSafetyNotice(languageCode: String): String = when (normalizeLanguage(languageCode)) {
        "uk" -> "Обережно: рослина може бути токсичною для тварин і дітей. Не використовуй агресивні хімікати; за сумнівів порадься з фахівцем."
        "de" -> "Bitte Vorsicht: Die Pflanze kann für Haustiere und Kinder giftig sein. Keine aggressiven Chemikalien verwenden; im Zweifel Fachrat einholen."
        "es" -> "Precaución: la planta puede ser tóxica para mascotas y niños. Evita químicos agresivos y consulta a un especialista ante dudas."
        "ru" -> "Осторожно: растение может быть токсичным для животных и детей. Не используй агрессивные химикаты; при сомнениях обратись к специалисту."
        else -> "Please take care: this plant may be toxic to pets and children. Avoid harsh chemicals and consult a specialist when unsure."
    }

    private fun localizedSafeHeadline(languageCode: String): String = when (normalizeLanguage(languageCode)) {
        "uk" -> "Безпечний домашній догляд"
        "de" -> "Sichere Basispflege"
        "es" -> "Cuidado básico seguro"
        "ru" -> "Безопасный домашний уход"
        else -> "Safe home care"
    }

    internal fun localizedSafeCareFallback(languageCode: String): String = when (normalizeLanguage(languageCode)) {
        "uk" -> "Для безпеки не використовуй агресивні хімікати вдома. Ізолюй рослину, перевір ґрунт і за потреби порадься з фахівцем щодо безпечного засобу (дотримуйся інструкції виробника). Якщо дитина, тварина чи хтось інший з'їв частину рослини, одразу телефонуй лікарю або ветеринару."
        "de" -> "Verwende zu Hause bitte keine aggressiven Chemikalien. Isoliere die Pflanze, prüfe die Erde und frage bei Bedarf im Fachhandel nach einem sicheren Mittel (Herstellerhinweise beachten). Hat ein Kind, ein Tier oder jemand anderes Pflanzenteile gegessen, ruf sofort eine Arzt- oder Tierarztpraxis an."
        "es" -> "Por seguridad, evita químicos agresivos en casa. Aísla la planta, revisa el sustrato y consulta a un especialista si necesitas un producto adecuado siguiendo las indicaciones del fabricante. Si un niño, un animal u otra persona ha comido parte de la planta, llama enseguida a un médico o veterinario."
        "ru" -> "Для безопасности не используй агрессивные химикаты дома. Изолируй растение, проверь грунт и при необходимости обратись к специалисту (следуй инструкции производителя). Если ребёнок, животное или кто-то другой съел часть растения, сразу звони врачу или ветеринару."
        else -> "For safety, avoid harsh chemicals at home. Isolate the plant, check the soil, and consult a specialist if a targeted treatment is needed (always follow manufacturer instructions). If a child, a pet or anyone else has eaten part of the plant, call a doctor or vet right away."
    }

    fun normalizeLanguage(raw: String): String {
        val code = raw.trim().lowercase(Locale.ROOT).substringBefore('-').substringBefore('_')
        return if (code in setOf("uk", "en", "de", "es", "ru")) code else "en"
    }
}
