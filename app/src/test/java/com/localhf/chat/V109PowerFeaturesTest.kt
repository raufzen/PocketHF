package com.localhf.chat

import com.localhf.chat.crash.CrashHandler
import com.localhf.chat.data.agent.AgentToolExecutor
import com.localhf.chat.data.device.DeviceAccessMode
import com.localhf.chat.data.export.ChatExporter
import com.localhf.chat.data.github.GitHubManager
import com.localhf.chat.data.local.ConversationEntity
import com.localhf.chat.data.local.MessageEntity
import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.data.security.PrivateSpaceCrypto
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V109PowerFeaturesTest {

    @Test
    fun openUncensoredCatalog_isSeparateAndValid() {
        val open = HfModelUtils.openUncensoredModels
        assertTrue(open.size >= 4)
        assertTrue(open.all { it.isUncensored && it.downloadUrl.endsWith("?download=true") })
        assertTrue(HfModelUtils.starterModels.none { it.isUncensored })
    }

    @Test
    fun privateSpaceCrypto_encryptDecryptAndPinVerifier_roundTrips() {
        val salt = PrivateSpaceCrypto.randomBytes(16)
        val pin = "4829"
        val secret = "hf_test_secret_value_12345".toByteArray(Charsets.UTF_8)

        val (iv, cipher) = PrivateSpaceCrypto.encrypt(secret, pin, salt)
        assertFalse(cipher.contentEquals(secret))

        val plain = PrivateSpaceCrypto.decrypt(cipher, pin, salt, iv)
        assertArrayEquals(secret, plain)

        val h1 = PrivateSpaceCrypto.hashPinVerifier(pin, salt)
        val h2 = PrivateSpaceCrypto.hashPinVerifier("0000", salt)
        assertEquals(h1, PrivateSpaceCrypto.hashPinVerifier(pin, salt))
        assertNotEquals(h1, h2)
    }

    @Test
    fun chatExporter_markdownJsonAndTokenEstimation() {
        val conv = ConversationEntity(id = 7, title = "Abliterated Test")
        val msgs = listOf(
            MessageEntity(id = 1, conversationId = 7, role = "user", content = "Hello world"),
            MessageEntity(id = 2, conversationId = 7, role = "assistant", content = "Hi there!", modelName = "Dolphin 3.0", tokensPerSec = 14.2f)
        )
        val md = ChatExporter.toMarkdown(conv, msgs)
        assertTrue(md.contains("# Abliterated Test"))
        assertTrue(md.contains("14.2 tok/s"))

        val json = ChatExporter.toJson(conv, msgs)
        assertTrue(json.contains("\"messageCount\": 2"))
        assertTrue(json.contains("\"Dolphin 3.0\""))

        assertTrue(ChatExporter.estimateConversationTokens(msgs) >= 8)
    }

    @Test
    fun crashHandler_scrubsSecrets() {
        val raw = "Key AIzaSyTestSecretKey1234567890123 and hf_abcde12345678901234 and ghp_abc123456789012345"
        val scrubbed = CrashHandler.scrubSecrets(raw)
        assertFalse(scrubbed.contains("TestSecretKey"))
        assertFalse(scrubbed.contains("abcde1234567890"))
        assertFalse(scrubbed.contains("abc1234567890"))
        assertTrue(scrubbed.contains("REDACTED"))
    }

    @Test
    fun agentTools_stripHtmlAndParseNewTags() {
        val cleaned = AgentToolExecutor.stripHtmlToText(
            "<html><script>bad()</script><body><h1>Title</h1><p>Hello &amp; world</p></body></html>"
        )
        assertEquals("Title\n Hello & world", cleaned)

        val fetchCall = AgentToolExecutor.parseToolTag("[[TOOL:fetch_url|{\"url\":\"https://example.com\"}]]")
        assertNotNull(fetchCall)
        assertEquals("fetch_url", fetchCall?.name)

        val devCall = AgentToolExecutor.parseToolTag("[[TOOL:device_shell|{\"command\":\"id\"}]]")
        assertNotNull(devCall)
        assertEquals("device_shell", devCall?.name)
    }

    @Test
    fun gitHubManager_normalizesSlugAndUrl() {
        val gh = GitHubManager(OkHttpClient())
        assertEquals("raufzen/PocketHF", gh.normalizeRepoSlug("https://github.com/raufzen/PocketHF.git"))
        assertEquals("raufzen/antigem", gh.normalizeRepoSlug("raufzen/antigem/"))
    }

    @Test
    fun deviceAccessMode_mapsSafelyToSandboxDefault() {
        assertEquals(DeviceAccessMode.SANDBOX, DeviceAccessMode.fromKey(null))
        assertEquals(DeviceAccessMode.SANDBOX, DeviceAccessMode.fromKey("UNKNOWN"))
        assertEquals(DeviceAccessMode.SHIZUKU, DeviceAccessMode.fromKey("shizuku"))
        assertEquals(DeviceAccessMode.ROOT, DeviceAccessMode.fromKey("ROOT"))
    }
}
