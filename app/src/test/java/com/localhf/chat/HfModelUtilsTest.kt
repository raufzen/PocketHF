package com.localhf.chat

import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.data.remote.HuggingFaceApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HfModelUtilsTest {

    @Test
    fun `extractQuantization parses common GGUF quant tags`() {
        assertEquals("Q4_K_M", HfModelUtils.extractQuantization("Llama-3.2-1B-Instruct-Q4_K_M.gguf"))
        assertEquals("IQ4_XS", HfModelUtils.extractQuantization("SmolLM2-360M-Instruct-IQ4_XS.gguf"))
        assertEquals("Q8_0", HfModelUtils.extractQuantization("qwen2.5-0.5b-instruct-q8_0.gguf"))
        assertEquals("GGUF", HfModelUtils.extractQuantization("custom-model.gguf"))
    }

    @Test
    fun `buildResolveUrl generates valid huggingface download link`() {
        val url = HfModelUtils.buildResolveUrl(
            "Qwen/Qwen2.5-0.5B-Instruct-GGUF",
            "qwen2.5-0.5b-instruct-q4_k_m.gguf"
        )
        assertEquals(
            "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf?download=true",
            url
        )
    }

    @Test
    fun `formatBytes formats MB and GB cleanly`() {
        assertEquals("258.1 MB", HfModelUtils.formatBytes(270_590_880L))
        assertEquals("1.04 GB", HfModelUtils.formatBytes(1_117_320_736L))
    }

    @Test
    fun `starterModels list has valid non-empty entries`() {
        assertTrue(HfModelUtils.starterModels.isNotEmpty())
        HfModelUtils.starterModels.forEach { model ->
            assertTrue(model.repoId.contains("/"))
            assertTrue(model.fileName.endsWith(".gguf"))
            assertTrue(model.sizeBytes > 0L)
        }
    }

    @Test
    fun `huggingFaceApi parses sample json payload`() {
        val sampleJson = """
            [
              {
                "id": "Qwen/Qwen2.5-0.5B-Instruct-GGUF",
                "downloads": 123456,
                "likes": 450,
                "gated": false
              }
            ]
        """.trimIndent()
        val api = HuggingFaceApi()
        val parsed = api.parseRepoListJson(sampleJson)
        assertEquals(1, parsed.size)
        assertEquals("Qwen/Qwen2.5-0.5B-Instruct-GGUF", parsed.first().id)
        assertEquals(123456L, parsed.first().downloads)
    }
}
