package com.flowers.app.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.flowers.app.data.worker.RecoveryStepReminder
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import java.util.Locale
import com.flowers.app.BuildConfig
import com.flowers.app.FlowersApplication
import com.flowers.app.ui.home.GardenScreen
import com.flowers.app.ui.home.GardenWithIntro
import com.flowers.app.ui.home.Intro
import com.flowers.app.ui.home.PoisonInstructions
import com.flowers.app.ui.home.PoisonScreen
import com.flowers.app.ui.home.ProfileScreen
import com.flowers.app.ui.settings.AppLanguageManager
import com.flowers.app.ui.backup.BackupViewModel
import com.flowers.app.ui.backup.ReadOnlyPlantsPreview
import com.flowers.app.ui.backup.SafeModeScreen
import com.flowers.app.ui.backup.StartupRecoveryScreen
import com.flowers.app.ui.backup.StartupRecoveryState
import com.flowers.app.ui.catalog.CatalogScreen
import com.flowers.app.ui.catalog.CatalogViewModel
import com.flowers.app.ui.chat.ChatViewModel
import com.flowers.app.ui.chat.PlantChatScreen
import com.flowers.app.ui.components.BottomNavBar
import com.flowers.app.ui.diagnosis.DiagnosisViewModel
import com.flowers.app.ui.diagnosis.PlantDiagnosisScreen
import com.flowers.app.ui.lia.LiaScreen
import com.flowers.app.ui.lia.LiaSettingsScreen
import com.flowers.app.ui.lia.LiaSpaceScreen
import com.flowers.app.ui.lia.LiaGeneralChatScreen
import com.flowers.app.ui.lia.LiaSpaceViewModel
import com.flowers.app.ui.lia.LiaViewModel
import com.flowers.app.ui.plants.AddEditPlantScreen
import com.flowers.app.ui.plants.PlantDetailScreen
import com.flowers.app.ui.plants.PlantsListScreen
import com.flowers.app.ui.plants.PlantsViewModel
import com.flowers.app.ui.settings.SettingsScreen
import com.flowers.app.ui.today.TodayScreen
import com.flowers.app.ui.today.TodayViewModel

@Composable
fun FlowersApp(
    application: FlowersApplication,
    recoveryReminder: String? = null,
    onRecoveryReminderHandled: () -> Unit = {},
    newNav: Boolean = BuildConfig.NEW_NAV
) {
    val recoveryState by application.startupRecoveryCoordinator.state.collectAsState()
    var showReadOnlyPlants by remember(recoveryState) { mutableStateOf(false) }

    when (val state = recoveryState) {
        StartupRecoveryState.Recovering -> {
            StartupRecoveryScreen()
            return
        }

        is StartupRecoveryState.SafeMode -> {
            if (showReadOnlyPlants && state.reason.isDbReadable) {
                ReadOnlyPlantsPreview(
                    plantsFlow = application.database.plantDao().getAllActivePlants(),
                    onNavigateBack = { showReadOnlyPlants = false }
                )
            } else {
                SafeModeScreen(
                    reason = state.reason,
                    onRetryRecovery = { application.startupRecoveryCoordinator.retryRecovery() },
                    onOpenReadOnlyPlants = { showReadOnlyPlants = true }
                )
            }
            return
        }

        StartupRecoveryState.Ready -> Unit
    }

    val navController = rememberNavController()
    val repository = application.repository

    LaunchedEffect(recoveryReminder) {
        val key = recoveryReminder ?: return@LaunchedEffect
        val plantId = RecoveryStepReminder.plantId(key)
        val plant = plantId?.let { application.database.plantDao().getPlantById(it) }
        if (plant != null && !plant.isArchived &&
            application.recoveryPlanStore.activePlanForPlant(plant.id, plant.createdAt)
                ?.let { RecoveryStepReminder.pending(it).any { reminder -> reminder.key == key } } == true
        ) {
            navController.navigate(Screen.Lia.createRoute(plant.id)) { launchSingleTop = true }
        }
        onRecoveryReminderHandled()
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val showBottomBar = !newNav && (currentRoute == Screen.Today.route ||
        currentRoute == Screen.Plants.route ||
        currentRoute == Screen.Lia.route ||
        currentRoute?.startsWith("lia") == true)

    // Без нижньої панелі чати самі відступають від системних кнопок.
    val liaTab = newNav && currentRoute?.startsWith("lia") == true
    val openPoison: (() -> Unit)? = if (newNav) ({ navController.navigate(Screen.Poison.route) { launchSingleTop = true } }) else null
    val openGeneralChat = { navController.navigate(Screen.LiaGeneralChat.createRoute(java.util.UUID.randomUUID().toString())) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                BottomNavBar(navController = navController)
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Today.route,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .then(if (liaTab) Modifier.navigationBarsPadding() else Modifier)
        ) {
            // Today Screen
            composable(Screen.Today.route) {
                val todayViewModel: TodayViewModel = viewModel(
                    factory = TodayViewModel.Factory(repository, application.recoveryPlanStore)
                )
                if (newNav) {
                    GardenWithIntro(
                        viewModel = todayViewModel,
                        preferences = repository.userPreferences,
                        onAddPlant = { navController.navigate(Screen.AddPlant.createRoute()) }
                    ) { GardenScreen(
                        viewModel = todayViewModel,
                        onAddPlant = { navController.navigate(Screen.AddPlant.createRoute()) },
                        onProfile = { navController.navigate(Screen.Profile.route) { launchSingleTop = true } },
                        onPoison = { navController.navigate(Screen.Poison.route) { launchSingleTop = true } },
                        onPlant = { navController.navigate(Screen.PlantDetail.createRoute(it)) },
                        onAskLia = { openGeneralChat() },
                        onAskAboutPlant = { navController.navigate(Screen.Lia.createRoute(it)) { launchSingleTop = true } }
                    ) }
                } else TodayScreen(
                    viewModel = todayViewModel,
                    onNavigateToAddPlant = { navController.navigate(Screen.AddPlant.createRoute()) },
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                    onNavigateToPlants = { navController.navigate(Screen.Plants.route) { launchSingleTop = true } },
                    onNavigateToPlant = { navController.navigate(Screen.PlantDetail.createRoute(it)) },
                    onNavigateToLia = { plantId ->
                        navController.navigate(Screen.Lia.createRoute(plantId)) {
                            popUpTo(Screen.Today.route) { saveState = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            // Plants List Screen
            composable(Screen.Plants.route) {
                val plantsViewModel: PlantsViewModel = viewModel(
                    factory = PlantsViewModel.Factory(repository)
                )
                PlantsListScreen(
                    viewModel = plantsViewModel,
                    onNavigateToAddPlant = { navController.navigate(Screen.AddPlant.createRoute()) },
                    onNavigateToPlantDetail = { plantId -> navController.navigate(Screen.PlantDetail.createRoute(plantId)) }
                )
            }

            // Add / Edit Plant Screen
            composable(
                route = Screen.AddPlant.route,
                arguments = listOf(
                    navArgument("plantId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                val plantIdStr = backStackEntry.arguments?.getString("plantId")
                val plantId = plantIdStr?.toLongOrNull()
                val plantsViewModel: PlantsViewModel = viewModel(
                    factory = PlantsViewModel.Factory(repository)
                )
                AddEditPlantScreen(
                    plantId = plantId,
                    viewModel = plantsViewModel,
                    repository = repository,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            // Plant Detail Screen
            composable(
                route = Screen.PlantDetail.route,
                arguments = listOf(
                    navArgument("plantId") { type = NavType.LongType }
                )
            ) { backStackEntry ->
                val plantId = backStackEntry.arguments?.getLong("plantId") ?: 0L
                val plantsViewModel: PlantsViewModel = viewModel(
                    factory = PlantsViewModel.Factory(repository)
                )
                PlantDetailScreen(
                    plantId = plantId,
                    viewModel = plantsViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToDiagnosis = { id -> navController.navigate(Screen.PlantDiagnosis.createRoute(id)) },
                    onNavigateToChat = { id ->
                        navController.navigate(Screen.Lia.createRoute(id)) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToEdit = { id -> navController.navigate(Screen.AddPlant.createRoute(id)) },
                    onPoison = openPoison
                )
            }

            // Plant Diagnosis Screen
            composable(
                route = Screen.PlantDiagnosis.route,
                arguments = listOf(
                    navArgument("plantId") { type = NavType.LongType }
                )
            ) { backStackEntry ->
                val plantId = backStackEntry.arguments?.getLong("plantId") ?: 0L
                val diagnosisViewModel: DiagnosisViewModel = viewModel(
                    factory = DiagnosisViewModel.Factory(plantId, repository)
                )
                PlantDiagnosisScreen(
                    viewModel = diagnosisViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            // Plant AI Chat Screen
            composable(
                route = Screen.PlantChat.route,
                arguments = listOf(
                    navArgument("plantId") { type = NavType.LongType }
                )
            ) { backStackEntry ->
                val plantId = backStackEntry.arguments?.getLong("plantId") ?: 0L
                val context = LocalContext.current
                val chatViewModel: ChatViewModel = viewModel(
                    factory = ChatViewModel.provideFactory(
                        plantId = plantId,
                        repository = repository,
                        language = AppLanguageManager.getActiveLanguageTag(context)
                    )
                )
                PlantChatScreen(
                    viewModel = chatViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToPlants = {
                        if (newNav) navController.popBackStack(Screen.Today.route, inclusive = false)
                        else navController.navigate(Screen.Plants.route) {
                            popUpTo(Screen.Plants.route) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.LiaSpace.route) {
                val language = AppLanguageManager.getActiveLanguageTag(LocalContext.current)
                val model: LiaSpaceViewModel = viewModel(factory = LiaSpaceViewModel.factory(application, null, language))
                LiaSpaceScreen(
                    viewModel = model,
                    onBack = if (newNav) ({ navController.popBackStack(); Unit }) else null,
                    onOpenSettings = { navController.navigate(Screen.AssistantSettings.route) },
                    onNewChat = { navController.navigate(Screen.LiaGeneralChat.createRoute(java.util.UUID.randomUUID().toString())) },
                    onOpenChat = { chat ->
                        chat.plantId?.let { navController.navigate(Screen.Lia.createRoute(it)) }
                            ?: chat.conversationId?.let { navController.navigate(Screen.LiaGeneralChat.createRoute(it)) }
                    }
                )
            }
            composable(Screen.LiaGeneralChat.route) { entry ->
                val id = requireNotNull(entry.arguments?.getString("conversationId"))
                val language = AppLanguageManager.getActiveLanguageTag(LocalContext.current)
                val model: LiaSpaceViewModel = viewModel(factory = LiaSpaceViewModel.factory(application, id, language))
                val poisonChat = newNav && id in repository.userPreferences.poisonChats
                LiaGeneralChatScreen(
                    id, model, onBack = { navController.popBackStack() },
                    pinned = if (poisonChat) ({ PoisonInstructions() }) else null,
                    onPoison = if (poisonChat) null else openPoison
                )
            }

            composable(Screen.Profile.route) {
                ProfileScreen(
                    onBack = { navController.popBackStack() },
                    onChats = { navController.navigate(Screen.LiaSpace.route) },
                    onSettings = { navController.navigate(Screen.Settings.route) },
                    onLiaSettings = { navController.navigate(Screen.AssistantSettings.route) },
                    onPoison = { navController.navigate(Screen.Poison.route) },
                    onHowItWorks = {
                        repository.userPreferences.introStep = Intro.WINDOW
                        navController.popBackStack(Screen.Today.route, inclusive = false)
                    }
                )
            }
            composable(Screen.Poison.route) {
                val plants by remember { application.database.plantDao().getAllActivePlants() }
                    .collectAsState(initial = emptyList())
                PoisonScreen(
                    plants = plants,
                    onBack = { navController.popBackStack() },
                    onTellLia = {
                        val id = java.util.UUID.randomUUID().toString()
                        repository.userPreferences.poisonChats += id
                        navController.navigate(Screen.LiaGeneralChat.createRoute(id))
                    }
                )
            }
            // LIA Personal Care Assistant Screen
            composable(
                route = Screen.Lia.route,
                arguments = listOf(
                    navArgument("plantId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                val plantId = backStackEntry.arguments?.getString("plantId")?.toLongOrNull()
                val context = LocalContext.current
                val liaViewModel: LiaViewModel = viewModel(
                    factory = LiaViewModel.provideFactory(
                        repository = repository,
                        language = AppLanguageManager.getActiveLanguageTag(context),
                        initialPlantId = plantId,
                        recoveryPlanStore = application.recoveryPlanStore,
                        dossierStore = application.dossierStore,
                        topicMemory = application.liaTopicMemory
                    )
                )
                androidx.compose.runtime.LaunchedEffect(plantId) {
                    if (plantId != null && plantId > 0L) {
                        liaViewModel.selectPlant(plantId)
                    }
                }
                LiaScreen(
                    viewModel = liaViewModel,
                    onNavigateToAddPlant = { navController.navigate(Screen.AddPlant.createRoute()) },
                    onNavigateToDiagnosis = { id -> navController.navigate(Screen.PlantDiagnosis.createRoute(id)) },
                    onNavigateToPlant = { id -> navController.navigate(Screen.PlantDetail.createRoute(id)) },
                    onBack = if (newNav) ({ navController.popBackStack(); Unit }) else null,
                    onPoison = openPoison
                )
            }

            // Catalog Screen
            composable(Screen.Catalog.route) {
                val catalogViewModel: CatalogViewModel = viewModel(
                    factory = CatalogViewModel.Factory(repository)
                )
                CatalogScreen(viewModel = catalogViewModel)
            }

            composable(Screen.AssistantSettings.route) {
                LiaSettingsScreen(
                    userPreferences = repository.userPreferences,
                    onResetReminders = { application.liaTopicMemory.resetMutes() },
                    onOpenAppSettings = { navController.navigate(Screen.Settings.route) },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            // Settings Screen
            composable(Screen.Settings.route) {
                val backupViewModel: BackupViewModel = viewModel(
                    factory = BackupViewModel.Factory(
                        context = application,
                        sessionManager = application.backupSessionManager,
                        coordinatorProvider = { application.backupRestoreCoordinator }
                    )
                )
                SettingsScreen(
                    userPreferences = repository.userPreferences,
                    backupViewModel = backupViewModel,
                    liaCostLedger = application.liaCostLedger,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}
