package com.localhf.chat.data.github

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream

@Serializable
data class GitHubUserProfile(
    val login: String = "",
    val id: Long = 0L,
    val name: String? = null,
    val bio: String? = null,
    val company: String? = null,
    val location: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("public_repos") val publicRepos: Int = 0,
    val followers: Int = 0,
    val following: Int = 0
)

@Serializable
data class GitHubRepoInfo(
    @SerialName("full_name") val fullName: String = "",
    val name: String = "",
    val description: String? = null,
    @SerialName("stargazers_count") val stars: Int = 0,
    val language: String? = null,
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("private") val isPrivate: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = ""
)

data class RepoDownloadResult(
    val repoFullName: String,
    val targetDir: File,
    val fileCount: Int
)

/**
 * Pure Kotlin + OkHttp GitHub repository inspector and ZIP cloner into PocketHF Workspace.
 * Works natively on Android without requiring external `git` or Termux packages.
 */
class GitHubManager(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val CREATE_TOKEN_URL =
            "https://github.com/settings/tokens/new?scopes=repo,read:user,gist&description=PocketHF"
    }
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun normalizeRepoSlug(rawInput: String): String {
        val trimmed = rawInput.trim().removeSuffix(".git").removeSuffix("/")
        val fromUrl = Regex("github\\.com/([A-Za-z0-9._-]+/[A-Za-z0-9._-]+)").find(trimmed)
        if (fromUrl != null) return fromUrl.groupValues[1]
        return trimmed
    }

    suspend fun inspectRepo(repoInput: String, token: String? = null): GitHubRepoInfo = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(repoInput)
        require(slug.contains("/")) { "Enter owner/repo (e.g. raufzen/PocketHF) or a GitHub URL." }
        val req = Request.Builder()
            .url("https://api.github.com/repos/$slug")
            .header("Accept", "application/vnd.github+json")
            .apply { if (!token.isNullOrBlank()) header("Authorization", "Bearer ${token.trim()}") }
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("GitHub API ${resp.code}: could not load '$slug'")
            }
            val body = resp.body?.string().orEmpty()
            json.decodeFromString<GitHubRepoInfo>(body)
        }
    }

    suspend fun fetchUserProfile(token: String): GitHubUserProfile = withContext(Dispatchers.IO) {
        require(token.isNotBlank()) { "Enter a GitHub Personal Access Token." }
        val req = Request.Builder()
            .url("https://api.github.com/user")
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer ${token.trim()}")
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("GitHub API ${resp.code}: check your Personal Access Token.")
            }
            json.decodeFromString<GitHubUserProfile>(resp.body?.string().orEmpty())
        }
    }

    suspend fun fetchUserRepos(token: String, limit: Int = 20): List<GitHubRepoInfo> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://api.github.com/user/repos?sort=updated&per_page=$limit")
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer ${token.trim()}")
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("GitHub API ${resp.code}: verify your Personal Access Token.")
            }
            json.decodeFromString<List<GitHubRepoInfo>>(resp.body?.string().orEmpty())
        }
    }

    suspend fun downloadRepoToWorkspace(
        repoInput: String,
        branch: String?,
        destinationParent: File,
        token: String? = null
    ): RepoDownloadResult = withContext(Dispatchers.IO) {
        val info = inspectRepo(repoInput, token)
        val ref = branch?.takeIf { it.isNotBlank() } ?: info.defaultBranch
        val folderName = info.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "repo" }
        val targetDir = File(destinationParent, folderName).apply { mkdirs() }
        val canonicalRoot = targetDir.canonicalPath

        val zipUrl = "https://api.github.com/repos/${info.fullName}/zipball/$ref"
        val req = Request.Builder()
            .url(zipUrl)
            .header("Accept", "application/vnd.github+json")
            .apply { if (!token.isNullOrBlank()) header("Authorization", "Bearer ${token.trim()}") }
            .build()

        var extracted = 0
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Failed to download zipball (${resp.code})")
            }
            val bodyStream = resp.body?.byteStream() ?: throw IOException("Empty GitHub archive stream")
            ZipInputStream(bodyStream).use { zis ->
                val buf = ByteArray(8192)
                var entry = zis.nextEntry
                while (entry != null) {
                    // GitHub zipballs wrap everything in a top-level `<owner>-<repo>-<sha>/` dir
                    val stripped = entry.name.substringAfter('/', "")
                    if (stripped.isNotBlank()) {
                        val outFile = File(targetDir, stripped)
                        if (outFile.canonicalPath.startsWith(canonicalRoot)) {
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    while (true) {
                                        val n = zis.read(buf)
                                        if (n <= 0) break
                                        fos.write(buf, 0, n)
                                    }
                                }
                                extracted++
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        RepoDownloadResult(repoFullName = info.fullName, targetDir = targetDir, fileCount = extracted)
    }
}
