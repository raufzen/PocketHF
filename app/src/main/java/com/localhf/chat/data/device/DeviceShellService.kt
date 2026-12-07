package com.localhf.chat.data.device

import android.os.Binder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.Parcelable
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Shizuku UserService binder executing opted-in shell commands in Shizuku's privileged shell process.
 * Kept strictly self-contained with zero Application/Context references.
 */
class DeviceShellService : Binder() {

    private class Running(val process: Process) {
        @Volatile var pid: Int = -1
    }

    private val running = ConcurrentHashMap<Int, Running>()
    private val nextId = AtomicInteger(1)

    init {
        attachInterface(null, DESCRIPTOR)
    }

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        when (code) {
            TRANSACTION_DESTROY -> {
                running.values.forEach { stopProcess(it) }
                exitProcess(0)
            }
            TRANSACTION_RUN -> {
                data.enforceInterface(DESCRIPTOR)
                val script = data.readString().orEmpty()
                try {
                    val (id, fds) = start(script)
                    reply?.writeNoException()
                    reply?.writeInt(id)
                    reply?.writeTypedArray(fds, Parcelable.PARCELABLE_WRITE_RETURN_VALUE)
                } catch (e: Exception) {
                    reply?.writeException(IllegalStateException(e.message ?: e.javaClass.simpleName))
                }
                return true
            }
            TRANSACTION_KILL -> {
                data.enforceInterface(DESCRIPTOR)
                running.remove(data.readInt())?.let { stopProcess(it) }
                reply?.writeNoException()
                return true
            }
            TRANSACTION_PING -> {
                data.enforceInterface(DESCRIPTOR)
                reply?.writeNoException()
                reply?.writeInt(android.os.Process.myUid())
                return true
            }
        }
        return super.onTransact(code, data, reply, flags)
    }

    private fun start(script: String): Pair<Int, Array<ParcelFileDescriptor>> {
        val process = ProcessBuilder("/system/bin/sh", "-c", "echo \$\$\n$script")
            .redirectErrorStream(true)
            .start()
        val run = Running(process)
        val id = nextId.getAndIncrement()
        running[id] = run

        val input = ParcelFileDescriptor.createPipe()
        val output = ParcelFileDescriptor.createPipe()
        val status = ParcelFileDescriptor.createPipe()

        thread(name = "pockethf-shz-in-$id", isDaemon = true) {
            try {
                ParcelFileDescriptor.AutoCloseInputStream(input[0]).use { it.copyTo(process.outputStream) }
            } catch (_: Exception) {
            } finally {
                runCatching { process.outputStream.close() }
            }
        }

        thread(name = "pockethf-shz-out-$id", isDaemon = true) {
            val stream = process.inputStream
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(output[1]).use { out ->
                    val first = readFirstLine(stream)
                    val pid = first.trim().toIntOrNull()
                    if (pid != null) {
                        run.pid = pid
                    } else if (first.isNotEmpty()) {
                        out.write((first + "\n").toByteArray())
                    }
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = stream.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        out.flush()
                    }
                }
            } catch (_: Exception) {
            } finally {
                runCatching { stream.close() }
            }
        }

        thread(name = "pockethf-shz-wait-$id", isDaemon = true) {
            val code = runCatching { process.waitFor() }.getOrDefault(-1)
            running.remove(id)
            runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(status[1]).bufferedWriter().use {
                    it.write(code.toString())
                }
            }
        }

        return id to arrayOf(input[1], output[0], status[0])
    }

    private fun stopProcess(run: Running) {
        val pid = run.pid
        if (pid > 0) runCatching { android.os.Process.killProcess(pid) }
        runCatching { run.process.destroyForcibly() }
    }

    private fun readFirstLine(stream: InputStream): String {
        val sb = StringBuilder()
        while (true) {
            val c = stream.read()
            if (c < 0 || c == '\n'.code) break
            sb.append(c.toChar())
        }
        return sb.toString()
    }

    companion object {
        const val DESCRIPTOR = "com.localhf.chat.data.device.DeviceShellService"
        const val TRANSACTION_DESTROY = 16777115 // Shizuku UserService destroy transaction
        const val TRANSACTION_RUN = FIRST_CALL_TRANSACTION + 1
        const val TRANSACTION_KILL = FIRST_CALL_TRANSACTION + 2
        const val TRANSACTION_PING = FIRST_CALL_TRANSACTION + 3
    }
}
