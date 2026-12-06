package com.localhf.chat.ui.settings

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localhf.chat.PocketHfApp
import com.localhf.chat.data.local.AppSettings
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
}
