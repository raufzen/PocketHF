package com.localhf.chat.crash

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Process
import com.localhf.chat.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Uncaught exception interceptor that writes a sanitized crash report to app storage and
 * launches [CrashActivity] in a separate `:crash` process so recovery works reliably.
 */
object CrashHandler {
    private const val CRASH_PROCESS_SUFFIX = ":crash"
    private const val MAX_REPORT_CHARS = 120_000
    private val breadcrumbs = ArrayDeque<String>()

    fun isCrashProcess(context: Context): Boolean = processName(context).endsWith(CRASH_PROCESS_SUFFIX)

    fun reportFile(context: Context): File = File(context.filesDir, "crash/last_crash.txt")

    fun recordBreadcrumb(message: String) {
        synchronized(breadcrumbs) {
            if (breadcrumbs.size >= 25) breadcrumbs.removeFirst()
            val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            breadcrumbs.addLast("[$time] $message")
        }
    }

    fun install(app: Application) {
        if (isCrashProcess(app)) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                recordBreadcrumb("Resumed ${activity.javaClass.simpleName}")
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val launched = runCatching {
                val report = buildSanitizedReport(app, thread, error)
                reportFile(app).apply { parentFile?.mkdirs() }.writeText(report)
                app.startActivity(
                    Intent(app, CrashActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
            }.isSuccess

            if (!launched) {
                previous?.uncaughtException(thread, error)
                return@setDefaultUncaughtExceptionHandler
            }
            Process.killProcess(Process.myPid())
            exitProcess(10)
        }
    }

    fun readLastCrashReport(context: Context): String? =
        reportFile(context).takeIf { it.isFile }?.readText()?.take(MAX_REPORT_CHARS)

    fun clearLastCrashReport(context: Context) {
        reportFile(context).delete()
    }

    fun scrubSecrets(raw: String): String {
        return raw
            .replace(Regex("(AIza[0-9A-Za-z_-]{20,})"), "AIza***REDACTED***")
            .replace(Regex("(hf_[0-9A-Za-z]{16,})"), "hf_***REDACTED***")
            .replace(Regex("(ghp_[0-9A-Za-z]{16,}|github_pat_[0-9A-Za-z_]{16,})"), "gh_***REDACTED***")
            .replace(Regex("(sk-[0-9A-Za-z_-]{16,})"), "sk-***REDACTED***")
            .replace(Regex("(Bearer\\s+)[A-Za-z0-9._-]+", RegexOption.IGNORE_CASE), "$1***REDACTED***")
    }

    private fun buildSanitizedReport(context: Context, thread: Thread, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val crumbs = synchronized(breadcrumbs) { breadcrumbs.joinToString("\n") }
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        val raw = buildString {
            appendLine("=== PocketHF Crash Report ===")
            appendLine("Time: $stamp")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
            appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
            appendLine("Thread: ${thread.name}")
            if (crumbs.isNotBlank()) {
                appendLine("\n--- Breadcrumbs ---")
                appendLine(crumbs)
            }
            appendLine("\n--- Exception ---")
            appendLine(trace)
        }
        return scrubSecrets(raw).take(MAX_REPORT_CHARS)
    }

    private fun processName(context: Context): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Application.getProcessName()
        else runCatching { File("/proc/self/cmdline").readText().trimEnd('\u0000') }.getOrDefault(context.packageName)
}
