package com.flowers.app.domain.lia

/**
 * Лія не знає перевірених доз, тому в кроках плану їх не буває: добриво чи засіб — за інструкцією на упаковці.
 * Маса, ложки, краплі й таблетки — завжди доза. Об'єм, відсоток і розведення — доза лише поруч зі словом про речовину,
 * тож «полийте 200 мл теплої води» чи «горщик 2 л» пропускаються.
 */
object LiaDosageGuard {
    private val number = """(?:\d+(?:[.,]\d+)?|[½¼¾⅓⅔]|\d+\s*/\s*\d+)"""
    private val always = Regex(
        number + """\s*(?:""" +
            """мг|mg|кг|kg|г|гр|g|грам\p{L}*|gram\p{L}*|gramo\p{L}*|мілігр\p{L}*|миллигр\p{L}*|""" +
            """крап\p{L}*|капел\p{L}*|капл\p{L}*|drops?|tropfen|gotas?|""" +
            """ложк\p{L}*|ложечк\p{L}*|чайн\p{L}*|столов\p{L}*|десертн\p{L}*|ст\.?\s*л\.?|ч\.?\s*л\.?|ст\.?\s*ложк\p{L}*|ч\.?\s*ложк\p{L}*|""" +
            """spoons?|teaspoons?|tablespoons?|tsp|tbsp|löffel|teelöffel|esslöffel|el|tl|cucharad\p{L}*|cucharitas?|""" +
            """таблет\p{L}*|tablets?|tabletten?|pastillas?|гранул\p{L}*|капсул\p{L}*|capsules?|пакетик\p{L}*|sachets?""" +
            """)(?![\p{L}\p{N}_])""",
        RegexOption.IGNORE_CASE
    )
    private val volume = Regex(
        number + """\s*(?:мл|ml|мілілітр\p{L}*|милилитр\p{L}*|milliliter\p{L}*|millilitre\p{L}*|mililitro\p{L}*|""" +
            """л|l|літр\p{L}*|литр\p{L}*|liter\p{L}*|litre\p{L}*|litro\p{L}*)(?![\p{L}\p{N}_])""",
        RegexOption.IGNORE_CASE
    )
    /** «5 мл на літр», «2 ml per liter»: розведення — завжди доза. */
    private val perLiter = Regex(
        """(?:мл|ml|г|g)\s*(?:на|per|pro|por|/)\s*(?:\d+\s*)?(?:л|l|літр\p{L}*|литр\p{L}*|liter\p{L}*|litre\p{L}*|litro\p{L}*)(?![\p{L}\p{N}_])""",
        RegexOption.IGNORE_CASE
    )
    private val percentOrRatio = Regex("""\d+(?:[.,]\d+)?\s*%|(?<!\d)\d{1,3}\s*[:/]\s*\d{1,3}(?!\d)""")
    private val substance = Regex(
        """добрив|підживл|підживк|удобрен|подкорм|засіб|средств|препарат|розчин|раствор|концентрат|стимулятор|регулятор|""" +
            """фунгіц|фунгиц|інсектиц|инсектиц|акарицид|пероксид|перекис|марганц|купорос|фітоспорин|мідн|""" +
            """fertili[sz]|feed\b|solution|concentrate|fungicid|insecticid|pesticid|peroxide|stimulant|dünger|düngen|lösung|""" +
            """abono|fertiliz|solución|concentrado|fungicida|insecticida""",
        RegexOption.IGNORE_CASE
    )

    fun containsDose(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        if (always.containsMatchIn(text) || perLiter.containsMatchIn(text)) return true
        val hasSubstance = substance.containsMatchIn(text)
        return hasSubstance && (volume.containsMatchIn(text) || percentOrRatio.containsMatchIn(text))
    }
}
