package com.localhf.chat.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ai.antigem.BuildConfig
import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.ui.chat.ChatScreen
import com.localhf.chat.ui.chat.ChatViewModel
import com.localhf.chat.ui.models.ModelsScreen
import com.localhf.chat.ui.models.ModelsViewModel
import com.localhf.chat.ui.profile.ProfileDetailDialog
import com.localhf.chat.ui.settings.SettingsScreen
import com.localhf.chat.ui.settings.SettingsViewModel
import com.localhf.chat.ui.tools.WorkspaceScreen
import com.localhf.chat.ui.tools.WorkspaceViewModel
import com.localhf.chat.ui.update.UpdateUiState
import com.localhf.chat.ui.update.UpdateViewModel

private sealed class TabRoute(val route: String, val label: String, val icon: ImageVector) {
    data object Chat : TabRoute("chat", "Chat", Icons.AutoMirrored.Filled.Chat)
    data object Models : TabRoute("models", "Models", Icons.Default.CloudDownload)
    data object Workspace : TabRoute("workspace", "Workspace", Icons.Default.Terminal)
    data object Settings : TabRoute("settings", "Settings", Icons.Default.Settings)
}

@Composable
fun PocketHfAppUi(
    launchJarvisRequested: Boolean = false,
    onConsumeLaunchJarvis: () -> Unit = {},
    onBackToAntiGem: (() -> Unit)? = null
) {
    val navController = rememberNavController()
    val chatViewModel: ChatViewModel = viewModel()
    val modelsViewModel: ModelsViewModel = viewModel()
    val workspaceViewModel: WorkspaceViewModel = viewModel()
    val settingsViewModel: SettingsViewModel = viewModel()
    val updateViewModel: UpdateViewModel = viewModel()

    val updateUiState by updateViewModel.uiState.collectAsStateWithLifecycle()
    val updateBanner by updateViewModel.statusBanner.collectAsStateWithLifecycle()
    val appSettings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showProfileDialog by remember { mutableStateOf(false) }
    var openJarvisInChat by remember { mutableStateOf(false) }

    LaunchedEffect(launchJarvisRequested) {
        if (launchJarvisRequested) {
            openJarvisInChat = true
            navController.navigate(TabRoute.Chat.route) { launchSingleTop = true }
            onConsumeLaunchJarvis()
        }
    }

    LaunchedEffect(Unit) {
        updateViewModel.checkOnStartupIfEnabled()
    }

    LaunchedEffect(updateBanner) {
        updateBanner?.let {
            snackbarHostState.showSnackbar(it)
            updateViewModel.clearBanner()
        }
    }

    val tabs = listOf(TabRoute.Chat, TabRoute.Models, TabRoute.Workspace, TabRoute.Settings)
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

    com.localhf.chat.ui.theme.PocketHfTheme(
        themeMode = appSettings.themeMode,
        lightThemeId = appSettings.lightThemeId,
        darkThemeId = appSettings.darkThemeId
    ) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                if (onBackToAntiGem != null) {
                    NavigationBarItem(
                        selected = false,
                        onClick = onBackToAntiGem,
                        icon = { Icon(Icons.Default.Terminal, contentDescription = "AntiGem Linux") },
                        label = { Text("AntiGem") }
                    )
                }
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
                    onNavigateToModels = { navigateToTab(TabRoute.Models.route) },
                    onNavigateToWorkspace = { navigateToTab(TabRoute.Workspace.route) },
                    onNavigateToSettings = { navigateToTab(TabRoute.Settings.route) },
                    onOpenProfile = { showProfileDialog = true },
                    launchJarvisRequested = openJarvisInChat,
                    onConsumeLaunchJarvis = { openJarvisInChat = false }
                )
            }
            composable(TabRoute.Models.route) {
                ModelsScreen(
                    viewModel = modelsViewModel,
                    onModelLoadedNavigateToChat = { navigateToTab(TabRoute.Chat.route) }
                )
            }
            composable(TabRoute.Workspace.route) {
                WorkspaceScreen(
                    workspaceViewModel = workspaceViewModel,
                    settingsViewModel = settingsViewModel,
                    onAttachFileToChat = { name, path ->
                        chatViewModel.attachWorkspaceFilePath(name, path)
                        navigateToTab(TabRoute.Chat.route)
                    },
                    onSendNoteToChat = { text ->
                        chatViewModel.updateInput(text)
                        navigateToTab(TabRoute.Chat.route)
                    }
                )
            }
            composable(TabRoute.Settings.route) {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    updateViewModel = updateViewModel,
                    onOpenJarvis = {
                        openJarvisInChat = true
                        navigateToTab(TabRoute.Chat.route)
                    }
                )
            }
        }
    }

    if (showProfileDialog) {
        ProfileDetailDialog(
            settings = appSettings,
            onPickAvatarUri = settingsViewModel::importAvatarUri,
            onSaveProfile = { name, handle, bio, globalCtx ->
                settingsViewModel.saveUserProfile(name, handle, bio, appSettings.userAvatarPath)
                settingsViewModel.saveGlobalContext(globalCtx)
            },
            onDismiss = { showProfileDialog = false }
        )
    }

    InAppUpdateDialog(
        state = updateUiState,
        onUpdateNow = { updateViewModel.updateNow(it) },
        onUpdateLater = { updateViewModel.updateLater() },
        onOpenInstallSettings = { updateViewModel.openInstallPermissionSettings() },
        onRetryInstall = { updateViewModel.retryInstallAfterPermission() }
    )
    }
}

@Composable
private fun InAppUpdateDialog(
    state: UpdateUiState,
    onUpdateNow: (com.localhf.chat.data.update.AvailableUpdate) -> Unit,
    onUpdateLater: () -> Unit,
    onOpenInstallSettings: () -> Unit,
    onRetryInstall: () -> Unit
) {
    when (state) {
        is UpdateUiState.Available -> {
            val update = state.update
            AlertDialog(
                onDismissRequest = onUpdateLater,
                icon = { Icon(Icons.Default.SystemUpdate, contentDescription = null) },
                title = {
                    Text("Update Available (${update.versionTag})", fontWeight = FontWeight.Bold)
                },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            text = "Current: v${BuildConfig.VERSION_NAME} → New: ${update.versionTag}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (update.apkSizeBytes > 0L) {
                            Text(
                                text = "Download size: ${HfModelUtils.formatBytes(update.apkSizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = update.releaseNotes,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { onUpdateNow(update) }) {
                        Text("Update Now")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onUpdateLater) {
                        Text("Update Later")
                    }
                }
            )
        }

        is UpdateUiState.Downloading -> {
            val pct = if (state.totalBytes > 0L) {
                ((state.downloadedBytes.toFloat() / state.totalBytes.toFloat()) * 100f).toInt().coerceIn(0, 100)
            } else 0
            AlertDialog(
                onDismissRequest = {},
                icon = { Icon(Icons.Default.SystemUpdate, contentDescription = null) },
                title = { Text("Downloading ${state.update.versionTag}…", fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (state.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "$pct% • ${HfModelUtils.formatBytes(state.downloadedBytes)} / ${HfModelUtils.formatBytes(state.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = HfModelUtils.formatBytes(state.downloadedBytes),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = onUpdateLater) {
                        Text("Cancel")
                    }
                }
            )
        }

        is UpdateUiState.NeedsInstallPermission -> {
            AlertDialog(
                onDismissRequest = onUpdateLater,
                icon = { Icon(Icons.Default.SystemUpdate, contentDescription = null) },
                title = { Text("Allow App Updates", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Update APK downloaded! Please enable 'Allow from this source' for PocketHF so Android can update the app in-place without uninstalling your models or chats."
                    )
                },
                confirmButton = {
                    Button(onClick = onOpenInstallSettings) {
                        Text("Open Settings")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onRetryInstall) {
                        Text("Install Now")
                    }
                }
            )
        }

        is UpdateUiState.Error -> {
            AlertDialog(
                onDismissRequest = onUpdateLater,
                title = { Text("Update Failed", fontWeight = FontWeight.Bold) },
                text = { Text(state.message) },
                confirmButton = {
                    state.update?.let { upd ->
                        Button(onClick = { onUpdateNow(upd) }) {
                            Text("Retry")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onUpdateLater) {
                        Text("Update Later")
                    }
                }
            )
        }

        else -> Unit
    }
}
