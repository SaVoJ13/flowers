package com.flowers.app.domain.lia

import com.flowers.app.domain.PlantChatContextBuilder

internal object LiaPlanCompletion {
    /** Запис журналу про завершений план: лише факти з плану, без запиту до ШІ. */
    const val EVENT_TYPE = "PLAN_SUMMARY"
    private const val MAX_SUMMARY_CHARS = 600

    private const val wordStart = """(?<![\p{L}\p{N}_])"""
    private const val wordEnd = """(?![\p{L}\p{N}_])"""

    private val finishPlan = Regex(
        """(?:заверш\p{L}*|закінч\p{L}*|законч\p{L}*|finish|close|end|complete|abschließ\p{L}*|beend\p{L}*|cerrar|terminar|finalizar)${wordEnd}[^.!?\n]{0,40}${wordStart}(?:план\p{L}*|plan)${wordEnd}|${wordStart}(?:план\p{L}*|plan)${wordEnd}[^.!?\n]{0,40}${wordStart}(?:заверш\p{L}*|закінч\p{L}*|законч\p{L}*|finished|completed|abschließen|beenden|cerrar|terminar|finalizar)${wordEnd}""",
        RegexOption.IGNORE_CASE
    )
    private val request = Regex(
        """(?:^|[.!?]\s*)(?:так[, ]+)?(?:завершуй|завершімо|заверши|закінчімо|finish|close|end)${wordEnd}|(?:пропонуй|згод\p{L}*|давай|хочу|прошу|please|agree to|want to|propose to|confirm|bitte|quiero|por favor)${wordEnd}""",
        RegexOption.IGNORE_CASE
    )
    private val modelOffer = Regex(
        """пропону\p{L}*|предлага\p{L}*|підтвердж\p{L}*|подтверж\p{L}*|завершуємо|завершим${wordEnd}|suggest|recommend|shall we|would you like|confirm|vorschlag|bestätig\p{L}*|propongo|confirm\p{L}*""",
        RegexOption.IGNORE_CASE
    )
    private val negatedFinish = Regex(
        """(?:${wordStart}не${wordEnd}|${wordStart}not${wordEnd}|${wordStart}never${wordEnd}|${wordStart}statt${wordEnd}|${wordStart}nicht${wordEnd}|${wordStart}no${wordEnd})\s+(?:заверш\p{L}*|закінч\p{L}*|законч\p{L}*|finish|close|end|complete|abschließ\p{L}*|beend\p{L}*|cerr\p{L}*|termin\p{L}*|finaliz\p{L}*)${wordEnd}""",
        RegexOption.IGNORE_CASE
    )
    private val completionAlreadyClaimed = Regex(
        """(?:план\s+(?:вже\s+|уже\s+)?(?:завершено|завершений|завершён)|(?:завершил[аи]?|finished|completed|closed)\s+(?:(?:the|our|цей|наш)\s+)?(?:recovery\s+)?(?:план|plan)|(?:план|plan)\s+(?:is|was)\s+(?:now\s+|already\s+)?(?:finished|complete[d]?|closed))${wordEnd}""",
        RegexOption.IGNORE_CASE
    )

    fun shouldOffer(userMessage: String, reply: LiaStructuredResponse): Boolean {
        if (negatedFinish.containsMatchIn(userMessage)) return false
        if (!reply.recoveryPlanCompletionReason.isNullOrBlank() ||
            (finishPlan.containsMatchIn(userMessage) && request.containsMatchIn(userMessage))
        ) return true

        val answer = listOf(reply.headline, reply.message, reply.followUpQuestion.orEmpty()).joinToString(" ")
        if (negatedFinish.containsMatchIn(answer)) return false
        return completionAlreadyClaimed.containsMatchIn(answer) ||
            (finishPlan.containsMatchIn(answer) && modelOffer.containsMatchIn(answer))
    }

    fun completedDescriptions(plan: RecoveryPlan): List<String> = plan.steps
        .filter { it.status == RecoveryStepStatus.COMPLETED }
        .mapNotNull { it.description.takeUnless { description -> description.isNullOrBlank() }?.trim() }

    fun summary(plan: RecoveryPlan, language: String): String {
        val labels = when (PlantChatContextBuilder.normalizeLanguageCode(language)) {
            "en" -> Triple("Done", "Not done", "no steps marked")
            "de" -> Triple("Erledigt", "Nicht erledigt", "keine Schritte markiert")
            "es" -> Triple("Hecho", "Sin hacer", "ningún paso marcado")
            "ru" -> Triple("Сделано", "Не сделано", "шаги не отмечены")
            else -> Triple("Зроблено", "Не зроблено", "кроки не позначені")
        }
        fun list(steps: List<RecoveryStep>) = steps.joinToString("; ") { it.description.trim().trimEnd('.') }
        val done = plan.steps.filter { it.status == RecoveryStepStatus.COMPLETED }
        val rest = plan.steps - done.toSet()
        val parts = listOfNotNull(
            plan.title.trim().trimEnd('.'),
            if (done.isEmpty()) labels.third else "${labels.first}: ${list(done)}",
            rest.takeIf { done.isNotEmpty() && it.isNotEmpty() }?.let { "${labels.second}: ${list(it)}" }
        )
        return parts.joinToString(". ").take(MAX_SUMMARY_CHARS)
    }

    fun message(plan: RecoveryPlan, language: String): String {
        val labels = when (PlantChatContextBuilder.normalizeLanguageCode(language)) {
            "en" -> Triple("Here’s what you marked complete:", "No steps are marked complete yet.", "Would you like to finish this plan?")
            "de" -> Triple("Diese Schritte hast du als erledigt markiert:", "Noch kein Schritt ist als erledigt markiert.", "Möchtest du den Plan beenden?")
            "es" -> Triple("Estos son los pasos que marcaste como completados:", "Aún no has marcado ningún paso como completado.", "¿Quieres finalizar el plan?")
            "ru" -> Triple("Вот что отмечено как выполненное:", "В плане пока нет выполненных шагов.", "Завершим план?")
            else -> Triple("Ось що в картці позначено як виконане:", "У картці ще немає кроків, позначених як виконані.", "Завершуємо план?")
        }
        val completed = completedDescriptions(plan)
        val summary = if (completed.isEmpty()) labels.second else
            completed.joinToString("\n", prefix = "${labels.first}\n") { "• $it" }
        return "$summary\n\n${labels.third}"
    }
}
