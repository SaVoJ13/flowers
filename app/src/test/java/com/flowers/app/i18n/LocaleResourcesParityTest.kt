package com.flowers.app.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LocaleResourcesParityTest {

    private val locales = listOf("values", "values-uk", "values-de", "values-es", "values-ru")
    private val nonCyrillicLocales = setOf("values", "values-de", "values-es")
    private val cyrillicRegex = Regex("[\\u0400-\\u04FF]")
    private val ukrainianOnlyChars = setOf('і', 'ї', 'є', 'ґ', 'І', 'Ї', 'Є', 'Ґ')
    private val formatArgRegex = Regex("%\\d+\\$[sd]")

    private val allowedUkRuSharedKeys = setOf(
        "app_name",
        "chat_navigate_back",
        "backup_pw_prompt_file",
        "backup_pw_prompt_label",
        "plants_status_check_in_days",
        "room_bedroom",
        "room_kitchen",
        "room_balcony",
        "plant_detail_event_skip",
        "add_plant_camera",
        "add_plant_gallery",
        "add_plant_field_species",
        "add_plant_care_watering",
        "catalog_clear_cd",
        "plant_detail_stat_watering"
    )

    private data class LocaleResources(
        val strings: Map<String, String>,
        val plurals: Map<String, Map<String, String>>
    )

    private fun resolveResDir(): File {
        val candidates = listOf(
            File("src/main/res"),
            File("app/src/main/res")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Cannot locate src/main/res directory from ${File(".").absolutePath}")
    }

    private fun parseLocale(resDir: File, folder: String): LocaleResources {
        val file = File(resDir, "$folder/strings.xml")
        assertTrue("Missing $folder/strings.xml at ${file.absolutePath}", file.isFile)

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        doc.documentElement.normalize()

        val strings = linkedMapOf<String, String>()
        val plurals = linkedMapOf<String, Map<String, String>>()

        val children = doc.documentElement.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            when (node.tagName) {
                "string" -> {
                    if (node.getAttribute("translatable") == "false") continue
                    val name = node.getAttribute("name")
                    assertTrue("Empty <string name> in $folder", name.isNotBlank())
                    assertFalse("Duplicate <string name=\"$name\"> in $folder", strings.containsKey(name))
                    val value = node.textContent.trim()
                    assertTrue("Empty translation for <string name=\"$name\"> in $folder", value.isNotEmpty())
                    strings[name] = value
                }
                "plurals" -> {
                    val name = node.getAttribute("name")
                    assertTrue("Empty <plurals name> in $folder", name.isNotBlank())
                    assertFalse("Duplicate <plurals name=\"$name\"> in $folder", plurals.containsKey(name))
                    val items = linkedMapOf<String, String>()
                    val itemNodes = node.getElementsByTagName("item")
                    for (j in 0 until itemNodes.length) {
                        val item = itemNodes.item(j) as Element
                        val qty = item.getAttribute("quantity")
                        assertTrue("Empty quantity in <plurals name=\"$name\"> ($folder)", qty.isNotBlank())
                        assertFalse("Duplicate quantity '$qty' in <plurals name=\"$name\"> ($folder)", items.containsKey(qty))
                        val value = item.textContent.trim()
                        assertTrue("Empty item '$qty' in <plurals name=\"$name\"> ($folder)", value.isNotEmpty())
                        items[qty] = value
                    }
                    plurals[name] = items
                }
            }
        }
        return LocaleResources(strings, plurals)
    }

    private fun extractFormatArgs(text: String): List<String> =
        formatArgRegex.findAll(text).map { it.value }.toList().sorted()

    @Test
    fun allFiveLocalesHaveParityNoFallbackAndValidPlaceholders() {
        val resDir = resolveResDir()
        val parsed = locales.associateWith { parseLocale(resDir, it) }
        val base = parsed.getValue("values-uk")

        for (folder in locales) {
            val current = parsed.getValue(folder)
            assertEquals("String key mismatch in $folder", base.strings.keys, current.strings.keys)
            assertEquals("Plurals key mismatch in $folder", base.plurals.keys, current.plurals.keys)

            for ((key, baseVal) in base.strings) {
                val locVal = current.strings.getValue(key)
                assertEquals(
                    "Format args mismatch for '$key' in $folder",
                    extractFormatArgs(baseVal),
                    extractFormatArgs(locVal)
                )
                if (folder in nonCyrillicLocales) {
                    assertFalse(
                        "Unexpected Cyrillic character in '$key' ($folder): $locVal",
                        cyrillicRegex.containsMatchIn(locVal)
                    )
                }
                if (folder != "values-uk" && key !in allowedUkRuSharedKeys) {
                    assertFalse(
                        "Fallback to Ukrainian text detected for '$key' in $folder",
                        locVal == baseVal
                    )
                }
                if (folder == "values-ru") {
                    assertFalse(
                        "Ukrainian-only character found in '$key' ($folder): $locVal",
                        locVal.any { it in ukrainianOnlyChars }
                    )
                }
            }

            val requiredQuantities = when (folder) {
                "values-uk", "values-ru" -> setOf("one", "few", "many", "other")
                else -> setOf("one", "other")
            }

            for ((pluralKey, baseItems) in base.plurals) {
                val locItems = current.plurals.getValue(pluralKey)
                assertTrue(
                    "Missing plural quantities $requiredQuantities for '$pluralKey' in $folder (found ${locItems.keys})",
                    locItems.keys.containsAll(requiredQuantities)
                )
                val expectedArgs = extractFormatArgs(baseItems.getValue("other"))
                for ((qty, text) in locItems) {
                    assertEquals(
                        "Format args mismatch for plural '$pluralKey[$qty]' in $folder",
                        expectedArgs,
                        extractFormatArgs(text)
                    )
                    if (folder in nonCyrillicLocales) {
                        assertFalse(
                            "Unexpected Cyrillic character in plural '$pluralKey[$qty]' ($folder)",
                            cyrillicRegex.containsMatchIn(text)
                        )
                    }
                    if (folder == "values-ru") {
                        assertFalse(
                            "Ukrainian-only character in plural '$pluralKey[$qty]' ($folder)",
                            text.any { it in ukrainianOnlyChars }
                        )
                    }
                }
            }
        }
    }
}
