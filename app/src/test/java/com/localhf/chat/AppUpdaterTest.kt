package com.localhf.chat

import com.localhf.chat.data.update.GitHubReleaseAsset
import com.localhf.chat.data.update.UpdateVersionUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun `isNewerVersion detects semantic upgrades accurately`() {
        assertTrue(UpdateVersionUtils.isNewerVersion("v1.0.2", "1.0.1"))
        assertTrue(UpdateVersionUtils.isNewerVersion("v1.1.0", "1.0.9"))
        assertTrue(UpdateVersionUtils.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(UpdateVersionUtils.isNewerVersion("v1.0.1", "1.0.1"))
        assertFalse(UpdateVersionUtils.isNewerVersion("v1.0.0", "1.0.1"))
    }

    @Test
    fun `selectApkAsset prefers signed release APK over unsigned or debug`() {
        val assets = listOf(
            GitHubReleaseAsset("PocketHF-debug.apk", 190_000_000L, "https://example.com/debug.apk"),
            GitHubReleaseAsset("PocketHF-release-unsigned.apk", 115_000_000L, "https://example.com/unsigned.apk"),
            GitHubReleaseAsset("PocketHF-release.apk", 116_000_000L, "https://example.com/release.apk")
        )
        val picked = UpdateVersionUtils.selectApkAsset(assets)
        assertEquals("PocketHF-release.apk", picked?.name)
    }

    @Test
    fun `selectApkAsset falls back to debug APK when only unsigned release exists`() {
        val assets = listOf(
            GitHubReleaseAsset("PocketHF-debug.apk", 190_000_000L, "https://example.com/debug.apk"),
            GitHubReleaseAsset("PocketHF-release-unsigned.apk", 115_000_000L, "https://example.com/unsigned.apk")
        )
        val picked = UpdateVersionUtils.selectApkAsset(assets)
        assertEquals("PocketHF-debug.apk", picked?.name)
    }
}
