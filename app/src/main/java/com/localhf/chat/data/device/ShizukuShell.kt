package com.localhf.chat.data.device

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.ParcelFileDescriptor
import com.localhf.chat.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.resume

/**
 * Manages Shizuku binder discovery, permission request dialogs, and shell command execution
 * via [DeviceShellService].
 */
object ShizukuShell {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val DOWNLOAD_URL = "https://shizuku.rikka.app/download/"
    private const val PERMISSION_REQUEST_CODE = 4321

    data class Status(
        val installed: Boolean = false,
        val running: Boolean = false,
        val tooOld: Boolean = false,
        val granted: Boolean = false,
        val denied: Boolean = false,
        val uid: Int = -1,
        val version: Int = 0
    ) {
        val ready: Boolean get() = running && !tooOld && granted
        val userLabel: String
            get() = when (uid) {
                0 -> "root (uid 0)"
                2000 -> "shell (uid 2000)"
                -1 -> "unknown"
                else -> "uid $uid"
            }
    }

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    private lateinit var appContext: Context
    private val bindLock = Mutex()
    @Volatile private var service: IBinder? = null
    private var connection: ServiceConnection? = null

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        runCatching {
            Shizuku.addBinderReceivedListenerSticky { refresh() }
            Shizuku.addBinderDeadListener {
                service = null
                refresh()
            }
            Shizuku.addRequestPermissionResultListener { requestCode, grantResult ->
                if (requestCode == PERMISSION_REQUEST_CODE) {
                    refresh(denied = grantResult != PackageManager.PERMISSION_GRANTED)
                }
            }
        }
        refresh()
    }

    fun isInstalled(context: Context = appContext): Boolean =
        runCatching { context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0); true }.getOrDefault(false)

    fun refresh(denied: Boolean? = null) {
        if (!::appContext.isInitialized) return
        val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val tooOld = running && runCatching { Shizuku.isPreV11() }.getOrDefault(false)
        val usable = running && !tooOld
        val granted = usable && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        _status.value = Status(
            installed = isInstalled(),
            running = running,
            tooOld = tooOld,
            granted = granted,
            denied = !granted && (denied ?: _status.value.denied),
            uid = if (usable) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1,
            version = if (usable) runCatching { Shizuku.getVersion() }.getOrDefault(0) else 0
        )
    }

    fun requestPermission(): Boolean {
        refresh(denied = false)
        val s = _status.value
        if (!s.running || s.tooOld) return false
        if (s.granted) return true
        return runCatching {
            Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
            true
        }.getOrDefault(false)
    }

    fun openShizukuApp(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        val intent = (launch ?: Intent(Intent.ACTION_VIEW, Uri.parse(DOWNLOAD_URL)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun notReadyMessage(): String? {
        refresh()
        val s = _status.value
        return when {
            !s.installed -> "Shizuku app is not installed. Install Shizuku or switch Device Access mode."
            !s.running -> "Shizuku service is not running. Open Shizuku and start the service first."
            s.tooOld -> "Installed Shizuku version is too old (< v11). Please update Shizuku."
            !s.granted -> "Shizuku permission not granted yet. Tap Grant Shizuku Permission in Settings → Device Access."
            else -> null
        }
    }

    private fun serviceArgs(): Shizuku.UserServiceArgs {
        val updated = runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).lastUpdateTime
        }.getOrDefault(0L)
        return Shizuku.UserServiceArgs(ComponentName(appContext.packageName, DeviceShellService::class.java.name))
            .tag("pockethf_shell")
            .processNameSuffix("device_shell")
            .daemon(false)
            .debuggable(BuildConfig.DEBUG)
            .version(((updated / 1000L) % Int.MAX_VALUE).toInt())
    }

    private suspend fun helper(): IBinder = bindLock.withLock {
        service?.takeIf { it.pingBinder() }?.let { return it }
        notReadyMessage()?.let { throw IllegalStateException(it) }
        val binder = withTimeoutOrNull(20_000L) {
            suspendCancellableCoroutine<IBinder> { cont ->
                val conn = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, b: IBinder?) {
                        if (b == null || !b.pingBinder()) return
                        service = b
                        if (cont.isActive) cont.resume(b)
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        service = null
                    }
                }
                connection = conn
                Handler(Looper.getMainLooper()).post {
                    runCatching { Shizuku.bindUserService(serviceArgs(), conn) }
                        .onFailure { e ->
                            if (cont.isActive) {
                                cont.resumeWith(Result.failure(IllegalStateException("Shizuku bind failed: ${e.message}")))
                            }
                        }
                }
            }
        }
        binder ?: throw IllegalStateException("Shizuku helper timed out after 20s. Restart Shizuku and retry.")
    }

    suspend fun startCommand(script: String): DeviceAccess.RunningCommand = withContext(Dispatchers.IO) {
        val b = helper()
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        val (id, fds) = try {
            data.writeInterfaceToken(DeviceShellService.DESCRIPTOR)
            data.writeString(script)
            b.transact(DeviceShellService.TRANSACTION_RUN, data, reply, 0)
            reply.readException()
            val runId = reply.readInt()
            val pipes = reply.createTypedArray(ParcelFileDescriptor.CREATOR)
                ?: throw IllegalStateException("Shizuku helper returned no IPC pipes")
            runId to pipes
        } finally {
            data.recycle()
            reply.recycle()
        }

        val statusPipe = ParcelFileDescriptor.AutoCloseInputStream(fds[2])
        object : DeviceAccess.RunningCommand {
            override val input: OutputStream = ParcelFileDescriptor.AutoCloseOutputStream(fds[0])
            override val output: InputStream = ParcelFileDescriptor.AutoCloseInputStream(fds[1])
            override fun waitFor(): Int = statusPipe.use { it.bufferedReader().readLine()?.trim()?.toIntOrNull() ?: -1 }
            override fun kill() {
                val d = Parcel.obtain()
                val r = Parcel.obtain()
                try {
                    d.writeInterfaceToken(DeviceShellService.DESCRIPTOR)
                    d.writeInt(id)
                    b.transact(DeviceShellService.TRANSACTION_KILL, d, r, 0)
                } catch (_: Exception) {
                } finally {
                    d.recycle()
                    r.recycle()
                }
            }
        }
    }
}
