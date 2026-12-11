package com.localhf.chat.ui.chat

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localhf.chat.PocketHfApp
import com.localhf.chat.data.agent.PendingToolApproval
import com.localhf.chat.data.export.ChatExporter
import com.localhf.chat.data.local.AiProvider
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.local.ConversationEntity
import com.localhf.chat.data.local.LocalModelEntity
import com.localhf.chat.data.local.MessageEntity
import com.localhf.chat.data.remote.GeminiModelInfo
import com.localhf.chat.data.remote.RemoteModelOption
import com.localhf.chat.data.repository.GeminiAllKeysExhaustedException
import com.localhf.llama.EngineState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AttachedWorkspaceFile(
    val name: String,
    val path: String,
    val content: String
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PocketHfApp
    private val repository = app.chatRepository
    private val settingsStore = app.settingsDataStore
    private val voiceManager = app.voiceManager
    private val linuxManager = app.linuxEnvironmentManager

    val engineState: StateFlow<EngineState> = repository.engineState
    val isCloudGenerating: StateFlow<Boolean> = repository.isCloudGenerating
    val activeModel: StateFlow<LocalModelEntity?> = repository.activeLocalModel
    val settings: StateFlow<AppSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())
    val geminiModels: StateFlow<List<GeminiModelInfo>> = repository.geminiModels
    val codexModels: StateFlow<List<RemoteModelOption>> = repository.codexModels
    val claudeModels: StateFlow<List<RemoteModelOption>> = repository.claudeModels
    val openCodeModels: StateFlow<List<RemoteModelOption>> = repository.openCodeModels
    val bridgeStatus = app.antiGemBridgeManager.status
    val pendingToolApproval: StateFlow<PendingToolApproval?> = repository.pendingToolApproval
    val speakingMessageId: StateFlow<Long?> = voiceManager.speakingMessageId

    val conversations: StateFlow<List<ConversationEntity>> = repository.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val localModels: StateFlow<List<LocalModelEntity>> = repository.localModels
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentConversationId = MutableStateFlow<Long?>(null)
    val currentConversationId: StateFlow<Long?> = _currentConversationId.asStateFlow()

    val messages: StateFlow<List<MessageEntity>> = _currentConversationId
        .filterNotNull()
        .flatMapLatest { repository.observeMessages(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _attachedImageUri = MutableStateFlow<Uri?>(null)
    val attachedImageUri: StateFlow<Uri?> = _attachedImageUri.asStateFlow()

    private val _attachedFile = MutableStateFlow<AttachedWorkspaceFile?>(null)
    val attachedFile: StateFlow<AttachedWorkspaceFile?> = _attachedFile.asStateFlow()

    private val _isEnhancingPrompt = MutableStateFlow(false)
    val isEnhancingPrompt: StateFlow<Boolean> = _isEnhancingPrompt.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _quotaExhaustedPrompt = MutableStateFlow<String?>(null)
    val quotaExhaustedPrompt: StateFlow<String?> = _quotaExhaustedPrompt.asStateFlow()

    private var generationJob: Job? = null

    init {
        viewModelScope.launch {
            val id = repository.ensureInitialConversation()
            _currentConversationId.value = id
            try {
                repository.restoreSavedActiveModelIfAvailable()
            } catch (t: Throwable) {
                _errorMessage.value = "Failed to auto-load saved model: ${t.message}"
            }
        }
    }

    fun updateInput(text: String) {
        _inputText.value = text
    }

    fun attachImage(uri: Uri?) {
        _attachedImageUri.value = uri
    }

    fun attachWorkspaceFilePath(name: String, path: String) {
        viewModelScope.launch {
            runCatching {
                val content = linuxManager.readWorkspaceFile(path, maxChars = 16_000)
                _attachedFile.value = AttachedWorkspaceFile(name = name, path = path, content = content)
            }.onFailure {
                _errorMessage.value = "Could not attach file: ${it.message}"
            }
        }
    }

    fun clearAttachedWorkspaceFile() {
        _attachedFile.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun dismissQuotaPrompt() {
        _quotaExhaustedPrompt.value = null
    }

    fun switchProvider(provider: AiProvider) {
        viewModelScope.launch {
            try {
                repository.switchProvider(provider)
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Failed to switch engine"
            }
        }
    }

    fun setAgentModeEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAgentModeEnabled(enabled) }
    }

    fun approveToolCall(allowAlwaysThisSession: Boolean = false) {
        repository.resolveToolApproval(approved = true, allowAlwaysForSession = allowAlwaysThisSession)
    }

    fun denyToolCall() {
        repository.resolveToolApproval(approved = false, allowAlwaysForSession = false)
    }

    fun togglePinConversation(id: Long) {
        viewModelScope.launch { settingsStore.togglePinConversation(id) }
    }

    /** Forgets the harness side of this chat (Codex thread, Claude/OpenCode session, AntiGravity cascade). */
    fun resetBridgeContext() {
        val id = _currentConversationId.value ?: return
        app.antiGemBridgeManager.resetSession(id)
    }

    /** Restarts the bundled AntiGem Go bridge when a harness chat cannot start. */
    fun restartBridge() {
        app.antiGemBridgeManager.restartBridge()
    }

    fun selectConversation(id: Long) {
        if (generationJob?.isActive == true) return
        voiceManager.stop()
        _currentConversationId.value = id
    }

    fun createNewConversation() {
        if (generationJob?.isActive == true) return
        voiceManager.stop()
        viewModelScope.launch {
            val id = repository.createNewConversation()
            _currentConversationId.value = id
        }
    }

    fun deleteConversation(id: Long) {
        if (generationJob?.isActive == true) return
        viewModelScope.launch {
            repository.deleteConversation(id)
            if (_currentConversationId.value == id) {
                _currentConversationId.value = repository.ensureInitialConversation()
            }
        }
    }

    fun loadModel(model: LocalModelEntity) {
        viewModelScope.launch {
            try {
                repository.loadLocalModel(model)
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Could not load ${model.displayName}"
            }
        }
    }

    fun selectGeminiModel(modelId: String) {
        viewModelScope.launch {
            repository.selectGeminiModel(modelId)
        }
    }

    fun selectCodexModel(modelId: String) {
        viewModelScope.launch {
            val s = settings.value
            settingsStore.setCodexConfig(s.codexApiKey, s.codexBaseUrl, modelId)
            settingsStore.setActiveProvider(AiProvider.CODEX)
        }
    }

    fun selectClaudeModel(modelId: String) {
        viewModelScope.launch {
            val s = settings.value
            settingsStore.setClaudeConfig(s.claudeApiKey, s.claudeBaseUrl, modelId)
            settingsStore.setActiveProvider(AiProvider.CLAUDE)
        }
    }

    fun selectOpenCodeModel(modelId: String) {
        viewModelScope.launch {
            val s = settings.value
            settingsStore.setOpenCodeConfig(s.openCodeApiKey, s.openCodeBaseUrl, modelId)
            settingsStore.setActiveProvider(AiProvider.OPENCODE)
        }
    }

    fun selectCustomModel(providerId: String, modelId: String) {
        viewModelScope.launch {
            repository.selectCustomModel(providerId, modelId)
        }
    }

    fun refreshCustomModels(providerId: String? = null) {
        viewModelScope.launch {
            try {
                repository.refreshCustomModels(providerId)
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Failed to load custom provider models"
            }
        }
    }

    fun refreshCodexModels() {
        viewModelScope.launch {
            try {
                repository.refreshCodexModels()
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Failed to load Codex models"
            }
        }
    }

    fun refreshClaudeModels() {
        viewModelScope.launch {
            try {
                repository.refreshClaudeModels()
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Failed to load Claude models"
            }
        }
    }

    fun refreshOpenCodeModels() {
        viewModelScope.launch {
            try {
                repository.refreshOpenCodeModels()
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Failed to load OpenCode models"
            }
        }
    }

    fun refreshGeminiModels() {
        viewModelScope.launch {
            try {
                repository.refreshGeminiModels()
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Failed to load Gemini models"
            }
        }
    }

    fun enhanceInputPrompt() {
        val current = _inputText.value.trim()
        if (current.isEmpty() || _isEnhancingPrompt.value) return
        viewModelScope.launch {
            _isEnhancingPrompt.value = true
            try {
                _inputText.value = repository.enhancePrompt(current)
            } finally {
                _isEnhancingPrompt.value = false
            }
        }
    }

    fun toggleSpeakMessage(messageId: Long, text: String) {
        voiceManager.speak(messageId, text)
    }

    fun stopSpeaking() {
        voiceManager.stop()
    }

    suspend fun exportConversationMarkdown(): String {
        val convId = _currentConversationId.value ?: return ""
        val conv = conversations.value.firstOrNull { it.id == convId }
        val msgs = repository.getMessagesSnapshot(convId)
        return ChatExporter.toMarkdown(conv, msgs).trim()
    }

    suspend fun exportConversationJson(): String {
        val convId = _currentConversationId.value ?: return "{}"
        val conv = conversations.value.firstOrNull { it.id == convId }
        val msgs = repository.getMessagesSnapshot(convId)
        return ChatExporter.toJson(conv, msgs)
    }

    fun forkConversation(upToMessageId: Long? = null) {
        if (generationJob?.isActive == true) return
        val convId = _currentConversationId.value ?: return
        viewModelScope.launch {
            val newId = repository.forkConversation(convId, upToMessageId)
            _currentConversationId.value = newId
        }
    }

    fun editUserMessageAndResend(messageId: Long, newContent: String) {
        if (generationJob?.isActive == true) return
        val convId = _currentConversationId.value ?: return
        generationJob = viewModelScope.launch {
            try {
                repository.editUserMessageAndResend(convId, messageId, newContent)
            } catch (_: CancellationException) {
            } catch (q: GeminiAllKeysExhaustedException) {
                _quotaExhaustedPrompt.value = q.message
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Failed to resend edited message"
            }
        }
    }

    fun toggleRawPromptMode() {
        viewModelScope.launch {
            settingsStore.setRawPromptMode(!settings.value.rawPromptMode)
        }
    }

    fun applyTemplate(content: String) {
        val cur = _inputText.value
        _inputText.value = if (cur.isBlank()) content else "$content$cur"
    }

    fun sendMessage(overridePrompt: String? = null) {
        val text = (overridePrompt ?: _inputText.value).trim()
        val imageUri = if (overridePrompt == null) _attachedImageUri.value else null
        val workspaceFile = if (overridePrompt == null) _attachedFile.value else null
        if (text.isEmpty() && imageUri == null && workspaceFile == null) return
        if (generationJob?.isActive == true) return

        val convId = _currentConversationId.value ?: return
        if (overridePrompt == null) {
            _inputText.value = ""
            _attachedImageUri.value = null
            _attachedFile.value = null
        }

        val effectivePrompt = text.ifEmpty {
            if (imageUri != null) "Describe or edit this image." else "Analyze the attached file."
        }
        val fileContextBlock = workspaceFile?.let { f ->
            "Attached workspace file `${f.name}` (${f.path}):\n```\n${f.content}\n```"
        }

        generationJob = viewModelScope.launch {
            try {
                repository.sendMessageAndStream(
                    conversationId = convId,
                    userText = effectivePrompt,
                    attachedImageUri = imageUri,
                    attachedWorkspaceFileText = fileContextBlock
                )
            } catch (_: CancellationException) {
                // Stopped by user
            } catch (q: GeminiAllKeysExhaustedException) {
                _quotaExhaustedPrompt.value = q.message
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Failed to generate response"
            }
        }
    }

    fun stopGeneration() {
        repository.stopGeneration()
        generationJob?.cancel()
    }

    fun regenerateLastReply() {
        if (generationJob?.isActive == true) return
        val convId = _currentConversationId.value ?: return
        generationJob = viewModelScope.launch {
            try {
                repository.regenerateLastReply(convId)
            } catch (_: CancellationException) {
                // Stopped by user
            } catch (q: GeminiAllKeysExhaustedException) {
                _quotaExhaustedPrompt.value = q.message
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Failed to regenerate"
            }
        }
    }
}
