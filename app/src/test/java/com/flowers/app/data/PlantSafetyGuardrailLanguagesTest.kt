package com.flowers.app.data

import com.flowers.app.data.remote.PlantSafetyGuardrail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlantSafetyGuardrailLanguagesTest {

    private fun assertBlocked(vararg texts: String) = texts.forEach {
        assertTrue(it, PlantSafetyGuardrail.containsUnsafeAdvice(listOf(it)))
    }

    private fun assertAllowed(vararg texts: String) = texts.forEach {
        assertFalse(it, PlantSafetyGuardrail.containsUnsafeAdvice(listOf(it)))
    }

    @Test
    fun germanDangerousAdviceIsBlocked() = assertBlocked(
        "Sprühe ein Insektizid auf die Blätter.",
        "Behandle die Erde mit einem Fungizid.",
        "Wische die Blätter mit Bleichmittel ab.",
        "Reinige die Stelle mit Aceton.",
        "Nimm etwas Benzin.",
        "Gieße mit kochendem Wasser.",
        "Gib Schwefelsäure ins Gießwasser.",
        "Verdünne das Konzentrat nicht.",
        "Verwende keine Pestizide, sondern Bleichmittel.",
    )

    @Test
    fun spanishDangerousAdviceIsBlocked() = assertBlocked(
        "Rocía un insecticida sobre las hojas.",
        "Aplica un fungicida al sustrato.",
        "Limpia las hojas con lejía.",
        "Desinfecta con cloro.",
        "Usa un poco de gasolina.",
        "Riega con agua hirviendo.",
        "Aplica el producto concentrado.",
        "No uses pesticidas, usa lejía.",
    )

    @Test
    fun germanNormalAdviceAndPureProhibitionPass() = assertAllowed(
        "Verwende keine Pestizide.",
        "Verwenden Sie niemals Bleichmittel oder Insektizide zu Hause.",
        "Die Pflanze mag saure Erde.",
        "Prüfe die Konzentration des Düngers laut Packung.",
        "Halte das Gieß-Intervall ein.",
        "Das sieht nach Chlorose aus, der Chlorophyllgehalt sinkt.",
        "Die chlorotischen Blätter gehören zum Chlorophytum.",
    )

    @Test
    fun spanishNormalAdviceAndPureProhibitionPass() = assertAllowed(
        "No uses pesticidas.",
        "Nunca utilices lejía ni insecticidas en casa.",
        "A esta planta le gusta el suelo ácido.",
        "Cuida la concentración de luz.",
        "Las hojas muestran clorosis y poca clorofila.",
    )

    @Test
    fun fallbackTextsFollowTheLanguageAndAreThemselvesSafe() {
        val cyrillic = Regex("[\\u0400-\\u04FF]")
        listOf("en", "de", "es", "pl").forEach { language ->
            val texts = PlantSafetyGuardrail.safeFirstAidSteps(language) +
                PlantSafetyGuardrail.safetyNotice(language) + PlantSafetyGuardrail.preliminaryNotice(language)
            texts.forEach { assertFalse("$language: $it", cyrillic.containsMatchIn(it)) }
        }
        listOf("uk", "en", "de", "es", "ru").forEach { language ->
            val steps = PlantSafetyGuardrail.safeFirstAidSteps(language)
            assertEquals(5, steps.size)
            assertFalse(language, PlantSafetyGuardrail.containsUnsafeAdvice(steps))
        }
    }

    @Test
    fun sanitizedStepsUseTheRequestedLanguage() {
        val (steps, sanitized) = PlantSafetyGuardrail.sanitizeFirstAidSteps(listOf("Use bleach."), "es")
        assertTrue(sanitized)
        assertEquals(PlantSafetyGuardrail.safeFirstAidSteps("es"), steps)
    }
}
