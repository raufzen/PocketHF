package com.localhf.chat.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.localhf.chat.MainActivity
import com.localhf.chat.PocketHfApp
import com.localhf.chat.R
import com.localhf.chat.data.model.DownloadStatus
import com.localhf.chat.data.model.HfModelUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ModelDownloadService : Service() {

    companion object {
        private const val CHANNEL_ID = "pockethf_downloads"
        private const val NOTIF_ID = 1001
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var monitorJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initialNotif = buildNotification(
            title = "Preparing Hugging Face download…",
            text = "Connecting to Hugging Face Hub",
            progress = 0,
            indeterminate = true
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIF_ID,
                    initialNotif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIF_ID, initialNotif)
            }
        } catch (_: Throwable) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (monitorJob == null) {
            val manager = (application as PocketHfApp).downloadManager
            val nm = getSystemService(NotificationManager::class.java)
            monitorJob = scope.launch {
                manager.downloads.collectLatest { tasks ->
                    val active = tasks.values.firstOrNull {
                        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
                    }
                    if (active == null) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        val pct = (active.progress * 100).toInt().coerceIn(0, 100)
                        val progressText = if (active.totalBytes > 0L) {
                            "${HfModelUtils.formatBytes(active.downloadedBytes)} / ${HfModelUtils.formatBytes(active.totalBytes)}"
                        } else {
                            HfModelUtils.formatBytes(active.downloadedBytes)
                        }
                        val notif = buildNotification(
                            title = "Downloading ${active.displayName}",
                            text = "$pct% • $progressText",
                            progress = pct,
                            indeterminate = active.totalBytes <= 0L
                        )
                        nm.notify(NOTIF_ID, notif)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Model Downloads",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows progress for Hugging Face GGUF model downloads"
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(
        title: String,
        text: String,
        progress: Int,
        indeterminate: Boolean
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .build()
    }
}
