package com.localhf.chat

import android.app.Application
import android.content.Context
import com.localhf.chat.data.agent.AgentToolExecutor
import com.localhf.chat.data.download.ModelDownloadManager
import com.localhf.chat.data.linux.LinuxEnvironmentManager
import com.localhf.chat.data.local.AppDatabase
import com.localhf.chat.data.local.SettingsDataStore
import com.localhf.chat.data.remote.GeminiApi
import com.localhf.chat.data.remote.HuggingFaceApi
import com.localhf.chat.data.remote.OpenAiCompatibleApi
import com.localhf.chat.data.repository.ChatRepository
import com.localhf.chat.data.update.AppUpdater
import com.localhf.chat.data.voice.VoiceManager
import com.localhf.llama.LlamaEngine

class PocketHfContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.getInstance(appContext) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(appContext) }
    val huggingFaceApi: HuggingFaceApi by lazy { HuggingFaceApi() }
    val geminiApi: GeminiApi by lazy { GeminiApi(huggingFaceApi.okHttpClient) }
    val openAiCompatibleApi: OpenAiCompatibleApi by lazy { OpenAiCompatibleApi(huggingFaceApi.okHttpClient) }
    val linuxEnvironmentManager: LinuxEnvironmentManager by lazy {
        LinuxEnvironmentManager(context = appContext, okHttpClient = huggingFaceApi.okHttpClient)
    }
    val agentToolExecutor: AgentToolExecutor by lazy {
        AgentToolExecutor(linuxManager = linuxEnvironmentManager, settingsDataStore = settingsDataStore)
    }
    val voiceManager: VoiceManager by lazy {
        VoiceManager(
            context = appContext,
            okHttpClient = huggingFaceApi.okHttpClient,
            geminiApi = geminiApi,
            settingsDataStore = settingsDataStore
        )
    }
    val llamaEngine: LlamaEngine by lazy { LlamaEngine.getInstance(appContext) }
    val downloadManager: ModelDownloadManager by lazy {
        ModelDownloadManager(
            context = appContext,
            api = huggingFaceApi,
            localModelDao = database.localModelDao(),
            settingsDataStore = settingsDataStore
        )
    }
    val chatRepository: ChatRepository by lazy {
        ChatRepository(
            context = appContext,
            db = database,
            settingsDataStore = settingsDataStore,
            llamaEngine = llamaEngine,
            geminiApi = geminiApi,
            openAiApi = openAiCompatibleApi,
            agentToolExecutor = agentToolExecutor,
            voiceManager = voiceManager,
            downloadManager = downloadManager
        )
    }
    val appUpdater: AppUpdater by lazy {
        AppUpdater(context = appContext, okHttpClient = huggingFaceApi.okHttpClient)
    }
}

object PocketHfApp {
    fun from(application: Application): PocketHfContainer =
        (application as ai.antigem.AntiGemApplication).offlineContainer
}
