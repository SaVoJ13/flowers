package com.flowers.app.domain.lia

import com.flowers.app.data.local.LiaTopicMemory
import com.flowers.app.data.local.entity.CareEventEntity
import com.flowers.app.data.local.entity.PlantEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaTopicsTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L
    private val plant = PlantEntity(id = 1L, customName = "Монстера", createdAt = 5L)
    private val stored = mutableMapOf<String, String>()
    private fun memory() = LiaTopicMemory(read = { stored[it] }, write = { k, v -> stored[k] = v })

    private fun moment(id: Long, text: String, daysAgo: Long) = CareEventEntity(
        id = id, plantId = 1L, eventType = LiaMoment.EVENT_TYPE, timestamp = now - daysAgo * day, notes = text
    )

    private fun candidates(
        memory: LiaTopicMemory,
        events: List<CareEventEntity>,
        plans: Map<Long, RecoveryPlan> = emptyMap()
    ) = LiaTopics.candidates(listOf(plant), mapOf(1L to events), plans, memory::state, now)

    @Test fun `damage is followed only after consent and its time`() {
        val memory = memory()
        val events = listOf(moment(7, "Край нового листка підсох", 8))
        assertTrue(candidates(memory, events).isEmpty())

        val key = LiaTopics.key(LiaTopicKind.DAMAGE, plant, "7")
        memory.follow(key, now + day)
        assertTrue(candidates(memory, events).isEmpty())
        memory.follow(key, now - day)
        assertEquals(LiaTopicKind.DAMAGE, candidates(memory, events).single().kind)
    }

    @Test fun `deleted record removes the chosen topic`() {
        val memory = memory()
        val events = listOf(moment(1, "Розгорнувся новий листок", 25))
        assertEquals(LiaTopicKind.NEW_LEAF, memory.choose(candidates(memory, events), now)?.kind)
        assertNull(memory.choose(candidates(memory, emptyList()), now))
    }

    @Test fun `new leaf and anniversary have their own windows`() {
        val memory = memory()
        assertTrue(candidates(memory, listOf(moment(1, "Новий листок", 5))).isEmpty())
        assertTrue(candidates(memory, listOf(moment(1, "Новий листок", 90))).isEmpty())
        assertEquals(LiaTopicKind.ANNIVERSARY, candidates(memory, listOf(moment(1, "Перший квіт", 367))).single().kind)
        assertFalse(LiaTopics.isDamage("Ґрунт просохнув"))
        assertFalse(LiaTopics.isDamage("У жовтні пересадила в чорнозем"))
        assertFalse(LiaTopics.isDamage("Поставила в sunny spot, ґрунт dried soil"))
        assertTrue(LiaTopics.isDamage("Листок став жовтий"))
        assertTrue(LiaTopics.isDamage("Brown spots on the leaf"))
        assertFalse(LiaTopics.isNewGrowth("Новий листок пожовк"))
    }

    @Test fun `stale photo needs an active plan older than ten days`() {
        fun plan(daysAgo: Long) = mapOf(
            1L to RecoveryPlan("p", 1L, "Аерація", "причина", 14, now - daysAgo * day, now)
        )
        assertTrue(candidates(memory(), emptyList(), plan(3)).isEmpty())
        assertEquals("Аерація", candidates(memory(), emptyList(), plan(12)).single().detail)
    }

    @Test fun `one topic per launch, silent for three days, gone after two shows`() {
        val events = listOf(moment(1, "Новий листок", 25), moment(2, "Новий бутон", 30))
        val first = memory()
        val chosen = first.choose(candidates(first, events), now)!!
        first.later()
        assertNull(first.choose(candidates(first, events), now))

        val second = memory().choose(candidates(memory(), events), now + day)!!
        assertFalse(chosen.key == second.key)
        assertEquals(chosen.key, memory().choose(candidates(memory(), events), now + 4 * day)?.key)
        assertFalse(LiaTopics.isEligible(memory().state(chosen.key), now + 30 * day))
    }

    @Test fun `closed topic never returns`() {
        val events = listOf(moment(1, "Новий листок", 25))
        val memory = memory()
        val chosen = memory.choose(candidates(memory, events), now)!!
        memory.close(chosen.key)
        assertNull(memory().choose(candidates(memory(), events), now + 10 * day))
    }
}
