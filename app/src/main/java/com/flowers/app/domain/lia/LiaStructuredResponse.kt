package com.flowers.app.domain.lia

import com.google.gson.annotations.SerializedName

/**
 * Typed JSON contract for LIA responses (LIA Persona §7).
 */
data class LiaStructuredResponse(
    @SerializedName("emotion")
    val emotion: String = LiaEmotion.CALM.name,

    @SerializedName("headline")
    val headline: String = "",

    @SerializedName("message")
    val message: String = "",

    @SerializedName("confidence")
    val confidence: String = "MEDIUM",

    @SerializedName("observation")
    val observation: LiaObservation? = null,

    @SerializedName("primaryAction")
    val primaryAction: LiaPrimaryAction? = null,

    @SerializedName("followUpQuestion")
    val followUpQuestion: String? = null,

    @SerializedName("photoSuggestion")
    val photoSuggestion: LiaPhotoSuggestion? = null,

    @SerializedName("recoveryPlanProposal")
    val recoveryPlanProposal: LiaRecoveryPlanProposal? = null,

    val recoveryPlanCompletionReason: String? = null,

    @SerializedName("safetyNotice")
    val safetyNotice: String? = null,

    /** Пропозиція запису в щоденник; сама нічого не зберігає. */
    @SerializedName("memoryProposal")
    val memoryProposal: LiaMemoryProposal? = null,

    /** Пропозиція виправити помилкові дані картки; нічого не змінює без згоди людини. */
    @SerializedName("cardCorrection")
    val cardCorrection: LiaCardCorrection? = null,

    /** Операції з досьє рослини (пам'ять Лії). */
    @SerializedName("dossier")
    val dossier: List<LiaDossierOp>? = null
)

data class LiaCardCorrection(
    @SerializedName("species") val species: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("room") val room: String? = null
) {
    fun isEmpty() = species.isNullOrBlank() && name.isNullOrBlank() && room.isNullOrBlank()
}

data class LiaMemoryProposal(
    @SerializedName("text")
    val text: String? = null
)

data class LiaObservation(
    @SerializedName("type")
    val type: String = "",
    @SerializedName("evidence")
    val evidence: String = ""
)

data class LiaPrimaryAction(
    @SerializedName("type")
    val type: String = "ADD_OBSERVATION",
    @SerializedName("label")
    val label: String = ""
)

data class LiaPhotoSuggestion(
    @SerializedName("requested")
    val requested: Boolean = false,
    @SerializedName("reason")
    val reason: String = ""
)

data class LiaRecoveryPlanProposal(
    @SerializedName("title")
    val title: String = "",
    @SerializedName("reason")
    val reason: String = "",
    @SerializedName("durationDays")
    val durationDays: Int = 7,
    @SerializedName("steps")
    val steps: List<LiaRecoveryStepProposal> = emptyList()
)

data class LiaRecoveryStepProposal(
    @SerializedName(value = "description", alternate = ["text", "action", "label", "title"])
    val description: String = "",
    @SerializedName("dayOffset")
    val dayOffset: Int = 0,
    @SerializedName("condition")
    val condition: String? = null,
    /** Навіщо крок, що очікувати і коли переглянути; усе необов'язкове. */
    @SerializedName("why")
    val why: String? = null,
    @SerializedName("expected")
    val expected: String? = null,
    @SerializedName("reviewIf")
    val reviewIf: String? = null
)
