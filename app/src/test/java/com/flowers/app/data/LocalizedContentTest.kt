package com.flowers.app.data

import com.flowers.app.data.content.CodeTexts
import com.flowers.app.data.content.ContentLocalizer
import com.flowers.app.data.local.entity.CarePodEntity
import com.flowers.app.data.local.entity.CatalogPlantEntity
import com.flowers.app.data.model.SymptomTreeRoot
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class LocalizedContentTest {

    private fun asset(path: String) = File("src/main/assets/$path").readText()
    private val cyrillic = Regex("[\\u0400-\\u04FF]")
    private val latinOnly = listOf("en", "de", "es")

    private val plants: List<CatalogPlantEntity> =
        Gson().fromJson(asset("content/PLANT_CATALOG.json"), object : TypeToken<List<CatalogPlantEntity>>() {}.type)
    private val pods: List<CarePodEntity> =
        Gson().fromJson(asset("content/CARE_PODS.json"), object : TypeToken<List<CarePodEntity>>() {}.type)

    private fun localizer(language: String) = ContentLocalizer(::asset) { language }

    /** Same keys, array sizes and every non-text value as the Ukrainian original. */
    private fun assertSameShape(original: JsonElement, translated: JsonElement, path: String) {
        when {
            original.isJsonObject -> {
                assertEquals(path, original.asJsonObject.keySet(), translated.asJsonObject.keySet())
                original.asJsonObject.entrySet().forEach { (key, value) ->
                    val other = translated.asJsonObject.get(key)
                    if (!key.endsWith("_uk")) assertSameShape(value, other, "$path.$key")
                    else if (value is JsonArray) assertEquals("$path.$key", value.size(), other.asJsonArray.size())
                }
            }
            original.isJsonArray -> {
                assertEquals(path, original.asJsonArray.size(), translated.asJsonArray.size())
                original.asJsonArray.forEachIndexed { i, value -> assertSameShape(value, translated.asJsonArray[i], "$path[$i]") }
            }
            else -> assertEquals(path, original, translated)
        }
    }

    @Test
    fun everyPlantAndCardIsTranslated() {
        listOf("en", "de", "es", "ru").forEach { language ->
            val localizer = localizer(language)
            plants.forEach { original ->
                val plant = localizer.plant(original)
                assertFalse("$language ${plant.id}", plant.light == original.light)
                assertFalse("$language ${plant.id}", plant.soilType == original.soilType)
                assertEquals(original.toxicToPets, plant.toxicToPets)
                if (language in latinOnly) {
                    listOf(plant.nameUk, plant.popularName, plant.difficulty, plant.light, plant.soilType)
                        .forEach { assertFalse("$language ${plant.id}: $it", cyrillic.containsMatchIn(it)) }
                }
            }
            pods.forEach { original ->
                val pod = localizer.pod(original)
                assertFalse("$language ${pod.id}", pod.contentUk == original.contentUk)
                if (language in latinOnly) {
                    assertFalse("$language ${pod.id}", cyrillic.containsMatchIn(pod.titleUk + pod.contentUk))
                }
            }
        }
    }

    @Test
    fun symptomTreesMatchTheOriginalStructure() {
        val original = JsonParser.parseString(asset("content/SYMPTOM_DECISION_TREE.json"))
        listOf("en", "de", "es", "ru").forEach { language ->
            val text = asset(localizer(language).symptomTreeAsset())
            assertSameShape(original, JsonParser.parseString(text), language)
            Gson().fromJson(text, SymptomTreeRoot::class.java)
            if (language in latinOnly) assertFalse(language, cyrillic.containsMatchIn(text))
        }
    }

    @Test
    fun ukrainianStaysOriginalAndOtherLanguagesFallBackToEnglish() {
        assertEquals(plants.first(), localizer("uk").plant(plants.first()))
        assertEquals(localizer("en").plant(plants.first()), localizer("pl").plant(plants.first()))
        val generated = plants.first().copy(id = "ai_made_card")
        assertEquals(generated, localizer("en").plant(generated))
    }

    @Test
    fun switchingLanguageChangesTheDisplayButNotTheStoredRow() {
        var language = "en"
        val localizer = ContentLocalizer(::asset) { language }
        val stored = plants.first()
        val copy = stored.copy()
        val english = localizer.plant(stored).nameUk
        language = "de"
        assertFalse(english == localizer.plant(stored).nameUk)
        language = "uk"
        assertEquals(copy, localizer.plant(stored))
        assertEquals(copy, stored)
    }

    @Test
    fun unmappedUkrainianErrorsAreNotShownInOtherLanguages() {
        val ukrainian = "Не вдалося обробити фотографію."
        listOf("en", "de", "es").forEach { assertEquals(CodeTexts.of(it).genericError, CodeTexts.of(it).unmapped(ukrainian)) }
        assertEquals(CodeTexts.of("ru").genericError, CodeTexts.of("ru").unmapped(ukrainian))
        assertEquals(ukrainian, CodeTexts.of("uk").unmapped(ukrainian))
        assertEquals("Disk I/O error", CodeTexts.of("en").unmapped("Disk I/O error"))
    }

    @Test
    fun serviceMessagesMapToTheirOwnMeaning() {
        val t = CodeTexts.of("en")
        assertEquals(t.cardFailed, t.forServiceMessage("Не вдалося розпізнати відповідь ШІ для цієї рослини. Спробуйте уточнити назву."))
        assertEquals(t.notRecognised, t.forServiceMessage("Не вдалося розпізнати рослину за фотографією. Спробуйте інший ракурс або введіть дані вручну."))
        // Has its own string resource and must not be swallowed here.
        assertEquals(null, t.forServiceMessage(com.flowers.app.data.remote.AiErrorMapper.MSG_UNKNOWN))
    }

    @Test
    fun codeTextsHaveNoCyrillicForLatinLanguages() {
        (latinOnly + "pl").forEach { language ->
            val t = CodeTexts.of(language)
            listOf(
                t.watered, t.snoozed(2), t.skipped, t.symptom, t.probableCause, t.confidence, t.approximate,
                t.visibleSymptoms, t.alternatives, t.noAlternatives, t.actionPlan, t.followUp,
                t.wateredDaysAgoOverwater(2), t.wateredDaysAgoDry(9), t.wateredDaysAgo(null), t.defaultCause,
                t.defaultExplanation, t.defaultAction, t.saveFailed, t.careTip("Monstera"),
                t.diagnosisFailed, t.notAPlant, t.photoUnreadable, t.cardFailed, t.outOfMemory, t.genericError, t.notRecognised
            ).forEach { assertFalse("$language: $it", cyrillic.containsMatchIn(it)) }
        }
    }
}
