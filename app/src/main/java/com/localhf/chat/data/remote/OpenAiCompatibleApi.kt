package com.localhf.chat.data.remote

import com.localhf.llama.ChatTurn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.serialization.Serializable
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

@Serializable
data class RemoteModelOption(
    val id: String,
    val displayName: String,
    val owner: String = ""
)

class OpenAiCompatibleApi(private val okHttpClient: OkHttpClient) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun listOpenAiModels(baseUrl: String, apiKey: String): List<RemoteModelOption> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val url = if (cleanBase.endsWith("/models")) cleanBase else "$cleanBase/models"
            val reqBuilder = Request.Builder().url(url).get()
            if (apiKey.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
            }
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = parseErrorMessage(body) ?: "HTTP ${resp.code}"
                    throw IOException("Failed to fetch models ($errMsg)")
                }
                val arr = JSONObject(body).optJSONArray("data") ?: return@withContext emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id")
                        if (id.isBlank()) continue
                        add(
                            RemoteModelOption(
                                id = id,
                                displayName = obj.optString("name").ifBlank { id },
                                owner = obj.optString("owned_by")
                            )
                        )
                    }
                }.sortedBy { it.id }
            }
        }

    suspend fun listAnthropicModels(baseUrl: String, apiKey: String): List<RemoteModelOption> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val url = if (cleanBase.endsWith("/v1")) "$cleanBase/models" else "$cleanBase/v1/models"
            val req = Request.Builder()
                .url(url)
                .header("x-api-key", apiKey.trim())
                .header("anthropic-version", "2023-06-01")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = parseErrorMessage(body) ?: "HTTP ${resp.code}"
                    throw IOException("Anthropic model list error ($errMsg)")
                }
                val arr = JSONObject(body).optJSONArray("data") ?: return@withContext emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id")
                        if (id.isBlank()) continue
                        add(
                            RemoteModelOption(
                                id = id,
                                displayName = obj.optString("display_name").ifBlank { id },
                                owner = "anthropic"
                            )
                        )
                    }
                }.sortedBy { it.id }
            }
        }

    fun streamOpenAiChat(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        userPrompt: String,
        temperature: Float,
        topP: Float,
        maxTokens: Int
    ): Flow<String> = flow {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val url = if (cleanBase.endsWith("/chat/completions")) cleanBase else "$cleanBase/chat/completions"

        val messages = JSONArray().apply {
            if (systemPrompt.isNotBlank()) {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                })
            }
            for (turn in history.takeLast(24)) {
                val role = if (turn.role.equals("user", ignoreCase = true)) "user" else "assistant"
                put(JSONObject().apply {
                    put("role", role)
                    put("content", turn.content)
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", userPrompt)
            })
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("messages", messages)
            put("stream", true)
            put("temperature", temperature.toDouble())
            put("top_p", topP.toDouble())
            put("max_tokens", maxTokens.coerceAtLeast(128))
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                val msg = parseErrorMessage(errBody) ?: "HTTP ${resp.code}"
                throw IOException("Provider API error (${resp.code}): $msg")
            }
            val source = resp.body?.source() ?: throw IOException("Empty response stream")
            var inThinking = false
            while (currentCoroutineContext().isActive && !source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data == "[DONE]") break
                val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                val delta = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: continue

                val reasoning = delta.optString("reasoning_content").ifEmpty { delta.optString("reasoning") }
                if (reasoning.isNotEmpty() && reasoning != "null") {
                    if (!inThinking) {
                        emit("<think>")
                        inThinking = true
                    }
                    emit(reasoning)
                }

                val content = delta.optString("content")
                if (content.isNotEmpty() && content != "null") {
                    if (inThinking) {
                        emit("</think>\n")
                        inThinking = false
                    }
                    emit(content)
                }
            }
            if (inThinking) emit("</think>")
        }
    }.flowOn(Dispatchers.IO)

    fun streamAnthropicChat(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        userPrompt: String,
        temperature: Float,
        maxTokens: Int
    ): Flow<String> = flow {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val url = if (cleanBase.endsWith("/v1")) "$cleanBase/messages" else "$cleanBase/v1/messages"

        val messages = JSONArray().apply {
            for (turn in history.takeLast(24)) {
                val role = if (turn.role.equals("user", ignoreCase = true)) "user" else "assistant"
                put(JSONObject().apply {
                    put("role", role)
                    put("content", turn.content)
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", userPrompt)
            })
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("max_tokens", maxTokens.coerceAtLeast(256))
            put("stream", true)
            if (systemPrompt.isNotBlank()) {
                put("system", systemPrompt)
            }
            put("temperature", temperature.toDouble().coerceIn(0.0, 1.0))
            put("messages", messages)
        }

        val req = Request.Builder()
            .url(url)
            .header("x-api-key", apiKey.trim())
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                val msg = parseErrorMessage(errBody) ?: "HTTP ${resp.code}"
                throw IOException("Claude API error (${resp.code}): $msg")
            }
            val source = resp.body?.source() ?: throw IOException("Empty Claude stream")
            var inThinking = false
            while (currentCoroutineContext().isActive && !source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data == "[DONE]") break
                val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                val type = obj.optString("type")
                if (type == "content_block_delta") {
                    val delta = obj.optJSONObject("delta") ?: continue
                    when (delta.optString("type")) {
                        "thinking_delta" -> {
                            val t = delta.optString("thinking")
                            if (t.isNotEmpty()) {
                                if (!inThinking) {
                                    emit("<think>")
                                    inThinking = true
                                }
                                emit(t)
                            }
                        }
                        "text_delta" -> {
                            val txt = delta.optString("text")
                            if (txt.isNotEmpty()) {
                                if (inThinking) {
                                    emit("</think>\n")
                                    inThinking = false
                                }
                                emit(txt)
                            }
                        }
                    }
                }
            }
            if (inThinking) emit("</think>")
        }
    }.flowOn(Dispatchers.IO)

    private fun parseErrorMessage(raw: String): String? = runCatching {
        val obj = JSONObject(raw)
        obj.optJSONObject("error")?.optString("message")?.ifBlank { null }
            ?: obj.optString("message").ifBlank { null }
    }.getOrNull()
}
