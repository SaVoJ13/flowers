package com.flowers.app.data.remote

/**
 * Єдине місце конфігурації моделі Google Gemini для Firebase AI Logic.
 * Щоб змінити модель — правити лише [GEMINI_MODEL].
 * Доступ авторизується через Firebase AI Logic та захищається Firebase App Check.
 */
const val GEMINI_MODEL = "gemini-3.5-flash-lite"

/**
 * Вибір моделі для порівняння якості (рядок «Модель Лії» в «Про застосунок»).
 * Ціни: USD за мільйон токенів (вхід, вихід разом із міркуванням) за документацією Google, 2026-12-18.
 */
object GeminiModelChoice {
    data class Option(val id: String, val label: String, val inputUsd: Double, val outputUsd: Double)

    val options = listOf(
        Option("gemini-3.5-flash-lite", "3.5 Flash-Lite  (\$0.30 / \$2.50)", 0.30, 2.50),
        Option("gemini-3.8-flash", "3.8 Flash  (\$0.75 / \$3.75)", 0.75, 3.75),
        Option("gemini-4-hydrogen", "4 Hydrogen  (\$1.5 / \$7.5)", 1.5, 7.5),
        Option("gemini-4-neon", "4 Neon  (\$3 / \$15)", 3.0, 15.0),
        Option("gemini-4-carbon", "4 Carbon  (\$4 / \$20)", 4.0, 20.0)
    )

    @Volatile
    var current: String = GEMINI_MODEL
        private set

    fun select(id: String) {
        if (options.any { it.id == id }) current = id
    }

    fun optionFor(id: String): Option = options.firstOrNull { it.id == id } ?: options.first { it.id == GEMINI_MODEL }
}
