package com.flowers.app.ui.navigation

sealed class Screen(val route: String) {
    object Today : Screen("today")
    object Plants : Screen("plants")
    object AddPlant : Screen("add_plant?plantId={plantId}") {
        fun createRoute(plantId: Long? = null) = if (plantId != null) "add_plant?plantId=$plantId" else "add_plant"
    }
    object PlantDetail : Screen("plant_detail/{plantId}") {
        fun createRoute(plantId: Long) = "plant_detail/$plantId"
    }
    object PlantDiagnosis : Screen("plant_diagnosis/{plantId}") {
        fun createRoute(plantId: Long) = "plant_diagnosis/$plantId"
    }
    object PlantChat : Screen("plant_chat/{plantId}") {
        fun createRoute(plantId: Long) = "plant_chat/$plantId"
    }
    object LiaSpace : Screen("lia_space")
    object LiaGeneralChat : Screen("lia_general/{conversationId}") {
        fun createRoute(id: String) = "lia_general/$id"
    }
    object Lia : Screen("lia?plantId={plantId}") {
        fun createRoute(plantId: Long? = null) = if (plantId != null) "lia?plantId=$plantId" else "lia"
    }
    object Catalog : Screen("catalog")
    // Без префікса "lia": на цьому екрані нижньої панелі немає.
    object AssistantSettings : Screen("assistant_settings")
    object Settings : Screen("settings")
    // CR-006, лише з увімкненим NEW_NAV.
    object Profile : Screen("profile")
    object Poison : Screen("poison")
    object PoisonChat : Screen("poison_chat/{conversationId}") {
        fun createRoute(id: String) = "poison_chat/$id"
    }
}
