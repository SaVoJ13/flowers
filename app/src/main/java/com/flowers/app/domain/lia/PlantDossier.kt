package com.flowers.app.domain.lia

import com.google.gson.annotations.SerializedName

/** Запис досьє: робочий факт про рослину, який Лія пам'ятає між розмовами. */
data class DossierEntry(
    val id: String,
    val plantId: Long,
    val plantCreatedAt: Long,
    val text: String,
    val weight: Int,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    /** Людина виправила запис сама: це головніше за все, що було в розмові раніше. */
    val editedByUser: Boolean = false
)

/** Операція з досьє, яку повертає модель: add, replace (за id), remove (за id). */
data class LiaDossierOp(
    @SerializedName("op") val op: String? = null,
    @SerializedName("id") val id: String? = null,
    @SerializedName("text") val text: String? = null,
    @SerializedName("weight") val weight: Int? = null
)

object PlantDossier {
    const val MAX_ENTRIES = 60
    const val MAX_TEXT_CHARS = 150
    const val MAX_OPS_PER_REPLY = 5
    const val PROMPT_CHARS = 3000

    fun cleanText(raw: String?): String =
        raw.orEmpty().replace('<', ' ').replace('>', ' ').replace('\n', ' ').trim().take(MAX_TEXT_CHARS)

    /** Блок для запиту: спершу важливі (4–5), далі свіжі, доки вистачає місця. */
    fun promptLines(entries: List<DossierEntry>, maxChars: Int = PROMPT_CHARS): List<String> {
        val ordered = entries.sortedWith(
            compareByDescending<DossierEntry> { it.weight >= 4 }.thenByDescending { it.updatedAtMillis }
        )
        val lines = mutableListOf<String>()
        var used = 0
        for (entry in ordered) {
            val line = "[${entry.id}] (вага ${entry.weight}${if (entry.editedByUser) ", виправила людина" else ""}) ${cleanText(entry.text)}"
            if (used + line.length + 1 > maxChars) continue
            lines += line
            used += line.length + 1
        }
        return lines
    }

    private val PAST_WORDS = Regex(
        "минул|раніше|пам'ята|памята|пам’ята|коли|було|місяц|тиждень тому|торік|remember|earlier|last (week|month)|помнишь|раньше|früher|erinnerst|letzte|antes|recuerdas|pasad",
        RegexOption.IGNORE_CASE
    )

    /** Чи питає людина про минуле: тоді модель отримує довгу історію чату. */
    fun asksAboutPast(question: String): Boolean = PAST_WORDS.containsMatchIn(question)
}
