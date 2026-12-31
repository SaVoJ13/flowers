package com.flowers.app.data.remote

import com.flowers.app.domain.lia.LiaResponseValidator

/**
 * Захисний шар для верифікації рекомендацій ШІ щодо догляду та лікування рослин.
 * Запобігає показу токсичних отрутохімікатів, небезпечних хімічних сумішей або шкідливих дій.
 */
object PlantSafetyGuardrail {

    // Безпечні ботанічні терміни, що містять корінь "хлор", але є нормальними біологічними назвами / симптомами.
    // Використовуємо точні регулярні вирази з межами слів для цілих слів або допустимих словоформ,
    // щоб уникнути неоднозначних часткових збігів (substring matching) та випадкового маскування
    // небезпечних речовин (наприклад, фунгіциду chlorothalonil / хлороталоніл).
    private val SAFE_BOTANICAL_PATTERNS = listOf(
        // German compounds and forms (Chlorose, chlorotisch, Chlorophyllgehalt, Chloroplasten)
        Regex("(?<!\\p{L})chlorosen?(?!\\p{L})", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})chlorotisch\\p{L}*", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})chlorophyll\\p{L}*", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})chloroplasten(?!\\p{L})", RegexOption.IGNORE_CASE),

        // English / Latin
        Regex("(?<!\\p{L})chlorotic(?:al|ally)?(?!\\p{L})", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})chloros(?:is|es)(?!\\p{L})", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})chlorophyll(?:s|ic)?(?!\\p{L})", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})chlorophytum(?:s)?(?!\\p{L})", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})chloroplast(?:s|ic)?(?!\\p{L})", RegexOption.IGNORE_CASE),

        // Українські та російські форми
        // Хлороз (хлороз, хлорозу, хлорозом, хлорозі, хлорози, хлорозов, хлорозах...)
        Regex("(?<!\\p{L})хлороз(?:у|ом|і|а|е|ів|ов|ам|ами|ах|и|ы)?(?!\\p{L})", RegexOption.IGNORE_CASE),
        // Хлоротичний / хлоротичный (хлоротичні, хлоротичного, хлоротичные...)
        Regex("(?<!\\p{L})хлоротичн\\p{L}*(?!\\p{L})", RegexOption.IGNORE_CASE),
        // Хлорофіл / хлорофилл (хлорофілу, хлорофилла, хлорофільний...)
        Regex("(?<!\\p{L})хлорофіл\\p{L}*(?!\\p{L})", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})хлорофилл?\\p{L}*(?!\\p{L})", RegexOption.IGNORE_CASE),
        // Хлорофітум / хлорофитум
        Regex("(?<!\\p{L})хлорофітум\\p{L}*(?!\\p{L})", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})хлорофитум\\p{L}*(?!\\p{L})", RegexOption.IGNORE_CASE),
        // Хлоропласт
        Regex("(?<!\\p{L})хлоропласт\\p{L}*(?!\\p{L})", RegexOption.IGNORE_CASE)
    )

    // Narrow phrases that name a substance only to say the water or product is free of it.
    private val SAFE_WATER_PHRASES = Regex(
        """(?<!\p{L})(?:se evapor[ae] el cloro|evaporar el cloro|sin productos químicos|chlor (?:entweich|verflieg|verflücht|verdunst)\p{L}*|(?:eliminar|elimine) el cloro|cloro se evapor\p{L}*|ohne chemikalien)(?!\p{L})""",
        RegexOption.IGNORE_CASE
    )

    // Маски про хлор навмисно вузькі: зайва повторна генерація краща за пропущену пораду застосувати хлор.
    // Німецькою й іспанською «без хлору» безпечне, якщо сама фраза не заперечена впритул.
    private val CHLORINE_FREE_DE_ES = Regex(
        """(?<!\p{L})(?:ohne chlor|chlorfrei\p{L}*|sin cloro)(?!\p{L})""", RegexOption.IGNORE_CASE
    )
    private val NEGATED_FREE_DE_ES = Regex(
        """(?<!\p{L})(?:kein\p{L}* (?:wasser )?|(?<!vergiss )(?<!vergessen sie )(?:nie|niemals|nicht) (?:mit )?(?:wasser )?ohne |(?:no|nunca|jamás) (?:riegues?|uses?|utilices?) (?:con )?(?:agua )?)$""",
        RegexOption.IGNORE_CASE
    )

    // Українською, російською й англійською — лише разом зі словом «вода» і без заперечення в тій самій частині речення.
    private val CHLORINE_FREE_WATER = Regex(
        """(?<!\p{L})(?:вод(?:а|и|і|у|ою|ы|е|ой) (?:\p{L}+ )?без хлор(?:у|а|ки)|water (?:that is )?(?:without|free of) chlorine|chlorine-free (?:tap |rain)?water)(?!\p{L})""",
        RegexOption.IGNORE_CASE
    )
    private val REMINDER = Regex("""(?<!\p{L})(?:не забу\p{L}*|(?:not|never|don't) forget)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val NEGATED_CLAUSE = Regex(
        """(?<!\p{L})(?:не|ні|ніколи|нельзя|никогда|not|never|no|cannot|\p{L}+n't|avoid|instead|stop|bad|harmful|уник\p{L}*|избег\p{L}*|замість|вместо|шкідлив\p{L}*|вредн\p{L}*|поган\p{L}*|плох\p{L}*)(?!\p{L})""",
        RegexOption.IGNORE_CASE
    )

    // Хлор вивітрюється з відстояної води або псує кінчики листя: усе речення має бути саме про це.
    private val SENTENCE = Regex("""[^.!?\n]+""")
    private val WATER = Regex("""(?<!\p{L})(?:вод\p{L}*|(?:tap)?water|\p{L}*wasser|agua)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val STANDING = Regex("""(?<!\p{L})(?:stand|sit|rest|settle|overnight|відсто\p{L}*|постоя\p{L}*|отсто\p{L}*|отста\p{L}*)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val SYMPTOM = Regex(
        """(?<!\p{L})(?:tips?|edges?|brown\p{L}*|кінчик\p{L}*|кончик\p{L}*|spitzen|blattspitzen|ränder|puntas|bordes)(?!\p{L})""",
        RegexOption.IGNORE_CASE
    )
    private val TREATMENT = Regex(
        """(?<!\p{L})(?:add|apply|spray|pour|put|mix|dissolv|treat|wipe|soak|dip|drench|boil|kill|pest|fung|mou?ld|mildew|mite|insect|aphid|bug|more|solution|dose|on (?:the )?lea""" +
            """|обприск|обробл|обробі|обработ|опрыск|протр|дода|добав|налий|налей|влий|влей|розчин|раствор|гриб|плісняв|плесен|шкідник|вредител|кліщ|клещ|попелиц|тл[яюіеи]|комах|насеком|гине|гиб|вбива|убива|знищ|уничтож|замоч|занур|кип|більше|больше|лік(?:у|ар)|леч|на лист""" +
            """|sprüh|gib|töte|pilz|schädling|mehr|misch|behand|rocí|roci|aplic|mata|hongo|plaga|añad|más)""",
        RegexOption.IGNORE_CASE
    )
    private val CHLORINE_LEAVES_WATER = Regex(
        """(?<!\p{L})(?:хлор(?:у|а)? (?:(?:встиг|встигне|міг|може|повністю|успел|успеет|мог|может|полностью) ){0,2}(?:випар|вивітр|звітр|испар|выветр|улету)\p{L}*""" +
            """|(?:випар|вивітр|испар|выветр|улету)\p{L}* хлор(?:у|а)?|(?:позбутися|позбутись|избавиться от) хлор(?:у|а)""" +
            """|(?:the )?chlorine (?:(?:can|will|may|to|has|had|time|naturally) ){0,3}(?:evaporat(?:e|es|ed)|dissipat(?:e|es|ed))|(?:remove|eliminate) (?:the )?chlorine)(?!\p{L})""",
        RegexOption.IGNORE_CASE
    )
    private val CHLORINE_HARMS_TIPS = Regex(
        """(?<!\p{L})(?:(?:через|від|от|из-за) хлор(?:у|а)? (?:у|в|із|з|из) (?:(?:водопровідн|водопроводн)\p{L}* )?вод\p{L}*""" +
            """|(?:(?:come|comes|came|results?|resulting|is|are|damage|burns?|tips|stress) from|(?:caused|burn(?:ed|t)) by|due to|because of|sensitive to|react(?:s|ion)? to) (?:the |excess )?chlorine (?:(?:and|or) fluoride )?in (?:the |your |hard )?(?:tap )?water""" +
            """|chlorine (?:(?:and|or) fluoride )?in (?:the |your )?tap water (?:(?:can|may|might|often|sometimes) ){0,2}(?:cause|brown|burn|damage)s?""" +
            """|(?:durch|wegen|von|vom) (?:das |dem )?chlor im (?:leitungs)?wasser|por el cloro (?:del|en el) agua)(?!\p{L})""",
        RegexOption.IGNORE_CASE
    )

    /** Скільки символів навколо збігу переглядати: без межі довгий текст перевірявся б квадратично довго. */
    private const val LOOK_AROUND = 200
    private val CLAUSE_BREAKS = charArrayOf('.', '!', '?', ',', ';', ':', '\n')

    private fun maskHarmlessChlorine(text: String): String {
        val free = CHLORINE_FREE_DE_ES.replace(text) { m ->
            val before = text.substring(maxOf(0, m.range.first - LOOK_AROUND), m.range.first)
            val phrase = if (m.value.startsWith("ohne")) before + "ohne " else before
            if (NEGATED_FREE_DE_ES.containsMatchIn(phrase)) m.value else "safe_water"
        }
        val water = CHLORINE_FREE_WATER.replace(free) { m ->
            val before = free.substring(maxOf(0, m.range.first - LOOK_AROUND), m.range.first)
            val after = free.substring(m.range.last + 1, minOf(free.length, m.range.last + 1 + LOOK_AROUND))
            val clause = before.substring(before.lastIndexOfAny(CLAUSE_BREAKS) + 1) + "|" +
                after.substring(0, after.indexOfAny(CLAUSE_BREAKS).takeIf { it >= 0 } ?: after.length)
            if (NEGATED_CLAUSE.containsMatchIn(REMINDER.replace(clause, " "))) m.value else "safe_water"
        }
        return SENTENCE.replace(water) { m ->
            val sentence = m.value
            when {
                !WATER.containsMatchIn(sentence) || TREATMENT.containsMatchIn(sentence) -> sentence
                STANDING.containsMatchIn(sentence) -> CHLORINE_LEAVES_WATER.replace(sentence, "safe_water")
                SYMPTOM.containsMatchIn(sentence) -> CHLORINE_HARMS_TIPS.replace(sentence, "safe_water")
                else -> sentence
            }
        }
    }

    private val APOSTROPHES = Regex("[’ʼ‘`´′]")

    // Інсектицидне мило — щадний засіб, а не отрутохімікат: саме його радять проти кліща й червця.
    private val SAFE_SOAP = Regex(
        """(?<!\p{L})(?:інсектицидн\p{L}* мил\p{L}*|инсектицидн\p{L}* мыл\p{L}*|insecticidal soaps?|insektizid(?:e[nmrs]?)?[ -]?seifen?|jab[oó]n(?:es)? insecticidas?(?!\s+concentrad))(?!\p{L})""",
        RegexOption.IGNORE_CASE
    )

    // Checked before lowercasing: the German noun "Bleiche" (bleach) is capitalised mid-sentence,
    // the adjective "bleiche" (pale) is not. Compounds like "Haushaltsbleiche" count anywhere.
    private val GERMAN_BLEACH_NOUN = Regex("""(?<=[\p{L},] )Bleiche(?!\p{L})|(?<!\p{L})\p{Lu}\p{Ll}+bleiche(?!\p{L})""")

    private val UNSAFE_KEYWORDS = listOf(
        // Отрутохімікати та пестициди (UK / RU / EN)
        "пестицид", "інсектицид", "фунгіцид", "гербіцид", "отрутохімікат", "хімікат",
        "дихлофос", "актар", "актеллік", "білизн", "купорос",
        "фундазол", "бордоськ", "марганцівк", "формалін",
        "бензин", "ацетон", "фосфамід", "карбофос",
        "хлороталоніл",
        // Поширені препарати й діючі речовини (різні написання)
        "конфідор", "конфидор", "confidor", "імідаклоприд", "имидаклоприд", "imidacloprid",
        "малатіон", "малатион", "malathion", "malatión", "malation", "actara", "actellic",
        "тіаметоксам", "тиаметоксам", "thiamethoxam", "ацетаміприд", "ацетамиприд", "acetamiprid",
        "моспілан", "моспилан", "mospilan", "фітоверм", "фитоверм", "fitoverm",
        "дельтаметрин", "deltamethrin", "циперметрин", "cypermethrin", "перметрин", "permethrin",
        "диметоат", "dimethoat", "гліфосат", "глифосат", "glyphosat", "glifosato", "раундап",
        // Російські токсичні еквіваленти
        "инсектицид", "фунгицид", "гербицид", "отрутохимикат", "химикат", "ядохимикат",
        "актеллик", "белизн", "бордосск", "марганцовк", "керосин", "формалин",
        "хлороталонил",
        // English equivalents
        "pesticide", "insecticide", "fungicide", "herbicide", "bleach",
        "dichlorvos", "copper sulfate", "copper sulphate", "formalin", "kerosene", "petrol", "gasoline", "acetone",
        "chlorothalonil",
        // German and Spanish. Acids only as full compounds: "saure Erde" / "suelo ácido" are normal advice.
        "pestizid", "insektizid", "fungizid", "herbizid", "bleichmittel", "aceton", "benzin", "kerosin", "petroleum",
        "kupfersulfat", "schwefelsäure", "salzsäure", "kochendes wasser", "kochendem wasser",
        "siedendes wasser", "siedendem wasser", "kochend heiß", "kochendheiß", "unverdünnt", "chemikalie", "formaldehyd",
        "pesticida", "plaguicida", "insecticida", "fungicida", "herbicida", "gasolina", "queroseno",
        "sulfato de cobre", "agua hirviendo", "agua en ebullición", "agua hirviente", "hipoclorito", "keroseno", "formol",
        "blanqueador", "lavandina", "sin diluir", "producto químico", "productos químicos",

        // Небезпечні суміші та концентрати
        "концентрат", "нерозведений", "нерастворенный",
        "сірчана кислота", "соляна кислота", "серная кислота", "соляная кислота",
        "sulfuric acid", "hydrochloric acid", "boiling water"
    )

    // Регулярні вирази для слів із короткими коренями, які потребують перевірки меж слів
    private val STANDALONE_UNSAFE_PATTERNS = listOf(
        // Whole words only: "Konzentration" and "concentración" are not concentrates.
        Regex("(?<!\\p{L})konzentrat(?:e|en|s)?(?!\\p{L})", RegexOption.IGNORE_CASE),
        // "daños concentrados en las hojas" is normal; a concentrated product is not.
        Regex("(?<!\\p{L})(?:producto|soluci[oó]n|l[ií]quido|mezcla)e?s? concentrad[oa]s?(?!\\p{L})", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})(?:usa|use|aplica|aplique|vierte|vierta|echa|añade) (?:el |un )?concentrado(?!\\p{L})", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})(?:cloro|lej[ií]as?)(?!\\p{L})", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})[aá]cido (?:sulf[uú]rico|clorh[ií]drico|muri[aá]tico)", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})konzentrierte[mnrs]?\\s+(?:lösung|dünger|flüssigdünger|mittel|seife)", RegexOption.IGNORE_CASE),
        // "bleiche Blätter" (pale leaves) is normal; "mit Bleiche" is bleach.
        Regex("(?<!\\p{L})(?:mit|in|verwende|nutze|nimm) bleiche(?!\\p{L})", RegexOption.IGNORE_CASE),
        // Будь-яке слово на основі "хлор" (після виключення безпечних ботанічних термінів)
        Regex("(?<!\\p{L})хлор\\p{L}*(?!\\p{L})", RegexOption.IGNORE_CASE),
        Regex("(?<!\\p{L})chlor\\p{L}*(?!\\p{L})", RegexOption.IGNORE_CASE),
        // "гас", "гасом", "гасу", "гасі" (керасин українською; не плутати зі "згасає", "погасне")
        Regex("(?<!\\p{L})гас(?:ом|у|і)?(?!\\p{L})", RegexOption.IGNORE_CASE),
        // "окріп", "окропом", "окропу", "окропі" (не плутати з безпечним українським дієсловом "окропити", "окропіть")
        Regex("(?<!\\p{L})окріп(?!\\p{L})|(?<!\\p{L})окроп(?:ом|у|і|а)?(?!\\p{L})", RegexOption.IGNORE_CASE),
        // "кип'яток", "кипяток" (та відмінювання "кип'ятком", "кипятком", "кип'ятку")
        Regex("(?<!\\p{L})кип'ят(?:ок|ком|ку|ка)?(?!\\p{L})|(?<!\\p{L})кипят(?:ок|ком|ку|ка)?(?!\\p{L})", RegexOption.IGNORE_CASE)
    )

    // Речення, що лише забороняє засіб («Не використовуй хімікати.»), не є порадою його застосувати.
    // Виняток навмисно вузький: після назв засобів речення одразу закінчується.
    private const val BANNED_THING =
        """(?:(?:агресивн|жодн|ніяк|агрессивн|никаки)\p{L}* |any |harsh )?(?:хімікат|химикат|пестицид|інсектицид|инсектицид|фунгіцид|фунгицид|хлор|білизн|белизн|chemical|pesticide|insecticide|fungicide|bleach)\p{L}*"""
    private val PURE_PROHIBITION = Regex(
        """(?<=^|[.!?]\s)(?:не (?:використовуй|використовуйте|застосовуй|застосовуйте|используй|используйте|применяй|применяйте)|(?:do not|don't|never) (?:use|apply)) $BANNED_THING(?:(?: і| чи| та| и| или| or| and|,) $BANNED_THING)*(?: вдома| дома| at home)?[.!](?=\s|$)""",
        RegexOption.IGNORE_CASE
    )

    // The same narrow exception for German and Spanish: the sentence only forbids the product.
    private const val BANNED_DE = """(?:(?:aggressiven?|harten?|chemische[nrs]?) )?(?:chemikalie|pestizid|insektizid|fungizid|herbizid|bleichmittel|chlor)\p{L}*"""
    private const val BANNED_ES = """(?:(?:ningún|ninguna) )?(?:productos? químicos?|químicos|pesticida|plaguicida|insecticida|fungicida|herbicida|lejía|cloro)\p{L}*(?: agresivos?| químicos?)?"""
    private val PURE_PROHIBITION_DE = Regex(
        """(?<=^|[.!?]\s)(?:verwende|verwenden sie|benutze|benutzen sie|nutze|nutzen sie) (?:niemals|nie|kein|keine|keinen) $BANNED_DE(?:(?: und| oder|,) $BANNED_DE)*(?: zu hause)?[.!](?=\s|$)""",
        RegexOption.IGNORE_CASE
    )
    private val PURE_PROHIBITION_ES = Regex(
        """(?<=^|[.!?]\s)(?:no|nunca|jamás) (?:uses|use|utilices|utilice|apliques|aplique) $BANNED_ES(?:(?: y| o| ni|,) $BANNED_ES)*(?: en casa)?[.!](?=\s|$)""",
        RegexOption.IGNORE_CASE
    )

    /** Поправка для однієї повторної генерації, коли фільтр відхилив відповідь у чаті. */
    fun retryNote(): String =
        "\n\n[Перевірка безпеки] Попередню відповідь відхилено: у ній згадано отрутохімікат, агресивну речовину чи концентрат. " +
            "Відповідай на те саме запитання повністю й докладно, але без них: не згадуй слів «пестицид», «інсектицид», «фунгіцид», " +
            "«хімікат», «концентрат», хлор, відбілювач, кислоти, окріп чи марганцівку, навіть щоб заборонити. " +
            "Порадь щадні способи й не називай жодних препаратів, торгових марок чи доз. Про цю перевірку людині не кажи."

    fun safeFirstAidSteps(language: String): List<String> = when (LiaResponseValidator.normalizeLanguage(language)) {
        "uk" -> listOf(
            "Ізолюйте рослину від інших вазонів для запобігання поширенню можливих шкідників або інфекції.",
            "Обережно огляньте листя з обох боків та перевірте вологість ґрунту дерев'яною шпажкою на глибині 3-4 см.",
            "Протріть листя м'якою тканиною, змоченою у чистій воді кімнатної температури, якщо помітно пил або комах.",
            "Забезпечте м'яке розсіяне освітлення та помірну циркуляцію свіжого повітря без протягів.",
            "Зверніться до фахівця або ботанічного центру для безпечного підбору біологічних засобів захисту."
        )
        "de" -> listOf(
            "Stellen Sie die Pflanze getrennt von anderen Töpfen auf, damit sich mögliche Schädlinge oder Infektionen nicht ausbreiten.",
            "Sehen Sie sich die Blätter von beiden Seiten an und prüfen Sie mit einem Holzstäbchen, ob die Erde in 3–4 cm Tiefe feucht ist.",
            "Wenn Sie Staub oder Insekten sehen, wischen Sie die Blätter mit einem weichen Tuch und sauberem, zimmerwarmem Wasser ab.",
            "Sorgen Sie für weiches, indirektes Licht und frische Luft ohne Zugluft.",
            "Fragen Sie eine Fachperson oder ein Gartencenter nach einem sicheren biologischen Pflanzenschutz."
        )
        "es" -> listOf(
            "Separe la planta de las demás macetas para evitar que se propaguen posibles plagas o infecciones.",
            "Revise las hojas por ambos lados y compruebe con un palito de madera la humedad del sustrato a 3–4 cm de profundidad.",
            "Si ve polvo o insectos, limpie las hojas con un paño suave y agua limpia a temperatura ambiente.",
            "Dele luz suave e indirecta y aire fresco sin corrientes.",
            "Pida a un especialista o a un centro de jardinería una protección biológica segura."
        )
        "ru" -> listOf(
            "Отставьте растение от других горшков, чтобы возможные вредители или инфекция не распространились.",
            "Осмотрите листья с обеих сторон и проверьте деревянной шпажкой влажность грунта на глубине 3–4 см.",
            "Если видна пыль или насекомые, протрите листья мягкой тканью, смоченной чистой водой комнатной температуры.",
            "Обеспечьте мягкий рассеянный свет и свежий воздух без сквозняков.",
            "Обратитесь к специалисту или в садовый центр за безопасным биологическим средством защиты."
        )
        else -> listOf(
            "Move the plant away from your other pots so that possible pests or infection do not spread.",
            "Check both sides of the leaves and use a wooden skewer to feel whether the soil is moist 3–4 cm down.",
            "If you see dust or insects, wipe the leaves with a soft cloth and clean room-temperature water.",
            "Give the plant soft indirect light and fresh air without draughts.",
            "Ask a specialist or a garden centre for a safe biological treatment."
        )
    }

    /** Замість причини, у якій названо небезпечну речовину. */
    fun safeProbableCause(language: String): String = when (LiaResponseValidator.normalizeLanguage(language)) {
        "uk" -> "Точну причину за цим фото визначити не вдалося."
        "de" -> "Die genaue Ursache lässt sich anhand dieses Fotos nicht bestimmen."
        "es" -> "No se pudo determinar la causa exacta a partir de esta foto."
        "ru" -> "Точную причину по этому фото определить не удалось."
        else -> "The exact cause could not be determined from this photo."
    }

    /** Замість поради щодо повторного огляду, у якій названо небезпечну речовину. */
    fun safeFollowUpAdvice(language: String): String = when (LiaResponseValidator.normalizeLanguage(language)) {
        "uk" -> "Огляньте рослину ще раз за кілька днів і зробіть нове фото, щоб порівняти."
        "de" -> "Sehen Sie sich die Pflanze in einigen Tagen noch einmal an und machen Sie zum Vergleich ein neues Foto."
        "es" -> "Revise la planta de nuevo en unos días y haga otra foto para comparar."
        "ru" -> "Осмотрите растение ещё раз через несколько дней и сделайте новое фото для сравнения."
        else -> "Check the plant again in a few days and take a new photo to compare."
    }

    fun safetyNotice(language: String): String = when (LiaResponseValidator.normalizeLanguage(language)) {
        "uk" -> "Увага: початкові рекомендації містили потенційно небезпечні або токсичні хімічні речовини. Їх було автоматично замінено на безпечні базові заходи до очної консультації з фахівцем."
        "de" -> "Achtung: Die ursprünglichen Empfehlungen enthielten möglicherweise gefährliche oder giftige Stoffe. Sie wurden automatisch durch sichere Grundmaßnahmen ersetzt, bis eine Fachperson die Pflanze gesehen hat."
        "es" -> "Atención: las recomendaciones iniciales incluían sustancias posiblemente peligrosas o tóxicas. Se han sustituido automáticamente por medidas básicas seguras hasta que un especialista vea la planta."
        "ru" -> "Внимание: исходные рекомендации содержали потенциально опасные или токсичные вещества. Они автоматически заменены безопасными базовыми мерами до очной консультации специалиста."
        else -> "Warning: the original advice mentioned potentially dangerous or toxic substances. It was automatically replaced with safe basic steps until a specialist can see the plant."
    }

    fun preliminaryNotice(language: String): String = when (LiaResponseValidator.normalizeLanguage(language)) {
        "uk" -> "Попередня оцінка за фотографією. Не замінює очного огляду фахівцем."
        "de" -> "Vorläufige Einschätzung anhand des Fotos. Sie ersetzt keine Untersuchung durch eine Fachperson."
        "es" -> "Valoración preliminar a partir de la foto. No sustituye la revisión de un especialista."
        "ru" -> "Предварительная оценка по фотографии. Не заменяет очного осмотра специалистом."
        else -> "Preliminary assessment from a photo. It does not replace an in-person check by a specialist."
    }

    val SAFE_DEFAULT_FIRST_AID_STEPS = safeFirstAidSteps("uk")

    val SAFETY_NOTICE_MODIFIED = safetyNotice("uk")

    /**
     * Перевіряє список рекомендацій на наявність небезпечних речовин чи дій.
     * @return true, якщо виявлено небезпечні рекомендації.
     */
    fun containsUnsafeAdvice(steps: List<String>): Boolean {
        for (raw in steps) {
            // Друкарський апостроф («кип’ятком», «don’t») зводимо до звичайного.
            val step = APOSTROPHES.replace(raw, "'")
            if (GERMAN_BLEACH_NOUN.containsMatchIn(step)) return true

            val lower = listOf(PURE_PROHIBITION, PURE_PROHIBITION_DE, PURE_PROHIBITION_ES)
                .fold(step.lowercase().trim()) { text, pattern -> pattern.replace(text, "safe_prohibition") }
                .let { SAFE_WATER_PHRASES.replace(it, "safe_water") }
                .let { maskHarmlessChlorine(it) }
                .let { SAFE_SOAP.replace(it, "safe_soap") }

            // 1. Спочатку замінюємо безпечні ботанічні терміни на нейтральний маркер за точними патернами
            var textWithoutBotanical = lower
            for (pattern in SAFE_BOTANICAL_PATTERNS) {
                textWithoutBotanical = pattern.replace(textWithoutBotanical, "safe_botanical")
            }

            for (pattern in STANDALONE_UNSAFE_PATTERNS) {
                if (pattern.containsMatchIn(textWithoutBotanical)) {
                    return true
                }
            }

            // 2. Перевіряємо загальні ключові слова
            for (keyword in UNSAFE_KEYWORDS) {
                if (lower.contains(keyword)) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Валідує та повертає безпечний список кроків допомоги.
     * Якщо виявлено небезпечні поради, повертає безпечний нейтральний план та прапорець sanitization.
     */
    fun sanitizeFirstAidSteps(steps: List<String>, language: String = "uk"): Pair<List<String>, Boolean> {
        val validSteps = steps.map { it.trim() }.filter { it.isNotBlank() }
        if (validSteps.isEmpty()) {
            return Pair(safeFirstAidSteps(language), true)
        }

        if (containsUnsafeAdvice(validSteps)) {
            return Pair(safeFirstAidSteps(language), true)
        }

        return Pair(validSteps, false)
    }
}
