package com.localhf.chat.ui.settings

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localhf.chat.PocketHfApp
import com.localhf.chat.crash.CrashHandler
import com.localhf.chat.data.automation.AndroidAutomation
import com.localhf.chat.data.bridge.AntiGemBridgeManager
import com.localhf.chat.data.bridge.BridgeOAuthResult
import com.localhf.chat.data.bridge.BridgeStatusInfo
import com.localhf.chat.data.bridge.OpenCodeOAuthOption
import com.localhf.chat.data.cli.CliAuthPrompt
import com.localhf.chat.data.cli.CliToolKind
import com.localhf.chat.data.debug.TroubleshootManager
import com.localhf.chat.ui.theme.AppIconManager
import com.localhf.chat.ui.theme.AppLauncherIcon
import com.localhf.chat.data.debug.TroubleshootReport
import com.localhf.chat.data.device.DeviceAccessMode
import com.localhf.chat.data.device.RootShell
import com.localhf.chat.data.device.ShizukuShell
import com.localhf.chat.data.local.AgentMemoryItem
import com.localhf.chat.data.local.AiProvider
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.local.CustomProviderConfig
import com.localhf.chat.data.local.CustomSlashCommand
import com.localhf.chat.data.local.PromptTemplate
import com.localhf.chat.data.local.TtsEngine
import com.localhf.chat.data.local.UserNoteItem
import com.localhf.chat.data.remote.GeminiModelInfo
import com.localhf.chat.data.remote.RemoteModelOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PocketHfApp
    private val settingsStore = app.settingsDataStore
    private val repository = app.chatRepository

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val geminiModels: StateFlow<List<GeminiModelInfo>> = repository.geminiModels
    val codexModels: StateFlow<List<RemoteModelOption>> = repository.codexModels
    val claudeModels: StateFlow<List<RemoteModelOption>> = repository.claudeModels
    val openCodeModels: StateFlow<List<RemoteModelOption>> = repository.openCodeModels

    private val _geminiLoading = MutableStateFlow(false)
    val geminiLoading: StateFlow<Boolean> = _geminiLoading.asStateFlow()

    private val _geminiFeedback = MutableStateFlow<String?>(null)
    val geminiFeedback: StateFlow<String?> = _geminiFeedback.asStateFlow()

    private val _showGeminiWizard = MutableStateFlow(false)
    val showGeminiWizard: StateFlow<Boolean> = _showGeminiWizard.asStateFlow()

    private val _nativeInfo = MutableStateFlow("Loading engine info…")
    val nativeInfo: StateFlow<String> = _nativeInfo.asStateFlow()

    val shizukuStatus: StateFlow<ShizukuShell.Status> = ShizukuShell.status
    val rootStatus: StateFlow<RootShell.Status> = RootShell.status

    private val _troubleshootReport = MutableStateFlow<TroubleshootReport?>(null)
    val troubleshootReport: StateFlow<TroubleshootReport?> = _troubleshootReport.asStateFlow()

    private val _isDiagnosticsRunning = MutableStateFlow(false)
    val isDiagnosticsRunning: StateFlow<Boolean> = _isDiagnosticsRunning.asStateFlow()

    private val _lastCrashLog = MutableStateFlow<String?>(CrashHandler.readLastCrashReport(app))
    val lastCrashLog: StateFlow<String?> = _lastCrashLog.asStateFlow()

    val totalRamBytes: Long by lazy {
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        info.totalMem
    }

    val freeStorageBytes: Long
        get() = app.downloadManager.modelsDir.usableSpace

    val supportedAbis: String
        get() = Build.SUPPORTED_ABIS.joinToString(", ")

    init {
        viewModelScope.launch {
            _nativeInfo.value = try {
                repository.getNativeSystemInfo()
            } catch (t: Throwable) {
                t.message ?: "Unavailable"
            }
        }
    }

    fun clearGeminiFeedback() {
        _geminiFeedback.value = null
    }

    fun openGeminiWizard() {
        _showGeminiWizard.value = true
    }

    fun dismissGeminiWizard() {
        _showGeminiWizard.value = false
    }

    fun switchProvider(provider: AiProvider) = viewModelScope.launch {
        try {
            repository.switchProvider(provider)
            _geminiFeedback.value = "Active engine: ${provider.displayName}"
        } catch (t: Throwable) {
            _geminiFeedback.value = t.message ?: "Could not switch engine"
        }
    }

    fun saveHfToken(token: String) = viewModelScope.launch {
        settingsStore.setHfToken(token)
    }

    fun saveSystemPrompt(prompt: String) = viewModelScope.launch {
        settingsStore.setSystemPrompt(prompt.ifBlank { AppSettings.DEFAULT_SYSTEM_PROMPT })
    }

    fun resetSystemPrompt() = viewModelScope.launch {
        settingsStore.setSystemPrompt(AppSettings.DEFAULT_SYSTEM_PROMPT)
    }

    fun setTemperature(value: Float) = viewModelScope.launch { settingsStore.setTemperature(value) }
    fun setTopP(value: Float) = viewModelScope.launch { settingsStore.setTopP(value) }
    fun setMaxTokens(value: Int) = viewModelScope.launch { settingsStore.setMaxTokens(value) }
    fun setContextSize(value: Int) = viewModelScope.launch { settingsStore.setContextSize(value) }
    fun setThreads(value: Int) = viewModelScope.launch { settingsStore.setThreads(value) }
    fun setAutoCheckUpdates(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoCheckUpdates(enabled) }
    fun setAutoSpeakReplies(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoSpeakReplies(enabled) }
    fun setTtsEngine(engine: TtsEngine) = viewModelScope.launch { settingsStore.setTtsEngine(engine) }
    fun setGeminiTtsConfig(model: String, voice: String) = viewModelScope.launch {
        settingsStore.setGeminiTtsConfig(model, voice)
    }
    fun saveElevenLabsConfig(apiKey: String, voiceId: String) = viewModelScope.launch {
        settingsStore.setElevenLabsConfig(apiKey, voiceId)
    }
    fun setThemeMode(mode: String) = viewModelScope.launch { settingsStore.setThemeMode(mode) }
    fun selectTheme(id: String, isDark: Boolean) = viewModelScope.launch { settingsStore.setThemeSelection(id, isDark) }
    fun setChatFontScale(scale: Float) = viewModelScope.launch { settingsStore.setChatFontScale(scale) }
    fun setAgentModeEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setAgentModeEnabled(enabled) }
    fun setAutoApproveSafeTools(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoApproveSafeTools(enabled) }
    fun setRawPromptMode(enabled: Boolean) = viewModelScope.launch { settingsStore.setRawPromptMode(enabled) }
    fun setAgentWebFetchEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setAgentWebFetchEnabled(enabled) }
    fun setThemeQuickPanelEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setThemeQuickPanelEnabled(enabled) }
    fun setAgentAndroidAutomationEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setAgentAndroidAutomationEnabled(enabled) }
    fun setLiquidGlassUiEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setLiquidGlassUiEnabled(enabled) }

    fun openAndroidAccessibilitySettings() {
        AndroidAutomation.openAccessibilitySettings(app)
    }

    fun enableAutomationViaShell() = viewModelScope.launch {
        val mode = DeviceAccessMode.fromKey(settingsStore.settingsFlow.first().deviceAccessMode)
        AndroidAutomation.enableViaPrivilegedShell(app, mode)
            .onSuccess { _geminiFeedback.value = "Android Automation Accessibility enabled!" }
            .onFailure { _geminiFeedback.value = it.message ?: "Could not enable Accessibility via shell" }
    }

    val cliLog: StateFlow<String> = app.cliBridgeManager.cliLog
    val isCliBusy: StateFlow<Boolean> = app.cliBridgeManager.isBusy
    val pendingCliAuthPrompt: StateFlow<CliAuthPrompt?> = app.cliBridgeManager.pendingAuthPrompt
    val bridgeStatus: StateFlow<BridgeStatusInfo> = app.antiGemBridgeManager.status

    private val _bridgeAuthUrl = MutableStateFlow<String?>(null)
    val bridgeAuthUrl: StateFlow<String?> = _bridgeAuthUrl.asStateFlow()

    private val _bridgeOAuthPrompt = MutableStateFlow<BridgeOAuthResult?>(null)
    val bridgeOAuthPrompt: StateFlow<BridgeOAuthResult?> = _bridgeOAuthPrompt.asStateFlow()

    private val _openCodeOAuthOptions = MutableStateFlow<List<OpenCodeOAuthOption>>(emptyList())
    val openCodeOAuthOptions: StateFlow<List<OpenCodeOAuthOption>> = _openCodeOAuthOptions.asStateFlow()

    fun clearBridgeAuthUrl() {
        _bridgeAuthUrl.value = null
    }

    fun dismissBridgeOAuthPrompt() {
        _bridgeOAuthPrompt.value = null
    }

    fun dismissOpenCodeOAuthOptions() {
        _openCodeOAuthOptions.value = emptyList()
    }

    fun restartAntiGemBridge() = app.antiGemBridgeManager.restartBridge()

    fun refreshBridgeStatuses() = viewModelScope.launch {
        app.antiGemBridgeManager.refreshAllStatuses()
    }

    fun startAntiGravityBridgeLogin() = viewModelScope.launch {
        _geminiFeedback.value = "Starting AntiGravity OAuth via bridge…"
        app.antiGemBridgeManager.startAntiGravityOAuth()
            .onSuccess { res ->
                _bridgeAuthUrl.value = res.url
                _bridgeOAuthPrompt.value = res
                _geminiFeedback.value = "Opened AntiGravity Google Sign-In in browser."
            }
            .onFailure { err ->
                _geminiFeedback.value = err.message ?: "AntiGravity OAuth failed"
            }
    }

    fun startOpenCodeOAuthOption(option: OpenCodeOAuthOption) = viewModelScope.launch {
        _openCodeOAuthOptions.value = emptyList()
        _geminiFeedback.value = "Starting OpenCode OAuth (${option.integrationName})…"
        app.antiGemBridgeManager.startOpenCodeOAuth(option.integrationId, option.methodId)
            .onSuccess { res ->
                _bridgeAuthUrl.value = res.url
                _bridgeOAuthPrompt.value = res
                _geminiFeedback.value = "Opened ${option.integrationName} OAuth in browser."
            }
            .onFailure { err ->
                _geminiFeedback.value = err.message ?: "OpenCode OAuth failed"
            }
    }

    fun submitOpenCodeOAuthCode(code: String) = viewModelScope.launch {
        val prompt = _bridgeOAuthPrompt.value ?: return@launch
        val intId = prompt.integrationId ?: return@launch
        val attemptId = prompt.loginId ?: return@launch
        val input = code.trim()
        val result = if (input.startsWith("http://", true) || input.startsWith("https://", true)) {
            app.antiGemBridgeManager.forwardOpenCodeOAuthCallback(input)
        } else {
            app.antiGemBridgeManager.completeOpenCodeOAuth(intId, attemptId, input)
        }
        result
            .onSuccess {
                _bridgeOAuthPrompt.value = null
                _geminiFeedback.value = "OpenCode OAuth connected!"
            }
            .onFailure { err ->
                _geminiFeedback.value = err.message ?: "Failed to verify code"
            }
    }

    private val _activeAppIcon = MutableStateFlow(AppIconManager.currentIcon(app))
    val activeAppIcon: StateFlow<AppLauncherIcon> = _activeAppIcon.asStateFlow()

    fun selectAppIcon(icon: AppLauncherIcon) {
        AppIconManager.applyIcon(app, icon)
        _activeAppIcon.value = icon
        _geminiFeedback.value = "App logo updated to ${icon.label} (launcher may take a few seconds to refresh)"
    }

    fun dismissCliAuthPrompt() = app.cliBridgeManager.dismissAuthPrompt()

    fun runCliLoginAction(tool: CliToolKind, args: String) = viewModelScope.launch {
        when (tool) {
            CliToolKind.AGY -> startAntiGravityBridgeLogin()
            CliToolKind.CODEX -> {
                _geminiFeedback.value = "Starting Codex (ChatGPT) OAuth via bridge…"
                app.antiGemBridgeManager.startCodexOAuth()
                    .onSuccess { res ->
                        _bridgeAuthUrl.value = res.url
                        _bridgeOAuthPrompt.value = res
                        _geminiFeedback.value = "Opened ChatGPT OAuth for Codex."
                    }
                    .onFailure { err ->
                        _geminiFeedback.value = err.message ?: "Codex OAuth failed"
                    }
            }
            CliToolKind.OPENCODE -> {
                _geminiFeedback.value = "Loading OpenCode OAuth providers…"
                app.antiGemBridgeManager.listOpenCodeOAuthOptions()
                    .onSuccess { options ->
                        when {
                            options.isEmpty() -> _geminiFeedback.value = "No OpenCode OAuth providers found; configure API key below."
                            options.size == 1 -> startOpenCodeOAuthOption(options.first())
                            else -> _openCodeOAuthOptions.value = options
                        }
                    }
                    .onFailure { err ->
                        _geminiFeedback.value = err.message ?: "OpenCode bridge failed"
                    }
            }
            CliToolKind.CLAUDE -> {
                _geminiFeedback.value = "Starting Claude OAuth via bridge…"
                app.antiGemBridgeManager.startClaudeOAuth()
                    .onSuccess { res ->
                        _bridgeAuthUrl.value = res.url
                        _bridgeOAuthPrompt.value = res
                        _geminiFeedback.value = "Opened Claude OAuth in browser."
                    }
                    .onFailure { err ->
                        _geminiFeedback.value = err.message ?: "Claude OAuth failed"
                    }
            }
            else -> {
                val mode = DeviceAccessMode.fromKey(settingsStore.settingsFlow.first().deviceAccessMode)
                app.cliBridgeManager.runCliTool(tool, args, mode)
            }
        }
    }
    fun setDeviceAccessMode(mode: DeviceAccessMode) = viewModelScope.launch {
        settingsStore.setDeviceAccessMode(mode.key)
        _geminiFeedback.value = "Device Access mode: ${mode.label}"
    }
    fun setAgentDeviceShellEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsStore.setAgentDeviceShellEnabled(enabled)
    }

    fun refreshShizukuStatus() {
        ShizukuShell.refresh()
    }

    fun requestShizukuPermission() {
        val ok = ShizukuShell.requestPermission()
        if (!ok) {
            ShizukuShell.openShizukuApp(app)
            _geminiFeedback.value = "Open & start Shizuku service first."
        }
    }

    fun openShizukuApp() {
        ShizukuShell.openShizukuApp(app)
    }

    fun testRootAccess() = viewModelScope.launch {
        val state = RootShell.checkRootAccess()
        _geminiFeedback.value = "Root check: ${state.name}"
    }

    fun runTroubleshootDiagnostics() = viewModelScope.launch {
        _isDiagnosticsRunning.value = true
        val currentSettings = settingsStore.settingsFlow.first()
        val localCount = repository.localModels.first().size
        _troubleshootReport.value = TroubleshootManager.runDiagnostics(
            context = app,
            settings = currentSettings,
            modelsDir = app.downloadManager.modelsDir,
            localModelCount = localCount,
            linuxManager = app.linuxEnvironmentManager,
            okHttpClient = app.huggingFaceApi.okHttpClient
        )
        _lastCrashLog.value = CrashHandler.readLastCrashReport(app)
        _isDiagnosticsRunning.value = false
    }

    fun clearLastCrashLog() {
        CrashHandler.clearLastCrashReport(app)
        _lastCrashLog.value = null
        _geminiFeedback.value = "Crash log cleared"
    }

    fun upsertPromptTemplate(title: String, content: String) = viewModelScope.launch {
        if (title.isBlank() || content.isBlank()) return@launch
        settingsStore.upsertPromptTemplate(
            PromptTemplate(id = UUID.randomUUID().toString(), title = title.trim(), content = content)
        )
    }

    fun removePromptTemplate(id: String) = viewModelScope.launch {
        settingsStore.removePromptTemplate(id)
    }

    fun clearAllChats() = viewModelScope.launch {
        repository.clearAllConversations()
        _geminiFeedback.value = "All chat history cleared"
    }

    fun addGeminiKeyAndFetchModels(apiKey: String, launchWizardOnSuccess: Boolean = true) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _geminiLoading.value = true
            try {
                settingsStore.addGeminiApiKey(trimmed)
                val models = repository.refreshGeminiModels()
                if (models.isNotEmpty() && launchWizardOnSuccess) {
                    _showGeminiWizard.value = true
                }
                _geminiFeedback.value = if (models.isNotEmpty()) {
                    "Key saved & ${models.size} Gemini models loaded! Configure Text → Image → Voice below (your active engine won't force-lock)."
                } else {
                    "API key saved, no Gemini models returned."
                }
            } catch (t: Throwable) {
                _geminiFeedback.value = "Key saved, but model fetch failed: ${t.message}"
            } finally {
                _geminiLoading.value = false
            }
        }
    }

    fun completeGeminiWizard(
        textModel: String,
        imageModel: String,
        ttsModel: String,
        ttsVoice: String,
        activateGeminiNow: Boolean
    ) = viewModelScope.launch {
        if (textModel.isNotBlank()) settingsStore.setActiveGeminiModel(textModel)
        settingsStore.setGeminiImageModel(imageModel)
        settingsStore.setGeminiTtsConfig(ttsModel, ttsVoice)
        if (activateGeminiNow) {
            settingsStore.setActiveProvider(AiProvider.GEMINI)
        }
        _showGeminiWizard.value = false
        _geminiFeedback.value = if (activateGeminiNow) {
            "Gemini setup saved & active!"
        } else {
            "Gemini models saved (keeping current engine active)."
        }
    }

    fun removeGeminiKey(index: Int) = viewModelScope.launch { settingsStore.removeGeminiApiKey(index) }
    fun selectGeminiKey(index: Int) = viewModelScope.launch { settingsStore.setActiveGeminiKeyIndex(index) }
    fun selectGeminiModel(modelId: String) = viewModelScope.launch { repository.selectGeminiModel(modelId) }

    fun refreshGeminiModels() {
        viewModelScope.launch {
            _geminiLoading.value = true
            try {
                val models = repository.refreshGeminiModels()
                _geminiFeedback.value = "Refreshed ${models.size} Gemini models"
            } catch (t: Throwable) {
                _geminiFeedback.value = t.message ?: "Failed to load Gemini models"
            } finally {
                _geminiLoading.value = false
            }
        }
    }

    fun saveCodexAndFetchModels(apiKey: String, baseUrl: String, model: String) {
        viewModelScope.launch {
            _geminiLoading.value = true
            try {
                settingsStore.setCodexConfig(apiKey, baseUrl, model)
                val models = repository.refreshCodexModels()
                _geminiFeedback.value = if (models.isNotEmpty()) {
                    "Codex saved (${models.size} models discovered)"
                } else {
                    "Codex settings saved"
                }
            } catch (t: Throwable) {
                _geminiFeedback.value = "Codex saved, fetch notice: ${t.message}"
            } finally {
                _geminiLoading.value = false
            }
        }
    }

    fun saveClaudeAndFetchModels(apiKey: String, baseUrl: String, model: String) {
        viewModelScope.launch {
            _geminiLoading.value = true
            try {
                settingsStore.setClaudeConfig(apiKey, baseUrl, model)
                val models = repository.refreshClaudeModels()
                _geminiFeedback.value = if (models.isNotEmpty()) {
                    "Claude saved (${models.size} models discovered)"
                } else {
                    "Claude settings saved"
                }
            } catch (t: Throwable) {
                _geminiFeedback.value = "Claude saved, fetch notice: ${t.message}"
            } finally {
                _geminiLoading.value = false
            }
        }
    }

    fun saveOpenCodeAndFetchModels(apiKey: String, baseUrl: String, model: String) {
        viewModelScope.launch {
            _geminiLoading.value = true
            try {
                settingsStore.setOpenCodeConfig(apiKey, baseUrl, model)
                val models = repository.refreshOpenCodeModels()
                _geminiFeedback.value = if (models.isNotEmpty()) {
                    "OpenCode/DeepSeek saved (${models.size} models discovered)"
                } else {
                    "OpenCode/DeepSeek settings saved"
                }
            } catch (t: Throwable) {
                _geminiFeedback.value = "OpenCode saved, fetch notice: ${t.message}"
            } finally {
                _geminiLoading.value = false
            }
        }
    }

    /**
     * Adds or edits a user's OpenAI-compatible endpoint and fetches its model catalog.
     * Everything the endpoint returns is cached, so the chat model picker lists every model.
     */
    fun saveCustomProvider(id: String?, name: String, baseUrl: String, apiKey: String) {
        viewModelScope.launch {
            val providerId = id?.takeIf { it.isNotBlank() }
                ?: "custom_${UUID.randomUUID().toString().take(8)}"
            val existing = settingsStore.settingsFlow.first().customProviders.firstOrNull { it.id == providerId }
            val cleanName = name.trim().ifBlank { "Custom Provider" }
            val cleanUrl = baseUrl.trim().trimEnd('/')
            if (cleanUrl.isBlank()) {
                _geminiFeedback.value = "Add a Base URL (for example https://openrouter.ai/api/v1)."
                return@launch
            }
            settingsStore.upsertCustomProvider(
                CustomProviderConfig(
                    id = providerId,
                    name = cleanName,
                    baseUrl = cleanUrl,
                    apiKey = apiKey.trim(),
                    models = existing?.models.orEmpty()
                )
            )
            _geminiLoading.value = true
            try {
                val models = repository.refreshCustomModels(providerId)
                settingsStore.selectCustomModel(
                    providerId = providerId,
                    modelId = settingsStore.settingsFlow.first()
                        .customProviders.firstOrNull { it.id == providerId }
                        ?.models?.firstOrNull()?.id.orEmpty(),
                    activate = false
                )
                _geminiFeedback.value = if (models.isNotEmpty()) {
                    "$cleanName saved • ${models.size} models available in the picker"
                } else {
                    "$cleanName saved, but it returned no models. Check the Base URL."
                }
            } catch (t: Throwable) {
                _geminiFeedback.value = "$cleanName saved, model fetch notice: ${t.message}"
            } finally {
                _geminiLoading.value = false
            }
        }
    }

    fun deleteCustomProvider(id: String) = viewModelScope.launch {
        settingsStore.removeCustomProvider(id)
        _geminiFeedback.value = "Custom provider removed"
    }

    fun refreshCustomProviderModels(id: String) = viewModelScope.launch {
        _geminiLoading.value = true
        try {
            val models = repository.refreshCustomModels(id)
            _geminiFeedback.value = "${models.size} models loaded"
        } catch (t: Throwable) {
            _geminiFeedback.value = t.message ?: "Could not fetch models"
        } finally {
            _geminiLoading.value = false
        }
    }

    fun useCustomProvider(id: String) = viewModelScope.launch {
        val provider = settingsStore.settingsFlow.first().customProviders.firstOrNull { it.id == id } ?: return@launch
        val model = provider.models.firstOrNull()?.id.orEmpty()
        settingsStore.selectCustomModel(id, model, activate = true)
        _geminiFeedback.value = "Chatting with ${provider.name}"
    }

    fun saveUserProfile(name: String, handle: String, bio: String, avatarPath: String) = viewModelScope.launch {        settingsStore.setUserProfile(name, handle, bio, avatarPath)
        _geminiFeedback.value = "Profile saved"
    }

    fun importAvatarUri(uri: Uri, currentName: String, currentHandle: String, currentBio: String) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(app.filesDir, "profile").apply { mkdirs() }
                    val out = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(out).use { fos -> input.copyTo(fos) }
                    }
                    out.absolutePath
                }.getOrNull()
            }
            if (!savedPath.isNullOrBlank()) {
                settingsStore.setUserProfile(currentName, currentHandle, currentBio, savedPath)
                _geminiFeedback.value = "Profile photo updated"
            }
        }
    }

    fun saveGlobalContext(contextText: String) = viewModelScope.launch {
        settingsStore.setGlobalContext(contextText)
        _geminiFeedback.value = "Global instructions saved"
    }

    fun saveJarvisConfig(enabled: Boolean, wakePhrase: String, autoListen: Boolean, confirmTools: Boolean) =
        viewModelScope.launch {
            settingsStore.setJarvisConfig(enabled, wakePhrase, autoListen, confirmTools)
            _geminiFeedback.value = "Jarvis settings saved"
        }

    fun addMemory(title: String, content: String) = viewModelScope.launch {
        if (content.isBlank()) return@launch
        settingsStore.upsertMemory(
            AgentMemoryItem(
                id = UUID.randomUUID().toString(),
                title = title.trim().ifBlank { "Memory" },
                content = content.trim()
            )
        )
    }

    fun removeMemory(id: String) = viewModelScope.launch { settingsStore.removeMemory(id) }

    fun addCustomSlashCommand(command: String, description: String, template: String) = viewModelScope.launch {
        val cleanCmd = command.trim().trimStart('/').lowercase().replace(" ", "_")
        if (cleanCmd.isBlank() || template.isBlank()) return@launch
        settingsStore.upsertCustomSlashCommand(
            CustomSlashCommand(
                id = UUID.randomUUID().toString(),
                command = cleanCmd,
                description = description.trim().ifBlank { "Custom prompt" },
                template = template.trim()
            )
        )
    }

    fun removeCustomSlashCommand(id: String) = viewModelScope.launch { settingsStore.removeCustomSlashCommand(id) }

    fun upsertNote(id: String?, title: String, content: String) = viewModelScope.launch {
        if (title.isBlank() && content.isBlank()) return@launch
        settingsStore.upsertNote(
            UserNoteItem(
                id = id ?: UUID.randomUUID().toString(),
                title = title.trim().ifBlank { "Untitled Note" },
                content = content.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun removeNote(id: String) = viewModelScope.launch { settingsStore.removeNote(id) }
}
