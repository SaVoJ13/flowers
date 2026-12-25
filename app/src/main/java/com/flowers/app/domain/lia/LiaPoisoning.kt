package com.flowers.app.domain.lia

/**
 * Коли людина пише, що дитина, тварина чи вона сама щось із рослини з'їла, відповідь завжди має сказати,
 * куди звертатися — навіть якщо фільтр хімії чи інша перевірка прибрали текст моделі.
 */
object LiaPoisoning {
    private val options = setOf(RegexOption.IGNORE_CASE)
    private const val B = """(?<!\p{L})"""
    private const val E = """(?!\p{L})"""

    private val subject = Regex(
        """$B(?:дит(?:ина|ини|ині|ину|инча\p{L}*|я|ятк\p{L}*)|діт(?:и|ей|ям)|малюк\p{L}*|малюч\p{L}*|син(?:а|у|ок|очок)?|донь?к\p{L}*|доч\p{L}*|кіт|кота|коту|котом|котик\p{L}*|коти|котів|кошен\p{L}*|кішк\p{L}*|кішечк\p{L}*|кошк\p{L}*|собак\p{L}*|собач\p{L}*|цуцен\p{L}*|пес|пса|псу|песик\p{L}*|тварин\p{L}*|улюблен\p{L}*)$E""" +
            """|$B(?:реб[её]н\p{L}*|дет(?:и|ей|ям)|малыш\p{L}*|сын\p{L}{0,3}|кот|коты|котят\p{L}*|котён\p{L}*|щен\p{L}*|пёс|питом\p{L}*|животн\p{L}*)$E""" +
            """|$B(?:child|children|kid|kids|baby|toddler|son|daughter|cat|cats|kitten|dog|dogs|puppy|pet|pets)$E""" +
            """|$B(?:Kind|Kinder|Baby|Kleinkind|Sohn|Tochter|Katze|Kater|Kätzchen|Hund|Hündin|Welpe|Haustier)$E""" +
            """|$B(?:niñ[oa]s?|bebé|hij[oa]s?|gat(?:o|a|os|ito|ita)|perr(?:o|a|os|ito|ita)|mascotas?|cachorr[oa])$E""",
        options
    )

    private val action = Regex(
        """$B(?:з['’ʼ]?ї(?:в|ла|ло|ли|сть|дає|дають|сти)|по(?:їв|їла|їли)|пожува\p{L}*|жує|жують|проковтн\p{L}*|ковтн\p{L}*|лизн\p{L}*|облиза\p{L}*|гризе|гриз(?:ла|ли)?|(?:по|від|над)гриз\p{L}*|надкус\p{L}*|вкуси\p{L}*|випи(?:в|ла|ло|ли)|отрув?ї\p{L}*|отруєн(?:ня|ий|а))$E""" +
            """|$B(?:(?:съ|по)ел[аио]?|съест|пожева\p{L}*|жу[её]т|прогло\p{L}*|облиз\p{L}*|лизнул\p{L}*|грыз(?:ет|ла|ли)?|(?:по|от|над)грыз\p{L}*|откус\p{L}*|выпил[аио]?|отравил\p{L}*|отравлени\p{L}*)$E""" +
            """|$B(?:ate|eaten|eats|eating|chew(?:ed|s|ing)?|swallow(?:ed|s|ing)?|lick(?:ed|s|ing)?|nibbl(?:ed|es|ing)|bitten|bit into|drank|poisoned)$E""" +
            """|$B(?:gegessen|gefressen|frisst|gekaut|kaut|verschluckt|geschluckt|geleckt|abgebissen|angeknabbert|geknabbert|getrunken|vergiftet)$E""" +
            """|$B(?:com(?:ió|ido|iendo)|mastic\p{L}*|mord(?:ió|ido|isque\p{L}*)|trag(?:ó|ado)|lami(?:ó|do)|bebi(?:ó|do)|envenen\p{L}*|intoxic\p{L}*)""",
        options
    )

    private val self = Regex("""$B(?:я|I|ich|yo)$E[^.!?\n,]{0,30}?(?:${action.pattern})""", options)

    private val medicalHelp = Regex(
        """ветеринар|лікар|врач|токсикол|швидк\p{L}* допомог|скор\p{L}* помощ|$B(?:vet|vets|veterinarian|doctor|poison (?:control|centre|center))$E|Tierarzt|Giftnotruf|Giftzentrale|$B(?:Arzt|Ärztin)$E|veterinari|médico|toxicolog""",
        options
    )

    fun isExposure(question: String): Boolean = question.split(Regex("""[.!?\n]+""")).any { sentence ->
        action.containsMatchIn(sentence) && (subject.containsMatchIn(sentence) || self.containsMatchIn(sentence))
    }

    /**
     * [replaced] — текст моделі прибрано перевіркою й у [reply] лише заготовка: тоді вона не годиться зовсім.
     * Інакше відповідь лишається, а якщо в ній нема, куди звертатися, — допомога стає на початку.
     */
    fun guard(reply: String, question: String, language: String, replaced: Boolean): String = when {
        !isExposure(question) -> reply
        replaced -> emergency(language)
        medicalHelp.containsMatchIn(reply) -> reply
        else -> emergency(language) + "\n\n" + reply
    }

    fun emergency(language: String): String = when (LiaResponseValidator.normalizeLanguage(language)) {
        "uk" -> "Це може бути отруєння, тож дій зараз. Якщо це людина — телефонуй лікарю чи в токсикологічну службу, якщо тварина — ветеринару. Важко дихати чи ковтати, сильний набряк, судоми або непритомність — одразу екстрена допомога (112 у Європі). Якщо це безпечно, прибери залишки рослини з рота. Не викликай блювання й нічого не давай без поради лікаря. Покажи йому рослину або її фото."
        "ru" -> "Это может быть отравление, действуй сейчас. Если это человек — звони врачу или в токсикологическую службу, если животное — ветеринару. Трудно дышать или глотать, сильный отёк, судороги или обморок — сразу экстренная помощь (112 в Европе). Если это безопасно, убери остатки растения изо рта. Не вызывай рвоту и ничего не давай без совета врача. Покажи ему растение или фото."
        "de" -> "Das kann eine Vergiftung sein, handle jetzt. Bei einem Menschen ruf einen Arzt oder den Giftnotruf an, bei einem Tier die Tierarztpraxis. Bei Atem- oder Schluckbeschwerden, starker Schwellung, Krämpfen oder Bewusstlosigkeit sofort den Notruf wählen (112 in Europa). Wenn es gefahrlos geht, entferne Pflanzenreste aus dem Mund. Kein Erbrechen auslösen und ohne ärztlichen Rat nichts eingeben. Zeig dort die Pflanze oder ein Foto."
        "es" -> "Puede ser una intoxicación, actúa ya. Si es una persona, llama a un médico o a un servicio de toxicología; si es un animal, al veterinario. Si cuesta respirar o tragar, hay mucha hinchazón, convulsiones o pérdida de conocimiento, llama a emergencias (112 en Europa). Si es seguro, retira los restos de planta de la boca. No provoques el vómito ni des nada sin consejo médico. Enseña la planta o una foto."
        else -> "This could be poisoning, so act now. For a person, call a doctor or poison control; for an animal, call a vet. Trouble breathing or swallowing, heavy swelling, seizures or fainting mean emergency services right away (112 in Europe, 911 in the US). If it is safe to do so, remove plant pieces from the mouth. Do not induce vomiting or give anything without medical advice. Show them the plant or a photo."
    }
}
