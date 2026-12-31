package com.flowers.app.ui.home

import com.flowers.app.ui.today.TodayUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class GardenLogicTest {
    @Test fun largeFontOrNarrowScreenUsesOneColumn() {
        assertEquals(2, gardenColumns(1.0f, 393))
        assertEquals(1, gardenColumns(1.6f, 393))
        assertEquals(1, gardenColumns(1.0f, 320))
    }

    @Test fun cardInvitesFirstPlantWhenGardenIsEmpty() {
        assertEquals(GardenCard.NoPlants, gardenCard(TodayUiState()))
    }

    @Test
    fun tomorrowIsTheNextCalendarDayAlsoAcrossTheYear() {
        val today = java.time.LocalDate.of(2026, 12, 31)
        fun millis(date: java.time.LocalDate) =
            date.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

        assertTrue(com.flowers.app.ui.home.isTomorrow(millis(today.plusDays(1)), today))
        assertFalse(com.flowers.app.ui.home.isTomorrow(millis(today), today))
        assertFalse(com.flowers.app.ui.home.isTomorrow(millis(today.plusDays(2)), today))
    }
}

