package com.localhf.chat.data.repository

import com.localhf.chat.data.local.AppDatabase
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.local.ConversationEntity
import com.localhf.chat.data.local.LocalModelEntity
import com.localhf.chat.data.local.MessageEntity
import com.localhf.chat.data.local.SettingsDataStore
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

class ChatRepository(
    private val db: AppDatabase,
    private val settingsDataStore: SettingsDataStore,
    private val llamaEngine: LlamaEngine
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

    private var syncedConversationId: Long? = null
    private var syncedSystemPrompt: String? = null

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        messageDao.observeByConversation(conversationId)

    suspend fun ensureInitialConversation(): Long {
        val existing = conversationDao.getLatest()
        if (existing != null) return existing.id
        return conversationDao.insert(ConversationEntity(title = "New Offline Chat"))
    }

    suspend fun createNewConversation(): Long {
        syncedConversationId = null
        return conversationDao.insert(ConversationEntity(title = "New Offline Chat"))
    }

    suspend fun deleteConversation(id: Long) {
        if (syncedConversationId == id) syncedConversationId = null
        conversationDao.deleteById(id)
    }

    suspend fun restoreSavedActiveModelIfAvailable() {
        val prefs = settingsDataStore.settingsFlow.first()
        if (prefs.activeModelId.isBlank()) return
        val model = localModelDao.getById(prefs.activeModelId) ?: return
        if (!File(model.localPath).exists()) {
            localModelDao.deleteById(model.modelId)
            settingsDataStore.setActiveModelId("")
            return
        }
        if (llamaEngine.loadedModelPath != model.localPath) {
            loadLocalModel(model)
        } else {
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
        syncedConversationId = null
        syncedSystemPrompt = null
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
        val currentModel = _activeLocalModel.value
            ?: throw IllegalStateException("Please download and load a model first.")
        val prefs = settingsDataStore.settingsFlow.first()

        // Ensure KV cache matches this conversation before adding new prompt
        val priorMessages = messageDao.getByConversation(conversationId)
        if (syncedConversationId != conversationId || syncedSystemPrompt != prefs.systemPrompt) {
            val turns = priorMessages.map { ChatTurn(role = it.role, content = it.content) }
            llamaEngine.syncConversation(prefs.systemPrompt, turns)
            syncedConversationId = conversationId
            syncedSystemPrompt = prefs.systemPrompt
        }

        // Update conversation title if this is the first message
        if (priorMessages.isEmpty()) {
            val title = userText.trim().replace("\n", " ").take(42).let {
                if (userText.trim().length > 42) "$it…" else it
            }
            conversationDao.updateTitle(conversationId, title)
        } else {
            conversationDao.touch(conversationId)
        }

        // Save user message & placeholder assistant message
        messageDao.insert(
            MessageEntity(
                conversationId = conversationId,
                role = "user",
                content = userText.trim()
            )
        )
        val assistantMsgId = messageDao.insert(
            MessageEntity(
                conversationId = conversationId,
                role = "assistant",
                content = "",
                modelName = currentModel.displayName
            )
        )

        val sb = StringBuilder()
        var tokenCount = 0
        val startMs = System.currentTimeMillis()
        var lastDbUpdateMs = startMs

        try {
            llamaEngine.updateSampling(prefs.temperature, prefs.topP)
            llamaEngine.generateResponse(userText.trim(), prefs.maxTokens).collect { chunk ->
                sb.append(chunk)
                tokenCount++
                val now = System.currentTimeMillis()
                if (now - lastDbUpdateMs >= 80L) {
                    messageDao.updateContent(assistantMsgId, sb.toString())
                    lastDbUpdateMs = now
                }
            }
            val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000f
            val tps = if (tokenCount > 0) tokenCount / elapsedSec else null
            val finalText = sb.toString().trimEnd().ifEmpty { "(Stopped before output)" }
            messageDao.updateContent(assistantMsgId, finalText, tps)
            conversationDao.touch(conversationId)
        } catch (e: CancellationException) {
            val partial = sb.toString().trimEnd().ifEmpty { "(Stopped)" }
            messageDao.updateContent(assistantMsgId, partial)
            throw e
        } catch (t: Throwable) {
            val fallback = if (sb.isNotEmpty()) sb.toString() else "Error: ${t.message ?: "Inference failed"}"
            messageDao.updateContent(assistantMsgId, fallback)
            throw t
        }
    }

    fun stopGeneration() {
        llamaEngine.stopGeneration()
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
