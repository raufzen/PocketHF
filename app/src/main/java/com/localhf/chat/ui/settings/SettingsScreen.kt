package com.localhf.chat.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localhf.chat.BuildConfig
import com.localhf.chat.data.automation.AndroidAutomation
import com.localhf.chat.data.bridge.BridgeState
import com.localhf.chat.data.bridge.BridgeStatusInfo
import com.localhf.chat.data.cli.CliToolKind
import com.localhf.chat.data.debug.CheckSeverity
import com.localhf.chat.data.debug.TroubleshootReport
import com.localhf.chat.data.device.DeviceAccessMode
import com.localhf.chat.data.device.RootShell
import com.localhf.chat.data.device.ShizukuShell
import com.localhf.chat.data.local.AiProvider
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.local.CustomProviderConfig
import com.localhf.chat.data.local.TtsEngine
import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.data.remote.GeminiCapability
import com.localhf.chat.data.remote.RemoteModelOption
import com.localhf.chat.ui.profile.ProfileAvatar
import com.localhf.chat.ui.profile.ProfileDetailDialog
import com.localhf.chat.ui.theme.AppLauncherIcon
import com.localhf.chat.ui.theme.BuiltInPocketThemes
import com.localhf.chat.ui.theme.LocalPocketColors
import com.localhf.chat.ui.theme.liquidGlass
import com.localhf.chat.ui.update.UpdateUiState
import com.localhf.chat.ui.update.UpdateViewModel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private enum class SettingsPage(val title: String) {
    MAIN("Settings"),
    THEMES("Themes & Appearance"),
    PROVIDERS("AI Engines & Agent Harnesses"),
    GEMINI("Google AI Studio (Gemini)"),
    JARVIS("Jarvis Voice Assistant"),
    HUGGINGFACE("Hugging Face Hub"),
    VOICE("Voice & Hands-Free TTS"),
    INFERENCE("Inference & System Prompt"),
    DEVICE_ACCESS("Device Access (Root & Shizuku)"),
    ANDROID_AUTOMATION("Android Automation"),
    UPDATES("Updates & Changelog"),
    DIAGNOSTICS("Troubleshoot & Device")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    updateViewModel: UpdateViewModel,
    onOpenJarvis: () -> Unit = {},
    onOpenLiveDashboard: () -> Unit = {}
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val nativeInfo by viewModel.nativeInfo.collectAsStateWithLifecycle()
    val updateUiState by updateViewModel.uiState.collectAsStateWithLifecycle()
    val geminiModels by viewModel.geminiModels.collectAsStateWithLifecycle()
    val codexModels by viewModel.codexModels.collectAsStateWithLifecycle()
    val claudeModels by viewModel.claudeModels.collectAsStateWithLifecycle()
    val openCodeModels by viewModel.openCodeModels.collectAsStateWithLifecycle()
    val geminiLoading by viewModel.geminiLoading.collectAsStateWithLifecycle()
    val geminiFeedback by viewModel.geminiFeedback.collectAsStateWithLifecycle()
    val showGeminiWizard by viewModel.showGeminiWizard.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val rootStatus by viewModel.rootStatus.collectAsStateWithLifecycle()
    val troubleshootReport by viewModel.troubleshootReport.collectAsStateWithLifecycle()
    val isDiagnosticsRunning by viewModel.isDiagnosticsRunning.collectAsStateWithLifecycle()
    val lastCrashLog by viewModel.lastCrashLog.collectAsStateWithLifecycle()
    val cliLog by viewModel.cliLog.collectAsStateWithLifecycle()
    val isCliBusy by viewModel.isCliBusy.collectAsStateWithLifecycle()
    val pendingCliAuth by viewModel.pendingCliAuthPrompt.collectAsStateWithLifecycle()
    val activeAppIcon by viewModel.activeAppIcon.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val bridgeStatus by viewModel.bridgeStatus.collectAsStateWithLifecycle()
    val bridgeAuthUrl by viewModel.bridgeAuthUrl.collectAsStateWithLifecycle()
    val bridgeOAuthPrompt by viewModel.bridgeOAuthPrompt.collectAsStateWithLifecycle()
    val openCodeOAuthOptions by viewModel.openCodeOAuthOptions.collectAsStateWithLifecycle()

    LaunchedEffect(bridgeAuthUrl) {
        bridgeAuthUrl?.let { url ->
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            viewModel.clearBridgeAuthUrl()
        }
    }

    val pColors = LocalPocketColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var currentPage by remember { mutableStateOf(SettingsPage.MAIN) }
    var showClearChatsConfirm by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = currentPage != SettingsPage.MAIN) {
        currentPage = SettingsPage.MAIN
    }

    LaunchedEffect(geminiFeedback) {
        geminiFeedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearGeminiFeedback()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = pColors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = pColors.background),
                navigationIcon = {
                    if (currentPage != SettingsPage.MAIN) {
                        IconButton(onClick = { currentPage = SettingsPage.MAIN }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = {
                    Text(currentPage.title, fontWeight = FontWeight.Bold)
                }
            )
        }
    ) { innerPadding ->
        val modifier = Modifier
            .fillMaxSize()
            .background(pColors.background)
            .padding(innerPadding)

        when (currentPage) {
            SettingsPage.MAIN -> {
                val activeThemeSpec = BuiltInPocketThemes.findById(
                    if (pColors.isDark) settings.darkThemeId else settings.lightThemeId,
                    pColors.isDark
                )
                Column(modifier = modifier) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = pColors.card),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clickable { showProfileDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ProfileAvatar(settings.userAvatarPath, settings.userName, sizeDp = 46)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(settings.userName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = pColors.textPrimary)
                                Text("${settings.userHandle} • ${settings.userBio}", style = MaterialTheme.typography.bodySmall, color = pColors.textMuted)
                            }
                            TextButton(onClick = { showProfileDialog = true }) { Text("Edit") }
                        }
                    }

                    SettingsRowList(
                        cardBg = pColors.card,
                        modifier = Modifier.weight(1f),
                        groups = listOf(
                            listOf(
                                SettingsRowItem(
                                    icon = Icons.Default.Palette,
                                    tint = pColors.accentAlt,
                                    title = "Themes & Appearance",
                                    value = "${activeThemeSpec.name} (${settings.themeMode.lowercase()})",
                                    valueColor = pColors.primary,
                                    onClick = { currentPage = SettingsPage.THEMES }
                                ),
                                SettingsRowItem(
                                    icon = Icons.Default.Person,
                                    tint = pColors.info,
                                    title = "Profile & Global Context",
                                    value = if (settings.globalContext.isBlank()) "Default" else "Configured",
                                    onClick = { showProfileDialog = true }
                                ),
                                SettingsRowItem(
                                    icon = Icons.Default.AutoAwesome,
                                    tint = pColors.success,
                                    title = "Live User Dashboard & Auth",
                                    value = "View Active & Registered",
                                    valueColor = pColors.success,
                                    onClick = onOpenLiveDashboard
                                )
                            ),
                            listOf(
                                SettingsRowItem(
                                    icon = Icons.Default.Hub,
                                    tint = pColors.primary,
                                    title = "AI Engines & Harnesses",
                                    value = settings.activeProvider.badge,
                                    valueColor = pColors.success,
                                    onClick = { currentPage = SettingsPage.PROVIDERS }
                                ),
                                SettingsRowItem(
                                    icon = Icons.Default.AutoAwesome,
                                    tint = pColors.info,
                                    title = "Google AI Studio (Gemini)",
                                    value = if (settings.geminiApiKeys.isEmpty()) "Not configured"
                                    else "${settings.geminiApiKeys.size} key(s) • ${geminiModels.size} models",
                                    valueColor = if (settings.geminiApiKeys.isNotEmpty()) pColors.success else null,
                                    onClick = { currentPage = SettingsPage.GEMINI }
                                ),
                                SettingsRowItem(
                                    icon = Icons.Default.GraphicEq,
                                    tint = pColors.accentAlt,
                                    title = "Jarvis Voice Assistant",
                                    value = if (settings.jarvisEnabled) "Enabled" else "Off",
                                    valueColor = if (settings.jarvisEnabled) pColors.success else null,
                                    onClick = { currentPage = SettingsPage.JARVIS }
                                ),
                                SettingsRowItem(
                                    icon = Icons.Default.Key,
                                    tint = pColors.warning,
                                    title = "Hugging Face Token",
                                    value = if (settings.hfToken.isBlank()) "Optional" else "Saved",
                                    valueColor = if (settings.hfToken.isNotBlank()) pColors.success else null,
                                    onClick = { currentPage = SettingsPage.HUGGINGFACE }
                                )
                            ),
                            listOf(
                                SettingsRowItem(
                                    icon = Icons.Default.RecordVoiceOver,
                                    tint = pColors.primary,
                                    title = "Voice & Hands-Free TTS",
                                    value = if (settings.autoSpeakReplies) "Auto-Read On" else settings.ttsEngine.name,
                                    valueColor = if (settings.autoSpeakReplies) pColors.success else null,
                                    onClick = { currentPage = SettingsPage.VOICE }
                                ),
                                SettingsRowItem(
                                    icon = Icons.Default.Tune,
                                    tint = pColors.success,
                                    title = "Inference & Raw Mode",
                                    value = if (settings.rawPromptMode) "Raw • T=${String.format(Locale.US, "%.1f", settings.temperature)}"
                                    else "T=${String.format(Locale.US, "%.1f", settings.temperature)} • ${settings.contextSize}",
                                    onClick = { currentPage = SettingsPage.INFERENCE }
                                ),
                                SettingsRowItem(
                                    icon = Icons.Default.Security,
                                    tint = pColors.warning,
                                    title = "Device Access (Root & Shizuku)",
                                    value = DeviceAccessMode.fromKey(settings.deviceAccessMode).label,
                                    valueColor = if (settings.deviceAccessMode != "SANDBOX") pColors.warning else null,
                                    onClick = {
                                        viewModel.refreshShizukuStatus()
                                        currentPage = SettingsPage.DEVICE_ACCESS
                                    }
                                ),
                                SettingsRowItem(
                                    icon = Icons.Default.AutoAwesome,
                                    tint = pColors.info,
                                    title = "Android Automation",
                                    value = if (AndroidAutomation.isServiceRunning()) "Active" else "Off",
                                    valueColor = if (AndroidAutomation.isServiceRunning()) pColors.success else null,
                                    onClick = { currentPage = SettingsPage.ANDROID_AUTOMATION }
                                )
                            ),
                            listOf(
                                SettingsRowItem(
                                    icon = Icons.Default.SystemUpdate,
                                    tint = pColors.info,
                                    title = "Updates & Changelog",
                                    value = "v${BuildConfig.VERSION_NAME}",
                                    valueColor = pColors.success,
                                    onClick = { currentPage = SettingsPage.UPDATES }
                                ),
                                SettingsRowItem(
                                    icon = Icons.Default.Memory,
                                    tint = pColors.textSecondary,
                                    title = "Troubleshoot & Data",
                                    value = if (lastCrashLog != null) "Crash log present" else "${HfModelUtils.formatBytes(viewModel.freeStorageBytes)} free",
                                    valueColor = if (lastCrashLog != null) pColors.warning else null,
                                    onClick = {
                                        viewModel.runTroubleshootDiagnostics()
                                        currentPage = SettingsPage.DIAGNOSTICS
                                    }
                                )
                            )
                        )
                    )
                }
            }

            SettingsPage.THEMES -> {
                Column(
                    modifier = modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ThemeGallery(
                        cardBg = pColors.card,
                        themeMode = settings.themeMode,
                        lightThemeId = settings.lightThemeId,
                        darkThemeId = settings.darkThemeId,
                        onSetThemeMode = viewModel::setThemeMode,
                        onSelectTheme = viewModel::selectTheme
                    )
                    Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Chat Text Scale: ${(settings.chatFontScale * 100).roundToInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Slider(
                                value = settings.chatFontScale,
                                onValueChange = viewModel::setChatFontScale,
                                valueRange = 0.85f..1.30f
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Floating Theme Quick Panel", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("Show 1-tap theme switcher pill inside Chat", style = MaterialTheme.typography.bodySmall, color = pColors.textSecondary)
                                }
                                Switch(
                                    checked = settings.themeQuickPanelEnabled,
                                    onCheckedChange = viewModel::setThemeQuickPanelEnabled
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("iOS 27 Liquid Glass Navigation", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("Floating frosted glass bottom bar & translucent cards", style = MaterialTheme.typography.bodySmall, color = pColors.textSecondary)
                                }
                                Switch(
                                    checked = settings.liquidGlassUiEnabled,
                                    onCheckedChange = viewModel::setLiquidGlassUiEnabled
                                )
                            }
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("App Launcher Logo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Customize the PocketHF icon shown on your Android home screen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = pColors.textSecondary
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(AppLauncherIcon.entries) { iconChoice ->
                                    FilterChip(
                                        selected = activeAppIcon == iconChoice,
                                        onClick = { viewModel.selectAppIcon(iconChoice) },
                                        label = { Text(iconChoice.label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SettingsPage.PROVIDERS -> {
                ProvidersAndHarnessesSubPage(
                    modifier = modifier,
                    settings = settings,
                    codexModels = codexModels,
                    claudeModels = claudeModels,
                    openCodeModels = openCodeModels,
                    loading = geminiLoading || isCliBusy,
                    cliLog = cliLog,
                    bridgeStatus = bridgeStatus,
                    onRestartBridge = viewModel::restartAntiGemBridge,
                    onSwitchProvider = viewModel::switchProvider,
                    onToggleAgentMode = viewModel::setAgentModeEnabled,
                    onToggleAutoSafeTools = viewModel::setAutoApproveSafeTools,
                    onToggleAgentWebFetch = viewModel::setAgentWebFetchEnabled,
                    onRunCliLogin = viewModel::runCliLoginAction,
                    onSaveCodex = viewModel::saveCodexAndFetchModels,
                    onSaveClaude = viewModel::saveClaudeAndFetchModels,
                    onSaveOpenCode = viewModel::saveOpenCodeAndFetchModels,
                    onSaveCustom = viewModel::saveCustomProvider,
                    onDeleteCustom = viewModel::deleteCustomProvider,
                    onRefreshCustom = viewModel::refreshCustomProviderModels,
                    onUseCustom = viewModel::useCustomProvider
                )
            }

            SettingsPage.GEMINI -> {
                GeminiSettingsSubPage(
                    modifier = modifier,
                    settings = settings,
                    geminiModels = geminiModels,
                    geminiLoading = geminiLoading,
                    onAddKey = { viewModel.addGeminiKeyAndFetchModels(it, launchWizardOnSuccess = true) },
                    onSelectKey = viewModel::selectGeminiKey,
                    onRemoveKey = viewModel::removeGeminiKey,
                    onRefreshModels = viewModel::refreshGeminiModels,
                    onSelectModel = viewModel::selectGeminiModel,
                    onOpenWizard = viewModel::openGeminiWizard,
                    onSwitchProvider = viewModel::switchProvider
                )
            }

            SettingsPage.JARVIS -> {
                JarvisSettingsSubPage(
                    modifier = modifier,
                    settings = settings,
                    onSaveJarvis = viewModel::saveJarvisConfig,
                    onOpenJarvis = onOpenJarvis
                )
            }

            SettingsPage.HUGGINGFACE -> {
                var tokenInput by remember(settings.hfToken) { mutableStateOf(settings.hfToken) }
                var showToken by remember { mutableStateOf(false) }
                Column(
                    modifier = modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Hugging Face Access Token",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Public GGUF models download free without a token. Add a read token only for gated or private repositories.",
                                style = MaterialTheme.typography.bodySmall,
                                color = pColors.textSecondary
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = tokenInput,
                                onValueChange = { tokenInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("hf_...") },
                                singleLine = true,
                                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showToken = !showToken }) {
                                        Icon(
                                            if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle visibility"
                                        )
                                    }
                                }
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        viewModel.saveHfToken(tokenInput)
                                        scope.launch { snackbarHostState.showSnackbar("Hugging Face token saved") }
                                    }
                                ) { Text("Save Token") }
                                if (settings.hfToken.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            tokenInput = ""
                                            viewModel.saveHfToken("")
                                            scope.launch { snackbarHostState.showSnackbar("Token cleared") }
                                        }
                                    ) { Text("Clear") }
                                }
                            }
                        }
                    }
                }
            }

            SettingsPage.VOICE -> {
                VoiceSettingsSubPage(
                    modifier = modifier,
                    settings = settings,
                    geminiModels = geminiModels,
                    onAutoSpeakChange = viewModel::setAutoSpeakReplies,
                    onSelectTtsEngine = viewModel::setTtsEngine,
                    onSelectGeminiTts = viewModel::setGeminiTtsConfig,
                    onSaveElevenLabs = { key, voice ->
                        viewModel.saveElevenLabsConfig(key, voice)
                        scope.launch { snackbarHostState.showSnackbar("Voice settings saved") }
                    }
                )
            }

            SettingsPage.INFERENCE -> {
                InferenceSettingsSubPage(
                    modifier = modifier,
                    settings = settings,
                    onSaveSystemPrompt = {
                        viewModel.saveSystemPrompt(it)
                        scope.launch { snackbarHostState.showSnackbar("System prompt saved") }
                    },
                    onResetSystemPrompt = {
                        viewModel.resetSystemPrompt()
                        scope.launch { snackbarHostState.showSnackbar("Reset to default prompt") }
                    },
                    onToggleRawPromptMode = viewModel::setRawPromptMode,
                    onTemp = viewModel::setTemperature,
                    onTopP = viewModel::setTopP,
                    onMaxTokens = viewModel::setMaxTokens,
                    onContextSize = viewModel::setContextSize,
                    onThreads = viewModel::setThreads
                )
            }

            SettingsPage.DEVICE_ACCESS -> {
                DeviceAccessSubPage(
                    modifier = modifier,
                    settings = settings,
                    shizukuStatus = shizukuStatus,
                    rootStatus = rootStatus,
                    onSelectMode = viewModel::setDeviceAccessMode,
                    onGrantShizuku = viewModel::requestShizukuPermission,
                    onOpenShizuku = viewModel::openShizukuApp,
                    onRefreshShizuku = viewModel::refreshShizukuStatus,
                    onTestRoot = viewModel::testRootAccess,
                    onToggleAgentDeviceShell = viewModel::setAgentDeviceShellEnabled
                )
            }

            SettingsPage.ANDROID_AUTOMATION -> {
                AndroidAutomationSubPage(
                    modifier = modifier,
                    settings = settings,
                    onOpenAccessibility = viewModel::openAndroidAccessibilitySettings,
                    onEnableViaShell = viewModel::enableAutomationViaShell,
                    onToggleAgentAutomation = viewModel::setAgentAndroidAutomationEnabled
                )
            }

            SettingsPage.UPDATES -> {
                Column(
                    modifier = modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "PocketHF v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Auto-check on startup", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Prompts Update Now / Update Later on new GitHub Releases",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = pColors.textSecondary
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Switch(
                                    checked = settings.autoCheckUpdates,
                                    onCheckedChange = viewModel::setAutoCheckUpdates
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { updateViewModel.checkForUpdates(silentIfUpToDate = false) },
                                enabled = updateUiState !is UpdateUiState.Checking && updateUiState !is UpdateUiState.Downloading
                            ) {
                                Text(
                                    if (updateUiState is UpdateUiState.Checking) "Checking GitHub…"
                                    else "Check for Updates"
                                )
                            }
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("What's New (Changelog)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            ChangelogItem("v1.7.0", "Add unlimited custom OpenAI-compatible providers (OpenRouter, Groq, Together, Ollama, LM Studio, proxies) with automatic model discovery, plus one searchable Models & Engines picker that lists every model from every provider. Login reliability fixes and AntiGem branding removed.")
                            ChangelogItem("v1.4.0", "Bundled an on-device harness bridge for AntiGravity (agy), Codex, Claude and OpenCode accounts, alongside Local Offline GGUFs.")
                            ChangelogItem("v1.3.2", "POSIX symlink (S_IFLNK) and Unix chmod extraction (`readZipUnixModes` + `Os.symlink`) with automatic startup repair for rootfs `.so` symlinks (`libreadline.so.8` etc.) so `bash`, `curl`, `apt-get`, `codex`, `opencode`, `claude` and `gh` run cleanly.")
                            ChangelogItem("v1.3.1", "Fixed SELinux `error=13 Permission denied` when executing Linux rootfs binaries by setting `targetSdk = 28` (matching Termux) and auto-applying rootfs `chmod +x` & `SYMLINKS.txt` on startup.")
                            ChangelogItem("v1.3.0", "Real Linux-rootfs CLI auto-installers & device-code OAuth dialogs (Codex, OpenCode, Claude, GitHub gh), Custom App Launcher Logo Switcher (Classic, Liquid Glass, Terminal, Crimson), and redesigned Liquid Glass Update Screen.")
                            ChangelogItem("v1.2.1", "Fixed Linux Rootfs shell PATH/LD_LIBRARY_PATH/bash resolution so installed rootfs binaries (node, npm, agy, codex, opencode, claude) execute properly and auto-install when missing, and moved the Live User Dashboard badge into Settings so it never overlaps input fields.")
                            ChangelogItem("v1.2.0", "Live Top 1-10 Ranked Open/Uncensored GGUFs synced directly from Hugging Face Hub + 1-tap Raw Mode, AntiGravity (agy) / Codex / OpenCode / Claude CLI Account Login buttons in AI Engines & Workspace, and 1-tap GitHub Token generation & profile connect.")
                            ChangelogItem("v1.1.1", "Fixed 1.5GB-2.5GB+ large GGUF model auto-back/LMK crash during loading (Q8_0 KV cache, swa_full=false, pre-flight RAM guard & context fallback), added Continue with Google sign-in, and added AntiGravity (agy) & OpenCode CLI runners in Workspace.")
                            ChangelogItem("v1.1.0", "iOS 27 Floating Liquid Glass bottom pill & cards, Optional Sign-Up/Login + Live User Dashboard (active/registered telemetry + Supabase/Firebase REST sync), Android Automation Accessibility Service + Agent UI tools, GitHub Profile Connect, and Workspace HTML Live Preview.")
                            ChangelogItem("v1.0.9", "Open-Weight / Uncensored GGUF Hub section + Raw Prompt Mode, opt-in Shizuku & Root (su) Device Access + Workspace shell switcher, PIN-locked AES-256-GCM Private Space vault, GitHub Repo Inspector & Cloner, Crash Handler (:crash process), Troubleshoot Diagnostics, Web Fetch tool, Incoming Share Intent receiver, Conversation Fork/Edit/Export (.md/.json), Live Token Context HUD, Find-in-Chat, Step Group Pills, and Floating Theme Quick Panel.")
                            ChangelogItem("v1.0.8", "Restored PocketHF classic offline GGUF experience with multi-provider engines and Linux workspace.")
                            ChangelogItem("v1.0.7", "Instant Local <-> Cloud engine switcher, step-by-step Gemini Wizard (Text -> Image -> Voice), Multi-Agent Harnesses (Codex, Claude, DeepSeek/OpenCode + Tool Approvals), Built-in Linux Terminal & Workspace Files (GitHub/HF rootfs download), Jarvis Mode + Quick Settings Tile, User Profile & Global Context, Prompt Enhance, Notes, Agent Memory, and Custom Slash Commands.")
                            ChangelogItem("v1.0.6", "Liquid-glass UI overhaul: Live Theme Gallery (6 themes + Auto/Light/Dark), grouped Settings rows, floating composer pill with Slash Commands (/), collapsible <think> blocks, syntax-highlighted code, Jump-to-Top/Bottom button, and Hands-Free Voice Call mode.")
                            ChangelogItem("v1.0.5", "Removed all hardcoded Gemini model defaults; all cloud text/image/TTS models load dynamically from your API key, with built-in Offline Android TTS as default.")
                            ChangelogItem("v1.0.4", "Full Gemini model catalog with filters, Nano Banana image generation + Vision photo upload, Gemini TTS voices, and Local .gguf file import & rescan.")
                        }
                    }
                }
            }

            SettingsPage.DIAGNOSTICS -> {
                Column(
                    modifier = modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("System Troubleshoot", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = viewModel::runTroubleshootDiagnostics, enabled = !isDiagnosticsRunning) {
                                        Text(if (isDiagnosticsRunning) "Checking…" else "Re-run")
                                    }
                                    troubleshootReport?.let { rep ->
                                        IconButton(onClick = {
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "PocketHF Diagnostics")
                                                putExtra(Intent.EXTRA_TEXT, rep.shareableText)
                                            }
                                            context.startActivity(Intent.createChooser(share, "Share Diagnostics"))
                                        }) {
                                            Icon(Icons.Default.Share, contentDescription = "Share diagnostics")
                                        }
                                    }
                                }
                            }
                            if (isDiagnosticsRunning) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            troubleshootReport?.checks?.forEach { chk ->
                                val badgeColor = when (chk.severity) {
                                    CheckSeverity.OK -> pColors.success
                                    CheckSeverity.INFO -> pColors.info
                                    CheckSeverity.WARN -> pColors.warning
                                    CheckSeverity.ERROR -> pColors.danger
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("[${chk.severity}] ${chk.title}", style = MaterialTheme.typography.labelLarge, color = badgeColor, fontWeight = FontWeight.SemiBold)
                                    Text(chk.summary, style = MaterialTheme.typography.bodySmall, color = pColors.textPrimary)
                                    if (chk.advice.isNotBlank()) {
                                        Text("Fix: ${chk.advice}", style = MaterialTheme.typography.labelSmall, color = pColors.textSecondary)
                                    }
                                }
                            }
                        }
                    }

                    if (!lastCrashLog.isNullOrBlank()) {
                        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Last Uncaught Crash Log", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = pColors.warning)
                                SelectionContainer {
                                    Text(
                                        lastCrashLog.orEmpty().take(2500),
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = pColors.textSecondary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = viewModel::clearLastCrashLog) { Text("Clear Log") }
                                }
                            }
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Hardware & Native Engine", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text("Total RAM: ${HfModelUtils.formatBytes(viewModel.totalRamBytes)}", style = MaterialTheme.typography.bodySmall)
                            Text("Free Storage: ${HfModelUtils.formatBytes(viewModel.freeStorageBytes)}", style = MaterialTheme.typography.bodySmall)
                            Text("Supported ABIs: ${viewModel.supportedAbis}", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp))
                            Text("llama.cpp: $nativeInfo", style = MaterialTheme.typography.bodySmall, color = pColors.textSecondary)
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Chat History Data", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Delete all saved offline conversations. Downloaded GGUF models and API keys stay untouched.",
                                style = MaterialTheme.typography.bodySmall,
                                color = pColors.textSecondary
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { showClearChatsConfirm = true },
                                colors = ButtonDefaults.buttonColors(containerColor = pColors.danger)
                            ) {
                                Text("Clear All Chats")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearChatsConfirm) {
        AlertDialog(
            onDismissRequest = { showClearChatsConfirm = false },
            title = { Text("Clear all chat history?", fontWeight = FontWeight.Bold) },
            text = { Text("All saved conversations will be permanently deleted. Your downloaded models remain safe.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllChats()
                        showClearChatsConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = pColors.danger)
                ) { Text("Delete All") }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatsConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showProfileDialog) {
        ProfileDetailDialog(
            settings = settings,
            onPickAvatarUri = viewModel::importAvatarUri,
            onSaveProfile = { name, handle, bio, globalCtx ->
                viewModel.saveUserProfile(name, handle, bio, settings.userAvatarPath)
                viewModel.saveGlobalContext(globalCtx)
            },
            onDismiss = { showProfileDialog = false }
        )
    }

    if (showGeminiWizard) {
        GeminiSetupWizardDialog(
            models = geminiModels,
            initialTextModel = settings.activeGeminiModel,
            initialImageModel = settings.geminiImageModel,
            initialTtsModel = settings.geminiTtsModel,
            initialTtsVoice = settings.geminiTtsVoice,
            onDismiss = viewModel::dismissGeminiWizard,
            onComplete = viewModel::completeGeminiWizard
        )
    }

    if (openCodeOAuthOptions.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = viewModel::dismissOpenCodeOAuthOptions,
            title = { Text("Choose OpenCode OAuth Provider", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pick a provider to sign in:",
                        style = MaterialTheme.typography.bodySmall,
                        color = pColors.textSecondary
                    )
                    openCodeOAuthOptions.forEach { opt ->
                        OutlinedButton(
                            onClick = { viewModel.startOpenCodeOAuthOption(opt) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${opt.integrationName} (${opt.methodLabel})")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissOpenCodeOAuthOptions) { Text("Cancel") }
            }
        )
    }

    bridgeOAuthPrompt?.let { prompt ->
        var manualCode by remember(prompt) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = viewModel::dismissBridgeOAuthPrompt,
            title = { Text("${prompt.tool.uppercase()} OAuth Sign-In", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (prompt.message.isNotBlank()) {
                        Text(prompt.message, style = MaterialTheme.typography.bodySmall, color = pColors.textSecondary)
                    }
                    prompt.userCode?.let { code ->
                        Text("Verification / Device Code:", style = MaterialTheme.typography.labelMedium, color = pColors.textSecondary)
                        Text(code, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = pColors.primary)
                    }
                    SelectionContainer {
                        Text(prompt.url, style = MaterialTheme.typography.bodySmall, color = pColors.info)
                    }
                    if (prompt.tool == "opencode" && prompt.loginId != null && prompt.integrationId != null) {
                        if (prompt.returnsToLoopback) {
                            Text(
                                "If the browser ends on a page that cannot load (an address starting with http://127.0.0.1 or http://localhost), copy that whole address and paste it here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = pColors.textSecondary
                            )
                        }
                        OutlinedTextField(
                            value = manualCode,
                            onValueChange = { manualCode = it },
                            label = {
                                Text(
                                    if (prompt.returnsToLoopback) "Callback address or code"
                                    else "Paste callback code (if prompted)"
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                if (manualCode.isNotBlank() && prompt.tool == "opencode") {
                    Button(onClick = { viewModel.submitOpenCodeOAuthCode(manualCode) }) {
                        Text("Verify Code")
                    }
                } else {
                    Button(onClick = {
                        prompt.userCode?.let { code ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Auth Code", code))
                        }
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(prompt.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }) {
                        Text(if (prompt.userCode != null) "Copy Code & Open Browser" else "Open Browser")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.refreshBridgeStatuses()
                    viewModel.dismissBridgeOAuthPrompt()
                }) { Text("Done") }
            }
        )
    }

    pendingCliAuth?.let { auth ->
        AlertDialog(
            onDismissRequest = viewModel::dismissCliAuthPrompt,
            title = { Text("${auth.tool.title} Login", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    auth.userCode?.let { code ->
                        Text("One-time verification code:", style = MaterialTheme.typography.bodySmall, color = pColors.textSecondary)
                        Text(code, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = pColors.primary)
                    }
                    Text(auth.authUrl, style = MaterialTheme.typography.bodySmall, color = pColors.info)
                }
            },
            confirmButton = {
                Button(onClick = {
                    auth.userCode?.let { code ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Auth Code", code))
                        Toast.makeText(context, "Copied $code", Toast.LENGTH_SHORT).show()
                    }
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(auth.authUrl))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    viewModel.dismissCliAuthPrompt()
                }) {
                    Text(if (auth.userCode != null) "Copy Code & Open Browser" else "Open Browser")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissCliAuthPrompt) { Text("Close") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProvidersAndHarnessesSubPage(
    modifier: Modifier,
    settings: AppSettings,
    codexModels: List<RemoteModelOption>,
    claudeModels: List<RemoteModelOption>,
    openCodeModels: List<RemoteModelOption>,
    loading: Boolean,
    cliLog: String,
    bridgeStatus: BridgeStatusInfo,
    onRestartBridge: () -> Unit,
    onSwitchProvider: (AiProvider) -> Unit,
    onToggleAgentMode: (Boolean) -> Unit,
    onToggleAutoSafeTools: (Boolean) -> Unit,
    onToggleAgentWebFetch: (Boolean) -> Unit,
    onRunCliLogin: (CliToolKind, String) -> Unit,
    onSaveCodex: (String, String, String) -> Unit,
    onSaveClaude: (String, String, String) -> Unit,
    onSaveOpenCode: (String, String, String) -> Unit,
    onSaveCustom: (String?, String, String, String) -> Unit,
    onDeleteCustom: (String) -> Unit,
    onRefreshCustom: (String) -> Unit,
    onUseCustom: (String) -> Unit
) {
    val pColors = LocalPocketColors.current
    var codexKey by remember(settings.codexApiKey) { mutableStateOf(settings.codexApiKey) }
    var codexUrl by remember(settings.codexBaseUrl) { mutableStateOf(settings.codexBaseUrl) }
    var codexModel by remember(settings.codexModel) { mutableStateOf(settings.codexModel) }

    var claudeKey by remember(settings.claudeApiKey) { mutableStateOf(settings.claudeApiKey) }
    var claudeUrl by remember(settings.claudeBaseUrl) { mutableStateOf(settings.claudeBaseUrl) }
    var claudeModel by remember(settings.claudeModel) { mutableStateOf(settings.claudeModel) }

    var openKey by remember(settings.openCodeApiKey) { mutableStateOf(settings.openCodeApiKey) }
    var openUrl by remember(settings.openCodeBaseUrl) { mutableStateOf(settings.openCodeBaseUrl) }
    var openModel by remember(settings.openCodeModel) { mutableStateOf(settings.openCodeModel) }

    var editingCustom by remember { mutableStateOf<CustomProviderConfig?>(null) }
    var showCustomEditor by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Active Chat Engine (Instant Switch)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Switch freely between your Local Offline GGUF model and any connected cloud harness without losing keys.",
                    style = MaterialTheme.typography.bodySmall,
                    color = pColors.textSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiProvider.entries
                        .filter { it != AiProvider.CUSTOM || settings.customProviders.isNotEmpty() }
                        .forEach { p ->
                            FilterChip(
                                selected = settings.activeProvider == p,
                                onClick = { onSwitchProvider(p) },
                                label = { Text(p.displayName) }
                            )
                        }
                    if (settings.customProviders.size > 1) {
                        settings.customProviders.forEach { cp ->
                            FilterChip(
                                selected = settings.activeProvider == AiProvider.CUSTOM &&
                                    settings.activeCustomProviderId == cp.id,
                                onClick = { onUseCustom(cp.id) },
                                label = { Text(cp.name) }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Agent Tool Harness", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Let models read/write workspace files & run shell commands with approval", style = MaterialTheme.typography.bodySmall, color = pColors.textMuted)
                    }
                    Switch(checked = settings.agentModeEnabled, onCheckedChange = onToggleAgentMode)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-approve read-only tools", style = MaterialTheme.typography.bodyMedium)
                        Text("Writes & shell commands always ask permission", style = MaterialTheme.typography.bodySmall, color = pColors.textMuted)
                    }
                    Switch(checked = settings.autoApproveSafeTools, onCheckedChange = onToggleAutoSafeTools)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow Web Fetch tool (`fetch_url`)", style = MaterialTheme.typography.bodyMedium)
                        Text("Lets agent fetch web pages cleanly with confirmation", style = MaterialTheme.typography.bodySmall, color = pColors.textMuted)
                    }
                    Switch(checked = settings.agentWebFetchEnabled, onCheckedChange = onToggleAgentWebFetch)
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("On-device Harness Bridge", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${bridgeStatus.state.name} • ${bridgeStatus.message}" +
                                if (bridgeStatus.agyAccountsSummary.isNotBlank()) " • Agy: ${bridgeStatus.agyAccountsSummary}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (bridgeStatus.state == BridgeState.RUNNING) pColors.success else pColors.textSecondary
                        )
                    }
                    OutlinedButton(onClick = onRestartBridge) {
                        Text("Restart")
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Account Logins", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Sign in to AntiGravity (agy), Codex, OpenCode and Claude on this device. If a login gets stuck, add that provider's API key or a custom endpoint below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = pColors.textSecondary
                )
                val statusLines = buildList {
                    if (bridgeStatus.agyAccountsSummary.isNotBlank()) add("AGY: ${bridgeStatus.agyAccountsSummary}")
                    if (bridgeStatus.codexAccountSummary.isNotBlank()) add("Codex: ${bridgeStatus.codexAccountSummary}")
                    if (bridgeStatus.openCodeAccountSummary.isNotBlank()) add("OpenCode: ${bridgeStatus.openCodeAccountSummary}")
                    if (bridgeStatus.claudeAccountSummary.isNotBlank()) add("Claude: ${bridgeStatus.claudeAccountSummary}")
                }
                if (statusLines.isNotEmpty()) {
                    Text(
                        text = statusLines.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = pColors.info
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onRunCliLogin(CliToolKind.AGY, "login") }, enabled = !loading) {
                        Text("AntiGravity Login")
                    }
                    OutlinedButton(onClick = { onRunCliLogin(CliToolKind.CODEX, "login --device-auth") }, enabled = !loading) {
                        Text("Codex Login")
                    }
                    OutlinedButton(onClick = { onRunCliLogin(CliToolKind.OPENCODE, "auth login") }, enabled = !loading) {
                        Text("OpenCode Login")
                    }
                    OutlinedButton(onClick = { onRunCliLogin(CliToolKind.CLAUDE, "auth login") }, enabled = !loading) {
                        Text("Claude Login")
                    }
                    OutlinedButton(onClick = { onRunCliLogin(CliToolKind.GH, "auth login -h github.com -p https --web -s workflow") }, enabled = !loading) {
                        Text("GitHub (gh) Login")
                    }
                }
                if (cliLog.isNotBlank()) {
                    SelectionContainer {
                        Text(
                            text = cliLog.takeLast(600),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            color = pColors.textSecondary
                        )
                    }
                }
            }
        }

        HarnessConfigCard(
            title = "Codex / OpenAI Harness",
            subtitle = "Connect OpenAI API or any Codex-compatible endpoint.",
            apiKey = codexKey,
            onApiKeyChange = { codexKey = it },
            baseUrl = codexUrl,
            onBaseUrlChange = { codexUrl = it },
            modelId = codexModel,
            onModelIdChange = { codexModel = it },
            discoveredModels = codexModels,
            loading = loading,
            onSaveAndFetch = { onSaveCodex(codexKey, codexUrl, codexModel) },
            onUseEngine = { onSwitchProvider(AiProvider.CODEX) }
        )

        HarnessConfigCard(
            title = "Claude / Anthropic Harness",
            subtitle = "Connect Anthropic Messages API with streaming thinking blocks.",
            apiKey = claudeKey,
            onApiKeyChange = { claudeKey = it },
            baseUrl = claudeUrl,
            onBaseUrlChange = { claudeUrl = it },
            modelId = claudeModel,
            onModelIdChange = { claudeModel = it },
            discoveredModels = claudeModels,
            loading = loading,
            onSaveAndFetch = { onSaveClaude(claudeKey, claudeUrl, claudeModel) },
            onUseEngine = { onSwitchProvider(AiProvider.CLAUDE) }
        )

        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Custom Providers", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Add any OpenAI-compatible endpoint — OpenRouter, Groq, Together, Fireworks, Ollama, LM Studio or your own proxy. Every model it lists appears in the chat model picker.",
                    style = MaterialTheme.typography.bodySmall,
                    color = pColors.textSecondary
                )
                if (settings.customProviders.isEmpty()) {
                    Text(
                        "No custom provider yet. Add one and PocketHF fetches its whole model catalog.",
                        style = MaterialTheme.typography.bodySmall,
                        color = pColors.textMuted
                    )
                }
                settings.customProviders.forEach { cp ->
                    val active = settings.activeProvider == AiProvider.CUSTOM &&
                        settings.activeCustomProviderId == cp.id
                    Card(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (active) pColors.primary.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (active) pColors.primary else pColors.border
                        ),
                        modifier = Modifier.liquidGlass(pColors, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = cp.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (active) {
                                    Text(
                                        "ACTIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = pColors.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = cp.baseUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = pColors.textSecondary,
                                maxLines = 1
                            )
                            Text(
                                text = "${cp.models.size} models • API key ${if (cp.apiKey.isBlank()) "not set" else "saved"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = pColors.textMuted
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(onClick = { onRefreshCustom(cp.id) }, enabled = !loading) {
                                    Text("Refresh models")
                                }
                                Button(onClick = { onUseCustom(cp.id) }, enabled = cp.models.isNotEmpty()) {
                                    Text("Use")
                                }
                                OutlinedButton(onClick = {
                                    editingCustom = cp
                                    showCustomEditor = true
                                }) {
                                    Text("Edit")
                                }
                                IconButton(onClick = { onDeleteCustom(cp.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete ${cp.name}")
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        editingCustom = null
                        showCustomEditor = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Custom Provider")
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("OpenCode / DeepSeek / Ollama", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = { openUrl = "https://api.deepseek.com/v1" }, label = { Text("DeepSeek") })
                    AssistChip(onClick = { openUrl = "https://openrouter.ai/api/v1" }, label = { Text("OpenRouter") })
                    AssistChip(onClick = { openUrl = "http://127.0.0.1:11434/v1" }, label = { Text("Local Ollama") })
                }
                OutlinedTextField(value = openKey, onValueChange = { openKey = it }, label = { Text("API Key (optional for localhost)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = openUrl, onValueChange = { openUrl = it }, label = { Text("Base URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = openModel, onValueChange = { openModel = it }, label = { Text("Model ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (openCodeModels.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(openCodeModels) { m ->
                            FilterChip(selected = openModel == m.id, onClick = { openModel = m.id }, label = { Text(m.id) })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onSaveOpenCode(openKey, openUrl, openModel) }, enabled = !loading) { Text("Save & Load Models") }
                    OutlinedButton(onClick = { onSwitchProvider(AiProvider.OPENCODE) }) { Text("Set Active") }
                }
            }
        }
    }

    if (showCustomEditor) {
        CustomProviderEditorDialog(
            initial = editingCustom,
            onDismiss = { showCustomEditor = false },
            onSave = { id, name, url, key ->
                onSaveCustom(id, name, url, key)
                showCustomEditor = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomProviderEditorDialog(
    initial: CustomProviderConfig?,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, String) -> Unit
) {
    val pColors = LocalPocketColors.current
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var baseUrl by remember(initial?.id) { mutableStateOf(initial?.baseUrl.orEmpty()) }
    var apiKey by remember(initial?.id) { mutableStateOf(initial?.apiKey.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) "Add Custom Provider" else "Edit ${initial.name}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Any OpenAI-compatible endpoint. PocketHF reads GET /models and shows every model in the chat picker.",
                    style = MaterialTheme.typography.bodySmall,
                    color = pColors.textSecondary
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("OpenRouter") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    placeholder = { Text("https://openrouter.ai/api/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key (optional for local servers)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = { baseUrl = "https://openrouter.ai/api/v1" }, label = { Text("OpenRouter") })
                    AssistChip(onClick = { baseUrl = "https://api.groq.com/openai/v1" }, label = { Text("Groq") })
                    AssistChip(onClick = { baseUrl = "https://api.together.xyz/v1" }, label = { Text("Together") })
                    AssistChip(onClick = { baseUrl = "http://127.0.0.1:11434/v1" }, label = { Text("Ollama") })
                    AssistChip(onClick = { baseUrl = "http://127.0.0.1:1234/v1" }, label = { Text("LM Studio") })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(initial?.id, name, baseUrl, apiKey) },
                enabled = baseUrl.isNotBlank()
            ) { Text(if (initial == null) "Add & Fetch Models" else "Save & Fetch Models") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun HarnessConfigCard(
    title: String,
    subtitle: String,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    baseUrl: String,
    onBaseUrlChange: (String) -> Unit,
    modelId: String,
    onModelIdChange: (String) -> Unit,
    discoveredModels: List<RemoteModelOption>,
    loading: Boolean,
    onSaveAndFetch: () -> Unit,
    onUseEngine: () -> Unit
) {
    val pColors = LocalPocketColors.current
    Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = pColors.textSecondary)
            OutlinedTextField(value = apiKey, onValueChange = onApiKeyChange, label = { Text("API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = baseUrl, onValueChange = onBaseUrlChange, label = { Text("Base URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = modelId, onValueChange = onModelIdChange, label = { Text("Model ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (discoveredModels.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(discoveredModels) { m ->
                        FilterChip(selected = modelId == m.id, onClick = { onModelIdChange(m.id) }, label = { Text(m.id) })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSaveAndFetch, enabled = !loading) { Text("Save & Fetch Models") }
                OutlinedButton(onClick = onUseEngine) { Text("Set Active") }
            }
        }
    }
}

@Composable
private fun JarvisSettingsSubPage(
    modifier: Modifier,
    settings: AppSettings,
    onSaveJarvis: (Boolean, String, Boolean, Boolean) -> Unit,
    onOpenJarvis: () -> Unit
) {
    val pColors = LocalPocketColors.current
    var enabled by remember(settings.jarvisEnabled) { mutableStateOf(settings.jarvisEnabled) }
    var wakePhrase by remember(settings.jarvisWakePhrase) { mutableStateOf(settings.jarvisWakePhrase) }
    var autoListen by remember(settings.jarvisAutoListen) { mutableStateOf(settings.jarvisAutoListen) }
    var confirmTools by remember(settings.jarvisConfirmTools) { mutableStateOf(settings.jarvisConfirmTools) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Jarvis Voice Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Continuous hands-free voice loop with Quick Settings Tile support (swipe down Android Quick Settings -> Edit -> PocketHF Jarvis).",
                    style = MaterialTheme.typography.bodySmall,
                    color = pColors.textSecondary
                )
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Enable Jarvis Mode")
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Auto-listen after AI speaks")
                    Switch(checked = autoListen, onCheckedChange = { autoListen = it })
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Confirm tool actions before running")
                    Switch(checked = confirmTools, onCheckedChange = { confirmTools = it })
                }
                OutlinedTextField(
                    value = wakePhrase,
                    onValueChange = { wakePhrase = it },
                    label = { Text("Greeting / Wake Cue") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onSaveJarvis(enabled, wakePhrase, autoListen, confirmTools) }) {
                        Text("Save Jarvis Settings")
                    }
                    OutlinedButton(onClick = onOpenJarvis) {
                        Text("Launch Jarvis Now")
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangelogItem(version: String, notes: String) {
    val pColors = LocalPocketColors.current
    Column {
        Text(version, style = MaterialTheme.typography.labelLarge, color = pColors.primary, fontWeight = FontWeight.Bold)
        Text(notes, style = MaterialTheme.typography.bodySmall, color = pColors.textSecondary)
    }
}

@Composable
private fun GeminiSettingsSubPage(
    modifier: Modifier,
    settings: AppSettings,
    geminiModels: List<com.localhf.chat.data.remote.GeminiModelInfo>,
    geminiLoading: Boolean,
    onAddKey: (String) -> Unit,
    onSelectKey: (Int) -> Unit,
    onRemoveKey: (Int) -> Unit,
    onRefreshModels: () -> Unit,
    onSelectModel: (String) -> Unit,
    onOpenWizard: () -> Unit,
    onSwitchProvider: (AiProvider) -> Unit
) {
    val pColors = LocalPocketColors.current
    var newKey by remember { mutableStateOf("") }
    var showGuide by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var catFilter by remember { mutableStateOf<GeminiCapability?>(null) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick Engine Switch card so user never gets trapped in Gemini
        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Active Engine: ${settings.activeProvider.displayName}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    Text("Switch back to Local Offline anytime without losing keys.", style = MaterialTheme.typography.labelSmall, color = pColors.textMuted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onSwitchProvider(AiProvider.LOCAL) }) { Text("Local") }
                    Button(onClick = { onSwitchProvider(AiProvider.GEMINI) }, enabled = settings.geminiApiKeys.isNotEmpty()) { Text("Gemini") }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "API Keys & Failover",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showGuide = !showGuide }) {
                        Text(if (showGuide) "Hide Guide" else "How to get key")
                        Icon(if (showGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, Modifier.size(18.dp))
                    }
                }
                Text(
                    text = "Adding a key opens the step-by-step Text -> Image -> Voice setup wizard.",
                    style = MaterialTheme.typography.bodySmall,
                    color = pColors.textSecondary
                )
                if (showGuide) {
                    Spacer(Modifier.height(8.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = pColors.background)) {
                        Text(
                            text = "1. Open https://aistudio.google.com/apikey\n" +
                                "2. Tap 'Create API key'\n" +
                                "3. Paste it below — pick your Text, Image & Voice models step by step\n" +
                                "4. Add backup keys anytime for automatic rotation!",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newKey,
                        onValueChange = { newKey = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("Paste Gemini API key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onAddKey(newKey)
                            newKey = ""
                        },
                        enabled = newKey.isNotBlank() && !geminiLoading
                    ) {
                        if (geminiLoading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Add, contentDescription = "Add Key")
                    }
                }

                if (settings.geminiApiKeys.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onOpenWizard, modifier = Modifier.fillMaxWidth()) {
                        Text("Step-by-Step Setup Wizard (Text -> Image -> Voice)")
                    }
                    Spacer(Modifier.height(8.dp))
                    settings.geminiApiKeys.forEachIndexed { idx, key ->
                        val masked = if (key.length > 10) "${key.take(6)}••••${key.takeLast(4)}" else "••••"
                        val isActive = idx == settings.activeGeminiKeyIndex
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            FilterChip(
                                selected = isActive,
                                onClick = { onSelectKey(idx) },
                                leadingIcon = if (isActive) {
                                    { Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp)) }
                                } else null,
                                label = { Text("Key #${idx + 1} ($masked)") }
                            )
                            IconButton(onClick = { onRemoveKey(idx) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete key")
                            }
                        }
                    }
                }
            }
        }

        if (settings.geminiApiKeys.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Loaded Models (${geminiModels.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = onRefreshModels, enabled = !geminiLoading) {
                            Text("Refresh")
                        }
                    }
                    Text("Text: ${settings.activeGeminiModel.ifBlank { "None" }}", style = MaterialTheme.typography.bodySmall, color = pColors.primary)
                    Text("Image: ${settings.geminiImageModel.ifBlank { "Auto / None" }}", style = MaterialTheme.typography.labelSmall, color = pColors.textMuted)
                    Text("TTS: ${settings.geminiTtsModel.ifBlank { "Offline Fallback" }} (${settings.geminiTtsVoice})", style = MaterialTheme.typography.labelSmall, color = pColors.textMuted)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it; showAll = true },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Filter models (flash, image, tts)…") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = catFilter == null,
                                onClick = { catFilter = null },
                                label = { Text("All (${geminiModels.size})") }
                            )
                        }
                        items(GeminiCapability.entries) { cap ->
                            val count = geminiModels.count { it.capability == cap }
                            if (count > 0) {
                                FilterChip(
                                    selected = catFilter == cap,
                                    onClick = {
                                        catFilter = if (catFilter == cap) null else cap
                                        showAll = true
                                    },
                                    label = { Text("${cap.badge} ($count)") }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    val filtered = geminiModels.filter { m ->
                        (catFilter == null || m.capability == catFilter) &&
                            (query.isBlank() || m.displayName.contains(query, true) || m.id.contains(query, true))
                    }
                    val visible = if (showAll) filtered else filtered.take(8)
                    visible.forEach { m ->
                        FilterChip(
                            selected = settings.activeGeminiModel == m.id,
                            onClick = { onSelectModel(m.id) },
                            label = { Text("[${m.capability.badge}] ${m.displayName} (${m.id})") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (!showAll && filtered.size > 8) {
                        TextButton(onClick = { showAll = true }) {
                            Text("Show all ${filtered.size} models")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceSettingsSubPage(
    modifier: Modifier,
    settings: AppSettings,
    geminiModels: List<com.localhf.chat.data.remote.GeminiModelInfo>,
    onAutoSpeakChange: (Boolean) -> Unit,
    onSelectTtsEngine: (TtsEngine) -> Unit,
    onSelectGeminiTts: (String, String) -> Unit,
    onSaveElevenLabs: (String, String) -> Unit
) {
    val pColors = LocalPocketColors.current
    var elevenKey by remember(settings.elevenLabsApiKey) { mutableStateOf(settings.elevenLabsApiKey) }
    var elevenVoice by remember(settings.elevenLabsVoiceId) { mutableStateOf(settings.elevenLabsVoiceId) }
    var showEleven by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Playback & Engine", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Phone's built-in Offline Android TTS is always active by default. If your Gemini API key includes TTS models, they load automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = pColors.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-read AI replies aloud", style = MaterialTheme.typography.bodyMedium)
                        Text("Also use Jarvis mode in Chat for Hands-Free voice loop", style = MaterialTheme.typography.bodySmall, color = pColors.textSecondary)
                    }
                    Switch(checked = settings.autoSpeakReplies, onCheckedChange = onAutoSpeakChange)
                }
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TtsEngine.entries) { eng ->
                        FilterChip(
                            selected = settings.ttsEngine == eng,
                            onClick = { onSelectTtsEngine(eng) },
                            label = { Text(eng.label) }
                        )
                    }
                }

                val loadedTts = geminiModels.filter { it.capability == GeminiCapability.TTS }
                if (loadedTts.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Gemini TTS Models (from key):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(loadedTts) { m ->
                            FilterChip(
                                selected = settings.geminiTtsModel == m.id,
                                onClick = { onSelectGeminiTts(m.id, settings.geminiTtsVoice) },
                                label = { Text(m.displayName) }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Gemini Voice:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AppSettings.GEMINI_VOICES) { voice ->
                            FilterChip(
                                selected = settings.geminiTtsVoice == voice,
                                onClick = { onSelectGeminiTts(settings.geminiTtsModel, voice) },
                                label = { Text(voice) }
                            )
                        }
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("ElevenLabs (Optional)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = elevenKey,
                    onValueChange = { elevenKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("ElevenLabs API Key") },
                    singleLine = true,
                    visualTransformation = if (showEleven) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showEleven = !showEleven }) {
                            Icon(if (showEleven) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = elevenVoice,
                    onValueChange = { elevenVoice = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Voice ID") },
                    singleLine = true
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { onSaveElevenLabs(elevenKey, elevenVoice) }) {
                    Text("Save ElevenLabs Settings")
                }
            }
        }
    }
}

@Composable
private fun InferenceSettingsSubPage(
    modifier: Modifier,
    settings: AppSettings,
    onSaveSystemPrompt: (String) -> Unit,
    onResetSystemPrompt: () -> Unit,
    onToggleRawPromptMode: (Boolean) -> Unit,
    onTemp: (Float) -> Unit,
    onTopP: (Float) -> Unit,
    onMaxTokens: (Int) -> Unit,
    onContextSize: (Int) -> Unit,
    onThreads: (Int) -> Unit
) {
    val pColors = LocalPocketColors.current
    var promptInput by remember(settings.systemPrompt) { mutableStateOf(settings.systemPrompt) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Raw Prompt Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Bypass PocketHF's default persona wrapper, bio, and memories — ideal for Open-Weight / Abliterated / Uncensored GGUF models.",
                            style = MaterialTheme.typography.bodySmall,
                            color = pColors.textSecondary
                        )
                    }
                    Switch(checked = settings.rawPromptMode, onCheckedChange = onToggleRawPromptMode)
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("System Prompt", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onSaveSystemPrompt(promptInput) }) { Text("Save") }
                    OutlinedButton(onClick = onResetSystemPrompt) { Text("Reset Default") }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Sampler & Performance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))

                Text("Temperature: ${String.format(Locale.US, "%.2f", settings.temperature)}")
                Slider(value = settings.temperature, onValueChange = onTemp, valueRange = 0f..1.5f)

                Text("Top-P: ${String.format(Locale.US, "%.2f", settings.topP)}")
                Slider(value = settings.topP, onValueChange = onTopP, valueRange = 0.1f..1.0f)

                Text("Max Tokens: ${settings.maxTokens}")
                Slider(
                    value = settings.maxTokens.toFloat(),
                    onValueChange = { onMaxTokens(((it / 64f).roundToInt() * 64).coerceIn(64, 2048)) },
                    valueRange = 128f..2048f
                )

                Text("Context Window (local reload): ${settings.contextSize}")
                Slider(
                    value = settings.contextSize.toFloat(),
                    onValueChange = { onContextSize(((it / 512f).roundToInt() * 512).coerceIn(1024, 8192)) },
                    valueRange = 1024f..8192f
                )

                Text("CPU Threads (local reload): ${if (settings.threads == 0) "Auto" else "${settings.threads} threads"}")
                Slider(
                    value = settings.threads.toFloat(),
                    onValueChange = { onThreads(it.roundToInt()) },
                    valueRange = 0f..8f,
                    steps = 7
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceAccessSubPage(
    modifier: Modifier,
    settings: AppSettings,
    shizukuStatus: ShizukuShell.Status,
    rootStatus: RootShell.Status,
    onSelectMode: (DeviceAccessMode) -> Unit,
    onGrantShizuku: () -> Unit,
    onOpenShizuku: () -> Unit,
    onRefreshShizuku: () -> Unit,
    onTestRoot: () -> Unit,
    onToggleAgentDeviceShell: (Boolean) -> Unit
) {
    val pColors = LocalPocketColors.current
    val activeMode = DeviceAccessMode.fromKey(settings.deviceAccessMode)

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Privileged Shell Target", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Choose how Workspace Terminal & opted-in Agent commands access this device. Disabled by default (Workspace Sandbox).",
                    style = MaterialTheme.typography.bodySmall,
                    color = pColors.textSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeviceAccessMode.entries.forEach { mode ->
                        FilterChip(
                            selected = activeMode == mode,
                            onClick = { onSelectMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow Agent `device_shell` tool", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Always prompts per command before executing via Shizuku/Root", style = MaterialTheme.typography.bodySmall, color = pColors.textMuted)
                    }
                    Switch(checked = settings.agentDeviceShellEnabled, onCheckedChange = onToggleAgentDeviceShell)
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Shizuku", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        shizukuStatus.ready -> "Connected & granted (${shizukuStatus.userLabel}, API v${shizukuStatus.version})"
                        shizukuStatus.running -> "Shizuku service running — permission not yet granted"
                        shizukuStatus.installed -> "Shizuku installed, service not running"
                        else -> "Shizuku app not installed"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (shizukuStatus.ready) pColors.success else pColors.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (shizukuStatus.running && !shizukuStatus.granted) {
                        Button(onClick = onGrantShizuku) { Text("Grant Permission") }
                    }
                    OutlinedButton(onClick = onOpenShizuku) {
                        Text(if (shizukuStatus.installed) "Open Shizuku" else "Download Shizuku")
                    }
                    OutlinedButton(onClick = onRefreshShizuku) { Text("Refresh") }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Root (`su`)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Status: ${rootStatus.check.name}" + (rootStatus.detail?.let { " — $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (rootStatus.check == RootShell.CheckState.GRANTED) pColors.success else pColors.textSecondary
                )
                Button(onClick = onTestRoot, enabled = rootStatus.check != RootShell.CheckState.CHECKING) {
                    Text(if (rootStatus.check == RootShell.CheckState.CHECKING) "Testing su…" else "Test Root Access (su)")
                }
            }
        }
    }
}

@Composable
private fun AndroidAutomationSubPage(
    modifier: Modifier,
    settings: AppSettings,
    onOpenAccessibility: () -> Unit,
    onEnableViaShell: () -> Unit,
    onToggleAgentAutomation: (Boolean) -> Unit
) {
    val pColors = LocalPocketColors.current
    val context = LocalContext.current
    val running = AndroidAutomation.isServiceRunning()
    val enabledInSys = AndroidAutomation.isServiceEnabledInSettings(context)

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("PocketHF Android Automation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        running -> "Accessibility service is ACTIVE and ready."
                        enabledInSys -> "Enabled in Settings, waiting for system bind (re-toggle if needed)."
                        else -> "Disabled. Grant Accessibility Service permission to let PocketHF inspect UI & automate actions when approved."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (running) pColors.success else pColors.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenAccessibility) {
                        Text("Open Accessibility Settings")
                    }
                    if (!running && settings.deviceAccessMode != "SANDBOX") {
                        OutlinedButton(onClick = onEnableViaShell) {
                            Text("Enable via ${DeviceAccessMode.fromKey(settings.deviceAccessMode).label}")
                        }
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = pColors.card)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow AI Agents to control Android UI", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Enables `android_ui_tree`, `android_tap`, `android_type`, `android_swipe`, `android_global_action`, and `android_launch_app`. Every call still asks your confirmation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = pColors.textMuted
                        )
                    }
                    Switch(checked = settings.agentAndroidAutomationEnabled, onCheckedChange = onToggleAgentAutomation)
                }
            }
        }
    }
}
