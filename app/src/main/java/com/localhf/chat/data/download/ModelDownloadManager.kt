package com.localhf.chat.data.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.localhf.chat.data.local.LocalModelDao
import com.localhf.chat.data.local.LocalModelEntity
import com.localhf.chat.data.local.SettingsDataStore
import com.localhf.chat.data.model.DownloadStatus
import com.localhf.chat.data.model.DownloadTaskState
import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.data.remote.HuggingFaceApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class ModelDownloadManager(
    private val context: Context,
    private val api: HuggingFaceApi,
    private val localModelDao: LocalModelDao,
    private val settingsDataStore: SettingsDataStore
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeCalls = ConcurrentHashMap<String, Call>()

    private val _downloads = MutableStateFlow<Map<String, DownloadTaskState>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadTaskState>> = _downloads.asStateFlow()

    val modelsDir: File
        get() = (context.getExternalFilesDir("models") ?: File(context.filesDir, "models")).apply {
            if (!exists()) mkdirs()
        }

    fun startOrResumeDownload(
        repoId: String,
        fileName: String,
        displayName: String,
        expectedSizeBytes: Long = 0L
    ) {
        val modelId = HfModelUtils.buildModelId(repoId, fileName)
        if (activeJobs[modelId]?.isActive == true) return

        val safeName = HfModelUtils.sanitizeFileName(repoId, fileName)
        val partFile = File(modelsDir, "$safeName.part")
        val existingBytes = if (partFile.exists()) partFile.length() else 0L

        _downloads.update { current ->
            current + (modelId to DownloadTaskState(
                modelId = modelId,
                displayName = displayName,
                repoId = repoId,
                fileName = fileName,
                downloadedBytes = existingBytes,
                totalBytes = expectedSizeBytes,
                status = DownloadStatus.QUEUED
            ))
        }

        ensureForegroundServiceRunning()

        val job = scope.launch {
            runDownload(modelId, repoId, fileName, displayName, expectedSizeBytes)
        }
        activeJobs[modelId] = job
    }

    fun pauseDownload(modelId: String) {
        activeCalls[modelId]?.cancel()
        activeJobs[modelId]?.cancel()
        activeJobs.remove(modelId)
        _downloads.update { current ->
            val prev = current[modelId] ?: return@update current
            current + (modelId to prev.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L))
        }
    }

    fun cancelDownload(modelId: String) {
        activeCalls[modelId]?.cancel()
        activeJobs[modelId]?.cancel()
        activeJobs.remove(modelId)

        val prev = _downloads.value[modelId]
        if (prev != null) {
            val safeName = HfModelUtils.sanitizeFileName(prev.repoId, prev.fileName)
            File(modelsDir, "$safeName.part").delete()
        }
        _downloads.update { it - modelId }
    }

    private suspend fun runDownload(
        modelId: String,
        repoId: String,
        fileName: String,
        displayName: String,
        expectedSizeBytes: Long
    ) {
        val safeName = HfModelUtils.sanitizeFileName(repoId, fileName)
        val partFile = File(modelsDir, "$safeName.part")
        val finalFile = File(modelsDir, safeName)

        try {
            if (finalFile.exists() && finalFile.length() > 0L) {
                saveLocalModel(modelId, displayName, repoId, fileName, finalFile)
                _downloads.update { it - modelId }
                return
            }

            val token = settingsDataStore.settingsFlow.first().hfToken
            val url = HfModelUtils.buildResolveUrl(repoId, fileName)
            var existingBytes = if (partFile.exists()) partFile.length() else 0L

            val freeSpace = modelsDir.usableSpace
            if (expectedSizeBytes > 0L && freeSpace < (expectedSizeBytes - existingBytes + 64 * 1024 * 1024L)) {
                throw IOException("Not enough free storage. Need ${HfModelUtils.formatBytes(expectedSizeBytes)}.")
            }

            val reqBuilder = Request.Builder().url(url)
            if (token.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $token")
            }
            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }

            val call = api.okHttpClient.newCall(reqBuilder.build())
            activeCalls[modelId] = call

            call.execute().use { response ->
                when (response.code) {
                    401, 403 -> throw IOException("Access denied (${response.code}). Set your Hugging Face token in Settings & accept license on huggingface.co.")
                    404 -> throw IOException("Model file not found on Hugging Face (404).")
                    416 -> {
                        // Existing part file is invalid or larger than remote; restart fresh
                        partFile.delete()
                        existingBytes = 0L
                        throw IOException("Range mismatch; tap Retry to restart download.")
                    }
                    !in 200..299 -> throw IOException("Download failed with HTTP ${response.code}")
                }

                val isPartial = response.code == 206
                if (!isPartial && existingBytes > 0L) {
                    partFile.delete()
                    existingBytes = 0L
                }

                val body = response.body ?: throw IOException("Empty response body from Hugging Face")
                val contentLength = body.contentLength()
                val totalBytes = when {
                    isPartial && contentLength > 0L -> existingBytes + contentLength
                    contentLength > 0L -> contentLength
                    else -> expectedSizeBytes
                }

                updateTask(modelId) {
                    it.copy(
                        downloadedBytes = existingBytes,
                        totalBytes = totalBytes,
                        status = DownloadStatus.DOWNLOADING,
                        errorMessage = null
                    )
                }

                body.byteStream().use { input ->
                    FileOutputStream(partFile, isPartial).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = existingBytes
                        var lastReportTime = System.currentTimeMillis()
                        var bytesSinceReport = 0L

                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            bytesSinceReport += read

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastReportTime
                            if (elapsedMs >= 450L) {
                                val speed = (bytesSinceReport * 1000L) / elapsedMs.coerceAtLeast(1L)
                                updateTask(modelId) {
                                    it.copy(
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                        speedBytesPerSec = speed,
                                        status = DownloadStatus.DOWNLOADING
                                    )
                                }
                                lastReportTime = now
                                bytesSinceReport = 0L
                            }
                        }
                        output.flush()
                        updateTask(modelId) {
                            it.copy(
                                downloadedBytes = downloaded,
                                totalBytes = if (totalBytes > 0L) totalBytes else downloaded,
                                status = DownloadStatus.DOWNLOADING
                            )
                        }
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            saveLocalModel(modelId, displayName, repoId, fileName, finalFile)
            updateTask(modelId) {
                it.copy(
                    downloadedBytes = finalFile.length(),
                    totalBytes = finalFile.length(),
                    speedBytesPerSec = 0L,
                    status = DownloadStatus.COMPLETED
                )
            }
        } catch (e: CancellationException) {
            // Paused or cancelled intentionally
            throw e
        } catch (e: Throwable) {
            val currentStatus = _downloads.value[modelId]?.status
            if (currentStatus != DownloadStatus.PAUSED && currentStatus != DownloadStatus.CANCELLED) {
                updateTask(modelId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = e.message ?: "Download failed"
                    )
                }
            }
        } finally {
            activeCalls.remove(modelId)
            activeJobs.remove(modelId)
        }
    }

    private suspend fun saveLocalModel(
        modelId: String,
        displayName: String,
        repoId: String,
        fileName: String,
        file: File
    ) {
        val entity = LocalModelEntity(
            modelId = modelId,
            displayName = displayName,
            repoId = repoId,
            fileName = fileName,
            localPath = file.absolutePath,
            sizeBytes = file.length(),
            quantization = HfModelUtils.extractQuantization(fileName)
        )
        localModelDao.upsert(entity)
    }

    private fun updateTask(modelId: String, transform: (DownloadTaskState) -> DownloadTaskState) {
        _downloads.update { map ->
            val existing = map[modelId] ?: return@update map
            map + (modelId to transform(existing))
        }
    }

    private fun ensureForegroundServiceRunning() {
        try {
            val intent = Intent(context, ModelDownloadService::class.java)
            ContextCompat.startForegroundService(context, intent)
        } catch (_: Throwable) {
            // OEM background/FGS restriction: in-process coroutine download still proceeds while app is active
        }
    }
}
