package com.localhf.chat.ui.chat

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localhf.chat.PocketHfApp
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.local.ConversationEntity
import com.localhf.chat.data.local.LocalModelEntity
import com.localhf.chat.data.local.MessageEntity
import com.localhf.chat.data.remote.GeminiModelInfo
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

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PocketHfApp
    private val repository = app.chatRepository
    private val voiceManager = app.voiceManager

    val engineState: StateFlow<EngineState> = repository.engineState
    val isCloudGenerating: StateFlow<Boolean> = repository.isCloudGenerating
    val activeModel: StateFlow<LocalModelEntity?> = repository.activeLocalModel
    val settings: StateFlow<AppSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())
    val geminiModels: StateFlow<List<GeminiModelInfo>> = repository.geminiModels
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

    fun clearError() {
        _errorMessage.value = null
    }

    fun dismissQuotaPrompt() {
        _quotaExhaustedPrompt.value = null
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

    fun refreshGeminiModels() {
        viewModelScope.launch {
            try {
                repository.refreshGeminiModels()
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Failed to load Gemini models"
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
        val msgs = repository.getMessagesSnapshot(convId)
        return buildString {
            appendLine("# PocketHF Chat Export")
            appendLine()
            msgs.forEach { m ->
                val who = if (m.role == "user") "User" else (m.modelName ?: "Assistant")
                appendLine("### $who")
                appendLine(m.content)
                appendLine()
            }
        }.trim()
    }

    fun sendMessage(overridePrompt: String? = null) {
        val text = (overridePrompt ?: _inputText.value).trim()
        val imageUri = if (overridePrompt == null) _attachedImageUri.value else null
        if (text.isEmpty() && imageUri == null) return
        if (generationJob?.isActive == true) return

        val convId = _currentConversationId.value ?: return
        if (overridePrompt == null) {
            _inputText.value = ""
            _attachedImageUri.value = null
        }

        val effectivePrompt = text.ifEmpty { "Describe or edit this image." }
        generationJob = viewModelScope.launch {
            try {
                repository.sendMessageAndStream(convId, effectivePrompt, imageUri)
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
