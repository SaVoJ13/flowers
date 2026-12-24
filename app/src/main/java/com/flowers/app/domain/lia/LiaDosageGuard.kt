package com.flowers.app.domain.lia

/**
 * Лія не знає перевірених доз, тому в кроках плану їх не буває: добриво чи засіб — за інструкцією на упаковці.
 *
 * Правило: маса, ложки, краплі й таблетки з числом чи числівником — завжди доза. Решту (об'єм, відсоток, пропорція,
 * «пів дози», ложка без числа) перевіряємо лише в короткій частині речення (до коми, крапки, двокрапки), де є слово
 * про добриво/засіб або дієслово «додай/розведи/mix/add». Об'єм води («полийте 200 мл теплої води»), горщик «2 л»
 * та вологість «60%» дозою не вважаються. Фільтр — друга лінія; головний захист — правило в запиті Лії.
 */
object LiaDosageGuard {
    private val number = """(?:\d+(?:[.,]\d+)?|[½¼¾⅓⅔]|\d+\s*/\s*\d+)"""
    private val numWord = """(?:один|одну|одна|одне|два|дві|три|чотири|пів|півтори|одін|две|пять|пять|полтора|пол|""" +
        """one|two|three|four|five|half|an?|ein\p{L}*|zwei|drei|halbe\p{L}*|un|una|dos|tres|media|medio|cada)"""
    private val spoonDropTablet =
        """(?:крап\p{L}*|капел\p{L}*|капл\p{L}*|drops?|tropfen|gotas?|""" +
            """ложк\p{L}*|ложечк\p{L}*|чайн\p{L}*|столов\p{L}*|десертн\p{L}*|ст\.?\s*л\.?|ч\.?\s*л\.?|ст\.?\s*ложк\p{L}*|ч\.?\s*ложк\p{L}*|""" +
            """spoons?|teaspoons?|tablespoons?|tsp|tbsp|löffel\p{L}*|teelöffel\p{L}*|esslöffel\p{L}*|(?-i:EL|TL)|cucharad\p{L}*|cucharitas?|""" +
            """таблет\p{L}*|tablets?|tabletten?|pastillas?|гранул\p{L}*|капсул\p{L}*|capsules?|пакетик\p{L}*|sachets?|ковпач\p{L}*|колпач\p{L}*|cap\b|caps\b)"""
    private val mass = """(?:мг|mg|кг|kg|г|гр|g|oz|грам\p{L}*|gram\p{L}*|gramo\p{L}*|мілігр\p{L}*|миллигр\p{L}*)"""
    private val end = """(?![\p{L}\p{N}_])"""

    /** Число (цифрою чи словом) + маса/ложка/крапля/таблетка — завжди доза. */
    private val always = Regex(
        """(?:$number\s*(?:$mass|$spoonDropTablet)$end)|(?:(?<![\p{L}])$numWord\s+(?:\p{L}+\s+)?$spoonDropTablet$end)""",
        RegexOption.IGNORE_CASE
    )
    /** Ложка/крапля/таблетка без числа — доза лише там, де є речовина чи дієслово дозування. */
    private val bareUnit = Regex("""(?<![\p{L}])$spoonDropTablet$end""", RegexOption.IGNORE_CASE)

    private val volume = Regex(
        """$number\s*(?:мл|ml|мілілітр\p{L}*|миллилитр\p{L}*|milliliter\p{L}*|millilitre\p{L}*|mililitro\p{L}*|""" +
            """л|l|літр\p{L}*|литр\p{L}*|liter\p{L}*|litre\p{L}*|litro\p{L}*|gal\p{L}*|галон\p{L}*)$end""" +
            """(?!\s+(?:(?:of|von|de|з|із)\s+)?(?:\p{L}+\s+)?(?:вод\p{L}*|water|wasser|agua))""",
        RegexOption.IGNORE_CASE
    )
    /** «5 мл на літр / на склянку / to 1 liter / per gallon»: розведення — завжди доза. */
    private val perLiter = Regex(
        """(?:мл|ml|мілілітр\p{L}*|миллилитр\p{L}*|milliliter\p{L}*|millilitre\p{L}*|mililitro\p{L}*|г|g)\s*""" +
            """(?:на|у|в|per|pro|por|auf|in|en|to|до|/)\s*(?:cada\s+)?(?:(?:\d+|один|одну|a|an|one|einen|ein|un|una|1)\s*)?""" +
            """(?:л|l|літр\p{L}*|литр\p{L}*|liter\p{L}*|litre\p{L}*|litro\p{L}*|gallon\p{L}*|galon\p{L}*|галон\p{L}*|склянк\p{L}*|стакан\p{L}*|glass\p{L}*|vaso\p{L}*)$end""",
        RegexOption.IGNORE_CASE
    )
    private val percent = Regex("""\d+(?:[.,]\d+)?\s*%""")
    private val ratio = Regex(
        """(?<![\d:])[1-9]\d{0,1}\s*:\s*[1-9]\d{0,2}(?![\d:])|""" +
            """(?<!\d)\d{1,2}\s+(?:до|to|zu)\s+\d{1,2}(?!\s*(?:дн|day|tag|хв|тиж|week|woche|годин|hour))|""" +
            """\d+\s*(?:част\p{L}*|parts?|teile?|partes?)""",
        RegexOption.IGNORE_CASE
    )
    private val halfStrength = Regex(
        """(?:пів|половин|half|halbe|mitad|чверт|quarter|1/2|¼|½)\p{L}*\s+(?:\p{L}+\s+){0,2}(?:доз|dose|strength|dosis|dosierung|концентрац)""",
        RegexOption.IGNORE_CASE
    )
    private val humidity = Regex("""(?:вологіст|влажност|humidity|feuchtigkeit|humedad)\p{L}*[^\d]{0,15}\d+\s*%""", RegexOption.IGNORE_CASE)

    private val substance = Regex(
        """добрив|підживл|підживк|удобрен|подкорм|засоб|засіб|средств|препарат|розчин|раствор|концентрат|стимулятор|регулятор|""" +
            """фунгіц|фунгиц|інсектиц|инсектиц|акарицид|пероксид|перекис|марганц|купорос|фітоспорин|мідн|""" +
            """fertili[sz]|plant food|feed\b|concentrate|fungicid|insecticid|pesticid|peroxide|stimulant|dünger|düngemittel|düngen|pflanzennahrung|""" +
            """abono|fertiliz|producto|concentrado|fungicida|insecticida|neem""",
        RegexOption.IGNORE_CASE
    )
    private val dosingVerb = Regex(
        """(?<![\p{L}])(?:розвед|розмішай|змішай|додай|додає|дайте|дай\b|використ|разведи|размеш|смеш|добав|""" +
            """dilute|mix|add|apply|use|dissolve|verdünn|misch|gib|zugeb|füge|diluy|mezcl|añad|agrega|aplic)""",
        RegexOption.IGNORE_CASE
    )
    private val negated = Regex(
        """(?<![\p{L}])(?:без|не|ні|жодн\p{L}*|нет|no|not|never|without|ohne|nicht|kein\p{L}*|sin|nie)\s+(?:\p{L}+\s+)?\p{L}+|n't\s+\p{L}+""",
        RegexOption.IGNORE_CASE
    )
    private val clauseSplit = Regex("""(?<!\d)[,;:.]|[,;:.](?!\d)|[!?\n—]+""")

    fun containsDose(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        if (always.containsMatchIn(text) || perLiter.containsMatchIn(text)) return true
        return text.split(clauseSplit).any { raw ->
            val clause = negated.replace(humidity.replace(raw, " "), " ")
            val gated = substance.containsMatchIn(clause) || dosingVerb.containsMatchIn(clause)
            gated && (
                volume.containsMatchIn(clause) || percent.containsMatchIn(clause) || ratio.containsMatchIn(clause) ||
                    halfStrength.containsMatchIn(clause) || bareUnit.containsMatchIn(clause)
                )
        }
    }
}
