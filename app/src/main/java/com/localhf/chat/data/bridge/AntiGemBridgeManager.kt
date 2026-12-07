package com.localhf.chat.data.bridge

import android.content.Context
import com.localhf.chat.data.linux.LinuxEnvironmentManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class BridgeState { STOPPED, STARTING, RUNNING, UNAVAILABLE, ERROR }

data class BridgeStatusInfo(
    val state: BridgeState = BridgeState.STOPPED,
    val port: Int = 12345,
    val message: String = "Not started",
    val agyAccountsSummary: String = "",
    val codexAccountSummary: String = "",
    val openCodeAccountSummary: String = "",
    val claudeAccountSummary: String = "",
    val agyInstalled: Boolean = false,
    val codexInstalled: Boolean = false,
    val openCodeInstalled: Boolean = false,
    val claudeInstalled: Boolean = false,
    val lastAuthUrl: String? = null
)

data class BridgeOAuthResult(
    val tool: String,
    val url: String,
    val userCode: String? = null,
    val loginId: String? = null,
    val integrationId: String? = null,
    val message: String = ""
)

data class OpenCodeOAuthOption(
    val integrationId: String,
    val integrationName: String,
    val methodId: String,
    val methodLabel: String
)

/**
 * Launches and communicates with AntiGem's bundled Go bridge (`libagy_bridge.so` in nativeLibraryDir),
 * enabling AntiGravity (`agy`), Codex, OpenCode, and Claude install, OAuth, and direct chat inside PocketHF.
 */
class AntiGemBridgeManager(
    private val context: Context,
    private val linuxManager: LinuxEnvironmentManager,
    private val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("antigem_bridge", Context.MODE_PRIVATE)
    private val bridgePort = 12345
    private val hubPort = 12346

    private val _status = MutableStateFlow(BridgeStatusInfo())
    val status: StateFlow<BridgeStatusInfo> = _status.asStateFlow()

    @Volatile
    private var process: Process? = null
    private var startJob: Job? = null

    private val codexThreads = ConcurrentHashMap<Long, String>()
    private val openCodeSessions = ConcurrentHashMap<Long, String>()
    private val agyCascades = ConcurrentHashMap<Long, String>()

    private fun getOrCreateToken(): String {
        val existing = prefs.getString("bridge_token", null)
        if (!existing.isNullOrBlank() && existing.length == 12) return existing
        val chars = "0123456789abcdefghijklmnopqrstuvwxyz"
        val generated = (1..12).map { chars.random() }.joinToString("")
        prefs.edit().putString("bridge_token", generated).apply()
        return generated
    }

    private fun authHeaderName(): String = "x-ag${getOrCreateToken()}_9qx"

    fun bridgeBinary(): File = File(context.applicationInfo.nativeLibraryDir, "libagy_bridge.so")

    fun ensureStarted() {
        if (startJob?.isActive == true) return
        if (process?.isAlive == true && _status.value.state == BridgeState.RUNNING) return

        startJob = scope.launch {
            val bin = bridgeBinary()
            if (!bin.exists()) {
                _status.value = BridgeStatusInfo(
                    state = BridgeState.UNAVAILABLE,
                    message = "Bridge binary not bundled in this build."
                )
                return@launch
            }
            bin.setExecutable(true, false)
            _status.value = _status.value.copy(state = BridgeState.STARTING, message = "Starting AntiGem Go bridge…")

            runCatching {
                process?.destroyForcibly()
                val token = getOrCreateToken()
                val rootfs = linuxManager.rootfsDir
                val home = linuxManager.homeDir
                val envPath = buildList {
                    add(File(home, ".opencode/bin").apply { mkdirs() }.absolutePath)
                    add(File(home, ".local/bin").apply { mkdirs() }.absolutePath)
                    add(File(home, ".npm-global/bin").apply { mkdirs() }.absolutePath)
                    listOf(
                        File(rootfs, "usr/bin"),
                        File(rootfs, "usr/bin/applets"),
                        File(rootfs, "bin")
                    ).forEach { if (it.exists()) add(it.absolutePath) }
                    add("/system/bin")
                    add("/system/xbin")
                }.joinToString(":")

                val pb = ProcessBuilder(
                    bin.absolutePath,
                    "-p", bridgePort.toString(),
                    "--hub-port", hubPort.toString(),
                    "-t", token,
                    "-d", linuxManager.projectsDir.absolutePath,
                    "--no-proxy-headers",
                    "-f"
                )
                pb.directory(home)
                pb.redirectErrorStream(true)
                pb.environment().apply {
                    put("HOME", home.absolutePath)
                    put("TMPDIR", linuxManager.tmpDir.absolutePath)
                    put("PREFIX", File(rootfs, "usr").absolutePath)
                    put("PATH", envPath)
                    put("LANG", "en_US.UTF-8")
                    val libDir = File(rootfs, "usr/lib")
                    if (libDir.exists()) put("LD_LIBRARY_PATH", libDir.absolutePath)
                    val cert = File(rootfs, "usr/etc/tls/cert.pem")
                    if (cert.isFile) put("SSL_CERT_FILE", cert.absolutePath)
                }
                process = pb.start()

                var healthy = false
                repeat(25) {
                    if (pingHealth()) {
                        healthy = true
                        return@repeat
                    }
                    delay(250L)
                }
                if (healthy) {
                    _status.value = _status.value.copy(
                        state = BridgeState.RUNNING,
                        message = "Running on 127.0.0.1:$bridgePort"
                    )
                    refreshAllStatuses()
                } else {
                    _status.value = _status.value.copy(
                        state = BridgeState.ERROR,
                        message = "Bridge started but /api/health did not answer."
                    )
                }
            }.onFailure { err ->
                _status.value = _status.value.copy(
                    state = BridgeState.ERROR,
                    message = "Bridge launch error: ${err.message}"
                )
            }
        }
    }

    fun restartBridge() {
        process?.destroyForcibly()
        process = null
        _status.value = BridgeStatusInfo(state = BridgeState.STOPPED, message = "Restarting…")
        ensureStarted()
    }

    suspend fun pingHealth(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("http://127.0.0.1:$bridgePort/api/health").get().build()
            okHttpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun callBridge(
        method: String,
        path: String,
        jsonBody: String? = null,
        timeoutSec: Long = 60
    ): Result<String> = withContext(Dispatchers.IO) {
        if (_status.value.state != BridgeState.RUNNING) {
            ensureStarted()
            repeat(24) {
                if (_status.value.state == BridgeState.RUNNING) return@repeat
                delay(250L)
            }
        }
        if (_status.value.state != BridgeState.RUNNING) {
            return@withContext Result.failure(IllegalStateException(_status.value.message))
        }
        runCatching {
            val client = okHttpClient.newBuilder().readTimeout(timeoutSec, TimeUnit.SECONDS).build()
            val reqBuilder = Request.Builder()
                .url("http://127.0.0.1:$bridgePort$path")
                .header(authHeaderName(), "1")
            when (method.uppercase()) {
                "POST" -> reqBuilder.post((jsonBody ?: "{}").toRequestBody("application/json".toMediaType()))
                "PUT" -> reqBuilder.put((jsonBody ?: "{}").toRequestBody("application/json".toMediaType()))
                "DELETE" -> reqBuilder.delete(jsonBody?.toRequestBody("application/json".toMediaType()))
                else -> reqBuilder.get()
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}: $bodyStr")
                bodyStr
            }
        }
    }

    private suspend fun callHub(methodName: String, jsonBody: String = "{}"): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val client = okHttpClient.newBuilder().readTimeout(45, TimeUnit.SECONDS).build()
                val req = Request.Builder()
                    .url("http://127.0.0.1:$hubPort/exa.language_server_pb.LanguageServerService/$methodName")
                    .post(jsonBody.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("Hub HTTP ${resp.code}: $bodyStr")
                    bodyStr
                }
            }
        }

    suspend fun refreshAllStatuses() {
        refreshAgyAccounts()
        refreshCodexStatus()
        refreshOpenCodeStatus()
        refreshClaudeStatus()
    }

    suspend fun refreshAgyAccounts() {
        callBridge("GET", "/api/agy/cli").onSuccess { raw ->
            val installed = runCatching { JSONObject(raw).optBoolean("installed", false) }.getOrDefault(false)
            _status.value = _status.value.copy(agyInstalled = installed)
        }
        callBridge("GET", "/api/agy/accounts").onSuccess { raw ->
            val summary = runCatching {
                val obj = JSONObject(raw)
                val active = obj.optString("active", "").ifBlank { "Signed out" }
                val count = obj.optJSONArray("accounts")?.length() ?: 0
                if (count > 0) "$active ($count saved)" else active
            }.getOrDefault("Connected")
            _status.value = _status.value.copy(agyAccountsSummary = summary)
        }
    }

    suspend fun refreshCodexStatus() {
        callBridge("GET", "/api/codex/status").onSuccess { raw ->
            val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return@onSuccess
            val installed = obj.optBoolean("installed", false)
            _status.value = _status.value.copy(codexInstalled = installed)
            if (installed && obj.optBoolean("running", false)) {
                callBridge("POST", "/api/codex/rpc", """{"method":"account/read","params":{"refreshToken":false}}""")
                    .onSuccess { rpcRaw ->
                        val acc = runCatching { JSONObject(rpcRaw).optJSONObject("result")?.optJSONObject("account") }.getOrNull()
                        val label = acc?.let {
                            val email = it.optString("email", "")
                            val plan = it.optString("planType", "")
                            listOf(email, plan).filter { s -> s.isNotBlank() }.joinToString(" • ").ifBlank { "Signed in" }
                        } ?: "Signed out"
                        _status.value = _status.value.copy(codexAccountSummary = label)
                    }
            }
        }
    }

    suspend fun refreshOpenCodeStatus() {
        callBridge("GET", "/api/opencode/status").onSuccess { raw ->
            val installed = runCatching { JSONObject(raw).optBoolean("installed", false) }.getOrDefault(false)
            _status.value = _status.value.copy(openCodeInstalled = installed)
        }
        callBridge("GET", "/api/opencode/credentials").onSuccess { raw ->
            val creds = runCatching { JSONObject(raw).optJSONArray("credentials") }.getOrNull()
            val summary = if (creds != null && creds.length() > 0) {
                val first = creds.optJSONObject(0)?.optString("label", "").orEmpty()
                if (creds.length() == 1) first.ifBlank { "1 account" } else "${creds.length()} connected"
            } else {
                "Signed out"
            }
            _status.value = _status.value.copy(openCodeAccountSummary = summary)
        }
    }

    suspend fun refreshClaudeStatus() {
        callBridge("GET", "/api/claude/status").onSuccess { raw ->
            val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return@onSuccess
            val installed = obj.optBoolean("installed", false)
            val loggedIn = obj.optBoolean("loggedIn", false) || obj.optBoolean("authenticated", false)
            val account = obj.optString("account", "").ifBlank { if (loggedIn) "Signed in" else "Signed out" }
            _status.value = _status.value.copy(claudeInstalled = installed, claudeAccountSummary = account)
        }
    }

    // ------------------------------------------------------------------ OAuth Logins (matching AntiGem)

    suspend fun startAntiGravityOAuth(): Result<BridgeOAuthResult> {
        val cli = callBridge("GET", "/api/agy/cli").getOrNull()?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (cli?.optBoolean("installed", false) != true) {
            callBridge("POST", "/api/agy/cli/install", "{}", timeoutSec = 120)
        }
        // Trigger Hub login URL generation first
        callBridge("POST", "/api/auth/start-login", "{}")

        var loginUrl = ""
        repeat(24) {
            val raw = callBridge("GET", "/api/auth/login-url").getOrNull().orEmpty()
            val obj = runCatching { JSONObject(raw) }.getOrNull()
            val candidate = obj?.optString("loginUrl", "").orEmpty()
                .ifBlank { obj?.optString("url", "").orEmpty() }
            if (candidate.startsWith("http")) {
                loginUrl = candidate
                return@repeat
            }
            delay(350L)
        }
        if (loginUrl.isBlank()) {
            return Result.failure(IllegalStateException("AntiGravity Hub did not return a loginUrl yet. Wait a moment and retry."))
        }
        _status.value = _status.value.copy(lastAuthUrl = loginUrl)
        scope.launch {
            repeat(30) {
                delay(2000L)
                refreshAgyAccounts()
                if (_status.value.agyAccountsSummary.isNotBlank() &&
                    !_status.value.agyAccountsSummary.contains("Signed out", true)
                ) return@launch
            }
        }
        return Result.success(BridgeOAuthResult(tool = "agy", url = loginUrl, message = "Complete Google sign-in in browser."))
    }

    suspend fun startCodexOAuth(): Result<BridgeOAuthResult> {
        val st = callBridge("GET", "/api/codex/status").getOrNull()?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (st?.optBoolean("installed", false) != true) {
            callBridge("POST", "/api/codex/cli/install", "{}", timeoutSec = 120)
            repeat(45) {
                delay(1500L)
                val poll = callBridge("GET", "/api/codex/status").getOrNull()?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (poll?.optBoolean("installed", false) == true) return@repeat
            }
        }
        callBridge("POST", "/api/codex/start", "{}")

        val res = callBridge("POST", "/api/codex/rpc", """{"method":"account/login/start","params":{"type":"chatgpt"}}""")
            .recoverCatching {
                callBridge("POST", "/api/codex/rpc", """{"method":"account/login/start","params":{"type":"chatgptDeviceCode"}}""")
                    .getOrThrow()
            }
        return res.mapCatching { raw ->
            val result = JSONObject(raw).optJSONObject("result")
                ?: throw IllegalStateException("Unexpected Codex login response: $raw")
            val url = result.optString("verificationUrl", "").ifBlank { result.optString("authUrl", "") }
            val userCode = result.optString("userCode", "").ifBlank { null }
            val loginId = result.optString("loginId", "").ifBlank { null }
            if (url.isBlank()) throw IllegalStateException("Codex did not return an authUrl: $raw")
            _status.value = _status.value.copy(lastAuthUrl = url)
            scope.launch {
                repeat(30) {
                    delay(2000L)
                    refreshCodexStatus()
                    if (_status.value.codexAccountSummary.isNotBlank() &&
                        !_status.value.codexAccountSummary.contains("Signed out", true)
                    ) return@launch
                }
            }
            BridgeOAuthResult(tool = "codex", url = url, userCode = userCode, loginId = loginId, message = "Sign in with ChatGPT")
        }
    }

    suspend fun listOpenCodeOAuthOptions(): Result<List<OpenCodeOAuthOption>> {
        val st = callBridge("GET", "/api/opencode/status").getOrNull()?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (st?.optBoolean("installed", false) != true) {
            callBridge("POST", "/api/opencode/cli/install", "{}", timeoutSec = 120)
            repeat(45) {
                delay(1500L)
                val poll = callBridge("GET", "/api/opencode/status").getOrNull()?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (poll?.optBoolean("installed", false) == true) return@repeat
            }
        }
        callBridge("POST", "/api/opencode/start", "{}")
        return callBridge("GET", "/api/opencode/x/integration").mapCatching { raw ->
            val data = JSONObject(raw).optJSONArray("data") ?: JSONArray()
            val out = mutableListOf<OpenCodeOAuthOption>()
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val intId = item.optString("id", "")
                val intName = item.optString("name", intId)
                val methods = item.optJSONArray("methods") ?: continue
                for (m in 0 until methods.length()) {
                    val meth = methods.optJSONObject(m) ?: continue
                    if (meth.optString("type") == "oauth") {
                        out.add(
                            OpenCodeOAuthOption(
                                integrationId = intId,
                                integrationName = intName,
                                methodId = meth.optString("id", "oauth"),
                                methodLabel = meth.optString("label", "OAuth Sign-In")
                            )
                        )
                    }
                }
            }
            out
        }
    }

    suspend fun startOpenCodeOAuth(integrationId: String, methodId: String): Result<BridgeOAuthResult> {
        val body = JSONObject().apply {
            put("methodID", methodId)
            put("label", "PocketHF")
        }.toString()
        return callBridge("POST", "/api/opencode/x/integration/$integrationId/connect/oauth", body).mapCatching { raw ->
            val obj = JSONObject(raw)
            val data = obj.optJSONObject("data") ?: obj
            val url = data.optString("url", "").ifBlank { data.optString("verification_uri", "") }
            val code = data.optString("user_code", "").ifBlank { data.optString("code", "") }.ifBlank { null }
            val attemptId = data.optString("attemptID", "").ifBlank { data.optString("id", "") }.ifBlank { null }
            if (url.isBlank()) throw IllegalStateException("OpenCode OAuth did not return a URL: $raw")
            _status.value = _status.value.copy(lastAuthUrl = url)
            if (attemptId != null) {
                scope.launch {
                    repeat(30) {
                        delay(2000L)
                        val stRaw = callBridge("GET", "/api/opencode/x/integration/$integrationId/connect/oauth/$attemptId").getOrNull()
                        val stObj = stRaw?.let { runCatching { JSONObject(it) }.getOrNull() }
                        val statusStr = stObj?.optJSONObject("data")?.optString("status") ?: stObj?.optString("status").orEmpty()
                        if (statusStr == "connected" || statusStr == "completed" || statusStr == "succeeded") {
                            refreshOpenCodeStatus()
                            return@launch
                        }
                    }
                }
            }
            BridgeOAuthResult(
                tool = "opencode",
                url = url,
                userCode = code,
                loginId = attemptId,
                integrationId = integrationId,
                message = "Complete OpenCode OAuth in browser"
            )
        }
    }

    suspend fun completeOpenCodeOAuth(integrationId: String, attemptId: String, code: String): Result<Unit> {
        val body = JSONObject().apply { put("code", code) }.toString()
        return callBridge("POST", "/api/opencode/x/integration/$integrationId/connect/oauth/$attemptId/complete", body)
            .map { Unit }
            .also { if (it.isSuccess) refreshOpenCodeStatus() }
    }

    suspend fun startClaudeOAuth(): Result<BridgeOAuthResult> {
        val st = callBridge("GET", "/api/claude/status").getOrNull()?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (st?.optBoolean("installed", false) != true) {
            callBridge("POST", "/api/claude/cli/install", "{}", timeoutSec = 120)
            repeat(45) {
                delay(1500L)
                val poll = callBridge("GET", "/api/claude/status").getOrNull()?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (poll?.optBoolean("installed", false) == true) return@repeat
            }
        }
        return callBridge("POST", "/api/claude/auth/login", """{"method":"claudeai"}""").mapCatching { raw ->
            val obj = JSONObject(raw)
            val url = obj.optString("automaticUrl", "").ifBlank { obj.optString("manualUrl", "") }
            val loginId = obj.optString("loginId", "").ifBlank { null }
            if (!url.startsWith("http")) throw IllegalStateException("Claude login did not return URL: $raw")
            _status.value = _status.value.copy(lastAuthUrl = url)
            scope.launch {
                repeat(30) {
                    delay(2000L)
                    refreshClaudeStatus()
                    if (_status.value.claudeAccountSummary.contains("Signed in", true)) return@launch
                }
            }
            BridgeOAuthResult(tool = "claude", url = url, loginId = loginId, message = "Complete Claude sign-in in browser")
        }
    }

    // ------------------------------------------------------------------ Direct Chat via Bridge

    suspend fun sendOpenCodePrompt(
        conversationId: Long,
        promptText: String,
        modelId: String,
        onChunk: suspend (String) -> Unit
    ) {
        callBridge("POST", "/api/opencode/start", "{}").getOrThrow()
        val sessionId = openCodeSessions.getOrPut(conversationId) {
            val sid = "pockethf_$conversationId"
            val createBody = JSONObject().apply {
                put("id", sid)
                if (modelId.contains("/")) {
                    val parts = modelId.split("/", limit = 2)
                    put("model", JSONObject().apply {
                        put("providerID", parts[0])
                        put("modelID", parts[1])
                    })
                }
            }.toString()
            callBridge("POST", "/api/opencode/x/session", createBody)
            sid
        }
        val msgId = "msg_${UUID.randomUUID().toString().take(12)}"
        val promptBody = JSONObject().apply {
            put("id", msgId)
            put("text", promptText)
        }.toString()
        callBridge("POST", "/api/opencode/x/session/$sessionId/prompt", promptBody, timeoutSec = 120).getOrThrow()

        var emitted = ""
        repeat(160) {
            delay(500L)
            val raw = callBridge("GET", "/api/opencode/x/session/$sessionId/message?limit=10&order=desc").getOrNull() ?: return@repeat
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return@repeat
            val arr = root.optJSONArray("data") ?: return@repeat
            for (i in 0 until arr.length()) {
                val msg = arr.optJSONObject(i) ?: continue
                val info = msg.optJSONObject("info") ?: msg
                if (info.optString("role") != "assistant") continue
                val parts = msg.optJSONArray("parts") ?: JSONArray()
                val textSb = StringBuilder()
                for (p in 0 until parts.length()) {
                    val part = parts.optJSONObject(p) ?: continue
                    if (part.optString("type") == "text") {
                        textSb.append(part.optString("text", ""))
                    }
                }
                val full = textSb.toString()
                if (full.length > emitted.length && full.startsWith(emitted)) {
                    onChunk(full.substring(emitted.length))
                    emitted = full
                }
                val completed = info.optJSONObject("time")?.optLong("completed", 0L) ?: 0L
                val finish = info.optString("finish", "")
                if (completed > 0L || finish.isNotBlank()) return
                break
            }
        }
        if (emitted.isBlank()) throw IllegalStateException("OpenCode did not return a response. Make sure an OpenCode provider is signed in.")
    }

    suspend fun sendCodexPrompt(
        conversationId: Long,
        promptText: String,
        modelId: String,
        onChunk: suspend (String) -> Unit
    ) {
        callBridge("POST", "/api/codex/start", "{}").getOrThrow()
        val threadId = codexThreads[conversationId] ?: run {
            val startRaw = callBridge("POST", "/api/codex/rpc", """{"method":"thread/start","params":{}}""").getOrThrow()
            val tid = JSONObject(startRaw).optJSONObject("result")?.optJSONObject("thread")?.optString("id").orEmpty()
            if (tid.isBlank()) throw IllegalStateException("Codex thread/start failed: $startRaw")
            codexThreads[conversationId] = tid
            tid
        }

        val turnParams = JSONObject().apply {
            put("threadId", threadId)
            put("input", JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", promptText)
                })
            })
            if (modelId.isNotBlank()) put("model", modelId)
        }
        val rpcReq = JSONObject().apply {
            put("method", "turn/start")
            put("params", turnParams)
        }.toString()
        callBridge("POST", "/api/codex/rpc", rpcReq, timeoutSec = 90).getOrThrow()

        var emitted = ""
        repeat(160) {
            delay(500L)
            val readRaw = callBridge(
                "POST",
                "/api/codex/rpc",
                JSONObject().apply {
                    put("method", "thread/read")
                    put("params", JSONObject().put("threadId", threadId))
                }.toString()
            ).getOrNull() ?: return@repeat
            val thread = runCatching { JSONObject(readRaw).optJSONObject("result")?.optJSONObject("thread") }.getOrNull() ?: return@repeat
            val turns = thread.optJSONArray("turns") ?: return@repeat
            if (turns.length() == 0) return@repeat
            val lastTurn = turns.optJSONObject(turns.length() - 1) ?: return@repeat
            val items = lastTurn.optJSONArray("items") ?: JSONArray()
            val textSb = StringBuilder()
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                if (item.optString("type") == "agentMessage") {
                    textSb.append(item.optString("text", ""))
                }
            }
            val full = textSb.toString()
            if (full.length > emitted.length && full.startsWith(emitted)) {
                onChunk(full.substring(emitted.length))
                emitted = full
            }
            val status = lastTurn.optString("status", "")
            if (status == "completed" || status == "failed" || status == "interrupted") return
        }
        if (emitted.isBlank()) throw IllegalStateException("Codex did not return a response. Sign in with ChatGPT in Settings.")
    }

    suspend fun sendClaudePrompt(
        conversationId: Long,
        promptText: String,
        modelId: String,
        onChunk: suspend (String) -> Unit
    ) {
        if (_status.value.state != BridgeState.RUNNING) ensureStarted()
        val done = CompletableDeferred<Unit>()
        val sid = "pockethf_claude_$conversationId"
        val url = buildString {
            append("ws://127.0.0.1:$bridgePort/api/claude/session?id=")
            append(URLEncoder.encode(sid, "UTF-8"))
            append("&since=-1")
            if (modelId.isNotBlank()) {
                append("&model=").append(URLEncoder.encode(modelId, "UTF-8"))
            }
        }
        val req = Request.Builder().url(url).header(authHeaderName(), "1").build()
        val wsClient = okHttpClient.newBuilder().readTimeout(120, TimeUnit.SECONDS).build()
        val ws = wsClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val frame = JSONObject().apply {
                    put("type", "user")
                    put("message", JSONObject().apply {
                        put("role", "user")
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", promptText)
                            })
                        })
                    })
                }.toString()
                webSocket.send(frame)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val obj = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (obj.optString("type")) {
                    "stream_event" -> {
                        val delta = obj.optJSONObject("event")?.optJSONObject("delta")
                        val chunk = delta?.optString("text", "").orEmpty()
                        if (chunk.isNotEmpty()) scope.launch { onChunk(chunk) }
                    }
                    "assistant" -> {
                        val content = obj.optJSONObject("message")?.optJSONArray("content") ?: return
                        for (i in 0 until content.length()) {
                            val block = content.optJSONObject(i) ?: continue
                            if (block.optString("type") == "text") {
                                val t = block.optString("text", "")
                                if (t.isNotEmpty()) scope.launch { onChunk(t) }
                            }
                        }
                    }
                    "result" -> {
                        if (!done.isCompleted) done.complete(Unit)
                    }
                    "error" -> {
                        val msg = obj.optString("error", "Claude session error")
                        if (!done.isCompleted) done.completeExceptionally(IllegalStateException(msg))
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!done.isCompleted) done.completeExceptionally(t)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!done.isCompleted) done.complete(Unit)
            }
        })
        try {
            done.await()
        } finally {
            ws.close(1000, null)
        }
    }

    suspend fun sendAntiGravityPrompt(
        conversationId: Long,
        promptText: String,
        onChunk: suspend (String) -> Unit
    ) {
        if (_status.value.state != BridgeState.RUNNING) ensureStarted()
        val cascadeId = agyCascades[conversationId] ?: run {
            val startRaw = callHub("StartCascade", "{}").getOrThrow()
            val cid = JSONObject(startRaw).optString("cascadeId", "")
            if (cid.isBlank()) throw IllegalStateException("AntiGravity StartCascade failed: $startRaw")
            agyCascades[conversationId] = cid
            cid
        }
        val sendBody = JSONObject().apply {
            put("cascadeId", cascadeId)
            put("items", JSONArray().apply {
                put(JSONObject().put("text", promptText))
            })
        }.toString()
        callHub("SendUserCascadeMessage", sendBody).getOrThrow()

        var emitted = ""
        repeat(160) {
            delay(500L)
            val stepsRaw = callBridge("GET", "/api/agy/step?cascade=${URLEncoder.encode(cascadeId, "UTF-8")}&index=0").getOrNull()
                ?: return@repeat
            val steps = runCatching { JSONObject(stepsRaw).optJSONArray("steps") }.getOrNull() ?: return@repeat
            for (i in steps.length() - 1 downTo 0) {
                val step = steps.optJSONObject(i) ?: continue
                val planner = step.optJSONObject("plannerResponse") ?: continue
                val resp = planner.optString("modifiedResponse", "").ifBlank { planner.optString("response", "") }
                if (resp.length > emitted.length && resp.startsWith(emitted)) {
                    onChunk(resp.substring(emitted.length))
                    emitted = resp
                }
                val status = step.optString("status", "")
                if (status.contains("DONE", true) || status.contains("ERROR", true)) return
                break
            }
        }
        if (emitted.isBlank()) throw IllegalStateException("AntiGravity Hub did not return a response. Sign in with AntiGravity in Settings.")
    }
}
