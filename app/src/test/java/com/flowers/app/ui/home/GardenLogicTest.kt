package com.flowers.app.ui.home

import com.flowers.app.ui.today.TodayUiState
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
}
