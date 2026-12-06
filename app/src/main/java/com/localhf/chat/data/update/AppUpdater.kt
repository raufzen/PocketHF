package com.localhf.chat.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.localhf.chat.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

data class AvailableUpdate(
    val versionTag: String,
    val title: String,
    val releaseNotes: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val downloadUrl: String,
    val htmlUrl: String
)

sealed interface UpdateDownloadState {
    data class Progress(val downloadedBytes: Long, val totalBytes: Long) : UpdateDownloadState {
        val fraction: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

object UpdateVersionUtils {
    fun normalizeVersionParts(version: String): List<Int> {
        val cleaned = version.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return cleaned.split(".")
            .mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = normalizeVersionParts(remoteTag)
        val currentParts = normalizeVersionParts(currentVersion)
        if (remoteParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    fun selectApkAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) && it.downloadUrl.isNotBlank() }
        return apks.firstOrNull {
            it.name.contains("release", ignoreCase = true) && !it.name.contains("unsigned", ignoreCase = true)
        } ?: apks.firstOrNull {
            !it.name.contains("unsigned", ignoreCase = true)
        } ?: apks.firstOrNull()
    }
}

class AppUpdater(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/raufzen/PocketHF/releases/latest"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): AvailableUpdate? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "PocketHF-Android/${BuildConfig.VERSION_NAME}")
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("GitHub check failed (HTTP ${response.code})")
            }
            val body = response.body?.string().orEmpty()
            val release = parseReleaseJson(body)
            if (release.draft || release.prerelease) return@withContext null
            if (!UpdateVersionUtils.isNewerVersion(release.tagName, currentVersion)) {
                return@withContext null
            }
            val apkAsset = UpdateVersionUtils.selectApkAsset(release.assets) ?: return@withContext null
            AvailableUpdate(
                versionTag = release.tagName,
                title = release.name.ifBlank { release.tagName },
                releaseNotes = release.body.ifBlank { "New PocketHF update is available on GitHub." },
                apkName = apkAsset.name,
                apkSizeBytes = apkAsset.size,
                downloadUrl = apkAsset.downloadUrl,
                htmlUrl = release.htmlUrl
            )
        }
    }

    fun parseReleaseJson(rawJson: String): GitHubReleaseDto =
        json.decodeFromString(rawJson)

    fun downloadUpdateApk(update: AvailableUpdate): Flow<UpdateDownloadState> = flow {
        val updatesDir = File(context.cacheDir, "updates").apply {
            if (!exists()) mkdirs()
        }
        // Clean old update APKs to keep cache lean
        updatesDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".apk")) file.delete()
        }

        val targetFile = File(updatesDir, update.apkName)
        val tempFile = File(updatesDir, "${update.apkName}.tmp")
        if (tempFile.exists()) tempFile.delete()

        try {
            val request = Request.Builder()
                .url(update.downloadUrl)
                .header("User-Agent", "PocketHF-Android/${BuildConfig.VERSION_NAME}")
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Failed to download APK (HTTP ${response.code})")
                }
                val body = response.body ?: throw IOException("Empty APK download response")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: update.apkSizeBytes

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = 0L
                        var lastEmit = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L) {
                                emit(UpdateDownloadState.Progress(downloaded, totalBytes))
                                lastEmit = now
                            }
                        }
                        output.flush()
                        emit(UpdateDownloadState.Progress(downloaded, totalBytes))
                    }
                }
            }

            if (tempFile.length() < 1_000_000L) {
                throw IOException("Downloaded APK is incomplete or corrupted.")
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            emit(UpdateDownloadState.ReadyToInstall(targetFile))
        } catch (t: Throwable) {
            tempFile.delete()
            emit(UpdateDownloadState.Error(t.message ?: "Update download failed"))
        }
    }.flowOn(Dispatchers.IO)

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun launchInstallUnknownAppsSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun installApk(apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}
