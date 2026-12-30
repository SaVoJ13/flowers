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

    /** Кому радити допомогу. [UNKNOWN] — неясно, тож називаємо і лікаря, і ветеринара. */
    enum class Audience { HUMAN, ANIMAL, UNKNOWN }

    // Будь-яка згадка (у будь-якому відмінку): якщо є і людина, і тварина — не звужуємо.
    private val anyHuman = Regex(
        """$B(?:дит(?:ина|ини|ині|ину|иною|инк\p{L}*|инча\p{L}*|я|ятк\p{L}*)|діт(?:и|ей|ям|ьми)|малюк\p{L}*|малюч\p{L}*|син(?:а|у|ом|ок|очок|ові)?|донь?[кц]\p{L}*|доч(?:к\p{L}*|ь|ері)|донечк\p{L}*|доня|онук\p{L}*|онуч\p{L}*|хлопчик\p{L}*|хлопець|дівчинк\p{L}*|дівчинці|немовл\p{L}*|чоловік\p{L}*|дружин\p{L}*|мам(?:а|и|і|у|ою)|тат(?:о|а|ові|у)|бабус\p{L}*|дідус\p{L}*|брат(?:а|ик\p{L}*)?|сестр\p{L}*|людин\p{L}*)$E""" +
            """|$B(?:реб[её]н\p{L}*|дет(?:и|ей|ям|ьми)|малыш\p{L}*|сын\p{L}{0,3}|дочер\p{L}*|девочк\p{L}*|мальчик\p{L}*|внук\p{L}*|внучк\p{L}*|муж(?:а|у|ем)?|жен(?:а|ы|е|у|ой)|человек\p{L}{0,2})$E""" +
            """|$B(?:child|children|kid|kids|baby|toddler|son|daughter|infant|grandson|granddaughter|grandchild|husband|wife|year[ -]old|month[ -]old)$E""" +
            """|$B(?:Kind|Kinder|Kindes|Kleinkind|Sohn|Sohnes|Tochter|Enkel|Enkelin|Säugling)$E""" +
            """|$B(?:niñ[oa]s?|bebé|hij[oa]s?|niet[oa]s?|peque)$E""",
        options
    )
    private val anyAnimal = Regex(
        """$B(?:кіт|кота|коту|котом|котик\p{L}*|коти|котів|кошен\p{L}*|кішк\p{L}*|кішечк\p{L}*|кошк\p{L}*|кицьк\p{L}*|собак\p{L}*|собачк\p{L}*|цуцен\p{L}*|цуцик\p{L}*|пес|пса|псу|песик\p{L}*|тварин\p{L}*|улюблен(?:ець|ця|цю|цем|цеві)|крол(?:ик\p{L}*|ь|я|ю|ів|енят\p{L}*)|папуг\p{L}*)$E""" +
            """|$B(?:коты|котят\p{L}*|котён\p{L}*|котен\p{L}*|щен(?:ок|ка|ку|ки|ят\p{L}*)|пёс|питом(?:ец|ц\p{L}*)|животн(?:ое|ого|ому|ые|ых)|крол(?:ика|ику|ики|ь)|попуга\p{L}*)$E""" +
            """|$B(?:cat|cats|kitten|kittens|kitty|dog|dogs|puppy|puppies|pet|pets|rabbit|bunny|parrot)$E""" +
            """|$B(?:Katze|Katzen|Kater|Kätzchen|Hund|Hunde|Hundes|Hündin|Welpe|Haustier|Kaninchen)$E""" +
            """|$B(?:gat(?:o|a|os|ito|ita)|perr(?:o|a|os|ito|ita)|mascotas?|cachorr[oa]|conejo)$E""",
        options
    )

    // Той, хто з'їв, — лише в називному відмінку: «кіт доньки з'їв» не про доньку.
    private val humanEater = Regex(
        """$B(?:дитина|дитинка|дитя|малюк|малюя|син|синок|донька|дочка|донечка|доня|онук|онука|хлопчик|дівчинка|немовля|чоловік|дружина|мама|тато|бабуся|дідусь|брат|сестра|я|ми)$E""" +
            """|$B(?:реб[её]нок|малыш|сын|дочь|девочка|мальчик|внук|внучка|муж|жена|мы)$E""" +
            """|$B(?:child|children|kid|kids|baby|toddler|son|daughter|infant|grandson|granddaughter|grandchild|husband|wife|year[ -]old|month[ -]old|I|we)$E""" +
            """|$B(?:Kind|Kinder|Kleinkind|Sohn|Tochter|Enkel|Enkelin|Säugling|ich|wir)$E""" +
            """|$B(?:niñ[oa]s?|bebé|hij[oa]s?|niet[oa]s?|peque|yo|me (?=comí|tragué))""",
        options
    )
    private val animalEater = Regex(
        """$B(?:кіт|котик|коти|кошеня|кішка|кішечка|киця|кицька|собака|собачка|цуценя|цуцик|пес|песик|тварина|улюбленець|кролик|кроля|папуга)$E""" +
            """|$B(?:кот|котик|коты|кошка|кошечка|кот[её]нок|щенок|п[её]с|питомец|животное|кролик|попугай)$E""" +
            """|$B(?:cat|cats|kitten|kittens|kitty|dog|dogs|puppy|puppies|pet|pets|rabbit|bunny|parrot)$E""" +
            """|$B(?:Katze|Katzen|Kater|Kätzchen|Hund|Hunde|Hündin|Welpe|Haustier|Kaninchen)$E""" +
            """|$B(?:gat(?:o|a|os|ito|ita)|perr(?:o|a|os|ito|ita)|mascotas?|cachorr[oa]|conejo)$E""",
        options
    )

    // «2 year old cat» — це про кота, а не про дитину.
    private val animalAge = Regex("""$B(?:year|month)[ -]old(?=\s+(?:\p{L}+\s+)?(?:cat|dog|kitten|puppy|rabbit|bunny|parrot)$E)""", options)
    // «Кіт моєї доньки», «Michi de mi hijo» — людина тут лише господар.
    private val owner = Regex("""$B(?:of|de|meiner|meines|der|des)(?:\s+(?:my|our|the|mi|mis|tu|su))?\s+$""", options)
    // Між «хто» і «що зробив» не має бути іншої дійової особи чи переказу.
    private val otherActor = Regex(
        """$B(?:що|як|а|але|і|та|бачи\p{L}*|бачу|каже|сказа\p{L}*|думаю|дав|дала|что|как|но|и|видел\p{L}*|вижу|говорит|дал|дала|that|how|and|but|saw|see|sees|said|says|think|thinks|found|let|gave|wie|dass|und|aber|sah|sieht|sagt|que|como|y|pero|vio|veo|dice|creo)$E""",
        options
    )
    private val thirdPerson = Regex("""$B(?:він|вона|воно|вони|он|она|оно|они|he|she|it|they|er|sie|es|él|ella)$E""", options)
    private val selfWord = Regex("""я|ми|мы|I|we|ich|wir|yo|me """, options)
    private val pronounStart = Regex("""^\s*(?:він|вона|воно|он|она|оно|he|she|er|sie|él|ella)$E""", options)
    private val word = Regex("""[\p{L}'-]+""")
    private val article = setOf("a", "an", "the", "ein", "eine", "einen", "einem", "einer", "der", "die", "das", "den", "dem")

    private val action = Regex(
        """$B(?:з['’ʼ]?ї(?:в|ла|ло|ли|сть|дає|дають|сти)|по(?:їв|їла|їли)|пожува\p{L}*|жує|жують|проковтн\p{L}*|ковтн\p{L}*|лизн\p{L}*|облиза\p{L}*|гризе|гриз(?:ла|ли)?|(?:по|від|над)гриз\p{L}*|надкус\p{L}*|вкуси\p{L}*|випи(?:в|ла|ло|ли)|отрув?ї\p{L}*|отруєн(?:ня|ий|а)|їсть|їдять|їла|їли|об['’ʼ]?ї(?:в|ла|дає)|обгриз\p{L}*|згриз\p{L}*|нажер\p{L}*|зжер\p{L}*|куснув|куснула|спробува(?:в|ла) (?:на смак|лист\p{L}*|ягод\p{L}*|квіт\p{L}*)|смокта\p{L}*|їв|наї(?:в|ла|ло|ли)(?:ся|сь)?|жува(?:в|ла|ло|ли)|лиз(?:ав|ала|ало|али)|лиж(?:е|уть)|куса(?:в|ла|ло|ли|є|ють)|гризуть|(?:у|в|до|з|із|зі) рот(?:а|і|у|ик\p{L}*)?)$E""" +
            """|$B(?:(?:съ|по)ел[аио]?|съест|пожева\p{L}*|жу[её]т|прогло\p{L}*|облиз\p{L}*|лизнул\p{L}*|грыз(?:ет|ла|ли)?|(?:по|от|над)грыз\p{L}*|откус\p{L}*|выпил[аио]?|отравил\p{L}*|отравлени\p{L}*|ест|едят|ела?|наел(?:ся|ась)|сожрал\p{L}*|обгрыз\p{L}*|сгрыз\p{L}*|объел\p{L}*|ели|наелись|жева(?:л|ла|ло|ли)|лиза(?:л|ла|ло|ли)|лиж(?:ет|ут)|куса(?:л|ла|ло|ли|ет|ют)|грыз(?:ло|ут)|в рот(?:ик)?|во рту|изо рта)$E""" +
            """|$B(?:ate|eaten|eats|eating|chew(?:ed|s|ing)?|swallow(?:ed|s|ing)?|lick(?:ed|s|ing)?|nibbl(?:ed|es|ing)|bitten|bit into|bit (?:a|the|my)|drank|poisoned|ingest(?:ed|s|ing)?|consum(?:ed|es|ing)|got into (?:the|a|my|our)|munch(?:ed|es|ing)?|biting|bites|gnaw(?:ed|s|ing)?|(?:in|into|from|out of) (?:her|his|its|their|my|the) mouth)$E""" +
            """|$B(?:gegessen|gefressen|frisst|gekaut|kaut|verschluckt|geschluckt|geleckt|abgebissen|angeknabbert|geknabbert|getrunken|vergiftet|isst|aß|fraß|gebissen|knabbert|angefressen|aufgefressen|zerkaut|gelutscht|kaute|leckte|leckt|knabberte|biss|beißt|aßen|fraßen|schluckte|(?:in den|ins|im|aus dem) (?:Mund|Maul))$E""" +
            """|$B(?:com(?:ió|ido|iendo)|mastic\p{L}*|mord(?:ió|ido|isque\p{L}*)|trag(?:ó|ado)|lami(?:ó|do)|bebi(?:ó|do)|envenen\p{L}*|intoxic\p{L}*|$B(?:gat[oa]|perr[oa]|niñ[oa]|bebé|hij[oa]|mascota|conejo)\s+(?:se\s+)?come$E|$B(?:ingiri(?:ó|do)|chup(?:ó|ado)|probó|comía|mordía|lamía|lamiendo|mordiendo|mordisque\p{L}*)$E|en la boca|$B(?:comí|tragué)$E)""",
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
    private val negated = Regex(
        """$B(?:не|ніколи|никогда|not|never|doesn't|didn't|nicht|nie|no|nunca)$E\s+(?:(?:la|lo|han|ha|have|has)\s+){0,2}(?:${action.pattern})""",
        options
    )

    // Зайве попередження — дрібниця, пропущене — біда. Тому відповідь моделі вважається достатньою, лише коли
    // в одному реченні є все: пряме «телефонуй», до кого, «негайно» — і жодного заперечення чи умови.
    private val medicalContact = Regex(
        """$B(?:ветеринар\p{L}*|лікар(?:я|ю|ем|ні|ню)?|врач(?:а|у|ом)?|токсикол\p{L}*|швидк\p{L}* допомог\p{L}*|скор\p{L}* помощ\p{L}*|vets?|veterinarian|doctor|poison (?:control|centre|center)|\p{L}*tierarzt\p{L}*|giftnotruf|giftzentrale|arzt|ärztin|veterinari\p{L}*|médic[oa]|toxicol\p{L}*)$E""",
        options
    )
    private val contactNow = Regex(
        """$B(?:(?:за|по)?(?:телефонуй|дзвони)(?:те)?|звер(?:нися|ніться|тайся|тайтеся)|зв'яжи\p{L}*|(?:від|за|по)?вез(?:и|іть)|виклич(?:те)?|їдь(?:те)?""" +
            """|(?:по)?звони(?:те)?|обрати(?:сь|тесь)|обращай(?:ся|тесь)|свяжи\p{L}*|(?:от)?вези(?:те)?|вызови(?:те)?|вызывай(?:те)?""" +
            """|call|phone|contact|take|ruf(?:e|en)?|kontaktier\p{L}*|bring(?:e|en)?|fahr(?:e|en)?|wende|llam[ae]|contact[ae]|acud[ae]|llev[ae]\p{L}*)$E""",
        options
    )
    private val urgent = Regex(
        """$B(?:негайно|одразу|відразу|зараз|терміново|якнайшвидше|невідкладно|немедленно|сразу|сейчас|срочно|как можно скорее|immediately|right away|straight away|now|at once|urgently|asap|as soon as possible|sofort|umgehend|jetzt|unverzüglich|dringend|inmediatamente|de inmediato|enseguida|ahora|ya|urgente\p{L}*|cuanto antes)$E""",
        options
    )
    private val negatedOrConditional = Regex(
        """$B(?:не|ні|нема|немає|жодн\p{L}*|ніколи|без|навряд|якщо|якби|коли|лише|тільки|можеш|можете|можна|нет|никогда|вряд|если|когда|только|можешь|можете|можно""" +
            """|no|not|never|without|cannot|\p{L}+n't|if|when|unless|only|in case|can|could|may|might""" +
            """|nicht|kein\p{L}*|nie|niemals|ohne|wenn|falls|sollte\p{L}*|nur|kannst|können|sin|nunca|tampoco|si|cuando|s[oó]lo|solamente|puedes?)$E""",
        options
    )

    private fun straightApostrophes(text: String) = text.replace(Regex("[’ʼ‘`´′]"), "'")

    private fun sendsToMedicalHelp(reply: String): Boolean =
        straightApostrophes(reply).split(Regex("""[.!?;\n]+""")).any {
            medicalContact.containsMatchIn(it) && contactNow.containsMatchIn(it) &&
                urgent.containsMatchIn(it) && !negatedOrConditional.containsMatchIn(it)
        }

    /** Імʼя (кличка) посеред фрази: велика літера не на початку речення й не після артикля. */
    private fun hasName(words: List<String>): Boolean = words.indices.any { i ->
        words[i].first().isUpperCase() && words[i] != "I" && words.getOrNull(i - 1)?.lowercase() !in article
    }

    private fun meantSentences(text: String): List<String> {
        val meant = negated.replace(pestAte.replace(straightApostrophes(text), " "), " ")
        return animalAge.replace(meant, " ").split(Regex("""[.!?;\n]+""")).filter { it.isNotBlank() }
    }

    /** Чи стоїть [eater] перед дією без інших дійових осіб між ними. */
    private fun eats(sentence: String, eater: Regex): Boolean = eater.findAll(sentence).any { who ->
        if (owner.containsMatchIn(sentence.substring(0, who.range.first))) return@any false
        action.findAll(sentence).any { what ->
            val start = what.range.first
            val end = who.range.last + 1
            val gap = if (start > end) sentence.substring(end, start) else ""
            val words = word.findAll(gap).map { it.value }.toList()
            start >= who.range.first && words.size <= 4 && !otherActor.containsMatchIn(gap) && !hasName(words) &&
                !(selfWord.matches(who.value) && thirdPerson.containsMatchIn(gap))
        }
    }

    private fun clearAudience(sentences: List<String>): Audience {
        // «Моя дитина. Вона з'їла листок».
        val joined = sentences.mapIndexed { i, sentence ->
            if (i > 0 && pronounStart.containsMatchIn(sentence)) {
                sentences[i - 1] + " " + sentence.trim().replaceFirstChar { it.lowercase() }
            } else sentence
        }
        val human = joined.any { eats(it, humanEater) }
        val animal = joined.any { eats(it, animalEater) }
        return when {
            human && !animal && sentences.none { anyAnimal.containsMatchIn(it) } -> Audience.HUMAN
            animal && !human && sentences.none { anyHuman.containsMatchIn(it) } -> Audience.ANIMAL
            else -> Audience.UNKNOWN
        }
    }

    /**
     * Дитина/людина чи тварина. Звужуємо лише коли це ясно: помилка тут відправила б не туди.
     * Репліка без дії («а що тепер?») бере відповідь із попередніх.
     */
    fun audience(question: String, earlier: List<String> = emptyList()): Audience {
        val now = meantSentences(question)
        val own = clearAudience(now)
        val followUp = own == Audience.UNKNOWN &&
            now.none { action.containsMatchIn(it) || anyHuman.containsMatchIn(it) || anyAnimal.containsMatchIn(it) } &&
            now.none { sentence -> hasName(word.findAll(sentence).map { it.value }.toList().drop(1)) }
        return if (followUp) clearAudience(earlier.takeLast(3).flatMap { meantSentences(it) }) else own
    }

    /** Суворе розпізнавання — для тривоги поверх відповіді, яка вціліла. */
    fun isExposure(question: String): Boolean {
        val meant = negated.replace(pestAte.replace(straightApostrophes(question), " "), " ")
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
     * Інакше відповідь лишається, а якщо в ній нема прямого «негайно телефонуй лікарю чи ветеринару», — допомога стає на початку.
     */
    fun guard(
        reply: String,
        question: String,
        language: String,
        replaced: Boolean,
        earlier: List<String> = emptyList(),
        /** The chat was opened from the poisoning screen: every message there is about an exposure. */
        poisonChat: Boolean = false
    ): String {
        val help = { emergency(language, audience(question, earlier)) }
        return when {
            replaced && (poisonChat || isExposure(question) || earlier.takeLast(3).any { isExposure(it) }) -> help()
            replaced || !(poisonChat || isExposure(question)) || sendsToMedicalHelp(reply) -> reply
            else -> help() + "\n\n" + reply
        }
    }

    fun emergency(language: String, audience: Audience = Audience.UNKNOWN): String {
        val texts = when (LiaResponseValidator.normalizeLanguage(language)) {
            "uk" -> Triple(
                "Це може бути отруєння, тож дій зараз. Якщо це людина — телефонуй лікарю чи в токсикологічну службу, якщо тварина — ветеринару. Важко дихати чи ковтати, сильний набряк, судоми або непритомність — одразу екстрена допомога (112 у Європі). Якщо це безпечно, прибери залишки рослини з рота. Не викликай блювання й нічого не давай без поради лікаря. Покажи лікарю рослину або її фото.",
                "Це може бути отруєння, тож дій зараз. Телефонуй лікарю чи в токсикологічну службу. Важко дихати чи ковтати, сильний набряк, судоми або непритомність — одразу екстрена допомога (112 у Європі). Якщо це безпечно, прибери залишки рослини з рота. Не викликай блювання й нічого не давай без поради лікаря. Покажи лікарю рослину або її фото.",
                "Це може бути отруєння, тож дій зараз. Телефонуй ветеринару. Важко дихати чи ковтати, сильний набряк, судоми або непритомність — одразу вези тварину в невідкладну ветеринарну допомогу. Якщо це безпечно, прибери залишки рослини з пащі. Не викликай блювання й нічого не давай без поради ветеринара. Покажи ветеринару рослину або її фото."
            )
            "ru" -> Triple(
                "Это может быть отравление, действуй сейчас. Если это человек — звони врачу или в токсикологическую службу, если животное — ветеринару. Трудно дышать или глотать, сильный отёк, судороги или обморок — сразу экстренная помощь (112 в Европе). Если это безопасно, убери остатки растения изо рта. Не вызывай рвоту и ничего не давай без совета врача. Покажи врачу растение или фото.",
                "Это может быть отравление, действуй сейчас. Звони врачу или в токсикологическую службу. Трудно дышать или глотать, сильный отёк, судороги или обморок — сразу экстренная помощь (112 в Европе). Если это безопасно, убери остатки растения изо рта. Не вызывай рвоту и ничего не давай без совета врача. Покажи врачу растение или фото.",
                "Это может быть отравление, действуй сейчас. Звони ветеринару. Трудно дышать или глотать, сильный отёк, судороги или обморок — сразу вези животное в неотложную ветеринарную помощь. Если это безопасно, убери остатки растения из пасти. Не вызывай рвоту и ничего не давай без совета ветеринара. Покажи ветеринару растение или фото."
            )
            "de" -> Triple(
                "Das kann eine Vergiftung sein, handle jetzt. Bei einem Menschen ruf einen Arzt oder den Giftnotruf an, bei einem Tier die Tierarztpraxis. Bei Atem- oder Schluckbeschwerden, starker Schwellung, Krämpfen oder Bewusstlosigkeit sofort den Notruf wählen (112 in Europa). Wenn es gefahrlos geht, entferne Pflanzenreste aus dem Mund. Kein Erbrechen auslösen und ohne ärztlichen Rat nichts eingeben. Zeig dort die Pflanze oder ein Foto.",
                "Das kann eine Vergiftung sein, handle jetzt. Ruf einen Arzt oder den Giftnotruf an. Bei Atem- oder Schluckbeschwerden, starker Schwellung, Krämpfen oder Bewusstlosigkeit sofort den Notruf wählen (112 in Europa). Wenn es gefahrlos geht, entferne Pflanzenreste aus dem Mund. Kein Erbrechen auslösen und ohne ärztlichen Rat nichts eingeben. Zeig dort die Pflanze oder ein Foto.",
                "Das kann eine Vergiftung sein, handle jetzt. Ruf die Tierarztpraxis an. Bei Atem- oder Schluckbeschwerden, starker Schwellung, Krämpfen oder Bewusstlosigkeit bring das Tier sofort in den tierärztlichen Notdienst. Wenn es gefahrlos geht, entferne Pflanzenreste aus dem Maul. Kein Erbrechen auslösen und ohne tierärztlichen Rat nichts eingeben. Zeig dort die Pflanze oder ein Foto."
            )
            "es" -> Triple(
                "Puede ser una intoxicación, actúa ya. Si es una persona, llama a un médico o a un servicio de toxicología; si es un animal, al veterinario. Si cuesta respirar o tragar, hay mucha hinchazón, convulsiones o pérdida de conocimiento, llama a emergencias (112 en Europa, 911 en EE. UU.). Si es seguro, retira los restos de planta de la boca. No provoques el vómito ni des nada sin consejo médico. Enseña la planta o una foto.",
                "Puede ser una intoxicación, actúa ya. Llama a un médico o a un servicio de toxicología. Si cuesta respirar o tragar, hay mucha hinchazón, convulsiones o pérdida de conocimiento, llama a emergencias (112 en Europa, 911 en EE. UU.). Si es seguro, retira los restos de planta de la boca. No provoques el vómito ni des nada sin consejo médico. Enseña la planta o una foto.",
                "Puede ser una intoxicación, actúa ya. Llama al veterinario. Si cuesta respirar o tragar, hay mucha hinchazón, convulsiones o pérdida de conocimiento, lleva al animal de inmediato a urgencias veterinarias. Si es seguro, retira los restos de planta de la boca. No provoques el vómito ni des nada sin consejo del veterinario. Enseña la planta o una foto."
            )
            else -> Triple(
                "This could be poisoning, so act now. For a person, call a doctor or poison control; for an animal, call a vet. Trouble breathing or swallowing, heavy swelling, seizures or fainting mean emergency services right away (112 in Europe, 911 in the US). If it is safe to do so, remove plant pieces from the mouth. Do not induce vomiting or give anything without medical advice. Show them the plant or a photo.",
                "This could be poisoning, so act now. Call a doctor or poison control. Trouble breathing or swallowing, heavy swelling, seizures or fainting mean emergency services right away (112 in Europe, 911 in the US). If it is safe to do so, remove plant pieces from the mouth. Do not induce vomiting or give anything without medical advice. Show them the plant or a photo.",
                "This could be poisoning, so act now. Call a vet. Trouble breathing or swallowing, heavy swelling, seizures or fainting mean an emergency animal clinic right away. If it is safe to do so, remove plant pieces from the mouth. Do not induce vomiting or give anything without veterinary advice. Show them the plant or a photo."
            )
        }
        return when (audience) {
            Audience.UNKNOWN -> texts.first
            Audience.HUMAN -> texts.second
            Audience.ANIMAL -> texts.third
        }
    }
}
