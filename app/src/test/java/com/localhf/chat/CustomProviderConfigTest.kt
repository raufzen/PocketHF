package com.localhf.chat

import com.localhf.chat.data.local.CustomProviderConfig
import com.localhf.chat.data.remote.RemoteModelOption
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class CustomProviderConfigTest {

    @Test
    fun `custom providers survive a settings save and load`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val providers = listOf(
            CustomProviderConfig(
                id = "custom_1",
                name = "OpenRouter",
                baseUrl = "https://openrouter.ai/api/v1",
                apiKey = "sk-test",
                models = listOf(
                    RemoteModelOption("anthropic/claude-3.5-sonnet", "Claude 3.5 Sonnet", "openrouter"),
                    RemoteModelOption("meta-llama/llama-3.1-70b", "Llama 3.1 70B", "openrouter")
                )
            ),
            CustomProviderConfig(
                id = "custom_2",
                name = "Ollama",
                baseUrl = "http://127.0.0.1:11434/v1",
                apiKey = "",
                models = listOf(RemoteModelOption("qwen2.5:7b", "qwen2.5:7b"))
            )
        )

        val raw = json.encodeToString(providers)
        val restored = json.decodeFromString<List<CustomProviderConfig>>(raw)

        assertEquals(providers, restored)
        assertEquals(2, restored.first().models.size)
        assertEquals("qwen2.5:7b", restored.last().models.single().id)
    }
}
