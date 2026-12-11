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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import com.localhf.chat.data.export.ChatExporter
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localhf.chat.data.local.AiProvider
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.local.LocalModelEntity
import com.localhf.chat.data.local.MessageEntity
import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.data.remote.GeminiCapability
import com.localhf.chat.data.remote.GeminiModelInfo
import com.localhf.chat.data.remote.RemoteModelOption
import com.localhf.chat.ui.jarvis.JarvisDialog
import com.localhf.chat.ui.profile.ProfileAvatar
import com.localhf.chat.ui.theme.LocalPocketColors
import com.localhf.chat.ui.theme.PocketColors
import com.localhf.chat.ui.theme.liquidGlass
import com.localhf.llama.EngineState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.Locale

private data class SlashCommandItem(
    val command: String,
    val description: String,
    val template: String? = null
)

private val SLASH_COMMANDS = listOf(
    SlashCommandItem("/new", "Start a new conversation"),
    SlashCommandItem("/summarize", "Summarize text in bullet points", "Summarize the following clearly in bullet points:\n"),
    SlashCommandItem("/code", "Write clean production code", "Write clean, well-structured code for:\n"),
    SlashCommandItem("/explain", "Explain a topic step by step", "Explain this step-by-step in simple terms:\n"),
    SlashCommandItem("/translate", "Translate to English / Hinglish", "Translate this naturally into English and Hinglish:\n"),
    SlashCommandItem("/imagine", "Generate an image with Gemini Image model", "/imagine "),
    SlashCommandItem("/jarvis", "Open Jarvis Voice Assistant"),
    SlashCommandItem("/workspace", "Open Built-in Linux Terminal & Files"),
    SlashCommandItem("/export", "Copy full chat as Markdown"),
    SlashCommandItem("/models", "Open Hugging Face Models"),
    SlashCommandItem("/settings", "Open Settings & Themes")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onNavigateToModels: () -> Unit,
    onNavigateToWorkspace: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    launchJarvisRequested: Boolean = false,
    onConsumeLaunchJarvis: () -> Unit = {}
) {
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val isCloudGenerating by viewModel.isCloudGenerating.collectAsStateWithLifecycle()
    val bridgeStatus by viewModel.bridgeStatus.collectAsStateWithLifecycle()
    val activeModel by viewModel.activeModel.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val geminiModels by viewModel.geminiModels.collectAsStateWithLifecycle()
    val codexModels by viewModel.codexModels.collectAsStateWithLifecycle()
    val claudeModels by viewModel.claudeModels.collectAsStateWithLifecycle()
    val openCodeModels by viewModel.openCodeModels.collectAsStateWithLifecycle()
    val pendingToolApproval by viewModel.pendingToolApproval.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val currentConvId by viewModel.currentConversationId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val attachedImageUri by viewModel.attachedImageUri.collectAsStateWithLifecycle()
    val attachedWorkspaceFile by viewModel.attachedFile.collectAsStateWithLifecycle()
    val isEnhancingPrompt by viewModel.isEnhancingPrompt.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val quotaPrompt by viewModel.quotaExhaustedPrompt.collectAsStateWithLifecycle()

    val pColors = LocalPocketColors.current
    val context = LocalContext.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current

    var showModelPicker by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showVoiceCall by remember { mutableStateOf(false) }
    var drawerSearch by remember { mutableStateOf("") }
    var showChatOverflow by remember { mutableStateOf(false) }
    var showFindInChat by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var editingMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var editingText by remember { mutableStateOf("") }

    LaunchedEffect(launchJarvisRequested) {
        if (launchJarvisRequested) {
            showVoiceCall = true
            onConsumeLaunchJarvis()
        }
    }

    val usingGemini = settings.activeProvider == AiProvider.GEMINI && settings.geminiApiKeys.isNotEmpty()
    val isCloudProvider = settings.activeProvider != AiProvider.LOCAL
    val isBridgeReady = bridgeStatus.state == com.localhf.chat.data.bridge.BridgeState.RUNNING
    val isModelReady = when (settings.activeProvider) {
        AiProvider.LOCAL -> activeModel != null
        AiProvider.GEMINI -> settings.geminiApiKeys.isNotEmpty()
        AiProvider.ANTIGRAVITY -> isBridgeReady
        AiProvider.CODEX -> (settings.codexApiKey.isNotBlank() && settings.codexModel.isNotBlank()) || isBridgeReady
        AiProvider.CLAUDE -> (settings.claudeApiKey.isNotBlank() && settings.claudeModel.isNotBlank()) || isBridgeReady
        AiProvider.OPENCODE -> settings.openCodeModel.isNotBlank() || isBridgeReady
        AiProvider.CUSTOM -> settings.activeCustomProvider?.let { cp ->
            cp.baseUrl.isNotBlank() && (settings.activeCustomModel.isNotBlank() || cp.models.isNotEmpty())
        } ?: false
    }
    val isGenerating = isCloudGenerating || engineState is EngineState.Generating || engineState is EngineState.ProcessingPrompt
    val isLoadingModel = settings.activeProvider == AiProvider.LOCAL && engineState is EngineState.LoadingModel

    val showJumpToBottom by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            messages.size > 3 && lastVisible < messages.lastIndex
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrEmpty()) {
                if (showVoiceCall) {
                    viewModel.sendMessage(spoken)
                } else {
                    val updated = if (inputText.isBlank()) spoken else "${inputText.trimEnd()} $spoken"
                    viewModel.updateInput(updated)
                }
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

    fun triggerVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to PocketHF…")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: Throwable) {
            scope.launch {
                snackbarHostState.showSnackbar("Voice input is unavailable on this device")
            }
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
            ModalDrawerSheet(
                modifier = Modifier.width(305.dp),
                drawerContainerColor = pColors.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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
                OutlinedTextField(
                    value = drawerSearch,
                    onValueChange = { drawerSearch = it },
                    placeholder = { Text("Search chats…") },
                    leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
                HorizontalDivider(color = pColors.border)
                val filteredConversations = remember(conversations, drawerSearch, settings.pinnedConversationIds) {
                    conversations
                        .filter { drawerSearch.isBlank() || it.title.contains(drawerSearch, ignoreCase = true) }
                        .sortedByDescending { settings.pinnedConversationIds.contains(it.id) }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(8.dp)
                ) {
                    items(filteredConversations, key = { "conv_${it.id}" }) { conv ->
                        val isPinned = settings.pinnedConversationIds.contains(conv.id)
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
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { viewModel.togglePinConversation(conv.id) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                            contentDescription = "Pin chat",
                                            tint = if (isPinned) pColors.accent else pColors.textMuted,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    if (conversations.size > 1) {
                                        IconButton(
                                            onClick = { viewModel.deleteConversation(conv.id) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete chat",
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
                HorizontalDivider(color = pColors.border)
                Surface(
                    color = pColors.card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch { drawerState.close() }
                            onOpenProfile()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfileAvatar(settings.userAvatarPath, settings.userName, sizeDp = 38)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                settings.userName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${settings.userHandle} • ${settings.activeProvider.badge}",
                                style = MaterialTheme.typography.labelSmall,
                                color = pColors.textMuted,
                                maxLines = 1
                            )
                        }
                        Icon(Icons.Default.Settings, "Profile", tint = pColors.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            containerColor = pColors.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = pColors.background),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Chats")
                        }
                    },
                    title = {
                        Surface(
                            onClick = { showModelPicker = true },
                            color = pColors.card,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, pColors.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val (dotColor, statusLabel) = when {
                                    isGenerating -> pColors.warning to "Generating…"
                                    settings.activeProvider == AiProvider.ANTIGRAVITY -> pColors.info to "AGY Bridge"
                                    settings.activeProvider == AiProvider.GEMINI && settings.geminiApiKeys.isNotEmpty() -> pColors.info to "Gemini"
                                    settings.activeProvider == AiProvider.CODEX -> pColors.accentAlt to "Codex"
                                    settings.activeProvider == AiProvider.CLAUDE -> pColors.accent to "Claude"
                                    settings.activeProvider == AiProvider.OPENCODE -> pColors.info to "OpenCode"
                                    settings.activeProvider == AiProvider.CUSTOM -> pColors.accentAlt to "Custom Provider"
                                    engineState is EngineState.ModelReady -> pColors.success to "Offline"
                                    engineState is EngineState.LoadingModel -> pColors.warning to "Loading…"
                                    engineState is EngineState.Error -> pColors.danger to "Error"
                                    else -> pColors.textSecondary to "Select Model"
                                }
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = when (settings.activeProvider) {
                                            AiProvider.ANTIGRAVITY -> settings.agyModel.ifBlank { "AntiGravity (agy)" }
                                            AiProvider.GEMINI -> settings.activeGeminiModel.ifBlank { "Google Gemini" }
                                            AiProvider.CODEX -> settings.codexModel.ifBlank { "Codex / OpenAI" }
                                            AiProvider.CLAUDE -> settings.claudeModel.ifBlank { "Claude" }
                                            AiProvider.OPENCODE -> settings.openCodeModel.ifBlank { "OpenCode" }
                                            AiProvider.CUSTOM -> {
                                                val cp = settings.activeCustomProvider
                                                val model = settings.activeCustomModel.ifBlank {
                                                    cp?.models?.firstOrNull()?.id.orEmpty()
                                                }
                                                if (cp == null) "Add Custom Provider" else "${cp.name} ${model}".trim()
                                            }
                                            AiProvider.LOCAL -> activeModel?.displayName ?: "PocketHF Local"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = pColors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Switch model",
                                    tint = pColors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        if (messages.isNotEmpty()) {
                            IconButton(onClick = {
                                showFindInChat = !showFindInChat
                                if (!showFindInChat) findQuery = ""
                            }) {
                                Icon(Icons.Default.Search, contentDescription = "Find in chat")
                            }
                            Box {
                                IconButton(onClick = { showChatOverflow = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Chat actions")
                                }
                                DropdownMenu(
                                    expanded = showChatOverflow,
                                    onDismissRequest = { showChatOverflow = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Fork Conversation") },
                                        leadingIcon = { Icon(Icons.Default.CallSplit, null) },
                                        onClick = {
                                            showChatOverflow = false
                                            viewModel.forkConversation()
                                            scope.launch { snackbarHostState.showSnackbar("Branched into new conversation") }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Reset AI Context (Harness)") },
                                        leadingIcon = { Icon(Icons.Default.Refresh, null) },
                                        onClick = {
                                            showChatOverflow = false
                                            viewModel.resetBridgeContext()
                                            scope.launch { snackbarHostState.showSnackbar("Harness context cleared for this chat") }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export Markdown (Share / Copy)") },
                                        leadingIcon = { Icon(Icons.Default.IosShare, null) },
                                        onClick = {
                                            showChatOverflow = false
                                            scope.launch {
                                                val md = viewModel.exportConversationMarkdown()
                                                clipboard.setText(AnnotatedString(md))
                                                val share = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/markdown"
                                                    putExtra(Intent.EXTRA_SUBJECT, "PocketHF Chat")
                                                    putExtra(Intent.EXTRA_TEXT, md)
                                                }
                                                context.startActivity(Intent.createChooser(share, "Share Markdown"))
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export JSON to Clipboard") },
                                        leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                        onClick = {
                                            showChatOverflow = false
                                            scope.launch {
                                                val jsonStr = viewModel.exportConversationJson()
                                                clipboard.setText(AnnotatedString(jsonStr))
                                                snackbarHostState.showSnackbar("Copied conversation JSON")
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (settings.rawPromptMode) "Disable Raw Prompt Mode" else "Enable Raw Prompt Mode")
                                        },
                                        leadingIcon = { Icon(Icons.Default.Terminal, null) },
                                        onClick = {
                                            showChatOverflow = false
                                            viewModel.toggleRawPromptMode()
                                        }
                                    )
                                }
                            }
                        }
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
                    .background(pColors.background)
                    .padding(innerPadding)
                    .imePadding()
            ) {
                // Live Context Window + Raw Prompt Mode HUD
                if (messages.isNotEmpty() || settings.rawPromptMode) {
                    val estTokens = remember(messages) { ChatExporter.estimateConversationTokens(messages) }
                    val maxCtx = settings.contextSize.coerceAtLeast(512)
                    val ctxRatio = (estTokens.toFloat() / maxCtx.toFloat()).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(pColors.surface.copy(alpha = 0.65f))
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Ctx ~$estTokens/$maxCtx tok",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ctxRatio > 0.85f) pColors.warning else pColors.textSecondary
                        )
                        LinearProgressIndicator(
                            progress = { ctxRatio },
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp),
                            color = if (ctxRatio > 0.85f) pColors.warning else pColors.primary
                        )
                        if (settings.rawPromptMode) {
                            Text(
                                text = "RAW MODE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = pColors.warning,
                                modifier = Modifier.clickable { viewModel.toggleRawPromptMode() }
                            )
                        }
                    }
                }

                // Bridge health: a harness chat that cannot start says why, and can be retried in place
                val bridgeProvider = settings.activeProvider == AiProvider.ANTIGRAVITY ||
                    settings.activeProvider == AiProvider.CODEX ||
                    settings.activeProvider == AiProvider.CLAUDE ||
                    settings.activeProvider == AiProvider.OPENCODE
                val bridgeBroken = bridgeStatus.state == com.localhf.chat.data.bridge.BridgeState.UNAVAILABLE ||
                    bridgeStatus.state == com.localhf.chat.data.bridge.BridgeState.ERROR
                if (bridgeProvider && bridgeBroken) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(pColors.warning.copy(alpha = 0.12f))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = bridgeStatus.message.ifBlank { "Harness bridge is not running" },
                            style = MaterialTheme.typography.labelSmall,
                            color = pColors.warning,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = pColors.primary,
                            modifier = Modifier.clickable { viewModel.restartBridge() }
                        )
                    }
                }

                // Find in Chat bar
                AnimatedVisibility(visible = showFindInChat) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(pColors.card)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val matchCount = if (findQuery.isBlank()) 0 else messages.count {
                            it.content.contains(findQuery, ignoreCase = true)
                        }
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = { findQuery = it },
                            placeholder = { Text("Find in messages…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Text("$matchCount", style = MaterialTheme.typography.labelMedium, color = pColors.primary)
                        IconButton(onClick = {
                            showFindInChat = false
                            findQuery = ""
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Close find")
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (messages.isEmpty()) {
                        EmptyChatView(
                            modifier = Modifier.fillMaxSize(),
                            activeProvider = settings.activeProvider,
                            isModelReady = isModelReady,
                            activeModel = activeModel,
                            activeCloudModelName = when (settings.activeProvider) {
                                AiProvider.ANTIGRAVITY -> settings.agyModel
                                AiProvider.GEMINI -> settings.activeGeminiModel
                                AiProvider.CODEX -> settings.codexModel
                                AiProvider.CLAUDE -> settings.claudeModel
                                AiProvider.OPENCODE -> settings.openCodeModel
                                AiProvider.CUSTOM -> settings.activeCustomModel.ifBlank {
                                    settings.activeCustomProvider?.models?.firstOrNull()?.id.orEmpty()
                                }
                                AiProvider.LOCAL -> ""
                            },
                            localModelsCount = localModels.size,
                            isLoadingModel = isLoadingModel,
                            onOpenModels = onNavigateToModels,
                            onOpenSettings = onNavigateToSettings,
                            onOpenModelPicker = { showModelPicker = true },
                            onPickPrompt = { prompt -> viewModel.sendMessage(prompt) }
                        )
                    } else {
                        val visibleMessages = if (showFindInChat && findQuery.isNotBlank()) {
                            messages.filter { it.content.contains(findQuery, ignoreCase = true) }
                        } else messages
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(visibleMessages, key = { "msg_${it.id}" }) { msg ->
                                val isLastAssistant = msg.role == "assistant" && msg.id == messages.lastOrNull()?.id
                                MessageBubble(
                                    message = msg,
                                    fontScale = settings.chatFontScale,
                                    isStreaming = isLastAssistant && isGenerating,
                                    isSpeaking = speakingMessageId == msg.id,
                                    canRegenerate = isLastAssistant && !isGenerating && isModelReady,
                                    canForkOrEdit = !isGenerating,
                                    onToggleSpeak = { viewModel.toggleSpeakMessage(msg.id, msg.content) },
                                    onCopy = {
                                        clipboard.setText(AnnotatedString(msg.content))
                                        scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
                                    },
                                    onRegenerate = { viewModel.regenerateLastReply() },
                                    onEditUserMessage = {
                                        editingMessage = msg
                                        editingText = msg.content
                                    },
                                    onForkFromHere = {
                                        viewModel.forkConversation(upToMessageId = msg.id)
                                        scope.launch { snackbarHostState.showSnackbar("Branched conversation from message") }
                                    },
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

                        // AntiGem Floating Jump-to-Bottom / Jump-to-Top pill
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showJumpToBottom,
                            enter = fadeIn() + scaleIn(initialScale = 0.85f),
                            exit = fadeOut() + scaleOut(targetScale = 0.85f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 12.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        scope.launch { listState.animateScrollToItem(messages.lastIndex) }
                                    },
                                shape = CircleShape,
                                color = pColors.card,
                                shadowElevation = 6.dp,
                                border = BorderStroke(1.dp, pColors.border)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Jump to bottom",
                                        tint = pColors.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Slash Command Overlay (/)
                val slashQuery = if (inputText.startsWith("/") && !inputText.contains(" ") && !inputText.contains("\n")) {
                    inputText.lowercase()
                } else null
                val allSlash = remember(settings.customSlashCommands) {
                    SLASH_COMMANDS + settings.customSlashCommands.map {
                        SlashCommandItem("/${it.command}", it.description, it.template)
                    }
                }
                val matchingSlash = remember(slashQuery, allSlash) {
                    if (slashQuery == null) emptyList()
                    else allSlash.filter { it.command.startsWith(slashQuery) }
                }

                AnimatedVisibility(visible = matchingSlash.isNotEmpty()) {
                    Surface(
                        color = pColors.card,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, pColors.border),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            matchingSlash.take(8).forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            when (item.command) {
                                                "/new" -> {
                                                    viewModel.updateInput("")
                                                    viewModel.createNewConversation()
                                                }
                                                "/models" -> {
                                                    viewModel.updateInput("")
                                                    onNavigateToModels()
                                                }
                                                "/workspace" -> {
                                                    viewModel.updateInput("")
                                                    onNavigateToWorkspace()
                                                }
                                                "/jarvis" -> {
                                                    viewModel.updateInput("")
                                                    showVoiceCall = true
                                                }
                                                "/settings" -> {
                                                    viewModel.updateInput("")
                                                    onNavigateToSettings()
                                                }
                                                "/export" -> {
                                                    viewModel.updateInput("")
                                                    scope.launch {
                                                        val md = viewModel.exportConversationMarkdown()
                                                        clipboard.setText(AnnotatedString(md))
                                                        snackbarHostState.showSnackbar("Exported chat as Markdown")
                                                    }
                                                }
                                                else -> viewModel.updateInput(item.template.orEmpty())
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.command,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = pColors.primary,
                                        fontSize = 13.sp
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = item.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = pColors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Agent Tool Approval Banner
                pendingToolApproval?.let { req ->
                    Surface(
                        color = pColors.card,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, pColors.warning),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Security, null, tint = pColors.warning, modifier = Modifier.size(18.dp))
                                Text(req.summary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = pColors.textPrimary)
                            }
                            Text(req.details, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, color = pColors.textMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { viewModel.approveToolCall(false) }) { Text("Allow Once") }
                                OutlinedButton(onClick = { viewModel.approveToolCall(true) }) { Text("Allow Session") }
                                TextButton(onClick = { viewModel.denyToolCall() }) { Text("Deny", color = pColors.danger) }
                            }
                        }
                    }
                }

                // Attached Workspace File Chip
                attachedWorkspaceFile?.let { file ->
                    Surface(
                        color = pColors.card,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, pColors.accent.copy(alpha = 0.5f)),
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
                                Icon(Icons.Default.AttachFile, null, tint = pColors.accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Attached: ${file.name}", style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { viewModel.clearAttachedWorkspaceFile() }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Attached Image Preview Chip
                if (attachedImageUri != null) {
                    Surface(
                        color = pColors.card,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, pColors.info.copy(alpha = 0.5f)),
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
                                Icon(Icons.Default.Image, null, tint = pColors.info, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Image attached for Gemini Vision / Editing", style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { viewModel.attachImage(null) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Quick Prompt Templates Strip when composer empty
                if (inputText.isBlank() && settings.promptTemplates.isNotEmpty() && !isGenerating) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(settings.promptTemplates, key = { it.id }) { tpl ->
                            AssistChip(
                                onClick = { viewModel.applyTemplate(tpl.content) },
                                label = { Text(tpl.title, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                // Floating liquid glass composer
                AntiGemComposerBar(
                    pColors = pColors,
                    inputText = inputText,
                    onInputChange = viewModel::updateInput,
                    placeholder = when (settings.activeProvider) {
                        AiProvider.ANTIGRAVITY -> "Ask AntiGravity (agy) or /…"
                        AiProvider.GEMINI -> if (settings.activeGeminiModel.contains("image", true)) "Describe an image or type /…" else "Message ${settings.activeGeminiModel.ifBlank { "Gemini" }} or type /…"
                        AiProvider.CODEX -> "Ask Codex (${settings.codexModel.ifBlank { "Bridge / OAuth" }}) or /…"
                        AiProvider.CLAUDE -> "Ask Claude (${settings.claudeModel.ifBlank { "Bridge / OAuth" }}) or /…"
                        AiProvider.OPENCODE -> "Ask OpenCode (${settings.openCodeModel.ifBlank { "Bridge / OAuth" }}) or /…"
                        AiProvider.CUSTOM -> {
                            val cp = settings.activeCustomProvider
                            "Ask ${cp?.name ?: "your custom provider"} or /…"
                        }
                        AiProvider.LOCAL -> if (activeModel != null) "Ask anything offline or type /…" else "Tap above to select a model…"
                    },
                    enabled = !isLoadingModel,
                    isGenerating = isGenerating,
                    isEnhancingPrompt = isEnhancingPrompt,
                    canSend = (inputText.isNotBlank() || attachedImageUri != null || attachedWorkspaceFile != null) && isModelReady && !isLoadingModel,
                    onPlusClick = { showAttachSheet = true },
                    onMicClick = { triggerVoiceInput() },
                    onEnhanceClick = { viewModel.enhanceInputPrompt() },
                    onVoiceCallClick = {
                        if (!isModelReady) showModelPicker = true
                        else showVoiceCall = true
                    },
                    onSendOrStop = {
                        if (isGenerating) {
                            viewModel.stopGeneration()
                        } else if (!isModelReady) {
                            showModelPicker = true
                        } else {
                            viewModel.sendMessage()
                        }
                    }
                )
            }
        }
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            containerColor = pColors.card
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Quick Actions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (usingGemini) {
                    OutlinedButton(
                        onClick = {
                            showAttachSheet = false
                            imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Attach Photo (Vision / Image Edit)")
                    }
                }
                OutlinedButton(
                    onClick = {
                        showAttachSheet = false
                        onNavigateToWorkspace()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Terminal, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Linux Terminal, Workspace Files & Notes")
                }
                OutlinedButton(
                    onClick = {
                        showAttachSheet = false
                        onNavigateToModels()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Download, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Hugging Face Models & Import .gguf")
                }
                OutlinedButton(
                    onClick = {
                        showAttachSheet = false
                        onNavigateToSettings()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Settings, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Themes, Providers, Keys & Jarvis Settings")
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showModelPicker) {
        ModelPickerSheet(
            pColors = pColors,
            settings = settings,
            activeLocalModel = activeModel,
            localModels = localModels,
            geminiModels = geminiModels,
            codexModels = codexModels,
            claudeModels = claudeModels,
            openCodeModels = openCodeModels,
            onDismiss = { showModelPicker = false },
            onSwitchProvider = { p ->
                viewModel.switchProvider(p)
                if (p == AiProvider.LOCAL && activeModel != null) {
                    showModelPicker = false
                }
            },
            onSelectLocal = {
                viewModel.loadModel(it)
                showModelPicker = false
            },
            onSelectGemini = {
                viewModel.selectGeminiModel(it)
                showModelPicker = false
            },
            onSelectCodex = {
                viewModel.selectCodexModel(it)
                showModelPicker = false
            },
            onSelectClaude = {
                viewModel.selectClaudeModel(it)
                showModelPicker = false
            },
            onSelectOpenCode = {
                viewModel.selectOpenCodeModel(it)
                showModelPicker = false
            },
            onSelectCustom = { providerId, modelId ->
                viewModel.selectCustomModel(providerId, modelId)
                showModelPicker = false
            },
            onRefreshGemini = { viewModel.refreshGeminiModels() },
            onRefreshCustom = { viewModel.refreshCustomModels(it) },
            onRefreshCodex = { viewModel.refreshCodexModels() },
            onRefreshClaude = { viewModel.refreshClaudeModels() },
            onRefreshOpenCode = { viewModel.refreshOpenCodeModels() },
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

    if (showVoiceCall) {
        val lastAssistant = messages.lastOrNull { it.role == "assistant" }
        JarvisDialog(
            activeProviderLabel = when (settings.activeProvider) {
                AiProvider.ANTIGRAVITY -> settings.agyModel.ifBlank { "AntiGravity" }
                AiProvider.GEMINI -> settings.activeGeminiModel.ifBlank { "Google Gemini" }
                AiProvider.CODEX -> settings.codexModel.ifBlank { "Codex" }
                AiProvider.CLAUDE -> settings.claudeModel.ifBlank { "Claude" }
                AiProvider.OPENCODE -> settings.openCodeModel.ifBlank { "OpenCode" }
                AiProvider.CUSTOM -> settings.activeCustomModel.ifBlank {
                    settings.activeCustomProvider?.name ?: "Custom Provider"
                }
                AiProvider.LOCAL -> activeModel?.displayName ?: "Local GGUF"
            },
            isGenerating = isGenerating,
            isSpeaking = speakingMessageId != null,
            latestAssistantReply = lastAssistant?.content.orEmpty(),
            autoListenDefault = settings.jarvisAutoListen,
            onSendVoicePrompt = { spoken -> viewModel.sendMessage(spoken) },
            onSwitchProvider = { viewModel.switchProvider(it) },
            onSpeakLatest = {
                if (lastAssistant != null && lastAssistant.content.isNotBlank()) {
                    viewModel.toggleSpeakMessage(lastAssistant.id, lastAssistant.content)
                }
            },
            onStopAll = {
                viewModel.stopGeneration()
                viewModel.stopSpeaking()
            },
            onDismiss = {
                viewModel.stopSpeaking()
                showVoiceCall = false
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

    editingMessage?.let { targetMsg ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text("Edit Prompt & Resend", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = editingText,
                    onValueChange = { editingText = it },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = editingText
                        editingMessage = null
                        viewModel.editUserMessageAndResend(targetMsg.id, updated)
                    },
                    enabled = editingText.isNotBlank()
                ) { Text("Save & Resend") }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AntiGemComposerBar(
    pColors: PocketColors,
    inputText: String,
    onInputChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    isGenerating: Boolean,
    isEnhancingPrompt: Boolean,
    canSend: Boolean,
    onPlusClick: () -> Unit,
    onMicClick: () -> Unit,
    onEnhanceClick: () -> Unit,
    onVoiceCallClick: () -> Unit,
    onSendOrStop: () -> Unit
) {
    Surface(
        color = pColors.card,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, pColors.border),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 26.dp, max = 120.dp)
                    .padding(horizontal = 4.dp)
            ) {
                if (inputText.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = pColors.textSecondary,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    enabled = enabled,
                    textStyle = TextStyle(
                        color = pColors.onBackground,
                        fontSize = 15.sp,
                        lineHeight = 21.sp
                    ),
                    cursorBrush = SolidColor(pColors.primary),
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = onPlusClick,
                        color = pColors.fill,
                        shape = CircleShape,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Add, contentDescription = "Actions", tint = pColors.onBackground, modifier = Modifier.size(18.dp))
                        }
                    }

                    Surface(
                        onClick = onMicClick,
                        color = pColors.fill,
                        shape = CircleShape,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Mic, contentDescription = "Dictate", tint = pColors.onBackground, modifier = Modifier.size(17.dp))
                        }
                    }

                    if (inputText.isNotBlank()) {
                        Surface(
                            onClick = onEnhanceClick,
                            color = pColors.fill,
                            shape = CircleShape,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isEnhancingPrompt) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.AutoFixHigh, contentDescription = "Enhance Prompt", tint = pColors.accent, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // AntiGem Signature 4-Bar Voice Call Button
                    Surface(
                        onClick = onVoiceCallClick,
                        color = pColors.fill,
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            ClaudeWaveformIcon(color = pColors.onBackground)
                        }
                    }

                    // Send / Stop Circle Button
                    Surface(
                        onClick = onSendOrStop,
                        color = when {
                            isGenerating -> pColors.danger
                            canSend -> pColors.primary
                            else -> pColors.fill
                        },
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isGenerating) Icons.Default.Stop else Icons.Default.ArrowUpward,
                                contentDescription = if (isGenerating) "Stop" else "Send",
                                tint = if (isGenerating || canSend) Color.White else pColors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClaudeWaveformIcon(
    modifier: Modifier = Modifier,
    color: Color
) {
    Canvas(modifier = modifier.size(16.dp)) {
        val barWidth = 2.2.dp.toPx()
        val spacing = 1.8.dp.toPx()
        val heights = listOf(0.35f, 0.75f, 1.0f, 0.5f)
        val totalWidth = heights.size * barWidth + (heights.size - 1) * spacing
        val startX = (size.width - totalWidth) / 2f
        val centerY = size.height / 2f

        heights.forEachIndexed { index, fraction ->
            val barHeight = size.height * fraction
            val x = startX + index * (barWidth + spacing)
            val topY = centerY - barHeight / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, topY),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
private fun HandsFreeVoiceCallDialog(
    pColors: PocketColors,
    modelTitle: String,
    isGenerating: Boolean,
    isSpeaking: Boolean,
    lastUserMessage: String?,
    lastAssistantMessage: String?,
    onTapSpeak: () -> Unit,
    onStopAudio: () -> Unit,
    onHangUp: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Dialog(
        onDismissRequest = onHangUp,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = pColors.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Voice Call • $modelTitle",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = pColors.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when {
                            isGenerating -> "Thinking…"
                            isSpeaking -> "Speaking…"
                            else -> "Tap microphone to speak"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = pColors.primary
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(160.dp)
                            .scale(if (isGenerating || isSpeaking) pulse else 1f)
                            .clip(CircleShape)
                            .background(pColors.primary.copy(alpha = 0.18f))
                            .border(2.dp, pColors.primary, CircleShape)
                            .clickable {
                                if (isGenerating || isSpeaking) onStopAudio() else onTapSpeak()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isGenerating || isSpeaking) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = "Voice",
                            tint = pColors.primary,
                            modifier = Modifier.size(54.dp)
                        )
                    }

                    Spacer(Modifier.height(24.dp))
                    if (!lastUserMessage.isNullOrBlank()) {
                        Text(
                            text = "You: $lastUserMessage",
                            style = MaterialTheme.typography.bodySmall,
                            color = pColors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (!lastAssistantMessage.isNullOrBlank()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = pColors.card),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = lastAssistantMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = pColors.onBackground,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = onTapSpeak, enabled = !isGenerating) {
                        Icon(Icons.Default.Mic, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Speak")
                    }
                    Button(
                        onClick = onHangUp,
                        colors = ButtonDefaults.buttonColors(containerColor = pColors.danger)
                    ) {
                        Icon(Icons.Default.CallEnd, null)
                        Spacer(Modifier.width(6.dp))
                        Text("End Call")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelPickerSheet(
    pColors: PocketColors,
    settings: AppSettings,
    activeLocalModel: LocalModelEntity?,
    localModels: List<LocalModelEntity>,
    geminiModels: List<GeminiModelInfo>,
    codexModels: List<RemoteModelOption>,
    claudeModels: List<RemoteModelOption>,
    openCodeModels: List<RemoteModelOption>,
    onDismiss: () -> Unit,
    onSwitchProvider: (AiProvider) -> Unit,
    onSelectLocal: (LocalModelEntity) -> Unit,
    onSelectGemini: (String) -> Unit,
    onSelectCodex: (String) -> Unit,
    onSelectClaude: (String) -> Unit,
    onSelectOpenCode: (String) -> Unit,
    onSelectCustom: (String, String) -> Unit,
    onRefreshGemini: () -> Unit,
    onRefreshCustom: (String) -> Unit,
    onRefreshCodex: () -> Unit,
    onRefreshClaude: () -> Unit,
    onRefreshOpenCode: () -> Unit,
    onGoToModels: () -> Unit,
    onGoToSettings: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var onlyProvider by remember { mutableStateOf<AiProvider?>(null) }

    val pickerModels = buildList {
        add(
            AvailableModel(
                provider = AiProvider.ANTIGRAVITY,
                providerKey = "agy",
                modelId = settings.agyModel.ifBlank { "gemini-2.5-pro" },
                title = settings.agyModel.ifBlank { "AntiGravity" },
                subtitle = "Google account · harness bridge",
                active = settings.activeProvider == AiProvider.ANTIGRAVITY
            ) {
                onSwitchProvider(AiProvider.ANTIGRAVITY)
                onDismiss()
            }
        )

        val geminiList = if (geminiModels.isNotEmpty()) {
            geminiModels.map { it.id to it.displayName }
        } else if (settings.activeGeminiModel.isNotBlank()) {
            listOf(settings.activeGeminiModel to settings.activeGeminiModel)
        } else emptyList()
        geminiList.forEach { (id, name) ->
            add(
                AvailableModel(
                    provider = AiProvider.GEMINI,
                    providerKey = "gemini",
                    modelId = id,
                    title = name,
                    subtitle = "Google AI Studio",
                    active = settings.activeProvider == AiProvider.GEMINI && settings.activeGeminiModel == id
                ) {
                    onSelectGemini(id)
                    onDismiss()
                }
            )
        }

        val codexList = codexModels.ifEmpty {
            settings.codexModel.takeIf { it.isNotBlank() }
                ?.let { listOf(RemoteModelOption(it, it)) } ?: emptyList()
        }
        codexList.forEach { m ->
            add(
                AvailableModel(
                    provider = AiProvider.CODEX,
                    providerKey = "codex",
                    modelId = m.id,
                    title = m.displayName.ifBlank { m.id },
                    subtitle = "OpenAI-compatible · ${settings.codexBaseUrl}",
                    active = settings.activeProvider == AiProvider.CODEX && settings.codexModel == m.id
                ) {
                    onSelectCodex(m.id)
                    onDismiss()
                }
            )
        }

        val claudeList = claudeModels.ifEmpty {
            settings.claudeModel.takeIf { it.isNotBlank() }
                ?.let { listOf(RemoteModelOption(it, it)) } ?: emptyList()
        }
        claudeList.forEach { m ->
            add(
                AvailableModel(
                    provider = AiProvider.CLAUDE,
                    providerKey = "claude",
                    modelId = m.id,
                    title = m.displayName.ifBlank { m.id },
                    subtitle = "Anthropic Messages API",
                    active = settings.activeProvider == AiProvider.CLAUDE && settings.claudeModel == m.id
                ) {
                    onSelectClaude(m.id)
                    onDismiss()
                }
            )
        }

        val openList = openCodeModels.ifEmpty {
            settings.openCodeModel.takeIf { it.isNotBlank() }
                ?.let { listOf(RemoteModelOption(it, it)) } ?: emptyList()
        }
        openList.forEach { m ->
            add(
                AvailableModel(
                    provider = AiProvider.OPENCODE,
                    providerKey = "opencode",
                    modelId = m.id,
                    title = m.displayName.ifBlank { m.id },
                    subtitle = "OpenCode / DeepSeek endpoint",
                    active = settings.activeProvider == AiProvider.OPENCODE && settings.openCodeModel == m.id
                ) {
                    onSelectOpenCode(m.id)
                    onDismiss()
                }
            )
        }

        settings.customProviders.forEach { cp ->
            val list = if (cp.models.isNotEmpty()) {
                cp.models
            } else if (cp.id == settings.activeCustomProviderId && settings.activeCustomModel.isNotBlank()) {
                listOf(RemoteModelOption(settings.activeCustomModel, settings.activeCustomModel))
            } else emptyList()
            list.forEach { m ->
                add(
                    AvailableModel(
                        provider = AiProvider.CUSTOM,
                        providerKey = cp.id,
                        modelId = m.id,
                        title = m.displayName.ifBlank { m.id },
                        subtitle = "${cp.name} · ${cp.baseUrl}",
                        active = settings.activeProvider == AiProvider.CUSTOM &&
                            settings.activeCustomProviderId == cp.id &&
                            settings.activeCustomModel == m.id
                    ) {
                        onSelectCustom(cp.id, m.id)
                        onDismiss()
                    }
                )
            }
        }

        localModels.forEach { model ->
            add(
                AvailableModel(
                    provider = AiProvider.LOCAL,
                    providerKey = "local",
                    modelId = model.modelId,
                    title = model.displayName,
                    subtitle = "${model.quantization} · on-device GGUF",
                    active = settings.activeProvider == AiProvider.LOCAL && activeLocalModel?.modelId == model.modelId
                ) {
                    onSelectLocal(model)
                    onDismiss()
                }
            )
        }
    }

    val filtered = pickerModels.filter { m ->
        val byProvider = onlyProvider == null || m.provider == onlyProvider
        val byQuery = query.isBlank() ||
            m.title.contains(query, ignoreCase = true) ||
            m.modelId.contains(query, ignoreCase = true) ||
            m.subtitle.contains(query, ignoreCase = true)
        byProvider && byQuery
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pColors.card) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Models & Engines",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Every model from every connected provider, in one place. Pick one to chat.",
                style = MaterialTheme.typography.bodySmall,
                color = pColors.textSecondary
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search all models…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = onlyProvider == null,
                        onClick = { onlyProvider = null },
                        label = { Text("All (${pickerModels.size})") }
                    )
                }
                items(AiProvider.entries) { provider ->
                    val count = pickerModels.count { it.provider == provider }
                    if (count > 0) {
                        FilterChip(
                            selected = onlyProvider == provider,
                            onClick = { onlyProvider = if (onlyProvider == provider) null else provider },
                            label = { Text("${provider.badge} ($count)") }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (localModels.isEmpty()) {
                    item(key = "download_local") {
                        OutlinedButton(onClick = onGoToModels, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Download or import an offline GGUF model")
                        }
                    }
                }
                if (settings.geminiApiKeys.isNotEmpty() && geminiModels.isEmpty()) {
                    item(key = "fetch_gemini") {
                        OutlinedButton(onClick = onRefreshGemini, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Load every Gemini model from your API key")
                        }
                    }
                }
                settings.customProviders.filter { it.models.isEmpty() && it.baseUrl.isNotBlank() }.forEach { cp ->
                    item(key = "fetch_custom_${cp.id}") {
                        OutlinedButton(onClick = { onRefreshCustom(cp.id) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Load models from ${cp.name}")
                        }
                    }
                }
                if (settings.customProviders.isEmpty()) {
                    item(key = "add_custom") {
                        OutlinedButton(onClick = onGoToSettings, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Add a custom provider (OpenRouter, Groq, Ollama…)")
                        }
                    }
                }

                AiProvider.entries.forEach { provider ->
                    val group = filtered.filter { it.provider == provider }
                    if (group.isEmpty()) return@forEach
                    item(key = "header_${provider.name}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (provider) {
                                    AiProvider.LOCAL -> "Offline GGUF"
                                    AiProvider.CUSTOM -> "Custom Providers"
                                    else -> provider.displayName
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = when (provider) {
                                    AiProvider.LOCAL -> pColors.success
                                    AiProvider.GEMINI -> pColors.info
                                    AiProvider.CUSTOM -> pColors.accentAlt
                                    else -> pColors.textSecondary
                                },
                                modifier = Modifier.weight(1f)
                            )
                            when (provider) {
                                AiProvider.GEMINI -> TextButton(onClick = onRefreshGemini) { Text("Refresh") }
                                AiProvider.CODEX -> TextButton(onClick = onRefreshCodex) { Text("Refresh") }
                                AiProvider.CLAUDE -> TextButton(onClick = onRefreshClaude) { Text("Refresh") }
                                AiProvider.OPENCODE -> TextButton(onClick = onRefreshOpenCode) { Text("Refresh") }
                                AiProvider.CUSTOM -> {
                                    TextButton(onClick = {
                                        group.map { it.providerKey }.distinct().forEach(onRefreshCustom)
                                    }) { Text("Refresh") }
                                }
                                else -> {}
                            }
                        }
                    }
                    items(group, key = { "${provider.name}_${it.providerKey}_${it.modelId}" }) { entry ->
                        Card(
                            onClick = entry.onPick,
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (entry.active) {
                                    pColors.primary.copy(alpha = 0.16f)
                                } else Color.Transparent
                            ),
                            border = BorderStroke(1.dp, if (entry.active) pColors.primary else pColors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(pColors, RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = pColors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (entry.active) {
                                    Icon(Icons.Default.CheckCircle, "Active", tint = pColors.primary)
                                }
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "empty_models") {
                        Text(
                            text = "No models match. Add a provider in Settings → Providers, or clear the search.",
                            style = MaterialTheme.typography.bodySmall,
                            color = pColors.textSecondary,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

private data class AvailableModel(
    val provider: AiProvider,
    val providerKey: String,
    val modelId: String,
    val title: String,
    val subtitle: String,
    val active: Boolean,
    val onPick: () -> Unit
)

@Composable
private fun EmptyChatView(
    modifier: Modifier = Modifier,
    activeProvider: AiProvider,
    isModelReady: Boolean,
    activeModel: LocalModelEntity?,
    activeCloudModelName: String,
    localModelsCount: Int,
    isLoadingModel: Boolean,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onPickPrompt: (String) -> Unit
) {
    val pColors = LocalPocketColors.current
    val isCloud = activeProvider != AiProvider.LOCAL && isModelReady
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            color = pColors.primary.copy(alpha = 0.14f),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.size(68.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = when {
                        isCloud -> Icons.Default.Cloud
                        activeModel != null -> Icons.Default.WifiOff
                        else -> Icons.Default.AutoAwesome
                    },
                    contentDescription = null,
                    tint = pColors.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = when {
                isCloud -> "${activeProvider.displayName} Ready"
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
                isCloud -> "Connected to ${activeCloudModelName.ifBlank { activeProvider.displayName }}. Switch back to Local Offline anytime!"
                activeModel != null -> "Running ${activeModel.displayName} locally on your phone. Zero internet or API fees required."
                localModelsCount > 0 -> "You have $localModelsCount offline model(s). Select one or connect Cloud Harnesses."
                else -> "Download or import a Hugging Face GGUF model to run 100% offline, or plug in Gemini, Codex, Claude, DeepSeek or any custom provider."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = pColors.textSecondary
        )
        Spacer(Modifier.height(20.dp))

        if (isLoadingModel) {
            CircularProgressIndicator()
        } else if (!isModelReady) {
            if (activeProvider == AiProvider.LOCAL) {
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
            }
            OutlinedButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Key, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (activeProvider == AiProvider.LOCAL) "Configure Gemini / Codex / Claude / Custom"
                    else "Sign in / Configure ${activeProvider.displayName}"
                )
            }
        } else {
            val suggestions = if (activeProvider == AiProvider.GEMINI && activeCloudModelName.contains("image", true)) {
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
    fontScale: Float,
    isStreaming: Boolean,
    isSpeaking: Boolean,
    canRegenerate: Boolean,
    canForkOrEdit: Boolean,
    onToggleSpeak: () -> Unit,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
    onEditUserMessage: () -> Unit,
    onForkFromHere: () -> Unit,
    onSaveImage: (String) -> Unit
) {
    val pColors = LocalPocketColors.current
    val isUser = message.role == "user"
    val bubbleClipboard = LocalClipboardManager.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isUser) pColors.userBubble else pColors.card,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            border = if (isUser) null else BorderStroke(1.dp, pColors.border),
            modifier = Modifier.widthIn(max = 336.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (!isUser && !message.modelName.isNullOrBlank()) {
                    Text(
                        text = message.modelName,
                        style = MaterialTheme.typography.labelSmall,
                        color = pColors.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                }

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
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { onSaveImage(imgPath) }) {
                                    Icon(Icons.Default.SaveAlt, null, modifier = Modifier.size(16.dp))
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
                        fontSize = (15f * fontScale).sp,
                        lineHeight = (21f * fontScale).sp,
                        color = pColors.onBackground
                    )
                    if (canForkOrEdit) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit and resend",
                                tint = pColors.textSecondary,
                                modifier = Modifier.size(14.dp).clickable { onEditUserMessage() }
                            )
                            Icon(
                                imageVector = Icons.Default.CallSplit,
                                contentDescription = "Fork from here",
                                tint = pColors.textSecondary,
                                modifier = Modifier.size(14.dp).clickable { onForkFromHere() }
                            )
                        }
                    }
                } else {
                    FormattedAssistantMessage(
                        text = displayContent,
                        fontScale = fontScale,
                        pColors = pColors,
                        onCopyCode = { code -> bubbleClipboard.setText(AnnotatedString(code)) }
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
                                color = pColors.success
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Icon(
                            imageVector = if (isSpeaking) Icons.Default.StopCircle else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isSpeaking) "Stop" else "Listen",
                            tint = if (isSpeaking) pColors.primary else pColors.textSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onToggleSpeak() }
                        )
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy",
                            tint = pColors.textSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onCopy() }
                        )
                        if (canRegenerate) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Regenerate",
                                tint = pColors.textSecondary,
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
                FileInputStream(file).use { input -> input.copyTo(out) }
            }
            true
        }.getOrDefault(false)
    }

private sealed interface MessageSegment {
    data class TextBlock(val text: String) : MessageSegment
    data class ThinkBlock(val text: String) : MessageSegment
    data class ToolStep(val toolName: String, val output: String) : MessageSegment
    data class CodeBlock(val language: String, val code: String) : MessageSegment
}

private fun splitAssistantSegments(raw: String): List<MessageSegment> {
    val segments = mutableListOf<MessageSegment>()
    val thinkRegex = Regex("<think>([\\s\\S]*?)(</think>|$)")
    var cursor = 0
    for (match in thinkRegex.findAll(raw)) {
        if (match.range.first > cursor) {
            segments.addAll(splitCodeBlocks(raw.substring(cursor, match.range.first)))
        }
        val thinkContent = match.groupValues[1].trim()
        if (thinkContent.isNotEmpty()) {
            segments.add(MessageSegment.ThinkBlock(thinkContent))
        }
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
        segments.addAll(splitCodeBlocks(raw.substring(cursor)))
    }
    return segments.ifEmpty { listOf(MessageSegment.TextBlock(raw)) }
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
                val contentStr = codeBuf.toString().trimEnd()
                if (lang.startsWith("tool:", ignoreCase = true)) {
                    segments.add(MessageSegment.ToolStep(lang.substringAfter(':').trim(), contentStr))
                } else {
                    segments.add(MessageSegment.CodeBlock(lang, contentStr))
                }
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
        val cleaned = textBuf.toString().trim()
        if (cleaned.isNotEmpty()) segments.add(MessageSegment.TextBlock(cleaned))
    }
    return segments
}

@Composable
private fun buildInlineAnnotated(text: String, pColors: PocketColors): AnnotatedString {
    val codeBg = pColors.fill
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
                        withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) {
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

private fun highlightCodeSyntax(code: String, pColors: PocketColors): AnnotatedString {
    val keywords = setOf(
        "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "for", "while",
        "when", "import", "package", "def", "from", "async", "await", "try", "catch", "function",
        "const", "let", "true", "false", "null", "None", "private", "public", "override", "suspend"
    )
    return buildAnnotatedString {
        var i = 0
        while (i < code.length) {
            when {
                code.startsWith("//", i) || code[i] == '#' -> {
                    val end = code.indexOf('\n', i).let { if (it == -1) code.length else it }
                    withStyle(SpanStyle(color = pColors.syntaxComment)) {
                        append(code.substring(i, end))
                    }
                    i = end
                }
                code[i] == '"' || code[i] == '\'' -> {
                    val q = code[i]
                    var end = i + 1
                    while (end < code.length && code[end] != q && code[end] != '\n') {
                        if (code[end] == '\\' && end + 1 < code.length) end += 2 else end++
                    }
                    if (end < code.length && code[end] == q) end++
                    withStyle(SpanStyle(color = pColors.syntaxString)) {
                        append(code.substring(i, end))
                    }
                    i = end
                }
                code[i].isDigit() -> {
                    var end = i + 1
                    while (end < code.length && (code[end].isDigit() || code[end] == '.')) end++
                    withStyle(SpanStyle(color = pColors.syntaxNumber)) {
                        append(code.substring(i, end))
                    }
                    i = end
                }
                code[i].isLetter() || code[i] == '_' -> {
                    var end = i + 1
                    while (end < code.length && (code[end].isLetterOrDigit() || code[end] == '_')) end++
                    val word = code.substring(i, end)
                    val color = when {
                        keywords.contains(word) -> pColors.syntaxKeyword
                        end < code.length && code[end] == '(' -> pColors.syntaxFunction
                        else -> pColors.codeText
                    }
                    withStyle(SpanStyle(color = color)) {
                        append(word)
                    }
                    i = end
                }
                else -> {
                    withStyle(SpanStyle(color = pColors.codeText)) {
                        append(code[i])
                    }
                    i++
                }
            }
        }
    }
}

@Composable
private fun FormattedAssistantMessage(
    text: String,
    fontScale: Float,
    pColors: PocketColors,
    onCopyCode: (String) -> Unit
) {
    val segments = remember(text) { splitAssistantSegments(text) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        segments.forEach { segment ->
            when (segment) {
                is MessageSegment.ToolStep -> {
                    var expanded by remember { mutableStateOf(false) }
                    Surface(
                        color = pColors.thinkingBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, pColors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expanded = !expanded }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Terminal, null, tint = pColors.info, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Tool step • ${segment.toolName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pColors.info
                                    )
                                }
                                Icon(
                                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = "Toggle tool step",
                                    tint = pColors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            AnimatedVisibility(visible = expanded) {
                                Text(
                                    text = segment.output,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = (12f * fontScale).sp,
                                    color = pColors.textSecondary,
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .horizontalScroll(rememberScrollState())
                                )
                            }
                        }
                    }
                }
                is MessageSegment.ThinkBlock -> {
                    var expanded by remember { mutableStateOf(false) }
                    Surface(
                        color = pColors.thinkingBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, pColors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expanded = !expanded }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Psychology, null, tint = pColors.accentAlt, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Thought process",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pColors.accentAlt
                                    )
                                }
                                Icon(
                                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = "Toggle thoughts",
                                    tint = pColors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            AnimatedVisibility(visible = expanded) {
                                Text(
                                    text = segment.text,
                                    fontSize = (13f * fontScale).sp,
                                    color = pColors.textSecondary,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }
                }
                is MessageSegment.TextBlock -> {
                    Text(
                        text = buildInlineAnnotated(segment.text, pColors),
                        fontSize = (15f * fontScale).sp,
                        lineHeight = (21f * fontScale).sp,
                        color = pColors.onBackground
                    )
                }
                is MessageSegment.CodeBlock -> {
                    Surface(
                        color = pColors.codeBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, pColors.border),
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
                                    color = pColors.textSecondary
                                )
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy code",
                                    tint = pColors.textSecondary,
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable { onCopyCode(segment.code) }
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = remember(segment.code, pColors) { highlightCodeSyntax(segment.code, pColors) },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = (12.5f * fontScale).sp
                                ),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            }
        }
    }
}
