package com.localhf.chat.ui.settings

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localhf.chat.PocketHfApp
import com.localhf.chat.data.local.AiProvider
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.local.TtsEngine
import com.localhf.chat.data.remote.GeminiModelInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PocketHfApp
    private val settingsStore = app.settingsDataStore
    private val repository = app.chatRepository

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val geminiModels: StateFlow<List<GeminiModelInfo>> = repository.geminiModels

    private val _geminiLoading = MutableStateFlow(false)
    val geminiLoading: StateFlow<Boolean> = _geminiLoading.asStateFlow()

    private val _geminiFeedback = MutableStateFlow<String?>(null)
    val geminiFeedback: StateFlow<String?> = _geminiFeedback.asStateFlow()

    private val _nativeInfo = MutableStateFlow("Loading engine info…")
    val nativeInfo: StateFlow<String> = _nativeInfo.asStateFlow()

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

    fun saveHfToken(token: String) = viewModelScope.launch {
        settingsStore.setHfToken(token)
    }

    fun saveSystemPrompt(prompt: String) = viewModelScope.launch {
        settingsStore.setSystemPrompt(prompt.ifBlank { AppSettings.DEFAULT_SYSTEM_PROMPT })
    }

    fun resetSystemPrompt() = viewModelScope.launch {
        settingsStore.setSystemPrompt(AppSettings.DEFAULT_SYSTEM_PROMPT)
    }

    fun setTemperature(value: Float) = viewModelScope.launch {
        settingsStore.setTemperature(value)
    }

    fun setTopP(value: Float) = viewModelScope.launch {
        settingsStore.setTopP(value)
    }

    fun setMaxTokens(value: Int) = viewModelScope.launch {
        settingsStore.setMaxTokens(value)
    }

    fun setContextSize(value: Int) = viewModelScope.launch {
        settingsStore.setContextSize(value)
    }

    fun setThreads(value: Int) = viewModelScope.launch {
        settingsStore.setThreads(value)
    }

    fun setAutoCheckUpdates(enabled: Boolean) = viewModelScope.launch {
        settingsStore.setAutoCheckUpdates(enabled)
    }

    fun setAutoSpeakReplies(enabled: Boolean) = viewModelScope.launch {
        settingsStore.setAutoSpeakReplies(enabled)
    }

    fun setTtsEngine(engine: TtsEngine) = viewModelScope.launch {
        settingsStore.setTtsEngine(engine)
    }

    fun setGeminiTtsConfig(model: String, voice: String) = viewModelScope.launch {
        settingsStore.setGeminiTtsConfig(model, voice)
    }

    fun saveElevenLabsConfig(apiKey: String, voiceId: String) = viewModelScope.launch {
        settingsStore.setElevenLabsConfig(apiKey, voiceId)
    }

    fun setThemeMode(mode: String) = viewModelScope.launch {
        settingsStore.setThemeMode(mode)
    }

    fun selectTheme(id: String, isDark: Boolean) = viewModelScope.launch {
        settingsStore.setThemeSelection(id, isDark)
    }

    fun setChatFontScale(scale: Float) = viewModelScope.launch {
        settingsStore.setChatFontScale(scale)
    }

    fun clearAllChats() = viewModelScope.launch {
        repository.clearAllConversations()
        _geminiFeedback.value = "All chat history cleared"
    }

    fun addGeminiKeyAndFetchModels(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _geminiLoading.value = true
            try {
                settingsStore.addGeminiApiKey(trimmed)
                val models = repository.refreshGeminiModels()
                settingsStore.setActiveProvider(AiProvider.GEMINI)
                _geminiFeedback.value = if (models.isNotEmpty()) {
                    "Loaded ${models.size} Gemini models! Switched active provider to Gemini."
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

    fun removeGeminiKey(index: Int) = viewModelScope.launch {
        settingsStore.removeGeminiApiKey(index)
    }

    fun selectGeminiKey(index: Int) = viewModelScope.launch {
        settingsStore.setActiveGeminiKeyIndex(index)
    }

    fun selectGeminiModel(modelId: String) = viewModelScope.launch {
        repository.selectGeminiModel(modelId)
    }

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
}
