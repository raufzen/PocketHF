package com.localhf.chat

import com.localhf.chat.data.agent.AgentToolExecutor
import com.localhf.chat.data.local.AiProvider
import com.localhf.chat.data.local.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiAgentFeaturesTest {

    @Test
    fun `parseToolTag parses well-formed agent tool call and ignores normal text`() {
        assertNull(AgentToolExecutor.parseToolTag("Hello normal response"))

        val parsed = AgentToolExecutor.parseToolTag(
            "Let me check files.\n[[TOOL:list_files|{\"path\":\".\"}]]"
        )
        assertNotNull(parsed)
        assertEquals("list_files", parsed!!.name)
        assertEquals("{\"path\":\".\"}", parsed.argsJson)
    }

    @Test
    fun `provider configuration flags evaluate independently without lock-in`() {
        val defaults = AppSettings()
        assertTrue(defaults.isProviderConfigured(AiProvider.LOCAL))
        assertFalse(defaults.isProviderConfigured(AiProvider.GEMINI))
        assertFalse(defaults.isProviderConfigured(AiProvider.CODEX))
        assertFalse(defaults.isProviderConfigured(AiProvider.CLAUDE))
        assertFalse(defaults.isProviderConfigured(AiProvider.OPENCODE))

        val hybrid = defaults.copy(
            geminiApiKeys = listOf("AIzaTest"),
            codexApiKey = "sk-test",
            claudeApiKey = "sk-ant-test",
            openCodeBaseUrl = "http://127.0.0.1:11434/v1"
        )
        assertTrue(hybrid.isProviderConfigured(AiProvider.LOCAL))
        assertTrue(hybrid.isProviderConfigured(AiProvider.GEMINI))
        assertTrue(hybrid.isProviderConfigured(AiProvider.CODEX))
        assertTrue(hybrid.isProviderConfigured(AiProvider.CLAUDE))
        assertTrue(hybrid.isProviderConfigured(AiProvider.OPENCODE))
    }
}
