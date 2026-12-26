package com.flowers.app.data.local

import android.content.SharedPreferences
import com.flowers.app.domain.lia.LiaTopic
import com.flowers.app.domain.lia.LiaTopicState
import com.flowers.app.domain.lia.LiaTopics

/**
 * Відмови, показані теми й згоди «Так, нагадай». Лише на телефоні, у резервну копію не входить.
 * Тут же тримається тема поточного запуску: не більше одного банера за відкриття застосунку.
 */
class LiaTopicMemory(
    private val read: (String) -> String?,
    private val write: (String, String) -> Unit
) {
    constructor(prefs: SharedPreferences) : this(
        read = { prefs.getString(it, null) },
        write = { key, value -> prefs.edit().putString(key, value).apply() }
    )

    private companion object {
        const val LAST_FOLLOW_UP = "last_follow_up_sent"
        const val MUTES_RESET = "mutes_reset_at"
    }

    private var sessionChosen = false
    private var sessionKey: String? = null
    private var sessionPlant: Long? = null

    fun state(key: String): LiaTopicState {
        val parts = read(key)?.split('|') ?: return LiaTopicState()
        return LiaTopicState(
            shownCount = parts.getOrNull(0)?.toIntOrNull() ?: 0,
            snoozedUntil = parts.getOrNull(1)?.toLongOrNull() ?: 0L,
            closed = parts.getOrNull(2) == "1",
            followFrom = parts.getOrNull(3)?.toLongOrNull() ?: 0L
        )
    }

    private fun save(key: String, s: LiaTopicState) =
        write(key, "${s.shownCount}|${s.snoozedUntil}|${if (s.closed) 1 else 0}|${s.followFrom}")

    /**
     * Тема запуску вибирається один раз і відразу рахується показаною. Далі повертається вона ж
     * зі свіжими даними, поки привід є: видалений запис чи прибрана рослина прибирають і банер.
     */
    @Synchronized
    fun choose(candidates: List<LiaTopic>, nowMillis: Long): LiaTopic? {
        if (sessionChosen) return candidates.firstOrNull { it.key == sessionKey }
        // Поки приводів немає, вибір ще не витрачено.
        val chosen = candidates.firstOrNull { LiaTopics.isEligible(state(it.key), nowMillis) } ?: return null
        sessionChosen = true
        sessionKey = chosen.key
        sessionPlant = chosen.plantId
        save(chosen.key, LiaTopics.shown(state(chosen.key), nowMillis))
        return chosen
    }

    /** «Пізніше»: три дні тиші вже записані під час показу. */
    fun later() {
        sessionKey = null
    }

    /** Відповідь на тему або «Не нагадувати»: більше не повертатися. */
    fun close(key: String) {
        save(key, state(key).copy(closed = true))
        if (sessionKey == key) sessionKey = null
    }

    /** Сповіщення про момент не частіше ніж раз на три дні. */
    fun followUpSentRecently(nowMillis: Long): Boolean =
        nowMillis - (read(LAST_FOLLOW_UP)?.toLongOrNull() ?: 0L) < LiaTopics.SNOOZE_MS

    fun markFollowUpSent(nowMillis: Long) = write(LAST_FOLLOW_UP, nowMillis.toString())

    /** «Не нагадуй про це»: з цієї миті тем про рослину немає, поки людина не поверне нагадування в налаштуваннях. */
    fun mute(plantId: Long, plantCreatedAt: Long, nowMillis: Long = System.currentTimeMillis()) {
        write(muteKey(plantId, plantCreatedAt), nowMillis.toString())
        if (sessionPlant == plantId) sessionKey = null
    }

    fun isMuted(plantId: Long, plantCreatedAt: Long): Boolean {
        val mutedAt = read(muteKey(plantId, plantCreatedAt))?.toLongOrNull() ?: return false
        return mutedAt > (read(MUTES_RESET)?.toLongOrNull() ?: 0L)
    }

    fun resetMutes(nowMillis: Long = System.currentTimeMillis()) = write(MUTES_RESET, nowMillis.toString())

    private fun muteKey(plantId: Long, plantCreatedAt: Long) = "mute:$plantId:$plantCreatedAt"

    /** «Так, нагадай»: згода відкриває тему з указаного часу. */
    fun follow(key: String, fromMillis: Long) = save(key, LiaTopicState(followFrom = fromMillis))
}
