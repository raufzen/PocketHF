package com.localhf.chat.data.agent

import com.localhf.chat.data.linux.LinuxEnvironmentManager
import com.localhf.chat.data.local.AgentMemoryItem
import com.localhf.chat.data.local.SettingsDataStore
import com.localhf.chat.data.local.UserNoteItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.UUID

data class ParsedToolCall(
    val name: String,
    val argsJson: String
)

data class PendingToolApproval(
    val id: String,
    val toolName: String,
    val summary: String,
    val details: String
)

class AgentToolExecutor(
    private val linuxManager: LinuxEnvironmentManager,
    private val settingsDataStore: SettingsDataStore
) {
    private val _pendingApproval = MutableStateFlow<PendingToolApproval?>(null)
    val pendingApproval: StateFlow<PendingToolApproval?> = _pendingApproval.asStateFlow()

    @Volatile
    private var approvalDeferred: CompletableDeferred<Boolean>? = null

    @Volatile
    private var allowAllThisSession = false

    fun buildAgentToolsInstruction(): String = """
        |
        |[AGENT MODE TOOLS]
        |You have access to the user's on-device PocketHF Workspace (${linuxManager.projectsDir.absolutePath}).
        |To call a tool, output ONLY a single tool tag on its own line in this exact format and stop so the host can execute it:
        |[[TOOL:list_files|{"path":"."}]]
        |[[TOOL:read_file|{"path":"notes.txt"}]]
        |[[TOOL:write_file|{"path":"hello.py","content":"print('hi')"}]]
        |[[TOOL:run_shell|{"command":"ls -la"}]]
        |[[TOOL:save_memory|{"title":"User preference","content":"Prefers concise Kotlin"}]]
        |[[TOOL:save_note|{"title":"Todo","content":"Review PR"}]]
        |Only call a tool when genuinely helpful. Never fabricate tool results.
    """.trimMargin()

    fun parseToolCall(text: String): ParsedToolCall? = parseToolTag(text)

    companion object {
        fun parseToolTag(text: String): ParsedToolCall? {
            val start = text.indexOf("[[TOOL:")
            if (start == -1) return null
            val end = text.indexOf("]]", start)
            if (end == -1) return null
            val inner = text.substring(start + 7, end)
            val sep = inner.indexOf('|')
            if (sep == -1) return null
            val name = inner.substring(0, sep).trim()
            val args = inner.substring(sep + 1).trim()
            return ParsedToolCall(name = name, argsJson = args)
        }
    }

    fun resolveApproval(approved: Boolean, allowAlwaysForSession: Boolean = false) {
        if (approved && allowAlwaysForSession) {
            allowAllThisSession = true
        }
        _pendingApproval.value = null
        approvalDeferred?.complete(approved)
        approvalDeferred = null
    }

    fun resetSessionApprovals() {
        allowAllThisSession = false
        _pendingApproval.value = null
        approvalDeferred?.complete(false)
        approvalDeferred = null
    }

    suspend fun executeTool(call: ParsedToolCall, autoApproveSafe: Boolean): String {
        val args = runCatching { JSONObject(call.argsJson) }.getOrElse { JSONObject() }
        val isSafeRead = call.name in setOf("list_files", "read_file", "save_memory", "save_note")
        val needsPrompt = when {
            allowAllThisSession -> false
            isSafeRead && autoApproveSafe -> false
            else -> true
        }

        if (needsPrompt) {
            val summary = when (call.name) {
                "run_shell" -> "Run shell: ${args.optString("command")}"
                "write_file" -> "Write file: ${args.optString("path")}"
                else -> "Run ${call.name}"
            }
            val deferred = CompletableDeferred<Boolean>()
            approvalDeferred = deferred
            _pendingApproval.value = PendingToolApproval(
                id = UUID.randomUUID().toString(),
                toolName = call.name,
                summary = summary,
                details = call.argsJson
            )
            val allowed = deferred.await()
            if (!allowed) {
                return "User denied permission for tool `${call.name}`."
            }
        }

        return runCatching {
            when (call.name) {
                "list_files" -> {
                    val rel = args.optString("path", ".").ifBlank { "." }
                    val dir = if (rel == ".") linuxManager.projectsDir else linuxManager.resolveSafePath(rel)
                    val entries = linuxManager.listWorkspaceFiles(dir)
                    if (entries.isEmpty()) "(empty directory)"
                    else entries.joinToString("\n") { e ->
                        if (e.isDirectory) "[DIR] ${e.name}/" else "[FILE] ${e.name} (${e.sizeBytes} B)"
                    }
                }
                "read_file" -> {
                    val path = args.optString("path")
                    linuxManager.readWorkspaceFile(path)
                }
                "write_file" -> {
                    val path = args.optString("path")
                    val content = args.optString("content")
                    val out = linuxManager.writeWorkspaceFile(path, content)
                    "Wrote ${content.length} chars to ${out.absolutePath}"
                }
                "run_shell" -> {
                    val cmd = args.optString("command")
                    val res = linuxManager.runShellCommand(cmd)
                    "Exit code: ${res.exitCode}\n${res.output.ifBlank { "(no output)" }}"
                }
                "save_memory" -> {
                    val title = args.optString("title", "Memory")
                    val content = args.optString("content")
                    settingsDataStore.upsertMemory(
                        AgentMemoryItem(id = UUID.randomUUID().toString(), title = title, content = content)
                    )
                    "Saved memory: $title"
                }
                "save_note" -> {
                    val title = args.optString("title", "Note")
                    val content = args.optString("content")
                    settingsDataStore.upsertNote(
                        UserNoteItem(id = UUID.randomUUID().toString(), title = title, content = content)
                    )
                    "Saved note: $title"
                }
                else -> "Unknown tool: ${call.name}"
            }
        }.getOrElse { "Tool error: ${it.message}" }
    }
}
