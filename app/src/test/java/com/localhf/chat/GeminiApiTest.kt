package com.localhf.chat

import com.localhf.chat.data.remote.GeminiApi
import com.localhf.chat.data.remote.GeminiCapability
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class GeminiApiTest {

    @Test
    fun `parseModelsListJson filters generateContent models and detects capabilities`() {
        val sampleJson = """
            {
              "models": [
                {
                  "name": "models/embedding-001",
                  "displayName": "Embedding",
                  "supportedGenerationMethods": ["embedContent"]
                },
                {
                  "name": "models/gemini-2.5-flash",
                  "displayName": "Gemini 2.5 Flash",
                  "supportedGenerationMethods": ["generateContent", "countTokens"]
                },
                {
                  "name": "models/gemini-2.5-flash-image",
                  "displayName": "Nano Banana",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-2.5-flash-preview-tts",
                  "displayName": "Gemini 2.5 Flash Preview TTS",
                  "supportedGenerationMethods": ["generateContent"]
                }
              ]
            }
        """.trimIndent()

        val api = GeminiApi(OkHttpClient())
        val models = api.parseModelsListJson(sampleJson)
        assertEquals(3, models.size)
        assertEquals("gemini-2.5-flash", models[0].id)
        assertEquals(GeminiCapability.TEXT, models[0].capability)
        assertEquals("gemini-2.5-flash-image", models[1].id)
        assertEquals(GeminiCapability.IMAGE, models[1].capability)
        assertEquals("gemini-2.5-flash-preview-tts", models[2].id)
        assertEquals(GeminiCapability.TTS, models[2].capability)
    }

    @Test
    fun `extractTextFromSseChunk extracts text parts cleanly`() {
        val sseJson = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "Hello " },
                      { "text": "world!" }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val api = GeminiApi(OkHttpClient())
        assertEquals("Hello world!", api.extractTextFromSseChunk(sseJson))
    }
}
