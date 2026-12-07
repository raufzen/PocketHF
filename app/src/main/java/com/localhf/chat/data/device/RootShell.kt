package com.localhf.chat.data.device

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/**
 * Opt-in Root (`su`) shell runner for Magisk / KernelSU / APatch devices.
 * Only checks or invokes `su` when the user explicitly requests Root verification or runs a Root command.
 */
object RootShell {
    private const val PREFS = "device_access_prefs"
    private const val KEY_ROOT_GRANTED = "root_granted"

    enum class CheckState { UNKNOWN, CHECKING, GRANTED, DENIED, NO_SU }

    data class Status(
        val check: CheckState = CheckState.UNKNOWN,
        val detail: String? = null
    )

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    private lateinit var appContext: Context

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ROOT_GRANTED, false)) {
            _status.value = Status(CheckState.GRANTED, "Previously granted")
        }
    }

    suspend fun checkRootAccess(): CheckState = withContext(Dispatchers.IO) {
        _status.value = Status(CheckState.CHECKING, "Waiting for su response…")
        val next = try {
            val process = ProcessBuilder("su", "-c", "id -u")
                .redirectErrorStream(true)
                .start()
            process.outputStream.close()
            val finished = process.waitFor(45, TimeUnit.SECONDS)
            val output = process.inputStream.bufferedReader().readText().trim()
            when {
                !finished -> {
                    process.destroyForcibly()
                    Status(CheckState.DENIED, "Timed out waiting for su manager approval.")
                }
                process.exitValue() == 0 && output.lineSequence().lastOrNull()?.trim() == "0" -> {
                    Status(CheckState.GRANTED, "Root verified (uid 0)")
                }
                else -> {
                    Status(CheckState.DENIED, output.ifBlank { "su exited with code ${process.exitValue()}" }.take(240))
                }
            }
        } catch (_: Exception) {
            Status(CheckState.NO_SU, "`su` binary not found or hidden by root manager.")
        }

        if (::appContext.isInitialized) {
            appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ROOT_GRANTED, next.check == CheckState.GRANTED)
                .apply()
        }
        _status.value = next
        next.check
    }

    fun notReadyMessage(): String? = when (_status.value.check) {
        CheckState.GRANTED -> null
        CheckState.CHECKING -> "Root check is still waiting for confirmation."
        CheckState.DENIED -> _status.value.detail ?: "Root access was denied."
        CheckState.NO_SU -> _status.value.detail ?: "`su` not found on device."
        CheckState.UNKNOWN -> "Root access not checked yet. Tap Test Root in Settings → Device Access."
    }

    fun startCommand(script: String): DeviceAccess.RunningCommand {
        val process = ProcessBuilder("su", "-c", script)
            .redirectErrorStream(true)
            .start()
        return object : DeviceAccess.RunningCommand {
            override val input: OutputStream = process.outputStream
            override val output: InputStream = process.inputStream
            override fun waitFor(): Int = process.waitFor()
            override fun kill() {
                process.destroyForcibly()
            }
        }
    }
}
