package com.localhf.chat.ui.tools

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localhf.chat.PocketHfApp
import com.localhf.chat.data.cli.CliToolKind
import com.localhf.chat.data.device.DeviceAccess
import com.localhf.chat.data.device.DeviceAccessMode
import com.localhf.chat.data.device.RootShell
import com.localhf.chat.data.device.ShizukuShell
import com.localhf.chat.data.github.GitHubRepoInfo
import com.localhf.chat.data.github.GitHubUserProfile
import com.localhf.chat.data.linux.LinuxInstallState
import com.localhf.chat.data.linux.RootfsMirror
import com.localhf.chat.data.linux.WorkspaceFileEntry
import com.localhf.chat.data.security.PrivateVaultEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

class WorkspaceViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PocketHfApp
    private val linuxManager = app.linuxEnvironmentManager
    private val settingsStore = app.settingsDataStore
    private val privateSpace = app.privateSpaceManager
    private val gitHubManager = app.gitHubManager
    private val cliBridge = app.cliBridgeManager

    val cliLog: StateFlow<String> = cliBridge.cliLog
    val isCliBusy: StateFlow<Boolean> = cliBridge.isBusy
    val detectedCliBinaries: StateFlow<Map<CliToolKind, Boolean>> = cliBridge.detectedBinaries

    val installState: StateFlow<LinuxInstallState> = linuxManager.installState
    val installLogs: StateFlow<List<String>> = linuxManager.installLogs
    val terminalOutput: StateFlow<String> = linuxManager.terminalOutput
    val isCommandRunning: StateFlow<Boolean> = linuxManager.isCommandRunning

    val shizukuStatus: StateFlow<ShizukuShell.Status> = ShizukuShell.status
    val rootStatus: StateFlow<RootShell.Status> = RootShell.status
    val vaultConfigured: StateFlow<Boolean> = privateSpace.isConfigured
    val vaultUnlocked: StateFlow<Boolean> = privateSpace.isUnlocked
    val vaultEntries: StateFlow<List<PrivateVaultEntry>> = privateSpace.entries

    private val _terminalMode = MutableStateFlow(DeviceAccessMode.SANDBOX)
    val terminalMode: StateFlow<DeviceAccessMode> = _terminalMode.asStateFlow()

    private val _deviceTerminalLog = MutableStateFlow("")
    val deviceTerminalLog: StateFlow<String> = _deviceTerminalLog.asStateFlow()

    private val _isDeviceCmdRunning = MutableStateFlow(false)
    val isDeviceCmdRunning: StateFlow<Boolean> = _isDeviceCmdRunning.asStateFlow()

    private val _inspectedRepo = MutableStateFlow<GitHubRepoInfo?>(null)
    val inspectedRepo: StateFlow<GitHubRepoInfo?> = _inspectedRepo.asStateFlow()

    private val _gitHubProfile = MutableStateFlow<GitHubUserProfile?>(null)
    val gitHubProfile: StateFlow<GitHubUserProfile?> = _gitHubProfile.asStateFlow()

    private val _userRepos = MutableStateFlow<List<GitHubRepoInfo>>(emptyList())
    val userRepos: StateFlow<List<GitHubRepoInfo>> = _userRepos.asStateFlow()

    private val _isGitHubBusy = MutableStateFlow(false)
    val isGitHubBusy: StateFlow<Boolean> = _isGitHubBusy.asStateFlow()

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

    fun setTerminalMode(mode: DeviceAccessMode) {
        _terminalMode.value = mode
        if (mode == DeviceAccessMode.SHIZUKU) ShizukuShell.refresh()
    }

    fun requestShizukuGrant() {
        val requested = ShizukuShell.requestPermission()
        if (!requested) {
            ShizukuShell.openShizukuApp(app)
            _feedback.value = "Start Shizuku first, then tap Grant."
        }
    }

    fun checkRootAccess() {
        viewModelScope.launch {
            val res = RootShell.checkRootAccess()
            _feedback.value = "Root status: ${res.name}"
        }
    }

    fun runCommand(cmd: String) {
        val clean = cmd.trim()
        if (clean.isEmpty()) return
        _commandHistory.value = (_commandHistory.value + clean).distinct().takeLast(20)
        val mode = _terminalMode.value
        if (mode == DeviceAccessMode.SANDBOX) {
            viewModelScope.launch {
                linuxManager.runShellCommand(clean, workDir = _currentDir.value)
                refreshFiles()
            }
        } else {
            viewModelScope.launch {
                _isDeviceCmdRunning.value = true
                _deviceTerminalLog.value += "\n[${mode.label}] $ $clean\n"
                val res = DeviceAccess.runDeviceShell(mode, clean)
                _deviceTerminalLog.value += "${res.output.ifBlank { "(no output)" }}\n[exit ${res.exitCode}]\n"
                _isDeviceCmdRunning.value = false
            }
        }
    }

    fun stopCommand() = linuxManager.stopRunningCommand()
    fun clearTerminal() {
        linuxManager.clearTerminal()
        _deviceTerminalLog.value = ""
    }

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

    // ---- Private Space Vault ----

    fun createVault(pin: String) {
        if (pin.length < 4) {
            _feedback.value = "Choose a PIN with at least 4 characters."
            return
        }
        val ok = privateSpace.createVault(pin)
        _feedback.value = if (ok) "Private Space created & unlocked" else "Could not initialize Private Space"
    }

    fun unlockVault(pin: String) {
        val ok = privateSpace.unlock(pin)
        _feedback.value = if (ok) "Private Space unlocked" else "Incorrect PIN"
    }

    fun lockVault() {
        privateSpace.lock()
        _feedback.value = "Private Space locked"
    }

    fun saveVaultEntry(title: String, content: String, category: String) {
        privateSpace.upsertEntry(title, content, category)
        _feedback.value = "Saved encrypted secret"
    }

    fun deleteVaultEntry(id: String) {
        privateSpace.deleteEntry(id)
        _feedback.value = "Removed from Private Space"
    }

    fun wipeVault() {
        privateSpace.wipeVault()
        _feedback.value = "Private Space erased"
    }

    // ---- GitHub Inspector & Zipball Cloner ----

    fun saveGitHubToken(token: String) = viewModelScope.launch {
        settingsStore.setGitHubToken(token)
        _feedback.value = if (token.isBlank()) "GitHub token cleared" else "GitHub token saved"
    }

    fun inspectGitHubRepo(input: String) = viewModelScope.launch {
        if (input.isBlank()) return@launch
        _isGitHubBusy.value = true
        runCatching {
            val token = settingsStore.settingsFlow.first().gitHubToken
            gitHubManager.inspectRepo(input, token)
        }.onSuccess { info ->
            _inspectedRepo.value = info
        }.onFailure { err ->
            _feedback.value = err.message ?: "Could not inspect repo"
        }
        _isGitHubBusy.value = false
    }

    fun loadMyGitHubRepos() = viewModelScope.launch {
        _isGitHubBusy.value = true
        runCatching {
            val token = settingsStore.settingsFlow.first().gitHubToken
            require(token.isNotBlank()) { "Add a GitHub Personal Access Token first." }
            _gitHubProfile.value = gitHubManager.fetchUserProfile(token)
            gitHubManager.fetchUserRepos(token)
        }.onSuccess { repos ->
            _userRepos.value = repos
            _feedback.value = "Connected GitHub profile @${_gitHubProfile.value?.login.orEmpty()}"
        }.onFailure { err ->
            _feedback.value = err.message ?: "Could not load GitHub profile/repos"
        }
        _isGitHubBusy.value = false
    }

    fun disconnectGitHubProfile() = viewModelScope.launch {
        settingsStore.setGitHubToken("")
        _gitHubProfile.value = null
        _userRepos.value = emptyList()
        _feedback.value = "GitHub profile disconnected"
    }

    // ---- AntiGravity (agy) & OpenCode CLI Runners ----

    fun detectCliTools() = viewModelScope.launch {
        cliBridge.detectInstalled(_terminalMode.value)
    }

    fun runCliTool(tool: CliToolKind, args: String) = viewModelScope.launch {
        cliBridge.runCliTool(tool, args, _terminalMode.value)
    }

    fun installCliTool(tool: CliToolKind) = viewModelScope.launch {
        cliBridge.installCliTool(tool, _terminalMode.value)
    }

    fun clearCliLog() = cliBridge.clearLog()

    fun cloneRepoToWorkspace(input: String, branch: String? = null) = viewModelScope.launch {
        if (input.isBlank()) return@launch
        _isGitHubBusy.value = true
        runCatching {
            val token = settingsStore.settingsFlow.first().gitHubToken
            gitHubManager.downloadRepoToWorkspace(
                repoInput = input,
                branch = branch,
                destinationParent = linuxManager.projectsDir,
                token = token
            )
        }.onSuccess { res ->
            refreshFiles()
            _feedback.value = "Cloned ${res.repoFullName} (${res.fileCount} files) into ${res.targetDir.name}/"
        }.onFailure { err ->
            _feedback.value = err.message ?: "Clone failed"
        }
        _isGitHubBusy.value = false
    }
}
