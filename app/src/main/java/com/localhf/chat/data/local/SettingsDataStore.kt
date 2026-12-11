package com.localhf.chat.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.localhf.chat.data.remote.RemoteModelOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "pockethf_settings")

enum class AiProvider(val displayName: String, val badge: String) {
    LOCAL("Local Offline (GGUF)", "Local"),
    ANTIGRAVITY("AntiGravity (agy)", "AGY"),
    GEMINI("Google Gemini (API Key)", "Gemini"),
    CODEX("Codex / OpenAI", "Codex"),
    CLAUDE("Claude / Anthropic", "Claude"),
    OPENCODE("OpenCode / DeepSeek", "OpenCode"),
    CUSTOM("Custom Provider (OpenAI-compatible)", "Custom")
}

enum class TtsEngine(val label: String) {
    AUTO("Auto (Gemini TTS → Offline)"),
    GEMINI("Google Gemini TTS"),
    ELEVENLABS("ElevenLabs Cloud"),
    OFFLINE("Offline Android TTS")
}

@Serializable
data class CustomSlashCommand(
    val id: String,
    val command: String, // without leading slash, e.g. "review"
    val description: String,
    val template: String // uses $INPUT for user text
)

@Serializable
data class AgentMemoryItem(
    val id: String,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class UserNoteItem(
    val id: String,
    val title: String,
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class PromptTemplate(
    val id: String,
    val title: String,
    val content: String
)

/**
 * One user-added OpenAI-compatible endpoint (OpenRouter, Groq, Together, Ollama, LM Studio, a proxy...).
 * Its discovered model list is cached here so the chat model picker works offline after the first fetch.
 */
@Serializable
data class CustomProviderConfig(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String = "",
    val models: List<RemoteModelOption> = emptyList()
)

data class AppSettings(
    val hfToken: String = "",
    val activeModelId: String = "",
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val temperature: Float = 0.4f,
    val topP: Float = 0.9f,
    val maxTokens: Int = 768,
    val contextSize: Int = 4096,
    val threads: Int = 0, // 0 = Auto
    val autoCheckUpdates: Boolean = true,
    val activeProvider: AiProvider = AiProvider.LOCAL,
    val geminiApiKeys: List<String> = emptyList(),
    val activeGeminiKeyIndex: Int = 0,
    val activeGeminiModel: String = "",
    val geminiImageModel: String = "",
    val agyModel: String = "gemini-2.5-pro",
    val codexApiKey: String = "",
    val codexBaseUrl: String = DEFAULT_OPENAI_BASE_URL,
    val codexModel: String = "",
    val claudeApiKey: String = "",
    val claudeBaseUrl: String = DEFAULT_CLAUDE_BASE_URL,
    val claudeModel: String = "",
    val openCodeApiKey: String = "",
    val openCodeBaseUrl: String = DEFAULT_DEEPSEEK_BASE_URL,
    val openCodeModel: String = "",
    val customProviders: List<CustomProviderConfig> = emptyList(),
    val activeCustomProviderId: String = "",
    val activeCustomModel: String = "",
    val agentModeEnabled: Boolean = true,
    val autoApproveSafeTools: Boolean = true,
    val autoSpeakReplies: Boolean = false,
    val ttsEngine: TtsEngine = TtsEngine.AUTO,
    val geminiTtsModel: String = "",
    val geminiTtsVoice: String = DEFAULT_GEMINI_TTS_VOICE,
    val elevenLabsApiKey: String = "",
    val elevenLabsVoiceId: String = DEFAULT_ELEVENLABS_VOICE_ID,
    val themeMode: String = "DARK", // "SYSTEM", "LIGHT", "DARK"
    val lightThemeId: String = "porcelain",
    val darkThemeId: String = "discord",
    val chatFontScale: Float = 1.0f,
    val userName: String = "Explorer",
    val userHandle: String = "@local",
    val userBio: String = "Offline & Hybrid AI Builder",
    val userAvatarPath: String = "",
    val globalContext: String = "",
    val jarvisEnabled: Boolean = true,
    val jarvisWakePhrase: String = "Hey Jarvis",
    val jarvisAutoListen: Boolean = true,
    val jarvisConfirmTools: Boolean = true,
    val linuxMirror: String = "GITHUB",
    val memories: List<AgentMemoryItem> = emptyList(),
    val customSlashCommands: List<CustomSlashCommand> = emptyList(),
    val notes: List<UserNoteItem> = emptyList(),
    val pinnedConversationIds: Set<Long> = emptySet(),
    val rawPromptMode: Boolean = false,
    val deviceAccessMode: String = "SANDBOX",
    val agentDeviceShellEnabled: Boolean = false,
    val agentWebFetchEnabled: Boolean = true,
    val gitHubToken: String = "",
    val themeQuickPanelEnabled: Boolean = false,
    val agentAndroidAutomationEnabled: Boolean = false,
    val liquidGlassUiEnabled: Boolean = true,
    val promptTemplates: List<PromptTemplate> = DEFAULT_TEMPLATES
) {
    val activeGeminiApiKey: String?
        get() = geminiApiKeys.getOrNull(activeGeminiKeyIndex) ?: geminiApiKeys.firstOrNull()

    /** The custom provider currently selected in chat (falls back to the first one). */
    val activeCustomProvider: CustomProviderConfig?
        get() = customProviders.firstOrNull { it.id == activeCustomProviderId }
            ?: customProviders.firstOrNull()

    fun isProviderConfigured(provider: AiProvider): Boolean = when (provider) {
        AiProvider.LOCAL -> true
        AiProvider.ANTIGRAVITY -> true
        AiProvider.GEMINI -> geminiApiKeys.isNotEmpty()
        AiProvider.CODEX -> codexApiKey.isNotBlank() && codexBaseUrl.isNotBlank()
        AiProvider.CLAUDE -> claudeApiKey.isNotBlank() && claudeBaseUrl.isNotBlank()
        AiProvider.OPENCODE -> openCodeBaseUrl.isNotBlank() && (openCodeApiKey.isNotBlank() || openCodeBaseUrl.contains("127.0.0.1") || openCodeBaseUrl.contains("localhost"))
        AiProvider.CUSTOM -> {
            val custom = activeCustomProvider
            custom != null && custom.baseUrl.isNotBlank()
        }
    }

    companion object {
        val DEFAULT_TEMPLATES = listOf(
            PromptTemplate("tpl_code", "Code Review", "Review this code for bugs, edge cases, and performance bottlenecks:\n\n"),
            PromptTemplate("tpl_explain", "Concise Summary", "Summarize the key points in 5 crisp bullet points:\n\n"),
            PromptTemplate("tpl_raw", "Raw Unfiltered Test", "Respond directly with exact technical details and no extra filler:\n\n")
        )
        const val DEFAULT_SYSTEM_PROMPT =
            "You are PocketHF, a helpful, concise AI assistant running on the user's Android device."
        const val DEFAULT_ELEVENLABS_VOICE_ID = "21m00Tcm4TlvDq8ikWAM"
        const val DEFAULT_GEMINI_TTS_VOICE = "Kore"
        const val DEFAULT_OPENAI_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_CLAUDE_BASE_URL = "https://api.anthropic.com"
        const val DEFAULT_DEEPSEEK_BASE_URL = "https://api.deepseek.com/v1"
        val GEMINI_VOICES = listOf("Kore", "Puck", "Aoede", "Charon", "Fenrir", "Zephyr")
    }
}

class SettingsDataStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val HF_TOKEN = stringPreferencesKey("hf_token")
        val ACTIVE_MODEL_ID = stringPreferencesKey("active_model_id")
        val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
        val TEMPERATURE = floatPreferencesKey("temperature")
        val TOP_P = floatPreferencesKey("top_p")
        val MAX_TOKENS = intPreferencesKey("max_tokens")
        val CONTEXT_SIZE = intPreferencesKey("context_size")
        val THREADS = intPreferencesKey("threads")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val GEMINI_API_KEYS = stringPreferencesKey("gemini_api_keys")
        val ACTIVE_GEMINI_KEY_INDEX = intPreferencesKey("active_gemini_key_index")
        val ACTIVE_GEMINI_MODEL = stringPreferencesKey("active_gemini_model")
        val GEMINI_IMAGE_MODEL = stringPreferencesKey("gemini_image_model")
        val AGY_MODEL = stringPreferencesKey("agy_model")
        val CODEX_API_KEY = stringPreferencesKey("codex_api_key")
        val CODEX_BASE_URL = stringPreferencesKey("codex_base_url")
        val CODEX_MODEL = stringPreferencesKey("codex_model")
        val CLAUDE_API_KEY = stringPreferencesKey("claude_api_key")
        val CLAUDE_BASE_URL = stringPreferencesKey("claude_base_url")
        val CLAUDE_MODEL = stringPreferencesKey("claude_model")
        val OPENCODE_API_KEY = stringPreferencesKey("opencode_api_key")
        val OPENCODE_BASE_URL = stringPreferencesKey("opencode_base_url")
        val OPENCODE_MODEL = stringPreferencesKey("opencode_model")
        val CUSTOM_PROVIDERS_JSON = stringPreferencesKey("custom_providers_json")
        val CUSTOM_PROVIDER_ID = stringPreferencesKey("custom_provider_id")
        val CUSTOM_MODEL = stringPreferencesKey("custom_model")
        val AGENT_MODE_ENABLED = booleanPreferencesKey("agent_mode_enabled")
        val AUTO_APPROVE_SAFE_TOOLS = booleanPreferencesKey("auto_approve_safe_tools")
        val AUTO_SPEAK_REPLIES = booleanPreferencesKey("auto_speak_replies")
        val TTS_ENGINE = stringPreferencesKey("tts_engine")
        val GEMINI_TTS_MODEL = stringPreferencesKey("gemini_tts_model")
        val GEMINI_TTS_VOICE = stringPreferencesKey("gemini_tts_voice")
        val ELEVENLABS_API_KEY = stringPreferencesKey("elevenlabs_api_key")
        val ELEVENLABS_VOICE_ID = stringPreferencesKey("elevenlabs_voice_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LIGHT_THEME_ID = stringPreferencesKey("light_theme_id")
        val DARK_THEME_ID = stringPreferencesKey("dark_theme_id")
        val CHAT_FONT_SCALE = floatPreferencesKey("chat_font_scale")
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_HANDLE = stringPreferencesKey("user_handle")
        val USER_BIO = stringPreferencesKey("user_bio")
        val USER_AVATAR_PATH = stringPreferencesKey("user_avatar_path")
        val GLOBAL_CONTEXT = stringPreferencesKey("global_context")
        val JARVIS_ENABLED = booleanPreferencesKey("jarvis_enabled")
        val JARVIS_WAKE_PHRASE = stringPreferencesKey("jarvis_wake_phrase")
        val JARVIS_AUTO_LISTEN = booleanPreferencesKey("jarvis_auto_listen")
        val JARVIS_CONFIRM_TOOLS = booleanPreferencesKey("jarvis_confirm_tools")
        val LINUX_MIRROR = stringPreferencesKey("linux_mirror")
        val MEMORIES_JSON = stringPreferencesKey("memories_json")
        val CUSTOM_COMMANDS_JSON = stringPreferencesKey("custom_commands_json")
        val NOTES_JSON = stringPreferencesKey("notes_json")
        val PINNED_CHATS = stringPreferencesKey("pinned_chats")
        val RAW_PROMPT_MODE = booleanPreferencesKey("raw_prompt_mode")
        val DEVICE_ACCESS_MODE = stringPreferencesKey("device_access_mode")
        val AGENT_DEVICE_SHELL = booleanPreferencesKey("agent_device_shell")
        val AGENT_WEB_FETCH = booleanPreferencesKey("agent_web_fetch")
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val THEME_QUICK_PANEL = booleanPreferencesKey("theme_quick_panel")
        val AGENT_ANDROID_AUTOMATION = booleanPreferencesKey("agent_android_automation")
        val LIQUID_GLASS_UI = booleanPreferencesKey("liquid_glass_ui")
        val PROMPT_TEMPLATES_JSON = stringPreferencesKey("prompt_templates_json")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val rawKeys = prefs[Keys.GEMINI_API_KEYS].orEmpty()
        val parsedKeys = rawKeys.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        val provider = runCatching {
            AiProvider.valueOf(prefs[Keys.ACTIVE_PROVIDER] ?: AiProvider.LOCAL.name)
        }.getOrDefault(AiProvider.LOCAL)
        val ttsEngine = runCatching {
            TtsEngine.valueOf(prefs[Keys.TTS_ENGINE] ?: TtsEngine.AUTO.name)
        }.getOrDefault(TtsEngine.AUTO)

        val memories = runCatching {
            val raw = prefs[Keys.MEMORIES_JSON].orEmpty()
            if (raw.isBlank()) emptyList() else json.decodeFromString<List<AgentMemoryItem>>(raw)
        }.getOrDefault(emptyList())

        val customCommands = runCatching {
            val raw = prefs[Keys.CUSTOM_COMMANDS_JSON].orEmpty()
            if (raw.isBlank()) emptyList() else json.decodeFromString<List<CustomSlashCommand>>(raw)
        }.getOrDefault(emptyList())

        val notes = runCatching {
            val raw = prefs[Keys.NOTES_JSON].orEmpty()
            if (raw.isBlank()) emptyList() else json.decodeFromString<List<UserNoteItem>>(raw)
        }.getOrDefault(emptyList())

        val pinnedIds = prefs[Keys.PINNED_CHATS].orEmpty()
            .split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .toSet()

        val templates = runCatching {
            val raw = prefs[Keys.PROMPT_TEMPLATES_JSON].orEmpty()
            if (raw.isBlank()) AppSettings.DEFAULT_TEMPLATES else json.decodeFromString<List<PromptTemplate>>(raw)
        }.getOrDefault(AppSettings.DEFAULT_TEMPLATES)

        val customProviders = runCatching {
            val raw = prefs[Keys.CUSTOM_PROVIDERS_JSON].orEmpty()
            if (raw.isBlank()) emptyList() else json.decodeFromString<List<CustomProviderConfig>>(raw)
        }.getOrDefault(emptyList())

        AppSettings(
            hfToken = prefs[Keys.HF_TOKEN].orEmpty(),
            activeModelId = prefs[Keys.ACTIVE_MODEL_ID].orEmpty(),
            systemPrompt = prefs[Keys.SYSTEM_PROMPT] ?: AppSettings.DEFAULT_SYSTEM_PROMPT,
            temperature = prefs[Keys.TEMPERATURE] ?: 0.4f,
            topP = prefs[Keys.TOP_P] ?: 0.9f,
            maxTokens = prefs[Keys.MAX_TOKENS] ?: 768,
            contextSize = prefs[Keys.CONTEXT_SIZE] ?: 4096,
            threads = prefs[Keys.THREADS] ?: 0,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            activeProvider = provider,
            geminiApiKeys = parsedKeys,
            activeGeminiKeyIndex = (prefs[Keys.ACTIVE_GEMINI_KEY_INDEX] ?: 0)
                .coerceIn(0, (parsedKeys.size - 1).coerceAtLeast(0)),
            activeGeminiModel = prefs[Keys.ACTIVE_GEMINI_MODEL].orEmpty(),
            geminiImageModel = prefs[Keys.GEMINI_IMAGE_MODEL].orEmpty(),
            agyModel = prefs[Keys.AGY_MODEL]?.ifBlank { "gemini-2.5-pro" } ?: "gemini-2.5-pro",
            codexApiKey = prefs[Keys.CODEX_API_KEY].orEmpty(),
            codexBaseUrl = prefs[Keys.CODEX_BASE_URL]?.ifBlank { AppSettings.DEFAULT_OPENAI_BASE_URL }
                ?: AppSettings.DEFAULT_OPENAI_BASE_URL,
            codexModel = prefs[Keys.CODEX_MODEL].orEmpty(),
            claudeApiKey = prefs[Keys.CLAUDE_API_KEY].orEmpty(),
            claudeBaseUrl = prefs[Keys.CLAUDE_BASE_URL]?.ifBlank { AppSettings.DEFAULT_CLAUDE_BASE_URL }
                ?: AppSettings.DEFAULT_CLAUDE_BASE_URL,
            claudeModel = prefs[Keys.CLAUDE_MODEL].orEmpty(),
            openCodeApiKey = prefs[Keys.OPENCODE_API_KEY].orEmpty(),
            openCodeBaseUrl = prefs[Keys.OPENCODE_BASE_URL]?.ifBlank { AppSettings.DEFAULT_DEEPSEEK_BASE_URL }
                ?: AppSettings.DEFAULT_DEEPSEEK_BASE_URL,
            openCodeModel = prefs[Keys.OPENCODE_MODEL].orEmpty(),
            customProviders = customProviders,
            activeCustomProviderId = prefs[Keys.CUSTOM_PROVIDER_ID].orEmpty()
                .ifBlank { customProviders.firstOrNull()?.id.orEmpty() },
            activeCustomModel = prefs[Keys.CUSTOM_MODEL].orEmpty(),
            agentModeEnabled = prefs[Keys.AGENT_MODE_ENABLED] ?: true,
            autoApproveSafeTools = prefs[Keys.AUTO_APPROVE_SAFE_TOOLS] ?: true,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: false,
            ttsEngine = ttsEngine,
            geminiTtsModel = prefs[Keys.GEMINI_TTS_MODEL].orEmpty(),
            geminiTtsVoice = prefs[Keys.GEMINI_TTS_VOICE] ?: AppSettings.DEFAULT_GEMINI_TTS_VOICE,
            elevenLabsApiKey = prefs[Keys.ELEVENLABS_API_KEY].orEmpty(),
            elevenLabsVoiceId = prefs[Keys.ELEVENLABS_VOICE_ID]
                ?.ifBlank { AppSettings.DEFAULT_ELEVENLABS_VOICE_ID }
                ?: AppSettings.DEFAULT_ELEVENLABS_VOICE_ID,
            themeMode = prefs[Keys.THEME_MODE] ?: "DARK",
            lightThemeId = prefs[Keys.LIGHT_THEME_ID] ?: "porcelain",
            darkThemeId = prefs[Keys.DARK_THEME_ID] ?: "discord",
            chatFontScale = prefs[Keys.CHAT_FONT_SCALE] ?: 1.0f,
            userName = prefs[Keys.USER_NAME]?.ifBlank { "Explorer" } ?: "Explorer",
            userHandle = prefs[Keys.USER_HANDLE]?.ifBlank { "@local" } ?: "@local",
            userBio = prefs[Keys.USER_BIO] ?: "Offline & Hybrid AI Builder",
            userAvatarPath = prefs[Keys.USER_AVATAR_PATH].orEmpty(),
            globalContext = prefs[Keys.GLOBAL_CONTEXT].orEmpty(),
            jarvisEnabled = prefs[Keys.JARVIS_ENABLED] ?: true,
            jarvisWakePhrase = prefs[Keys.JARVIS_WAKE_PHRASE]?.ifBlank { "Hey Jarvis" } ?: "Hey Jarvis",
            jarvisAutoListen = prefs[Keys.JARVIS_AUTO_LISTEN] ?: true,
            jarvisConfirmTools = prefs[Keys.JARVIS_CONFIRM_TOOLS] ?: true,
            linuxMirror = prefs[Keys.LINUX_MIRROR] ?: "GITHUB",
            memories = memories,
            customSlashCommands = customCommands,
            notes = notes,
            pinnedConversationIds = pinnedIds,
            rawPromptMode = prefs[Keys.RAW_PROMPT_MODE] ?: false,
            deviceAccessMode = prefs[Keys.DEVICE_ACCESS_MODE] ?: "SANDBOX",
            agentDeviceShellEnabled = prefs[Keys.AGENT_DEVICE_SHELL] ?: false,
            agentWebFetchEnabled = prefs[Keys.AGENT_WEB_FETCH] ?: true,
            gitHubToken = prefs[Keys.GITHUB_TOKEN].orEmpty(),
            themeQuickPanelEnabled = prefs[Keys.THEME_QUICK_PANEL] ?: false,
            agentAndroidAutomationEnabled = prefs[Keys.AGENT_ANDROID_AUTOMATION] ?: false,
            liquidGlassUiEnabled = prefs[Keys.LIQUID_GLASS_UI] ?: true,
            promptTemplates = templates
        )
    }

    suspend fun setHfToken(token: String) {
        context.dataStore.edit { it[Keys.HF_TOKEN] = token.trim() }
    }

    suspend fun setActiveModelId(modelId: String) {
        context.dataStore.edit { it[Keys.ACTIVE_MODEL_ID] = modelId }
    }

    suspend fun setSystemPrompt(prompt: String) {
        context.dataStore.edit { it[Keys.SYSTEM_PROMPT] = prompt }
    }

    suspend fun setTemperature(value: Float) {
        context.dataStore.edit { it[Keys.TEMPERATURE] = value.coerceIn(0f, 1.5f) }
    }

    suspend fun setTopP(value: Float) {
        context.dataStore.edit { it[Keys.TOP_P] = value.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setMaxTokens(value: Int) {
        context.dataStore.edit { it[Keys.MAX_TOKENS] = value.coerceIn(64, 4096) }
    }

    suspend fun setContextSize(value: Int) {
        context.dataStore.edit { it[Keys.CONTEXT_SIZE] = value.coerceIn(512, 8192) }
    }

    suspend fun setThreads(value: Int) {
        context.dataStore.edit { it[Keys.THREADS] = value.coerceIn(0, 8) }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setActiveProvider(provider: AiProvider) {
        context.dataStore.edit { it[Keys.ACTIVE_PROVIDER] = provider.name }
    }

    suspend fun addGeminiApiKey(newKey: String) {
        val trimmed = newKey.trim()
        if (trimmed.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.GEMINI_API_KEYS].orEmpty()
                .split("\n").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
            if (!current.contains(trimmed)) {
                current.add(trimmed)
                prefs[Keys.GEMINI_API_KEYS] = current.joinToString("\n")
                prefs[Keys.ACTIVE_GEMINI_KEY_INDEX] = current.lastIndex
            }
        }
    }

    suspend fun removeGeminiApiKey(index: Int) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.GEMINI_API_KEYS].orEmpty()
                .split("\n").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
            if (index in current.indices) {
                current.removeAt(index)
                prefs[Keys.GEMINI_API_KEYS] = current.joinToString("\n")
                prefs[Keys.ACTIVE_GEMINI_KEY_INDEX] = 0
                if (current.isEmpty() && prefs[Keys.ACTIVE_PROVIDER] == AiProvider.GEMINI.name) {
                    prefs[Keys.ACTIVE_PROVIDER] = AiProvider.LOCAL.name
                }
            }
        }
    }

    suspend fun setActiveGeminiKeyIndex(index: Int) {
        context.dataStore.edit { it[Keys.ACTIVE_GEMINI_KEY_INDEX] = index.coerceAtLeast(0) }
    }

    suspend fun setActiveGeminiModel(modelName: String) {
        context.dataStore.edit { it[Keys.ACTIVE_GEMINI_MODEL] = modelName.trim() }
    }

    suspend fun setGeminiImageModel(modelName: String) {
        context.dataStore.edit { it[Keys.GEMINI_IMAGE_MODEL] = modelName.trim() }
    }

    suspend fun setCodexConfig(apiKey: String, baseUrl: String, model: String) {
        context.dataStore.edit {
            it[Keys.CODEX_API_KEY] = apiKey.trim()
            it[Keys.CODEX_BASE_URL] = baseUrl.trim().trimEnd('/').ifEmpty { AppSettings.DEFAULT_OPENAI_BASE_URL }
            it[Keys.CODEX_MODEL] = model.trim()
        }
    }

    suspend fun setClaudeConfig(apiKey: String, baseUrl: String, model: String) {
        context.dataStore.edit {
            it[Keys.CLAUDE_API_KEY] = apiKey.trim()
            it[Keys.CLAUDE_BASE_URL] = baseUrl.trim().trimEnd('/').ifEmpty { AppSettings.DEFAULT_CLAUDE_BASE_URL }
            it[Keys.CLAUDE_MODEL] = model.trim()
        }
    }

    suspend fun setOpenCodeConfig(apiKey: String, baseUrl: String, model: String) {
        context.dataStore.edit {
            it[Keys.OPENCODE_API_KEY] = apiKey.trim()
            it[Keys.OPENCODE_BASE_URL] = baseUrl.trim().trimEnd('/').ifEmpty { AppSettings.DEFAULT_DEEPSEEK_BASE_URL }
            it[Keys.OPENCODE_MODEL] = model.trim()
        }
    }

    suspend fun upsertCustomProvider(provider: CustomProviderConfig) {
        context.dataStore.edit { prefs ->
            val list = runCatching {
                val raw = prefs[Keys.CUSTOM_PROVIDERS_JSON].orEmpty()
                if (raw.isBlank()) mutableListOf() else json.decodeFromString<List<CustomProviderConfig>>(raw).toMutableList()
            }.getOrElse { mutableListOf() }
            val clean = provider.copy(
                name = provider.name.trim().ifBlank { "Custom Provider" },
                baseUrl = provider.baseUrl.trim().trimEnd('/'),
                apiKey = provider.apiKey.trim()
            )
            list.removeAll { it.id == clean.id }
            list.add(clean)
            prefs[Keys.CUSTOM_PROVIDERS_JSON] = json.encodeToString(list)
            if (prefs[Keys.CUSTOM_PROVIDER_ID].isNullOrBlank()) prefs[Keys.CUSTOM_PROVIDER_ID] = clean.id
        }
    }

    suspend fun removeCustomProvider(id: String) {
        context.dataStore.edit { prefs ->
            val list = runCatching {
                val raw = prefs[Keys.CUSTOM_PROVIDERS_JSON].orEmpty()
                if (raw.isBlank()) mutableListOf() else json.decodeFromString<List<CustomProviderConfig>>(raw).toMutableList()
            }.getOrElse { mutableListOf() }
            list.removeAll { it.id == id }
            prefs[Keys.CUSTOM_PROVIDERS_JSON] = json.encodeToString(list)
            if (prefs[Keys.CUSTOM_PROVIDER_ID] == id) {
                prefs[Keys.CUSTOM_PROVIDER_ID] = list.firstOrNull()?.id.orEmpty()
                prefs[Keys.CUSTOM_MODEL] = ""
            }
            if (list.isEmpty() && prefs[Keys.ACTIVE_PROVIDER] == AiProvider.CUSTOM.name) {
                prefs[Keys.ACTIVE_PROVIDER] = AiProvider.LOCAL.name
            }
        }
    }

    suspend fun setCustomProviderModels(id: String, models: List<RemoteModelOption>) {
        context.dataStore.edit { prefs ->
            val list = runCatching {
                val raw = prefs[Keys.CUSTOM_PROVIDERS_JSON].orEmpty()
                if (raw.isBlank()) mutableListOf() else json.decodeFromString<List<CustomProviderConfig>>(raw).toMutableList()
            }.getOrElse { mutableListOf() }
            val index = list.indexOfFirst { it.id == id }
            if (index < 0) return@edit
            val updated = list[index].copy(models = models)
            list[index] = updated
            prefs[Keys.CUSTOM_PROVIDERS_JSON] = json.encodeToString(list)
            if (prefs[Keys.CUSTOM_PROVIDER_ID] == id) {
                val current = prefs[Keys.CUSTOM_MODEL].orEmpty()
                if (current.isBlank() || models.none { it.id == current }) {
                    prefs[Keys.CUSTOM_MODEL] = models.firstOrNull()?.id.orEmpty()
                }
            }
        }
    }

    suspend fun selectCustomModel(providerId: String, modelId: String, activate: Boolean = true) {
        context.dataStore.edit {
            it[Keys.CUSTOM_PROVIDER_ID] = providerId
            it[Keys.CUSTOM_MODEL] = modelId.trim()
            if (activate) it[Keys.ACTIVE_PROVIDER] = AiProvider.CUSTOM.name
        }
    }

    suspend fun setAgentModeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AGENT_MODE_ENABLED] = enabled }
    }

    suspend fun setAutoApproveSafeTools(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_APPROVE_SAFE_TOOLS] = enabled }
    }

    suspend fun setAutoSpeakReplies(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SPEAK_REPLIES] = enabled }
    }

    suspend fun setTtsEngine(engine: TtsEngine) {
        context.dataStore.edit { it[Keys.TTS_ENGINE] = engine.name }
    }

    suspend fun setGeminiTtsConfig(model: String, voice: String) {
        context.dataStore.edit {
            it[Keys.GEMINI_TTS_MODEL] = model.trim()
            it[Keys.GEMINI_TTS_VOICE] = voice.trim().ifEmpty { AppSettings.DEFAULT_GEMINI_TTS_VOICE }
        }
    }

    suspend fun setElevenLabsConfig(apiKey: String, voiceId: String) {
        context.dataStore.edit {
            it[Keys.ELEVENLABS_API_KEY] = apiKey.trim()
            it[Keys.ELEVENLABS_VOICE_ID] = voiceId.trim().ifEmpty { AppSettings.DEFAULT_ELEVENLABS_VOICE_ID }
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setThemeSelection(id: String, isDark: Boolean) {
        context.dataStore.edit {
            if (isDark) it[Keys.DARK_THEME_ID] = id else it[Keys.LIGHT_THEME_ID] = id
        }
    }

    suspend fun setChatFontScale(scale: Float) {
        context.dataStore.edit { it[Keys.CHAT_FONT_SCALE] = scale.coerceIn(0.85f, 1.3f) }
    }

    suspend fun setUserProfile(name: String, handle: String, bio: String, avatarPath: String) {
        context.dataStore.edit {
            it[Keys.USER_NAME] = name.trim().ifEmpty { "Explorer" }
            it[Keys.USER_HANDLE] = handle.trim().ifEmpty { "@local" }
            it[Keys.USER_BIO] = bio.trim()
            it[Keys.USER_AVATAR_PATH] = avatarPath.trim()
        }
    }

    suspend fun setGlobalContext(contextText: String) {
        context.dataStore.edit { it[Keys.GLOBAL_CONTEXT] = contextText.trim() }
    }

    suspend fun setJarvisConfig(enabled: Boolean, wakePhrase: String, autoListen: Boolean, confirmTools: Boolean) {
        context.dataStore.edit {
            it[Keys.JARVIS_ENABLED] = enabled
            it[Keys.JARVIS_WAKE_PHRASE] = wakePhrase.trim().ifEmpty { "Hey Jarvis" }
            it[Keys.JARVIS_AUTO_LISTEN] = autoListen
            it[Keys.JARVIS_CONFIRM_TOOLS] = confirmTools
        }
    }

    suspend fun setLinuxMirror(mirror: String) {
        context.dataStore.edit { it[Keys.LINUX_MIRROR] = mirror }
    }

    suspend fun upsertMemory(item: AgentMemoryItem) {
        context.dataStore.edit { prefs ->
            val list = runCatching {
                val raw = prefs[Keys.MEMORIES_JSON].orEmpty()
                if (raw.isBlank()) mutableListOf() else json.decodeFromString<List<AgentMemoryItem>>(raw).toMutableList()
            }.getOrElse { mutableListOf() }
            list.removeAll { it.id == item.id }
            list.add(0, item)
            prefs[Keys.MEMORIES_JSON] = json.encodeToString(list)
        }
    }

    suspend fun removeMemory(id: String) {
        context.dataStore.edit { prefs ->
            val list = runCatching {
                val raw = prefs[Keys.MEMORIES_JSON].orEmpty()
                if (raw.isBlank()) mutableListOf() else json.decodeFromString<List<AgentMemoryItem>>(raw).toMutableList()
            }.getOrElse { mutableListOf() }
            list.removeAll { it.id == id }
            prefs[Keys.MEMORIES_JSON] = json.encodeToString(list)
        }
    }

    suspend fun upsertCustomSlashCommand(cmd: CustomSlashCommand) {
        context.dataStore.edit { prefs ->
            val list = runCatching {
                val raw = prefs[Keys.CUSTOM_COMMANDS_JSON].orEmpty()
                if (raw.isBlank()) mutableListOf() else json.decodeFromString<List<CustomSlashCommand>>(raw).toMutableList()
            }.getOrElse { mutableListOf() }
            list.removeAll { it.id == cmd.id || it.command.equals(cmd.command, ignoreCase = true) }
            list.add(cmd)
            prefs[Keys.CUSTOM_COMMANDS_JSON] = json.encodeToString(list)
        }
    }

    suspend fun removeCustomSlashCommand(id: String) {
        context.dataStore.edit { prefs ->
            val list = runCatching {
                val raw = prefs[Keys.CUSTOM_COMMANDS_JSON].orEmpty()
                if (raw.isBlank()) mutableListOf() else json.decodeFromString<List<CustomSlashCommand>>(raw).toMutableList()
            }.getOrElse { mutableListOf() }
            list.removeAll { it.id == id }
            prefs[Keys.CUSTOM_COMMANDS_JSON] = json.encodeToString(list)
        }
    }

    suspend fun upsertNote(note: UserNoteItem) {
        context.dataStore.edit { prefs ->
            val list = runCatching {
                val raw = prefs[Keys.NOTES_JSON].orEmpty()
                if (raw.isBlank()) mutableListOf() else json.decodeFromString<List<UserNoteItem>>(raw).toMutableList()
            }.getOrElse { mutableListOf() }
            list.removeAll { it.id == note.id }
            list.add(0, note)
            prefs[Keys.NOTES_JSON] = json.encodeToString(list)
        }
    }

    suspend fun removeNote(id: String) {
        context.dataStore.edit { prefs ->
            val list = runCatching {
                val raw = prefs[Keys.NOTES_JSON].orEmpty()
                if (raw.isBlank()) mutableListOf() else json.decodeFromString<List<UserNoteItem>>(raw).toMutableList()
            }.getOrElse { mutableListOf() }
            list.removeAll { it.id == id }
            prefs[Keys.NOTES_JSON] = json.encodeToString(list)
        }
    }

    suspend fun togglePinConversation(conversationId: Long) {
        context.dataStore.edit { prefs ->
            val set = prefs[Keys.PINNED_CHATS].orEmpty()
                .split(",")
                .mapNotNull { it.trim().toLongOrNull() }
                .toMutableSet()
            if (!set.add(conversationId)) set.remove(conversationId)
            prefs[Keys.PINNED_CHATS] = set.joinToString(",")
        }
    }

    suspend fun setRawPromptMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RAW_PROMPT_MODE] = enabled }
    }

    suspend fun setDeviceAccessMode(modeKey: String) {
        context.dataStore.edit { it[Keys.DEVICE_ACCESS_MODE] = modeKey }
    }

    suspend fun setAgentDeviceShellEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AGENT_DEVICE_SHELL] = enabled }
    }

    suspend fun setAgentWebFetchEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AGENT_WEB_FETCH] = enabled }
    }

    suspend fun setGitHubToken(token: String) {
        context.dataStore.edit { it[Keys.GITHUB_TOKEN] = token.trim() }
    }

    suspend fun setThemeQuickPanelEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.THEME_QUICK_PANEL] = enabled }
    }

    suspend fun setAgentAndroidAutomationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AGENT_ANDROID_AUTOMATION] = enabled }
    }

    suspend fun setLiquidGlassUiEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LIQUID_GLASS_UI] = enabled }
    }

    suspend fun upsertPromptTemplate(template: PromptTemplate) {
        context.dataStore.edit { prefs ->
            val current = runCatching {
                val raw = prefs[Keys.PROMPT_TEMPLATES_JSON].orEmpty()
                if (raw.isBlank()) AppSettings.DEFAULT_TEMPLATES.toMutableList()
                else json.decodeFromString<List<PromptTemplate>>(raw).toMutableList()
            }.getOrElse { AppSettings.DEFAULT_TEMPLATES.toMutableList() }
            current.removeAll { it.id == template.id }
            current.add(0, template)
            prefs[Keys.PROMPT_TEMPLATES_JSON] = json.encodeToString(current)
        }
    }

    suspend fun removePromptTemplate(id: String) {
        context.dataStore.edit { prefs ->
            val current = runCatching {
                val raw = prefs[Keys.PROMPT_TEMPLATES_JSON].orEmpty()
                if (raw.isBlank()) AppSettings.DEFAULT_TEMPLATES.toMutableList()
                else json.decodeFromString<List<PromptTemplate>>(raw).toMutableList()
            }.getOrElse { AppSettings.DEFAULT_TEMPLATES.toMutableList() }
            current.removeAll { it.id == id }
            prefs[Keys.PROMPT_TEMPLATES_JSON] = json.encodeToString(current)
        }
    }
}
