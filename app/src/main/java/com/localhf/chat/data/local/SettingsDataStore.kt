package com.localhf.chat.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "pockethf_settings")

enum class AiProvider {
    LOCAL,
    GEMINI
}

enum class TtsEngine(val label: String) {
    AUTO("Auto (Gemini TTS → Offline)"),
    GEMINI("Google Gemini TTS"),
    ELEVENLABS("ElevenLabs Cloud"),
    OFFLINE("Offline Android TTS")
}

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
    val autoSpeakReplies: Boolean = false,
    val ttsEngine: TtsEngine = TtsEngine.AUTO,
    val geminiTtsModel: String = "",
    val geminiTtsVoice: String = DEFAULT_GEMINI_TTS_VOICE,
    val elevenLabsApiKey: String = "",
    val elevenLabsVoiceId: String = DEFAULT_ELEVENLABS_VOICE_ID,
    val themeMode: String = "DARK", // "SYSTEM", "LIGHT", "DARK"
    val lightThemeId: String = "porcelain",
    val darkThemeId: String = "discord",
    val chatFontScale: Float = 1.0f
) {
    val activeGeminiApiKey: String?
        get() = geminiApiKeys.getOrNull(activeGeminiKeyIndex) ?: geminiApiKeys.firstOrNull()

    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "You are PocketHF, a helpful, concise AI assistant running on the user's Android device."
        const val DEFAULT_ELEVENLABS_VOICE_ID = "21m00Tcm4TlvDq8ikWAM"
        const val DEFAULT_GEMINI_TTS_VOICE = "Kore"
        val GEMINI_VOICES = listOf("Kore", "Puck", "Aoede", "Charon", "Fenrir", "Zephyr")
    }
}

class SettingsDataStore(private val context: Context) {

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
            chatFontScale = prefs[Keys.CHAT_FONT_SCALE] ?: 1.0f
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
                if (current.isEmpty()) {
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
}
