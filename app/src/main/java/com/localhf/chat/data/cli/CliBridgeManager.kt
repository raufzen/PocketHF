package com.localhf.chat.data.cli

import com.localhf.chat.data.device.DeviceAccessMode
import com.localhf.chat.data.linux.LinuxEnvironmentManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CliToolKind(
    val id: String,
    val title: String,
    val binaryName: String,
    val installCommand: String,
    val sampleCommand: String
) {
    CODEX(
        id = "codex",
        title = "OpenAI Codex CLI",
        binaryName = "codex",
        installCommand = "mkdir -p \"\$HOME/.local/bin\" && (CODEX_NON_INTERACTIVE=1 CODEX_INSTALL_DIR=\"\$HOME/.local/bin\" sh -c \"\$(curl -fsSL https://chatgpt.com/codex/install.sh)\" || npm install -g @openai/codex)",
        sampleCommand = "codex --version"
    ),
    OPENCODE(
        id = "opencode",
        title = "OpenCode CLI",
        binaryName = "opencode",
        installCommand = "mkdir -p \"\$HOME/.opencode/bin\" \"\$HOME/.local/bin\" && (curl -fsSL https://opencode.ai/install | bash || npm install -g opencode-ai)",
        sampleCommand = "opencode --version"
    ),
    CLAUDE(
        id = "claude",
        title = "Claude Code CLI",
        binaryName = "claude",
        installCommand = "mkdir -p \"\$HOME/.local/bin\" && (curl -fsSL https://claude.ai/install.sh | bash || npm install -g @anthropic-ai/claude-code)",
        sampleCommand = "claude --version"
    ),
    GH(
        id = "gh",
        title = "GitHub CLI (gh)",
        binaryName = "gh",
        installCommand = "apt-get update && apt-get install -y gh || pkg install -y gh",
        sampleCommand = "gh --version"
    ),
    AGY(
        id = "agy",
        title = "AntiGravity CLI (agy)",
        binaryName = "agy",
        installCommand = "command -v agy",
        sampleCommand = "agy --version"
    )
}

data class CliAuthPrompt(
    val tool: CliToolKind,
    val authUrl: String,
    val userCode: String?
)

/**
 * Installs and runs CLI harnesses (`codex`, `opencode`, `claude`, `gh`, `agy`) inside PocketHF's
 * Linux rootfs (never `/system/bin/sh`), and parses OAuth device-code URLs & codes for 1-tap login.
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

    private val _pendingAuthPrompt = MutableStateFlow<CliAuthPrompt?>(null)
    val pendingAuthPrompt: StateFlow<CliAuthPrompt?> = _pendingAuthPrompt.asStateFlow()

    private val urlRegex = Regex("https://\\S+")
    private val codeRegex = Regex("\\b([A-Z0-9]{4,5}-[A-Z0-9]{4,5})\\b")

    fun dismissAuthPrompt() {
        _pendingAuthPrompt.value = null
    }

    suspend fun detectInstalled(@Suppress("UNUSED_PARAMETER") mode: DeviceAccessMode = DeviceAccessMode.SANDBOX) {
        if (!linuxManager.isRootfsInstalled()) {
            _detectedBinaries.value = emptyMap()
            return
        }
        val result = mutableMapOf<CliToolKind, Boolean>()
        CliToolKind.entries.forEach { tool ->
            val cmd = "export PATH=\"\$HOME/.opencode/bin:\$HOME/.local/bin:\$PATH\"; command -v ${tool.binaryName} >/dev/null 2>&1 && echo FOUND || echo MISSING"
            val out = linuxManager.runShellCommand(cmd, timeoutSeconds = 15L, appendToConsole = false).output
            result[tool] = out.contains("FOUND")
        }
        _detectedBinaries.value = result
    }

    suspend fun runCliTool(
        tool: CliToolKind,
        args: String,
        @Suppress("UNUSED_PARAMETER") mode: DeviceAccessMode = DeviceAccessMode.SANDBOX
    ) {
        if (!linuxManager.isRootfsInstalled()) {
            _cliLog.value += "\n[${tool.binaryName}] Linux Rootfs is not installed yet. Open Workspace → Linux and install Rootfs first.\n"
            return
        }

        val cleanArgs = args.trim()
        val pathPrefix = "export PATH=\"\$HOME/.opencode/bin:\$HOME/.local/bin:\$HOME/.npm-global/bin:\$PATH\"; "
        val hasBinary = linuxManager.runShellCommand(
            "${pathPrefix}command -v ${tool.binaryName} >/dev/null 2>&1 && echo FOUND",
            timeoutSeconds = 15L,
            appendToConsole = false
        ).output.contains("FOUND")

        if (!hasBinary) {
            if (tool == CliToolKind.AGY) {
                _cliLog.value += "\n[agy] AntiGravity CLI binary is not bundled in this rootfs. Use Google / Gemini OAuth Setup in Settings → Google AI Studio, or connect an AntiGravity Hub endpoint.\n"
                return
            }
            _cliLog.value += "\n[${tool.binaryName}] Not found in Linux rootfs — installing automatically…\n"
            installCliTool(tool)
        }

        val fullCmd = if (cleanArgs.isEmpty()) tool.sampleCommand else "${tool.binaryName} $cleanArgs"
        executeLogged(pathPrefix + fullCmd, tool)
    }

    suspend fun installCliTool(
        tool: CliToolKind,
        @Suppress("UNUSED_PARAMETER") mode: DeviceAccessMode = DeviceAccessMode.SANDBOX
    ) {
        if (!linuxManager.isRootfsInstalled()) {
            _cliLog.value += "\n[${tool.binaryName}] Install Linux Rootfs in Workspace → Linux first.\n"
            return
        }
        if (tool == CliToolKind.AGY) {
            _cliLog.value += "\n[agy] AntiGravity uses Google / Gemini OAuth in PocketHF (Settings → Google AI Studio).\n"
            return
        }
        val pathPrefix = "export PATH=\"\$HOME/.opencode/bin:\$HOME/.local/bin:\$HOME/.npm-global/bin:\$PATH\"; "
        executeLogged(pathPrefix + tool.installCommand, tool, timeoutSeconds = 300L)
        detectInstalled()
    }

    fun clearLog() {
        _cliLog.value = ""
    }

    private suspend fun executeLogged(command: String, tool: CliToolKind, timeoutSeconds: Long = 180L) {
        _isBusy.value = true
        _cliLog.value += "\n[Linux Rootfs] $ $command\n"
        val res = linuxManager.runShellCommand(
            command = command,
            timeoutSeconds = timeoutSeconds,
            appendToConsole = true
        )
        val out = res.output.ifBlank { "(exit ${res.exitCode})" }
        _cliLog.value += "$out\n"

        val foundUrl = urlRegex.find(out)?.value?.trimEnd('.', ',', ')')
        val foundCode = codeRegex.find(out)?.groupValues?.getOrNull(1)
        if (foundUrl != null) {
            _pendingAuthPrompt.value = CliAuthPrompt(
                tool = tool,
                authUrl = foundUrl,
                userCode = foundCode
            )
        }
        _isBusy.value = false
    }
}
