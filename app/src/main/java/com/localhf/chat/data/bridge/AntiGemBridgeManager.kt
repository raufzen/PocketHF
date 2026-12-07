package com.localhf.chat.data.bridge

import android.content.Context
import com.localhf.chat.data.linux.LinuxEnvironmentManager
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
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

enum class BridgeState { STOPPED, STARTING, RUNNING, UNAVAILABLE, ERROR }

data class BridgeStatusInfo(
    val state: BridgeState = BridgeState.STOPPED,
    val port: Int = 12345,
    val message: String = "Not started",
    val agyAccountsSummary: String = "",
    val lastAuthUrl: String? = null
)

/**
 * Launches and communicates with AntiGem's bundled Go bridge (`libagy_bridge.so` in nativeLibraryDir),
 * enabling AntiGravity (`agy`), Codex, OpenCode, and Claude install & OAuth flows inside PocketHF.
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
                    refreshAgyAccounts()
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

    suspend fun callBridge(method: String, path: String, jsonBody: String? = null): Result<String> =
        withContext(Dispatchers.IO) {
            if (_status.value.state != BridgeState.RUNNING) {
                ensureStarted()
                repeat(20) {
                    if (_status.value.state == BridgeState.RUNNING) return@repeat
                    delay(200L)
                }
            }
            if (_status.value.state != BridgeState.RUNNING) {
                return@withContext Result.failure(IllegalStateException(_status.value.message))
            }
            runCatching {
                val client = okHttpClient.newBuilder().readTimeout(45, TimeUnit.SECONDS).build()
                val reqBuilder = Request.Builder()
                    .url("http://127.0.0.1:$bridgePort$path")
                    .header(authHeaderName(), "1")
                if (method == "POST") {
                    val body = (jsonBody ?: "{}").toRequestBody("application/json".toMediaType())
                    reqBuilder.post(body)
                } else {
                    reqBuilder.get()
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}: $bodyStr")
                    bodyStr
                }
            }
        }

    suspend fun refreshAgyAccounts() {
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

    suspend fun startAntiGravityOAuth(): Result<String> {
        callBridge("POST", "/api/agy/cli/install")
        val urlRes = callBridge("GET", "/api/auth/login-url")
        if (urlRes.isSuccess) {
            val raw = urlRes.getOrThrow()
            val url = runCatching { JSONObject(raw).optString("url") }.getOrDefault("").ifBlank { raw }
            if (url.startsWith("http")) {
                _status.value = _status.value.copy(lastAuthUrl = url)
                return Result.success(url)
            }
        }
        return callBridge("POST", "/api/auth/start-login", "{}").map { raw ->
            val url = runCatching { JSONObject(raw).optString("url") }.getOrDefault("").ifBlank { raw }
            if (url.startsWith("http")) _status.value = _status.value.copy(lastAuthUrl = url)
            url
        }
    }

    suspend fun startClaudeOAuth(): Result<String> {
        callBridge("POST", "/api/claude/cli/install")
        return callBridge("POST", "/api/claude/auth/login", """{"method":"claudeai"}""").map { raw ->
            val obj = runCatching { JSONObject(raw) }.getOrNull()
            val url = obj?.optString("automaticUrl")?.ifBlank { obj.optString("manualUrl") }.orEmpty()
            if (url.startsWith("http")) {
                _status.value = _status.value.copy(lastAuthUrl = url)
                url
            } else raw
        }
    }

    suspend fun installCodexViaBridge(): Result<String> =
        callBridge("POST", "/api/codex/cli/install")

    suspend fun installOpenCodeViaBridge(): Result<String> =
        callBridge("POST", "/api/opencode/cli/install")
}
