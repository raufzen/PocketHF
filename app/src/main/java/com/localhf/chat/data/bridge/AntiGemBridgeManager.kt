package com.localhf.chat.data.bridge

import android.content.Context
import com.localhf.chat.data.linux.LinuxEnvironmentManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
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
    val message: String = "",
    /** "auto" finishes by itself; "code" asks the user to paste a code back. */
    val mode: String = "auto",
    val paste: Boolean = false,
    /** The provider redirects to 127.0.0.1/localhost, so the browser address may need forwarding. */
    val returnsToLoopback: Boolean = false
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

    /**
     * A harness chat's own id for one PocketHF conversation, kept across app restarts so the harness still has the
     * earlier turns. The maps cache it for the session; the prefs are the durable copy.
     */
    private fun storedSession(key: String, conversationId: Long, create: () -> String): String {
        prefs.getString(key + "_" + conversationId, null)?.takeIf { it.isNotBlank() }?.let { return it }
        val fresh = create()
        prefs.edit().putString(key + "_" + conversationId, fresh).apply()
        return fresh
    }

    /** Drops every harness chat of one conversation, so its next message starts with a clean context. */
    fun resetSession(conversationId: Long) {
        codexThreads.remove(conversationId)
        openCodeSessions.remove(conversationId)
        agyCascades.remove(conversationId)
        prefs.edit()
            .remove("codex_thread_" + conversationId)
            .remove("opencode_session_" + conversationId)
            .remove("claude_session_" + conversationId)
            .remove("agy_cascade_" + conversationId)
            .apply()
    }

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
        hubCsrf = null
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

    /** A bridge endpoint whose answer is bytes: the agy step reader answers protobuf, not JSON. */
    private suspend fun callBridgeBytes(path: String): Result<ByteArray> = withContext(Dispatchers.IO) {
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
            val client = okHttpClient.newBuilder().readTimeout(60, TimeUnit.SECONDS).build()
            val req = Request.Builder()
                .url("http://127.0.0.1:$bridgePort$path")
                .header(authHeaderName(), "1")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.bytes() ?: ByteArray(0)
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}: ${body.toString(Charsets.UTF_8).take(300)}")
                }
                body
            }
        }
    }

    @Volatile
    private var hubCsrf: String? = null

    /** The hub's CSRF value, from the bridge's own status. "true" is the bridge's own fallback. */
    private suspend fun hubCsrfValue(): String {
        hubCsrf?.let { return it }
        val raw = callBridge("GET", "/api/status").getOrNull()
        val token = raw?.let {
            runCatching { JSONObject(it).optJSONObject("hub")?.optString("csrf_token", "") }.getOrNull()
        }.orEmpty()
        val value = token.ifBlank { "true" }
        hubCsrf = value
        return value
    }

    /**
     * One call to the agy hub's LanguageServerService. The hub was patched by the bridge to accept the bridge's framed
     * header, and it talks protobuf (`application/proto`, Connect protocol).
     */
    private suspend fun callHubProto(
        methodName: String,
        body: ByteArray,
        timeoutSec: Long = 90
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            var lastError: Throwable? = null
            for (attempt in 0..1) {
                val csrf = hubCsrfValue()
                val client = okHttpClient.newBuilder().readTimeout(timeoutSec, TimeUnit.SECONDS).build()
                val req = Request.Builder()
                    .url("http://127.0.0.1:$hubPort/exa.language_server_pb.LanguageServerService/$methodName")
                    .header("Content-Type", "application/proto")
                    .header("Connect-Protocol-Version", "1")
                    .header(authHeaderName(), csrf)
                    .post(body.toRequestBody("application/proto".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val bytes = resp.body?.bytes() ?: ByteArray(0)
                    if (resp.isSuccessful) return@runCatching bytes
                    val message = "Hub $methodName HTTP ${resp.code}: ${bytes.toString(Charsets.UTF_8).take(300)}"
                    // a restarted hub has a new CSRF value: read it again once before giving up
                    if ((resp.code == 401 || resp.code == 403) && attempt == 0) {
                        hubCsrf = null
                        lastError = IllegalStateException(message)
                    } else {
                        throw IllegalStateException(message)
                    }
                }
            }
            throw lastError ?: IllegalStateException("Hub $methodName did not answer")
        }
    }

    /** Starts the bridge if it is not up and waits for it. */
    private suspend fun awaitBridge(): Boolean {
        if (_status.value.state == BridgeState.RUNNING) return true
        ensureStarted()
        repeat(24) {
            if (_status.value.state == BridgeState.RUNNING) return true
            delay(250L)
        }
        return _status.value.state == BridgeState.RUNNING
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

    // ------------------------------------------------------------------ OAuth Logins

    /** Polls a CLI status endpoint until the bridge reports it installed (or gives up). */
    private suspend fun awaitCliInstalled(statusPath: String, attempts: Int = 45): Boolean {
        repeat(attempts) {
            val st = callBridge("GET", statusPath).getOrNull()
                ?.let { runCatching { JSONObject(it) }.getOrNull() }
            if (st?.optBoolean("installed", false) == true) return true
            delay(1000L)
        }
        return false
    }

    /** A device/verification code sits inside the instructions text or the URL query. */
    private fun extractUserCode(instructions: String, url: String): String? {
        Regex("([A-Z0-9]{4,8}-[A-Z0-9]{4,8})").find(instructions)?.value?.let { return it }
        runCatching {
            java.net.URI(url).query?.split("&")?.forEach { part ->
                val key = part.substringBefore("=", "")
                if (key == "user_code" || key == "code") {
                    return part.substringAfter("=", "").takeIf { it.isNotBlank() }
                }
            }
        }
        return null
    }

    suspend fun startAntiGravityOAuth(): Result<BridgeOAuthResult> {
        val cli = callBridge("GET", "/api/agy/cli").getOrNull()?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (cli?.optBoolean("installed", false) != true) {
            val install = callBridge("POST", "/api/agy/cli/install", "{}", timeoutSec = 120)
            if (install.isFailure && awaitCliInstalled("/api/agy/cli", attempts = 3).not()) {
                return Result.failure(
                    IllegalStateException("AntiGravity CLI could not be installed: ${install.exceptionOrNull()?.message}")
                )
            }
            awaitCliInstalled("/api/agy/cli")
        }
        // Make sure the hub is alive: the login URL comes from the hub process, not from the CLI.
        callBridge("POST", "/api/auth/start-login", "{}")

        var loginUrl = ""
        for (attempt in 0 until 60) {
            val raw = callBridge("GET", "/api/auth/login-url").getOrNull().orEmpty()
            val obj = runCatching { JSONObject(raw) }.getOrNull()
            val candidate = obj?.optString("loginUrl", "").orEmpty()
                .ifBlank { obj?.optString("url", "").orEmpty() }
            if (candidate.startsWith("http")) {
                loginUrl = candidate
                break
            }
            delay(500L)
        }
        if (loginUrl.isBlank()) {
            return Result.failure(
                IllegalStateException(
                    "AntiGravity Hub did not produce a login link. Restart the bridge from Settings → Providers, then try again."
                )
            )
        }
        _status.value = _status.value.copy(lastAuthUrl = loginUrl)
        scope.launch {
            repeat(60) {
                delay(2000L)
                refreshAgyAccounts()
                if (_status.value.agyAccountsSummary.isNotBlank() &&
                    !_status.value.agyAccountsSummary.contains("Signed out", true)
                ) return@launch
            }
        }
        return Result.success(
            BridgeOAuthResult(
                tool = "agy",
                url = loginUrl,
                message = "Finish the Google sign-in in your browser, then come back. This dialog closes by itself."
            )
        )
    }

    suspend fun startCodexOAuth(): Result<BridgeOAuthResult> {
        val st = callBridge("GET", "/api/codex/status").getOrNull()?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (st?.optBoolean("installed", false) != true) {
            val install = callBridge("POST", "/api/codex/cli/install", "{}", timeoutSec = 120)
            if (install.isFailure && !awaitCliInstalled("/api/codex/status", attempts = 3)) {
                return Result.failure(
                    IllegalStateException("Codex CLI could not be installed: ${install.exceptionOrNull()?.message}")
                )
            }
            if (!awaitCliInstalled("/api/codex/status")) {
                return Result.failure(IllegalStateException("Codex CLI is still installing. Try again in a minute."))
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
            val install = callBridge("POST", "/api/opencode/cli/install", "{}", timeoutSec = 120)
            if (install.isFailure && !awaitCliInstalled("/api/opencode/status", attempts = 3)) {
                return Result.failure(
                    IllegalStateException("OpenCode CLI could not be installed: ${install.exceptionOrNull()?.message}")
                )
            }
            if (!awaitCliInstalled("/api/opencode/status")) {
                return Result.failure(IllegalStateException("OpenCode is still installing. Try again in a minute."))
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
        callBridge("POST", "/api/opencode/start", "{}")
        val body = JSONObject().apply {
            put("methodID", methodId)
            put("label", "PocketHF")
        }.toString()
        return callBridge("POST", "/api/opencode/x/integration/$integrationId/connect/oauth", body).mapCatching { raw ->
            val obj = JSONObject(raw)
            val data = obj.optJSONObject("data") ?: obj
            val url = data.optString("url", "").ifBlank { data.optString("verification_uri", "") }
            val instructions = data.optString("instructions", "")
            val code = data.optString("user_code", "")
                .ifBlank { extractUserCode(instructions, url).orEmpty() }
                .ifBlank { data.optString("code", "") }
                .ifBlank { null }
            val attemptId = data.optString("attemptID", "").ifBlank { data.optString("id", "") }.ifBlank { null }
            val mode = data.optString("mode", "auto").ifBlank { "auto" }
            val paste = data.optBoolean("paste", false) || mode == "code"
            val redirectUri = data.optString("redirect_uri", "")
                .ifBlank { runCatching { java.net.URI(url).query.orEmpty() }.getOrDefault("") }
            val returnsToLoopback = listOf("127.0.0.1", "localhost", "::1").any {
                redirectUri.contains(it, ignoreCase = true)
            }
            if (url.isBlank()) throw IllegalStateException("OpenCode OAuth did not return a URL: $raw")
            _status.value = _status.value.copy(lastAuthUrl = url)
            if (attemptId != null) {
                scope.launch {
                    repeat(60) {
                        delay(2000L)
                        val stRaw = callBridge("GET", "/api/opencode/x/integration/$integrationId/connect/oauth/$attemptId").getOrNull()
                        val stObj = stRaw?.let { runCatching { JSONObject(it) }.getOrNull() }
                        val stData = stObj?.optJSONObject("data") ?: stObj
                        when (stData?.optString("status")) {
                            "complete" -> {
                                refreshOpenCodeStatus()
                                return@launch
                            }
                            "failed" -> {
                                _status.value = _status.value.copy(
                                    openCodeAccountSummary = stData.optString("message").ifBlank { "Sign-in failed" }
                                )
                                return@launch
                            }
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
                message = instructions.ifBlank {
                    if (code != null) "Open the link and enter the code shown above."
                    else if (returnsToLoopback) "Sign in, then paste the address the browser lands on if the page cannot load."
                    else "Finish the sign-in in your browser; this dialog can be closed once connected."
                },
                mode = mode,
                paste = paste,
                returnsToLoopback = returnsToLoopback
            )
        }
    }

    suspend fun completeOpenCodeOAuth(integrationId: String, attemptId: String, code: String): Result<Unit> {
        val body = JSONObject().apply { put("code", code) }.toString()
        return callBridge("POST", "/api/opencode/x/integration/$integrationId/connect/oauth/$attemptId/complete", body)
            .map { Unit }
            .also { if (it.isSuccess) refreshOpenCodeStatus() }
    }

    suspend fun forwardOpenCodeOAuthCallback(callbackUrl: String): Result<Unit> {
        val body = JSONObject().apply { put("url", callbackUrl.trim()) }.toString()
        return callBridge("POST", "/api/opencode/oauth-callback", body).mapCatching { raw ->
            val obj = runCatching { JSONObject(raw) }.getOrNull()
            if (obj?.optBoolean("success", false) == false) {
                throw IllegalStateException(obj.optString("error").ifBlank { "The sign-in callback was rejected." })
            }
            Unit
        }.also { if (it.isSuccess) refreshOpenCodeStatus() }
    }

    suspend fun startClaudeOAuth(): Result<BridgeOAuthResult> {
        val st = callBridge("GET", "/api/claude/status").getOrNull()?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (st?.optBoolean("installed", false) != true) {
            val install = callBridge("POST", "/api/claude/cli/install", "{}", timeoutSec = 120)
            if (install.isFailure && !awaitCliInstalled("/api/claude/status", attempts = 3)) {
                return Result.failure(
                    IllegalStateException("Claude CLI could not be installed: ${install.exceptionOrNull()?.message}")
                )
            }
            if (!awaitCliInstalled("/api/claude/status")) {
                return Result.failure(IllegalStateException("Claude CLI is still installing. Try again in a minute."))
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
        var sessionId = openCodeSessions[conversationId]
            ?: storedSession("opencode_session", conversationId) { "pockethf_$conversationId" }
                .also { openCodeSessions[conversationId] = it }
        var created = prefs.getBoolean("opencode_created_" + sessionId, false)

        suspend fun ensureSession(forceNew: Boolean) {
            if (created && !forceNew) return
            if (forceNew) {
                openCodeSessions.remove(conversationId)
                prefs.edit().remove("opencode_created_" + sessionId).apply()
                sessionId = "pockethf_${conversationId}_${System.currentTimeMillis().toString(36)}"
                prefs.edit().putString("opencode_session_$conversationId", sessionId).apply()
                openCodeSessions[conversationId] = sessionId
            }
            val createBody = JSONObject().apply {
                put("id", sessionId)
                if (modelId.contains("/")) {
                    val parts = modelId.split("/", limit = 2)
                    put("model", JSONObject().apply {
                        put("providerID", parts[0])
                        put("modelID", parts[1])
                    })
                }
            }.toString()
            callBridge("POST", "/api/opencode/x/session", createBody).getOrThrow()
            prefs.edit().putBoolean("opencode_created_" + sessionId, true).apply()
            created = true
        }

        ensureSession(false)
        val msgId = "msg_${UUID.randomUUID().toString().take(12)}"
        val promptBody = JSONObject().apply {
            put("id", msgId)
            put("text", promptText)
        }.toString()
        val sentAt = System.currentTimeMillis()
        val sent = callBridge("POST", "/api/opencode/x/session/$sessionId/prompt", promptBody, timeoutSec = 120)
        if (sent.isFailure) {
            // the OpenCode server was restarted (or its sessions were cleared): start a fresh one and send again
            ensureSession(true)
            callBridge("POST", "/api/opencode/x/session/$sessionId/prompt", promptBody, timeoutSec = 120).getOrThrow()
        }

        var emitted = ""
        var idle = 0
        repeat(240) {
            delay(500L)
            val raw = callBridge("GET", "/api/opencode/x/session/$sessionId/message?limit=20&order=desc").getOrNull()
            val arr = raw?.let { runCatching { JSONObject(it).optJSONArray("data") }.getOrNull() }
            if (arr == null) {
                idle++
                if (emitted.isNotBlank() && idle >= 6) return
                return@repeat
            }
            var moved = false
            for (i in 0 until arr.length()) {
                val msg = arr.optJSONObject(i) ?: continue
                val info = msg.optJSONObject("info") ?: msg
                if (info.optString("role") != "assistant") continue
                // only this prompt's reply: not the previous turn's, which a fresh list would otherwise repeat
                val created = info.optJSONObject("time")?.optLong("created", 0L) ?: 0L
                val parent = info.optString("parentID", "")
                if (parent != msgId && (created <= 0L || created < sentAt - 3000L)) continue
                val parts = msg.optJSONArray("parts") ?: JSONArray()
                val textSb = StringBuilder()
                for (p in 0 until parts.length()) {
                    val part = parts.optJSONObject(p) ?: continue
                    if (part.optString("type") == "text") textSb.append(part.optString("text", ""))
                }
                val full = textSb.toString()
                if (full.length > emitted.length && full.startsWith(emitted)) {
                    onChunk(full.substring(emitted.length))
                    emitted = full
                    moved = true
                }
                val completed = info.optJSONObject("time")?.optLong("completed", 0L) ?: 0L
                val finish = info.optString("finish", "")
                if (emitted.isNotBlank() && (completed > 0L || finish.isNotBlank())) return
                break
            }
            idle = if (moved) 0 else idle + 1
            if (emitted.isNotBlank() && idle >= 8) return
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
        val threadId = codexThreads[conversationId]
            ?: prefs.getString("codex_thread_$conversationId", null)?.takeIf { it.isNotBlank() }
                ?.also { codexThreads[conversationId] = it }
            ?: run {
                val startRaw = callBridge("POST", "/api/codex/rpc", """{"method":"thread/start","params":{}}""").getOrThrow()
                val tid = JSONObject(startRaw).optJSONObject("result")?.optJSONObject("thread")?.optString("id").orEmpty()
                if (tid.isBlank()) throw IllegalStateException("Codex thread/start failed: $startRaw")
                codexThreads[conversationId] = tid
                prefs.edit().putString("codex_thread_$conversationId", tid).apply()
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
        var lostReads = 0
        repeat(160) {
            delay(500L)
            val readRaw = callBridge(
                "POST",
                "/api/codex/rpc",
                JSONObject().apply {
                    put("method", "thread/read")
                    put("params", JSONObject().put("threadId", threadId))
                }.toString()
            ).getOrNull()
            if (readRaw == null) {
                lostReads++
                if (lostReads >= 10 && emitted.isBlank()) {
                    // the app-server restarted and forgot the thread: the next message starts a new one
                    codexThreads.remove(conversationId)
                    prefs.edit().remove("codex_thread_$conversationId").apply()
                    throw IllegalStateException("Codex lost this chat (the harness restarted). Send the message again to start a new thread.")
                }
                return@repeat
            }
            lostReads = 0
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
        if (!awaitBridge()) throw IllegalStateException(_status.value.message)
        // the bridge only accepts a UUID as a session id; one per PocketHF conversation, kept across restarts
        val sid = storedSession("claude_session", conversationId) { UUID.randomUUID().toString() }
        val done = CompletableDeferred<Unit>()
        val chunks = Channel<String>(Channel.UNLIMITED)
        val pump = scope.launch {
            for (chunk in chunks) onChunk(chunk)
        }
        val url = buildString {
            append("ws://127.0.0.1:$bridgePort/api/claude/session?id=")
            append(URLEncoder.encode(sid, "UTF-8"))
            append("&since=-1")
            if (modelId.isNotBlank()) {
                append("&model=").append(URLEncoder.encode(modelId, "UTF-8"))
            }
            append("&permission_mode=bypassPermissions")
        }
        val req = Request.Builder().url(url).header(authHeaderName(), "1").build()
        val wsClient = okHttpClient.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).build()
        var sawDelta = false
        val ws = wsClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val frame = JSONObject().apply {
                    put("type", "user")
                    put("uuid", UUID.randomUUID().toString())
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
                        if (chunk.isNotEmpty()) {
                            sawDelta = true
                            chunks.trySend(chunk)
                        }
                    }
                    "assistant" -> {
                        // the same text again, whole, after its deltas: only used when no delta came through
                        if (sawDelta) return
                        val content = obj.optJSONObject("message")?.optJSONArray("content") ?: return
                        for (i in 0 until content.length()) {
                            val block = content.optJSONObject(i) ?: continue
                            if (block.optString("type") == "text") {
                                val t = block.optString("text", "")
                                if (t.isNotEmpty()) chunks.trySend(t)
                            }
                        }
                    }
                    "result" -> if (!done.isCompleted) done.complete(Unit)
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
            withTimeout(300_000L) { done.await() }
        } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
            throw IllegalStateException("Claude took too long to answer. Sign in with Claude in Settings and try again.")
        } finally {
            ws.close(1000, null)
            chunks.close()
            pump.join()
        }
    }

    suspend fun sendAntiGravityPrompt(
        conversationId: Long,
        promptText: String,
        onChunk: suspend (String) -> Unit
    ) {
        if (!awaitBridge()) throw IllegalStateException(_status.value.message)

        val cascadeId = agyCascades[conversationId]
            ?: prefs.getString("agy_cascade_$conversationId", null)?.takeIf { it.isNotBlank() }
                ?.also { agyCascades[conversationId] = it }
            ?: run {
                // StartCascadeRequest: cascade_id (7), source (4) = CORTEX_TRAJECTORY_SOURCE_CASCADE_CLIENT
                val wanted = UUID.randomUUID().toString()
                val body = BridgeProto.Writer()
                    .string(7, wanted)
                    .varint(4, 1)
                    .toByteArray()
                val reply = callHubProto("StartCascade", body).getOrThrow()
                val started = BridgeProto.string(BridgeProto.parse(reply), 1).ifBlank { wanted }
                agyCascades[conversationId] = started
                prefs.edit().putString("agy_cascade_$conversationId", started).apply()
                started
            }

        // SendUserCascadeMessageRequest: cascade_id (1), items (2), delivery_strategy (22) = NEXT_INVOCATION
        val userItem = BridgeProto.Writer().string(1, promptText).toByteArray()
        val sendBody = BridgeProto.Writer()
            .string(1, cascadeId)
            .message(2, userItem)
            .varint(22, 1)
            .toByteArray()

        // how many steps the chat already had: everything after that belongs to this prompt
        val baseline = readAgySteps(cascadeId).size
        callHubProto("SendUserCascadeMessage", sendBody).getOrThrow()

        var emitted = ""
        var idle = 0
        repeat(240) {
            delay(500L)
            val steps = readAgySteps(cascadeId)
            val turn = if (steps.size > baseline) steps.subList(baseline, steps.size) else emptyList()
            if (turn.isEmpty()) {
                idle++
                if (emitted.isNotBlank() && idle >= 10) return
                return@repeat
            }
            val texts = ArrayList<String>(turn.size)
            for (step in turn) {
                val planner = BridgeProto.message(step, 20) ?: continue
                val text = BridgeProto.string(planner, 8).ifBlank { BridgeProto.string(planner, 1) }
                if (text.isNotBlank()) texts.add(text.trim())
            }
            val full = texts.joinToString("\n\n")
            var moved = false
            if (full.length > emitted.length && full.startsWith(emitted)) {
                onChunk(full.substring(emitted.length))
                emitted = full
                moved = true
            }
            idle = if (moved) 0 else idle + 1
            // FINISH is the trajectory's last step, so only the newest step marks this turn as done
            val finished = BridgeProto.long(turn.last(), 1) == 2L
            if (finished && emitted.isNotBlank()) return
            if (emitted.isNotBlank() && idle >= 8) return
        }
        if (emitted.isBlank()) {
            throw IllegalStateException("AntiGravity did not return a response. Sign in with AntiGravity in Settings.")
        }
    }

    /** The trajectory steps of one agy chat, oldest first (the bridge answers the hub's protobuf). */
    private suspend fun readAgySteps(cascadeId: String): List<List<BridgeProto.Field>> {
        val raw = callBridgeBytes(
            "/api/agy/step?cascade=${URLEncoder.encode(cascadeId, "UTF-8")}&index=0"
        ).getOrNull() ?: return emptyList()
        return BridgeProto.messageAll(BridgeProto.parse(raw), 1)
    }
}
