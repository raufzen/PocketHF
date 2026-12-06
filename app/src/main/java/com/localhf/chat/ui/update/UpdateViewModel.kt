package com.localhf.chat.ui.update

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localhf.chat.PocketHfApp
import com.localhf.chat.data.update.AvailableUpdate
import com.localhf.chat.data.update.UpdateDownloadState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class Available(val update: AvailableUpdate) : UpdateUiState
    data class Downloading(
        val update: AvailableUpdate,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateUiState
    data class NeedsInstallPermission(
        val update: AvailableUpdate,
        val apkFile: File
    ) : UpdateUiState
    data class Error(
        val update: AvailableUpdate?,
        val message: String
    ) : UpdateUiState
}

class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val app = PocketHfApp.from(application)
    private val updater = app.appUpdater
    private val settingsStore = app.settingsDataStore

    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var checkStartedOnLaunch = false
    private var downloadJob: Job? = null

    fun checkOnStartupIfEnabled() {
        if (checkStartedOnLaunch) return
        checkStartedOnLaunch = true
        viewModelScope.launch {
            if (settingsStore.settingsFlow.first().autoCheckUpdates) {
                checkForUpdates(silentIfUpToDate = true)
            }
        }
    }

    fun checkForUpdates(silentIfUpToDate: Boolean = false) {
        if (_uiState.value is UpdateUiState.Checking || _uiState.value is UpdateUiState.Downloading) return
        viewModelScope.launch {
            if (!silentIfUpToDate) {
                _uiState.value = UpdateUiState.Checking
            }
            try {
                val update = updater.checkForUpdate()
                if (update != null) {
                    _uiState.value = UpdateUiState.Available(update)
                } else {
                    _uiState.value = UpdateUiState.Idle
                    if (!silentIfUpToDate) {
                        _statusBanner.value = "You're already on the latest version!"
                    }
                }
            } catch (t: Throwable) {
                _uiState.value = UpdateUiState.Idle
                if (!silentIfUpToDate) {
                    _statusBanner.value = t.message ?: "Could not check GitHub for updates"
                }
            }
        }
    }

    fun updateNow(update: AvailableUpdate) {
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _uiState.value = UpdateUiState.Downloading(update, 0L, update.apkSizeBytes)
            updater.downloadUpdateApk(update).collect { event ->
                when (event) {
                    is UpdateDownloadState.Progress -> {
                        _uiState.value = UpdateUiState.Downloading(
                            update = update,
                            downloadedBytes = event.downloadedBytes,
                            totalBytes = event.totalBytes
                        )
                    }
                    is UpdateDownloadState.ReadyToInstall -> {
                        if (updater.canRequestPackageInstalls()) {
                            _uiState.value = UpdateUiState.Idle
                            updater.installApk(event.apkFile)
                        } else {
                            _uiState.value = UpdateUiState.NeedsInstallPermission(update, event.apkFile)
                        }
                    }
                    is UpdateDownloadState.Error -> {
                        _uiState.value = UpdateUiState.Error(update, event.message)
                    }
                }
            }
        }
    }

    fun openInstallPermissionSettings() {
        updater.launchInstallUnknownAppsSettings()
    }

    fun retryInstallAfterPermission() {
        val state = _uiState.value as? UpdateUiState.NeedsInstallPermission ?: return
        if (updater.canRequestPackageInstalls()) {
            _uiState.value = UpdateUiState.Idle
            updater.installApk(state.apkFile)
        } else {
            _statusBanner.value = "Please allow 'Install unknown apps' for PocketHF first."
        }
    }

    fun updateLater() {
        downloadJob?.cancel()
        _uiState.value = UpdateUiState.Idle
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}
