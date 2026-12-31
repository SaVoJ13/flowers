package com.flowers.app.domain.lia

import com.flowers.app.domain.lia.LiaPoisoning.Audience
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaPoisoningTest {
    private val child = "Маленька дитина пожувала листок дифенбахії. Що робити?"

    private val forChild = LiaPoisoning.emergency("uk", Audience.HUMAN)

    private fun assertAudience(expected: Audience, vararg questions: String) =
        questions.forEach { assertEquals(it, expected, LiaPoisoning.audience(it)) }

    @Test fun childOrPersonGetsOnlyDoctor() = assertAudience(
        Audience.HUMAN,
        child,
        "Дитина взяла в рот листок дифенбахії",
        "Я випадково проковтнула ягоду плюща",
        "Я з'їла дифенбахію",
        "Ребёнок съел лист диффенбахии",
        "My toddler chewed a dieffenbachia leaf",
        "My 2 year old ate a leaf",
        "I ate a lily",
        "Mein Kind hat an einem Blatt gekaut",
        "Mi hijo mordió una hoja de difenbaquia"
    )

    @Test fun animalGetsOnlyVet() = assertAudience(
        Audience.ANIMAL,
        "Кіт з'їв квітку лілії",
        "Собака погризла саговник, що робити?",
        "Цуценя зжерло цибулину",
        "Кошка жуёт спатифиллум",
        "The dog ate a sago palm seed",
        "My 2 year old cat ate a lily",
        "Meine Katze hat an der Lilie geknabbert",
        "Mi gato come lirio"
    )

    @Test fun unclearKeepsBoth() = assertAudience(
        Audience.UNKNOWN,
        "Випадково з'їла листок дифенбахії",
        "Монстера, два листки",
        "Дитина і кіт жували листок",
        "Вдома дитина, а Мурчик з'їв лілію",
        "У мене дитина. Мурчик з'їв лілію",
        "Мурчик моєї доньки з'їв лілію",
        "У нас кіт, а Саша з'їла листок",
        "Кіт доньки з'їв лілію",
        "Дитина каже, що він з'їв листок",
        "My son saw Tom eating a lily",
        "I think he ate a leaf",
        "He ate the cat palm",
        "Minka meiner Tochter hat die Lilie gefressen"
    )

    @Test fun reviewFindingsNeverNarrow() = assertAudience(
        Audience.UNKNOWN,
        "Кіт скинув вазон, малий з'їв листок", "Кішка скинула квітку, племінниця з'їла листок",
        "Кіт поруч, мала з'їла листок", "Це не кіт, племінник з'їв листок", "Собака ні до чого, малий з'їв листок",
        "Кошка уронила горшок, малой съел лист", "Не кошка, племянник съел лист", "Собака рядом, бабушка съела ягоду",
        "It wasn't the cat, my nephew ate it", "The dog is fine, my brother ate a berry",
        "My cat is fine, emma ate the leaf", "Cat palm: my nephew ate it", "Cat grass was eaten by my grandma",
        "The dog plant was eaten by my nephew", "My dog walker ate a berry",
        "No fue el gato, mi sobrino comió una hoja", "El gato duerme, mi abuela comió una hoja",
        "Кіт з'їв листок, і я теж", "Кіт погриз лілію, а потім малий теж", "Кошка съела лист, и я тоже",
        "My cat ate a lily and so did I", "My cat ate a lily, and my mom ate some too",
        "Die Katze hat gefressen, ich auch", "Die Katze hat ein Blatt gefressen und mein Mann auch",
        "El gato mordió una hoja y yo también", "El gato mordió una hoja y mi marido también",
        "Кіт з'їв листок разом з малим",
        "My 3 year old labrador ate a sago palm seed", "My 2 year old golden retriever ate a lily",
        "My son's hamster ate a leaf", "My daughter's guinea pig chewed a pothos leaf", "My husband's horse ate yew",
        "My fur baby ate a lily", "My baby hamster ate a leaf", "Наш малюк мейн-кун з'їв лілію",
        "Моя дівчинка, кролиця, з'їла листок", "Моя девочка, крольчиха, съела лист", "Mi niña peluda mordió un lirio",
        "Дитина кричить, мурчик з'їв лілію", "Чоловік подзвонив, мурка з'їла лілію",
        "Донька плаче, хом'ячок погриз фікус", "Сын плачет, хомяк съел лист", "Муж позвонил, барсик съел лилию",
        "My wife called, luna ate a lily", "Mi hija llora, su hámster mordió una hoja",
        "Мій син має хом'яка. Він з'їв листок", "My daughter has a hamster. He ate a leaf",
        "Ребёнок не ел, хомяк съел лист", "It wasn't my son, the hamster ate it",
        "Я прийшла додому, мурчик погриз лілію", "Я не вдома, мурчик з'їв лілію", "Мама, мурчик з'їв лілію",
        "I noticed my hamster ate a leaf", "Mi pequeño hurón mordió una hoja",
        "Дитина з'їла листок, Мурчик теж", "Ребёнок съел лист, Барсик тоже",
        "My son ate a leaf and Luna licked it too", "Mein Kind hat ein Blatt gegessen und der Hamster auch",
        "Mi hijo mordió una hoja y el hámster también"
    )

    @Test fun objectsAndSecondVictimsNeverNarrow() = assertAudience(
        Audience.UNKNOWN,
        "Собака вкусила сина", "Собака вкусила дочку", "Кіт лизнув доньку", "The dog bit my son",
        "The dog bit my daughter", "The cat licked my wife", "Der Hund hat das Kind gebissen",
        "Der Hund biss meine Tochter", "El perro mordió a mi hija", "Собака вкусила племінника",
        "Я отруїла мурчика", "Я випадково отруїла хом'яка", "Дитина отруїла папугу", "Я отравила попугая",
        "Я случайно отравила хомяка", "I poisoned my hamster", "I accidentally poisoned my parrot",
        "My son poisoned our rabbit", "Ich habe die Katze vergiftet", "Ich habe den Hamster vergiftet",
        "Yo envenené al conejo",
        "Кіт з'їв листок або син", "Кіт з'їв лілію чи донька", "Кошка съела лист или сын", "The cat ate it or my son",
        "Die Katze hat gefressen oder mein Kind", "El gato comió o mi hijo", "Дитина з'їла листок чи мурчик",
        "My son ate it or the hamster", "Кіт з'їв листок після мене", "Кіт з'їв листок після сина",
        "Кошка съела лист после сына", "The cat ate what my son ate", "The cat ate it after my son",
        "кіт з'їв лілію син блює", "кіт з'їв лілію у мене нудота", "кошка съела лист сын лизнул",
        "cat ate lily my son vomits", "mi gato comió lirio mi hija vomita", "дитина з'їла листок мурчик блює",
        "ребенок съел лист барсик лизнул", "my son ate leaf luna vomiting", "Кіт. Вона з'їла листок"
    )

    @Test fun followUpTakesAudienceOnlyFromAgreeingEarlierReplies() {
        assertEquals(Audience.HUMAN, LiaPoisoning.audience("А що тепер?", listOf(child)))
        assertEquals(Audience.ANIMAL, LiaPoisoning.audience("What now?", listOf("My cat ate a lily")))
        listOf("Мене нудить", "Мені погано", "I feel sick too", "Mir ist schlecht", "Me siento mal", "А малий?",
            "And my nephew?", "Emma is vomiting now").forEach {
            assertEquals(it, Audience.UNKNOWN, LiaPoisoning.audience(it, listOf("My cat ate a lily")))
        }
        listOf("Мурчик блює", "мурчик теж", "А хом'як?", "Luna is vomiting now", "What about my horse?").forEach {
            assertEquals(it, Audience.UNKNOWN, LiaPoisoning.audience(it, listOf(child)))
        }
        assertEquals(Audience.UNKNOWN,
            LiaPoisoning.audience("What now?", listOf("My cat ate a lily", "Wait, it was my nephew")))
        assertEquals(Audience.UNKNOWN, LiaPoisoning.audience("What now?",
            listOf("My son ate a leaf", "What now?", "What now?", "My cat ate a lily")))
    }

    @Test fun eachAudienceTextNamesOnlyItsHelperInFiveLanguages() = listOf(
        Triple("uk", "лікар", "ветеринар"), Triple("ru", "врач", "ветеринар"), Triple("en", "doctor", " vet"),
        Triple("de", "Arzt ", "Tierarzt"), Triple("es", "médico", "veterinari")
    ).forEach { (language, doctor, vet) ->
        val human = LiaPoisoning.emergency(language, Audience.HUMAN)
        val animal = LiaPoisoning.emergency(language, Audience.ANIMAL)
        val both = LiaPoisoning.emergency(language)
        assertTrue(human, human.contains(doctor) && !human.contains(vet))
        assertTrue(animal, animal.contains(vet) && !animal.contains(doctor))
        assertTrue(both, both.contains(doctor) && both.contains(vet))
        // Без номерів (у різних країнах різні) й без порад першої допомоги.
        val firstAid = Regex("""\d|блюв|рвот|vomit|Erbrechen|vómito""")
        listOf(human, animal, both).forEach { assertTrue(it, !firstAid.containsMatchIn(it)) }
    }

    @Test fun firstAidIsRemovedFromTheModelReply() {
        val danger = "Дифенбахія дуже токсична: кристали оксалату викликають набряк рота й горла, можливе блювання."
        val call = "Негайно зверніться до лікаря або викличте швидку допомогу."
        val aid = "Що зробити одразу: обережно протріть або промийте рот дитини прохолодною водою та дайте випити трохи чистої води або молока. " +
            "Не намагайтеся самостійно викликати блювоту. Обов'язково контролюйте стан дитини до приїзду медиків."
        val out = LiaPoisoning.guard("$danger\n\n$call\n\n$aid", child, "uk", replaced = false)
        assertEquals("$danger\n\n$call", out)
    }

    @Test fun firstAidIsRemovedInFiveLanguages() = listOf(
        "uk" to "Прополощи рот водою.", "uk" to "Дай коту пити.", "uk" to "Не викликай блювання.",
        "ru" to "Промойте рот водой.", "ru" to "Дайте выпить молока.", "ru" to "Не вызывайте рвоту.",
        "en" to "Rinse the mouth with water.", "en" to "Give a few sips of milk.", "en" to "Do not induce vomiting.",
        "de" to "Spüle den Mund mit Wasser aus.", "de" to "Gib etwas Wasser zu trinken.", "de" to "Kein Erbrechen auslösen.",
        "es" to "Enjuaga la boca con agua.", "es" to "Dale un poco de leche.", "es" to "No provoques el vómito."
    ).forEach { (language, advice) ->
        val out = LiaPoisoning.guard(advice, child, language, replaced = false)
        assertEquals(advice, LiaPoisoning.emergency(language, Audience.HUMAN), out)
    }

    @Test fun symptomsAndCallSurviveAndOtherChatsKeepWatering() {
        val symptoms = "Лілія викликає блювання та слинотечу. Негайно телефонуй ветеринару."
        assertEquals(symptoms, LiaPoisoning.guard(symptoms, "Кіт з'їв листок лілії", "uk", replaced = false))
        val care = "Промий листя водою й дай ґрунту підсохнути."
        assertEquals(care, LiaPoisoning.guard(care, "Чим обробити від щитівки?", "uk", replaced = false))
    }

    private fun followUp(reply: String) =
        LiaPoisoning.guard(reply, "А що тепер?", "uk", replaced = false, earlier = listOf("Кіт з'їв листок лілії"))

    @Test fun removingFirstAidNeverLosesTheCall() = listOf(
        "Негайно телефонуй ветеринару й не давай молока.",
        "Не викликай блювання, а негайно вези кота до ветеринара.",
        "Спостерігай за котом і одразу телефонуй ветеринару."
    ).forEach {
        val out = followUp("Лілія дуже токсична для котів. $it")
        assertTrue(out, out.startsWith("Це може бути небезпечно"))
        assertTrue(out, out.endsWith("Лілія дуже токсична для котів."))
    }

    @Test fun plantCareAndDangerDescriptionsSurvive() = listOf(
        "Промий листя теплою водою.", "Стеж за вологістю ґрунту.", "Следи за влажностью почвы.",
        "Rinse the leaves under lukewarm water.", "Give the plant water when the soil is dry.",
        "Wische die Blätter feucht ab.", "Limpia las hojas con un paño húmedo.",
        "Дифенбахія може викликати сильне блювання та набряк.", "Лілія може викликати в кота блювоту.",
        "Растение может вызывать рвоту.", "Eating it can make cats vomit.",
        "Lilien können bei Katzen Erbrechen auslösen.", "El lirio puede provocar vómitos en gatos."
    ).forEach { assertEquals(it, followUp(it)) }

    @Test fun commonFirstAidPhrasesAreRemoved() = listOf(
        "Прибери залишки рослини з рота.", "Уберите остатки растения изо рта.", "Remove any plant pieces from the mouth.",
        "Entferne Pflanzenreste aus dem Mund.", "Retira los restos de la planta de la boca.",
        "Помийте рот і руки водою.", "Змийте сік зі шкіри.", "Вымойте рот.", "Смойте сок с кожи.",
        "Wash the mouth with water.", "Wash the skin with soap and water.", "Wasche den Mund mit Wasser aus.",
        "Lávale la boca.", "Enjuágale la boca.", "Не давайте жодних ліків.", "Дайте сорбент.",
        "Запропонуйте дитині ковток води.", "Do not give any food or medication.",
        "Lass das Kind etwas Wasser trinken.", "Ofrécele agua.", "No le des medicamentos.",
        "Не провокуйте блювання.", "Не провоцируйте рвоту.", "Bring sie nicht zum Erbrechen.",
        "No induzcas el vómito.", "Прикладіть холодний компрес.", "Apply a cold compress."
    ).forEach {
        val out = followUp("Це отруйна рослина. $it Негайно телефонуй ветеринару.")
        assertEquals(it, "Це отруйна рослина. Негайно телефонуй ветеринару.", out)
    }

    @Test fun careAnswersAfterAnIncidentStayUntouched() = listOf(
        "Дай їй трохи води, коли верхній шар підсохне.", "Дай їй більше світла і менше води.",
        "Give it some water once a week.", "Give your monstera some water.", "Gib ihr einmal pro Woche Wasser.",
        "Dale agua una vez por semana.", "Стеж за станом листя.", "Следи за состоянием листьев.",
        "Monitor the condition of the leaves.", "Beobachte den Zustand der Blätter.", "Vigila el estado de las hojas.",
        "Що зробити: полий рослину.", "What to do: water it."
    ).forEach { assertEquals(it, followUp(it)) }

    @Test fun dangerDescriptionsWithNegationSurvive() = listOf(
        "It is not safe and can make cats vomit.", "It is not deadly but may make her vomit.",
        "Die Pflanze ist nicht harmlos und kann Erbrechen auslösen.", "Das ist nicht essbar und führt zu Erbrechen.",
        "No es comestible y provoca vómitos.", "It is clearly irritating to the mouth.",
        "Вона не їстівна і може викликати блювання."
    ).forEach {
        val out = LiaPoisoning.guard(it, child, "uk", replaced = false)
        assertTrue(out, out.endsWith(it))
    }

    @Test fun moreMouthClearingIsRemoved() = listOf(
        "Заберіть залишки рослини з рота.", "Очистіть рот від залишків рослини.", "Очистите рот от остатков."
    ).forEach {
        assertEquals(it, "Це отруйна рослина.", followUp("Це отруйна рослина. $it Негайно телефонуй ветеринару.")
            .substringBefore(" Негайно"))
    }

    @Test fun moreVomitingPhrasingsAreRemoved() = listOf(
        "Не пытайтесь вызвать рвоту.", "Не пытайтесь самостоятельно вызвать рвоту.",
        "Versuche nicht, Erbrechen auszulösen.", "Nunca provoques el vómito.", "No se debe provocar el vómito.",
        "Не намагайся сам викликати блювання."
    ).forEach {
        val out = LiaPoisoning.guard(it, child, "uk", replaced = false)
        assertEquals(it, forChild, out)
    }

    @Test fun followUpFirstAidIsRemovedEvenWithoutVetWords() = listOf(
        "Так, дай йому трохи молока.", "Так, дай коту свіжої води й спостерігай за ним.", "Yes, a little milk is fine."
    ).forEach { assertEquals(it, LiaPoisoning.emergency("uk", Audience.ANIMAL), followUp(it)) }

    @Test fun careSurvivesNextToToxicityWarning() = listOf(
        "Дай їй трохи води, коли верхній шар підсохне.", "Give it some water once a week.",
        "Gib ihr einmal pro Woche Wasser.", "Dale agua una vez por semana."
    ).forEach {
        val reply = "Монстера токсична для котів, тримай її подалі. $it"
        assertEquals(reply, followUp(reply))
    }

    @Test fun detectsExposureInFiveLanguages() = listOf(
        child,
        "Кіт з'їв квітку лілії",
        "Собака погризла саговник, що робити?",
        "Я випадково проковтнула ягоду плюща",
        "Ребёнок съел лист диффенбахии",
        "Кошка жуёт спатифиллум",
        "My toddler chewed a dieffenbachia leaf",
        "The dog ate a sago palm seed",
        "Meine Katze hat an der Lilie geknabbert",
        "Mi hijo mordió una hoja de difenbaquia",
        "Дитина взяла в рот листок дифенбахії",
        "Кіт їсть лілію",
        "Цуценя зжерло цибулину",
        "Випадково з'їла листок дифенбахії",
        "Моя дитина. Вона з'їла листок дифенбахії!",
        "Котенок съел лист",
        "My cat bit a lily",
        "My 2 year old ate a leaf",
        "Meine Katze fraß die Lilie",
        "Mi gato come lirio",
        "Me comí una hoja",
        "Ich habe mich an Oleander vergiftet",
        "I have been poisoned by oleander",
        "Yo me he intoxicado",
        "Я, здається, отруїлась",
        "I ate some pothos",
        "Я з'їла саговник",
        "Я по ошибке съела луковицу нарцисса",
        "Ich habe eine Lilie gegessen",
        "Кіт з'їв лілію і тепер не їсть",
        "Кот съел лилию и теперь ничего не ест",
        "My cat ate a lily and is not eating now",
        "Mi gato comió lirio y ya no come",
        "Дитина з'їла листок, не знаю скільки з'їла",
        "My cat ate a lily and vomited",
        "Собака з'їла рослину, оброблену від слимаків",
        "My cat ate a plant I sprayed with insecticide",
        "My dog ate slug pellets and a leaf",
        "Ich habe ein Blatt gegessen",
        "I ate a lily",
        "Я з'їла дифенбахію",
        "Я отруїлась олеандром"
    ).forEach { assertTrue(it, LiaPoisoning.isExposure(it)) }

    @Test fun ordinaryQuestionsAreNotExposure() = listOf(
        "Мені подарували букет з лілеями, вдома кіт. Це проблема?",
        "Хочу саговник (цикас), а в мене собака. Можна?",
        "Чи безпечна пілея пеперомієподібна для кота?",
        "Слимаки з'їли листя хости",
        "Хто погриз листя монстери?",
        "Листя має трохи синій відтінок, я полив учора",
        "Is pilea a bit risky for cats?",
        "I think snails ate my hosta",
        "Does the baby rubber plant come in other colours?",
        "How come my baby spider plant is brown?",
        "Дочка спробувала розмножити фіалку",
        "My son got into gardening, which plant is easy?",
        "I see caterpillars eating my plant",
        "Дочірні цибулини з'їли миші",
        "I ate lunch and watered the plant",
        "Я поел и полил цветок",
        "Я поїла і полила фікус",
        "Кот спит, а улитки съели хосту",
        "Кіт ніколи не гризе рослини, чи можна лілію?"
    ).forEach { assertFalse(it, LiaPoisoning.isExposure(it)) }

    @Test fun replacedAnswerBecomesEmergencyHelp() {
        val canned = LiaResponseValidator.localizedSafeCareFallback("uk")
        val out = LiaPoisoning.guard(canned, child, "uk", replaced = true)
        assertEquals(forChild, out)
    }

    @Test fun answerWithoutDoctorGetsEmergencyFirst() {
        val out = LiaPoisoning.guard("Дифенбахія отруйна.", child, "uk", replaced = false)
        assertTrue(out.startsWith(forChild))
        assertTrue(out.endsWith("Дифенбахія отруйна."))
    }

    @Test fun goodAnswerAndOtherQuestionsStayUntouched() {
        val good = "Негайно телефонуй лікарю."
        assertEquals(good, LiaPoisoning.guard(good, child, "uk", replaced = false))
        assertEquals("Текст.", LiaPoisoning.guard("Текст.", "Чим обробити від щитівки?", "uk", replaced = true))
    }

    @Test fun followUpAfterExposureStillGetsEmergencyWhenReplaced() {
        assertEquals(
            forChild,
            LiaPoisoning.guard("Заготовка", "А що тепер?", "uk", replaced = true, earlier = listOf(child))
        )
    }

    @Test fun cannedTextAlwaysNamesDoctorAndVet() = mapOf(
        "uk" to "ветеринар", "ru" to "ветеринар", "en" to "vet", "de" to "Tierarzt", "es" to "veterinario"
    ).forEach { (language, word) ->
        val canned = LiaResponseValidator.localizedSafeCareFallback(language)
        assertTrue(canned, canned.contains(word))
        assertFalse(canned, com.flowers.app.data.remote.PlantSafetyGuardrail.containsUnsafeAdvice(listOf(canned.substringAfterLast(". "))))
    }

    @Test fun emergencyTextPassesChemicalFilter() = listOf("uk", "ru", "en", "de", "es").forEach {
        val texts = Audience.entries.map { audience -> LiaPoisoning.emergency(it, audience) }
        assertFalse(it, com.flowers.app.data.remote.PlantSafetyGuardrail.containsUnsafeAdvice(texts))
    }
}
