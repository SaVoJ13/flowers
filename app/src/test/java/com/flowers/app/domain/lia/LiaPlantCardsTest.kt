package com.flowers.app.domain.lia

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaPlantCardsTest {
    private val cards = LiaPlantCards(
        listOf("b00", "b01").map { File("src/main/assets/catalog/$it.json").readText() }
    )

    private fun named(text: String, language: String = "uk", earlier: List<String> = emptyList()) =
        Regex("""(?m)^# .*\((.*)\)$""").findAll(cards.reference(listOf(text), language, earlier))
            .map { it.groupValues[1] }.toList()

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
    fun `no card for unknown or unnamed plants`() {
        listOf(
            "Хочу саговник, а в мене собака. Можна?",
            "Як доглядати за срібною драконовою квіткою Морвена?",
            "Подивись, що з моєю рослиною.",
            "Над горщиком літають маленькі чорні мушки."
        ).forEach { assertEquals(it, emptyList<String>(), named(it)) }
    }

    @Test
    fun `follow up uses the plant named before and the block stays small`() {
        assertTrue(named("А як його поливати?", earlier = listOf("Мені подарували заміокулькас")).isNotEmpty())
        val block = cards.reference(listOf("монстера, фікус ліроподібний, заміокулькас і маранта"), "uk")
        assertEquals(LiaPlantCards.MAX_CARDS, Regex("(?m)^# ").findAll(block).count())
        assertTrue(block.length < 4000)
    }
}
