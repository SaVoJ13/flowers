package com.flowers.app.domain.lia

import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.PlantEntity

/** Приводи, з якими Лія повертається до теми (R4). Лише записи людини та її план; без запитів до ШІ. */
enum class LiaTopicKind { DAMAGE, NEW_LEAF, STALE_PHOTO, ANNIVERSARY }

data class LiaTopic(
    val kind: LiaTopicKind,
    val plantId: Long,
    val plantName: String,
    val key: String,
    /** Слова людини з запису або назва плану. */
    val detail: String,
    val atMillis: Long
)

/** Стан однієї теми на телефоні. */
data class LiaTopicState(
    val shownCount: Int = 0,
    val snoozedUntil: Long = 0L,
    val closed: Boolean = false,
    /** Коли людина сказала «Так, нагадай» — з якого часу повертатися; 0 — згоди немає. */
    val followFrom: Long = 0L
)

object LiaTopics {
    private const val DAY = 86_400_000L
    const val SNOOZE_MS = 3 * DAY
    const val FOLLOW_UP_DELAY_MS = 7 * DAY
    const val MAX_SHOWS = 2
    private const val NEW_LEAF_FROM = 21 * DAY
    private const val NEW_LEAF_TO = 60 * DAY
    private const val STALE_PHOTO = 10 * DAY
    private const val ANNIVERSARY_FROM = 365 * DAY
    private const val ANNIVERSARY_TO = 372 * DAY

    // Лише з початку слова, щоб «просохнув ґрунт» не вважався пошкодженням.
    private val damage = Regex(
        """(?<!\p{L})(?:підсох|підсих|засох|сохн|пожовт|пожовк|пожух|жовт(?:ий|а|е|і|уват)|жовк|плям|злам|надлам|пошкод|опік|обпік|в'ян|в’ян|зів'я|зів’я|почорн|чорн(?:ий|а|е|і|ій)(?!\p{L})|коричнев|побурі|тріщин|""" +
            """подсох|засых|пожелт|желт|пятн|сломал|поврежд|ожог|вян|увял|почерн|трещин|""" +
            """yellow|brown|(?:leaf|dark|black) spots?|broke|damag|wilt|crack|burn|dried (?:out|up)|dry tip|""" +
            """gelb|braun|fleck|gebrochen|welk|vertrocknet|""" +
            """amarill|marrón|mancha|roto|rota|marchit|quemad)""",
        RegexOption.IGNORE_CASE
    )
    private val newGrowth = Regex(
        """(?<!\p{L})(?:нов\p{L}*\s+(?:лист|паг|пагін|росток|побег)|бутон|зацві|розцві|квіт(?:ка|ки|не)?(?!\p{L})|зацвел|расцвел|цветок|""" +
            """new (?:leaf|leaves|shoot|growth)|bud(?!\p{L})|bloom|unfurl|neue[sn]? (?:blatt|blätter|trieb)|knospe|blüh|""" +
            """nueva hoja|nuevas hojas|nuevo brote|capullo|floreci)""",
        RegexOption.IGNORE_CASE
    )

    fun isDamage(text: String): Boolean = damage.containsMatchIn(text)
    fun isNewGrowth(text: String): Boolean = !isDamage(text) && newGrowth.containsMatchIn(text)

    fun key(kind: LiaTopicKind, plant: PlantEntity, sourceId: String): String =
        "${kind.name}:${plant.id}:${plant.createdAt}:$sourceId"

    /** Усі теми, для яких зараз є привід, найважливіші першими. Відмови тут не враховано. */
    fun candidates(
        plants: List<PlantEntity>,
        eventsByPlant: Map<Long, List<CareEventEntity>>,
        activePlans: Map<Long, RecoveryPlan>,
        state: (String) -> LiaTopicState,
        nowMillis: Long,
        muted: (PlantEntity) -> Boolean = { false }
    ): List<LiaTopic> = plants.filterNot(muted).flatMap { plant ->
        val events = eventsByPlant[plant.id].orEmpty().filter { it.plantId == plant.id }
        val moments = events.filter { it.eventType == LiaMoment.EVENT_TYPE && !it.notes.isNullOrBlank() }
            .sortedByDescending { it.timestamp }
        fun topic(kind: LiaTopicKind, sourceId: String, detail: String, at: Long) =
            LiaTopic(kind, plant.id, plant.customName, key(kind, plant, sourceId), detail, at)

        val followed = moments.mapNotNull { moment ->
            val item = topic(LiaTopicKind.DAMAGE, moment.id.toString(), moment.notes.orEmpty(), moment.timestamp)
            item.takeIf { state(item.key).followFrom in 1..nowMillis }
        }
        val leaves = moments.filter {
            nowMillis - it.timestamp in NEW_LEAF_FROM..NEW_LEAF_TO && isNewGrowth(it.notes.orEmpty())
        }.map { topic(LiaTopicKind.NEW_LEAF, it.id.toString(), it.notes.orEmpty(), it.timestamp) }
        val anniversaries = moments.filter { nowMillis - it.timestamp in ANNIVERSARY_FROM..ANNIVERSARY_TO }
            .map { topic(LiaTopicKind.ANNIVERSARY, it.id.toString(), it.notes.orEmpty(), it.timestamp) }
        val stale = activePlans[plant.id]?.let { plan ->
            val lastPhoto = events.filter { !it.photoUri.isNullOrBlank() }.maxOfOrNull { it.timestamp }
            // Свіжий план без фото ще не «давно».
            val since = maxOf(lastPhoto ?: 0L, plan.createdAtMillis)
            if (nowMillis - since > STALE_PHOTO) {
                listOf(topic(LiaTopicKind.STALE_PHOTO, "${plan.id}:$since", plan.title, since))
            } else emptyList()
        }.orEmpty()
        followed + leaves + stale + anniversaries
    }.sortedWith(compareBy<LiaTopic> { it.kind.ordinal }.thenByDescending { it.atMillis })

    fun isEligible(state: LiaTopicState, nowMillis: Long): Boolean =
        !state.closed && state.shownCount < MAX_SHOWS && nowMillis >= state.snoozedUntil

    /** Після показу тема мовчить три дні, а після другого показу без відповіді більше не з'являється. */
    fun shown(state: LiaTopicState, nowMillis: Long): LiaTopicState =
        state.copy(shownCount = state.shownCount + 1, snoozedUntil = nowMillis + SNOOZE_MS)
}
