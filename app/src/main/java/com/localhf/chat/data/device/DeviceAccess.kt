package com.localhf.chat.data.device

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Timer
import kotlin.concurrent.schedule

enum class DeviceAccessMode(val key: String, val label: String) {
    SANDBOX("SANDBOX", "Workspace Sandbox"),
    SHIZUKU("SHIZUKU", "Shizuku"),
    ROOT("ROOT", "Root (su)");

    companion object {
        fun fromKey(key: String?): DeviceAccessMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: SANDBOX
    }
}

data class DeviceCommandResult(
    val exitCode: Int,
    val output: String
)

/**
 * Coordinates privileged command execution across opted-in Android backends ([ShizukuShell] / [RootShell]).
 */
object DeviceAccess {
    private const val MAX_OUTPUT_BYTES = 256 * 1024

    interface RunningCommand {
        val input: OutputStream
        val output: InputStream
        fun waitFor(): Int
        fun kill()
    }

    fun init(context: Context) {
        ShizukuShell.init(context)
        RootShell.init(context)
    }

    suspend fun runDeviceShell(
        mode: DeviceAccessMode,
        command: String,
        timeoutSeconds: Int = 30
    ): DeviceCommandResult = withContext(Dispatchers.IO) {
        if (mode == DeviceAccessMode.SANDBOX) {
            return@withContext DeviceCommandResult(-1, "Select Shizuku or Root mode in Settings → Device Access.")
        }
        val cleanCmd = command.trim()
        if (cleanCmd.isEmpty()) {
            return@withContext DeviceCommandResult(0, "")
        }

        if (mode == DeviceAccessMode.ROOT && RootShell.status.value.check == RootShell.CheckState.UNKNOWN) {
            RootShell.checkRootAccess()
        }
        val err = when (mode) {
            DeviceAccessMode.SHIZUKU -> ShizukuShell.notReadyMessage()
            DeviceAccessMode.ROOT -> RootShell.notReadyMessage()
            DeviceAccessMode.SANDBOX -> null
        }
        if (err != null) {
            return@withContext DeviceCommandResult(-1, err)
        }

        val running = try {
            when (mode) {
                DeviceAccessMode.SHIZUKU -> ShizukuShell.startCommand(cleanCmd)
                DeviceAccessMode.ROOT -> RootShell.startCommand(cleanCmd)
                DeviceAccessMode.SANDBOX -> error("Unreachable")
            }
        } catch (t: Throwable) {
            return@withContext DeviceCommandResult(-1, t.message ?: "Failed to start device command")
        }

        val timer = Timer(true)
        var timedOut = false
        timer.schedule(timeoutSeconds.coerceIn(5, 180) * 1000L) {
            timedOut = true
            running.kill()
        }

        try {
            runCatching { running.input.close() }
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = running.output.read(buf)
                if (n < 0) break
                val remaining = MAX_OUTPUT_BYTES - baos.size()
                if (remaining > 0) {
                    baos.write(buf, 0, n.coerceAtMost(remaining))
                }
            }
            val code = running.waitFor()
            val text = baos.toString(Charsets.UTF_8.name()).trimEnd().let {
                if (timedOut) "$it\n[Timed out after ${timeoutSeconds}s]" else it
            }
            DeviceCommandResult(if (timedOut) -1 else code, text)
        } finally {
            timer.cancel()
            runCatching { running.output.close() }
        }
    }
}
