package dev.rostekus.yuvomi

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
        else -> Routes.SHOPPING
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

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
        Routes.SETTINGS
    )

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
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
                        selected = currentRoute == Routes.SETTINGS,
                        onClick = {
                            navController.navigate(Routes.SETTINGS) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text("Settings") }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding)
        ) {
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
                        navController.navigate(Routes.SHOPPING) {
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
