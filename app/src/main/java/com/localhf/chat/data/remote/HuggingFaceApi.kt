package com.localhf.chat.data.remote

import com.localhf.chat.data.model.HfRepoDetails
import com.localhf.chat.data.model.HfRepoSummary
import com.localhf.chat.data.model.HfSiblingFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class HuggingFaceApi(
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun searchGgufModels(
        query: String,
        limit: Int = 25,
        token: String? = null
    ): List<HfRepoSummary> = withContext(Dispatchers.IO) {
        val urlBuilder = "https://huggingface.co/api/models".toHttpUrl().newBuilder()
            .addQueryParameter("filter", "gguf")
            .addQueryParameter("sort", "downloads")
            .addQueryParameter("direction", "-1")
            .addQueryParameter("limit", limit.toString())

        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            urlBuilder.addQueryParameter("search", trimmed)
        }

        val reqBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer ${token.trim()}")
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Hugging Face API error (${response.code})")
            }
            val body = response.body?.string().orEmpty()
            json.decodeFromString<List<HfRepoSummary>>(body)
        }
    }

    suspend fun getGgufFilesForRepo(
        repoId: String,
        token: String? = null
    ): List<HfSiblingFile> = withContext(Dispatchers.IO) {
        val url = "https://huggingface.co/api/models/$repoId?blobs=true"
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer ${token.trim()}")
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            when (response.code) {
                401, 403 -> throw IOException("Access denied (${response.code}). Add your HF token in Settings if this repo is gated.")
                404 -> throw IOException("Model repo '$repoId' not found on Hugging Face.")
                !in 200..299 -> throw IOException("Hugging Face error (${response.code})")
            }
            val body = response.body?.string().orEmpty()
            val details = json.decodeFromString<HfRepoDetails>(body)
            details.siblings
                .filter { it.rfilename.endsWith(".gguf", ignoreCase = true) }
                .sortedWith(compareBy<HfSiblingFile> {
                    when {
                        it.rfilename.contains("Q4_K_M", ignoreCase = true) -> 0
                        it.rfilename.contains("Q4_K_S", ignoreCase = true) -> 1
                        it.rfilename.contains("Q4_0", ignoreCase = true) -> 2
                        else -> 3
                    }
                }.thenBy { it.size ?: Long.MAX_VALUE })
        }
    }

    fun parseRepoListJson(rawJson: String): List<HfRepoSummary> =
        json.decodeFromString(rawJson)

    fun parseRepoDetailsJson(rawJson: String): HfRepoDetails =
        json.decodeFromString(rawJson)

    /**
     * Fetches a live Top-N ranked list of open-weight / abliterated / uncensored GGUF repositories
     * directly from Hugging Face Hub, merged across key tags and sorted by total downloads.
     */
    suspend fun fetchTopUncensoredGgufModels(
        limit: Int = 10,
        token: String? = null
    ): List<HfRepoSummary> = withContext(Dispatchers.IO) {
        val queries = listOf("abliterated", "dolphin", "uncensored")
        val merged = linkedMapOf<String, HfRepoSummary>()
        for (q in queries) {
            runCatching {
                searchGgufModels(query = q, limit = 12, token = token)
            }.getOrNull()?.forEach { repo ->
                if (!repo.isPrivate && !repo.gated) {
                    val prev = merged[repo.id]
                    if (prev == null || repo.downloads > prev.downloads) {
                        merged[repo.id] = repo
                    }
                }
            }
        }
        merged.values
            .sortedByDescending { it.downloads }
            .take(limit.coerceIn(1, 20))
    }
}
