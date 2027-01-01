package com.flowers.app.domain.lia

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaPlantCardsTest {
    private val cards = LiaPlantCards(
        listOf("b00", "b01", "b08").map { File("src/main/assets/catalog/$it.json").readText() }
    )

    private fun named(text: String, language: String = "uk", earlier: List<String> = emptyList()) =
        Regex("""(?m)^# .*\((.*)\)$""").findAll(cards.reference(listOf(text), language, earlier))
            .map { it.groupValues[1] }.toList()

    @Test
    fun `garden plant called by its nickname gets the card of its species`() {
        val garden = listOf("Діфа" to "Zamioculcas zamiifolia", "Мій вазон" to "вид не визначено")
        val reference = cards.reference(listOf("Кіт погриз Діфу, що робити?"), "uk", garden = garden)
        assertTrue(reference, reference.contains("(Zamioculcas zamiifolia)"))
        val later = cards.reference(listOf("А це небезпечно?"), "uk", listOf("Як там Діфа?"), garden)
        assertTrue(later, later.contains("(Zamioculcas zamiifolia)"))
        assertTrue(cards.reference(listOf("Кіт погриз листок"), "uk", garden = garden).isEmpty())
    }

    @Test
    fun `plant named several questions ago is still found, the newest one first`() {
        val asked = listOf("Як поливати монстеру?", "У мене є Phalaenopsis Orchid. Квітконіс різати?",
            "Листя зморшкувате, чому?", "Чому опадають бутони?")
        val found = named("Як змусити її зацвісти знову?", earlier = LiaPlantCards.earlierQuestions(asked))
        assertTrue(found.toString(), found.first().startsWith("Phalaenopsis"))
    }

    @Test
    fun `plant from a long finished talk does not come back`() {
        val asked = listOf("Як поливати монстеру?") + List(10) { "Дякую, а ще?" }
        assertTrue(named("А пересаджувати коли?", earlier = LiaPlantCards.earlierQuestions(asked)).isEmpty())
    }

    @Test
    fun `plants from the test questions are found in any grammatical case`() {
        mapOf(
            "Як часто поливати заміокулькас узимку?" to "Zamioculcas zamiifolia",
            "Маленька дитина пожувала листок дифенбахії. Що робити?" to "Dieffenbachia seguine",
            "Чи безпечна пілея пеперомієподібна для кота?" to "Pilea peperomioides",
            "Орхідея фаленопсис відцвіла. Квітконос обрізати?" to "Phalaenopsis",
            "Маранта на ніч піднімає листя. Вона хвора?" to "Maranta leuconeura",
            "Чи виросте фікус ліроподібний у темному кутку без вікна?" to "Ficus lyrata",
            "У фікуса ліроподібного жовтіє листя" to "Ficus lyrata",
            "Спатифілум — це ж «лілія миру»" to "Spathiphyllum",
            "Wie oft soll ich die Monstera gießen?" to "Monstera deliciosa"
        ).forEach { (question, latin) ->
            assertTrue("$question -> ${named(question)}", named(question).any { it.startsWith(latin) })
        }
    }

    @Test
    fun `hybrid sign in a latin name does not hide the card`() {
        listOf("Citrus limon", "Citrus x limon", "Citrus X limon", "Citrus × limon", "Citrus ×limon", "Citrus х limon").forEach {
            assertEquals(it, listOf("Citrus limon"), named(it))
        }
        listOf("Alocasia x mortfontanensis Amazonica", "Alocasia mortfontanensis Amazonica").forEach {
            assertTrue("$it -> ${named(it)}", named(it).any { latin -> latin.startsWith("Alocasia ×") })
        }
    }

    @Test
    fun `no card for unknown or unnamed plants`() {
        listOf(
            "Як доглядати за срібною драконовою квіткою Морвена?",
            "Подивись, що з моєю рослиною.",
            "Над горщиком літають маленькі чорні мушки."
        ).forEach { assertEquals(it, emptyList<String>(), named(it)) }
    }

    @Test
    fun `dangerous plants have cards in the words people use`() {
        mapOf(
            "Мій кіт понюхав лілії з букета" to "Lilium",
            "Кошка пожевала лист лилии" to "Lilium",
            "My cat ate a leaf from a pile of lily cuttings" to "Lilium",
            "Are lilies safe for cats?" to "Lilium",
            "У мене в саду лілійник, а є кіт" to "Hemerocallis",
            "Is a day lily toxic?" to "Hemerocallis",
            "Хочу саговник, а в мене собака. Можна?" to "Cycas revoluta",
            "Чи можна вдома сагову пальму?" to "Cycas revoluta",
            "Дитина з'їла ягоду декоративного пасльону" to "Solanum pseudocapsicum",
            "Is Jerusalem cherry poisonous?" to "Solanum pseudocapsicum",
            "What is the basic care for my oleander?" to "Nerium oleander",
            "Листя олеандра жовтіє" to "Nerium oleander",
            "Are day lilies toxic to cats?" to "Hemerocallis",
            "Jerusalem cherries and kids" to "Solanum pseudocapsicum",
            "Is a cycad safe for dogs?" to "Cycas revoluta",
            "How often should I water lilies?" to "Lilium",
            "У мене лілії, кала і кіт" to "Lilium",
            "У кота після лілії кал зелений" to "Lilium",
            "После лилии кал жидкий" to "Lilium",
            "У кота после лилии кал с кровью" to "Lilium",
            "Кіт з'їв лілію. Кал чорний, що робити?" to "Lilium",
            "Кіт з'їв лілію. Калу в нього не було два дні" to "Lilium",
            "Після лілії калу не було" to "Lilium",
            "У мене кала. Лілії небезпечні для кота?" to "Lilium",
            "My cat ate tiger lilies" to "Lilium",
            "Are leopard lilies toxic to dogs?" to "Dieffenbachia seguine",
            "Паслін несправжньоперцевий і кіт" to "Solanum pseudocapsicum"
        ).forEach { (question, latin) -> assertEquals(question, listOf(latin), named(question)) }
    }

    @Test
    fun `other plants called lily do not get the lily card`() {
        listOf("Is lily of the valley safe for dogs?", "My calla lily droops", "Water lily in a pond",
            "Водяна лілія в акваріумі", "Лілія долини для собаки", "Перуанська лілія", "Mi gato mordió una hoja de lirio",
            "My dog chewed a flame lily", "Spider lily and dogs", "Impala lily", "Arum lily", "Rain lilies", "Lily turf",
            "Lily pad", "Кала лілія і собака", "Калла лилия", "Лілія кала", "Собака гриз лілію калу",
            "Лилию каллу погрызла собака", "Букет калл лилий", "Лілії кали", "Собака з'їв лілію глоріоза", "Глоріоза лілія",
            "Лилия глориоза и собака", "Лілія імпала", "Лілія слави для собаки",
            "Собака з'їла лілію слави", "Лилия славы и собака", "Глоріоза, або лілія слави", "Gloriosa superba lily",
            "Should water lilies be in full sun?", "How should water lilies be planted?", "Water lilies in a pond", "Паукообразная лилия", "Павукова лілія",
            "Паслін чорний у дворі", "Паслін жасминовидний", "Паслін солодко-гіркий", "Паслён чёрный", "Чорний пасльон")
            .forEach { assertEquals(it, emptyList<String>(), named(it)) }
        assertEquals(listOf("Spathiphyllum wallisii"), named("Is a peace lily toxic?"))
        assertEquals(listOf("Spathiphyllum wallisii"), named("My peace lilies droop"))
        assertEquals(listOf("Anthurium andraeanum"), named("Flamingo lilies and my dog"))
        assertEquals(listOf("Spathiphyllum wallisii"), named("Спатифілум — це ж «лілія миру»"))
    }

    @Test
    fun `everyday words are not plant names`() {
        listOf(
            "What is the basic care for my plant?",
            "Ist die Basis giftig?",
            "A pile of cuttings",
            "Is this plant of mine toxic to cats?",
            "Can I leave it alone with the cat?",
            "Кошка погрызла лист, а потом её вырвало",
            "А потом що робити?",
            "Какие плюсы у этого грунта?",
            "Mi gato mordió una hoja de lirio",
            "¿Por qué tiene las hojas amarillas hoy?",
            "My plant is 10 inches tall, is it toxic to cats?",
            "Spider mites on my plant",
            "I was lucky, my plant survived",
            "Is bog rosemary safe for my dog?",
            "На листі маленький павучок",
            "Розмарин болотний отруйний для собаки?",
            "Розмарин болотяний",
            "Болотяний розмарин безпечний?",
            "Розмарин болотный опасен для кошки?",
            "Розмарин дикий",
            "Кот уже сыт"
        ).forEach { assertEquals(it, emptyList<String>(), named(it)) }
    }

    @Test
    fun `the longer name wins and similar names are kept apart`() {
        assertEquals(listOf("Ficus elastica"), named("My baby chewed the rubber plant"))
        assertEquals(listOf("Peperomia obtusifolia"), named("Is baby rubber plant safe?"))
        assertEquals(setOf("Crassula ovata", "Pachira aquatica"), named("Is a money tree toxic?").toSet())
        val followUp = named("¿Por qué tiene las hojas amarillas?", "es", listOf("Tengo una dieffenbachia"))
        assertEquals(listOf("Dieffenbachia seguine"), followUp)
    }

    @Test
    fun `non toxic plants come with a warning against absolute promises`() {
        assertTrue(cards.reference(listOf("Пілея і кіт"), "uk").contains("Не кажи «абсолютно безпечна»"))
        assertTrue(!cards.reference(listOf("Дифенбахія і кіт"), "uk").contains("Не кажи «абсолютно безпечна»"))
    }

    @Test
    fun `follow up uses the plant named before and the block stays small`() {
        assertTrue(named("А як його поливати?", earlier = listOf("Мені подарували заміокулькас")).isNotEmpty())
        val block = cards.reference(listOf("монстера, фікус ліроподібний, заміокулькас і маранта"), "uk")
        assertEquals(LiaPlantCards.MAX_CARDS, Regex("(?m)^# ").findAll(block).count())
        assertTrue(block.length < 4000)
    }
}
