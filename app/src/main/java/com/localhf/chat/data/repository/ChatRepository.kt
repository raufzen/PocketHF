package com.localhf.chat.data.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.localhf.chat.data.agent.AgentToolExecutor
import com.localhf.chat.data.agent.PendingToolApproval
import com.localhf.chat.data.bridge.AntiGemBridgeManager
import com.localhf.chat.data.download.ModelDownloadManager
import com.localhf.chat.data.local.AiProvider
import com.localhf.chat.data.local.AppDatabase
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.local.ConversationEntity
import com.localhf.chat.data.local.LocalModelEntity
import com.localhf.chat.data.local.MessageEntity
import com.localhf.chat.data.local.SettingsDataStore
import com.localhf.chat.data.remote.GeminiApi
import com.localhf.chat.data.remote.GeminiCapability
import com.localhf.chat.data.remote.GeminiImageResult
import com.localhf.chat.data.remote.GeminiModelInfo
import com.localhf.chat.data.remote.GeminiQuotaException
import com.localhf.chat.data.remote.OpenAiCompatibleApi
import com.localhf.chat.data.remote.RemoteModelOption
import com.localhf.chat.data.voice.VoiceManager
import com.localhf.llama.ChatTurn
import com.localhf.llama.EngineState
import com.localhf.llama.GenerationConfig
import com.localhf.llama.LlamaEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class GeminiAllKeysExhaustedException(message: String) : IOException(message)

class ChatRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val settingsDataStore: SettingsDataStore,
    private val llamaEngine: LlamaEngine,
    private val geminiApi: GeminiApi,
    private val openAiApi: OpenAiCompatibleApi,
    private val agentToolExecutor: AgentToolExecutor,
    private val voiceManager: VoiceManager,
    private val downloadManager: ModelDownloadManager,
    private val antiGemBridgeManager: AntiGemBridgeManager
) {
    private val conversationDao = db.conversationDao()
    private val messageDao = db.messageDao()
    private val localModelDao = db.localModelDao()

    val engineState: StateFlow<EngineState> = llamaEngine.state
    val conversations: Flow<List<ConversationEntity>> = conversationDao.observeAll()
    val localModels: Flow<List<LocalModelEntity>> = localModelDao.observeAll()
    val settings: Flow<AppSettings> = settingsDataStore.settingsFlow
    val pendingToolApproval: StateFlow<PendingToolApproval?> = agentToolExecutor.pendingApproval

    private val _activeLocalModel = MutableStateFlow<LocalModelEntity?>(null)
    val activeLocalModel: StateFlow<LocalModelEntity?> = _activeLocalModel.asStateFlow()

    private val _geminiModels = MutableStateFlow<List<GeminiModelInfo>>(emptyList())
    val geminiModels: StateFlow<List<GeminiModelInfo>> = _geminiModels.asStateFlow()

    private val _codexModels = MutableStateFlow<List<RemoteModelOption>>(emptyList())
    val codexModels: StateFlow<List<RemoteModelOption>> = _codexModels.asStateFlow()

    private val _claudeModels = MutableStateFlow<List<RemoteModelOption>>(emptyList())
    val claudeModels: StateFlow<List<RemoteModelOption>> = _claudeModels.asStateFlow()

    private val _openCodeModels = MutableStateFlow<List<RemoteModelOption>>(emptyList())
    val openCodeModels: StateFlow<List<RemoteModelOption>> = _openCodeModels.asStateFlow()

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

    suspend fun clearAllConversations() {
        syncedConversationId = null
        val all = db.conversationDao().observeAll().first()
        all.forEach { conversationDao.deleteById(it.id) }
        conversationDao.insert(ConversationEntity(title = "New Chat"))
    }

    suspend fun getMessagesSnapshot(conversationId: Long): List<MessageEntity> =
        messageDao.getByConversation(conversationId)

    suspend fun syncLocalModelsFromDisk(): Int = downloadManager.syncLocalModelsFromDisk()

    suspend fun restoreSavedActiveModelIfAvailable() {
        downloadManager.syncLocalModelsFromDisk()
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

    suspend fun switchProvider(provider: AiProvider) {
        val prefs = settingsDataStore.settingsFlow.first()
        settingsDataStore.setActiveProvider(provider)
        if (provider == AiProvider.LOCAL) {
            val currentLoaded = _activeLocalModel.value
            if (currentLoaded == null || llamaEngine.loadedModelPath != currentLoaded.localPath) {
                val target = if (prefs.activeModelId.isNotBlank()) {
                    localModelDao.getById(prefs.activeModelId)
                } else {
                    localModelDao.getAll().firstOrNull()
                }
                if (target != null && File(target.localPath).exists()) {
                    loadLocalModel(target)
                }
            }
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
                    val defaultText = models.firstOrNull { it.capability == GeminiCapability.TEXT } ?: models.first()
                    settingsDataStore.setActiveGeminiModel(defaultText.id)
                }
                val imgModels = models.filter { it.capability == GeminiCapability.IMAGE }
                if (imgModels.isNotEmpty() && prefs.geminiImageModel.isBlank()) {
                    settingsDataStore.setGeminiImageModel(imgModels.first().id)
                }
                val ttsModels = models.filter { it.capability == GeminiCapability.TTS }
                if (ttsModels.isNotEmpty() && ttsModels.none { it.id == prefs.geminiTtsModel }) {
                    settingsDataStore.setGeminiTtsConfig(ttsModels.first().id, prefs.geminiTtsVoice)
                } else if (ttsModels.isEmpty() && prefs.geminiTtsModel.isNotBlank()) {
                    settingsDataStore.setGeminiTtsConfig("", prefs.geminiTtsVoice)
                }
                return models
            } catch (q: GeminiQuotaException) {
                lastError = q
            }
        }
        throw lastError ?: IOException("Unable to load Gemini models")
    }

    suspend fun refreshCodexModels(): List<RemoteModelOption> {
        val prefs = settingsDataStore.settingsFlow.first()
        if (prefs.codexApiKey.isBlank()) return emptyList()
        val list = openAiApi.listOpenAiModels(prefs.codexBaseUrl, prefs.codexApiKey)
        _codexModels.value = list
        if (prefs.codexModel.isBlank() && list.isNotEmpty()) {
            settingsDataStore.setCodexConfig(prefs.codexApiKey, prefs.codexBaseUrl, list.first().id)
        }
        return list
    }

    suspend fun refreshClaudeModels(): List<RemoteModelOption> {
        val prefs = settingsDataStore.settingsFlow.first()
        if (prefs.claudeApiKey.isBlank()) return emptyList()
        val list = openAiApi.listAnthropicModels(prefs.claudeBaseUrl, prefs.claudeApiKey)
        _claudeModels.value = list
        if (prefs.claudeModel.isBlank() && list.isNotEmpty()) {
            settingsDataStore.setClaudeConfig(prefs.claudeApiKey, prefs.claudeBaseUrl, list.first().id)
        }
        return list
    }

    suspend fun refreshOpenCodeModels(): List<RemoteModelOption> {
        val prefs = settingsDataStore.settingsFlow.first()
        val list = openAiApi.listOpenAiModels(prefs.openCodeBaseUrl, prefs.openCodeApiKey)
        _openCodeModels.value = list
        if (prefs.openCodeModel.isBlank() && list.isNotEmpty()) {
            settingsDataStore.setOpenCodeConfig(prefs.openCodeApiKey, prefs.openCodeBaseUrl, list.first().id)
        }
        return list
    }

    /** Fetches every model of one user-added OpenAI-compatible provider and caches it in settings. */
    suspend fun refreshCustomModels(providerId: String? = null): List<RemoteModelOption> {
        val prefs = settingsDataStore.settingsFlow.first()
        val provider = prefs.customProviders.firstOrNull { it.id == (providerId ?: prefs.activeCustomProviderId) }
            ?: prefs.customProviders.firstOrNull()
            ?: throw IllegalStateException("Add a custom provider first.")
        if (provider.baseUrl.isBlank()) throw IllegalStateException("Set a Base URL for ${provider.name}.")
        val list = openAiApi.listOpenAiModels(provider.baseUrl, provider.apiKey)
        settingsDataStore.setCustomProviderModels(provider.id, list)
        return list
    }

    suspend fun selectCustomModel(providerId: String, modelId: String) {
        settingsDataStore.selectCustomModel(providerId, modelId, activate = true)
    }

    suspend fun saveCustomProvider(config: com.localhf.chat.data.local.CustomProviderConfig) {
        settingsDataStore.upsertCustomProvider(config)
    }

    suspend fun deleteCustomProvider(id: String) {
        settingsDataStore.removeCustomProvider(id)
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

    fun resolveToolApproval(approved: Boolean, allowAlwaysForSession: Boolean = false) {
        agentToolExecutor.resolveApproval(approved, allowAlwaysForSession)
    }

    private fun buildEffectiveSystemPrompt(prefs: AppSettings, includeTools: Boolean): String {        if (prefs.rawPromptMode) {
            return if (includeTools && prefs.agentModeEnabled) {
                agentToolExecutor.buildAgentToolsInstruction().trim()
            } else ""
        }
        val parts = mutableListOf<String>()
        parts += prefs.systemPrompt.ifBlank { AppSettings.DEFAULT_SYSTEM_PROMPT }
        if (prefs.userName.isNotBlank() && prefs.userName != "Explorer") {
            parts += "User Name: ${prefs.userName} (${prefs.userHandle})"
        }
        if (prefs.userBio.isNotBlank()) {
            parts += "User Bio: ${prefs.userBio}"
        }
        if (prefs.globalContext.isNotBlank()) {
            parts += "[Global User Instructions]\n${prefs.globalContext}"
        }
        if (prefs.memories.isNotEmpty()) {
            val memText = prefs.memories.take(12).joinToString("\n") { "- ${it.title}: ${it.content}" }
            parts += "[Saved Agent Memories]\n$memText"
        }
        if (includeTools && prefs.agentModeEnabled) {
            parts += agentToolExecutor.buildAgentToolsInstruction()
        }
        return parts.joinToString("\n\n")
    }

    suspend fun sendMessageAndStream(
        conversationId: Long,
        userText: String,
        attachedImageUri: Uri? = null,
        attachedWorkspaceFileText: String? = null
    ) {
        val prefsInitial = settingsDataStore.settingsFlow.first()
        var provider = prefsInitial.activeProvider

        if (provider == AiProvider.GEMINI && prefsInitial.geminiApiKeys.isNotEmpty() && prefsInitial.activeGeminiModel.isBlank()) {
            refreshGeminiModels()
        }
        val prefs = settingsDataStore.settingsFlow.first()
        val customProvider = if (provider == AiProvider.CUSTOM) prefs.activeCustomProvider else null
        val customModelId = if (provider == AiProvider.CUSTOM) {
            val stored = prefs.activeCustomModel
            if (customProvider != null && customProvider.models.isNotEmpty()) {
                if (customProvider.models.any { it.id == stored }) stored else customProvider.models.first().id
            } else stored
        } else ""

        val activeDisplayName = when (provider) {
            AiProvider.ANTIGRAVITY -> "AntiGravity (${prefs.agyModel.ifBlank { "agy" }})"
            AiProvider.GEMINI -> {
                if (prefs.geminiApiKeys.isEmpty()) throw IllegalStateException("Add a Google Gemini API key in Settings first.")
                if (prefs.activeGeminiModel.isBlank()) throw IllegalStateException("No Gemini model selected.")
                "Gemini (${prefs.activeGeminiModel})"
            }
            AiProvider.CODEX -> {
                if (prefs.codexApiKey.isNotBlank() && prefs.codexModel.isNotBlank()) "Codex (${prefs.codexModel})"
                else "Codex (Bridge)"
            }
            AiProvider.CLAUDE -> {
                if (prefs.claudeApiKey.isNotBlank() && prefs.claudeModel.isNotBlank()) "Claude (${prefs.claudeModel})"
                else "Claude (Bridge)"
            }
            AiProvider.OPENCODE -> {
                if (prefs.openCodeModel.isNotBlank()) "OpenCode (${prefs.openCodeModel})"
                else "OpenCode (Bridge)"
            }
            AiProvider.CUSTOM -> {
                if (customProvider == null) {
                    throw IllegalStateException("Add a Custom Provider in Settings → Providers first.")
                }
                if (customProvider.baseUrl.isBlank()) {
                    throw IllegalStateException("Set a Base URL for ${customProvider.name} in Settings → Providers.")
                }
                if (customModelId.isBlank()) {
                    throw IllegalStateException("Pick a model for ${customProvider.name} in the model picker.")
                }
                "${customProvider.name} ($customModelId)"
            }
            AiProvider.LOCAL -> {
                val local = _activeLocalModel.value
                    ?: throw IllegalStateException("Load an offline GGUF model in Models tab, or switch provider above.")
                local.displayName
            }
        }

        val userImageData = attachedImageUri?.let { readAndSaveUserImage(it) }
        val priorMessages = messageDao.getByConversation(conversationId)
        val turns = priorMessages.map { ChatTurn(role = it.role, content = it.content) }

        val fullUserPrompt = buildString {
            append(userText.trim())
            if (!attachedWorkspaceFileText.isNullOrBlank()) {
                append("\n\n")
                append(attachedWorkspaceFileText.trim())
            }
        }

        val effectiveSystem = buildEffectiveSystemPrompt(prefs, includeTools = true)

        if (provider == AiProvider.LOCAL) {
            if (syncedConversationId != conversationId || syncedSystemPrompt != effectiveSystem) {
                llamaEngine.syncConversation(effectiveSystem, turns)
                syncedConversationId = conversationId
                syncedSystemPrompt = effectiveSystem
            }
        } else {
            syncedConversationId = null
        }

        if (priorMessages.isEmpty()) {
            val title = userText.trim().replace("\n", " ").take(42).let {
                if (userText.trim().length > 42) "$it…" else it
            }.ifBlank { "New Chat" }
            conversationDao.updateTitle(conversationId, title)
        } else {
            conversationDao.touch(conversationId)
        }

        messageDao.insert(
            MessageEntity(
                conversationId = conversationId,
                role = "user",
                content = fullUserPrompt,
                imagePath = userImageData?.savedPath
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
        var generatedImagePath: String? = null

        suspend fun appendChunkAndSync(chunk: String) {
            sb.append(chunk)
            chunkCount++
            val now = System.currentTimeMillis()
            if (now - lastDbUpdateMs >= 80L) {
                messageDao.updateOutput(assistantMsgId, sb.toString())
                lastDbUpdateMs = now
            }
        }

        try {
            if (provider != AiProvider.LOCAL) {
                _isCloudGenerating.value = true
            }

            // Image command routing when Gemini Image model is configured
            val isImagineCmd = fullUserPrompt.startsWith("/imagine ", ignoreCase = true)
            if (provider == AiProvider.GEMINI && (isImagineCmd || geminiApi.detectCapability(prefs.activeGeminiModel, prefs.activeGeminiModel) == GeminiCapability.IMAGE)) {
                val imgModel = if (isImagineCmd && prefs.geminiImageModel.isNotBlank()) {
                    prefs.geminiImageModel
                } else {
                    prefs.activeGeminiModel
                }
                val imgPrompt = if (isImagineCmd) fullUserPrompt.removePrefix("/imagine ").trim() else fullUserPrompt
                val imgRes = generateGeminiImageWithRotation(
                    prefs = prefs,
                    modelId = imgModel,
                    prompt = imgPrompt,
                    inputImageBase64 = userImageData?.base64,
                    inputImageMimeType = userImageData?.mimeType
                )
                sb.append(imgRes.text)
                if (imgRes.imageBytes != null) {
                    generatedImagePath = saveGeneratedImage(assistantMsgId, imgRes.imageBytes, imgRes.mimeType)
                }
            } else if (provider == AiProvider.GEMINI && geminiApi.detectCapability(prefs.activeGeminiModel, prefs.activeGeminiModel) == GeminiCapability.TTS) {
                sb.append(fullUserPrompt)
                voiceManager.speak(assistantMsgId, fullUserPrompt, forceGeminiTtsModel = prefs.activeGeminiModel)
            } else {
                // Standard / Agentic Tool Loop (up to 4 iterations)
                var currentPrompt = fullUserPrompt
                var workingHistory = turns
                var step = 0
                while (step < 4) {
                    step++
                    val stepBuffer = StringBuilder()
                    suspend fun emitStepChunk(chunk: String) {
                        stepBuffer.append(chunk)
                        appendChunkAndSync(chunk)
                    }

                    when (provider) {
                        AiProvider.ANTIGRAVITY -> {
                            antiGemBridgeManager.sendAntiGravityPrompt(
                                conversationId = conversationId,
                                promptText = currentPrompt,
                                onChunk = ::emitStepChunk
                            )
                        }
                        AiProvider.GEMINI -> {
                            streamGeminiWithKeyRotation(
                                prefs = prefs,
                                systemPrompt = effectiveSystem,
                                history = workingHistory,
                                userText = currentPrompt,
                                imageBase64 = if (step == 1) userImageData?.base64 else null,
                                imageMimeType = if (step == 1) userImageData?.mimeType else null,
                                onChunk = ::emitStepChunk
                            )
                        }
                        AiProvider.CODEX -> {
                            if (prefs.codexApiKey.isNotBlank() && prefs.codexModel.isNotBlank()) {
                                openAiApi.streamOpenAiChat(
                                    baseUrl = prefs.codexBaseUrl,
                                    apiKey = prefs.codexApiKey,
                                    modelId = prefs.codexModel,
                                    systemPrompt = effectiveSystem,
                                    history = workingHistory,
                                    userPrompt = currentPrompt,
                                    temperature = prefs.temperature,
                                    topP = prefs.topP,
                                    maxTokens = prefs.maxTokens
                                ).collect { emitStepChunk(it) }
                            } else {
                                antiGemBridgeManager.sendCodexPrompt(
                                    conversationId = conversationId,
                                    promptText = currentPrompt,
                                    modelId = prefs.codexModel,
                                    onChunk = ::emitStepChunk
                                )
                            }
                        }
                        AiProvider.CLAUDE -> {
                            if (prefs.claudeApiKey.isNotBlank() && prefs.claudeModel.isNotBlank()) {
                                openAiApi.streamAnthropicChat(
                                    baseUrl = prefs.claudeBaseUrl,
                                    apiKey = prefs.claudeApiKey,
                                    modelId = prefs.claudeModel,
                                    systemPrompt = effectiveSystem,
                                    history = workingHistory,
                                    userPrompt = currentPrompt,
                                    temperature = prefs.temperature,
                                    maxTokens = prefs.maxTokens
                                ).collect { emitStepChunk(it) }
                            } else {
                                antiGemBridgeManager.sendClaudePrompt(
                                    conversationId = conversationId,
                                    promptText = currentPrompt,
                                    modelId = prefs.claudeModel,
                                    onChunk = ::emitStepChunk
                                )
                            }
                        }
                        AiProvider.OPENCODE -> {
                            if (prefs.openCodeApiKey.isNotBlank() && prefs.openCodeModel.isNotBlank()) {
                                openAiApi.streamOpenAiChat(
                                    baseUrl = prefs.openCodeBaseUrl,
                                    apiKey = prefs.openCodeApiKey,
                                    modelId = prefs.openCodeModel,
                                    systemPrompt = effectiveSystem,
                                    history = workingHistory,
                                    userPrompt = currentPrompt,
                                    temperature = prefs.temperature,
                                    topP = prefs.topP,
                                    maxTokens = prefs.maxTokens
                                ).collect { emitStepChunk(it) }
                            } else {
                                antiGemBridgeManager.sendOpenCodePrompt(
                                    conversationId = conversationId,
                                    promptText = currentPrompt,
                                    modelId = prefs.openCodeModel,
                                    onChunk = ::emitStepChunk
                                )
                            }
                        }
                        AiProvider.CUSTOM -> {
                            val cp = customProvider
                                ?: throw IllegalStateException("Add a Custom Provider in Settings → Providers first.")
                            if (customModelId.isBlank()) {
                                throw IllegalStateException("Pick a model for ${cp.name} in the model picker.")
                            }
                            openAiApi.streamOpenAiChat(
                                baseUrl = cp.baseUrl,
                                apiKey = cp.apiKey,
                                modelId = customModelId,
                                systemPrompt = effectiveSystem,
                                history = workingHistory,
                                userPrompt = currentPrompt,
                                temperature = prefs.temperature,
                                topP = prefs.topP,
                                maxTokens = prefs.maxTokens
                            ).collect { emitStepChunk(it) }
                        }
                        AiProvider.LOCAL -> {
                            llamaEngine.updateSampling(prefs.temperature, prefs.topP)
                            llamaEngine.generateResponse(currentPrompt, prefs.maxTokens).collect { chunk ->
                                emitStepChunk(chunk)
                            }
                        }
                    }

                    val stepText = stepBuffer.toString()
                    val toolCall = if (prefs.agentModeEnabled) agentToolExecutor.parseToolCall(stepText) else null
                    if (toolCall == null) break

                    val toolResult = agentToolExecutor.executeTool(toolCall, prefs.autoApproveSafeTools)
                    val formattedResult = "\n\n```tool:${toolCall.name}\n$toolResult\n```\n\n"
                    sb.append(formattedResult)
                    messageDao.updateOutput(assistantMsgId, sb.toString())

                    workingHistory = workingHistory +
                        ChatTurn("user", currentPrompt) +
                        ChatTurn("assistant", stepText)
                    currentPrompt = "Tool `${toolCall.name}` returned:\n$toolResult\nContinue answering the user's request cleanly."
                }
            }

            val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000f
            val tps = if (provider == AiProvider.LOCAL && chunkCount > 0) chunkCount / elapsedSec else null
            val finalText = sb.toString().trimEnd().ifEmpty { "(Stopped before output)" }
            messageDao.updateOutput(assistantMsgId, finalText, tps, generatedImagePath)
            conversationDao.touch(conversationId)

            if (prefs.autoSpeakReplies && finalText != "(Stopped before output)" &&
                !(provider == AiProvider.GEMINI && geminiApi.detectCapability(prefs.activeGeminiModel, prefs.activeGeminiModel) == GeminiCapability.TTS)
            ) {
                voiceManager.speak(assistantMsgId, finalText)
            }
        } catch (e: CancellationException) {
            agentToolExecutor.resetSessionApprovals()
            val partial = sb.toString().trimEnd().ifEmpty { "(Stopped)" }
            withContext(NonCancellable) {
                messageDao.updateOutput(assistantMsgId, partial)
            }
            throw e
        } catch (t: Throwable) {
            agentToolExecutor.resetSessionApprovals()
            if (sb.isNotEmpty()) {
                messageDao.updateOutput(assistantMsgId, sb.toString(), null, generatedImagePath)
            } else {
                messageDao.deleteById(assistantMsgId)
            }
            throw t
        } finally {
            _isCloudGenerating.value = false
        }
    }

    suspend fun enhancePrompt(rawPrompt: String): String {
        val trimmed = rawPrompt.trim()
        if (trimmed.isEmpty()) return rawPrompt
        val prefs = settingsDataStore.settingsFlow.first()
        val sys = "You rewrite user prompts to be clearer, better structured, and actionable. Return ONLY the improved prompt text."
        val reqPrompt = "Improve this prompt without changing its goal:\n\n$trimmed"
        val sb = StringBuilder()
        // one-off helper turn: its own harness session, so it never mixes into a chat's context
        val helperSessionId = -System.currentTimeMillis()
        runCatching {
            when (prefs.activeProvider) {
                AiProvider.ANTIGRAVITY -> antiGemBridgeManager.sendAntiGravityPrompt(helperSessionId, reqPrompt) { sb.append(it) }
                AiProvider.GEMINI -> if (prefs.geminiApiKeys.isNotEmpty() && prefs.activeGeminiModel.isNotBlank()) {
                    streamGeminiWithKeyRotation(prefs, sys, emptyList(), reqPrompt, null, null) { sb.append(it) }
                }
                AiProvider.CODEX -> if (prefs.codexApiKey.isNotBlank() && prefs.codexModel.isNotBlank()) {
                    openAiApi.streamOpenAiChat(prefs.codexBaseUrl, prefs.codexApiKey, prefs.codexModel, sys, emptyList(), reqPrompt, 0.3f, 0.9f, 512).collect { sb.append(it) }
                }
                AiProvider.CLAUDE -> if (prefs.claudeApiKey.isNotBlank() && prefs.claudeModel.isNotBlank()) {
                    openAiApi.streamAnthropicChat(prefs.claudeBaseUrl, prefs.claudeApiKey, prefs.claudeModel, sys, emptyList(), reqPrompt, 0.3f, 512).collect { sb.append(it) }
                }
                AiProvider.OPENCODE -> if (prefs.openCodeModel.isNotBlank()) {
                    openAiApi.streamOpenAiChat(prefs.openCodeBaseUrl, prefs.openCodeApiKey, prefs.openCodeModel, sys, emptyList(), reqPrompt, 0.3f, 0.9f, 512).collect { sb.append(it) }
                }
                AiProvider.CUSTOM -> {
                    val cp = prefs.activeCustomProvider
                    val model = prefs.activeCustomModel.ifBlank { cp?.models?.firstOrNull()?.id.orEmpty() }
                    if (cp != null && cp.baseUrl.isNotBlank() && model.isNotBlank()) {
                        openAiApi.streamOpenAiChat(cp.baseUrl, cp.apiKey, model, sys, emptyList(), reqPrompt, 0.3f, 0.9f, 512).collect { sb.append(it) }
                    }
                }
                AiProvider.LOCAL -> {}
            }
        }
        antiGemBridgeManager.resetSession(helperSessionId)
        val enhanced = sb.toString().trim()
        return enhanced.ifBlank {
            "$trimmed\n\nPlease break down the answer step by step with concrete examples."
        }
    }

    private data class SavedUserImage(val savedPath: String, val base64: String, val mimeType: String)

    private suspend fun readAndSaveUserImage(uri: Uri): SavedUserImage? = withContext(Dispatchers.IO) {
        runCatching {
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
            val dir = File(context.filesDir, "chat_images").apply { if (!exists()) mkdirs() }
            val ext = if (mime.contains("png")) "png" else "jpg"
            val outFile = File(dir, "user_${System.currentTimeMillis()}.$ext")
            FileOutputStream(outFile).use { it.write(bytes) }
            SavedUserImage(
                savedPath = outFile.absolutePath,
                base64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                mimeType = mime
            )
        }.getOrNull()
    }

    private suspend fun saveGeneratedImage(msgId: Long, bytes: ByteArray, mimeType: String?): String =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "chat_images").apply { if (!exists()) mkdirs() }
            val ext = if (mimeType?.contains("png") == true) "png" else "jpg"
            val outFile = File(dir, "gen_${msgId}_${System.currentTimeMillis()}.$ext")
            FileOutputStream(outFile).use { it.write(bytes) }
            outFile.absolutePath
        }

    private suspend fun generateGeminiImageWithRotation(
        prefs: AppSettings,
        modelId: String,
        prompt: String,
        inputImageBase64: String?,
        inputImageMimeType: String?
    ): GeminiImageResult {
        val keys = prefs.geminiApiKeys
        val orderedIndices = (0 until keys.size).map { (prefs.activeGeminiKeyIndex + it) % keys.size }
        var lastQuotaError: GeminiQuotaException? = null

        for (idx in orderedIndices) {
            try {
                if (idx != prefs.activeGeminiKeyIndex) {
                    settingsDataStore.setActiveGeminiKeyIndex(idx)
                }
                return geminiApi.generateImage(
                    apiKey = keys[idx],
                    modelId = modelId,
                    prompt = prompt,
                    inputImageBase64 = inputImageBase64,
                    inputImageMimeType = inputImageMimeType
                )
            } catch (q: GeminiQuotaException) {
                lastQuotaError = q
            }
        }
        throw GeminiAllKeysExhaustedException(
            "Google Gemini API limit/quota reached across all ${keys.size} saved key(s). " +
                "Please add another free API key in Settings → Google Gemini API. (${lastQuotaError?.message.orEmpty()})"
        )
    }

    private suspend fun streamGeminiWithKeyRotation(
        prefs: AppSettings,
        systemPrompt: String,
        history: List<ChatTurn>,
        userText: String,
        imageBase64: String?,
        imageMimeType: String?,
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
                    systemPrompt = systemPrompt,
                    history = history,
                    userPrompt = userText,
                    temperature = prefs.temperature,
                    topP = prefs.topP,
                    maxTokens = prefs.maxTokens,
                    imageBase64 = imageBase64,
                    imageMimeType = imageMimeType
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
        agentToolExecutor.resetSessionApprovals()
        _isCloudGenerating.value = false
    }

    suspend fun regenerateLastReply(conversationId: Long) {
        val messages = messageDao.getByConversation(conversationId)
        val lastAssistant = messages.lastOrNull { it.role == "assistant" } ?: return
        val lastUser = messages.lastOrNull { it.role == "user" && it.id < lastAssistant.id } ?: return
        messageDao.deleteById(lastAssistant.id)
        messageDao.deleteById(lastUser.id)
        syncedConversationId = null
        try {
            sendMessageAndStream(conversationId, lastUser.content)
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                messageDao.insert(lastUser.copy(id = 0))
                messageDao.insert(lastAssistant.copy(id = 0))
            }
            throw t
        }
    }

    suspend fun forkConversation(sourceConversationId: Long, upToMessageId: Long? = null): Long {
        val sourceMessages = messageDao.getByConversation(sourceConversationId)
        val slice = if (upToMessageId != null) {
            sourceMessages.takeWhile { it.id <= upToMessageId }
        } else sourceMessages
        val newTitle = "Branch • " + (slice.firstOrNull { it.role == "user" }?.content
            ?.replace("\n", " ")?.take(30)?.ifBlank { "Fork" } ?: "Fork")
        val newId = conversationDao.insert(ConversationEntity(title = newTitle))
        slice.forEach { msg ->
            messageDao.insert(
                MessageEntity(
                    conversationId = newId,
                    role = msg.role,
                    content = msg.content,
                    modelName = msg.modelName,
                    tokensPerSec = msg.tokensPerSec,
                    imagePath = msg.imagePath
                )
            )
        }
        return newId
    }

    suspend fun editUserMessageAndResend(conversationId: Long, userMessageId: Long, newContent: String) {
        val clean = newContent.trim()
        if (clean.isEmpty()) return
        val all = messageDao.getByConversation(conversationId)
        val toDelete = all.filter { it.id >= userMessageId }
        toDelete.forEach { messageDao.deleteById(it.id) }
        syncedConversationId = null
        try {
            sendMessageAndStream(conversationId, clean)
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                toDelete.forEach { messageDao.insert(it.copy(id = 0)) }
            }
            throw t
        }
    }

    suspend fun importExternalGguf(uri: Uri) = downloadManager.importLocalGguf(uri)

    suspend fun getNativeSystemInfo(): String = llamaEngine.getSystemInfo()
}
