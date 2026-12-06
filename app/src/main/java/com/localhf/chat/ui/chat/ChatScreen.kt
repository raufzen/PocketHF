package com.localhf.chat.ui.chat

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localhf.chat.data.local.AiProvider
import com.localhf.chat.data.local.LocalModelEntity
import com.localhf.chat.data.local.MessageEntity
import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.data.remote.GeminiCapability
import com.localhf.chat.data.remote.GeminiModelInfo
import com.localhf.llama.EngineState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onNavigateToModels: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val isCloudGenerating by viewModel.isCloudGenerating.collectAsStateWithLifecycle()
    val activeModel by viewModel.activeModel.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val geminiModels by viewModel.geminiModels.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val currentConvId by viewModel.currentConversationId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val attachedImageUri by viewModel.attachedImageUri.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val quotaPrompt by viewModel.quotaExhaustedPrompt.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    var showModelPicker by remember { mutableStateOf(false) }

    val usingGemini = settings.activeProvider == AiProvider.GEMINI && settings.geminiApiKeys.isNotEmpty()
    val isModelReady = usingGemini || activeModel != null
    val isGenerating = isCloudGenerating || engineState is EngineState.Generating || engineState is EngineState.ProcessingPrompt
    val isLoadingModel = !usingGemini && engineState is EngineState.LoadingModel

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrEmpty()) {
                val updated = if (inputText.isBlank()) spoken else "${inputText.trimEnd()} $spoken"
                viewModel.updateInput(updated)
            }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImage(uri)
        }
    }

    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Chat History",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = {
                            viewModel.createNewConversation()
                            scope.launch { drawerState.close() }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "New Chat")
                    }
                }
                HorizontalDivider()
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(8.dp)
                ) {
                    items(conversations, key = { "conv_${it.id}" }) { conv ->
                        NavigationDrawerItem(
                            label = {
                                Text(
                                    text = conv.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            selected = conv.id == currentConvId,
                            onClick = {
                                viewModel.selectConversation(conv.id)
                                scope.launch { drawerState.close() }
                            },
                            badge = {
                                if (conversations.size > 1) {
                                    IconButton(
                                        onClick = { viewModel.deleteConversation(conv.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete chat",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Chats")
                        }
                    },
                    title = {
                        Column(
                            modifier = Modifier.clickable { showModelPicker = true }
                        ) {
                            Text(
                                text = when {
                                    usingGemini -> settings.activeGeminiModel.ifBlank { "Google Gemini" }
                                    activeModel != null -> activeModel!!.displayName
                                    else -> "PocketHF"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val (dotColor, statusText) = when {
                                    isGenerating -> MaterialTheme.colorScheme.primary to "Generating…"
                                    usingGemini -> MaterialTheme.colorScheme.secondary to "Cloud • Google Gemini (Tap to switch)"
                                    engineState is EngineState.ModelReady -> MaterialTheme.colorScheme.tertiary to "Offline • Local AI (Tap to switch)"
                                    engineState is EngineState.LoadingModel -> MaterialTheme.colorScheme.primary to "Loading ${(engineState as EngineState.LoadingModel).modelName}…"
                                    engineState is EngineState.Error -> MaterialTheme.colorScheme.error to "Engine error"
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant to "Tap to select Local or Gemini model"
                                }
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.createNewConversation() }) {
                            Icon(Icons.Default.Add, contentDescription = "New Chat")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
            ) {
                if (messages.isEmpty()) {
                    EmptyChatView(
                        modifier = Modifier.weight(1f),
                        activeModel = activeModel,
                        usingGemini = usingGemini,
                        activeGeminiModel = settings.activeGeminiModel,
                        localModelsCount = localModels.size,
                        isLoadingModel = isLoadingModel,
                        onOpenModels = onNavigateToModels,
                        onOpenSettings = onNavigateToSettings,
                        onOpenModelPicker = { showModelPicker = true },
                        onPickPrompt = { prompt -> viewModel.sendMessage(prompt) }
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(messages, key = { "msg_${it.id}" }) { msg ->
                            val isLastAssistant = msg.role == "assistant" && msg.id == messages.lastOrNull()?.id
                            MessageBubble(
                                message = msg,
                                isStreaming = isLastAssistant && isGenerating,
                                isSpeaking = speakingMessageId == msg.id,
                                canRegenerate = isLastAssistant && !isGenerating && isModelReady,
                                onToggleSpeak = { viewModel.toggleSpeakMessage(msg.id, msg.content) },
                                onCopy = {
                                    clipboard.setText(AnnotatedString(msg.content))
                                    scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
                                },
                                onRegenerate = { viewModel.regenerateLastReply() },
                                onSaveImage = { path ->
                                    scope.launch {
                                        val ok = saveImageToGallery(context, path)
                                        snackbarHostState.showSnackbar(
                                            if (ok) "Image saved to Gallery!" else "Failed to save image"
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                // Attached Image Preview Chip
                if (attachedImageUri != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Image attached for Gemini Vision / Editing",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(
                                onClick = { viewModel.attachImage(null) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Remove image", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Input bar with Photo Picker + Mic + Send/Stop
                Surface(
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        if (usingGemini) {
                            IconButton(
                                onClick = {
                                    imagePickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Attach Image")
                            }
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = viewModel::updateInput,
                            modifier = Modifier.weight(1f),
                            placeholder = {
                                Text(
                                    when {
                                        usingGemini && settings.activeGeminiModel.contains("image", true) ->
                                            "Describe an image to generate…"
                                        usingGemini && settings.activeGeminiModel.contains("tts", true) ->
                                            "Type text for Gemini to speak…"
                                        usingGemini -> "Message ${settings.activeGeminiModel.ifBlank { "Gemini" }}…"
                                        activeModel != null -> "Ask anything offline…"
                                        else -> "Select a Local or Gemini model first"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 5,
                            shape = RoundedCornerShape(24.dp),
                            enabled = !isLoadingModel,
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your message…")
                                        }
                                        try {
                                            speechLauncher.launch(intent)
                                        } catch (_: Throwable) {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Voice input is unavailable on this device")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = "Voice Input")
                                }
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        if (isGenerating) {
                            IconButton(
                                onClick = { viewModel.stopGeneration() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.errorContainer)
                            ) {
                                Icon(
                                    Icons.Default.Stop,
                                    contentDescription = "Stop",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        } else {
                            val canSend = (inputText.isNotBlank() || attachedImageUri != null) && isModelReady && !isLoadingModel
                            IconButton(
                                onClick = {
                                    if (!isModelReady) {
                                        showModelPicker = true
                                    } else {
                                        viewModel.sendMessage()
                                    }
                                },
                                enabled = canSend || !isModelReady,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (canSend) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send",
                                    tint = if (canSend) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showModelPicker) {
        ModelPickerSheet(
            usingGemini = usingGemini,
            activeLocalModel = activeModel,
            localModels = localModels,
            activeGeminiModel = settings.activeGeminiModel,
            hasGeminiKeys = settings.geminiApiKeys.isNotEmpty(),
            geminiModels = geminiModels,
            onDismiss = { showModelPicker = false },
            onSelectLocal = {
                viewModel.loadModel(it)
                showModelPicker = false
            },
            onSelectGemini = {
                viewModel.selectGeminiModel(it)
                showModelPicker = false
            },
            onRefreshGemini = { viewModel.refreshGeminiModels() },
            onGoToModels = {
                showModelPicker = false
                onNavigateToModels()
            },
            onGoToSettings = {
                showModelPicker = false
                onNavigateToSettings()
            }
        )
    }

    quotaPrompt?.let { msg ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissQuotaPrompt() },
            icon = { Icon(Icons.Default.Key, contentDescription = null) },
            title = { Text("Gemini API Limit Reached", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "$msg\n\nTip: You can add another free Google AI Studio API key in Settings (we'll auto-rotate between keys), or switch back to an Offline Hugging Face model anytime!"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissQuotaPrompt()
                        onNavigateToSettings()
                    }
                ) {
                    Text("Add Another API Key")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.dismissQuotaPrompt()
                        showModelPicker = true
                    }
                ) {
                    Text("Switch Model")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelPickerSheet(
    usingGemini: Boolean,
    activeLocalModel: LocalModelEntity?,
    localModels: List<LocalModelEntity>,
    activeGeminiModel: String,
    hasGeminiKeys: Boolean,
    geminiModels: List<GeminiModelInfo>,
    onDismiss: () -> Unit,
    onSelectLocal: (LocalModelEntity) -> Unit,
    onSelectGemini: (String) -> Unit,
    onRefreshGemini: () -> Unit,
    onGoToModels: () -> Unit,
    onGoToSettings: () -> Unit
) {
    var filterQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<GeminiCapability?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Select AI Provider & Model",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Switch anytime — your chat history stays synced across models.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    Text(
                        text = "Offline Local Models (Hugging Face GGUF)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (localModels.isEmpty()) {
                    item {
                        OutlinedButton(
                            onClick = onGoToModels,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Download or Import Local GGUF Model")
                        }
                    }
                } else {
                    items(localModels, key = { "sheet_local_${it.modelId}" }) { model ->
                        val isActive = !usingGemini && activeLocalModel?.modelId == model.modelId
                        Card(
                            onClick = { onSelectLocal(model) },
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
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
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
                                if (isActive) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Active",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Cloud Models (Google AI Studio / Gemini)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hasGeminiKeys) {
                            TextButton(onClick = onRefreshGemini) {
                                Text("Refresh", maxLines = 1)
                            }
                        }
                    }
                }

                if (!hasGeminiKeys) {
                    item {
                        OutlinedButton(
                            onClick = onGoToSettings,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Add Free Google Gemini API Key")
                        }
                    }
                } else if (geminiModels.isEmpty()) {
                    item {
                        OutlinedButton(
                            onClick = onRefreshGemini,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Load Models from Your API Key")
                        }
                    }
                } else {
                    item {
                        OutlinedTextField(
                            value = filterQuery,
                            onValueChange = { filterQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Filter Gemini models…") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedCategory == null,
                                    onClick = { selectedCategory = null },
                                    label = { Text("All (${geminiModels.size})") }
                                )
                            }
                            items(GeminiCapability.entries) { cap ->
                                val count = geminiModels.count { it.capability == cap }
                                if (count > 0) {
                                    FilterChip(
                                        selected = selectedCategory == cap,
                                        onClick = {
                                            selectedCategory = if (selectedCategory == cap) null else cap
                                        },
                                        label = { Text("${cap.badge} ($count)") }
                                    )
                                }
                            }
                        }
                    }

                    val filtered = geminiModels.filter { m ->
                        val catOk = selectedCategory == null || m.capability == selectedCategory
                        val qOk = filterQuery.isBlank() ||
                            m.displayName.contains(filterQuery, true) ||
                            m.id.contains(filterQuery, true)
                        catOk && qOk
                    }

                    items(filtered, key = { "sheet_gem_${it.id}" }) { gModel ->
                        val isActive = usingGemini && activeGeminiModel == gModel.id
                        Card(
                            onClick = { onSelectGemini(gModel.id) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = gModel.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f, fill = false),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = gModel.capability.badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = gModel.id,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isActive) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Active",
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun EmptyChatView(
    modifier: Modifier = Modifier,
    activeModel: LocalModelEntity?,
    usingGemini: Boolean,
    activeGeminiModel: String,
    localModelsCount: Int,
    isLoadingModel: Boolean,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onPickPrompt: (String) -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = when {
                usingGemini -> Icons.Default.Cloud
                activeModel != null -> Icons.Default.WifiOff
                else -> Icons.Default.AutoAwesome
            },
            contentDescription = null,
            tint = if (usingGemini) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = when {
                usingGemini -> "Google Gemini Ready"
                activeModel != null -> "100% Offline AI Ready"
                else -> "Welcome to PocketHF"
            },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = when {
                isLoadingModel -> "Loading model weights into RAM…"
                usingGemini -> "Connected to ${activeGeminiModel.ifBlank { "Google Gemini" }}. Chat history stays synced with Offline models!"
                activeModel != null -> "Running ${activeModel.displayName} locally on your phone. Zero internet or API fees required."
                localModelsCount > 0 -> "You have $localModelsCount offline model(s). Select one or connect Google Gemini."
                else -> "Download or import a Hugging Face GGUF model to run 100% offline, or plug in a free Google AI Studio (Gemini) API key."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))

        if (isLoadingModel) {
            CircularProgressIndicator()
        } else if (!usingGemini && activeModel == null) {
            if (localModelsCount > 0) {
                Button(onClick = onOpenModelPicker) {
                    Text("Load Downloaded Model")
                }
                Spacer(Modifier.height(8.dp))
            }
            Button(onClick = onOpenModels) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Download / Import Offline Models")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Key, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Or Add Free Gemini API Key")
            }
        } else {
            val suggestions = if (usingGemini && activeGeminiModel.contains("image", true)) {
                listOf(
                    "A futuristic neon cyberpunk Tokyo street in rain, photorealistic",
                    "A cute robot reading a book under a cozy lamp, 3D render",
                    "Minimalist modern app logo for an AI chatbot, vibrant colors"
                )
            } else {
                listOf(
                    "Explain how on-device LLMs work simply",
                    "Write a quick Python script to sort files",
                    "Give me 5 productivity tips for studying",
                    "Help me draft a polite email"
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                suggestions.forEach { prompt ->
                    AssistChip(
                        onClick = { onPickPrompt(prompt) },
                        label = { Text(prompt, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: MessageEntity,
    isStreaming: Boolean,
    isSpeaking: Boolean,
    canRegenerate: Boolean,
    onToggleSpeak: () -> Unit,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
    onSaveImage: (String) -> Unit
) {
    val isUser = message.role == "user"
    val bubbleClipboard = LocalClipboardManager.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            modifier = Modifier.widthIn(max = 328.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (!isUser && !message.modelName.isNullOrBlank()) {
                    Text(
                        text = message.modelName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(2.dp))
                }

                // Render attached or generated image if present
                message.imagePath?.let { imgPath ->
                    val bitmap = remember(imgPath) {
                        runCatching { BitmapFactory.decodeFile(imgPath) }.getOrNull()
                    }
                    bitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Message image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 280.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        if (!isUser) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { onSaveImage(imgPath) }) {
                                    Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Save Image")
                                }
                            }
                        } else {
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }

                val displayContent = when {
                    message.content.isEmpty() && isStreaming -> "Thinking…"
                    isStreaming -> "${message.content} ▍"
                    else -> message.content
                }

                if (isUser) {
                    Text(
                        text = displayContent,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    FormattedAssistantMessage(
                        text = displayContent,
                        onCopyCode = { code ->
                            bubbleClipboard.setText(AnnotatedString(code))
                        }
                    )
                }

                if (!isUser && !isStreaming && message.content.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        message.tokensPerSec?.let { tps ->
                            Text(
                                text = String.format(Locale.US, "%.1f tok/s", tps),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Icon(
                            imageVector = if (isSpeaking) Icons.Default.StopCircle else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isSpeaking) "Stop speaking" else "Read aloud",
                            tint = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onToggleSpeak() }
                        )
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onCopy() }
                        )
                        if (canRegenerate) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Regenerate",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onRegenerate() }
                            )
                        }
                    }
                }
            }
        }
    }
}

private suspend fun saveImageToGallery(context: Context, localPath: String): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            val file = File(localPath)
            if (!file.exists()) return@withContext false
            val isPng = localPath.endsWith(".png", ignoreCase = true)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "PocketHF_${System.currentTimeMillis()}.${if (isPng) "png" else "jpg"}")
                put(MediaStore.Images.Media.MIME_TYPE, if (isPng) "image/png" else "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PocketHF")
                }
            }
            val uri: Uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext false
            context.contentResolver.openOutputStream(uri)?.use { out ->
                FileInputStream(file).use { input ->
                    input.copyTo(out)
                }
            }
            true
        }.getOrDefault(false)
    }

private sealed interface MessageSegment {
    data class TextBlock(val text: String) : MessageSegment
    data class CodeBlock(val language: String, val code: String) : MessageSegment
}

private fun splitCodeBlocks(raw: String): List<MessageSegment> {
    val segments = mutableListOf<MessageSegment>()
    val lines = raw.lines()
    val textBuf = StringBuilder()
    val codeBuf = StringBuilder()
    var inCode = false
    var lang = ""

    for (line in lines) {
        val trimmed = line.trimStart()
        if (trimmed.startsWith("```")) {
            if (!inCode) {
                if (textBuf.isNotEmpty()) {
                    segments.add(MessageSegment.TextBlock(textBuf.toString().trimEnd()))
                    textBuf.clear()
                }
                lang = trimmed.removePrefix("```").trim()
                inCode = true
            } else {
                segments.add(MessageSegment.CodeBlock(lang, codeBuf.toString().trimEnd()))
                codeBuf.clear()
                lang = ""
                inCode = false
            }
        } else if (inCode) {
            if (codeBuf.isNotEmpty()) codeBuf.append('\n')
            codeBuf.append(line)
        } else {
            if (textBuf.isNotEmpty()) textBuf.append('\n')
            textBuf.append(line)
        }
    }
    if (inCode && codeBuf.isNotEmpty()) {
        segments.add(MessageSegment.CodeBlock(lang, codeBuf.toString()))
    } else if (textBuf.isNotEmpty()) {
        segments.add(MessageSegment.TextBlock(textBuf.toString()))
    }
    return segments.ifEmpty { listOf(MessageSegment.TextBlock(raw)) }
}

@Composable
private fun buildInlineAnnotated(text: String): AnnotatedString {
    val codeBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
    return buildAnnotatedString {
        var idx = 0
        while (idx < text.length) {
            when {
                text.startsWith("**", idx) -> {
                    val end = text.indexOf("**", idx + 2)
                    if (end != -1) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(text.substring(idx + 2, end))
                        }
                        idx = end + 2
                    } else {
                        append("**")
                        idx += 2
                    }
                }
                text[idx] == '`' -> {
                    val end = text.indexOf('`', idx + 1)
                    if (end != -1) {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = codeBg
                            )
                        ) {
                            append(text.substring(idx + 1, end))
                        }
                        idx = end + 1
                    } else {
                        append('`')
                        idx += 1
                    }
                }
                else -> {
                    append(text[idx])
                    idx += 1
                }
            }
        }
    }
}

@Composable
private fun FormattedAssistantMessage(
    text: String,
    onCopyCode: (String) -> Unit
) {
    val segments = remember(text) { splitCodeBlocks(text) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        segments.forEach { segment ->
            when (segment) {
                is MessageSegment.TextBlock -> {
                    Text(
                        text = buildInlineAnnotated(segment.text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                is MessageSegment.CodeBlock -> {
                    Surface(
                        color = Color(0xFF0F172A),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = segment.language.ifBlank { "code" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8)
                                )
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy code",
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable { onCopyCode(segment.code) }
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = segment.code,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp
                                ),
                                color = Color(0xFFE2E8F0),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            }
        }
    }
}
