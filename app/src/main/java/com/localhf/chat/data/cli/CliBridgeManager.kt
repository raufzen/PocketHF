package com.localhf.chat.data.cli

import com.localhf.chat.data.device.DeviceAccess
import com.localhf.chat.data.device.DeviceAccessMode
import com.localhf.chat.data.linux.LinuxEnvironmentManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CliToolKind(
    val id: String,
    val title: String,
    val binaryName: String,
    val installHint: String,
    val sampleCommand: String
) {
    AGY(
        id = "agy",
        title = "AntiGravity CLI (agy)",
        binaryName = "agy",
        installHint = "npm i -g @anthropic-ai/claude-code || npm i -g antigravity-cli",
        sampleCommand = "agy --version"
    ),
    OPENCODE(
        id = "opencode",
        title = "OpenCode CLI",
        binaryName = "opencode",
        installHint = "npm i -g opencode-ai",
        sampleCommand = "opencode --version"
    ),
    CLAUDE(
        id = "claude",
        title = "Claude Code CLI",
        binaryName = "claude",
        installHint = "npm i -g @anthropic-ai/claude-code",
        sampleCommand = "claude --version"
    ),
    CODEX(
        id = "codex",
        title = "OpenAI Codex CLI",
        binaryName = "codex",
        installHint = "npm i -g @openai/codex",
        sampleCommand = "codex --version"
    )
}

/**
 * Manages running AntiGravity (`agy`), OpenCode (`opencode`), Claude Code, and Codex CLI
 * inside PocketHF's Linux Workspace or opted-in Shizuku/Root shell.
 */
class CliBridgeManager(
    private val linuxManager: LinuxEnvironmentManager
) {
    private val _cliLog = MutableStateFlow("")
    val cliLog: StateFlow<String> = _cliLog.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _detectedBinaries = MutableStateFlow<Map<CliToolKind, Boolean>>(emptyMap())
    val detectedBinaries: StateFlow<Map<CliToolKind, Boolean>> = _detectedBinaries.asStateFlow()

    suspend fun detectInstalled(mode: DeviceAccessMode) {
        val result = mutableMapOf<CliToolKind, Boolean>()
        CliToolKind.entries.forEach { tool ->
            val cmd = "command -v ${tool.binaryName} >/dev/null 2>&1 && echo FOUND || echo MISSING"
            val out = runCommandRaw(mode, cmd)
            result[tool] = out.contains("FOUND")
        }
        _detectedBinaries.value = result
    }

    suspend fun runCliTool(tool: CliToolKind, args: String, mode: DeviceAccessMode) {
        val cleanArgs = args.trim()
        val hasBinary = runCommandRaw(mode, "command -v ${tool.binaryName} >/dev/null 2>&1 && echo FOUND").contains("FOUND")
        if (!hasBinary) {
            if (mode == DeviceAccessMode.SANDBOX && !linuxManager.isRootfsInstalled()) {
                _cliLog.value += "\n[${tool.binaryName}] Linux Rootfs not installed. Open Workspace → Linux to install Rootfs, or use API keys below.\n"
                return
            }
            _cliLog.value += "\n[${tool.binaryName}] Not found in PATH — installing automatically…\n"
            installCliTool(tool, mode)
        }
        val fullCmd = if (cleanArgs.isEmpty()) tool.sampleCommand else "${tool.binaryName} $cleanArgs"
        executeLogged(mode, fullCmd)
    }

    suspend fun installCliTool(tool: CliToolKind, mode: DeviceAccessMode) {
        executeLogged(mode, tool.installHint)
        detectInstalled(mode)
    }

    fun clearLog() {
        _cliLog.value = ""
    }

    private suspend fun executeLogged(mode: DeviceAccessMode, command: String) {
        _isBusy.value = true
        _cliLog.value += "\n[${mode.label}] $ $command\n"
        val out = runCommandRaw(mode, command)
        _cliLog.value += "${out.ifBlank { "(no output)" }}\n"
        _isBusy.value = false
    }

    private suspend fun runCommandRaw(mode: DeviceAccessMode, command: String): String {
        return if (mode == DeviceAccessMode.SANDBOX) {
            val res = linuxManager.runShellCommand(command)
            res.output
        } else {
            val res = DeviceAccess.runDeviceShell(mode, command, timeoutSeconds = 60)
            res.output
        }
    }
}
