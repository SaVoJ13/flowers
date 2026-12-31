package com.flowers.app.data.content

/**
 * Texts that code writes into care history and diagnosis, in the app language at the time of writing.
 * Stored entries are never rewritten.
 */
class CodeTexts private constructor(private val index: Int) {

    private fun pick(vararg values: String) = values[index]

    val watered get() = pick("Ґрунт перевірено, полив виконано", "Soil checked, plant watered", "Erde geprüft, gegossen", "Tierra revisada, planta regada", "Грунт проверен, растение полито")
    fun snoozed(days: Int) = pick("Відкладено на $days дн. (ґрунт ще вологий)", "Postponed by $days d (soil still moist)", "Um $days Tg. verschoben (Erde noch feucht)", "Aplazado $days d (tierra aún húmeda)", "Отложено на $days дн. (грунт ещё влажный)")
    val skipped get() = pick("Пропущено в цьому циклі", "Skipped this time", "Dieses Mal ausgelassen", "Omitido esta vez", "Пропущено в этом цикле")

    val symptom get() = pick("Симптом", "Symptom", "Symptom", "Síntoma", "Симптом")
    val probableCause get() = pick("Ймовірна причина", "Probable cause", "Wahrscheinliche Ursache", "Causa probable", "Вероятная причина")
    val confidence get() = pick("Оцінка впевненості", "Confidence", "Sicherheit der Einschätzung", "Nivel de confianza", "Уверенность оценки")
    val approximate get() = pick("орієнтовно", "approximate", "ungefähr", "orientativo", "ориентировочно")
    val visibleSymptoms get() = pick("Видимі симптоми", "Visible symptoms", "Sichtbare Symptome", "Síntomas visibles", "Видимые симптомы")
    val alternatives get() = pick("Альтернативні пояснення", "Other explanations", "Andere Erklärungen", "Otras explicaciones", "Другие объяснения")
    val noAlternatives get() = pick(
        "надійні альтернативи не визначені ШІ. Рекомендовано перевірку за ручним аналізом симптомів.",
        "the AI found no reliable alternative. Please also check with the manual symptom checklist.",
        "die KI hat keine verlässliche Alternative gefunden. Prüfen Sie auch mit der manuellen Symptom-Checkliste.",
        "la IA no encontró una alternativa fiable. Revise también con la lista manual de síntomas.",
        "ИИ не нашёл надёжной альтернативы. Проверьте также по ручному списку симптомов."
    )
    val actionPlan get() = pick("План дій", "Action plan", "Maßnahmen", "Plan de acción", "План действий")
    val followUp get() = pick("Повторний огляд", "Check again", "Erneute Kontrolle", "Nueva revisión", "Повторный осмотр")

    fun wateredDaysAgoOverwater(days: Int) = pick(
        "Останній полив був $days дн. тому: висока ймовірність переливу!",
        "Last watered $days d ago: overwatering is very likely!",
        "Zuletzt vor $days Tg. gegossen: Überwässerung ist sehr wahrscheinlich!",
        "Último riego hace $days d: ¡es muy probable el exceso de agua!",
        "Последний полив был $days дн. назад: высокая вероятность перелива!"
    )
    fun wateredDaysAgoDry(days: Int) = pick(
        "Останній полив був $days дн. тому: ймовірна нестача води.",
        "Last watered $days d ago: a lack of water is likely.",
        "Zuletzt vor $days Tg. gegossen: wahrscheinlich Wassermangel.",
        "Último riego hace $days d: probablemente falta agua.",
        "Последний полив был $days дн. назад: вероятна нехватка воды."
    )
    fun wateredDaysAgo(days: Int?): String {
        val value = days?.toString() ?: pick("невідомо", "unknown", "unbekannt", "desconocido", "неизвестно")
        return pick("Останній полив: $value дн. тому.", "Last watered: $value d ago.", "Zuletzt gegossen: vor $value Tg.", "Último riego: hace $value d.", "Последний полив: $value дн. назад.")
    }
    val defaultCause get() = pick("Порушення умов догляду", "Care conditions are off", "Pflegebedingungen stimmen nicht", "Condiciones de cuidado inadecuadas", "Нарушение условий ухода")
    val defaultExplanation get() = pick("Симптом свідчить про стрес рослини від мікроклімату або освітлення.", "The symptom points to stress from the room climate or light.", "Das Symptom deutet auf Stress durch Raumklima oder Licht hin.", "El síntoma indica estrés por el ambiente o la luz.", "Симптом говорит о стрессе из-за микроклимата или освещения.")
    val defaultAction get() = pick("Огляньте рослину та перевірте вологість ґрунту.", "Look over the plant and check how moist the soil is.", "Sehen Sie sich die Pflanze an und prüfen Sie die Erdfeuchte.", "Observe la planta y compruebe la humedad de la tierra.", "Осмотрите растение и проверьте влажность грунта.")

    val saveFailed get() = pick("Не вдалося зберегти запис у базі даних. Спробуйте ще раз.", "The entry could not be saved. Please try again.", "Der Eintrag konnte nicht gespeichert werden. Bitte versuchen Sie es erneut.", "No se pudo guardar la entrada. Inténtelo de nuevo.", "Не удалось сохранить запись. Попробуйте ещё раз.")
    fun careTip(name: String) = pick("Порада догляду: $name", "Care tip: $name", "Pflegetipp: $name", "Consejo de cuidado: $name", "Совет по уходу: $name")

    val diagnosisFailed get() = pick("Не вдалося розпізнати результат діагностики. Спробуйте зробити чіткіше фото.", "The diagnosis could not be read. Try a sharper photo.", "Die Diagnose konnte nicht ausgewertet werden. Versuchen Sie ein schärferes Foto.", "No se pudo interpretar el diagnóstico. Pruebe con una foto más nítida.", "Не удалось разобрать результат диагностики. Сделайте фото чётче.")
    val notAPlant get() = pick("На фото не виявлено рослину. Сфотографуйте її ближче при кращому освітленні.", "No plant was found in the photo. Take it closer and in better light.", "Auf dem Foto wurde keine Pflanze erkannt. Fotografieren Sie näher und bei besserem Licht.", "No se ha detectado ninguna planta. Haga la foto más cerca y con mejor luz.", "На фото не обнаружено растение. Снимите ближе и при лучшем освещении.")
    val photoUnreadable get() = pick("Не вдалося прочитати файл фотографії.", "The photo file could not be read.", "Die Fotodatei konnte nicht gelesen werden.", "No se pudo leer el archivo de la foto.", "Не удалось прочитать файл фотографии.")

    val cardFailed get() = pick("Не вдалося сформувати картку. Спробуйте ще раз.", "The plant card could not be created. Please try again.", "Die Pflanzenkarte konnte nicht erstellt werden. Bitte versuchen Sie es erneut.", "No se pudo crear la ficha. Inténtelo de nuevo.", "Не удалось создать карточку. Попробуйте ещё раз.")
    val outOfMemory get() = pick("Недостатньо пам'яті для обробки фото.", "Not enough memory to process the photo.", "Zu wenig Speicher, um das Foto zu verarbeiten.", "No hay memoria suficiente para procesar la foto.", "Недостаточно памяти для обработки фото.")
    val genericError get() = pick("Щось пішло не так. Спробуйте ще раз.", "Something went wrong. Please try again.", "Etwas ist schiefgelaufen. Bitte versuchen Sie es erneut.", "Algo ha salido mal. Inténtelo de nuevo.", "Что-то пошло не так. Попробуйте ещё раз.")

    val notRecognised get() = pick("Не вдалося розпізнати рослину за фотографією. Спробуйте інший ракурс або введіть дані вручну.", "The plant could not be identified from the photo. Try another angle or enter the details yourself.", "Die Pflanze konnte anhand des Fotos nicht bestimmt werden. Versuchen Sie einen anderen Winkel oder geben Sie die Daten selbst ein.", "No se pudo identificar la planta en la foto. Pruebe otro ángulo o introduzca los datos a mano.", "Не удалось распознать растение по фото. Попробуйте другой ракурс или введите данные вручную.")

    /** Fixed Ukrainian messages of the AI service that have no string resource; null for any other text. */
    fun forServiceMessage(message: String): String? = when {
        message.startsWith("Не вдалося розпізнати або валідувати результат діагностики") -> diagnosisFailed
        message.startsWith("Не вдалося розпізнати відповідь ШІ для цієї рослини") -> cardFailed
        message.startsWith("Не вдалося розпізнати рослину за фотографією") -> notRecognised
        message.startsWith("На фото не виявлено рослину") -> notAPlant
        message.startsWith("Недостатньо оперативної пам") -> outOfMemory
        message.startsWith("Не вдалося прочитати файл фотографії") ||
            message.startsWith("Не вдалося декодувати зображення") ||
            message == "Файл фотографії не знайдено." -> photoUnreadable
        else -> null
    }

    /** A service message nobody mapped is Ukrainian; another language gets a general one instead. */
    fun unmapped(message: String): String {
        val foreign = when (index) {
            0 -> false
            LANGUAGES.indexOf("ru") -> message.any { it in "іїєґІЇЄҐ" }
            else -> message.any { it in '\u0400'..'\u04FF' }
        }
        return if (foreign) genericError else message
    }

    companion object {
        private val LANGUAGES = listOf("uk", "en", "de", "es", "ru")

        fun of(language: String): CodeTexts =
            CodeTexts(LANGUAGES.indexOf(language).takeIf { it >= 0 } ?: LANGUAGES.indexOf("en"))
    }
}
