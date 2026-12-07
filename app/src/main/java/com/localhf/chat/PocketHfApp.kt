package com.localhf.chat

import android.app.Application
import com.localhf.chat.crash.CrashHandler
import com.localhf.chat.data.agent.AgentToolExecutor
import com.localhf.chat.data.auth.UserDashboardManager
import com.localhf.chat.data.bridge.AntiGemBridgeManager
import com.localhf.chat.data.cli.CliBridgeManager
import com.localhf.chat.data.device.DeviceAccess
import com.localhf.chat.data.download.ModelDownloadManager
import com.localhf.chat.data.github.GitHubManager
import com.localhf.chat.data.linux.LinuxEnvironmentManager
import com.localhf.chat.data.local.AppDatabase
import com.localhf.chat.data.local.SettingsDataStore
import com.localhf.chat.data.remote.GeminiApi
import com.localhf.chat.data.remote.HuggingFaceApi
import com.localhf.chat.data.remote.OpenAiCompatibleApi
import com.localhf.chat.data.repository.ChatRepository
import com.localhf.chat.data.security.PrivateSpaceManager
import com.localhf.chat.data.update.AppUpdater
import com.localhf.chat.data.voice.VoiceManager
import com.localhf.llama.LlamaEngine

class PocketHfApp : Application() {

    lateinit var database: AppDatabase
        private set
    lateinit var settingsDataStore: SettingsDataStore
        private set
    lateinit var huggingFaceApi: HuggingFaceApi
        private set
    lateinit var geminiApi: GeminiApi
        private set
    lateinit var openAiCompatibleApi: OpenAiCompatibleApi
        private set
    lateinit var linuxEnvironmentManager: LinuxEnvironmentManager
        private set
    lateinit var agentToolExecutor: AgentToolExecutor
        private set
    lateinit var voiceManager: VoiceManager
        private set
    lateinit var llamaEngine: LlamaEngine
        private set
    lateinit var downloadManager: ModelDownloadManager
        private set
    lateinit var chatRepository: ChatRepository
        private set
    lateinit var appUpdater: AppUpdater
        private set
    lateinit var privateSpaceManager: PrivateSpaceManager
        private set
    lateinit var gitHubManager: GitHubManager
        private set
    lateinit var userDashboardManager: UserDashboardManager
        private set
    lateinit var cliBridgeManager: CliBridgeManager
        private set
    lateinit var antiGemBridgeManager: AntiGemBridgeManager
        private set

    override fun onCreate() {
        super.onCreate()
        CrashHandler.install(this)
        if (CrashHandler.isCrashProcess(this)) return

        DeviceAccess.init(this)
        database = AppDatabase.getInstance(this)
        settingsDataStore = SettingsDataStore(this)
        huggingFaceApi = HuggingFaceApi()
        geminiApi = GeminiApi(huggingFaceApi.okHttpClient)
        openAiCompatibleApi = OpenAiCompatibleApi(huggingFaceApi.okHttpClient)
        linuxEnvironmentManager = LinuxEnvironmentManager(
            context = this,
            okHttpClient = huggingFaceApi.okHttpClient
        )
        agentToolExecutor = AgentToolExecutor(
            linuxManager = linuxEnvironmentManager,
            settingsDataStore = settingsDataStore,
            okHttpClient = huggingFaceApi.okHttpClient,
            appContext = this
        )
        privateSpaceManager = PrivateSpaceManager(this)
        gitHubManager = GitHubManager(huggingFaceApi.okHttpClient)
        userDashboardManager = UserDashboardManager(this, huggingFaceApi.okHttpClient)
        cliBridgeManager = CliBridgeManager(linuxEnvironmentManager)
        antiGemBridgeManager = AntiGemBridgeManager(this, linuxEnvironmentManager, huggingFaceApi.okHttpClient)
        antiGemBridgeManager.ensureStarted()
        voiceManager = VoiceManager(
            context = this,
            okHttpClient = huggingFaceApi.okHttpClient,
            geminiApi = geminiApi,
            settingsDataStore = settingsDataStore
        )
        llamaEngine = LlamaEngine.getInstance(this)
        downloadManager = ModelDownloadManager(
            context = this,
            api = huggingFaceApi,
            localModelDao = database.localModelDao(),
            settingsDataStore = settingsDataStore
        )
        chatRepository = ChatRepository(
            context = this,
            db = database,
            settingsDataStore = settingsDataStore,
            llamaEngine = llamaEngine,
            geminiApi = geminiApi,
            openAiApi = openAiCompatibleApi,
            agentToolExecutor = agentToolExecutor,
            voiceManager = voiceManager,
            downloadManager = downloadManager,
            antiGemBridgeManager = antiGemBridgeManager
        )
        appUpdater = AppUpdater(
            context = this,
            okHttpClient = huggingFaceApi.okHttpClient
        )
    }
}
