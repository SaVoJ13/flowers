package com.flowers.app.domain

import android.content.Context
import com.flowers.app.R
import com.flowers.app.data.local.entity.PlantEntity
import com.flowers.app.ui.settings.AppLanguageManager
import java.util.Calendar
import java.util.TimeZone

object SoilCheckAdvisor {

    enum class Season {
        WINTER, SPRING, SUMMER, AUTUMN
    }

    /**
     * Returns an adaptive soil check advice for the specified plant.
     * Takes into account species advice from Room v3, taxonomy groups, light conditions, and season.
     * If data is insufficient, returns a cautious manual check recommendation.
     */
    fun getSoilCheckAdvice(
        plant: PlantEntity,
        currentDate: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val season = getSeason(currentDate, timeZone)

        // 1. If personalized advice from Room v3 is available, prioritize it
        val personalAdvice = plant.wateringAdvice?.trim()
        if (!personalAdvice.isNullOrBlank()) {
            val seasonalNote = getSeasonalNote(season)
            return if (personalAdvice.contains("зим", ignoreCase = true) ||
                personalAdvice.contains("літ", ignoreCase = true)
            ) {
                personalAdvice
            } else {
                "$personalAdvice $seasonalNote".trim()
            }
        }

        // 2. Identify taxonomic group heuristic
        val combinedText = "${plant.botanicalName.orEmpty()} ${plant.speciesName.orEmpty()} ${plant.customName} ${plant.speciesId.orEmpty()}".lowercase()

        val baseAdvice = when {
            isSucculentOrCactus(combinedText) -> {
                "Ґрунт має повністю просохнути між перевірками. Уникайте застою води в піддоні."
            }
            isFicus(combinedText) -> {
                "Перевірте ґрунт на глибину 3–5 см: фікус поливайте, коли верхній шар підсох, а глибше ще злегка вологий. Не допускайте ні застою води, ні сильного пересихання."
            }
            isAroid(combinedText) -> {
                "Перевірте верхні 2–3 см ґрунту: поливайте лише тоді, коли верхній шар підсох."
            }
            isMoistureLoving(combinedText) -> {
                "Ґрунт має залишатися помірно вологим, але без застою води. Не допускайте пересихання."
            }
            else -> {
                "Вид визначено не точно, тому перевірте вологість ґрунту вручну (пальцем або дерев'яною шпажкою) і поливайте лише за потреби."
            }
        }

        // 3. Modifier based on light conditions
        val lightModifier = when (plant.lightLevel.uppercase()) {
            "DIRECT" -> " На прямому сонці ґрунт випаровує вологу швидше."
            "SHADE" -> " У затінку волога утримується довше — перевіряйте глибше."
            else -> ""
        }

        // 4. Modifier based on season
        val seasonModifier = " " + getSeasonalNote(season)

        return "$baseAdvice$lightModifier$seasonModifier".trim()
    }

    fun getSoilCheckAdvice(
        context: Context,
        plant: PlantEntity,
        currentDate: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val localizedContext = AppLanguageManager.wrapContextWithSavedLocale(context)
        val season = getSeason(currentDate, timeZone)

        val personalAdvice = plant.wateringAdvice?.trim()
        if (!personalAdvice.isNullOrBlank()) {
            val seasonalNote = getSeasonalNote(localizedContext, season)
            return if (personalAdvice.contains("зим", ignoreCase = true) ||
                personalAdvice.contains("літ", ignoreCase = true) ||
                personalAdvice.contains("winter", ignoreCase = true) ||
                personalAdvice.contains("summer", ignoreCase = true) ||
                personalAdvice.contains("sommer", ignoreCase = true) ||
                personalAdvice.contains("verano", ignoreCase = true) ||
                personalAdvice.contains("invierno", ignoreCase = true) ||
                personalAdvice.contains("лет", ignoreCase = true)
            ) {
                personalAdvice
            } else {
                "$personalAdvice $seasonalNote".trim()
            }
        }

        val combinedText = "${plant.botanicalName.orEmpty()} ${plant.speciesName.orEmpty()} ${plant.customName} ${plant.speciesId.orEmpty()}".lowercase()

        val baseAdviceRes = when {
            isSucculentOrCactus(combinedText) -> R.string.soil_advice_succulent
            isFicus(combinedText) -> R.string.soil_advice_ficus
            isAroid(combinedText) -> R.string.soil_advice_aroid
            isMoistureLoving(combinedText) -> R.string.soil_advice_moisture
            else -> R.string.soil_advice_fallback
        }
        val baseAdvice = localizedContext.getString(baseAdviceRes)

        val lightModifier = when (plant.lightLevel.uppercase()) {
            "DIRECT" -> " " + localizedContext.getString(R.string.soil_advice_light_direct)
            "SHADE" -> " " + localizedContext.getString(R.string.soil_advice_light_shade)
            else -> ""
        }

        val seasonModifier = " " + getSeasonalNote(localizedContext, season)

        return "$baseAdvice$lightModifier$seasonModifier".trim()
    }

    private fun getSeasonalNote(context: Context, season: Season): String {
        val resId = when (season) {
            Season.WINTER -> R.string.soil_advice_season_winter
            Season.SUMMER -> R.string.soil_advice_season_summer
            Season.SPRING -> R.string.soil_advice_season_spring
            Season.AUTUMN -> R.string.soil_advice_season_autumn
        }
        return context.getString(resId)
    }

    fun getSeason(currentDate: Long, timeZone: TimeZone = TimeZone.getDefault()): Season {
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = currentDate
        }
        return when (calendar.get(Calendar.MONTH)) {
            Calendar.DECEMBER, Calendar.JANUARY, Calendar.FEBRUARY -> Season.WINTER
            Calendar.MARCH, Calendar.APRIL, Calendar.MAY -> Season.SPRING
            Calendar.JUNE, Calendar.JULY, Calendar.AUGUST -> Season.SUMMER
            else -> Season.AUTUMN
        }
    }

    private fun getSeasonalNote(season: Season): String {
        return when (season) {
            Season.WINTER -> "(Взимку полив скорочують через повільніший ріст)."
            Season.SUMMER -> "(У літню спеку ґрунт просихає швидше)."
            Season.SPRING -> "(Навесні рослина починає активний ріст)."
            Season.AUTUMN -> "(Восени поступово зменшуйте частоту перевірок)."
        }
    }

    private fun isSucculentOrCactus(text: String): Boolean {
        val keywords = listOf(
            "succulent", "cactus", "cacti", "сукулент", "кактус",
            "zamioculcas", "заміокулькас", "sansevieria", "сансев",
            "crassula", "крассул", "товстян", "aloe", "алое",
            "echeveria", "ехев", "haworthia", "хавор",
            "sedum", "очиток", "mammillaria", "маммілярія",
            "kalanchoe", "каланхое", "euphorbia", "молочай"
        )
        return keywords.any { text.contains(it) }
    }

    private fun isFicus(text: String): Boolean {
        val keywords = listOf("ficus", "фікус", "lyrata", "elastica", "benjamina")
        return keywords.any { text.contains(it) }
    }

    private fun isAroid(text: String): Boolean {
        val keywords = listOf(
            "monstera", "монстера", "philodendron", "філодендрон",
            "epipremnum", "епіпремнум", "pothos", "потос",
            "spathiphyllum", "спатифілум", "anthurium", "антуріум",
            "syngonium", "сингоніум", "aglaonema", "аглаонема",
            "dieffenbachia", "дифенбах"
        )
        return keywords.any { text.contains(it) }
    }

    private fun isMoistureLoving(text: String): Boolean {
        val keywords = listOf(
            "fern", "папороть", "nephrolepis", "нефролепіс", "asplenium", "аспленій",
            "calathea", "калатея", "maranta", "маранта", "ctenanthe", "ктенанта",
            "stromanthe", "строманта", "fittonia", "фітонія", "begonia", "бегонія",
            "chlorophytum", "хлорофітум"
        )
        return keywords.any { text.contains(it) }
    }
}
