package com.localhf.chat.data.agent

import android.content.Context
import com.localhf.chat.data.automation.AndroidAutomation
import com.localhf.chat.data.device.DeviceAccess
import android.content.Context
import com.localhf.chat.data.automation.AndroidAutomation
import com.localhf.chat.data.device.DeviceAccessMode
import com.localhf.chat.data.linux.LinuxEnvironmentManager
import com.localhf.chat.data.local.AgentMemoryItem
import com.localhf.chat.data.local.SettingsDataStore
import com.localhf.chat.data.local.UserNoteItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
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
    private val settingsDataStore: SettingsDataStore,
    private val okHttpClient: OkHttpClient = OkHttpClient(),
    private val appContext: Context? = null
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
        |[[TOOL:fetch_url|{"url":"https://example.com"}]]
        |[[TOOL:device_shell|{"command":"getprop ro.product.model"}]]
        |[[TOOL:android_ui_tree|{}]]
        |[[TOOL:android_tap|{"elementId":"e4"}]]
        |[[TOOL:android_type|{"elementId":"e2","text":"hello"}]]
        |[[TOOL:android_swipe|{"startX":500,"startY":1400,"endX":500,"endY":500}]]
        |[[TOOL:android_global_action|{"action":"back"}]]
        |[[TOOL:android_launch_app|{"packageName":"com.android.settings"}]]
        |[[TOOL:save_memory|{"title":"User preference","content":"Prefers concise Kotlin"}]]
        |[[TOOL:save_note|{"title":"Todo","content":"Review PR"}]]
        |Only call a tool when genuinely helpful (`device_shell` requires user-enabled Shizuku/Root in Settings). Never fabricate tool results.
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

        fun stripHtmlToText(rawHtml: String, maxChars: Int = 8000): String {
            return rawHtml
                .replace(Regex("(?is)<(script|style|noscript)[^>]*>.*?</\\1>"), " ")
                .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>|</h[1-6]>"), "\n")
                .replace(Regex("<[^>]+>"), " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace(Regex("[ \\t\\x0B\\f\\r]+"), " ")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
                .take(maxChars)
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
        val alwaysRequireConfirm = call.name == "device_shell" || call.name.startsWith("android_")
        val needsPrompt = when {
            alwaysRequireConfirm -> true
            allowAllThisSession -> false
            isSafeRead && autoApproveSafe -> false
            else -> true
        }

        if (needsPrompt) {
            val summary = when (call.name) {
                "run_shell" -> "Run shell: ${args.optString("command")}"
                "device_shell" -> "Run privileged device shell: ${args.optString("command")}"
                "android_ui_tree" -> "Inspect current Android screen UI tree"
                "android_tap" -> "Tap Android UI (${args.optString("elementId").ifBlank { "${args.optDouble("x")},${args.optDouble("y")}" }})"
                "android_type" -> "Type text into Android UI"
                "android_swipe" -> "Swipe Android screen"
                "android_global_action" -> "Android navigation: ${args.optString("action")}"
                "android_launch_app" -> "Launch Android app: ${args.optString("packageName")}"
                "fetch_url" -> "Fetch webpage: ${args.optString("url")}"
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
                "device_shell" -> {
                    val prefs = settingsDataStore.settingsFlow.first()
                    val mode = DeviceAccessMode.fromKey(prefs.deviceAccessMode)
                    if (!prefs.agentDeviceShellEnabled || mode == DeviceAccessMode.SANDBOX) {
                        "device_shell is disabled. Ask user to select Shizuku/Root and enable 'Allow Agent Device Shell' in Settings → Device Access."
                    } else {
                        val cmd = args.optString("command")
                        val res = DeviceAccess.runDeviceShell(mode, cmd)
                        "Mode: ${mode.label} • Exit code: ${res.exitCode}\n${res.output.ifBlank { "(no output)" }}"
                    }
                }
                "fetch_url" -> {
                    val prefs = settingsDataStore.settingsFlow.first()
                    if (!prefs.agentWebFetchEnabled) {
                        "fetch_url is disabled in Settings → Agents."
                    } else {
                        val rawUrl = args.optString("url").trim()
                        require(rawUrl.startsWith("https://") || rawUrl.startsWith("http://")) {
                            "Only http:// or https:// URLs are allowed."
                        }
                        withContext(Dispatchers.IO) {
                            val req = Request.Builder()
                                .url(rawUrl)
                                .header("User-Agent", "PocketHF/1.0")
                                .build()
                            okHttpClient.newCall(req).execute().use { resp ->
                                val body = resp.body?.string().orEmpty()
                                val cleaned = stripHtmlToText(body)
                                "HTTP ${resp.code} ($rawUrl)\n\n${cleaned.ifBlank { "(empty response)" }}"
                            }
                        }
                    }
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
                "android_ui_tree", "android_tap", "android_type", "android_swipe", "android_global_action", "android_launch_app" -> {
                    val prefs = settingsDataStore.settingsFlow.first()
                    if (!prefs.agentAndroidAutomationEnabled) {
                        "Android Automation is disabled. Ask user to enable Settings → Android Automation → Allow AI Agents."
                    } else {
                        when (call.name) {
                            "android_ui_tree" -> AndroidAutomation.dumpUiTree()
                            "android_tap" -> AndroidAutomation.tapElementOrCoords(
                                elementId = args.optString("elementId").takeIf { it.isNotBlank() },
                                x = if (args.has("x")) args.optDouble("x").toFloat() else null,
                                y = if (args.has("y")) args.optDouble("y").toFloat() else null
                            )
                            "android_type" -> AndroidAutomation.typeText(
                                elementId = args.optString("elementId").takeIf { it.isNotBlank() },
                                text = args.optString("text")
                            )
                            "android_swipe" -> AndroidAutomation.swipe(
                                startX = args.optDouble("startX", 500.0).toFloat(),
                                startY = args.optDouble("startY", 1300.0).toFloat(),
                                endX = args.optDouble("endX", 500.0).toFloat(),
                                endY = args.optDouble("endY", 500.0).toFloat()
                            )
                            "android_global_action" -> AndroidAutomation.performGlobal(args.optString("action"))
                            "android_launch_app" -> {
                                val ctx = appContext ?: return "App context unavailable"
                                AndroidAutomation.launchApp(ctx, args.optString("packageName"))
                            }
                            else -> "Unsupported automation tool"
                        }
                    }
                }
                else -> "Unknown tool: ${call.name}"
            }
        }.getOrElse { "Tool error: ${it.message}" }
    }
}
