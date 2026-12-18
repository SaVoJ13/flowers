package com.flowers.app.domain.lia

import java.util.Locale

/**
 * Щоденник моментів (біблія, етап 4, §3): те, що людина попросила запам’ятати про рослину.
 * Тут лише правила тексту; без натискання людини нічого не записується.
 */
object LiaMoment {

    const val EVENT_TYPE = "MOMENT"
    const val MAX_TEXT_CHARS = 120

    /** Збережений момент блокує схожу пропозицію лише стільки часу: повторні події («ще один листок») знову пропонуються. */
    const val SAVED_REPEAT_WINDOW_MS = 14L * 24 * 60 * 60 * 1000

    private val whitespace = Regex("""\s+""")

    // Запобіжник на телефоні, а не повна перевірка: причина, діагноз і дані людей не записуються.
    // Імена людей так не розпізнати; тому людина бачить текст і сама вирішує, чи зберігати.
    private val causeOrDiagnosis = Regex(
        """тому що|(?:^|[ ,(])бо |причин|потому что|из-за|із-за|\bbecause\b|\bdue to\b|\bcause[ds]?\b|\bweil\b|ursache|\bporque\b|debido a|\bcausa\b|""" +
            """через (?:перелив|пересуш|перегрів|перезвол|переохолод|недолив|нестач|брак|надлиш|холод|спеку)|""" +
            """перелив|перелит|пересуш|overwater|underwater|überwässer|exceso de riego|""" +
            """діагноз|диагноз|diagnos|хвороб|болезн|disease|krankheit|enfermedad|інфекц|инфекц|infection|infektion|infecci|""" +
            """грибк|fung|pilzbefall|hongos|бактері|бактери|bacteri|bakteri|гниль|гниття|root rot|rotten|rotting|fäule|pudrici""",
        RegexOption.IGNORE_CASE
    )
    private val personalData = Regex(
        """[\w.+-]+@[\w-]+\.\w+|https?://|www\.|""" +
            """депрес|самотн|одинок|depress|lonely|einsam|deprimid|лікарн|больниц|hospital|krankenhaus|""" +
            """мені (?:сумно|погано|самотньо|тривожно)|мне (?:грустно|плохо|одиноко|тревожно)|\bi feel\b|ich fühle|me siento|""" +
            """подарув|подарунок|подарок|подарил|\bgift\b|geschenk|\bregal[óoé]|""" +
            """(?<![\p{L}])(?:мама|мами|маму|мамин\p{L}*|тато|тата|бабус\p{L}*|бабушк\p{L}*|дідус\p{L}*|дедушк\p{L}*)(?![\p{L}])|""" +
            """\b(?:mom|mum|mother|father|mutter|vater|oma|opa|madre|padre|abuel[ao])\b""",
        RegexOption.IGNORE_CASE
    )
    private val phoneCandidate = Regex("""\+?\d[\d ()-]{7,}\d""")
    private val crisis = Regex(
        """отру[їєю]|отрав|з['’]їв|з['’]їла|съел|проковт|проглот|ковтну|погриз|гризе|гриз лист|лизну|лизав|лизал|облиза|жував|жує|жевал|""" +
            """poison|swallow|\bate\b|\beaten\b|chew|licked|licking|bitten|nibbl|""" +
            """vergift|verschluck|gefressen|geknabbert|geleckt|gekaut|envenen|intoxic|trag[óo]|se comió|mordi|lami[óo]|mastic|mastiq""",
        RegexOption.IGNORE_CASE
    )

    /** Дати мають не більше восьми цифр, телефонні номери — дев’ять і більше. */
    private fun hasPhoneNumber(text: String): Boolean =
        phoneCandidate.findAll(text).any { match -> match.value.count(Char::isDigit) >= 9 }

    /** Прибирає переноси та зайві пробіли. Порожній або задовгий текст — `null`, без обрізання. */
    fun normalize(text: String?): String? {
        val clean = text?.replace(whitespace, " ")?.trim().orEmpty()
        return clean.takeIf { it.isNotEmpty() && it.length <= MAX_TEXT_CHARS }
    }

    /** Ключ для порівняння пропозицій: без регістру й зайвих пробілів. */
    fun sameKey(text: String?): String? = normalize(text)?.lowercase(Locale.ROOT)

    /** Текст, який запропонувала модель: суворіший, ніж те, що людина пише сама. */
    fun acceptProposal(text: String?): String? = normalize(text)?.takeUnless {
        '<' in it || '>' in it || causeOrDiagnosis.containsMatchIn(it) || personalData.containsMatchIn(it) || hasPhoneNumber(it)
    }

    fun containsPersonalData(text: String): Boolean = personalData.containsMatchIn(text) || hasPhoneNumber(text)

    /** У кризовій репліці людини пропозиції запису немає. */
    fun isCrisis(userText: String): Boolean = crisis.containsMatchIn(userText.lowercase(Locale.ROOT))

    private val wordRegex = Regex("""[\p{L}]{4,}""")
    private fun stems(text: String): Set<String> =
        wordRegex.findAll(text.lowercase(Locale.ROOT)).map { it.value.take(5) }.toSet()

    /**
     * Той самий факт іншими словами: збігається щонайменше половина основ слів коротшого тексту,
     * але не менше двох, якщо в обох їх стільки є («Новий листок» ≈ «Розгорнувся новий листок»,
     * але «Новий листок» ≠ «Пожовк листок»).
     */
    fun sameFact(a: String?, b: String?): Boolean {
        val ka = sameKey(a) ?: return false
        val kb = sameKey(b) ?: return false
        if (ka == kb) return true
        val sa = stems(ka)
        val sb = stems(kb)
        val smaller = minOf(sa.size, sb.size)
        if (smaller == 0) return false
        val need = maxOf((smaller + 1) / 2, minOf(2, smaller))
        return sa.count { it in sb } >= need
    }

    /** Спершу записи, що збігаються зі словами запитання, далі — найсвіжіші. */
    fun <T> mostRelevant(items: List<T>, question: String, limit: Int, text: (T) -> String, time: (T) -> Long): List<T> {
        val asked = stems(question)
        return items.sortedWith(
            compareByDescending<T> { item -> stems(text(item)).count { it in asked } }.thenByDescending { time(it) }
        ).take(limit)
    }
}
