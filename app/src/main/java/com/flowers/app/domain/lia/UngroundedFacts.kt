package com.flowers.app.domain.lia

/**
 * Перевірка вигадок: розміри (см/мм/м), названі у відповіді, мають бути в даних, які ми надіслали моделі
 * (картка, журнал, розмова). Інакше Лія могла вигадати «висота 1–2 см» (дітка, 1.0.30).
 */
object UngroundedFacts {
    private val MEASURE = Regex("""(\d+(?:[.,]\d+)?)\s*(?:см|мм|cm|mm)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val NUMBER = Regex("""\d+(?:[.,]\d+)?""")

    private fun norm(n: String) = n.replace(',', '.').trimEnd('0').trimEnd('.').ifEmpty { "0" }

    /** Розміри з відповіді, чиїх чисел немає в [context]. */
    fun find(reply: String, context: String): List<String> {
        val known = NUMBER.findAll(context).map { norm(it.value) }.toSet()
        return MEASURE.findAll(reply)
            .filter { norm(it.groupValues[1]) !in known }
            .map { it.value.trim() }
            .distinct()
            .toList()
    }

    fun correctionNote(found: List<String>): String =
        "\n\n[Перевірка] У попередній відповіді є розміри, яких немає в даних про рослину: ${found.joinToString(", ")}. " +
            "Перепиши відповідь: не називай розмірів рослини, яких людина не казала й яких немає в картці чи журналі; " +
            "загальні норми для виду познач словами «загалом для цього виду»."
}
