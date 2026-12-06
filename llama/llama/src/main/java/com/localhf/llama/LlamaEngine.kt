package com.localhf.llama

import android.content.Context
import com.localhf.llama.internal.LlamaEngineImpl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class GenerationConfig(
    val contextSize: Int = 4096,
    val threads: Int = 0, // 0 = auto
    val temperature: Float = 0.4f,
    val topP: Float = 0.9f,
    val maxTokens: Int = 768
)

data class ChatTurn(
    val role: String, // "user" or "assistant"
    val content: String
)

sealed interface EngineState {
    data object Uninitialized : EngineState
    data object Initializing : EngineState
    data object ReadyNoModel : EngineState
    data class LoadingModel(val modelName: String) : EngineState
    data class ModelReady(val modelPath: String) : EngineState
    data object ProcessingPrompt : EngineState
    data object Generating : EngineState
    data class Error(val message: String) : EngineState
}

interface LlamaEngine {
    val state: StateFlow<EngineState>
    val loadedModelPath: String?

    suspend fun loadModel(path: String, displayName: String, config: GenerationConfig)
    suspend fun updateSampling(temperature: Float, topP: Float)
    suspend fun syncConversation(systemPrompt: String, history: List<ChatTurn>)
    fun generateResponse(userPrompt: String, maxTokens: Int): Flow<String>
    fun stopGeneration()
    suspend fun unloadModel()
    suspend fun getSystemInfo(): String

    companion object {
        fun getInstance(context: Context): LlamaEngine = LlamaEngineImpl.getInstance(context.applicationContext)
    }
}
