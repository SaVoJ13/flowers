package com.flowers.app.domain.lia

/**
 * Перевірка відповіді Лії перед показом. Чат сам не змінює записи, тому заяви
 * «я записала» прибираються, а на прохання про дію додається пояснення.
 * Відповідь ніколи не замінюється цілком: у ній може бути термінова порада.
 */
internal object LiaReplyGuard {
    private const val B = """(?<![\p{L}\p{N}])"""
    private const val E = """(?![\p{L}\p{N}])"""
    private val options = setOf(RegexOption.IGNORE_CASE)

    // «ти це записала» — про людину; слова uk і ru збігаються, тому виняток спільний.
    private const val NOT_YOU = """(?<!не )(?<!ти )(?<!ти це )(?<!ти вже )(?<!ты )(?<!ты это )(?<!ты уже )(?<!б )(?<!бы )"""
    private const val NOT_WOULD = """(?! (?:б|би|бы)$E)"""
    private const val UA_DATA = """(?:нагадуван|напоминан|запис|полив|журнал|істор|истор|перевірк|проверк|списо?к|списк|картк|карточк)"""
    private const val EN_DATA = """(?:reminder|watering|entry|record|log|journal|history|list|plant|card)"""

    private val markdown = Regex("""\*\*|__|^#{1,6}[ \t]+""", RegexOption.MULTILINE)

    private val claims = listOf(
        // uk, ru
        """$NOT_YOU$B(?:прибрала|видалила|записала|занотувала|зберегла|позначила|запланувала|внесла|записую|запишую|запишу|занотую|прибираю|приберу|видаляю|видалю|зберігаю|збережу|позначаю|позначу|запам['’]ятала|запам['’]ятаю|убрала|удалила|сохранила|отметила|запланировала|записываю|убираю|уберу|удаляю|удалю|сохраняю|сохраню|отмечаю|отмечу|запомнила|запомню)$E$NOT_WOULD""",
        """$NOT_YOU$B(?:додала|додаю|додам|створила|створю|встановила|встановлю|поставила|поставлю|оновила|перенесла|добавила|добавляю|добавлю|создала|создам|установила|обновила)$E$NOT_WOULD[^.!?\n]{0,30}$B$UA_DATA""",
        """$B$UA_DATA\p{L}* (?:я )?(?:додала|поставила|встановила|добавила)$E""",
        """(?<!не )$B(?:я )?(?:нагадаю|напомню)(?: тобі| тебе| вам| вас)? (?:завтра|через|о|у|в)$E""",
        """$B(?:полив|запис|запись|нагадування|напоминание|перевірку|проверку|рослину|растение)\p{L}* (?:вже |уже )?(?:записано|записан[а]?|додано|добавлено|видалено|удалено|прибрано|убрано|створено|создано|збережено|сохранено|позначено|відмічено|отмечен[оа]?)$E""",
        // en
        """${B}I(?: have|['’]ve| will|['’]ll| am|['’]m)?(?: now| just| already)? (?:removed|deleted|recorded|logged|saved|added|marked|scheduled|noted|set|removing|deleting|recording|logging|saving|adding|marking|scheduling|remove|delete|record|log|save|add|mark|schedule|note)$E[^.!?\n]{0,30}$B(?:$EN_DATA|it(?=[.!]|$)|that(?=[.!]|$))""",
        """${B}I(?: will|['’]ll) (?:remember|remind you (?:tomorrow|in|on|at))$E""",
        """$B(?:watering|reminder|entry) (?:has been )?(?:logged|recorded|added|saved|set)$E""",
        // de
        """${B}ich (?:habe (?:[^.!?\n]{0,30} )?(?:entfernt|gelöscht|notiert|gespeichert|eingetragen|hinzugefügt)|(?:notiere|entferne|lösche|speichere) (?:das|die|den|es|sie|ihn)|erinnere (?:dich|Sie) (?:morgen|in|am|um))$E""",
        """$B(?:ist|wurde) (?:notiert|gespeichert|eingetragen|gelöscht|entfernt)$E""",
        // es
        """$B(?:he (?:eliminado|borrado|anotado|registrado|guardado|añadido)|(?:lo|la) (?:anoto|registro|elimino|borro)|(?:te|le) (?:lo )?(?:recordaré|recuerdo) (?:mañana|en|el|a las))$E""",
        """$B(?:riego|recordatorio) (?:anotado|registrado|guardado|añadido)$E"""
    ).map { Regex(it, options) }

    private const val START = """(?:^|[.!?,¿¡]\s*)"""
    private val deleteCommands = listOf(
        """$START(?:будь ласка,? )?(?:прибери|видали)$E[^.!?\n]{0,30}(?:(?:списку|переліку|застосунку)(?=\s*(?:[.!?,]|$))|картк)""",
        """$START(?:пожалуйста,? )?(?:убери|удали)$E[^.!?\n]{0,30}(?:(?:списка|приложения)(?=\s*(?:[.!?,]|$))|карточк)""",
        """$START(?:please )?(?:remove|delete)$E[^.!?\n]{0,30}(?:(?:my list|the list|the app)(?=\s*(?:[.!?,]|$))|plant card)""",
        """$START(?:bitte )?(?:entferne|lösche)$E[^.!?\n]{0,30}(?:Liste|Karte|App)(?=\s*(?:[.!?,]|$))""",
        """$START(?:por favor,? )?(?:elimina|borra|quita)$E[^.!?\n]{0,30}(?:la lista|la ficha|la aplicación)(?=\s*(?:[.!?,]|$))"""
    ).map { Regex(it, options) }

    private val dataCommands = listOf(
        """$START(?:будь ласка,? )?(?:запиши|занотуй|познач)$E[^.!?\n]{0,40}(?:полив|полит|пересад|удобр|підживл|журнал)""",
        """$START(?:будь ласка,? )?(?:постав|додай|створи|встанови)$E[^.!?\n]{0,30}(?:нагадуван|запис)""",
        """${START}нагадай(?: мені)? (?:завтра|через|у|в|о)$E""",
        """$START(?:пожалуйста,? )?(?:запиши|отметь)$E[^.!?\n]{0,40}(?:полив|полит|пересад|удобр|подкорм|журнал)""",
        """$START(?:пожалуйста,? )?(?:поставь|добавь|создай)$E[^.!?\n]{0,30}(?:напоминан|запис)""",
        """${START}напомни(?: мне)? (?:завтра|через|в)$E""",
        """$START(?:please )?(?:record|log|add|set|create)$E[^.!?\n]{0,30}(?:watering|reminder|record|entry|journal|history)""",
        """$START(?:please )?remind me (?:tomorrow|in|at|on)$E""",
        """$START(?:bitte )?(?:notiere|trag|füge|erstelle)$E[^.!?\n]{0,30}(?:Gießen|Erinnerung|Eintrag|Verlauf)""",
        """$START(?:bitte )?erinnere mich (?:morgen|in|am|um)$E""",
        """$START(?:por favor,? )?(?:anota|registra|añade)$E[^.!?\n]{0,30}(?:riego|recordatorio|historial)""",
        """$START(?:por favor,? )?recuérdame (?:mañana|en|el|a las)$E"""
    ).map { Regex(it, options) }

    private val urgent = Regex(
        """ветеринар|лікар|врач|отру|отрав|швидк|скор[ауі]|$B(?:vet|doctor|poison)|Tierarzt|Arzt|Gift|veterinari|médico|venen|токсич|toxic|tóxic|giftig|тварин|животн|кіт|кот|соба[кч]|дит|реб[её]н|дет[ия]|${B}(?:cats?|dogs?|pets?|child|children|kids?)$E|рукавич|перчат|glove|Handschuh|guante""",
        options
    )
    private val echoedCommand = Regex("""^(?:прибрати|видалити|убрать|удалить)$E[^.!?]{0,40}(?:списку|переліку|списка)""", options)
    // «Зрозуміла, прибираю…» — вступне слово не робить заяву порадою.
    private val interjection = Regex("""^(?:(?:добре|гаразд|готово|зроблено|зробила|виконала|зрозуміла|звісно|так|хорошо|сделано|сделала|поняла|конечно|да|done|ok|okay|sure|yes|got it|alles klar|erledigt|klar|listo|vale|claro|entendido)[,!.]\s*)+""", options)

    /** Коротку заяву без продовження можна прибрати: разом із нею не зникне порада. */
    private fun isBareClaim(sentence: String): Boolean {
        val rest = interjection.replaceFirst(sentence.trim(), "")
        return rest.length <= 80 && rest.none { it in ",:;—–" }
    }

    private val sentenceBreak = Regex("""(?<=[.!?…])[ \t]+""")
    private val greeting = Regex(
        """^\s*¡?(?:привіт|привет|hello|hallo|hola|hi|hey)(?:\s+(?:ще раз|знову|снова|again))?\s*(?:[!.…]+\s*|\n\s*)""",
        options
    )
    private val userGreets = Regex(
        """$B(?:привіт|привет|вітаю|добрий|добрый|hello|hallo|hola|hi|hey|buenos)$E""",
        options
    )

    fun apply(reply: String, userMessage: String, language: String, hasHistory: Boolean): String {
        // Чат показує простий текст, тому зірочки й решітки розмітки прибираються.
        var text = reply.replace(markdown, "")
        if (hasHistory && !userGreets.containsMatchIn(userMessage)) {
            val rest = greeting.replaceFirst(text, "")
            if (rest.isNotBlank()) text = rest.replaceFirstChar { it.uppercaseChar() }
        }

        val isDelete = deleteCommands.any { it.containsMatchIn(userMessage) }
        val isCommand = isDelete || dataCommands.any { it.containsMatchIn(userMessage) }
        var found = false
        var removed = false
        val kept = text.split('\n').mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull line
            val sentences = line.split(sentenceBreak).filterNot { sentence ->
                val drop = !urgent.containsMatchIn(sentence) &&
                    (claims.any { it.containsMatchIn(sentence) } ||
                        (isCommand && echoedCommand.containsMatchIn(sentence.trim())))
                if (!drop) return@filterNot false
                found = true
                val bare = isBareClaim(sentence)
                if (bare) removed = true
                bare
            }
            sentences.joinToString(" ").takeIf { rest -> rest.any { it.isLetter() } }
        }.joinToString("\n").trim()

        if (!found && !isCommand) return text
        val body = if (removed) kept else text
        val (main, history) = notice(language)
        // Модель може повторити пояснення з історії розмови — вдруге його не додаємо.
        val additions = listOfNotNull(
            main.takeUnless { it in body },
            history.takeIf { isDelete && it !in body }
        ).joinToString(" ")
        return listOf(body, additions).filter { it.isNotBlank() }.joinToString("\n\n")
    }

    private fun notice(language: String): Pair<String, String> =
        when (LiaResponseValidator.normalizeLanguage(language)) {
            "uk" -> "Сама з чату я нічого не записую й не видаляю: це роблять у картці рослини." to
                "Разом із карткою зникне й історія догляду."
            "ru" -> "Сама из чата я ничего не записываю и не удаляю: это делают в карточке растения." to
                "Вместе с карточкой исчезнет и история ухода."
            "de" -> "Aus dem Chat trage ich selbst nichts ein und lösche nichts: Das geht in der Pflanzenkarte." to
                "Mit der Karte verschwindet auch der Pflegeverlauf."
            "es" -> "Desde el chat no anoto ni borro nada por mi cuenta: eso se hace en la ficha de la planta." to
                "Al borrar la ficha también se pierde el historial de cuidados."
            else -> "I don't record or delete anything from the chat myself: that's done on the plant card." to
                "Deleting the card also removes its care history."
        }
}
