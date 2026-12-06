package com.localhf.chat

import com.localhf.chat.data.remote.GeminiApi
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class GeminiApiTest {

    @Test
    fun `parseModelsListJson filters generateContent gemini models`() {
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
                  "name": "models/gemini-2.0-flash",
                  "displayName": "Gemini 2.0 Flash",
                  "supportedGenerationMethods": ["generateContent"]
                }
              ]
            }
        """.trimIndent()

        val api = GeminiApi(OkHttpClient())
        val models = api.parseModelsListJson(sampleJson)
        assertEquals(2, models.size)
        assertEquals("gemini-2.5-flash", models[0].id)
        assertEquals("gemini-2.0-flash", models[1].id)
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
