package com.flowers.app.domain.lia

/** Налаштування стилю відповідей: вмикаються лише після прямого прохання людини і її згоди. */
data class LiaStyle(val shortAnswers: Boolean = false, val noJokes: Boolean = false) {
    /** Правила для інструкції моделі; порожньо, коли людина нічого не просила. */
    fun rules(): String = buildString {
        if (shortAnswers) append("\nСтиль за проханням людини: відповідай коротко, до 2–3 речень, без вступів. Докладніше лише коли людина прямо просить пояснити.")
        // Стиль не скорочує безпеку: попередження про отруєння, дітей, тварин і лікаря — завжди повністю.
        if (shortAnswers || noJokes) append("\nПравила безпеки, ознаки отруєння та звернення до лікаря чи ветеринара подавай завжди повністю, незалежно від стилю.")
        if (noJokes) append("\nСтиль за проханням людини: без жартів, іронії та гумору; спокійний тон.")
    }
}

enum class LiaStyleRequest { SHORTER, NO_JOKES, STOP_REMINDERS }

object LiaPersonalization {
    private const val start = """(?<![\p{L}\p{N}_])"""
    private const val end = """(?![\p{L}\p{N}_])"""

    private val shorter = Regex(
        start + """(?:відповідай\s+(?:коротше|стисліше|коротко)|коротше\s+відповідай|покороче|можна\s+коротше|коротше,?\s+будь\s+ласка|будь\s+ласка,?\s+коротше|пиши\s+коротше|говори\s+коротше|менше\s+тексту|""" +
            """отвечай\s+(?:короче|кратко|покороче)|короче\s+отвечай|пиши\s+короче|""" +
            """(?:answer|reply|respond|write)\s+(?:more\s+)?(?:shorter|briefly|short)|be\s+(?:more\s+)?brief|keep\s+(?:your\s+)?(?:answers|replies)\s+short|shorter\s+answers|shorter,?\s+please|""" +
            """antworte\s+kürzer|fasse?\s+dich\s+kurz|kürzere\s+antworten|""" +
            """responde\s+(?:más\s+)?(?:corto|breve)|respuestas\s+más\s+(?:cortas|breves)|sé\s+breve)""" + end,
        RegexOption.IGNORE_CASE
    )
    private val noJokes = Regex(
        start + """(?:без\s+жартів|не\s+жартуй|досить\s+жартів|досить\s+жартувати|без\s+гумору|без\s+шуток|не\s+шути|хватит\s+шуток|""" +
            """no\s+jokes|don['’]?t\s+joke|stop\s+joking|no\s+humou?r|""" +
            """keine\s+witze|ohne\s+witze|mach\s+keine\s+witze|""" +
            """sin\s+bromas|no\s+bromees|nada\s+de\s+bromas)""" + end,
        RegexOption.IGNORE_CASE
    )
    private val stopReminders = Regex(
        start + """(?:не\s+нагадуй|більше\s+не\s+нагадуй|перестань\s+нагадувати|не\s+треба\s+нагадувати|""" +
            """не\s+напоминай|больше\s+не\s+напоминай|перестань\s+напоминать|""" +
            """don['’]?t\s+remind\s+me|stop\s+reminding|no\s+more\s+reminders|""" +
            """(?<!ich\s)erinnere\s+mich\s+nicht|keine\s+erinnerungen\s+mehr|""" +
            """no\s+me\s+recuerdes|deja\s+de\s+recordarme)""" + end,
        RegexOption.IGNORE_CASE
    )
    private val negated = Regex(start + """(?:не|don['’]?t|do\s+not|nicht|no)\s+$""", RegexOption.IGNORE_CASE)

    /** Лише пряме прохання людини; «не відповідай коротше» прохання не є. */
    fun detect(userText: String): LiaStyleRequest? {
        fun hit(regex: Regex): Boolean = regex.findAll(userText).any { match ->
            !negated.containsMatchIn(userText.substring(maxOf(0, match.range.first - 8), match.range.first))
        }
        return when {
            hit(stopReminders) -> LiaStyleRequest.STOP_REMINDERS
            hit(noJokes) -> LiaStyleRequest.NO_JOKES
            hit(shorter) -> LiaStyleRequest.SHORTER
            else -> null
        }
    }
}
