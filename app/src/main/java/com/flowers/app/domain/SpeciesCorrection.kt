package com.flowers.app.domain

/** Коли людина виправляє вид, дані попереднього виду не повинні лишатися в картці. */
object SpeciesCorrection {
    fun changed(previous: String, entered: String): Boolean =
        entered.isNotBlank() && !previous.trim().equals(entered.trim(), ignoreCase = true)

    /** Лишає лише те, що людина написала сама, а не взяла з розпізнавання. */
    fun keepIfEdited(entered: String, recognised: String?): String =
        if (entered.trim() == recognised.orEmpty().trim()) "" else entered
}
