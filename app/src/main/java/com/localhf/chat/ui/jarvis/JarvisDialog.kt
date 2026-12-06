package com.localhf.chat.ui.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.localhf.chat.data.local.AiProvider
import com.localhf.chat.ui.theme.LocalPocketColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JarvisDialog(
    activeProviderLabel: String,
    isGenerating: Boolean,
    isSpeaking: Boolean,
    latestAssistantReply: String,
    autoListenDefault: Boolean,
    onSendVoicePrompt: (String) -> Unit,
    onSwitchProvider: (AiProvider) -> Unit,
    onSpeakLatest: () -> Unit,
    onStopAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalPocketColors.current
    val context = LocalContext.current
    var isListening by remember { mutableStateOf(false) }
    var continuousLoop by remember { mutableStateOf(autoListenDefault) }
    var heardText by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("Tap Mic or pick a Jarvis Quick Action") }

    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val fallbackSpeechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotBlank()) {
                heardText = spoken
                statusText = "Sending to Jarvis…"
                onSendVoicePrompt(spoken)
            }
        }
    }

    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else {
            null
        }
    }

    fun startInlineListening() {
        if (speechRecognizer == null) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Jarvis…")
            }
            fallbackSpeechLauncher.launch(intent)
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        isListening = true
        statusText = "Listening…"
        speechRecognizer.startListening(intent)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPerm = granted
        if (granted) startInlineListening()
        else statusText = "Microphone permission required for hands-free voice."
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                statusText = "Listening…"
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
            }
            override fun onError(error: Int) {
                isListening = false
                statusText = "Tap Speak to talk to Jarvis"
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                if (spoken.isNotBlank()) {
                    heardText = spoken
                    statusText = "Thinking…"
                    onSendVoicePrompt(spoken)
                } else {
                    statusText = "Didn't catch that — try again"
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotBlank()) heardText = partial
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose {
            runCatching { speechRecognizer?.destroy() }
        }
    }

    var wasGenerating by remember { mutableStateOf(false) }
    LaunchedEffect(isGenerating) {
        if (wasGenerating && !isGenerating && latestAssistantReply.isNotBlank()) {
            onSpeakLatest()
        }
        wasGenerating = isGenerating
    }

    var wasSpeaking by remember { mutableStateOf(false) }
    LaunchedEffect(isSpeaking, isGenerating, continuousLoop) {
        if (wasSpeaking && !isSpeaking && !isGenerating && continuousLoop && hasAudioPerm) {
            delay(500)
            if (!isListening) startInlineListening()
        }
        wasSpeaking = isSpeaking
    }

    val pulseTransition = rememberInfiniteTransition(label = "jarvis_ring")
    val ringScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "jarvis_ring_scale"
    )

    Dialog(onDismissRequest = {
        onStopAll()
        onDismiss()
    }) {
        Surface(
            color = c.surface,
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, c.border, RoundedCornerShape(28.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("JARVIS", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = c.accent)
                        Text(activeProviderLabel, style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Hands-free", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        Switch(checked = continuousLoop, onCheckedChange = { continuousLoop = it })
                    }
                }

                // Animated Voice Ring
                val activeNow = isListening || isGenerating || isSpeaking
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .scale(if (activeNow) ringScale else 1f)
                        .clip(CircleShape)
                        .background(
                            when {
                                isListening -> c.danger.copy(alpha = 0.16f)
                                isSpeaking -> c.accent.copy(alpha = 0.22f)
                                isGenerating -> c.warning.copy(alpha = 0.18f)
                                else -> c.surfaceVariant
                            }
                        )
                        .border(
                            width = 2.dp,
                            color = when {
                                isListening -> c.danger
                                isSpeaking -> c.accent
                                isGenerating -> c.warning
                                else -> c.border
                            },
                            shape = CircleShape
                        )
                        .clickable {
                            if (isListening) {
                                speechRecognizer?.stopListening()
                                isListening = false
                            } else if (hasAudioPerm) {
                                onStopAll()
                                startInlineListening()
                            } else {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Outlined.Mic else Icons.Outlined.GraphicEq,
                        contentDescription = "Jarvis Voice Orb",
                        tint = if (isListening) c.danger else c.accent,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Text(
                    text = when {
                        isListening -> "Listening… Speak now"
                        isGenerating -> "Jarvis is thinking…"
                        isSpeaking -> "Speaking reply…"
                        else -> statusText
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary
                )

                if (heardText.isNotBlank()) {
                    Surface(
                        color = c.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "\"$heardText\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(10.dp),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (latestAssistantReply.isNotBlank()) {
                    Surface(
                        color = c.background,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, c.border, RoundedCornerShape(14.dp))
                    ) {
                        Text(
                            latestAssistantReply.take(260),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textPrimary,
                            modifier = Modifier.padding(12.dp),
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Jarvis Quick Skills & Engine Switch
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AssistChip(
                        onClick = { onSendVoicePrompt("List the files inside my workspace and give a brief summary.") },
                        label = { Text("Workspace brief", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null, modifier = Modifier.size(14.dp)) }
                    )
                    AssistChip(
                        onClick = { onSendVoicePrompt("Summarize my recent saved memories and notes.") },
                        label = { Text("Memory & Notes", style = MaterialTheme.typography.labelSmall) }
                    )
                    AssistChip(
                        onClick = { onSwitchProvider(AiProvider.LOCAL) },
                        label = { Text("Use Local", style = MaterialTheme.typography.labelSmall) }
                    )
                    AssistChip(
                        onClick = { onSwitchProvider(AiProvider.GEMINI) },
                        label = { Text("Use Gemini", style = MaterialTheme.typography.labelSmall) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (isListening) {
                                speechRecognizer?.stopListening()
                                isListening = false
                            } else if (hasAudioPerm) {
                                onStopAll()
                                startInlineListening()
                            } else {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(if (isListening) Icons.Outlined.Stop else Icons.Outlined.Mic, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isListening) "Stop Mic" else "Speak")
                    }

                    OutlinedButton(
                        onClick = {
                            speechRecognizer?.cancel()
                            onStopAll()
                            onDismiss()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.danger)
                    ) {
                        Icon(Icons.Outlined.CallEnd, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Exit")
                    }
                }
            }
        }
    }
}
