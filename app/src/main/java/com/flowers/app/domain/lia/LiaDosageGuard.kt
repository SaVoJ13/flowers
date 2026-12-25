package com.flowers.app.domain.lia

/**
 * Лія не знає перевірених доз, тому в кроках плану їх не буває: добриво чи засіб — за інструкцією на упаковці.
 *
 * Правило. Завжди доза: маса, ложка, таблетка, ковпачок з числом чи числівником; «5 мл на літр»; «пів дози».
 * Решта — лише в короткій частині речення (до коми, крапки), де є слово про добриво/засіб або дієслово дозування:
 * об'єм не-води, відсоток, пропорція, частини, «вдвічі слабше», краплі й ложка без числа.
 * Вода («полийте 200 мл теплої води»), горщик «2 л», вологість «60%», час «о 9:30» дозою не вважаються.
 * Фільтр — друга лінія і не може бути повним; головний захист — правило в запиті Лії («за інструкцією на упаковці»).
 */
object LiaDosageGuard {
    private val number = """(?:\d+(?:[.,]\d+)?|[½¼¾⅓⅔]|\d+\s*/\s*\d+)"""
    private val numWord = """(?:один|одну|одна|одне|два|дві|три|чотири|пів|півтори|одін|две|пять|полтора|пол|""" +
        """one|two|three|four|five|half|an?|ein\p{L}*|zwei|drei|halbe\p{L}*|un|una|dos|tres|media|medio|cada)"""
    private val drops = """(?:крап\p{L}*|капел\p{L}*|капл\p{L}*|drops?|tropfen|gotas?)"""
    private val spoonTablet =
        """(?:ложк\p{L}*|ложечк\p{L}*|чайн\p{L}*|столов\p{L}*|десертн\p{L}*|ст\.?\s*л\.?|ч\.?\s*л\.?|ст\.?\s*ложк\p{L}*|ч\.?\s*ложк\p{L}*|""" +
            """spoons?|teaspoons?|tablespoons?|tsp|tbsp|löffel\p{L}*|teelöffel\p{L}*|esslöffel\p{L}*|(?-i:EL|TL)|cucharad\p{L}*|cucharitas?|""" +
            """таблет\p{L}*|tablets?|tabletten?|pastillas?|гранул\p{L}*|капсул\p{L}*|capsules?|пакетик\p{L}*|sachets?|ковпач\p{L}*|колпач\p{L}*|capful\p{L}*|caps?)"""
    private val massShort = """(?:мг|mg|кг|kg|г|гр|g|oz)"""
    private val massLong = """(?:грам\p{L}*|gram\p{L}*|gramo\p{L}*|мілігр\p{L}*|миллигр\p{L}*|милигр\p{L}*)"""
    private val end = """(?![\p{L}\p{N}_])"""

    /** Число + маса/ложка/крапля/таблетка; числівник + маса/ложка/таблетка (не краплі: «a few drops» бувають і про воду). */
    private val always = Regex(
        """(?:$number\s*(?:$massShort|$massLong|$spoonTablet|$drops)$end)|""" +
            """(?:(?<![\p{L}])$numWord\s+(?:\p{L}+\s+)?(?:$massLong|$spoonTablet)$end)""",
        RegexOption.IGNORE_CASE
    )
    private val wordDrops = Regex("""(?<![\p{L}])$numWord\s+(?:\p{L}+\s+)?$drops$end""", RegexOption.IGNORE_CASE)
    private val bareSpoonTablet = Regex("""(?<![\p{L}])$spoonTablet$end""", RegexOption.IGNORE_CASE)

    private val waterAfter =
        """(?!\s+(?:(?:of|von|de|з|із)\s+)?(?:(?!(?:en|in|to|into|у|в|на|до|auf|zu|zum|zur|ins|im|a|al|del|per|para|for|für|with|con|з|із)\s|\p{L}*(?:добрив|підживл|удобрен|засіб|засоб|dünger|düng|abono|fertili|producto|food))\p{L}+\s+){0,2}\p{L}*(?:вод|water|wasser|agua))"""
    private val volume = Regex(
        """(?:$number\s*|$numWord\s+)(?:мл|ml|мілілітр\p{L}*|миллилитр\p{L}*|milliliter\p{L}*|millilitre\p{L}*|mililitro\p{L}*|""" +
            """л|l|літр\p{L}*|литр\p{L}*|liter\p{L}*|litre\p{L}*|litro\p{L}*|gal\p{L}*|галон\p{L}*)$end$waterAfter""",
        RegexOption.IGNORE_CASE
    )
    /** «5 мл на літр / склянку, to 1 liter, per gallon, ложка на літр»: розведення — завжди доза. */
    private val perLiter = Regex(
        """(?:мл|ml|мілілітр\p{L}*|миллилитр\p{L}*|milliliter\p{L}*|millilitre\p{L}*|mililitro\p{L}*|г|g|$drops|$spoonTablet)\s*""" +
            """(?:на|у|в|per|pro|por|auf|in|en|to|до|/)\s*(?:cada\s+)?(?:(?:\d+|один|одну|a|an|one|einen|ein|un|una|1)\s*)?""" +
            """(?:л|l|літр\p{L}*|литр\p{L}*|liter\p{L}*|litre\p{L}*|litro\p{L}*|gallon\p{L}*|galon\p{L}*|галон\p{L}*|склянк\p{L}*|стакан\p{L}*|glass\p{L}*|vaso\p{L}*)$end""",
        RegexOption.IGNORE_CASE
    )
    private val percent = Regex("""\d+(?:[.,]\d+)?\s*%""")
    private val ratio = Regex(
        """(?<![\d:])\d{1,2}\s*:\s*[1-9]\d{0,2}(?![\d:])|""" +
            """(?<!\d)\d{1,2}\s+(?:до|to|zu)\s+\d{1,2}(?!\s*(?:дн|day|tag|хв|тиж|week|woche|годин|hour))|""" +
            """\d+\s*(?:част\p{L}*|parts?|teile?|partes?)""",
        RegexOption.IGNORE_CASE
    )
    /** «Пів дози», «1/4 strength», «half-strength»: слово про дозу вже саме по собі — без додаткових умов. */
    private val halfStrength = Regex(
        """(?:пів(?!\p{L})|половин|треть|третин|half|halb|hälf|mitad|media|чверт|четверт|quarter|viertel|cuarto|1/2|1/4|¼|½)\p{L}*[\s-]+(?:\p{L}+[\s-]+){0,4}(?:доз|dose|strength|dosis|dosierung|konzentration|концентрац)""",
        RegexOption.IGNORE_CASE
    )
    /** «Половина кількості добрива», «half the recommended amount/rate»: лише поруч зі словом про добриво. */
    private val halfAmount = Regex(
        """(?:пів(?!\p{L})|половин|треть|третин|half|halb|hälf|mitad|media|чверт|четверт|quarter|viertel|cuarto|1/2|1/4|¼|½)\p{L}*[\s-]+(?:\p{L}+[\s-]+){0,4}(?:кількост|количеств|норм|amount|rate|menge|cantidad)""",
        RegexOption.IGNORE_CASE
    )
    private val weaker = Regex("""вдвічі|вдвоє|удвічі|втричі|вдвое|[ву]\s+(?:два|2)\s+раз[иа]|twice\s+as\s+(?:weak|dilute)|halb\p{L}*\s+stark""", RegexOption.IGNORE_CASE)
    private val humidity = Regex(
        """(?:вологіст|влажност|humidity|feuchtigkeit|humedad)\p{L}*[^\d]{0,15}\d+(?:[-–]\d+)?\s*%|\d+(?:[-–]\d+)?\s*%\s*(?:humidity|вологост\p{L}*|влажност\p{L}*|luftfeuchtigkeit|feuchtigkeit|humedad)""",
        RegexOption.IGNORE_CASE
    )
    private val clockTime = Regex("""(?<![\p{L}\d])(?:о|об|в|до|at|by|um|ab|bis|a\s+las)\s+\d{1,2}[:.]\d{2}(?!\d)""", RegexOption.IGNORE_CASE)

    private val substance = Regex(
        """добрив|підживл|підживк|підживи|удобрен|подкорм|засоб|засіб|средств|препарат|розчин|раствор|концентрат|стимулятор|регулятор|""" +
            """фунгіц|фунгиц|інсектиц|инсектиц|акарицид|пероксид|перекис|марганц|купорос|фітоспорин|мідн|""" +
            """fertili[sz]|plant food|feed\b|concentrate|fungicid|insecticid|pesticid|peroxide|stimulant|düng|pflanzennahrung|""" +
            """abono|fertiliz|agua oxigenada|peroxid|producto|concentrado|fungicida|insecticida|neem""",
        RegexOption.IGNORE_CASE
    )
    private val dilutionVerb = Regex(
        """(?<![\p{L}])(?:розвед|розчини|разведи|растворит|dilute|dissolve|verdünn|diluy|dilu[ií]r)""",
        RegexOption.IGNORE_CASE
    )
    private val dosingVerb = Regex(
        """(?<![\p{L}])(?:розвед|розмішай|змішай|додай|дайте|дай\b|разведи|размеш|смеш|добав|""" +
            """dilute|mix|add|dissolve|verdünn|misch|gib|zugeb|füge|diluy|mezcl|añad|agrega)""",
        RegexOption.IGNORE_CASE
    )
    private val negated = Regex(
        """(?<![\p{L}])(?:без|не|ні|жодн\p{L}*|нет|no|not|never|without|ohne|nicht|kein\p{L}*|sin|nie)\s+(?:\p{L}+\s+)?\p{L}+|n't\s+\p{L}+""",
        RegexOption.IGNORE_CASE
    )
    private val clauseSplit = Regex("""(?<!\d)[,;.]|[,;.](?!\d)|[!?\n—]+""")
    /** Наступна частина починається з кількості: «Підживлюй, але не більше ніж 5 мл», «Добриво для орхідей, 2 мл». */
    private val quantityLead = Regex(
        """^\s*(?:(?:але|but|aber|pero|но)\s+)?(?:(?:не\s+більше\s+ніж|не\s+больше\s+чем|not\s+more\s+than|no\s+more\s+than|up\s+to|до|max\p{L}*|nicht\s+mehr\s+als)\s+)?(?:\d|$numWord\s+\p{L})""",
        RegexOption.IGNORE_CASE
    )

    fun containsDose(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        if (always.containsMatchIn(text) || perLiter.containsMatchIn(text) || halfStrength.containsMatchIn(text)) return true
        val clauses = text.split(clauseSplit).map { negated.replace(humidity.replace(clockTime.replace(it, " "), " "), " ") }
        val candidates = clauses + clauses.zipWithNext().filter { quantityLead.containsMatchIn(it.second) }.map { it.first + " " + it.second }
        return candidates.any { clause ->
            val subst = substance.containsMatchIn(clause)
            val dilute = dilutionVerb.containsMatchIn(clause)
            val adding = dilute || dosingVerb.containsMatchIn(clause)
            (subst || dilute) && (percent.containsMatchIn(clause) || ratio.containsMatchIn(clause)) ||
                subst && (weaker.containsMatchIn(clause) || halfAmount.containsMatchIn(clause)) ||
                (subst || adding) && (volume.containsMatchIn(clause) || wordDrops.containsMatchIn(clause) || bareSpoonTablet.containsMatchIn(clause))
        }
    }
}
