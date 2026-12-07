package com.localhf.llama.internal

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.localhf.llama.ChatTurn
import com.localhf.llama.EngineState
import com.localhf.llama.GenerationConfig
import com.localhf.llama.LlamaEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal class LlamaEngineImpl private constructor(
    private val appContext: Context,
    private val nativeLibDir: String
) : LlamaEngine {

    companion object {
        private const val TAG = "LlamaEngineImpl"

        @Volatile
        private var instance: LlamaEngineImpl? = null

        fun getInstance(context: Context): LlamaEngineImpl =
            instance ?: synchronized(this) {
                val appCtx = context.applicationContext
                instance ?: LlamaEngineImpl(appCtx, appCtx.applicationInfo.nativeLibraryDir).also {
                    instance = it
                }
            }
    }

    private external fun nativeInit(nativeLibDir: String)
    private external fun nativeLoadModel(modelPath: String): Int
    private external fun nativePrepare(nCtx: Int, nThreads: Int, temp: Float, topP: Float): Int
    private external fun nativeUpdateSampler(temp: Float, topP: Float)
    private external fun nativeSystemInfo(): String
    private external fun nativeResetChat()
    private external fun nativeProcessSystemPrompt(systemPrompt: String): Int
    private external fun nativeReplayMessage(role: String, content: String): Int
    private external fun nativeProcessUserPrompt(userPrompt: String, predictLength: Int): Int
    private external fun nativeGenerateNextToken(): String?
    private external fun nativeFinishGeneration()
    private external fun nativeUnload()
    private external fun nativeShutdown()

    private val _state = MutableStateFlow<EngineState>(EngineState.Uninitialized)
    override val state: StateFlow<EngineState> = _state.asStateFlow()

    @Volatile
    override var loadedModelPath: String? = null
        private set

    @Volatile
    private var cancelGeneration = false

    @OptIn(ExperimentalCoroutinesApi::class)
    private val llamaDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(llamaDispatcher + SupervisorJob())

    init {
        scope.launch {
            initializeNativeIfNeeded()
        }
    }

    private fun initializeNativeIfNeeded() {
        if (_state.value != EngineState.Uninitialized && _state.value !is EngineState.Error) return
        try {
            _state.value = EngineState.Initializing
            System.loadLibrary("llama-jni")
            nativeInit(nativeLibDir)
            _state.value = EngineState.ReadyNoModel
            Log.i(TAG, "Native llama engine ready")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize native library", t)
            _state.value = EngineState.Error(t.message ?: "Native library load failed")
        }
    }

    override suspend fun loadModel(path: String, displayName: String, config: GenerationConfig) {
        withContext(llamaDispatcher) {
            initializeNativeIfNeeded()
            if (_state.value is EngineState.Error && loadedModelPath == null) {
                // Retry init or fail cleanly
                throw IOException((_state.value as EngineState.Error).message)
            }

            cancelGeneration = true
            val modelFile = File(path)
            if (!modelFile.exists() || !modelFile.isFile || !modelFile.canRead()) {
                val msg = "Model file not found or unreadable"
                _state.value = EngineState.Error(msg)
                throw IOException(msg)
            }

            try {
                _state.value = EngineState.LoadingModel(displayName)
                if (loadedModelPath != null) {
                    nativeUnload()
                    loadedModelPath = null
                }
                System.gc()

                // Pre-flight Android RAM guard so 1.5GB-2.5GB models adapt context size instead of hitting LMK crash
                val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                val memInfo = ActivityManager.MemoryInfo()
                am.getMemoryInfo(memInfo)
                val fileSizeBytes = modelFile.length()
                val availBytes = memInfo.availMem
                val headroomBytes = availBytes - fileSizeBytes

                if (memInfo.lowMemory || availBytes < (fileSizeBytes * 0.65).toLong() + 260_000_000L) {
                    val availMb = availBytes / (1024 * 1024)
                    val fileMb = fileSizeBytes / (1024 * 1024)
                    throw IOException(
                        "Not enough free RAM (${availMb}MB free for ${fileMb}MB model). Close background apps or load a 0.5B-1B GGUF model."
                    )
                }

                val safeContextSize = when {
                    fileSizeBytes >= 1_400_000_000L && headroomBytes < 900_000_000L -> config.contextSize.coerceAtMost(1024)
                    fileSizeBytes >= 1_200_000_000L -> config.contextSize.coerceAtMost(2048)
                    else -> config.contextSize
                }

                val loadCode = nativeLoadModel(path)
                if (loadCode != 0) {
                    throw IOException("Unsupported or corrupted GGUF model (code $loadCode)")
                }

                val prepCode = nativePrepare(
                    safeContextSize,
                    config.threads,
                    config.temperature,
                    config.topP
                )
                if (prepCode != 0) {
                    nativeUnload()
                    throw IOException("Failed to allocate model context (try smaller context size)")
                }

                loadedModelPath = path
                cancelGeneration = false
                _state.value = EngineState.ModelReady(path)
            } catch (t: Throwable) {
                Log.e(TAG, "Error loading model $path", t)
                loadedModelPath = null
                _state.value = EngineState.Error(t.message ?: "Model load failed")
                throw t
            }
        }
    }

    override suspend fun updateSampling(temperature: Float, topP: Float) {
        withContext(llamaDispatcher) {
            if (loadedModelPath != null) {
                nativeUpdateSampler(temperature, topP)
            }
        }
    }

    override suspend fun syncConversation(systemPrompt: String, history: List<ChatTurn>) {
        withContext(llamaDispatcher) {
            val currentPath = loadedModelPath ?: throw IllegalStateException("No model loaded")
            _state.value = EngineState.ProcessingPrompt
            try {
                val sysCode = nativeProcessSystemPrompt(systemPrompt)
                if (sysCode != 0) {
                    throw IOException("Failed to process system prompt (code $sysCode)")
                }
                for (turn in history) {
                    val code = nativeReplayMessage(turn.role, turn.content)
                    if (code != 0) {
                        throw IOException("Failed to restore chat history (code $code)")
                    }
                }
                _state.value = EngineState.ModelReady(currentPath)
            } catch (t: Throwable) {
                _state.value = EngineState.ModelReady(currentPath)
                throw t
            }
        }
    }

    override fun generateResponse(userPrompt: String, maxTokens: Int): Flow<String> = flow {
        val currentPath = loadedModelPath ?: throw IllegalStateException("No model loaded")
        cancelGeneration = false
        _state.value = EngineState.ProcessingPrompt

        try {
            val promptCode = nativeProcessUserPrompt(userPrompt, maxTokens)
            if (promptCode != 0) {
                throw IOException("Failed to encode prompt (code $promptCode)")
            }

            _state.value = EngineState.Generating
            while (!cancelGeneration) {
                val token = nativeGenerateNextToken() ?: break
                if (token.isNotEmpty()) {
                    emit(token)
                }
            }
        } catch (e: CancellationException) {
            cancelGeneration = true
            throw e
        } finally {
            nativeFinishGeneration()
            if (loadedModelPath != null) {
                _state.value = EngineState.ModelReady(currentPath)
            }
        }
    }.flowOn(llamaDispatcher)

    override fun stopGeneration() {
        cancelGeneration = true
    }

    override suspend fun unloadModel() {
        withContext(llamaDispatcher) {
            cancelGeneration = true
            if (loadedModelPath != null) {
                nativeUnload()
                loadedModelPath = null
            }
            if (_state.value !is EngineState.Uninitialized) {
                _state.value = EngineState.ReadyNoModel
            }
        }
    }

    override suspend fun getSystemInfo(): String = withContext(llamaDispatcher) {
        initializeNativeIfNeeded()
        if (_state.value is EngineState.Error && loadedModelPath == null) {
            (_state.value as EngineState.Error).message
        } else {
            nativeSystemInfo()
        }
    }
}
