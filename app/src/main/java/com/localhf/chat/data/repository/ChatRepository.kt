package com.localhf.chat.data.repository

import com.localhf.chat.data.local.AiProvider
import com.localhf.chat.data.local.AppDatabase
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.local.ConversationEntity
import com.localhf.chat.data.local.LocalModelEntity
import com.localhf.chat.data.local.MessageEntity
import com.localhf.chat.data.local.SettingsDataStore
import com.localhf.chat.data.remote.GeminiApi
import com.localhf.chat.data.remote.GeminiModelInfo
import com.localhf.chat.data.remote.GeminiQuotaException
import com.localhf.chat.data.voice.VoiceManager
import com.localhf.llama.ChatTurn
import com.localhf.llama.EngineState
import com.localhf.llama.GenerationConfig
import com.localhf.llama.LlamaEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.IOException

class GeminiAllKeysExhaustedException(message: String) : IOException(message)

class ChatRepository(
    private val db: AppDatabase,
    private val settingsDataStore: SettingsDataStore,
    private val llamaEngine: LlamaEngine,
    private val geminiApi: GeminiApi,
    private val voiceManager: VoiceManager
) {
    private val conversationDao = db.conversationDao()
    private val messageDao = db.messageDao()
    private val localModelDao = db.localModelDao()

    val engineState: StateFlow<EngineState> = llamaEngine.state
    val conversations: Flow<List<ConversationEntity>> = conversationDao.observeAll()
    val localModels: Flow<List<LocalModelEntity>> = localModelDao.observeAll()
    val settings: Flow<AppSettings> = settingsDataStore.settingsFlow

    private val _activeLocalModel = MutableStateFlow<LocalModelEntity?>(null)
    val activeLocalModel: StateFlow<LocalModelEntity?> = _activeLocalModel.asStateFlow()

    private val _geminiModels = MutableStateFlow<List<GeminiModelInfo>>(emptyList())
    val geminiModels: StateFlow<List<GeminiModelInfo>> = _geminiModels.asStateFlow()

    private val _isCloudGenerating = MutableStateFlow(false)
    val isCloudGenerating: StateFlow<Boolean> = _isCloudGenerating.asStateFlow()

    private var syncedConversationId: Long? = null
    private var syncedSystemPrompt: String? = null

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        messageDao.observeByConversation(conversationId)

    suspend fun ensureInitialConversation(): Long {
        val existing = conversationDao.getLatest()
        if (existing != null) return existing.id
        return conversationDao.insert(ConversationEntity(title = "New Chat"))
    }

    suspend fun createNewConversation(): Long {
        syncedConversationId = null
        return conversationDao.insert(ConversationEntity(title = "New Chat"))
    }

    suspend fun deleteConversation(id: Long) {
        if (syncedConversationId == id) syncedConversationId = null
        conversationDao.deleteById(id)
    }

    suspend fun restoreSavedActiveModelIfAvailable() {
        val prefs = settingsDataStore.settingsFlow.first()
        if (prefs.geminiApiKeys.isNotEmpty()) {
            runCatching { refreshGeminiModels() }
        }
        if (prefs.activeModelId.isBlank()) return
        val model = localModelDao.getById(prefs.activeModelId) ?: return
        if (!File(model.localPath).exists()) {
            localModelDao.deleteById(model.modelId)
            settingsDataStore.setActiveModelId("")
            return
        }
        if (prefs.activeProvider == AiProvider.LOCAL && llamaEngine.loadedModelPath != model.localPath) {
            loadLocalModel(model)
        } else if (llamaEngine.loadedModelPath == model.localPath) {
            _activeLocalModel.value = model
        }
    }

    suspend fun loadLocalModel(model: LocalModelEntity) {
        val prefs = settingsDataStore.settingsFlow.first()
        val config = GenerationConfig(
            contextSize = prefs.contextSize,
            threads = prefs.threads,
            temperature = prefs.temperature,
            topP = prefs.topP,
            maxTokens = prefs.maxTokens
        )
        llamaEngine.loadModel(model.localPath, model.displayName, config)
        _activeLocalModel.value = model
        settingsDataStore.setActiveModelId(model.modelId)
        settingsDataStore.setActiveProvider(AiProvider.LOCAL)
        syncedConversationId = null
        syncedSystemPrompt = null
    }

    suspend fun selectGeminiModel(modelId: String) {
        settingsDataStore.setActiveGeminiModel(modelId)
        settingsDataStore.setActiveProvider(AiProvider.GEMINI)
    }

    suspend fun refreshGeminiModels(): List<GeminiModelInfo> {
        val prefs = settingsDataStore.settingsFlow.first()
        val keys = prefs.geminiApiKeys
        if (keys.isEmpty()) {
            _geminiModels.value = emptyList()
            return emptyList()
        }
        var lastError: Throwable? = null
        val orderedIndices = (0 until keys.size).map { (prefs.activeGeminiKeyIndex + it) % keys.size }
        for (idx in orderedIndices) {
            try {
                val models = geminiApi.listAvailableModels(keys[idx])
                _geminiModels.value = models
                if (idx != prefs.activeGeminiKeyIndex) {
                    settingsDataStore.setActiveGeminiKeyIndex(idx)
                }
                if (models.isNotEmpty() && models.none { it.id == prefs.activeGeminiModel }) {
                    settingsDataStore.setActiveGeminiModel(models.first().id)
                }
                return models
            } catch (q: GeminiQuotaException) {
                lastError = q
            }
        }
        throw lastError ?: IOException("Unable to load Gemini models")
    }

    suspend fun unloadCurrentModel() {
        llamaEngine.unloadModel()
        _activeLocalModel.value = null
        settingsDataStore.setActiveModelId("")
        syncedConversationId = null
    }

    suspend fun deleteLocalModel(model: LocalModelEntity) {
        if (_activeLocalModel.value?.modelId == model.modelId) {
            unloadCurrentModel()
        }
        File(model.localPath).delete()
        localModelDao.deleteById(model.modelId)
    }

    suspend fun sendMessageAndStream(
        conversationId: Long,
        userText: String
    ) {
        val prefs = settingsDataStore.settingsFlow.first()
        val useGemini = prefs.activeProvider == AiProvider.GEMINI && prefs.geminiApiKeys.isNotEmpty()

        val activeDisplayName = if (useGemini) {
            "Gemini (${prefs.activeGeminiModel})"
        } else {
            val local = _activeLocalModel.value
                ?: throw IllegalStateException("Please load an offline Hugging Face model or add a Google Gemini API key.")
            local.displayName
        }

        val priorMessages = messageDao.getByConversation(conversationId)
        val turns = priorMessages.map { ChatTurn(role = it.role, content = it.content) }

        if (!useGemini) {
            if (syncedConversationId != conversationId || syncedSystemPrompt != prefs.systemPrompt) {
                llamaEngine.syncConversation(prefs.systemPrompt, turns)
                syncedConversationId = conversationId
                syncedSystemPrompt = prefs.systemPrompt
            }
        } else {
            // Ensure local KV cache is marked stale since Gemini added turns
            syncedConversationId = null
        }

        if (priorMessages.isEmpty()) {
            val title = userText.trim().replace("\n", " ").take(42).let {
                if (userText.trim().length > 42) "$it…" else it
            }
            conversationDao.updateTitle(conversationId, title)
        } else {
            conversationDao.touch(conversationId)
        }

        val cleanUserText = userText.trim()
        messageDao.insert(
            MessageEntity(
                conversationId = conversationId,
                role = "user",
                content = cleanUserText
            )
        )
        val assistantMsgId = messageDao.insert(
            MessageEntity(
                conversationId = conversationId,
                role = "assistant",
                content = "",
                modelName = activeDisplayName
            )
        )

        val sb = StringBuilder()
        var chunkCount = 0
        val startMs = System.currentTimeMillis()
        var lastDbUpdateMs = startMs

        try {
            if (useGemini) {
                _isCloudGenerating.value = true
                streamGeminiWithKeyRotation(
                    prefs = prefs,
                    history = turns,
                    userText = cleanUserText,
                    onChunk = { chunk ->
                        sb.append(chunk)
                        chunkCount++
                        val now = System.currentTimeMillis()
                        if (now - lastDbUpdateMs >= 80L) {
                            messageDao.updateContent(assistantMsgId, sb.toString())
                            lastDbUpdateMs = now
                        }
                    }
                )
            } else {
                llamaEngine.updateSampling(prefs.temperature, prefs.topP)
                llamaEngine.generateResponse(cleanUserText, prefs.maxTokens).collect { chunk ->
                    sb.append(chunk)
                    chunkCount++
                    val now = System.currentTimeMillis()
                    if (now - lastDbUpdateMs >= 80L) {
                        messageDao.updateContent(assistantMsgId, sb.toString())
                        lastDbUpdateMs = now
                    }
                }
            }

            val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000f
            val tps = if (!useGemini && chunkCount > 0) chunkCount / elapsedSec else null
            val finalText = sb.toString().trimEnd().ifEmpty { "(Stopped before output)" }
            messageDao.updateContent(assistantMsgId, finalText, tps)
            conversationDao.touch(conversationId)

            if (prefs.autoSpeakReplies && finalText != "(Stopped before output)") {
                voiceManager.speak(assistantMsgId, finalText)
            }
        } catch (e: CancellationException) {
            val partial = sb.toString().trimEnd().ifEmpty { "(Stopped)" }
            messageDao.updateContent(assistantMsgId, partial)
            throw e
        } catch (t: Throwable) {
            if (sb.isNotEmpty()) {
                messageDao.updateContent(assistantMsgId, sb.toString())
            } else {
                messageDao.deleteById(assistantMsgId)
            }
            throw t
        } finally {
            _isCloudGenerating.value = false
        }
    }

    private suspend fun streamGeminiWithKeyRotation(
        prefs: AppSettings,
        history: List<ChatTurn>,
        userText: String,
        onChunk: suspend (String) -> Unit
    ) {
        val keys = prefs.geminiApiKeys
        val orderedIndices = (0 until keys.size).map { (prefs.activeGeminiKeyIndex + it) % keys.size }
        var lastQuotaError: GeminiQuotaException? = null

        for (idx in orderedIndices) {
            try {
                if (idx != prefs.activeGeminiKeyIndex) {
                    settingsDataStore.setActiveGeminiKeyIndex(idx)
                }
                geminiApi.streamGenerateContent(
                    apiKey = keys[idx],
                    modelId = prefs.activeGeminiModel,
                    systemPrompt = prefs.systemPrompt,
                    history = history,
                    userPrompt = userText,
                    temperature = prefs.temperature,
                    topP = prefs.topP,
                    maxTokens = prefs.maxTokens
                ).collect { onChunk(it) }
                return
            } catch (q: GeminiQuotaException) {
                lastQuotaError = q
            }
        }

        val count = keys.size
        throw GeminiAllKeysExhaustedException(
            "Google Gemini API limit/quota reached across all $count saved key(s). " +
                "Please add a new free API key in Settings → Google Gemini API, or switch to a Local Offline model. " +
                "(${lastQuotaError?.message.orEmpty()})"
        )
    }

    fun stopGeneration() {
        llamaEngine.stopGeneration()
        _isCloudGenerating.value = false
    }

    suspend fun regenerateLastReply(conversationId: Long) {
        val messages = messageDao.getByConversation(conversationId)
        val lastAssistant = messages.lastOrNull { it.role == "assistant" } ?: return
        val lastUser = messages.lastOrNull { it.role == "user" && it.id < lastAssistant.id } ?: return
        messageDao.deleteById(lastAssistant.id)
        messageDao.deleteById(lastUser.id)
        syncedConversationId = null
        sendMessageAndStream(conversationId, lastUser.content)
    }

    suspend fun getNativeSystemInfo(): String = llamaEngine.getSystemInfo()
}
