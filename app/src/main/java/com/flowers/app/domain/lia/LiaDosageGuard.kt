package com.flowers.app.domain.lia

/**
 * Лія не знає перевірених доз, тому в кроках плану їх не буває: добриво чи засіб — за інструкцією на упаковці.
 * Об'єм чистої води («200 мл води») дозою не вважається.
 */
object LiaDosageGuard {
    private val water = Regex(
        """\d+(?:[.,]\d+)?\s*(?:мл|ml|л|l|літр\p{L}*|литр\p{L}*|liter\p{L}*|litre\p{L}*|litro\p{L}*)\s+(?:of\s+|von\s+|de\s+)?(?:води|воды|water|wasser|agua)""",
        RegexOption.IGNORE_CASE
    )
    private val dose = Regex(
        """(?<![\p{L}\p{N}_])\d+(?:[.,]\d+)?\s*(?:мл|ml|л|l|г|гр|g|мг|mg|кг|kg|літр\p{L}*|литр\p{L}*|liter\p{L}*|litre\p{L}*|litro\p{L}*|""" +
            """крап\p{L}*|капл\p{L}*|drops?|tropfen|gotas?|ложк\p{L}*|чайн\p{L}*|столов\p{L}*|spoons?|teaspoons?|tablespoons?|tsp|tbsp|""" +
            """löffel|cucharad\p{L}*|таблет\p{L}*|tablets?|tabletten?|pastillas?|гранул\p{L}*)(?![\p{L}\p{N}_])""",
        RegexOption.IGNORE_CASE
    )

    fun containsDose(text: String?): Boolean =
        !text.isNullOrBlank() && dose.containsMatchIn(water.replace(text, " "))
}
