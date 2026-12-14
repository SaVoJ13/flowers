package com.flowers.app.domain.lia

import java.util.Locale

/**
 * Щоденник моментів (біблія, етап 4, §3): те, що людина попросила запам’ятати про рослину.
 * Тут лише правила тексту; без натискання людини нічого не записується.
 */
object LiaMoment {

    const val EVENT_TYPE = "MOMENT"
    const val MAX_TEXT_CHARS = 120

    private val whitespace = Regex("""\s+""")

    // Запобіжник на телефоні, а не повна перевірка: причина, діагноз і дані людей не записуються.
    private val causeOrDiagnosis = Regex(
        """через (?:пере|недо|брак|надлиш)|тому що|бо перелив|із-за|из-за|потому что|\bbecause\b|\bdue to\b|\bweil\b|\bporque\b|debido a|""" +
            """діагноз|диагноз|diagnos|хвороб|болезн|disease|krankheit|enfermedad|інфекц|инфекц|infection|infektion|infecci|""" +
            """грибк|fung|pilzbefall|hongos|бактері|бактери|bacteri|bakteri|гниль|гниття|\brot\b|fäule|pudrici""",
        RegexOption.IGNORE_CASE
    )
    private val personalData = Regex(
        """[\w.+-]+@[\w-]+\.\w+|https?://|www\.|\+?\d[\d ()-]{7,}\d|""" +
            """депрес|самотн|одинок|depress|lonely|einsam|deprimid|лікарн|больниц|hospital|krankenhaus""",
        RegexOption.IGNORE_CASE
    )
    private val crisis = Regex(
        """отру[їєю]|отрав|з['’]їв|з['’]їла|съел|проковт|проглот|poison|swallow|\bate\b|\beaten\b|vergift|verschluck|gefressen|envenen|intoxic|trag[óo]|se comió""",
        RegexOption.IGNORE_CASE
    )

    /** Прибирає переноси та зайві пробіли. Порожній або задовгий текст — `null`, без обрізання. */
    fun normalize(text: String?): String? {
        val clean = text?.replace(whitespace, " ")?.trim().orEmpty()
        return clean.takeIf { it.isNotEmpty() && it.length <= MAX_TEXT_CHARS }
    }

    /** Текст, який запропонувала модель: суворіший, ніж те, що людина пише сама. */
    fun acceptProposal(text: String?): String? = normalize(text)?.takeUnless {
        '<' in it || '>' in it || causeOrDiagnosis.containsMatchIn(it) || personalData.containsMatchIn(it)
    }

    /** У кризовій репліці людини пропозиції запису немає. */
    fun isCrisis(userText: String): Boolean = crisis.containsMatchIn(userText.lowercase(Locale.ROOT))

    private val wordRegex = Regex("""[\p{L}]{4,}""")
    private fun stems(text: String): Set<String> =
        wordRegex.findAll(text.lowercase(Locale.ROOT)).map { it.value.take(5) }.toSet()

    /** Спершу записи, що збігаються зі словами запитання, далі — найсвіжіші. */
    fun <T> mostRelevant(items: List<T>, question: String, limit: Int, text: (T) -> String, time: (T) -> Long): List<T> {
        val asked = stems(question)
        return items.sortedWith(
            compareByDescending<T> { item -> stems(text(item)).count { it in asked } }.thenByDescending { time(it) }
        ).take(limit)
    }
}
