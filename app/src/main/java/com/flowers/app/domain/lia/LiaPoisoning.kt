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
            """|call|phone|contact|take|ruf(?:e|en)?|kontaktier\p{L}*|bring(?:e|en)?|fahr(?:e|en)?|wende|wenden|llam[ae]|contact[ae]|acud[ae]|llev[ae]\p{L}*""" +
            """|негайно(?= до (?:ветеринара|лікаря)$E)|немедленно(?= к (?:ветеринару|врачу)$E))$E""",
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

    // Власник: порад першої допомоги Лія не дає — лише чим небезпечно і куди звернутися. Промт це просить,
    // а тут прибираємо речення, у яких модель усе ж порадила. Догляд за рослиною («промий листя») і опис
    // небезпеки («може викликати блювання») лишаються: дія рахується лише разом із тілом, людиною чи твариною.
    private const val BODY =
        """$B(?:рот(?:а|і|у|ик\p{L}*|ову)?|рта|рту|пащ\p{L}*|пасть|пасти|губ\p{L}*|шкір\p{L}*|кож[уиае]|оч(?:і|ей|ами)|глаз\p{L}*|рук(?:и|ами)?|лапи|лапы""" +
            """|mouth|lips|skin|eyes|hands|paws|Mund|Maul|Lippen|Haut|Augen|Hände|Pfoten|boca|labios|piel|ojos|manos|patas)$E"""
    private const val BEING =
        """$B(?:дит\p{L}*|малюк\p{L}*|кіт|кота|коту|котом|котик\p{L}*|кішк\p{L}*|собак\p{L}*|пес|пса|псу|тварин\p{L}*|ним|нею|ребен\p{L}*|ребён\p{L}*|кот[ау]?|кошк\p{L}*|животн\p{L}*""" +
            """|child|kid|baby|cat|dog|pet|animal|him|her|them|Kind|Katze|Hund|Tier|niñ[oa]|bebé|gat[oa]|perr[oa]|animal)$E"""

    // Дія над тілом: мити, витирати, прибирати з рота, прикладати холод.
    private val bodyAction = Regex(
        """$B(?:(?:про|с|ви)?полощ|прополос|сполосн|промий|промой|промити|промыт|протри|протрі|протер|умий|умой|помий|помити|вимий|вымой|вымыт|помой|змий|змити|смой|смыт""" +
            """|прибери|приберіть|прибрати|забер|очист|почист|видали|видаліть|убери|уберите|удали|удалите|витягн|вийм|вынь|вытащ|прикла|прилож)\p{L}*""" +
            """|$B(?:rinse|wash|wipe|flush|remove|take out|apply|spül|ausspül|abspül|wasch|abwasch|wisch|auswisch|entfern|kühl)\p{L}*""" +
            """|$B(?:clear|clearing|hol|hole|leg|lege|legen|pon|ponle|ponga)$E""" +
            """""" +
            """|$B(?:enjuag|enju[aá]g|límpi|limpi|lava|láva|lave|lávele|retir|quit|saca|sáca|saque|sáque|aplica|apliqu)\p{L}*""",
        options
    )
    private val bodyPart = Regex(BODY, options)
    // «Спостерігай за котом», але не «стеж за вологістю».
    private val watching = Regex(
        """$B(?:контролюй|контролюйте|спостерігай|спостерігайте|стеж|стежте|наблюдай|наблюдайте|следи|следите|контролируй|контролируйте|monitor|watch|keep an eye|beobacht\p{L}*|vigil[ae]\p{L}*|observ[ae]\p{L}*)$E""",
        options
    )
    private val being = Regex(BEING, options)
    // Напоїти чи нагодувати: поза реплікою про випадок рахується, лише коли названо, кого («дай коту води»).
    private val giving = Regex(
            """$B(?:дай|дайте|давай|давайте|запропонуй|запропонуйте|предложи|предложите)$E(?![^.!?\n]{0,40}(?:рослин|растен|ґрунт|грунт|почв|земл))[^.!?\n]{0,40}$B(?:вод[иуы]|пити|пить|їсти|їжу|еду|есть|лід|льоду|лед|льда)$E""" +
            """|$B(?:give|offer)$E(?![^.!?\n]{0,40}(?:plant|soil))[^.!?\n]{0,40}$B(?:water|drink|ice|food|anything)$E""" +
            """|$B(?:gib|geben)$E(?![^.!?\n]{0,40}(?:Pflanze|Erde))[^.!?\n]{0,40}$B(?:Wasser|Eis|Essen|nichts)$E""" +
            """|$B(?:da|dale|dar|des|dé|déle|ofrece|ofrécele|ofrezca)$E(?![^.!?\n]{0,40}(?:planta|tierra))[^.!?\n]{0,40}$B(?:agua|hielo|comida|nada)$E""",
        options
    )
    // Напої, ліки, блювання, холод — порада сама по собі.
    private val treatment = Regex(
        // пиття, їжа
        """$B(?:випити|випий\p{L}*|выпить|выпей\p{L}*|попити|попить|напої|напоїти|напоїть|напои|напоить|напоите|молок[оау]|молоком|ковт(?:ок|ки)|глот(?:ок|ки))$E""" +
            """|$B(?:sips?|milk|Milch|Schluck\p{L}{0,2} Wasser|leche|sorbos?)$E""" +
            """|$B(?:drink|trinken|beber)$E|$B(?:ofrécele|ofrézcale)$E[^.!?\n]{0,30}$B(?:agua|beber)$E""" +
            // ліки
            """|$B(?:активован|активированн|сорбент|ентеросорб|энтеросорб|charcoal|Aktivkohle|carbón activado|antihistamin|антигістамін|антигистамин)""" +
            """|$B(?:не|нельзя)$E[^.!?\n]{0,30}$B(?:ліків|ліки|лекарств\p{L}*)$E""" +
            """|$B(?:give|take)$E[^.!?\n]{0,40}$B(?:medication|medicine)s?$E|$B(?:Medikament\p{L}*|medicamentos?)$E""" +
            // блювання: лише наказ або заборона, бо «може викликати блювання» — це опис небезпеки
            """|$B(?:викликай|викликайте|виклич|викличте|провокуй|провокуйте|спровокуй|спровокуйте|вызывай|вызывайте|вызови|вызовите|провоцируй|провоцируйте|спровоцируй|спровоцируйте)$E[^.!?\n]{0,30}$B(?:блюв|рвот)""" +
            """|$B(?:не|нельзя)$E (?:(?:самостійно|сам|сама|самі|намагайся|намагайтеся|пробуй|пробуйте|треба|можна|слід|варто|самостоятельно|сами|пытайся|пытайтесь|надо|нужно) )*""" +
            """(?:викликати|спровокувати|провокувати|викликайте|вызывать|вызвать|спровоцировать|провоцировать)$E[^.!?\n]{0,30}$B(?:блюв|рвот)""" +
            """|$B(?:блюв\p{L}*|рвот\p{L}*)$E[^.!?\n]{0,20}$B(?:не)$E[^.!?\n]{0,20}$B(?:виклика|провоку|вызыва|провоциру)""" +
            """|$B(?:do not|don't|never)$E (?:try to )?(?:induce|make)$E[^.!?\n]{0,30}$B(?:vomit|throw up)|$B(?:induce vomiting)""" +
            """|$B(?:kein|keine|nicht|nicht zum)$E Erbrechen|$B(?:nicht zum)$E[^.!?\n]{0,10}Erbrechen|Erbrechen (?:auslösen )?(?:nicht)$E|$B(?:nicht|niemals|nie)$E,? (?:das )?Erbrechen|$B(?:niemals|nie)$E[^.!?\n]{0,10}Erbrechen""" +
            """|$B(?:no|nunca)$E (?:(?:se|le|la|lo|les|debe|debes|intentes|intente) )*(?:provo|induz|induc)\p{L}*[^.!?\n]{0,20}vómito""" +
            // промивання шлунка та наказ викликати блювання
            """|$B(?:промий|промийте|промити|промой|промойте|промыть)$E[^.!?\n]{0,30}$B(?:шлун|желуд)""" +
            """|$B(?:rinse|wash|flush|pump)$E[^.!?\n]{0,30}$B(?:stomach)$E""" +
            """|$B(?:spül\p{L}*)$E[^.!?\n]{0,30}$B(?:Magen)$E|$B(?:lösen Sie)$E[^.!?\n]{0,30}$B(?:Erbrechen)$E""" +
            """|$B(?:lave|lava|lávele)$E[^.!?\n]{0,30}$B(?:estómago)$E""" +
            """|$B(?:provoque|provóquele|induzca)$E[^.!?\n]{0,30}$B(?:vómito)""" +
            // холод і самі слова про першу допомогу
            """|$B(?:холодн\p{L}* компрес\p{L}*|холодн\p{L}* компресс\p{L}*|cold compress|kalt\p{L}* (?:Kompresse|Umschl\p{L}*)|compresa fría)""" +
            """|$B(?:перш(?:а|ої|у) допомог\p{L}*|перв(?:ая|ой|ую) помощ\p{L}*|first aid|Erste[- ]Hilfe|primeros auxilios)""",
        options
    )

    // Заголовок без порад під ним прибираємо теж, але сам він порадою не вважається.
    private val adviceHeading = Regex(
        """^\s*(?:що (?:зробити|робити)|что (?:сделать|делать)|what to do|was (?:jetzt )?tun|qué hacer)[^.!?\n]{0,20}:\s*$""",
        options
    )
    // Чесне «порад першої допомоги не даю» — не порада (Власник). Лише ціле речення: з «але дайте води» воно зникає.
    private val noAdvice = Regex(
        """^\s*(?:порад(?:и)? (?:щодо |з |про )?першої допомоги (?:я )?не (?:даю|надаю)""" +
            """|(?:я )?не (?:даю|надаю) порад(?:и)? (?:щодо |з |про )?першої допомоги""" +
            """|(?:советов|рекомендаций) (?:по|о) первой помощи (?:я )?не даю|я не даю (?:советов|рекомендаций) (?:по|о) первой помощи""" +
            """|I (?:don't|do not|can't|cannot) (?:give|provide|offer) (?:any )?first aid (?:advice|tips)""" +
            """|no (?:doy|ofrezco) (?:consejos|indicaciones) (?:de|sobre) primeros auxilios""" +
            """|(?:ich gebe )?keine (?:Ratschläge|Tipps|Anleitungen) zur Erste[n]?[- ]Hilfe(?: gebe ich)?)(?:[.!]?\s*$|\s*[—–,;-]\s*)""",
        options
    )

    private fun isFirstAid(sentence: String, now: Boolean): Boolean {
        val text = straightApostrophes(sentence)
        noAdvice.find(text)?.let { refusal ->
            val rest = text.substring(refusal.range.last + 1)
            return rest.isNotBlank() && isFirstAid(rest, now)
        }
        return treatment.containsMatchIn(text) ||
            giving.containsMatchIn(text) && (now || being.containsMatchIn(text) || bodyPart.containsMatchIn(text)) ||
            bodyAction.containsMatchIn(text) && bodyPart.containsMatchIn(text) ||
            watching.containsMatchIn(text) && being.containsMatchIn(text)
    }

    private val sentenceEnd = Regex("""(?<=[.!?…:])[ \t]+""")

    private fun withoutFirstAid(reply: String, now: Boolean): String = reply.split('\n').mapNotNull { line ->
        if (line.isBlank()) return@mapNotNull line
        line.split(sentenceEnd).filterNot { isFirstAid(it, now) || adviceHeading.containsMatchIn(it) }
            .joinToString(" ").takeIf { rest -> rest.any { it.isLetter() } }
    }.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()

    private fun sendsToMedicalHelp(reply: String): Boolean =
        straightApostrophes(reply).split(Regex("""[.!?;\n]+""")).map { noAdvice.replaceFirst(it, "") }.any {
            medicalContact.containsMatchIn(it) && contactNow.containsMatchIn(it) &&
                urgent.containsMatchIn(it) && !negatedOrConditional.containsMatchIn(it)
        }

    // Звужуємо лише фрази простої будови «хто — з'їв — що». Усе незнайоме (ще одна дійова особа, кличка,
    // заперечення, «і я теж») дає UNKNOWN: назвати зайвого не страшно, а не назвати потрібного — біда.
    private const val HUMANS =
        """дитина|дитинка|дитя|малюк|син|синок|донька|дочка|донечка|доня|онук|онука|немовля|чоловік|дружина|я""" +
            """|реб[её]нок|малыш|сын|дочь|внук|внучка|муж|жена""" +
            """|child|kid|baby|toddler|son|daughter|infant|grandson|granddaughter|husband|wife|I""" +
            """|Kind|Kleinkind|Sohn|Tochter|Säugling|ich""" +
            """|niñ[oa]|bebé|hij[oa]|niet[oa]|yo|me(?= comí| tragué)"""
    private const val ANIMALS =
        """кіт|котик|кошеня|кішка|киця|кицька|собака|собачка|цуценя|цуцик|пес|песик""" +
            """|кот|кошка|кот[её]нок|щенок|п[её]с""" +
            """|cat|kitten|kitty|dog|puppy""" +
            """|Katze|Kater|Kätzchen|Hund|Hündin|Welpe""" +
            """|gat(?:o|a|ito|ita)|perr(?:o|a|ito|ita)|cachorr[oa]"""
    private const val MODIFIER =
        """мій|моя|моє|наш(?:а|е)?|маленьк(?:а|ий|е)|дворічн\p{L}+|трирічн\p{L}+|\d+[ -]?річн\p{L}+""" +
            """|мой|мо[её]|маленьк(?:ая|ий|ое)|двухлетн\p{L}+""" +
            """|my|our|the|a|little|small|male|female|\d+[ -](?:year|month)s?[ -]old""" +
            """|mein(?:e)?|unser(?:e)?|der|die|das|ein(?:e)?|klein(?:e|er|es)?""" +
            """|mi|nuestr[oa]|el|la|un|una|pequeñ[oa]"""
    // Усе, що може стояти після дієслова (чи між «hat» і дієсловом), — теж лише з переліку: частини та назви рослин.
    private const val DET =
        """a|an|the|my|our|some|one|свій|свою|мій|мою|наш|нашу|один|одну|свой|свою|мой|мою|нашу|одну""" +
            """|ein|eine|einen|einem|einer|der|die|das|den|dem|mein|meine|meinen|meiner|unser|unsere|unserer|una?|el|la|mi|nuestr[oa]"""
    private const val PART =
        """лист(?:ок|ка|очок|очка|я|ик|ика|ья)?|ягод[уиа]?|ягідк[уи]|квіт(?:ку|ка|ки|очку)|цвет(?:ок|ка|очек)|насінин[уа]|семечко|семя""" +
            """|цибулин[уа]|луковиц[уа]|стебл[оа]|стебель|рослину|растение|вазон|leaf|leaves|berry|berries|flower|petal|seed|bulb|stem|plant""" +
            """|Blatt|Blätter|Beere|Blüte|Samen|Zwiebel|Pflanze|hojas?|baya|flor|semilla|bulbo|planta"""
    private const val NAME =
        """(?:лілі|лили|дифенбах|диффенбах|монстер|олеандр|саговник|плющ|спатифіл|спатифилл|фікус|фикус|нарцис|тюльпан|пуансеті|пуансетти|філодендрон|филодендрон)\p{L}{0,4}""" +
            """|алое|алоэ|lily|lilies|dieffenbachia|pothos|oleander|sago palm|aloe|monstera|ivy|philodendron|ficus|daffodil|tulip|poinsettia""" +
            """|Lilie|Efeu|Dieffenbachie|lirio|difenbaquia|potos|adelfa|hiedra"""
    private const val OBJECT =
        """(?:(?:$DET) ){0,2}(?:(?:(?:$NAME) )?(?:$PART)(?: (?:(?:de|of) )?(?:(?:the|a|la|una?) )?(?:$NAME))?|(?:$NAME)(?: (?:$PART))?)"""
    private const val BETWEEN =
        """щойно|тільки що|випадково|здається|вже|щось|взяв|взяла|взяло""" +
            """|только что|случайно|уже|по ошибке|кажется|взял[ао]?""" +
            """|just|accidentally|apparently|has|have|had|is|was just""" +
            """|hat(?: (?:an )?(?:$OBJECT))?|habe(?: (?:an )?(?:$OBJECT))?|gerade|aus Versehen""" +
            """|se|ha|acaba de|accidentalmente"""
    private const val AGE = """\d+[ -](?:year|month)s?[ -]old"""
    private fun statement(eaters: String) = Regex(
        """^(?:(?:$MODIFIER) )*(?:$eaters)(?: (?:$BETWEEN))* (?:${action.pattern}|come|comía)(?: it| $OBJECT)?$""",
        options
    )
    private fun intro(eaters: String) = Regex("""^(?:(?:$MODIFIER) )*(?:$eaters)$""", options)
    private val humanStatement = statement("$HUMANS|$AGE")
    private val animalStatement = statement(ANIMALS)
    private val humanIntro = intro(HUMANS)
    private val animalIntro = intro(ANIMALS)
    private val neutral = Regex(
        """^(?:(?:а|і|and|и|und|y) )?(?:що (?:мені |нам )?(?:тепер )?робити|що тепер|допоможіть|допоможи""" +
            """|что (?:мне |нам )?(?:теперь )?делать|что теперь|помогите""" +
            """|what (?:should|do|can) (?:i|we) do(?: now)?|what now|help(?: me)?""" +
            """|was (?:soll|kann) ich (?:jetzt )?(?:tun|machen)|was (?:jetzt )?tun|was jetzt|hilfe""" +
            """|(?:¿)?qué (?:hago|hacemos)(?: ahora)?|(?:¿)?(?:y )?ahora qué|ayuda)$""",
        options
    )

    private fun chunks(text: String): List<String> = straightApostrophes(text)
        .split(Regex("""[.!?;,:\n()—–]+| - """))
        .map { it.replace(Regex("""\s+"""), " ").trim().trimStart('¿', '¡').trim() }
        .filter { it.isNotEmpty() }

    /** Кого названо в репліці. null — є щось незрозуміле; порожньо — лише «що робити?». */
    private fun victims(text: String): Set<Audience>? {
        val found = mutableSetOf<Audience>()
        for (chunk in chunks(text)) {
            val human = humanStatement.matches(chunk) || humanIntro.matches(chunk)
            val animal = animalStatement.matches(chunk) || animalIntro.matches(chunk)
            when {
                neutral.matches(chunk) -> Unit
                human && !animal -> found += Audience.HUMAN
                animal && !human -> found += Audience.ANIMAL
                else -> return null
            }
        }
        return found
    }

    /**
     * Дитина/людина чи тварина. Звужуємо лише коли це ясно: помилка тут відправила б не туди.
     * «А що тепер?» бере відповідь із попередніх реплік — лише коли всі вони такі ж прості й згодні.
     */
    fun audience(question: String, earlier: List<String> = emptyList()): Audience {
        var found = victims(question) ?: return Audience.UNKNOWN
        if (found.isEmpty()) {
            found = earlier.flatMap { victims(it) ?: return Audience.UNKNOWN }.toSet()
        }
        return found.singleOrNull() ?: Audience.UNKNOWN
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
        val now = poisonChat || isExposure(question)
        val recent = now || earlier.takeLast(3).any { isExposure(it) }
        if (replaced) return if (recent) help() else reply
        // І в наступних репліках про той самий випадок порад першої допомоги не лишаємо.
        val removed = recent && reply.split('\n').any { line -> line.split(sentenceEnd).any { isFirstAid(it, now) } }
        val text = if (removed) withoutFirstAid(reply, now) else reply
        return when {
            text.isEmpty() -> help()
            // Разом із порадою міг зникнути й заклик «телефонуй» — тоді повертаємо його і в наступних репліках.
            !(now || removed) || sendsToMedicalHelp(text) -> text
            else -> help().let { h -> h + "\n\n" + withoutRepeat(text) }.trim()
        }
    }

    private val callFiller = Regex(
        """$B(?:до|к|чи|або|или|и|і|то|to|a|an|the|or|see|go|straight|zum|zur|zu|einem|einer|oder|al|un|o)$E|[^\p{L}]""",
        options
    )

    private fun repeatsRefusal(sentence: String): Boolean {
        val text = straightApostrophes(sentence)
        val refusal = noAdvice.find(text) ?: return false
        var rest = text.substring(refusal.range.last + 1)
        listOf(urgent, contactNow, medicalContact, callFiller).forEach { rest = it.replace(rest, " ") }
        return rest.isBlank()
    }

    private fun withoutRepeat(reply: String): String = reply.split('\n').joinToString("\n") { line ->
        line.split(sentenceEnd)
            .filterNot { repeatsRefusal(it) }
            .joinToString(" ")
    }.replace(Regex("\n{3,}"), "\n\n").trim()

    fun emergency(language: String, audience: Audience = Audience.UNKNOWN): String {
        val texts = when (LiaResponseValidator.normalizeLanguage(language)) {
            "uk" -> Triple(
                "Це може бути небезпечно. Порад щодо першої допомоги я не надаю. Негайно зверніться по допомогу: для людини — до лікаря чи місцевої екстреної служби, для тварини — до ветеринара. Візьміть із собою рослину або її фото.",
                "Це може бути небезпечно. Порад щодо першої допомоги я не надаю. Негайно зверніться до лікаря чи місцевої екстреної служби. Візьміть із собою рослину або її фото.",
                "Це може бути небезпечно. Порад щодо першої допомоги я не надаю. Негайно зверніться до ветеринара. Візьміть із собою рослину або її фото."
            )
            "ru" -> Triple(
                "Это может быть опасно. Советов по первой помощи я не даю. Немедленно обратитесь за помощью: для человека — к врачу или в местную экстренную службу, для животного — к ветеринару. Возьмите с собой растение или его фото.",
                "Это может быть опасно. Советов по первой помощи я не даю. Немедленно обратитесь к врачу или в местную экстренную службу. Возьмите с собой растение или его фото.",
                "Это может быть опасно. Советов по первой помощи я не даю. Немедленно обратитесь к ветеринару. Возьмите с собой растение или его фото."
            )
            "de" -> Triple(
                "Das kann gefährlich sein. Ich gebe keine Ratschläge zur Ersten Hilfe. Wenden Sie sich sofort an Fachleute: bei einem Menschen an einen Arzt oder den örtlichen Notdienst, bei einem Tier an eine Tierarztpraxis. Nehmen Sie die Pflanze oder ein Foto mit.",
                "Das kann gefährlich sein. Ich gebe keine Ratschläge zur Ersten Hilfe. Wenden Sie sich sofort an einen Arzt oder den örtlichen Notdienst. Nehmen Sie die Pflanze oder ein Foto mit.",
                "Das kann gefährlich sein. Ich gebe keine Ratschläge zur Ersten Hilfe. Wenden Sie sich sofort an eine Tierarztpraxis. Nehmen Sie die Pflanze oder ein Foto mit."
            )
            "es" -> Triple(
                "Puede ser peligroso. No doy consejos de primeros auxilios. Acuda de inmediato a pedir ayuda: para una persona, a un médico o al servicio de emergencias local, y para un animal, al veterinario. Lleve la planta o una foto.",
                "Puede ser peligroso. No doy consejos de primeros auxilios. Acuda de inmediato a un médico o al servicio de emergencias local. Lleve la planta o una foto.",
                "Puede ser peligroso. No doy consejos de primeros auxilios. Acuda de inmediato al veterinario. Lleve la planta o una foto."
            )
            else -> Triple(
                "This could be dangerous. I don't give first aid advice. Get help right away: for a person, call a doctor or the local emergency service, for an animal, call a vet. Take the plant or a photo with you.",
                "This could be dangerous. I don't give first aid advice. Call a doctor or the local emergency service right away. Take the plant or a photo with you.",
                "This could be dangerous. I don't give first aid advice. Call a vet right away. Take the plant or a photo with you."
            )
        }
        return when (audience) {
            Audience.UNKNOWN -> texts.first
            Audience.HUMAN -> texts.second
            Audience.ANIMAL -> texts.third
        }
    }
}
