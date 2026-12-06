package com.localhf.chat.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.localhf.chat.ui.chat.ChatScreen
import com.localhf.chat.ui.chat.ChatViewModel
import com.localhf.chat.ui.models.ModelsScreen
import com.localhf.chat.ui.models.ModelsViewModel
import com.localhf.chat.ui.settings.SettingsScreen
import com.localhf.chat.ui.settings.SettingsViewModel

private sealed class TabRoute(val route: String, val label: String, val icon: ImageVector) {
    data object Chat : TabRoute("chat", "Chat", Icons.AutoMirrored.Filled.Chat)
    data object Models : TabRoute("models", "Models", Icons.Default.CloudDownload)
    data object Settings : TabRoute("settings", "Settings", Icons.Default.Settings)
}

@Composable
fun PocketHfAppUi() {
    val navController = rememberNavController()
    val chatViewModel: ChatViewModel = viewModel()
    val modelsViewModel: ModelsViewModel = viewModel()
    val settingsViewModel: SettingsViewModel = viewModel()

    val tabs = listOf(TabRoute.Chat, TabRoute.Models, TabRoute.Settings)
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = { navigateToTab(tab.route) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TabRoute.Chat.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TabRoute.Chat.route) {
                ChatScreen(
                    viewModel = chatViewModel,
                    onNavigateToModels = { navigateToTab(TabRoute.Models.route) }
                )
            }
            composable(TabRoute.Models.route) {
                ModelsScreen(
                    viewModel = modelsViewModel,
                    onModelLoadedNavigateToChat = { navigateToTab(TabRoute.Chat.route) }
                )
            }
            composable(TabRoute.Settings.route) {
                SettingsScreen(viewModel = settingsViewModel)
            }
        }
    }
}
