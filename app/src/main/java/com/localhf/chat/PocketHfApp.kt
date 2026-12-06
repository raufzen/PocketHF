package com.localhf.chat

import android.app.Application
import com.localhf.chat.data.download.ModelDownloadManager
import com.localhf.chat.data.local.AppDatabase
import com.localhf.chat.data.local.SettingsDataStore
import com.localhf.chat.data.remote.HuggingFaceApi
import com.localhf.chat.data.repository.ChatRepository
import com.localhf.chat.data.update.AppUpdater
import com.localhf.llama.LlamaEngine

class PocketHfApp : Application() {

    lateinit var database: AppDatabase
        private set
    lateinit var settingsDataStore: SettingsDataStore
        private set
    lateinit var huggingFaceApi: HuggingFaceApi
        private set
    lateinit var llamaEngine: LlamaEngine
        private set
    lateinit var downloadManager: ModelDownloadManager
        private set
    lateinit var chatRepository: ChatRepository
        private set
    lateinit var appUpdater: AppUpdater
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        settingsDataStore = SettingsDataStore(this)
        huggingFaceApi = HuggingFaceApi()
        llamaEngine = LlamaEngine.getInstance(this)
        downloadManager = ModelDownloadManager(
            context = this,
            api = huggingFaceApi,
            localModelDao = database.localModelDao(),
            settingsDataStore = settingsDataStore
        )
        chatRepository = ChatRepository(
            db = database,
            settingsDataStore = settingsDataStore,
            llamaEngine = llamaEngine
        )
        appUpdater = AppUpdater(
            context = this,
            okHttpClient = huggingFaceApi.okHttpClient
        )
    }
}
