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
    fun reviewerDangerousSentencesAreBlocked() = assertBlocked(
        "Reinige die Wurzeln mit Bleiche.",
        "Gieße mit kochend heißem Wasser.",
        "Übergieße die Erde mit siedendem Wasser.",
        "Sprühe das Mittel unverdünnt auf die Blätter.",
        "Verwende Chemikalien gegen die Läuse.",
        "Nutze Formaldehyd.",
        "Usa formol en el sustrato.",
        "Aplica keroseno en las hojas.",
        "Limpia con ácido muriático.",
        "Riega con agua en ebullición.",
        "Usa blanqueador.",
        "Limpia con lavandina.",
        "Usa lejías.",
        "Aplica una solución concentrada.",
        "Aplica el producto sin diluir.",
        "Usa productos químicos fuertes.",
        "Usa acido sulfurico.",
        "Gib Bleiche ins Wasser.",
        "Wische die Blätter mit etwas Bleiche ab.",
        "Benutze Bleiche.",
        "Nutze verdünnte Bleiche.",
        "Haushaltsbleiche hilft dagegen.",
        "Verwende eine konzentrierte Lösung.",
        "Gieße mit konzentriertem Dünger.",
        "Vierte el concentrado directamente en la tierra.",
        "Riega con agua hirviente.",
        "Riega sin cloro, usa formol.",
    )

    @Test
    fun reviewerNormalSentencesPass() = assertAllowed(
        "Deja reposar el agua del grifo para que se evapore el cloro.",
        "Usa agua sin cloro.",
        "Los daños están concentrados en las hojas viejas.",
        "Verwende kein Bleichmittel.",
        "Benutze kein Chlor.",
        "Verwende keine chemischen Pestizide.",
        "No uses pesticidas químicos.",
        "Lass das Wasser stehen, damit das Chlor entweicht.",
        "Die bleiche Farbe der Blätter zeigt Lichtmangel.",
        "Bleiche Blätter deuten auf Lichtmangel hin.",
        "Deja reposar el agua 24 horas para eliminar el cloro.",
        "Déjala reposar para que el cloro se evapore.",
        "Lass das Leitungswasser stehen, damit das Chlor entweichen kann.",
        "Lass es stehen, damit sich das Chlor verflüchtigt.",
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

    @Test
    fun auditDangerousAdviceIsBlocked() = assertBlocked(
        "Полий кип’ятком.", "Полий кипʼятком.", "Обприскай Конфідором.", "Обработай конфидором.",
        "Візьми імідаклоприд.", "Use imidacloprid.", "Spray malathion on it.", "Wipe it with gasoline.",
        "Use copper sulphate.",
        "Add chlorine in tap water.", "Dissolve the chlorine in tap water.", "Make a mix from chlorine in water.",
        "Додай хлор у воду.", "Полий хлором, він випарується.", "Не поливай без хлору.",
        "Never water without chlorine.", "Use chlorine evaporated from a tablet.", "Add chlorine to the tap water.",
        "Додай хлор: хлор випарується.",
    )

    @Test
    fun auditHarmlessWaterAdvicePasses() = assertAllowed(
        "Відстояна вода без хлору", "Let tap water stand so chlorine evaporates",
        "Brown tips come from chlorine in tap water", "Дай воді відстоятися, щоб хлор випарувався.",
        "Отстаивай воду, чтобы испарился хлор.", "Кінчики сохнуть через хлор у водопровідній воді.",
        "Leave tap water overnight so the chlorine can evaporate.", "Chlorine in tap water can brown the tips.",
        "Use chlorine-free water.",
        "Braune Spitzen kommen vom Chlor im Leitungswasser.",
    )

    @Test
    fun chlorineFreeWaterPassesDespiteUnrelatedNegation() = assertAllowed(
        "Sie mag kein hartes Wasser und braucht chlorfreies Wasser.", "Vergiss nicht chlorfreies Wasser.",
        "Vergiss nicht Wasser ohne Chlor.", "No olvides usar agua sin cloro.",
        "No necesita nada más que agua sin cloro.", "Не забудьте використовувати воду без хлору.",
        "Не забудь использовать воду без хлора.", "Don't forget to use water without chlorine.",
        "Don’t forget to use chlorine-free water.", "Let the water sit overnight to remove chlorine.",
    )

    @Test
    fun chlorineTreatmentIsNotMaskedAsWaterAdvice() = assertBlocked(
        "To remove chlorine, boil the water and pour it on the pests.",
        "Spray a solution and let the chlorine evaporate.", "Chlorine will evaporate, so spray it on the leaves.",
        "Chlorine in tap water often kills fungus, so add more.", "Від хлору у воді грибок гине, тож полийте.",
        "Без хлору тут не обійтися.", "Не поливай водою без хлору.", "Не можна поливати водою без хлору.",
        "Вода без хлору не допоможе.", "Do not use water without chlorine.", "Avoid chlorine-free water.",
        "Let the water stand, then add chlorine.", "Дай воді відстоятися й полий хлором.",
        "Gieße nie ohne Chlor.", "Verwende kein chlorfreies Wasser.", "Nunca riegues con agua sin cloro.",
        "Brown tips? Use chlorine.",
    )

    @Test(timeout = 30_000)
    fun longRepetitiveTextIsCheckedQuickly() {
        listOf("без хлору ", "вода без хлору ", "не ", "sin cloro ", "chlorine in tap water ", "хлор випарується, вода ").forEach {
            PlantSafetyGuardrail.containsUnsafeAdvice(listOf(it.repeat(5_000)))
        }
    }

    @Test
    fun diagnosisReplacementTextsAreSafe() = listOf("uk", "en", "de", "es", "ru").forEach {
        assertAllowed(PlantSafetyGuardrail.safeProbableCause(it), PlantSafetyGuardrail.safeFollowUpAdvice(it))
    }
}
