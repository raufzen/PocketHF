package com.localhf.chat

import com.localhf.chat.data.agent.AgentToolExecutor
import com.localhf.chat.data.auth.DashboardUserRecord
import com.localhf.chat.data.auth.LiveDashboardState
import com.localhf.chat.data.github.GitHubUserProfile
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class V110FeaturesTest {

    @Test
    fun androidAutomationToolTags_parseCleanly() {
        val tree = AgentToolExecutor.parseToolTag("[[TOOL:android_ui_tree|{}]]")
        assertNotNull(tree)
        assertEquals("android_ui_tree", tree?.name)

        val tap = AgentToolExecutor.parseToolTag("[[TOOL:android_tap|{\"elementId\":\"e5\"}]]")
        assertNotNull(tap)
        assertEquals("android_tap", tap?.name)

        val launch = AgentToolExecutor.parseToolTag("[[TOOL:android_launch_app|{\"packageName\":\"com.android.settings\"}]]")
        assertNotNull(launch)
        assertEquals("android_launch_app", launch?.name)
    }

    @Test
    fun liveDashboardState_countsActiveAndRegisteredUsers() {
        val now = System.currentTimeMillis()
        val state = LiveDashboardState(
            currentUser = DashboardUserRecord("1", "Rauf", "@raufzen", isGuest = false, lastSeenAt = now),
            users = listOf(
                DashboardUserRecord("1", "Rauf", "@raufzen", isGuest = false, lastSeenAt = now),
                DashboardUserRecord("2", "Guest", "@guest", isGuest = true, lastSeenAt = now - 30_000L),
                DashboardUserRecord("3", "OldUser", "@old", isGuest = false, lastSeenAt = now - 30 * 60_000L)
            )
        )
        assertEquals(2, state.activeNowCount)
        assertEquals(2, state.totalRegisteredCount)
    }

    @Test
    fun gitHubUserProfile_deserializesCleanly() {
        val raw = """{"login":"raufzen","id":123,"name":"Rauf","bio":"AI Builder","public_repos":44,"followers":99,"following":10}"""
        val profile = Json { ignoreUnknownKeys = true }.decodeFromString<GitHubUserProfile>(raw)
        assertEquals("raufzen", profile.login)
        assertEquals(44, profile.publicRepos)
        assertEquals(99, profile.followers)
    }
}
