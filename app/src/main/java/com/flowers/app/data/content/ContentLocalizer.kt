package com.flowers.app.data.content

import com.flowers.app.data.local.entity.CarePodEntity
import com.flowers.app.data.local.entity.CatalogPlantEntity
import com.google.gson.JsonParser
import kotlinx.coroutines.flow.MutableStateFlow

/** Bumped by the activity, so flows that already exist re-read content after a language change. */
object ContentLanguage {
    val changes = MutableStateFlow("")
}

/**
 * Overlays translations of the bundled content by id at display time.
 * The database keeps the Ukrainian originals; cards without a translation (AI-made) stay as they are.
 */
class ContentLocalizer(
    private val readAsset: (String) -> String,
    private val language: () -> String
) {
    private class Overlay(
        val plants: Map<String, Map<String, String>>,
        val pods: Map<String, Map<String, String>>
    )

    private val cache = java.util.concurrent.ConcurrentHashMap<String, Overlay>()

    /** "uk" shows the originals; a language without a file gets English. */
    fun language(): String = runCatching { language.invoke() }.getOrDefault("uk")
        .let { if (it == "uk" || it in TRANSLATED) it else "en" }

    fun symptomTreeAsset(language: String = language()): String =
        if (language == "uk") "content/SYMPTOM_DECISION_TREE.json" else "content/i18n/symptoms_$language.json"

    fun plant(plant: CatalogPlantEntity): CatalogPlantEntity {
        val text = overlay()?.plants?.get(plant.id) ?: return plant
        return plant.copy(
            nameUk = text["name_uk"] ?: plant.nameUk,
            popularName = text["popular_name"] ?: plant.popularName,
            difficulty = text["difficulty"] ?: plant.difficulty,
            light = text["light"] ?: plant.light,
            soilType = text["soil_type"] ?: plant.soilType
        )
    }

    /** Translated and re-sorted: the database orders by the Ukrainian name, which is not shown. */
    fun plants(list: List<CatalogPlantEntity>): List<CatalogPlantEntity> {
        val language = language()
        if (language == "uk") return list
        val collator = java.text.Collator.getInstance(java.util.Locale.forLanguageTag(language))
        return list.map(::plant).sortedWith { a, b -> collator.compare(a.nameUk, b.nameUk) }
    }

    fun pod(pod: CarePodEntity): CarePodEntity {
        val text = overlay()?.pods?.get(pod.id) ?: return pod
        return pod.copy(
            titleUk = text["title_uk"] ?: pod.titleUk,
            contentUk = text["content_uk"] ?: pod.contentUk
        )
    }

    private fun overlay(): Overlay? {
        val language = language()
        if (language == "uk") return null
        return cache[language] ?: runCatching {
            val root = JsonParser.parseString(readAsset("content/i18n/$language.json")).asJsonObject
            fun section(name: String) = root.getAsJsonObject(name).entrySet().associate { (id, fields) ->
                id to fields.asJsonObject.entrySet().associate { it.key to it.value.asString }
            }
            Overlay(section("plants"), section("pods"))
        }.getOrNull()?.also { cache[language] = it }
    }

    private companion object {
        val TRANSLATED = setOf("en", "de", "es", "ru")
    }
}
