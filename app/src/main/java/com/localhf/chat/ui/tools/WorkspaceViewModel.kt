package com.localhf.chat.ui.tools

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localhf.chat.PocketHfApp
import com.localhf.chat.data.linux.LinuxInstallState
import com.localhf.chat.data.linux.RootfsMirror
import com.localhf.chat.data.linux.WorkspaceFileEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class WorkspaceViewModel(application: Application) : AndroidViewModel(application) {
    private val app = PocketHfApp.from(application)
    private val linuxManager = app.linuxEnvironmentManager
    private val settingsStore = app.settingsDataStore

    val installState: StateFlow<LinuxInstallState> = linuxManager.installState
    val installLogs: StateFlow<List<String>> = linuxManager.installLogs
    val terminalOutput: StateFlow<String> = linuxManager.terminalOutput
    val isCommandRunning: StateFlow<Boolean> = linuxManager.isCommandRunning

    private val _currentDir = MutableStateFlow(linuxManager.projectsDir)
    val currentDir: StateFlow<File> = _currentDir.asStateFlow()

    private val _files = MutableStateFlow<List<WorkspaceFileEntry>>(emptyList())
    val files: StateFlow<List<WorkspaceFileEntry>> = _files.asStateFlow()

    private val _commandHistory = MutableStateFlow<List<String>>(emptyList())
    val commandHistory: StateFlow<List<String>> = _commandHistory.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    val rootProjectsDir: File get() = linuxManager.projectsDir
    val rootHomeDir: File get() = linuxManager.homeDir

    init {
        refreshFiles()
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun runCommand(cmd: String) {
        val clean = cmd.trim()
        if (clean.isEmpty()) return
        _commandHistory.value = (_commandHistory.value + clean).distinct().takeLast(20)
        viewModelScope.launch {
            linuxManager.runShellCommand(clean, workDir = _currentDir.value)
            refreshFiles()
        }
    }

    fun stopCommand() = linuxManager.stopRunningCommand()
    fun clearTerminal() = linuxManager.clearTerminal()

    fun installMirror(mirror: RootfsMirror) {
        viewModelScope.launch { settingsStore.setLinuxMirror(mirror.name) }
        linuxManager.installFromUrl(mirror.url, mirror.label)
    }

    fun installCustomUrl(url: String) {
        if (url.isBlank()) return
        linuxManager.installFromUrl(url.trim(), "Custom URL")
    }

    fun installLocalUri(uri: Uri) = linuxManager.installFromLocalUri(uri)
    fun cancelLinuxInstall() = linuxManager.cancelInstall()
    fun removeLinuxRootfs() = linuxManager.clearRootfs()

    fun refreshFiles() {
        _files.value = linuxManager.listWorkspaceFiles(_currentDir.value)
    }

    fun navigateTo(dir: File) {
        _currentDir.value = dir
        refreshFiles()
    }

    fun navigateUp() {
        val parent = _currentDir.value.parentFile ?: return
        if (parent.canonicalPath.startsWith(linuxManager.homeDir.canonicalPath) ||
            parent.canonicalPath.startsWith(linuxManager.linuxDir.canonicalPath)
        ) {
            _currentDir.value = parent
            refreshFiles()
        }
    }

    fun readFileText(path: String): String =
        runCatching { linuxManager.readWorkspaceFile(path) }.getOrElse { "Error: ${it.message}" }

    fun writeFileText(path: String, content: String) {
        runCatching {
            linuxManager.writeWorkspaceFile(path, content)
            refreshFiles()
            _feedback.value = "Saved ${File(path).name}"
        }.onFailure {
            _feedback.value = "Failed to save: ${it.message}"
        }
    }

    fun createNewFile(name: String, initialContent: String = "") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        runCatching {
            val target = File(_currentDir.value, clean)
            linuxManager.writeWorkspaceFile(target.absolutePath, initialContent)
            refreshFiles()
            _feedback.value = "Created $clean"
        }.onFailure {
            _feedback.value = "Failed to create file: ${it.message}"
        }
    }

    fun createNewFolder(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        runCatching {
            linuxManager.createWorkspaceDirectory(_currentDir.value, clean)
            refreshFiles()
            _feedback.value = "Created folder $clean"
        }.onFailure {
            _feedback.value = "Failed to create folder: ${it.message}"
        }
    }

    fun deleteEntry(path: String) {
        runCatching {
            linuxManager.deleteWorkspaceEntry(path)
            refreshFiles()
            _feedback.value = "Deleted ${File(path).name}"
        }.onFailure {
            _feedback.value = "Failed to delete: ${it.message}"
        }
    }
}
