package com.localhf.chat.ui.settings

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localhf.chat.BuildConfig
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.local.TtsEngine
import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.data.remote.GeminiCapability
import com.localhf.chat.ui.update.UpdateUiState
import com.localhf.chat.ui.update.UpdateViewModel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    updateViewModel: UpdateViewModel
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val nativeInfo by viewModel.nativeInfo.collectAsStateWithLifecycle()
    val updateUiState by updateViewModel.uiState.collectAsStateWithLifecycle()
    val geminiModels by viewModel.geminiModels.collectAsStateWithLifecycle()
    val geminiLoading by viewModel.geminiLoading.collectAsStateWithLifecycle()
    val geminiFeedback by viewModel.geminiFeedback.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var tokenInput by remember(settings.hfToken) { mutableStateOf(settings.hfToken) }
    var showToken by remember { mutableStateOf(false) }
    var systemPromptInput by remember(settings.systemPrompt) { mutableStateOf(settings.systemPrompt) }

    var newGeminiKeyInput by remember { mutableStateOf("") }
    var showGeminiGuide by remember { mutableStateOf(false) }
    var showAllGeminiModels by remember { mutableStateOf(false) }
    var geminiFilterQuery by remember { mutableStateOf("") }
    var geminiCatFilter by remember { mutableStateOf<GeminiCapability?>(null) }

    var elevenLabsKeyInput by remember(settings.elevenLabsApiKey) { mutableStateOf(settings.elevenLabsApiKey) }
    var elevenLabsVoiceInput by remember(settings.elevenLabsVoiceId) { mutableStateOf(settings.elevenLabsVoiceId) }
    var showElevenKey by remember { mutableStateOf(false) }

    LaunchedEffect(settings.hfToken) {
        if (tokenInput != settings.hfToken) tokenInput = settings.hfToken
    }
    LaunchedEffect(settings.systemPrompt) {
        if (systemPromptInput != settings.systemPrompt) systemPromptInput = settings.systemPrompt
    }
    LaunchedEffect(geminiFeedback) {
        geminiFeedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearGeminiFeedback()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Settings & Providers", fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // App Updates Card
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "App Updates",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Installed version: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-check on startup", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Notify when a new GitHub Release is published",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = settings.autoCheckUpdates,
                                onCheckedChange = { viewModel.setAutoCheckUpdates(it) }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { updateViewModel.checkForUpdates(silentIfUpToDate = false) },
                            enabled = updateUiState !is UpdateUiState.Checking && updateUiState !is UpdateUiState.Downloading
                        ) {
                            Text(
                                if (updateUiState is UpdateUiState.Checking) "Checking GitHub…"
                                else "Check for Updates"
                            )
                        }
                    }
                }
            }

            // Google Gemini (AI Studio) Multi-Key Card
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Google AI Studio (Gemini)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { showGeminiGuide = !showGeminiGuide }) {
                                Text(if (showGeminiGuide) "Hide Guide" else "How to get key")
                                Icon(
                                    if (showGeminiGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = "Add free Google AI Studio API key(s) for Text, Thinking, Nano Banana Image Generation, and Gemini TTS Voice. Multiple keys auto-rotate when one hits its rate limit!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (showGeminiGuide) {
                            Spacer(Modifier.height(8.dp))
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Steps to get a free Gemini API Key:",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "1. Open https://aistudio.google.com/apikey in Chrome\n" +
                                            "2. Sign in with Google and tap 'Create API key'\n" +
                                            "3. Copy the key and paste it below\n" +
                                            "4. If one key hits its free quota/limit, add a 2nd key here—PocketHF automatically rotates keys while keeping your chat history!",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newGeminiKeyInput,
                                onValueChange = { newGeminiKeyInput = it },
                                modifier = Modifier.weight(1f),
                                label = { Text("Paste Gemini API key") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation()
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    viewModel.addGeminiKeyAndFetchModels(newGeminiKeyInput)
                                    newGeminiKeyInput = ""
                                },
                                enabled = newGeminiKeyInput.isNotBlank() && !geminiLoading
                            ) {
                                if (geminiLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Add, contentDescription = "Add Key")
                                }
                            }
                        }

                        if (settings.geminiApiKeys.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Saved API Keys (${settings.geminiApiKeys.size}):",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            settings.geminiApiKeys.forEachIndexed { idx, key ->
                                val masked = if (key.length > 10) "${key.take(6)}••••${key.takeLast(4)}" else "••••"
                                val isActive = idx == settings.activeGeminiKeyIndex
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    FilterChip(
                                        selected = isActive,
                                        onClick = { viewModel.selectGeminiKey(idx) },
                                        leadingIcon = if (isActive) {
                                            { Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        label = { Text("Key #${idx + 1} ($masked)") }
                                    )
                                    IconButton(onClick = { viewModel.removeGeminiKey(idx) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete key")
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Active: ${settings.activeGeminiModel.ifBlank { "None selected" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { viewModel.refreshGeminiModels() },
                                    enabled = !geminiLoading
                                ) {
                                    Text("Load Models")
                                }
                            }

                            if (geminiModels.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Available Gemini Models (${geminiModels.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TextButton(onClick = { showAllGeminiModels = !showAllGeminiModels }) {
                                        Text(if (showAllGeminiModels) "Collapse" else "Show All (${geminiModels.size})")
                                    }
                                }

                                if (showAllGeminiModels) {
                                    OutlinedTextField(
                                        value = geminiFilterQuery,
                                        onValueChange = { geminiFilterQuery = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("Search models (e.g. image, tts, flash)…") },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item {
                                        FilterChip(
                                            selected = geminiCatFilter == null,
                                            onClick = { geminiCatFilter = null },
                                            label = { Text("All (${geminiModels.size})") }
                                        )
                                    }
                                    items(GeminiCapability.entries) { cap ->
                                        val count = geminiModels.count { it.capability == cap }
                                        if (count > 0) {
                                            FilterChip(
                                                selected = geminiCatFilter == cap,
                                                onClick = {
                                                    geminiCatFilter = if (geminiCatFilter == cap) null else cap
                                                    showAllGeminiModels = true
                                                },
                                                label = { Text("${cap.badge} ($count)") }
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))

                                val filteredModels = geminiModels.filter { m ->
                                    val catOk = geminiCatFilter == null || m.capability == geminiCatFilter
                                    val qOk = geminiFilterQuery.isBlank() ||
                                        m.displayName.contains(geminiFilterQuery, true) ||
                                        m.id.contains(geminiFilterQuery, true)
                                    catOk && qOk
                                }
                                val toRender = if (showAllGeminiModels) filteredModels else filteredModels.take(8)
                                toRender.forEach { model ->
                                    FilterChip(
                                        selected = settings.activeGeminiModel == model.id,
                                        onClick = { viewModel.selectGeminiModel(model.id) },
                                        label = { Text("[${model.capability.badge}] ${model.displayName} (${model.id})") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Voice & Text-to-Speech Card
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Voice & Text-to-Speech (TTS)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Uses your phone's built-in Offline Android TTS by default. If you add a Gemini API key with TTS models (or ElevenLabs), cloud voices load automatically from your key.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-read AI replies aloud", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Or tap the speaker icon on any message",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = settings.autoSpeakReplies,
                                onCheckedChange = { viewModel.setAutoSpeakReplies(it) }
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("Preferred Voice Engine:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(TtsEngine.entries) { eng ->
                                FilterChip(
                                    selected = settings.ttsEngine == eng,
                                    onClick = { viewModel.setTtsEngine(eng) },
                                    label = { Text(eng.label) }
                                )
                            }
                        }

                        val loadedTtsModels = geminiModels.filter { it.capability == GeminiCapability.TTS }
                        if (loadedTtsModels.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text("Gemini TTS Model (from your API key):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(loadedTtsModels) { ttsModel ->
                                    FilterChip(
                                        selected = settings.geminiTtsModel == ttsModel.id,
                                        onClick = { viewModel.setGeminiTtsConfig(ttsModel.id, settings.geminiTtsVoice) },
                                        label = { Text(ttsModel.displayName) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Gemini TTS Voice:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(AppSettings.GEMINI_VOICES) { voice ->
                                    FilterChip(
                                        selected = settings.geminiTtsVoice == voice,
                                        onClick = { viewModel.setGeminiTtsConfig(settings.geminiTtsModel, voice) },
                                        label = { Text(voice) }
                                    )
                                }
                            }
                        } else {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "No Gemini TTS model loaded — currently using your phone's Offline Android TTS (unless ElevenLabs is configured).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = elevenLabsKeyInput,
                            onValueChange = { elevenLabsKeyInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("ElevenLabs API Key (Optional)") },
                            singleLine = true,
                            visualTransformation = if (showElevenKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showElevenKey = !showElevenKey }) {
                                    Icon(
                                        if (showElevenKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle visibility"
                                    )
                                }
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = elevenLabsVoiceInput,
                            onValueChange = { elevenLabsVoiceInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("ElevenLabs Voice ID") },
                            singleLine = true
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                viewModel.saveElevenLabsConfig(elevenLabsKeyInput, elevenLabsVoiceInput)
                                scope.launch { snackbarHostState.showSnackbar("Voice settings saved") }
                            }
                        ) {
                            Text("Save ElevenLabs Settings")
                        }
                    }
                }
            }

            // Hugging Face Token Card
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Hugging Face Token (Optional)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Public models (Qwen, SmolLM2, bartowski GGUFs) download free without a token. Add a read token only for gated/private repos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("hf_...") },
                            singleLine = true,
                            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showToken = !showToken }) {
                                    Icon(
                                        if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle visibility"
                                    )
                                }
                            }
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    viewModel.saveHfToken(tokenInput)
                                    scope.launch { snackbarHostState.showSnackbar("Hugging Face token saved") }
                                }
                            ) {
                                Text("Save Token")
                            }
                            if (settings.hfToken.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        tokenInput = ""
                                        viewModel.saveHfToken("")
                                        scope.launch { snackbarHostState.showSnackbar("Token cleared") }
                                    }
                                ) {
                                    Text("Clear")
                                }
                            }
                        }
                    }
                }
            }

            // System Prompt Card
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "System Prompt",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = systemPromptInput,
                            onValueChange = { systemPromptInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3,
                            maxLines = 6
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    viewModel.saveSystemPrompt(systemPromptInput)
                                    scope.launch { snackbarHostState.showSnackbar("System prompt saved") }
                                }
                            ) {
                                Text("Save")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.resetSystemPrompt()
                                    scope.launch { snackbarHostState.showSnackbar("Reset to default prompt") }
                                }
                            ) {
                                Text("Reset Default")
                            }
                        }
                    }
                }
            }

            // Sampling & Performance Sliders
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Inference Parameters",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(12.dp))

                        Text(
                            text = "Temperature: ${String.format(Locale.US, "%.2f", settings.temperature)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = settings.temperature,
                            onValueChange = { viewModel.setTemperature(it) },
                            valueRange = 0f..1.5f
                        )

                        Text(
                            text = "Top-P: ${String.format(Locale.US, "%.2f", settings.topP)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = settings.topP,
                            onValueChange = { viewModel.setTopP(it) },
                            valueRange = 0.1f..1.0f
                        )

                        Text(
                            text = "Max Response Tokens: ${settings.maxTokens}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = settings.maxTokens.toFloat(),
                            onValueChange = { viewModel.setMaxTokens(((it / 64f).roundToInt() * 64).coerceIn(64, 2048)) },
                            valueRange = 128f..2048f
                        )

                        Text(
                            text = "Context Window (local model reload): ${settings.contextSize}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = settings.contextSize.toFloat(),
                            onValueChange = { viewModel.setContextSize(((it / 512f).roundToInt() * 512).coerceIn(1024, 8192)) },
                            valueRange = 1024f..8192f
                        )

                        val threadLabel = if (settings.threads == 0) "Auto" else "${settings.threads} threads"
                        Text(
                            text = "CPU Threads (local model reload): $threadLabel",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = settings.threads.toFloat(),
                            onValueChange = { viewModel.setThreads(it.roundToInt()) },
                            valueRange = 0f..8f,
                            steps = 7
                        )
                    }
                }
            }

            // Device diagnostics
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Device & Engine Diagnostics",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Total RAM: ${HfModelUtils.formatBytes(viewModel.totalRamBytes)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Free Storage: ${HfModelUtils.formatBytes(viewModel.freeStorageBytes)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Supported ABIs: ${viewModel.supportedAbis}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "llama.cpp: $nativeInfo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
