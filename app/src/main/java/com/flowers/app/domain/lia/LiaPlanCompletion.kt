package com.flowers.app.domain.lia

import com.flowers.app.domain.PlantChatContextBuilder

internal object LiaPlanCompletion {
    private val finishPlan = Regex(
        """(?U)(?:заверш\p{L}*|закінч\p{L}*|законч\p{L}*|finish|close|end|complete|abschließ\p{L}*|beend\p{L}*|cerrar|terminar|finalizar)\b[^.!?\n]{0,40}\b(?:план\p{L}*|plan)\b|\b(?:план\p{L}*|plan)\b[^.!?\n]{0,40}\b(?:заверш\p{L}*|закінч\p{L}*|законч\p{L}*|finished|completed|abschließen|beenden|cerrar|terminar|finalizar)\b""",
        RegexOption.IGNORE_CASE
    )
    private val request = Regex(
        """(?U)(?:^|[.!?]\s*)(?:так[, ]+)?(?:завершуй|завершімо|заверши|закінчімо|finish|close|end)\b|(?:пропонуй|згод\p{L}*|давай|хочу|прошу|please|agree to|want to|propose to|confirm|bitte|quiero|por favor)\b""",
        RegexOption.IGNORE_CASE
    )
    private val modelOffer = Regex(
        """(?U)пропону\p{L}*|предлага\p{L}*|підтвердж\p{L}*|подтверж\p{L}*|завершуємо|завершим\b|suggest|recommend|shall we|would you like|confirm|vorschlag|bestätig\p{L}*|propongo|confirm\p{L}*""",
        RegexOption.IGNORE_CASE
    )
    private val negatedFinish = Regex(
        """(?U)(?:\bне\b|\bnot\b|\bnever\b|\bstatt\b|\bnicht\b|\bno\b)\s+(?:заверш\p{L}*|закінч\p{L}*|законч\p{L}*|finish|close|end|complete|abschließ\p{L}*|beend\p{L}*|cerr\p{L}*|termin\p{L}*|finaliz\p{L}*)\b""",
        RegexOption.IGNORE_CASE
    )
    private val completionAlreadyClaimed = Regex(
        """(?U)(?:план\s+(?:вже\s+|уже\s+)?(?:завершено|завершений|завершён)|(?:завершил[аи]?|завершил[аи]|завершили|завершила|finished|completed|closed)\s+(?:(?:the|our|цей|наш)\s+)?(?:recovery\s+)?(?:план|plan)|(?:план|plan)\s+(?:is|was)\s+(?:now\s+|already\s+)?(?:finished|complete[d]?|closed))\b""",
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

    fun message(plan: RecoveryPlan, language: String): String {
        val labels = when (PlantChatContextBuilder.normalizeLanguageCode(language)) {
            "en" -> Triple("Here’s what you marked complete:", "No steps are marked complete yet.", "Would you like to finish this plan?")
            "de" -> Triple("Diese Schritte hast du als erledigt markiert:", "Noch kein Schritt ist als erledigt markiert.", "Möchtest du den Plan beenden?")
            "es" -> Triple("Estos son los pasos que marcaste como completados:", "Aún no has marcado ningún paso como completado.", "¿Quieres finalizar el plan?")
            "ru" -> Triple("Вот что отмечено как выполненное:", "В плане пока нет выполненных шагов.", "Завершим план?")
            else -> Triple("Ось що ти позначив у картці як виконане:", "У картці ще немає кроків, позначених як виконані.", "Завершуємо план?")
        }
        val completed = completedDescriptions(plan)
        val summary = if (completed.isEmpty()) labels.second else
            completed.joinToString("\n", prefix = "${labels.first}\n") { "• $it" }
        return "$summary\n\n${labels.third}"
    }
}
