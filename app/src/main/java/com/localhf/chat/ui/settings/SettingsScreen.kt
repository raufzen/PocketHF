package com.localhf.chat.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Switch
import com.localhf.chat.BuildConfig
import com.localhf.chat.ui.update.UpdateUiState
import com.localhf.chat.ui.update.UpdateViewModel
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localhf.chat.data.model.HfModelUtils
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
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var tokenInput by remember(settings.hfToken) { mutableStateOf(settings.hfToken) }
    var showToken by remember { mutableStateOf(false) }
    var systemPromptInput by remember(settings.systemPrompt) { mutableStateOf(settings.systemPrompt) }

    LaunchedEffect(settings.hfToken) {
        if (tokenInput != settings.hfToken) tokenInput = settings.hfToken
    }
    LaunchedEffect(settings.systemPrompt) {
        if (systemPromptInput != settings.systemPrompt) systemPromptInput = settings.systemPrompt
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Settings & Engine", fontWeight = FontWeight.Bold) }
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
                            horizontalArrangement = Arrangement.SpaceBetween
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
                            text = "Offline Inference Parameters",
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
                            text = "Context Window (reload model to apply): ${settings.contextSize}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = settings.contextSize.toFloat(),
                            onValueChange = { viewModel.setContextSize(((it / 512f).roundToInt() * 512).coerceIn(1024, 8192)) },
                            valueRange = 1024f..8192f
                        )

                        val threadLabel = if (settings.threads == 0) "Auto" else "${settings.threads} threads"
                        Text(
                            text = "CPU Threads (reload model to apply): $threadLabel",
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
