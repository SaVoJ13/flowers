package com.flowers.app.ui.plants

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.flowers.app.R

object RoomLocationLocalizer {
    const val DEFAULT_ROOM_KEY = "Вітальня"

    val standardRooms: List<String> = listOf(
        "Вітальня",
        "Спальня",
        "Кухня",
        "Балкон",
        "Кабінет"
    )

    private val roomResMap: Map<String, Int> = mapOf(
        "Вітальня" to R.string.room_living_room,
        "Спальня" to R.string.room_bedroom,
        "Кухня" to R.string.room_kitchen,
        "Балкон" to R.string.room_balcony,
        "Кабінет" to R.string.room_office
    )

    fun displayName(context: Context, storedRoom: String): String {
        val resId = roomResMap[storedRoom.trim()]
        return if (resId != null) context.getString(resId) else storedRoom
    }

    @Composable
    fun localizedRoomName(storedRoom: String): String {
        val resId = roomResMap[storedRoom.trim()]
        return if (resId != null) stringResource(resId) else storedRoom
    }
}
