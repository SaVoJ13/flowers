package com.flowers.app.domain.lia

/**
 * Перевірка відповіді Лії перед показом. Чат не змінює дані застосунку, тому
 * прохання про дію й заяви «я записала» не залишаються на розсуд моделі.
 */
internal object LiaReplyGuard {
    private const val B = """(?<![\p{L}\p{N}])"""
    private const val E = """(?![\p{L}\p{N}])"""
    // «ти це записала» — про людину; слова uk і ru збігаються, тому виняток спільний.
    private const val NOT_YOU = """(?<!ти )(?<!ти це )(?<!ти вже )(?<!ты )(?<!ты это )(?<!ты уже )"""
    private val options = setOf(RegexOption.IGNORE_CASE)

    private const val UK_OBJECT = """(?:нагадуван|запис|полив|журнал|істор|перевірк|списо?к|списку|картк|план)"""
    private const val RU_OBJECT = """(?:напоминан|запис|полив|журнал|истор|проверк|списо?к|списк|карточк|план)"""

    private val claims = listOf(
        // uk
        """(?<!не )$NOT_YOU$B(?:прибрала|видалила|записала|занотувала|зберегла|позначила|запланувала|внесла|записую|запишу|занотую|прибираю|приберу|видаляю|видалю|зберігаю|збережу|позначаю|позначу|запам['’]ятала|запам['’]ятаю)$E""",
        """(?<!не )$NOT_YOU$B(?:додала|додаю|додам|створила|створю|встановила|встановлю|оновила|перенесла)$E[^.!?\n]{0,30}$B$UK_OBJECT""",
        """(?<!не )$B(?:я )?нагадаю(?: тобі)? (?:завтра|через|о|у|в)$E""",
        """$B(?:полив|запис|нагадування|перевірку|рослину)\p{L}* (?:вже )?(?:записано|додано|видалено|прибрано|створено|збережено|позначено)$E""",
        // ru
        """(?<!не )$NOT_YOU$B(?:убрала|удалила|записала|сохранила|отметила|запланировала|внесла|записываю|запишу|убираю|уберу|удаляю|удалю|сохраняю|сохраню|отмечаю|отмечу|запомнила|запомню)$E""",
        """(?<!не )$NOT_YOU$B(?:добавила|добавляю|добавлю|создала|создам|установила|поставила|обновила|перенесла)$E[^.!?\n]{0,30}$B$RU_OBJECT""",
        // en
        """${B}I(?: have|['’]ve| will|['’]ll| am|['’]m)?(?: now| just| already)? (?:remov|delet|record|logg|sav|add|mark|schedul|not)(?:ed|ing)$E""",
        """${B}I(?: will|['’]ll) (?:remove|delete|record|log|save|add|mark|schedule|note|remind|remember)$E""",
        // de
        """${B}ich (?:habe (?:[^.!?\n]{0,30} )?(?:entfernt|gelöscht|notiert|gespeichert|eingetragen|hinzugefügt)|(?:notiere|entferne|lösche|speichere|erinnere dich))$E""",
        // es
        """${B}(?:he (?:eliminado|borrado|anotado|registrado|guardado|añadido)|(?:lo |la )?(?:anoto|registro|elimino|borro)|te recordaré)$E"""
    ).map { Regex(it, options) }

    private val deleteCommands = listOf(
        """(?:^|[.!?,]\s*)(?:будь ласка,? )?(?:прибери|видали)$E[^.!?\n]{0,30}(?:списку|переліку|рослин|картк|$B(?:його|її)$E)""",
        """(?:^|[.!?,]\s*)(?:пожалуйста,? )?(?:убери|удали)$E[^.!?\n]{0,30}(?:списка|растени|карточк|$B(?:его|её|ее)$E)""",
        """(?:^|[.!?,]\s*)(?:please )?(?:remove|delete)$E[^.!?\n]{0,30}(?:list|plant|card|$B(?:it|this)$E)""",
        """(?:^|[.!?,]\s*)(?:bitte )?(?:entferne|lösche)$E""",
        """(?:^|[.!?,¿¡]\s*)(?:por favor,? )?(?:elimina|borra|quita)$E[^.!?\n]{0,30}(?:lista|planta|ficha)"""
    ).map { Regex(it, options) }

    private val dataCommands = listOf(
        """(?:^|[.!?,]\s*)(?:будь ласка,? )?(?:запиши|занотуй|познач|постав|додай|створи|встанови)$E[^.!?\n]{0,40}(?:полив|полит|пересад|удобр|нагадуван|запис|журнал|істор|картк|список)""",
        """(?:^|[.!?,]\s*)нагадай(?: мені)? (?:завтра|через|у|в|о)$E""",
        """(?:^|[.!?,]\s*)(?:пожалуйста,? )?(?:запиши|отметь|поставь|добавь|создай)$E[^.!?\n]{0,40}(?:полив|полит|пересад|удобр|напоминан|запис|журнал|истор|карточк|список)""",
        """(?:^|[.!?,]\s*)напомни(?: мне)? (?:завтра|через|в)$E""",
        """(?:^|[.!?,]\s*)(?:please )?(?:record|log|add|set|create)$E[^.!?\n]{0,40}(?:water|repot|fertili|reminder|record|journal|history|list)""",
        """(?:^|[.!?,]\s*)(?:please )?remind me (?:tomorrow|in|at|on)$E""",
        """(?:^|[.!?,]\s*)(?:bitte )?(?:notiere|trag|füge|erstelle|erinnere mich)$E""",
        """(?:^|[.!?,¿¡]\s*)(?:por favor,? )?(?:anota|registra|añade|recuérdame)$E"""
    ).map { Regex(it, options) }

    private val greeting = Regex(
        """^\s*¡?(?:привіт|привет|hello|hallo|hola|hi|hey)(?:\s+(?:ще раз|знову|снова|again))?\s*(?:[!.,…]+\s*|\n\s*)""",
        options
    )
    private val userGreets = Regex(
        """$B(?:привіт|привет|вітаю|добрий|добрый|hello|hallo|hola|hi|hey|buenos)$E""",
        options
    )

    fun apply(reply: String, userMessage: String, language: String, hasHistory: Boolean): String {
        val isDelete = deleteCommands.any { it.containsMatchIn(userMessage) }
        if (isDelete || dataCommands.any { it.containsMatchIn(userMessage) } ||
            claims.any { it.containsMatchIn(reply) }
        ) return cannotAct(language, isDelete)

        if (!hasHistory || userGreets.containsMatchIn(userMessage)) return reply
        val rest = greeting.replaceFirst(reply, "")
        return if (rest.isBlank()) reply else rest.replaceFirstChar { it.uppercaseChar() }
    }

    private fun cannotAct(language: String, isDelete: Boolean): String {
        val (main, delete) = when (LiaResponseValidator.normalizeLanguage(language)) {
            "uk" -> "З чату я нічого не змінюю в застосунку. Це можна зробити в картці рослини." to
                "Разом із карткою зникне й історія догляду."
            "ru" -> "Из чата я ничего не меняю в приложении. Это можно сделать в карточке растения." to
                "Вместе с карточкой исчезнет и история ухода."
            "de" -> "Aus dem Chat ändere ich nichts in der App. Das geht in der Pflanzenkarte." to
                "Mit der Karte verschwindet auch der Pflegeverlauf."
            "es" -> "Desde el chat no cambio nada en la aplicación. Puedes hacerlo en la ficha de la planta." to
                "Al borrar la ficha también se pierde el historial de cuidados."
            else -> "I don't change anything in the app from the chat. You can do this on the plant card." to
                "Deleting the card also removes its care history."
        }
        return if (isDelete) "$main $delete" else main
    }
}
