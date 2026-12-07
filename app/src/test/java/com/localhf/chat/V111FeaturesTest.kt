package com.localhf.chat

import com.localhf.chat.data.cli.CliToolKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V111FeaturesTest {

    @Test
    fun cliTools_includeAgyAndOpenCode() {
        val bins = CliToolKind.entries.map { it.binaryName }
        assertTrue(bins.contains("agy"))
        assertTrue(bins.contains("opencode"))
        assertTrue(bins.contains("claude"))
        assertTrue(bins.contains("codex"))
        assertEquals("agy --version", CliToolKind.AGY.sampleCommand)
    }
}
