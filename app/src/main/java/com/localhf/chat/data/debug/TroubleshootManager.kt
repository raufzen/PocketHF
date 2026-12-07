package com.localhf.chat.data.debug

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.localhf.chat.BuildConfig
import com.localhf.chat.crash.CrashHandler
import com.localhf.chat.data.device.DeviceAccessMode
import com.localhf.chat.data.device.RootShell
import com.localhf.chat.data.device.ShizukuShell
import com.localhf.chat.data.linux.LinuxEnvironmentManager
import com.localhf.chat.data.linux.LinuxInstallState
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.model.HfModelUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

enum class CheckSeverity { OK, INFO, WARN, ERROR }

data class DiagnosticCheck(
    val title: String,
    val severity: CheckSeverity,
    val summary: String,
    val advice: String = ""
)

data class TroubleshootReport(
    val checks: List<DiagnosticCheck>,
    val shareableText: String
)

/**
 * Runs on-demand diagnostics across device resources, Hugging Face reachability, cloud providers,
 * Linux sandbox, Root/Shizuku readiness, and crash history.
 */
object TroubleshootManager {

    suspend fun runDiagnostics(
        context: Context,
        settings: AppSettings,
        modelsDir: File,
        localModelCount: Int,
        linuxManager: LinuxEnvironmentManager,
        okHttpClient: OkHttpClient
    ): TroubleshootReport = withContext(Dispatchers.IO) {
        val checks = mutableListOf<DiagnosticCheck>()

        // 1. Hardware & Storage
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val freeBytes = modelsDir.usableSpace
        checks += DiagnosticCheck(
            title = "Device Memory & Storage",
            severity = if (freeBytes < 1_000_000_000L) CheckSeverity.WARN else CheckSeverity.OK,
            summary = "RAM: ${HfModelUtils.formatBytes(memInfo.totalMem)} (${HfModelUtils.formatBytes(memInfo.availMem)} free) • Disk free: ${HfModelUtils.formatBytes(freeBytes)}",
            advice = if (freeBytes < 1_000_000_000L) "Free up storage before downloading larger GGUF models." else ""
        )

        // 2. Network & Hugging Face reachability
        val online = isOnline(context)
        val hfReachable = if (online) {
            runCatching {
                val req = Request.Builder().url("https://huggingface.co/api/models?limit=1").head().build()
                okHttpClient.newCall(req).execute().use { it.code in 200..399 }
            }.getOrDefault(false)
        } else false

        checks += DiagnosticCheck(
            title = "Network & Hugging Face Hub",
            severity = when {
                !online -> CheckSeverity.WARN
                hfReachable -> CheckSeverity.OK
                else -> CheckSeverity.ERROR
            },
            summary = when {
                !online -> "Device is offline (Local GGUF inference still works offline)"
                hfReachable -> "Connected • Hugging Face API reachable"
                else -> "Internet active, but huggingface.co did not respond cleanly"
            },
            advice = if (online && !hfReachable) "Check VPN/DNS or add an optional HF token if rate-limited." else ""
        )

        // 3. Local Models & Active Engine
        checks += DiagnosticCheck(
            title = "AI Engine & Models",
            severity = if (localModelCount > 0 || settings.geminiApiKeys.isNotEmpty()) CheckSeverity.OK else CheckSeverity.WARN,
            summary = "Active: ${settings.activeProvider.displayName} • Local GGUFs: $localModelCount • Gemini keys: ${settings.geminiApiKeys.size} • Raw mode: ${if (settings.rawPromptMode) "ON" else "OFF"}",
            advice = if (localModelCount == 0 && settings.geminiApiKeys.isEmpty()) "Download a Starter/Uncensored GGUF model or add a Gemini key." else ""
        )

        // 4. Linux Sandbox
        val linuxState = linuxManager.installState.value
        checks += DiagnosticCheck(
            title = "Workspace & Linux Sandbox",
            severity = when (linuxState) {
                is LinuxInstallState.Installed -> CheckSeverity.OK
                is LinuxInstallState.Error -> CheckSeverity.ERROR
                else -> CheckSeverity.INFO
            },
            summary = when (linuxState) {
                is LinuxInstallState.Installed -> "Rootfs installed (${linuxState.sizeLabel})"
                is LinuxInstallState.Error -> "Rootfs error: ${linuxState.message}"
                else -> "Not installed (built-in Android shell active)"
            }
        )

        // 5. Root & Shizuku Status
        ShizukuShell.refresh()
        val shz = ShizukuShell.status.value
        val root = RootShell.status.value
        val activeAccess = DeviceAccessMode.fromKey(settings.deviceAccessMode)
        checks += DiagnosticCheck(
            title = "Device Access (Shizuku & Root)",
            severity = if (shz.ready || root.check == RootShell.CheckState.GRANTED || activeAccess == DeviceAccessMode.SANDBOX) CheckSeverity.OK else CheckSeverity.WARN,
            summary = "Mode: ${activeAccess.label} • Shizuku: ${if (shz.ready) "Ready (${shz.userLabel})" else if (shz.running) "Running (grant needed)" else if (shz.installed) "Stopped" else "Not installed"} • Root: ${root.check.name}",
            advice = if (activeAccess != DeviceAccessMode.SANDBOX && !shz.ready && root.check != RootShell.CheckState.GRANTED) {
                "Configure Shizuku or tap Test Root in Settings → Device Access."
            } else ""
        )

        // 6. Crash Logs
        val crash = CrashHandler.readLastCrashReport(context)
        checks += DiagnosticCheck(
            title = "Recent Crash Log",
            severity = if (crash != null) CheckSeverity.WARN else CheckSeverity.OK,
            summary = if (crash != null) "Captured crash log (${crash.lines().firstOrNull() ?: "present"})" else "No uncaught crashes recorded"
        )

        val reportText = buildString {
            appendLine("PocketHF Diagnostics Report")
            appendLine("App: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})")
            appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
            appendLine()
            checks.forEach { c ->
                appendLine("[${c.severity}] ${c.title}: ${c.summary}")
                if (c.advice.isNotBlank()) appendLine("   Fix: ${c.advice}")
            }
        }
        TroubleshootReport(checks = checks, shareableText = CrashHandler.scrubSecrets(reportText))
    }

    private fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
