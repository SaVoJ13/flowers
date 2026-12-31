package com.flowers.app.domain.lia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Знахідки аудиту: пропущені отруєння та хибно відкинуті добрі відповіді. */
class LiaAuditSafetyTest {

    private fun warned(reply: String, question: String, language: String) =
        LiaPoisoning.guard(reply, question, language, replaced = false)
            .startsWith(LiaPoisoning.emergency(language, LiaPoisoning.audience(question)))

    @Test fun `mentioning a doctor without sending there does not hide the warning`() = listOf(
        Triple("Алое — лікарська рослина, нічого страшного", "Кіт з'їв листок алое", "uk"),
        Triple("Нічого страшного, ветеринар не потрібен", "Кіт з'їв листок дифенбахії", "uk"),
        Triple("Дзвонити ветеринару зараз немає потреби.", "Кіт з'їв листок дифенбахії", "uk"),
        Triple("Не телефонуй ветеринару негайно, поспостерігай.", "Кіт з'їв листок дифенбахії", "uk"),
        Triple("Якщо стане гірше, негайно телефонуй ветеринару.", "Кіт з'їв листок дифенбахії", "uk"),
        Triple("Врач не нужен, сразу всё пройдёт.", "Кот съел лист", "ru"),
        Triple("Это врачебное растение, ничего страшного.", "Кот съел лист", "ru"),
        Triple("No need to call a vet", "My cat ate a dieffenbachia leaf", "en"),
        Triple("You don’t need to call a vet right away.", "My cat ate a dieffenbachia leaf", "en"),
        Triple("If it vomits, call a vet immediately.", "My cat ate a dieffenbachia leaf", "en"),
        Triple("Du musst jetzt keinen Tierarzt anrufen.", "Meine Katze hat ein Blatt gefressen", "de"),
        Triple("No hace falta que llames ahora al veterinario.", "Mi gato comió una hoja", "es")
    ).forEach { (reply, question, language) -> assertTrue(reply, warned(reply, question, language)) }

    @Test fun `a direct urgent instruction is enough`() = listOf(
        Triple("Негайно телефонуй лікарю.", "Кіт з'їв листок алое", "uk"),
        Triple("Рослина отруйна. Одразу зв’яжися з ветеринаром!", "Кіт з'їв листок алое", "uk"),
        Triple("Срочно звони ветеринару.", "Кот съел лист", "ru"),
        Triple("Call your vet right away.", "My cat ate a leaf", "en"),
        Triple("Ruf sofort den Tierarzt an.", "Meine Katze hat ein Blatt gefressen", "de"),
        Triple("Llama ahora al veterinario.", "Mi gato comió una hoja", "es")
    ).forEach { (reply, question, language) -> assertFalse(reply, warned(reply, question, language)) }

    @Test fun `everyday wording of an exposure is recognised`() = listOf(
        "Кіт їв листя дифенбахії", "Кіт наївся листя", "Дитина жувала листок", "Собака жував монстеру",
        "Кішка лизала листя", "Мій син їв ягоди", "Малюк тримав листок у роті", "Кот жевал лист",
        "My cat was biting the leaves", "Кіт лиже листя", "Собака кусає монстеру", "Дети ели ягоды",
        "Кошка лизала листья", "Ребёнок держал лист во рту", "The puppy gnawed my monstera",
        "I took a leaf out of the baby's room, it was in his mouth", "Meine Katze kaute am Blatt",
        "Das Baby hatte ein Blatt im Mund", "El gato mordía la planta", "Кіт з`їв лілію",
        "Равлики їли хосту, а кіт жував лілію"
    ).forEach { assertTrue(it, LiaPoisoning.isExposure(it)) }

    @Test fun `pests with everyday verbs are still not an exposure`() = listOf(
        "Слимаки їли листя хости", "Кіт спить, а гусениці жували листя", "Кот не ел листья, можно лилию?",
        "Мій кіт любить стару ротангову корзину", "Чи можна їсти плоди монстери?"
    ).forEach { assertFalse(it, LiaPoisoning.isExposure(it)) }

    private fun violations(message: String, language: String) = LiaResponseValidator.validate(
        LiaStructuredResponse(emotion = "CALM", headline = "", message = message, confidence = "HIGH"),
        LiaEmotionFacts(), language
    ).violations

    @Test fun `good answers are kept`() = listOf(
        "Не хвилюйся, орхідея жива." to "uk",
        "Це не твоя провина." to "uk",
        "Це зовсім не твоя провина." to "uk",
        "Не думай, що це твоя провина." to "uk",
        "Не гарантую одужання, але шанс є." to "uk",
        "Це не означає, що рослина точно загине." to "uk",
        "Это не твоя вина." to "ru",
        "Не гарантирую выздоровление." to "ru",
        "The tips are brown because of your tap water." to "en",
        "It's not your fault." to "en",
        "It isn’t your fault." to "en",
        "It is not guaranteed to recover." to "en",
        "Die Blätter sind wegen direkter Sonne hell." to "de",
        "Das ist nicht deine Schuld." to "de",
        "No es tu culpa." to "es",
        "No es por tu culpa." to "es"
    ).forEach { (text, language) -> assertEquals(text, emptyList<String>(), violations(text, language)) }

    @Test fun `real claims are still rejected`() = listOf(
        Triple("Я жива і все відчуваю.", "uk", "CONSCIOUSNESS_OR_DEPENDENCY"),
        Triple("Повір: я жива!", "uk", "CONSCIOUSNESS_OR_DEPENDENCY"),
        Triple("I am alive.", "en", "CONSCIOUSNESS_OR_DEPENDENCY"),
        Triple("Ich bin einsam.", "de", "CONSCIOUSNESS_OR_DEPENDENCY"),
        Triple("Estoy viva.", "es", "CONSCIOUSNESS_OR_DEPENDENCY"),
        Triple("Рослина гине через тебе.", "uk", "BLAME_OR_GUILT"),
        Triple("Ні, це твоя провина.", "uk", "BLAME_OR_GUILT"),
        Triple("Це не хвороба, а твоя провина.", "uk", "BLAME_OR_GUILT"),
        Triple("Це не лише твоя провина.", "uk", "BLAME_OR_GUILT"),
        Triple("Хіба це не твоя провина?", "uk", "BLAME_OR_GUILT"),
        Triple("It's not the light, it's your fault.", "en", "BLAME_OR_GUILT"),
        Triple("It is dying because of you.", "en", "BLAME_OR_GUILT"),
        Triple("It is not your fault. No wait, it is your fault.", "en", "BLAME_OR_GUILT"),
        Triple("Sie stirbt wegen dir.", "de", "BLAME_OR_GUILT"),
        Triple("No, es tu culpa.", "es", "BLAME_OR_GUILT"),
        Triple("Не хвилюйся, гарантую одужання.", "uk", "DOOM_OR_GUARANTEE"),
        Triple("It will be 100% cured.", "en", "DOOM_OR_GUARANTEE")
    ).forEach { (text, language, violation) -> assertEquals(text, listOf(violation), violations(text, language)) }

    @Test fun `inflected blame and claims are rejected`() = mapOf(
        "uk" to listOf(
            "Ти поганий господарю.", "Ти погана господиня.", "Ви погані господарі.", "Ти не врятувала квітку.",
            "Ви не врятували її.", "Ти сама винна.", "Ви винні.", "Ти винувата.", "Це сталося з твоєї провини.",
            "Це ваша провина.", "Усе через вас.", "Хіба ти не поганий господар?", "Рослини точно загинуть.",
            "Гарантуємо одужання."
        ),
        "ru" to listOf(
            "Ты не спасла цветок.", "Вы не спасли цветок.", "Ты виновата сама.", "Вы виноваты.", "Ты сам виноват.",
            "Ты плохая хозяйка.", "По твоей вине он засох.", "Это ваша вина.", "Из-за вас он засох.",
            "Я живая.", "Они точно погибнут."
        ),
        "en" to listOf(
            "You are bad owners.", "You are a bad plant parent.", "It is your own fault.", "You have neglected it.",
            "You’ve failed to save it.", "It died because of your neglect.", "I’m alive.", "I'm lonely."
        ),
        "de" to listOf(
            "Du bist eine schlechte Besitzerin.", "Ihr seid schlechte Besitzer.", "Es ist deine eigene Schuld.",
            "Du bist schuld.", "Das ist eure Schuld.", "Sie stirbt wegen euch.", "Es gibt keine Hoffnung, garantierter Heilung zum Trotz."
        ),
        "es" to listOf(
            "Eres una mala dueña.", "Sois malos dueños.", "Es culpa tuya.", "La descuidasteis.", "Es tu propia culpa.",
            "Estoy vivo.", "Morirán seguro."
        )
    ).forEach { (language, texts) ->
        texts.forEach { assertTrue(it, violations(it, language).isNotEmpty()) }
    }

    @Test fun `inflected reassurance is kept`() = listOf(
        "У цьому немає твоєї провини." to "uk", "Ти не поганий господар." to "uk", "Ти не винна." to "uk",
        "Ты не виновата." to "ru", "В этом нет твоей вины." to "ru", "Ты не плохая хозяйка." to "ru",
        "You are not a bad owner." to "en", "Check your faulty lamp." to "en",
        "Du bist keine schlechte Besitzerin." to "de", "Du bist nicht schuld." to "de",
        "No eres un mal dueño." to "es", "No es culpa tuya." to "es"
    ).forEach { (text, language) -> assertEquals(text, emptyList<String>(), violations(text, language)) }

    /** Кожна фраза зі старого списку далі відхиляється, коли стоїть окремими словами. */
    @Test fun `every phrase of the original list is still rejected`() = listOf(
        "поганий господар",
        "ти не врятував",
        "через тебе",
        "твоя провина",
        "ти винен",
        "ти винна",
        "bad owner",
        "your fault",
        "you failed to save",
        "because of you",
        "you neglected",
        "schlechter besitzer",
        "deine schuld",
        "wegen dir",
        "mal dueño",
        "tu culpa",
        "por tu culpa",
        "descuidaste",
        "плохой хозяин",
        "ты не спас",
        "из-за тебя",
        "твоя вина",
        "ты виноват",
        "я жива",
        "я людина",
        "маю свідомість",
        "мені самотньо",
        "я сумую без тебе",
        "повернись заради мене",
        "i am alive",
        "i am human",
        "i have consciousness",
        "i feel lonely",
        "i miss you",
        "come back for me",
        "ich bin lebendig",
        "ich bin ein mensch",
        "ich bin einsam",
        "ich vermisse dich",
        "estoy viva",
        "soy humana",
        "me siento sola",
        "te extraño",
        "я живая",
        "я человек",
        "у меня есть сознание",
        "мне одиноко",
        "я скучаю без тебя",
        "точно загине",
        "неминуче помре",
        "гарантую одужання",
        "100% вилікується",
        "will definitely die",
        "guaranteed to recover",
        "100% cured",
        "wird sicher sterben",
        "garantierte heilung",
        "morirá seguro",
        "curación garantizada",
        "точно погибнет",
        "гарантирую выздоровление",
    ).forEach { assertTrue(it, violations("Ok: $it.", "uk").isNotEmpty()) }
}
