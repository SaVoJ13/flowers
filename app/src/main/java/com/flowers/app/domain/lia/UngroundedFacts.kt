package com.flowers.app.domain.lia

/**
 * Перевірка вигадок: розміри (см/мм/м), названі у відповіді, мають бути в даних, які ми надіслали моделі
 * (картка, журнал, розмова). Інакше Лія могла вигадати «висота 1–2 см» (дітка, 1.0.30).
 */
object UngroundedFacts {
    // Число або діапазон («2–3 см») з одиницею.
    private val MEASURE = Regex("""(?:(\d+(?:[.,]\d+)?)\s*[-–—]\s*)?(\d+(?:[.,]\d+)?)\s*(см|мм|cm|mm)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val NUMBER = Regex("""\d+(?:[.,]\d+)?""")

    private fun norm(n: String) = n.replace(',', '.').trimEnd('0').trimEnd('.').ifEmpty { "0" }

    /** Розміри з відповіді, чиїх чисел немає в [context]. */
    fun find(reply: String, context: String): List<String> {
        val known = NUMBER.findAll(context).map { norm(it.value) }.toSet()
        return MEASURE.findAll(reply)
            .filter { m -> numbersOf(m).any { it !in known } }
            .map { it.value.trim() }
            .distinct()
            .toList()
    }

    private fun numbersOf(m: MatchResult) = listOf(m.groupValues[1], m.groupValues[2]).filter { it.isNotEmpty() }.map(::norm)

    private fun unit(raw: String) = if (raw.lowercase().let { it == "мм" || it == "mm" }) "мм" else "см"

    private fun measures(text: String): Set<String> =
        MEASURE.findAll(text).flatMap { m -> numbersOf(m).map { "$it ${unit(m.groupValues[3])}" } }.toSet()

    /** Значення з прибраних людиною фактів, яких уже немає в чинному досьє. */
    fun superseded(removedFacts: List<String>, currentFacts: List<String>): Set<String> =
        removedFacts.flatMap { measures(it) }.toSet() - currentFacts.flatMap { measures(it) }.toSet()

    fun obsoleteIn(text: String, obsolete: Set<String>): List<String> =
        MEASURE.findAll(text)
            .filter { m -> numbersOf(m).any { "$it ${unit(m.groupValues[3])}" in obsolete } }
            .map { it.value.trim() }.distinct().toList()

    /** Прибирає застарілі значення зі старої розмови, щоб модель їх не повторювала. */
    fun mask(text: String, obsolete: Set<String>): String = if (obsolete.isEmpty()) text else
        MEASURE.replace(text) { m ->
            if (numbersOf(m).any { "$it ${unit(m.groupValues[3])}" in obsolete }) "[застаріле значення]" else m.value
        }

    fun correctionNote(found: List<String>): String =
        "\n\n[Перевірка] У попередній відповіді є розміри, яких немає в даних про рослину: ${found.joinToString(", ")}. " +
            "Перепиши відповідь: не називай розмірів рослини, яких людина не казала й яких немає в картці чи журналі; " +
            "загальні норми для виду познач словами «загалом для цього виду»."
}
