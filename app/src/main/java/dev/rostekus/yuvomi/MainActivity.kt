package dev.rostekus.yuvomi

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.rostekus.yuvomi.ui.login.LoginScreen
import dev.rostekus.yuvomi.ui.settings.SettingsScreen
import dev.rostekus.yuvomi.ui.setup.SetupScreen
import dev.rostekus.yuvomi.ui.shopping.ShoppingItemsScreen
import dev.rostekus.yuvomi.ui.shopping.ShoppingListsScreen
import dev.rostekus.yuvomi.ui.tasks.TaskDetailScreen
import dev.rostekus.yuvomi.ui.tasks.TasksScreen
import dev.rostekus.yuvomi.ui.theme.YuvomiTheme
import dev.rostekus.yuvomi.ui.home.HomeScreen
import dev.rostekus.yuvomi.ui.calendar.CalendarScreen
import dev.rostekus.yuvomi.ui.meals.MealsScreen
import dev.rostekus.yuvomi.ui.meals.RecipesScreen
import dev.rostekus.yuvomi.ui.notes.NotesScreen
import dev.rostekus.yuvomi.ui.nav.MoreScreen

class MainActivity : ComponentActivity() {
    override fun onStop() {
        super.onStop()
        dev.rostekus.yuvomi.notify.refreshChangeSnapshotSilently(applicationContext)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        LaunchAction.pending.value = intent.getStringExtra(LaunchAction.EXTRA)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) LaunchAction.pending.value = intent.getStringExtra(LaunchAction.EXTRA)
        val app = application as YuvomiApp
        setContent {
            YuvomiTheme {
                YuvomiRoot(app)
            }
        }
    }
}

private object Routes {
    const val SETUP = "setup"
    const val LOGIN = "login"
    const val SHOPPING = "shopping"
    const val SHOPPING_ITEMS = "shopping/{listId}/{listName}/{acceptsNew}"
    const val TASKS = "tasks"
    const val TASK_DETAIL = "tasks/{taskId}"
    const val SETTINGS = "settings"
    const val HOME = "home"
    const val CALENDAR = "calendar"
    const val MORE = "more"
    const val MEALS = "meals"
    const val RECIPES = "recipes"
    const val NOTES = "notes"
    const val SEARCH = "search"

    fun shoppingItems(listId: Int, listName: String, acceptsNew: Int): String =
        "shopping/$listId/${Uri.encode(listName)}/$acceptsNew"

    fun taskDetail(taskId: Int): String = "tasks/$taskId"
}

@Composable
private fun YuvomiRoot(app: YuvomiApp) {
    val navController = rememberNavController()
    val isLoggedIn by app.authRepository.isLoggedIn.collectAsState()
    val settings by app.settingsStore.state.collectAsState()

    val startDestination = when {
        settings.serverUrl.isNullOrBlank() -> Routes.SETUP
        !isLoggedIn -> Routes.LOGIN
        else -> Routes.HOME
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Launcher shortcuts / widgets ask us to open a specific place.
    val launchAction by LaunchAction.pending.collectAsState()
    LaunchedEffect(launchAction, isLoggedIn) {
        if (!isLoggedIn) return@LaunchedEffect
        val route = when (launchAction) {
            LaunchAction.NEW_TASK, LaunchAction.OPEN_TASKS -> Routes.TASKS
            LaunchAction.OPEN_SHOPPING, LaunchAction.NEW_SHOPPING_ITEM -> Routes.SHOPPING
            LaunchAction.OPEN_CALENDAR -> Routes.CALENDAR
            LaunchAction.OPEN_SEARCH -> Routes.SEARCH
            else -> null
        } ?: return@LaunchedEffect
        navController.navigate(route) { launchSingleTop = true }
        // NEW_TASK is cleared by the tasks screen once it has opened the dialog.
        if (launchAction != LaunchAction.NEW_TASK) LaunchAction.pending.value = null
    }

    // If a 401 or sign-out clears the credential while inside the app, return to login.
    LaunchedEffect(isLoggedIn, settings.serverUrl) {
        if (!isLoggedIn && currentRoute != null &&
            currentRoute != Routes.SETUP && currentRoute != Routes.LOGIN
        ) {
            val target = if (settings.serverUrl.isNullOrBlank()) Routes.SETUP else Routes.LOGIN
            navController.navigate(target) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    val showBottomBar = isLoggedIn && currentRoute in setOf(
        Routes.SHOPPING,
        Routes.TASKS,
        Routes.SETTINGS,
        Routes.HOME,
        Routes.CALENDAR,
        Routes.MORE,
        Routes.SETTINGS
    )

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Routes.HOME,
                        onClick = { navController.navigate(Routes.HOME) { popUpTo(navController.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true } },
                        icon = { Icon(Icons.Default.Home, contentDescription = null) }, label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.CALENDAR,
                        onClick = { navController.navigate(Routes.CALENDAR) { popUpTo(navController.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true } },
                        icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) }, label = { Text("Calendar") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.SHOPPING,
                        onClick = {
                            navController.navigate(Routes.SHOPPING) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.ShoppingCart, contentDescription = null) },
                        label = { Text("Shopping") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.TASKS,
                        onClick = {
                            navController.navigate(Routes.TASKS) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.CheckCircle, contentDescription = null) },
                        label = { Text("Tasks") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.MORE || currentRoute == Routes.SETTINGS,
                        onClick = {
                            navController.navigate(Routes.MORE) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.MoreHoriz, contentDescription = null) },
                        label = { Text("More") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(Modifier.padding(innerPadding)) {
        if (isLoggedIn) dev.rostekus.yuvomi.ui.common.SyncStatusBar(app.offlineQueue)
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.weight(1f)
        ) {
            composable(Routes.HOME) {
                HomeScreen(app.familyRepository,
                    onSearch = { navController.navigate(Routes.SEARCH) },
                    onCalendar = { navController.navigate(Routes.CALENDAR) },
                    onTasks = { navController.navigate(Routes.TASKS) },
                    onMeals = { navController.navigate(Routes.MEALS) },
                    onShopping = { navController.navigate(Routes.SHOPPING) },
                    onNotes = { navController.navigate(Routes.NOTES) })
            }
            composable(Routes.CALENDAR) { CalendarScreen(app.familyRepository) }
            composable(Routes.MEALS) { MealsScreen(app.familyRepository, onRecipes = { navController.navigate(Routes.RECIPES) }) }
            composable(Routes.RECIPES) { RecipesScreen(app.familyRepository) }
            composable(Routes.NOTES) { NotesScreen(app.familyRepository) }
            composable(Routes.SEARCH) {
                dev.rostekus.yuvomi.ui.search.SearchScreen(
                    localSearch = app.localSearch,
                    taskRepository = app.taskRepository,
                    shoppingRepository = app.shoppingRepository,
                    familyRepository = app.familyRepository,
                    onTask = { navController.navigate(Routes.taskDetail(it)) },
                    onShoppingList = { navController.navigate(Routes.shoppingItems(it.id, it.name, it.acceptsNewItems)) },
                    onNotes = { navController.navigate(Routes.NOTES) },
                    onRecipes = { navController.navigate(Routes.RECIPES) },
                    onCalendar = { navController.navigate(Routes.CALENDAR) }
                )
            }
            composable(Routes.MORE) { MoreScreen(
                onMeals = { navController.navigate(Routes.MEALS) },
                onRecipes = { navController.navigate(Routes.RECIPES) },
                onNotes = { navController.navigate(Routes.NOTES) },
                onSettings = { navController.navigate(Routes.SETTINGS) },
                onSearch = { navController.navigate(Routes.SEARCH) }
            ) }
            composable(Routes.SETUP) {
                SetupScreen(
                    authRepository = app.authRepository,
                    settingsStore = app.settingsStore,
                    secretStore = app.secretStore,
                    onContinueToLogin = {
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(Routes.SETUP) { inclusive = true }
                        }
                    }
                )
            }

            composable(Routes.LOGIN) {
                LoginScreen(
                    authRepository = app.authRepository,
                    settingsStore = app.settingsStore,
                    onChangeServer = {
                        navController.navigate(Routes.SETUP) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    },
                    onLoginSuccess = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(Routes.SHOPPING) {
                ShoppingListsScreen(
                    shoppingRepository = app.shoppingRepository,
                    onSelectList = { list ->
                        navController.navigate(
                            Routes.shoppingItems(list.id, list.name, list.acceptsNewItems)
                        )
                    }
                )
            }

            composable(
                route = Routes.SHOPPING_ITEMS,
                arguments = listOf(
                    navArgument("listId") { type = NavType.IntType },
                    navArgument("listName") { type = NavType.StringType },
                    navArgument("acceptsNew") { type = NavType.IntType }
                )
            ) { entry ->
                val listId = entry.arguments?.getInt("listId") ?: return@composable
                val listName = entry.arguments?.getString("listName") ?: "List"
                val acceptsNew = entry.arguments?.getInt("acceptsNew") ?: 1
                ShoppingItemsScreen(
                    listId = listId,
                    listName = listName,
                    acceptsNewItems = acceptsNew,
                    shoppingRepository = app.shoppingRepository,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.TASKS) {
                TasksScreen(
                    taskRepository = app.taskRepository,
                    settingsStore = app.settingsStore,
                    onSelectTask = { taskId ->
                        navController.navigate(Routes.taskDetail(taskId))
                    }
                )
            }

            composable(
                route = Routes.TASK_DETAIL,
                arguments = listOf(navArgument("taskId") { type = NavType.IntType })
            ) { entry ->
                val taskId = entry.arguments?.getInt("taskId") ?: return@composable
                TaskDetailScreen(
                    taskId = taskId,
                    taskRepository = app.taskRepository,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    authRepository = app.authRepository,
                    settingsStore = app.settingsStore,
                    secretStore = app.secretStore,
                    onChangeServer = {
                        navController.navigate(Routes.SETUP) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }
        }
        }
    }
}
