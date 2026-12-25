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
        """$B(?:дит(?:ина|ини|ині|ину|инча\p{L}*|я|ятк\p{L}*)|діт(?:и|ей|ям)|малюк\p{L}*|малюч\p{L}*|син(?:а|у|ок|очок)?|донь?к\p{L}*|доч\p{L}*|кіт|кота|коту|котом|котик\p{L}*|коти|котів|кошен\p{L}*|кішк\p{L}*|кішечк\p{L}*|кошк\p{L}*|собак\p{L}*|собач\p{L}*|цуцен\p{L}*|пес|пса|псу|песик\p{L}*|тварин\p{L}*|улюблен\p{L}*|донечк\p{L}*|доня|кицьк\p{L}*|цуцик\p{L}*|онук\p{L}*|онуч\p{L}*|хлопчик\p{L}*|дівчинк\p{L}*|немовл\p{L}*|крол\p{L}*|папуг\p{L}*|чоловік|дружина)$E""" +
            """|$B(?:реб[её]н\p{L}*|дет(?:и|ей|ям)|малыш\p{L}*|сын\p{L}{0,3}|кот|коты|котят\p{L}*|котён\p{L}*|щен\p{L}*|пёс|питом\p{L}*|животн\p{L}*|котен\p{L}*|девочк\p{L}*|мальчик\p{L}*|внук\p{L}*|внучк\p{L}*|крол\p{L}*|попуга\p{L}*|муж|жена)$E""" +
            """|$B(?:child|children|kid|kids|baby|toddler|son|daughter|cat|cats|kitten|dog|dogs|puppy|puppies|pet|pets|kittens|kitty|infant|grandson|granddaughter|grandchild|rabbit|bunny|parrot|husband|wife|year old|month old)$E""" +
            """|$B(?:Kind|Kinder|Baby|Kleinkind|Sohn|Tochter|Katze|Kater|Kätzchen|Hund|Hündin|Welpe|Haustier|Enkel|Enkelin|Säugling|Kaninchen)$E""" +
            """|$B(?:niñ[oa]s?|bebé|hij[oa]s?|gat(?:o|a|os|ito|ita)|perr(?:o|a|os|ito|ita)|mascotas?|cachorr[oa]|niet[oa]|conejo|peque)$E""",
        options
    )

    private val action = Regex(
        """$B(?:з['’ʼ]?ї(?:в|ла|ло|ли|сть|дає|дають|сти)|по(?:їв|їла|їли)|пожува\p{L}*|жує|жують|проковтн\p{L}*|ковтн\p{L}*|лизн\p{L}*|облиза\p{L}*|гризе|гриз(?:ла|ли)?|(?:по|від|над)гриз\p{L}*|надкус\p{L}*|вкуси\p{L}*|випи(?:в|ла|ло|ли)|отрув?ї\p{L}*|отруєн(?:ня|ий|а)|їсть|їдять|їла|їли|об['’ʼ]?ї(?:в|ла|дає)|обгриз\p{L}*|згриз\p{L}*|нажер\p{L}*|зжер\p{L}*|куснув|куснула|спробува(?:в|ла) (?:на смак|лист\p{L}*|ягод\p{L}*|квіт\p{L}*)|смокта\p{L}*|(?:взяв|взяла|поклав|поклала|тягне) (?:у|в) рот\p{L}*)$E""" +
            """|$B(?:(?:съ|по)ел[аио]?|съест|пожева\p{L}*|жу[её]т|прогло\p{L}*|облиз\p{L}*|лизнул\p{L}*|грыз(?:ет|ла|ли)?|(?:по|от|над)грыз\p{L}*|откус\p{L}*|выпил[аио]?|отравил\p{L}*|отравлени\p{L}*|ест|едят|ела?|наел(?:ся|ась)|сожрал\p{L}*|обгрыз\p{L}*|сгрыз\p{L}*|объел\p{L}*|(?:взял|взяла|тянет) в рот)$E""" +
            """|$B(?:ate|eaten|eats|eating|chew(?:ed|s|ing)?|swallow(?:ed|s|ing)?|lick(?:ed|s|ing)?|nibbl(?:ed|es|ing)|bitten|bit into|bit (?:a|the|my)|drank|poisoned|ingest(?:ed|s|ing)?|consum(?:ed|es|ing)|got into (?:the|a|my|our)|munch(?:ed|es|ing)?|(?:leaf|it|something|one) in (?:her|his|its|their|my) mouth)$E""" +
            """|$B(?:gegessen|gefressen|frisst|gekaut|kaut|verschluckt|geschluckt|geleckt|abgebissen|angeknabbert|geknabbert|getrunken|vergiftet|isst|aß|fraß|gebissen|knabbert|angefressen|aufgefressen|zerkaut|gelutscht|in den Mund)$E""" +
            """|$B(?:com(?:ió|ido|iendo)|mastic\p{L}*|mord(?:ió|ido|isque\p{L}*)|trag(?:ó|ado)|lami(?:ó|do)|bebi(?:ó|do)|envenen\p{L}*|intoxic\p{L}*|$B(?:gat[oa]|perr[oa]|niñ[oa]|bebé|hij[oa]|mascota|conejo)\s+(?:se\s+)?come$E|$B(?:ingiri(?:ó|do)|chup(?:ó|ado)|probó)$E|en la boca|$B(?:comí|tragué)$E)""",
        options
    )

    // Займенник — впритул до дієслова (щонайбільше одне слово між ними), щоб «я бачу, що слимаки з'їли» не рахувалось.
    // Їжа й «поїла і полила» — не отруєння.
    private val self = Regex(
        """$B(?:я|ми|I|we|ich|wir|yo)$E(?:\s+(?!я$E)[\p{L}'’]+){0,2}\s+(?:${action.pattern})(?!\s+(?:і|и|та|and|und|y|lunch|dinner|breakfast|сніданок|обід|вечерю|завтрак|обед|ужин)$E)""",
        options
    )

    // «Я отруїлась» — без жодних умов; німецькою дієслово в кінці («ich habe eine Lilie gegessen»).
    private val selfAlways = Regex(
        """$B(?:я|мене|I|we|ich|wir|yo|me)$E[^.!?\n]{0,30}?(?:$B(?:отру[їєи]|отрав)\p{L}*|poisoned|vergiftet|intoxic|envenen)""" +
            """|$B(?:ich|wir)$E(?:(?!Frühstück|Mittag|Abendessen|Kaffee|Tee$E)[^.!?\n,]){0,50}?$B(?:gegessen|verschluckt|gekaut)$E""",
        options
    )

    // Без займенника («з'їла листок», «me comí una hoja»): дієслово минулого часу й одразу частина рослини.
    private val selfNoPronoun = Regex(
        """$B(?:з['’ʼ]?ї(?:в|ла|ли)|пожува(?:в|ла|ли)|проковтну(?:в|ла|ли)|съел[аи]?|пожевал[аи]?|проглотил[аи]?|me (?:comí|tragué))\s+(?:\p{L}+\s+)?(?:лист\p{L}*|ягод\p{L}*|квіт\p{L}*|цвет\p{L}*|насінин\p{L}*|семеч\p{L}*|hoja|baya|flor)""",
        options
    )

    private val pestWords = """равлик\p{L}*|слимак\p{L}*|гусен\p{L}*|жук\p{L}*|кліщ\p{L}*|клещ\p{L}*|миш[іа]|мыш[иь]|улитк\p{L}*|слизн\p{L}*|snails?|slugs?|caterpillars?|insects?|bugs?|mites?|mice|Schnecken?|Raupen?|Käfer|Milben?|caracol(?:es)?|babosas?|orugas?"""

    // Шкідник відкидає лише власне дієслово («слимаки з'їли»), а не всю репліку: «кіт з'їв і тепер не їсть».
    private val pestAte = Regex(
        """$B(?:$pestWords)$E\s+(?:(?:have|has|han|haben)\s+)?(?:${action.pattern})|(?:${action.pattern})\s+(?:равлики|слимаки|гусениці|жуки|миші|улитки|гусеницы|мыши)$E""",
        options
    )
    // Боротьба зі шкідником — не повідомлення про отруєння. Лише коли шкідник — прямий додаток:
    // «отруївся слимаками» чи «отруїти мого пса» лишаються.
    private val pestObject = """\s+(?:(?:the|die|den|a los|a las|los|las)\s+)?""" +
        """(?:$pestWords|мош(?:ок|ки|ку)|муш(?:ок|ки|ку)|комарик\p{L}*|мурах\p{L}*|мурашк\p{L}*|мурав\p{L}*|gnats|ants|Ameisen|hormigas)$E(?!\s+(?:приман|bait))"""

    // Намір («хочу отруїти слимаків») відкидається, якщо нікому не погано.
    private val against = Regex(
        """$B(?:отру(?:їти|ювати|ю)|отравить|отравлю|травить|poison|envenenar)$E$pestObject""",
        options
    )

    // Уже зроблене («я отруїла слимаків») відкидається, лише коли не згадано ні людини, ні тварини:
    // симптомів забагато, щоб перелічити їх усі.
    private val againstDone = Regex(
        """$B(?:отру(?:їла|їв|їли)|отрави(?:ла|ли|л)|poisoned|vergiftet|envenené)$E$pestObject""",
        options
    )

    // Комусь погано — тоді нічого не відкидаємо: «отруїла слимаків, і тепер кіт блює».
    private val symptom = Regex(
        """$B(?:блю\p{L}*|рв[её]т\p{L}*|нуд(?:ить|ота)|тошн\p{L}*|погано|плохо|тремт\p{L}*|дрож\p{L}*|тряс\p{L}*|судом\p{L}*|судорог\p{L}*|""" +
            """слин\p{L}*|слюн\p{L}*|лежить|лежит|vomit\p{L}*|shak\p{L}*|trembl\p{L}*|seizur\p{L}*|drool\p{L}*|sick|unwell|""" +
            """vómit\p{L}*|tiembla|convuls\p{L}*|erbr[ei]ch\p{L}*|zittert|krampf\p{L}*|speichel\p{L}*)""",
        options
    )
    private val negated = Regex(
        """$B(?:не|ніколи|никогда|not|never|doesn't|didn't|nicht|nie|no|nunca)$E\s+(?:(?:la|lo|han|ha|have|has)\s+){0,2}(?:${action.pattern})""",
        options
    )

    private val medicalHelp = Regex(
        """ветеринар|лікар|врач|токсикол|швидк\p{L}* допомог|скор\p{L}* помощ|$B(?:vet|vets|veterinarian|doctor|poison (?:control|centre|center))$E|Tierarzt|Giftnotruf|Giftzentrale|$B(?:Arzt|Ärztin)$E|veterinari|médico|toxicolog""",
        options
    )

    /** Суворе розпізнавання — для тривоги поверх відповіді, яка вціліла. */
    fun isExposure(question: String): Boolean {
        val planned = if (symptom.containsMatchIn(question)) question else against.replace(question, " ")
        val told = if (subject.containsMatchIn(question)) planned else againstDone.replace(planned, " ")
        val meant = negated.replace(pestAte.replace(told, " "), " ")
        val sentences = meant.split(Regex("""[.!?\n]+""")).filter { it.isNotBlank() }
        // «Моя дитина. Вона з'їла листок» — хто і що зробив можуть стояти в сусідніх реченнях.
        return sentences.indices.any { i ->
            val sentence = sentences[i]
            selfAlways.containsMatchIn(sentence) || action.containsMatchIn(sentence) && (
                subject.containsMatchIn(sentence) || self.containsMatchIn(sentence) ||
                    selfNoPronoun.containsMatchIn(sentence) || (i > 0 && subject.containsMatchIn(sentences[i - 1]))
                )
        }
    }

    /**
     * [replaced] — текст моделі прибрано перевіркою й у [reply] лише заготовка: тоді вона не годиться зовсім,
     * і враховуються також [earlier] — попередні репліки людини («а що тепер?»).
     * Інакше відповідь лишається, а якщо в ній нема, куди звертатися, — допомога стає на початку.
     */
    fun guard(
        reply: String,
        question: String,
        language: String,
        replaced: Boolean,
        earlier: List<String> = emptyList()
    ): String = when {
        replaced && (isExposure(question) || earlier.takeLast(3).any { isExposure(it) }) -> emergency(language)
        replaced || !isExposure(question) || medicalHelp.containsMatchIn(reply) -> reply
        else -> emergency(language) + "\n\n" + reply
    }

    fun emergency(language: String): String = when (LiaResponseValidator.normalizeLanguage(language)) {
        "uk" -> "Це може бути отруєння, тож дій зараз. Якщо це людина — телефонуй лікарю чи в токсикологічну службу, якщо тварина — ветеринару. Важко дихати чи ковтати, сильний набряк, судоми або непритомність — одразу екстрена допомога (112 у Європі). Якщо це безпечно, прибери залишки рослини з рота. Не викликай блювання й нічого не давай без поради лікаря. Покажи лікарю рослину або її фото."
        "ru" -> "Это может быть отравление, действуй сейчас. Если это человек — звони врачу или в токсикологическую службу, если животное — ветеринару. Трудно дышать или глотать, сильный отёк, судороги или обморок — сразу экстренная помощь (112 в Европе). Если это безопасно, убери остатки растения изо рта. Не вызывай рвоту и ничего не давай без совета врача. Покажи врачу растение или фото."
        "de" -> "Das kann eine Vergiftung sein, handle jetzt. Bei einem Menschen ruf einen Arzt oder den Giftnotruf an, bei einem Tier die Tierarztpraxis. Bei Atem- oder Schluckbeschwerden, starker Schwellung, Krämpfen oder Bewusstlosigkeit sofort den Notruf wählen (112 in Europa). Wenn es gefahrlos geht, entferne Pflanzenreste aus dem Mund. Kein Erbrechen auslösen und ohne ärztlichen Rat nichts eingeben. Zeig dort die Pflanze oder ein Foto."
        "es" -> "Puede ser una intoxicación, actúa ya. Si es una persona, llama a un médico o a un servicio de toxicología; si es un animal, al veterinario. Si cuesta respirar o tragar, hay mucha hinchazón, convulsiones o pérdida de conocimiento, llama a emergencias (112 en Europa, 911 en EE. UU.). Si es seguro, retira los restos de planta de la boca. No provoques el vómito ni des nada sin consejo médico. Enseña la planta o una foto."
        else -> "This could be poisoning, so act now. For a person, call a doctor or poison control; for an animal, call a vet. Trouble breathing or swallowing, heavy swelling, seizures or fainting mean emergency services right away (112 in Europe, 911 in the US). If it is safe to do so, remove plant pieces from the mouth. Do not induce vomiting or give anything without medical advice. Show them the plant or a photo."
    }
}
