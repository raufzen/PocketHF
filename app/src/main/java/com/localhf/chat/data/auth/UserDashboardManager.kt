package com.localhf.chat.data.auth

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.MessageDigest
import java.util.UUID

@Serializable
data class DashboardUserRecord(
    val userId: String,
    val displayName: String,
    val handle: String,
    val email: String = "",
    val passwordHash: String = "",
    val authProvider: String = "local",
    val isGuest: Boolean = false,
    val deviceLabel: String = "${Build.MANUFACTURER} ${Build.MODEL}",
    val registeredAt: Long = System.currentTimeMillis(),
    val lastSeenAt: Long = System.currentTimeMillis()
)

data class LiveDashboardState(
    val currentUser: DashboardUserRecord? = null,
    val onboardingHandled: Boolean = false,
    val users: List<DashboardUserRecord> = emptyList(),
    val cloudEndpointUrl: String = "",
    val cloudApiKey: String = "",
    val isSyncing: Boolean = false,
    val lastSyncAt: Long? = null,
    val syncMessage: String? = null
) {
    val activeNowCount: Int
        get() {
            val cutoff = System.currentTimeMillis() - ACTIVE_WINDOW_MS
            return users.count { it.lastSeenAt >= cutoff }.coerceAtLeast(if (currentUser != null) 1 else 0)
        }

    val totalRegisteredCount: Int
        get() = users.count { !it.isGuest }

    companion object {
        const val ACTIVE_WINDOW_MS = 5 * 60 * 1000L
    }
}

/**
 * Manages optional local/cloud user registration, sign-in, guest mode, active heartbeat,
 * and live registered/active user telemetry across local storage + optional Supabase/Firebase/REST sync.
 */
class UserDashboardManager(
    context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val prefs = context.getSharedPreferences("pockethf_auth_dash", Context.MODE_PRIVATE)
    private val directoryFile = File(context.filesDir, "auth/users_directory.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<LiveDashboardState> = _state.asStateFlow()

    private fun loadInitialState(): LiveDashboardState {
        val users = runCatching {
            if (directoryFile.isFile) json.decodeFromString<List<DashboardUserRecord>>(directoryFile.readText())
            else emptyList()
        }.getOrDefault(emptyList())
        val currentId = prefs.getString("current_user_id", null)
        val currentUser = users.firstOrNull { it.userId == currentId }
        return LiveDashboardState(
            currentUser = currentUser,
            onboardingHandled = prefs.getBoolean("onboarding_handled", false),
            users = users.sortedByDescending { it.lastSeenAt },
            cloudEndpointUrl = prefs.getString("cloud_endpoint_url", "").orEmpty(),
            cloudApiKey = prefs.getString("cloud_api_key", "").orEmpty()
        )
    }

    fun hashPassword(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("pockethf:$raw".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    suspend fun registerUser(
        displayName: String,
        handle: String,
        email: String,
        password: String
    ): Result<DashboardUserRecord> = withContext(Dispatchers.IO) {
        val cleanName = displayName.trim()
        val cleanHandle = handle.trim().let { if (it.startsWith("@")) it else "@$it" }
        val cleanEmail = email.trim().lowercase()
        if (cleanName.isBlank() || cleanHandle.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Enter a display name and handle."))
        }
        val existing = _state.value.users
        if (cleanEmail.isNotBlank() && existing.any { !it.isGuest && it.email.equals(cleanEmail, true) }) {
            return@withContext Result.failure(IllegalStateException("An account with this email already exists."))
        }
        if (existing.any { !it.isGuest && it.handle.equals(cleanHandle, true) }) {
            return@withContext Result.failure(IllegalStateException("Handle $cleanHandle is already taken."))
        }

        val now = System.currentTimeMillis()
        val user = DashboardUserRecord(
            userId = UUID.randomUUID().toString(),
            displayName = cleanName,
            handle = cleanHandle,
            email = cleanEmail,
            passwordHash = if (password.isNotBlank()) hashPassword(password) else "",
            isGuest = false,
            registeredAt = now,
            lastSeenAt = now
        )
        val updated = (listOf(user) + existing).sortedByDescending { it.lastSeenAt }
        persistLocal(updated, user.userId, onboardingHandled = true)
        _state.value = _state.value.copy(
            currentUser = user,
            onboardingHandled = true,
            users = updated
        )
        syncCloudIfConfigured()
        Result.success(user)
    }

    suspend fun loginUser(identifier: String, password: String): Result<DashboardUserRecord> =
        withContext(Dispatchers.IO) {
            val clean = identifier.trim()
            val list = _state.value.users
            val found = list.firstOrNull {
                !it.isGuest && (it.email.equals(clean, true) || it.handle.equals(clean, true) || it.handle.equals("@$clean", true))
            } ?: return@withContext Result.failure(IllegalStateException("No matching local/synced account found."))

            if (found.passwordHash.isNotBlank() && found.passwordHash != hashPassword(password)) {
                return@withContext Result.failure(IllegalArgumentException("Incorrect password."))
            }
            val active = found.copy(lastSeenAt = System.currentTimeMillis())
            val updated = list.map { if (it.userId == active.userId) active else it }
                .sortedByDescending { it.lastSeenAt }
            persistLocal(updated, active.userId, onboardingHandled = true)
            _state.value = _state.value.copy(
                currentUser = active,
                onboardingHandled = true,
                users = updated
            )
            syncCloudIfConfigured()
            Result.success(active)
        }

    suspend fun continueAsGuest(): DashboardUserRecord = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val guest = DashboardUserRecord(
            userId = "guest_${UUID.randomUUID().toString().take(8)}",
            displayName = "Guest Builder",
            handle = "@guest",
            authProvider = "guest",
            isGuest = true,
            registeredAt = now,
            lastSeenAt = now
        )
        val updated = (listOf(guest) + _state.value.users.filterNot { it.userId == guest.userId })
            .sortedByDescending { it.lastSeenAt }
        persistLocal(updated, guest.userId, onboardingHandled = true)
        _state.value = _state.value.copy(
            currentUser = guest,
            onboardingHandled = true,
            users = updated
        )
        guest
    }

    suspend fun signInWithGoogleAccount(email: String, displayName: String? = null): DashboardUserRecord =
        withContext(Dispatchers.IO) {
            val cleanEmail = email.trim().lowercase()
            val derivedName = displayName?.takeIf { it.isNotBlank() }
                ?: cleanEmail.substringBefore('@').replaceFirstChar { it.uppercase() }
            val derivedHandle = "@" + cleanEmail.substringBefore('@').replace(Regex("[^a-zA-Z0-9._-]"), "")
            val now = System.currentTimeMillis()
            val existing = _state.value.users.firstOrNull { !it.isGuest && it.email.equals(cleanEmail, true) }
            val record = existing?.copy(
                displayName = derivedName,
                authProvider = "google",
                lastSeenAt = now
            ) ?: DashboardUserRecord(
                userId = "google_${cleanEmail.hashCode().toUInt()}",
                displayName = derivedName,
                handle = derivedHandle,
                email = cleanEmail,
                authProvider = "google",
                isGuest = false,
                registeredAt = now,
                lastSeenAt = now
            )
            val updated = (listOf(record) + _state.value.users.filterNot { it.userId == record.userId })
                .sortedByDescending { it.lastSeenAt }
            persistLocal(updated, record.userId, onboardingHandled = true)
            _state.value = _state.value.copy(
                currentUser = record,
                onboardingHandled = true,
                users = updated
            )
            syncCloudIfConfigured()
            record
        }

    fun signOut() {
        prefs.edit().remove("current_user_id").apply()
        _state.value = _state.value.copy(currentUser = null)
    }

    fun configureCloudSync(endpointUrl: String, apiKey: String) {
        val cleanUrl = endpointUrl.trim().trimEnd('/')
        val cleanKey = apiKey.trim()
        prefs.edit()
            .putString("cloud_endpoint_url", cleanUrl)
            .putString("cloud_api_key", cleanKey)
            .apply()
        _state.value = _state.value.copy(
            cloudEndpointUrl = cleanUrl,
            cloudApiKey = cleanKey,
            syncMessage = if (cleanUrl.isBlank()) "Cloud sync disabled (local telemetry active)" else "Cloud endpoint saved"
        )
    }

    suspend fun sendHeartbeatAndRefresh() = withContext(Dispatchers.IO) {
        val cur = _state.value.currentUser ?: return@withContext
        val refreshed = cur.copy(lastSeenAt = System.currentTimeMillis())
        val updated = _state.value.users.map { if (it.userId == refreshed.userId) refreshed else it }
            .ifEmpty { listOf(refreshed) }
            .sortedByDescending { it.lastSeenAt }
        persistLocal(updated, refreshed.userId, onboardingHandled = _state.value.onboardingHandled)
        _state.value = _state.value.copy(currentUser = refreshed, users = updated)
        syncCloudIfConfigured()
    }

    suspend fun syncCloudIfConfigured() = withContext(Dispatchers.IO) {
        val st = _state.value
        val url = st.cloudEndpointUrl.trim()
        if (url.isBlank()) return@withContext

        _state.value = st.copy(isSyncing = true, syncMessage = null)
        runCatching {
            val user = st.currentUser
            if (user != null) {
                // Redact passwordHash before syncing any record to external REST
                val safeRecord = user.copy(passwordHash = "")
                val body = json.encodeToString(safeRecord).toRequestBody("application/json".toMediaType())
                val targetUrl = if (url.endsWith(".json")) {
                    // Firebase RTDB style: <db>/users/<userId>.json
                    url.removeSuffix(".json") + "/${safeRecord.userId}.json" +
                        if (st.cloudApiKey.isNotBlank()) "?auth=${st.cloudApiKey}" else ""
                } else {
                    // Supabase / generic REST upsert endpoint
                    url
                }
                val reqBuilder = Request.Builder().url(targetUrl)
                if (url.endsWith(".json")) {
                    reqBuilder.put(body)
                } else {
                    reqBuilder.post(body)
                        .header("Prefer", "resolution=merge-duplicates")
                    if (st.cloudApiKey.isNotBlank()) {
                        reqBuilder.header("apikey", st.cloudApiKey)
                        reqBuilder.header("Authorization", "Bearer ${st.cloudApiKey}")
                    }
                }
                okHttpClient.newCall(reqBuilder.build()).execute().close()
            }

            // Pull directory snapshot if endpoint supports GET
            val getUrl = if (url.endsWith(".json") && st.cloudApiKey.isNotBlank()) "$url?auth=${st.cloudApiKey}" else url
            val getReq = Request.Builder().url(getUrl).apply {
                if (!url.endsWith(".json") && st.cloudApiKey.isNotBlank()) {
                    header("apikey", st.cloudApiKey)
                    header("Authorization", "Bearer ${st.cloudApiKey}")
                }
            }.build()

            okHttpClient.newCall(getReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty().trim()
                    val remoteList = parseRemoteUsersJson(raw)
                    if (remoteList.isNotEmpty()) {
                        val merged = mergeUserLists(_state.value.users, remoteList)
                        persistLocal(merged, _state.value.currentUser?.userId, _state.value.onboardingHandled)
                        _state.value = _state.value.copy(
                            users = merged,
                            lastSyncAt = System.currentTimeMillis(),
                            syncMessage = "Synced ${merged.size} user(s) from cloud"
                        )
                    } else {
                        _state.value = _state.value.copy(
                            lastSyncAt = System.currentTimeMillis(),
                            syncMessage = "Cloud heartbeat sent"
                        )
                    }
                } else {
                    _state.value = _state.value.copy(syncMessage = "Cloud sync HTTP ${resp.code}")
                }
            }
        }.onFailure { err ->
            _state.value = _state.value.copy(syncMessage = "Cloud sync notice: ${err.message}")
        }
        _state.value = _state.value.copy(isSyncing = false)
    }

    private fun parseRemoteUsersJson(raw: String): List<DashboardUserRecord> {
        if (raw.isBlank() || raw == "null") return emptyList()
        return runCatching {
            if (raw.startsWith("[")) {
                json.decodeFromString<List<DashboardUserRecord>>(raw)
            } else if (raw.startsWith("{")) {
                val map = json.decodeFromString<Map<String, DashboardUserRecord>>(raw)
                map.values.toList()
            } else emptyList()
        }.getOrDefault(emptyList())
    }

    private fun mergeUserLists(
        local: List<DashboardUserRecord>,
        remote: List<DashboardUserRecord>
    ): List<DashboardUserRecord> {
        val byId = linkedMapOf<String, DashboardUserRecord>()
        (local + remote).forEach { item ->
            val prev = byId[item.userId]
            if (prev == null || item.lastSeenAt > prev.lastSeenAt) {
                byId[item.userId] = item.copy(passwordHash = prev?.passwordHash ?: item.passwordHash)
            }
        }
        return byId.values.sortedByDescending { it.lastSeenAt }
    }

    private fun persistLocal(
        users: List<DashboardUserRecord>,
        currentUserId: String?,
        onboardingHandled: Boolean
    ) {
        directoryFile.parentFile?.mkdirs()
        directoryFile.writeText(json.encodeToString(users))
        prefs.edit().apply {
            if (currentUserId != null) putString("current_user_id", currentUserId)
            putBoolean("onboarding_handled", onboardingHandled)
        }.apply()
    }
}
