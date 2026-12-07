package com.localhf.chat.ui.models

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.localhf.chat.ui.theme.LocalPocketColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localhf.chat.data.local.LocalModelEntity
import com.localhf.chat.data.model.DownloadStatus
import com.localhf.chat.data.model.DownloadTaskState
import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.data.model.HfRepoSummary
import com.localhf.chat.data.model.StarterModel
import com.localhf.llama.EngineState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(
    viewModel: ModelsViewModel,
    onModelLoadedNavigateToChat: () -> Unit
) {
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()
    val activeModel by viewModel.activeModel.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val searchError by viewModel.searchError.collectAsStateWithLifecycle()
    val selectedRepo by viewModel.selectedRepo.collectAsStateWithLifecycle()
    val repoFiles by viewModel.repoFiles.collectAsStateWithLifecycle()
    val isLoadingFiles by viewModel.isLoadingFiles.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val catalogSection by viewModel.selectedCatalogSection.collectAsStateWithLifecycle()
    val topUncensoredRepos by viewModel.topUncensoredRepos.collectAsStateWithLifecycle()
    val isLoadingTopUncensored by viewModel.isLoadingTopUncensored.collectAsStateWithLifecycle()
    val appSettings by viewModel.rawPromptMode.collectAsStateWithLifecycle(initialValue = com.localhf.chat.data.local.AppSettings())

    val pColors = LocalPocketColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val localMap = remember(localModels) { localModels.associateBy { it.modelId } }
    val isEngineBusy = engineState is EngineState.LoadingModel || engineState is EngineState.Generating

    val ggufPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalModel(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.rescanLocalModels(silent = true)
    }

    LaunchedEffect(actionMessage) {
        actionMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = pColors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = pColors.background),
                title = { Text("Hugging Face Models", fontWeight = FontWeight.Bold) },
                actions = {
                    AssistChip(
                        onClick = {},
                        leadingIcon = {
                            Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text("${HfModelUtils.formatBytes(viewModel.freeStorageBytes)} free")
                        },
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Active downloads
            val activeDownloads = downloads.values.filter { it.status != DownloadStatus.COMPLETED }
            if (activeDownloads.isNotEmpty()) {
                item {
                    SectionHeader("Downloads")
                }
                items(activeDownloads, key = { "dl_${it.modelId}" }) { task ->
                    DownloadProgressCard(
                        task = task,
                        onPause = { viewModel.pauseDownload(task.modelId) },
                        onResume = { viewModel.resumeDownload(task) },
                        onCancel = { viewModel.cancelDownload(task.modelId) }
                    )
                }
            }

            // Load / Import local GGUF model from phone storage
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { ggufPickerLauncher.launch(arrayOf("*/*")) },
                        enabled = !isImporting,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isImporting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Importing…")
                        } else {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import .gguf")
                        }
                    }
                    OutlinedButton(
                        onClick = { viewModel.rescanLocalModels(silent = false) }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rescan")
                    }
                }
            }

            // Downloaded models on device
            if (localModels.isNotEmpty()) {
                item {
                    SectionHeader("Downloaded on Device (${localModels.size})")
                }
                items(localModels, key = { "local_${it.modelId}" }) { model ->
                    val isActive = activeModel?.modelId == model.modelId
                    LocalModelCard(
                        model = model,
                        isActive = isActive,
                        isLoadingThis = (engineState as? EngineState.LoadingModel)?.modelName == model.displayName,
                        isEngineBusy = isEngineBusy,
                        onLoad = {
                            viewModel.loadModel(model)
                            onModelLoadedNavigateToChat()
                        },
                        onUnload = { viewModel.unloadModel() },
                        onDelete = { viewModel.deleteModel(model) }
                    )
                }
            }

            // Model Catalog Section Switcher (Starter vs Open/Uncensored vs All)
            item {
                SectionHeader("Curated Offline GGUF Catalog")
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ModelsViewModel.CatalogSection.entries) { section ->
                        FilterChip(
                            selected = catalogSection == section,
                            onClick = { viewModel.selectCatalogSection(section) },
                            label = { Text(section.label) }
                        )
                    }
                }
            }

            if (catalogSection == ModelsViewModel.CatalogSection.STARTER || catalogSection == ModelsViewModel.CatalogSection.ALL) {
                item {
                    SectionHeader("Recommended Starter Models (Free & Offline)")
                }
                items(viewModel.starterModels, key = { "starter_${it.id}" }) { starter ->
                    val downloaded = localMap[starter.id]
                    val downloadTask = downloads[starter.id]
                    StarterModelCard(
                        model = starter,
                        isDownloaded = downloaded != null,
                        isDownloading = downloadTask?.status == DownloadStatus.DOWNLOADING ||
                            downloadTask?.status == DownloadStatus.QUEUED,
                        onDownload = { viewModel.downloadStarterModel(starter) },
                        onLoad = {
                            downloaded?.let {
                                viewModel.loadModel(it)
                                onModelLoadedNavigateToChat()
                            }
                        }
                    )
                }
            }

            if (catalogSection == ModelsViewModel.CatalogSection.OPEN_UNCENSORED || catalogSection == ModelsViewModel.CatalogSection.ALL) {
                item {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader("Top 10 Open / Uncensored GGUFs (Live HF)")
                        OutlinedButton(
                            onClick = { viewModel.refreshTopUncensoredModels() },
                            enabled = !isLoadingTopUncensored
                        ) {
                            Text(if (isLoadingTopUncensored) "Syncing…" else "Refresh Top 10")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Live-ranked #1–#10 open-weight & abliterated GGUFs synced from Hugging Face Hub, plus quick-download mobile builds below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Raw Prompt Mode (Zero System Wrapper)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                androidx.compose.material3.Switch(
                                    checked = appSettings.rawPromptMode,
                                    onCheckedChange = { viewModel.toggleRawPromptMode(it) }
                                )
                            }
                        }
                    }
                }
                if (isLoadingTopUncensored && topUncensoredRepos.isEmpty()) {
                    item {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                if (topUncensoredRepos.isNotEmpty()) {
                    items(topUncensoredRepos.withIndex().toList(), key = { "top10_${it.value.id}" }) { (idx, repo) ->
                        Card(
                            onClick = { viewModel.openRepoFiles(repo) },
                            colors = CardDefaults.cardColors(containerColor = pColors.card),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "#${idx + 1}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = pColors.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(repo.id, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("↓ ${repo.downloads} • ♥ ${repo.likes}", style = MaterialTheme.typography.labelSmall, color = pColors.textSecondary)
                                }
                                FilledTonalButton(onClick = { viewModel.openRepoFiles(repo) }) {
                                    Text("Files")
                                }
                            }
                        }
                    }
                    item {
                        Spacer(Modifier.height(4.dp))
                        SectionHeader("Curated Mobile-Ready Open GGUFs")
                    }
                }
                items(viewModel.openUncensoredModels, key = { "open_${it.id}" }) { openModel ->
                    val downloaded = localMap[openModel.id]
                    val downloadTask = downloads[openModel.id]
                    StarterModelCard(
                        model = openModel,
                        isDownloaded = downloaded != null,
                        isDownloading = downloadTask?.status == DownloadStatus.DOWNLOADING ||
                            downloadTask?.status == DownloadStatus.QUEUED,
                        onDownload = { viewModel.downloadStarterModel(openModel) },
                        onLoad = {
                            downloaded?.let {
                                viewModel.loadModel(it)
                                onModelLoadedNavigateToChat()
                            }
                        }
                    )
                }
            }

            // Image Models & Low-End Device Notice
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Text vs. Image Models on Mobile",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Heavy Hugging Face image generation models (Stable Diffusion / FLUX, 4–12 GB VRAM) cannot run smoothly on low-end phones. For fast offline AI, download quantized GGUF text models (Q4_K_M / IQ4_XS) below—or add a free Google AI Studio (Gemini) API key in Settings for cloud AI!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Hugging Face Hub live search
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader("Search Any GGUF Model on Hugging Face")
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search e.g. Qwen, Llama, Gemma, DeepSeek…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.searchHuggingFace() }),
                    trailingIcon = {
                        IconButton(onClick = { viewModel.searchHuggingFace() }) {
                            Icon(Icons.Default.Search, contentDescription = "Search Hugging Face")
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val quickTags = if (catalogSection == ModelsViewModel.CatalogSection.OPEN_UNCENSORED) {
                        listOf("abliterated", "dolphin", "josiefied", "uncensored", "nous-hermes", "Qwen2.5-Coder")
                    } else {
                        listOf("Qwen2.5", "Llama-3.2", "Gemma-2", "Phi-3.5", "DeepSeek-R1", "abliterated", "dolphin")
                    }
                    items(quickTags) { tag ->
                        SuggestionChip(
                            onClick = {
                                viewModel.updateSearchQuery(tag)
                                viewModel.searchHuggingFace(tag)
                            },
                            label = { Text(tag) }
                        )
                    }
                }
            }

            if (isSearching) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (searchError != null) {
                item {
                    Text(
                        text = searchError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else if (searchResults.isNotEmpty()) {
                items(searchResults, key = { "repo_${it.id}" }) { repo ->
                    HfRepoResultCard(
                        repo = repo,
                        onClick = { viewModel.openRepoFiles(repo) }
                    )
                }
            }
        }
    }

    selectedRepo?.let { repo ->
        ModalBottomSheet(onDismissRequest = { viewModel.closeRepoFiles() }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = repo.id,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Choose a GGUF quantization (Q4_K_M is usually best for phones)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                if (isLoadingFiles) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (repoFiles.isEmpty()) {
                    Text(
                        text = "No .gguf files found in this repository.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(repoFiles, key = { "file_${it.rfilename}" }) { file ->
                            val modelId = HfModelUtils.buildModelId(repo.id, file.rfilename)
                            val alreadyDownloaded = localMap.containsKey(modelId)
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.rfilename.substringAfterLast("/"),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${HfModelUtils.extractQuantization(file.rfilename)} • ${
                                                file.size?.let { HfModelUtils.formatBytes(it) } ?: "Unknown size"
                                            }",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    if (alreadyDownloaded) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = "Downloaded",
                                            tint = MaterialTheme.colorScheme.tertiary
                                        )
                                    } else {
                                        FilledTonalButton(
                                            onClick = { viewModel.downloadRepoFile(repo.id, file) }
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Get")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun DownloadProgressCard(
    task: DownloadTaskState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = task.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Row {
                    if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.QUEUED) {
                        IconButton(onClick = onPause, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Pause, contentDescription = "Pause")
                        }
                    } else {
                        IconButton(onClick = onResume, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Resume")
                        }
                    }
                    IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel")
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            if (task.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { task.progress },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(6.dp))

            val statusLine = when (task.status) {
                DownloadStatus.FAILED -> task.errorMessage ?: "Download failed"
                DownloadStatus.PAUSED -> "Paused • ${HfModelUtils.formatBytes(task.downloadedBytes)}"
                else -> buildString {
                    append("${(task.progress * 100).toInt()}% • ")
                    append(HfModelUtils.formatBytes(task.downloadedBytes))
                    if (task.totalBytes > 0L) append(" / ${HfModelUtils.formatBytes(task.totalBytes)}")
                    if (task.speedBytesPerSec > 0L) append(" • ${HfModelUtils.formatBytes(task.speedBytesPerSec)}/s")
                }
            }
            Text(
                text = statusLine,
                style = MaterialTheme.typography.bodySmall,
                color = if (task.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LocalModelCard(
    model: LocalModelEntity,
    isActive: Boolean,
    isLoadingThis: Boolean,
    isEngineBusy: Boolean,
    onLoad: () -> Unit,
    onUnload: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${model.quantization} • ${HfModelUtils.formatBytes(model.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isLoadingThis) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else if (isActive) {
                OutlinedButton(onClick = onUnload, enabled = !isEngineBusy) {
                    Text("Unload")
                }
            } else {
                Button(onClick = onLoad, enabled = !isEngineBusy) {
                    Text("Load")
                }
            }
            IconButton(onClick = onDelete, enabled = !isLoadingThis) {
                Icon(Icons.Default.Delete, contentDescription = "Delete model")
            }
        }
    }
}

@Composable
private fun StarterModelCard(
    model: StarterModel,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onDownload: () -> Unit,
    onLoad: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${model.badge} • ${model.quantization} • ${HfModelUtils.formatBytes(model.sizeBytes)} • ${model.minRamGb}GB+ RAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(8.dp))
                when {
                    isDownloaded -> FilledTonalButton(onClick = onLoad) {
                        Text("Load")
                    }
                    isDownloading -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    else -> Button(onClick = onDownload) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Get")
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = model.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HfRepoResultCard(
    repo: HfRepoSummary,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = repo.id,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Downloads: ${repo.downloads} • Likes: ${repo.likes}" +
                    if (repo.gated) " • Gated (needs HF token)" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
