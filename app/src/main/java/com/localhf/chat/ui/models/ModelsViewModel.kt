package com.localhf.chat.ui.models

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localhf.chat.PocketHfApp
import com.localhf.chat.data.local.LocalModelEntity
import com.localhf.chat.data.model.DownloadTaskState
import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.data.model.HfRepoSummary
import com.localhf.chat.data.model.HfSiblingFile
import com.localhf.chat.data.model.StarterModel
import com.localhf.llama.EngineState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ModelsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PocketHfApp
    private val api = app.huggingFaceApi
    private val downloadManager = app.downloadManager
    private val repository = app.chatRepository
    private val settingsDataStore = app.settingsDataStore

    val localModels: StateFlow<List<LocalModelEntity>> = repository.localModels
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val activeModel: StateFlow<LocalModelEntity?> = repository.activeLocalModel
    val engineState: StateFlow<EngineState> = repository.engineState
    val downloads: StateFlow<Map<String, DownloadTaskState>> = downloadManager.downloads
    val starterModels: List<StarterModel> = HfModelUtils.starterModels
    val openUncensoredModels: List<StarterModel> = HfModelUtils.openUncensoredModels

    enum class CatalogSection(val label: String) {
        STARTER("Starter"),
        OPEN_UNCENSORED("Open / Uncensored"),
        ALL("All Curated")
    }

    private val _selectedCatalogSection = MutableStateFlow(CatalogSection.STARTER)
    val selectedCatalogSection: StateFlow<CatalogSection> = _selectedCatalogSection.asStateFlow()

    private val _topUncensoredRepos = MutableStateFlow<List<HfRepoSummary>>(emptyList())
    val topUncensoredRepos: StateFlow<List<HfRepoSummary>> = _topUncensoredRepos.asStateFlow()

    private val _isLoadingTopUncensored = MutableStateFlow(false)
    val isLoadingTopUncensored: StateFlow<Boolean> = _isLoadingTopUncensored.asStateFlow()

    val rawPromptMode = settingsDataStore.settingsFlow

    fun selectCatalogSection(section: CatalogSection) {
        _selectedCatalogSection.value = section
        if (section == CatalogSection.OPEN_UNCENSORED && _topUncensoredRepos.value.isEmpty()) {
            refreshTopUncensoredModels()
        }
    }

    fun refreshTopUncensoredModels() {
        if (_isLoadingTopUncensored.value) return
        viewModelScope.launch {
            _isLoadingTopUncensored.value = true
            runCatching {
                val token = settingsDataStore.settingsFlow.first().hfToken
                api.fetchTopUncensoredGgufModels(limit = 10, token = token)
            }.onSuccess { list ->
                _topUncensoredRepos.value = list
            }.onFailure { err ->
                _actionMessage.value = "Offline or HF unavailable (${err.message ?: "error"}); showing curated list."
            }
            _isLoadingTopUncensored.value = false
        }
    }

    fun toggleRawPromptMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setRawPromptMode(enabled)
        }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<HfRepoSummary>>(emptyList())
    val searchResults: StateFlow<List<HfRepoSummary>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _selectedRepo = MutableStateFlow<HfRepoSummary?>(null)
    val selectedRepo: StateFlow<HfRepoSummary?> = _selectedRepo.asStateFlow()

    private val _repoFiles = MutableStateFlow<List<HfSiblingFile>>(emptyList())
    val repoFiles: StateFlow<List<HfSiblingFile>> = _repoFiles.asStateFlow()

    private val _isLoadingFiles = MutableStateFlow(false)
    val isLoadingFiles: StateFlow<Boolean> = _isLoadingFiles.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    val freeStorageBytes: Long
        get() = downloadManager.modelsDir.usableSpace

    init {
        rescanLocalModels(silent = true)
    }

    fun rescanLocalModels(silent: Boolean = false) {
        viewModelScope.launch {
            val found = downloadManager.syncLocalModelsFromDisk()
            if (!silent) {
                _actionMessage.value = if (found > 0) {
                    "Detected $found local GGUF model(s) on disk!"
                } else {
                    "Models list synced (${localModels.value.size} available)"
                }
            }
        }
    }

    fun importLocalModel(uri: Uri) {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val model = downloadManager.importLocalGguf(uri)
                _actionMessage.value = "Imported ${model.displayName}! Tap Load to use it offline."
            } catch (t: Throwable) {
                _actionMessage.value = t.message ?: "Failed to import GGUF file"
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun searchHuggingFace(queryOverride: String? = null) {
        val q = queryOverride ?: _searchQuery.value
        viewModelScope.launch {
            _isSearching.value = true
            _searchError.value = null
            try {
                val token = settingsDataStore.settingsFlow.first().hfToken
                _searchResults.value = api.searchGgufModels(q, limit = 25, token = token)
            } catch (t: Throwable) {
                _searchError.value = t.message ?: "Unable to reach Hugging Face Hub"
            } finally {
                _isSearching.value = false
            }
        }
    }

    fun openRepoFiles(repo: HfRepoSummary) {
        _selectedRepo.value = repo
        _repoFiles.value = emptyList()
        viewModelScope.launch {
            _isLoadingFiles.value = true
            try {
                val token = settingsDataStore.settingsFlow.first().hfToken
                _repoFiles.value = api.getGgufFilesForRepo(repo.id, token = token)
            } catch (t: Throwable) {
                _actionMessage.value = t.message ?: "Failed to load files for ${repo.id}"
                _selectedRepo.value = null
            } finally {
                _isLoadingFiles.value = false
            }
        }
    }

    fun closeRepoFiles() {
        _selectedRepo.value = null
        _repoFiles.value = emptyList()
    }

    fun downloadStarterModel(model: StarterModel) {
        downloadManager.startOrResumeDownload(
            repoId = model.repoId,
            fileName = model.fileName,
            displayName = model.displayName,
            expectedSizeBytes = model.sizeBytes
        )
        _actionMessage.value = "Downloading ${model.displayName}…"
    }

    fun downloadRepoFile(repoId: String, file: HfSiblingFile) {
        val display = repoId.substringAfter("/")
            .removeSuffix("-GGUF")
            .removeSuffix("-gguf")
            .replace("-", " ")
        downloadManager.startOrResumeDownload(
            repoId = repoId,
            fileName = file.rfilename,
            displayName = "$display (${HfModelUtils.extractQuantization(file.rfilename)})",
            expectedSizeBytes = file.size ?: 0L
        )
        _selectedRepo.value = null
        _actionMessage.value = "Started downloading ${file.rfilename}"
    }

    fun pauseDownload(modelId: String) = downloadManager.pauseDownload(modelId)

    fun resumeDownload(task: DownloadTaskState) {
        downloadManager.startOrResumeDownload(
            repoId = task.repoId,
            fileName = task.fileName,
            displayName = task.displayName,
            expectedSizeBytes = task.totalBytes
        )
    }

    fun cancelDownload(modelId: String) = downloadManager.cancelDownload(modelId)

    fun loadModel(model: LocalModelEntity) {
        viewModelScope.launch {
            try {
                repository.loadLocalModel(model)
                _actionMessage.value = "${model.displayName} is loaded and ready offline!"
            } catch (t: Throwable) {
                _actionMessage.value = t.message ?: "Failed to load ${model.displayName}"
            }
        }
    }

    fun unloadModel() {
        viewModelScope.launch {
            repository.unloadCurrentModel()
            _actionMessage.value = "Model unloaded from memory"
        }
    }

    fun deleteModel(model: LocalModelEntity) {
        viewModelScope.launch {
            repository.deleteLocalModel(model)
            _actionMessage.value = "Deleted ${model.displayName}"
        }
    }
}
