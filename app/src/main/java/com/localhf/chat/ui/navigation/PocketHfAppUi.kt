package com.localhf.chat.ui.navigation

import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.localhf.chat.BuildConfig
import com.localhf.chat.PocketHfApp
import com.localhf.chat.data.files.IncomingShare
import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.ui.auth.AuthOnboardingDialog
import com.localhf.chat.ui.auth.LiveDashboardDialog
import com.localhf.chat.ui.theme.BuiltInPocketThemes
import com.localhf.chat.ui.theme.LiquidGlass
import com.localhf.chat.ui.theme.LiquidGlassCard
import com.localhf.chat.ui.theme.LocalPocketColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    onConsumeLaunchJarvis: () -> Unit = {}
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
    val pendingShare by IncomingShare.pending.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val app = context.applicationContext as PocketHfApp
    val dashboardState by app.userDashboardManager.state.collectAsStateWithLifecycle()
    val pColors = LocalPocketColors.current
    val scope = rememberCoroutineScope()
    var showProfileDialog by remember { mutableStateOf(false) }
    var openJarvisInChat by remember { mutableStateOf(false) }
    var themeQuickExpanded by remember { mutableStateOf(false) }
    var showLiveDashboard by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    val googleAccountLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val email = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty()
            if (email.isNotBlank()) {
                scope.launch {
                    val user = app.userDashboardManager.signInWithGoogleAccount(email)
                    authError = null
                    showAuthDialog = false
                    settingsViewModel.saveUserProfile(user.displayName, user.handle, appSettings.userBio, appSettings.userAvatarPath)
                    snackbarHostState.showSnackbar("Signed in with Google: ${user.email}")
                }
            } else {
                authError = "No Google account returned."
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            app.userDashboardManager.sendHeartbeatAndRefresh()
            delay(60_000L)
        }
    }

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

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (appSettings.liquidGlassUiEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val shape = RoundedCornerShape(30.dp)
                    Surface(
                        color = Color.Transparent,
                        shape = shape,
                        border = BorderStroke(1.dp, LiquidGlass.rimBrush(pColors)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(12.dp, shape, ambientColor = pColors.primary.copy(alpha = 0.22f))
                            .clip(shape)
                            .background(LiquidGlass.surfaceBrush(pColors, elevated = true))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(if (selected) pColors.primary.copy(alpha = 0.22f) else Color.Transparent)
                                        .clickable { navigateToTab(tab.route) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            tab.icon,
                                            contentDescription = tab.label,
                                            tint = if (selected) pColors.primary else pColors.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) pColors.primary else pColors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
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
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = TabRoute.Chat.route,
                modifier = Modifier.fillMaxSize()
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
                        },
                        onOpenLiveDashboard = { showLiveDashboard = true }
                    )
                }
            }

            if (appSettings.themeQuickPanelEnabled) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    tonalElevation = 6.dp,
                    shadowElevation = 6.dp,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.94f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 76.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { themeQuickExpanded = !themeQuickExpanded },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Palette, contentDescription = "Theme Quick Panel", modifier = Modifier.size(16.dp))
                        }
                        if (themeQuickExpanded) {
                            FilledTonalIconButton(
                                onClick = {
                                    val next = if (appSettings.themeMode == "DARK") "LIGHT" else "DARK"
                                    settingsViewModel.setThemeMode(next)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    if (appSettings.themeMode == "DARK") Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = "Toggle Light/Dark",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            val isDarkNow = appSettings.themeMode != "LIGHT"
                            val pool = BuiltInPocketThemes.all.filter { it.dark == isDarkNow }
                            val currentId = if (isDarkNow) appSettings.darkThemeId else appSettings.lightThemeId
                            TextButton(
                                onClick = {
                                    val idx = pool.indexOfFirst { it.id == currentId }
                                    val next = pool[(idx + 1) % pool.size]
                                    settingsViewModel.selectTheme(next.id, isDarkNow)
                                }
                            ) {
                                Text("Next Theme", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (!dashboardState.onboardingHandled || showAuthDialog) {
        AuthOnboardingDialog(
            errorText = authError,
            onRegister = { name, handle, email, pass ->
                scope.launch {
                    app.userDashboardManager.registerUser(name, handle, email, pass)
                        .onSuccess { user ->
                            authError = null
                            showAuthDialog = false
                            settingsViewModel.saveUserProfile(user.displayName, user.handle, appSettings.userBio, appSettings.userAvatarPath)
                        }
                        .onFailure { authError = it.message }
                }
            },
            onLogin = { identifier, pass ->
                scope.launch {
                    app.userDashboardManager.loginUser(identifier, pass)
                        .onSuccess { user ->
                            authError = null
                            showAuthDialog = false
                            settingsViewModel.saveUserProfile(user.displayName, user.handle, appSettings.userBio, appSettings.userAvatarPath)
                        }
                        .onFailure { authError = it.message }
                }
            },
            onGoogleSignIn = {
                val intent = AccountManager.newChooseAccountIntent(
                    null, null, arrayOf("com.google"), null, null, null, null
                )
                runCatching { googleAccountLauncher.launch(intent) }
                    .onFailure { authError = "Google account picker unavailable: ${it.message}" }
            },
            onContinueAsGuest = {
                scope.launch {
                    app.userDashboardManager.continueAsGuest()
                    authError = null
                    showAuthDialog = false
                }
            }
        )
    }

    if (showLiveDashboard) {
        LiveDashboardDialog(
            state = dashboardState,
            onRefreshSync = { scope.launch { app.userDashboardManager.sendHeartbeatAndRefresh() } },
            onSaveCloudConfig = { url, key ->
                app.userDashboardManager.configureCloudSync(url, key)
                scope.launch { app.userDashboardManager.sendHeartbeatAndRefresh() }
            },
            onOpenAuthSwitch = {
                showLiveDashboard = false
                showAuthDialog = true
            },
            onSignOut = {
                app.userDashboardManager.signOut()
                showLiveDashboard = false
                showAuthDialog = true
            },
            onDismiss = { showLiveDashboard = false }
        )
    }

    pendingShare?.let { item ->
        AlertDialog(
            onDismissRequest = { IncomingShare.clear() },
            title = { Text("Open in PocketHF", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${item.displayName} (${item.mimeType})", style = MaterialTheme.typography.bodyMedium)
                    item.sharedText?.take(200)?.let { preview ->
                        Text(preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item.uri != null && item.isGguf) {
                        Button(onClick = {
                            modelsViewModel.importLocalModel(item.uri)
                            IncomingShare.clear()
                            navigateToTab(TabRoute.Models.route)
                        }) { Text("Import .gguf") }
                    } else {
                        Button(onClick = {
                            scope.launch {
                                val textContent = item.sharedText ?: item.uri?.let { u ->
                                    withContext(Dispatchers.IO) {
                                        runCatching { context.contentResolver.openInputStream(u)?.bufferedReader()?.readText()?.take(16_000) }.getOrNull()
                                    }
                                }.orEmpty()
                                if (textContent.isNotBlank()) {
                                    chatViewModel.updateInput(textContent)
                                }
                                IncomingShare.clear()
                                navigateToTab(TabRoute.Chat.route)
                            }
                        }) { Text("Send to Chat") }
                    }
                    if (!item.sharedText.isNullOrBlank()) {
                        OutlinedButton(onClick = {
                            workspaceViewModel.createNewFile(
                                item.displayName.ifBlank { "shared_${System.currentTimeMillis()}.txt" },
                                item.sharedText
                            )
                            IncomingShare.clear()
                            navigateToTab(TabRoute.Workspace.route)
                        }) { Text("Save File") }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { IncomingShare.clear() }) { Text("Dismiss") }
            }
        )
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

@Composable
private fun InAppUpdateDialog(
    state: UpdateUiState,
    onUpdateNow: (com.localhf.chat.data.update.AvailableUpdate) -> Unit,
    onUpdateLater: () -> Unit,
    onOpenInstallSettings: () -> Unit,
    onRetryInstall: () -> Unit
) {
    val pColors = LocalPocketColors.current
    when (state) {
        is UpdateUiState.Available -> {
            val update = state.update
            Dialog(onDismissRequest = onUpdateLater) {
                LiquidGlassCard(shape = RoundedCornerShape(28.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(pColors.primary.copy(alpha = 0.20f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.SystemUpdate, null, tint = pColors.primary)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("PocketHF Update Ready", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "v${BuildConfig.VERSION_NAME} → ${update.versionTag}" +
                                        if (update.apkSizeBytes > 0L) " • ${HfModelUtils.formatBytes(update.apkSizeBytes)}" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = pColors.primary
                                )
                            }
                        }

                        Surface(
                            color = pColors.surface.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, pColors.border.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                        ) {
                            Text(
                                text = update.releaseNotes.ifBlank { "Performance, UI & model stability improvements." },
                                style = MaterialTheme.typography.bodySmall,
                                color = pColors.textPrimary,
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onUpdateLater,
                                modifier = Modifier.weight(1f)
                            ) { Text("Later") }
                            Button(
                                onClick = { onUpdateNow(update) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Update Now") }
                        }
                    }
                }
            }
        }

        is UpdateUiState.Downloading -> {
            val pct = if (state.totalBytes > 0L) {
                ((state.downloadedBytes.toFloat() / state.totalBytes.toFloat()) * 100f).toInt().coerceIn(0, 100)
            } else 0
            Dialog(onDismissRequest = {}) {
                LiquidGlassCard(shape = RoundedCornerShape(26.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Downloading ${state.update.versionTag}…", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (state.totalBytes > 0L) {
                            LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
                            Text(
                                text = "$pct% • ${HfModelUtils.formatBytes(state.downloadedBytes)} / ${HfModelUtils.formatBytes(state.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = pColors.textSecondary
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(HfModelUtils.formatBytes(state.downloadedBytes), style = MaterialTheme.typography.bodySmall)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onUpdateLater) { Text("Cancel") }
                        }
                    }
                }
            }
        }

        is UpdateUiState.NeedsInstallPermission -> {
            Dialog(onDismissRequest = onUpdateLater) {
                LiquidGlassCard(shape = RoundedCornerShape(26.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Allow App Updates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "APK downloaded! Enable 'Allow from this source' for PocketHF so Android can update in-place without losing models or chats.",
                            style = MaterialTheme.typography.bodySmall,
                            color = pColors.textSecondary
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onRetryInstall, modifier = Modifier.weight(1f)) { Text("Install Now") }
                            Button(onClick = onOpenInstallSettings, modifier = Modifier.weight(1f)) { Text("Open Settings") }
                        }
                    }
                }
            }
        }

        is UpdateUiState.Error -> {
            Dialog(onDismissRequest = onUpdateLater) {
                LiquidGlassCard(shape = RoundedCornerShape(26.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Update Failed", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = pColors.danger)
                        Text(state.message, style = MaterialTheme.typography.bodySmall, color = pColors.textSecondary)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onUpdateLater, modifier = Modifier.weight(1f)) { Text("Later") }
                            state.update?.let { upd ->
                                Button(onClick = { onUpdateNow(upd) }, modifier = Modifier.weight(1f)) { Text("Retry") }
                            }
                        }
                    }
                }
            }
        }

        else -> Unit
    }
}
