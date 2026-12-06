package com.localhf.chat.data.remote

import com.localhf.llama.ChatTurn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

@Serializable
data class GeminiModelInfo(
    val id: String, // e.g. "gemini-2.5-flash"
    val displayName: String,
    val description: String = ""
)

class GeminiQuotaException(val httpCode: Int, message: String) : IOException(message)

class GeminiApi(private val okHttpClient: OkHttpClient) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun listAvailableModels(apiKey: String): List<GeminiModelInfo> = withContext(Dispatchers.IO) {
        val url = "https://generativelanguage.googleapis.com/v1beta/models?key=${apiKey.trim()}"
        val req = Request.Builder().url(url).get().build()

        okHttpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.code == 429 || resp.code == 403) {
                throw GeminiQuotaException(resp.code, parseErrorMessage(body, "Gemini API quota/permission error (${resp.code})"))
            }
            if (!resp.isSuccessful) {
                throw IOException(parseErrorMessage(body, "Gemini API error (${resp.code})"))
            }
            parseModelsListJson(body)
        }
    }

    fun parseModelsListJson(rawJson: String): List<GeminiModelInfo> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val modelsArray = root["models"]?.jsonArray ?: return emptyList()
        return modelsArray.mapNotNull { elem ->
            val obj = elem.jsonObject
            val fullName = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val methods = obj["supportedGenerationMethods"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            if (!methods.contains("generateContent")) return@mapNotNull null
            val shortId = fullName.removePrefix("models/")
            if (!shortId.startsWith("gemini", ignoreCase = true)) return@mapNotNull null
            GeminiModelInfo(
                id = shortId,
                displayName = obj["displayName"]?.jsonPrimitive?.contentOrNull ?: shortId,
                description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }.sortedWith(compareBy<GeminiModelInfo> {
            when {
                it.id.contains("2.5-flash") -> 0
                it.id.contains("2.0-flash") -> 1
                it.id.contains("flash") -> 2
                it.id.contains("pro") -> 3
                else -> 4
            }
        }.thenBy { it.id })
    }

    fun streamGenerateContent(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        userPrompt: String,
        temperature: Float,
        topP: Float,
        maxTokens: Int
    ): Flow<String> = flow {
        val cleanModel = modelId.removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:streamGenerateContent?alt=sse&key=${apiKey.trim()}"

        val payload = buildJsonObject {
            if (systemPrompt.isNotBlank()) {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", JsonPrimitive(systemPrompt)) })
                    })
                })
            }
            put("contents", buildJsonArray {
                history.forEach { turn ->
                    val geminiRole = if (turn.role == "assistant") "model" else "user"
                    add(buildJsonObject {
                        put("role", JsonPrimitive(geminiRole))
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", JsonPrimitive(turn.content)) })
                        })
                    })
                }
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", JsonPrimitive(userPrompt)) })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", JsonPrimitive(temperature))
                put("topP", JsonPrimitive(topP))
                put("maxOutputTokens", JsonPrimitive(maxTokens))
            })
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                val msg = parseErrorMessage(errBody, "Gemini error (HTTP ${resp.code})")
                if (resp.code == 429 || resp.code == 403 || msg.contains("quota", ignoreCase = true) || msg.contains("limit", ignoreCase = true)) {
                    throw GeminiQuotaException(resp.code, msg)
                }
                throw IOException(msg)
            }

            val source = resp.body?.source() ?: throw IOException("Empty Gemini response stream")
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val dataStr = line.removePrefix("data:").trim()
                if (dataStr.isEmpty() || dataStr == "[DONE]") continue
                val chunk = extractTextFromSseChunk(dataStr)
                if (chunk.isNotEmpty()) {
                    emit(chunk)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    fun extractTextFromSseChunk(rawJson: String): String {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val candidates = root["candidates"] as? JsonArray ?: return ""
            val first = candidates.firstOrNull() as? JsonObject ?: return ""
            val content = first["content"] as? JsonObject ?: return ""
            val parts = content["parts"] as? JsonArray ?: return ""
            buildString {
                parts.forEach { part ->
                    (part as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull?.let { append(it) }
                }
            }
        }.getOrDefault("")
    }

    private fun parseErrorMessage(rawJson: String, fallback: String): String {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull ?: fallback
        }.getOrDefault(fallback)
    }
}
