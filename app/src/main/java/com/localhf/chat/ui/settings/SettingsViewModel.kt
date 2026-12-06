package com.localhf.chat.ui.settings

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localhf.chat.PocketHfApp
import com.localhf.chat.data.local.AgentMemoryItem
import com.localhf.chat.data.local.AiProvider
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.local.CustomSlashCommand
import com.localhf.chat.data.local.TtsEngine
import com.localhf.chat.data.local.UserNoteItem
import com.localhf.chat.data.remote.GeminiModelInfo
import com.localhf.chat.data.remote.RemoteModelOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = PocketHfApp.from(application)
    private val appContext = application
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

    val totalRamBytes: Long by lazy {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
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

    fun saveUserProfile(name: String, handle: String, bio: String, avatarPath: String) = viewModelScope.launch {
        settingsStore.setUserProfile(name, handle, bio, avatarPath)
        _geminiFeedback.value = "Profile saved"
    }

    fun importAvatarUri(uri: Uri, currentName: String, currentHandle: String, currentBio: String) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(appContext.filesDir, "profile").apply { mkdirs() }
                    val out = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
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
