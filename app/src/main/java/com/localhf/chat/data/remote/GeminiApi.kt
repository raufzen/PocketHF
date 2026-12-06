package com.localhf.chat.data.remote

import android.util.Base64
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
import java.io.ByteArrayOutputStream
import java.io.IOException

enum class GeminiCapability(val badge: String) {
    TEXT("Text"),
    THINKING("Thinking"),
    IMAGE("Image"),
    TTS("Voice/TTS")
}

@Serializable
data class GeminiModelInfo(
    val id: String,
    val displayName: String,
    val description: String = "",
    val capability: GeminiCapability = GeminiCapability.TEXT
)

data class GeminiImageResult(
    val text: String,
    val imageBytes: ByteArray?,
    val mimeType: String?
)

class GeminiQuotaException(val httpCode: Int, message: String) : IOException(message)

class GeminiApi(private val okHttpClient: OkHttpClient) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun listAvailableModels(apiKey: String): List<GeminiModelInfo> = withContext(Dispatchers.IO) {
        val url = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100&key=${apiKey.trim()}"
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

    fun detectCapability(id: String, displayName: String): GeminiCapability {
        val lower = "$id $displayName".lowercase()
        return when {
            lower.contains("tts") -> GeminiCapability.TTS
            lower.contains("image") || lower.contains("banana") -> GeminiCapability.IMAGE
            lower.contains("thinking") || lower.contains("pro") -> GeminiCapability.THINKING
            else -> GeminiCapability.TEXT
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
            if (!shortId.startsWith("gemini", ignoreCase = true) && !shortId.contains("gemma", ignoreCase = true)) {
                return@mapNotNull null
            }
            val display = obj["displayName"]?.jsonPrimitive?.contentOrNull ?: shortId
            val cap = detectCapability(shortId, display)
            GeminiModelInfo(
                id = shortId,
                displayName = display,
                description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                capability = cap
            )
        }.sortedWith(compareBy<GeminiModelInfo> {
            when {
                it.id == "gemini-2.5-flash" -> 0
                it.capability == GeminiCapability.TEXT -> 1
                it.capability == GeminiCapability.THINKING -> 2
                it.capability == GeminiCapability.IMAGE -> 3
                it.capability == GeminiCapability.TTS -> 4
                else -> 5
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
        maxTokens: Int,
        imageBase64: String? = null,
        imageMimeType: String? = null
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
                        if (!imageBase64.isNullOrBlank() && !imageMimeType.isNullOrBlank()) {
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", JsonPrimitive(imageMimeType))
                                    put("data", JsonPrimitive(imageBase64))
                                })
                            })
                        }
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

    suspend fun generateImage(
        apiKey: String,
        modelId: String,
        prompt: String,
        inputImageBase64: String? = null,
        inputImageMimeType: String? = null
    ): GeminiImageResult = withContext(Dispatchers.IO) {
        val cleanModel = modelId.removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=${apiKey.trim()}"

        val payload = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("parts", buildJsonArray {
                        if (!inputImageBase64.isNullOrBlank() && !inputImageMimeType.isNullOrBlank()) {
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", JsonPrimitive(inputImageMimeType))
                                    put("data", JsonPrimitive(inputImageBase64))
                                })
                            })
                        }
                        add(buildJsonObject { put("text", JsonPrimitive(prompt)) })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("responseModalities", buildJsonArray {
                    add(JsonPrimitive("TEXT"))
                    add(JsonPrimitive("IMAGE"))
                })
            })
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = parseErrorMessage(body, "Gemini image generation failed (HTTP ${resp.code})")
                if (resp.code == 429 || resp.code == 403 || msg.contains("quota", ignoreCase = true) || msg.contains("limit", ignoreCase = true)) {
                    throw GeminiQuotaException(resp.code, msg)
                }
                throw IOException(msg)
            }
            parseImageResultJson(body)
        }
    }

    suspend fun synthesizeSpeechWav(
        apiKey: String,
        modelId: String,
        text: String,
        voiceName: String = "Kore"
    ): ByteArray = withContext(Dispatchers.IO) {
        val cleanModel = modelId.removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=${apiKey.trim()}"

        val payload = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", JsonPrimitive(text.take(3000))) })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("responseModalities", buildJsonArray {
                    add(JsonPrimitive("AUDIO"))
                })
                put("speechConfig", buildJsonObject {
                    put("voiceConfig", buildJsonObject {
                        put("prebuiltVoiceConfig", buildJsonObject {
                            put("voiceName", JsonPrimitive(voiceName))
                        })
                    })
                })
            })
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = parseErrorMessage(body, "Gemini TTS failed (HTTP ${resp.code})")
                if (resp.code == 429 || resp.code == 403 || msg.contains("quota", ignoreCase = true)) {
                    throw GeminiQuotaException(resp.code, msg)
                }
                throw IOException(msg)
            }
            val root = json.parseToJsonElement(body).jsonObject
            val parts = root["candidates"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("parts")?.jsonArray
                ?: throw IOException("No audio returned by Gemini TTS")

            for (part in parts) {
                val inline = part.jsonObject["inlineData"]?.jsonObject ?: continue
                val dataB64 = inline["data"]?.jsonPrimitive?.contentOrNull ?: continue
                val mime = inline["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val rawBytes = Base64.decode(dataB64, Base64.DEFAULT)
                return@withContext if (mime.contains("wav", ignoreCase = true)) {
                    rawBytes
                } else {
                    wrapPcm24kMonoInWav(rawBytes)
                }
            }
            throw IOException("Audio inlineData missing from Gemini TTS response")
        }
    }

    private fun parseImageResultJson(rawJson: String): GeminiImageResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val parts = root["candidates"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("content")
            ?.jsonObject?.get("parts")?.jsonArray
            ?: return GeminiImageResult("No image output returned.", null, null)

        val textSb = StringBuilder()
        var imageBytes: ByteArray? = null
        var mimeType: String? = null

        for (part in parts) {
            val obj = part.jsonObject
            obj["text"]?.jsonPrimitive?.contentOrNull?.let {
                if (textSb.isNotEmpty()) textSb.append('\n')
                textSb.append(it)
            }
            val inline = obj["inlineData"]?.jsonObject
            if (inline != null && imageBytes == null) {
                val dataB64 = inline["data"]?.jsonPrimitive?.contentOrNull
                val mime = inline["mimeType"]?.jsonPrimitive?.contentOrNull ?: "image/png"
                if (!dataB64.isNullOrBlank()) {
                    imageBytes = Base64.decode(dataB64, Base64.DEFAULT)
                    mimeType = mime
                }
            }
        }
        return GeminiImageResult(
            text = textSb.toString().ifBlank { if (imageBytes != null) "Generated image:" else "No response returned." },
            imageBytes = imageBytes,
            mimeType = mimeType
        )
    }

    private fun wrapPcm24kMonoInWav(pcm: ByteArray, sampleRate: Int = 24000): ByteArray {
        val byteRate = sampleRate * 2
        val totalDataLen = pcm.size + 36
        val out = ByteArrayOutputStream(44 + pcm.size)
        fun writeIntLE(v: Int) {
            out.write(v and 0xff)
            out.write((v shr 8) and 0xff)
            out.write((v shr 16) and 0xff)
            out.write((v shr 24) and 0xff)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xff)
            out.write((v shr 8) and 0xff)
        }
        out.write("RIFF".toByteArray())
        writeIntLE(totalDataLen)
        out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray())
        writeIntLE(16)
        writeShortLE(1) // PCM
        writeShortLE(1) // Mono
        writeIntLE(sampleRate)
        writeIntLE(byteRate)
        writeShortLE(2) // Block align
        writeShortLE(16) // Bits per sample
        out.write("data".toByteArray())
        writeIntLE(pcm.size)
        out.write(pcm)
        return out.toByteArray()
    }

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
