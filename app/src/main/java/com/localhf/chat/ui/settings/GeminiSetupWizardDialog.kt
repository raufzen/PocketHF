package com.localhf.chat.ui.settings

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.data.remote.GeminiCapability
import com.localhf.chat.data.remote.GeminiModelInfo
import com.localhf.chat.ui.theme.LocalPocketColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeminiSetupWizardDialog(
    models: List<GeminiModelInfo>,
    initialTextModel: String,
    initialImageModel: String,
    initialTtsModel: String,
    initialTtsVoice: String,
    onDismiss: () -> Unit,
    onComplete: (
        textModel: String,
        imageModel: String,
        ttsModel: String,
        ttsVoice: String,
        activateGeminiNow: Boolean
    ) -> Unit
) {
    val c = LocalPocketColors.current
    val textModels = remember(models) {
        models.filter { it.capability == GeminiCapability.TEXT || it.capability == GeminiCapability.THINKING }
            .ifEmpty { models }
    }
    val imageModels = remember(models) {
        models.filter { it.capability == GeminiCapability.IMAGE }
    }
    val ttsModels = remember(models) {
        models.filter { it.capability == GeminiCapability.TTS }
    }

    var step by remember { mutableIntStateOf(0) } // 0 = Text, 1 = Image, 2 = Voice
    var selectedText by remember(initialTextModel, textModels) {
        mutableStateOf(initialTextModel.ifBlank { textModels.firstOrNull()?.id.orEmpty() })
    }
    var selectedImage by remember(initialImageModel, imageModels) {
        mutableStateOf(initialImageModel.ifBlank { imageModels.firstOrNull()?.id.orEmpty() })
    }
    var selectedTts by remember(initialTtsModel, ttsModels) {
        mutableStateOf(initialTtsModel.ifBlank { ttsModels.firstOrNull()?.id.orEmpty() })
    }
    var selectedVoice by remember(initialTtsVoice) {
        mutableStateOf(initialTtsVoice.ifBlank { AppSettings.DEFAULT_GEMINI_TTS_VOICE })
    }
    var activateNow by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Gemini Setup Wizard",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WizardStepPill(1, "Text", Icons.Outlined.AutoAwesome, step == 0, step > 0, Modifier.weight(1f)) { step = 0 }
                    WizardStepPill(2, "Image", Icons.Outlined.Image, step == 1, step > 1, Modifier.weight(1f)) { step = 1 }
                    WizardStepPill(3, "Voice", Icons.Outlined.RecordVoiceOver, step == 2, false, Modifier.weight(1f)) { step = 2 }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (step) {
                    0 -> {
                        Text(
                            "Step 1 of 3: Choose your default Gemini Text & Reasoning model.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                        WizardModelList(
                            items = textModels,
                            selectedId = selectedText,
                            emptyMessage = "No text models returned for this API key.",
                            onSelect = { selectedText = it }
                        )
                    }
                    1 -> {
                        Text(
                            "Step 2 of 3: Choose a Gemini / Imagen Image Generation model (optional).",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                        WizardModelList(
                            items = imageModels,
                            selectedId = selectedImage,
                            emptyMessage = "No dedicated image generation models found for this API key. You can skip this step.",
                            onSelect = { selectedImage = it },
                            allowNone = true
                        )
                    }
                    else -> {
                        Text(
                            "Step 3 of 3: Choose your Gemini TTS Voice model and speaker voice.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                        WizardModelList(
                            items = ttsModels,
                            selectedId = selectedTts,
                            emptyMessage = "No Gemini TTS models found — Offline Android TTS remains ready as fallback.",
                            onSelect = { selectedTts = it },
                            allowNone = true,
                            maxHeightDp = 150
                        )
                        Text(
                            "Gemini Speaker Voice",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppSettings.GEMINI_VOICES.forEach { voice ->
                                FilterChip(
                                    selected = selectedVoice == voice,
                                    onClick = { selectedVoice = voice },
                                    label = { Text(voice, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { activateNow = !activateNow }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = activateNow, onCheckedChange = { activateNow = it })
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text(
                                    "Switch active chat engine to Gemini now",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.textPrimary
                                )
                                Text(
                                    "Leave unchecked to stay on your Local Offline model",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textMuted
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (step < 2) {
                Button(onClick = { step++ }) {
                    Text("Next")
                }
            } else {
                Button(
                    onClick = {
                        onComplete(
                            selectedText,
                            selectedImage,
                            selectedTts,
                            selectedVoice,
                            activateNow
                        )
                    }
                ) {
                    Text("Save & Finish")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (step > 0) {
                    OutlinedButton(onClick = { step-- }) {
                        Text("Back")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}

@Composable
private fun WizardStepPill(
    number: Int,
    label: String,
    icon: ImageVector,
    active: Boolean,
    done: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = LocalPocketColors.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        color = when {
            active -> c.accent.copy(alpha = 0.16f)
            done -> c.surfaceVariant
            else -> c.background
        },
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (active || done) c.accent else c.border),
                contentAlignment = Alignment.Center
            ) {
                if (done) {
                    Icon(Icons.Outlined.Check, null, tint = c.onAccent, modifier = Modifier.size(12.dp))
                } else {
                    Text("$number", style = MaterialTheme.typography.labelSmall, color = c.onAccent)
                }
            }
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) c.accent else c.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WizardModelList(
    items: List<GeminiModelInfo>,
    selectedId: String,
    emptyMessage: String,
    onSelect: (String) -> Unit,
    allowNone: Boolean = false,
    maxHeightDp: Int = 240
) {
    val c = LocalPocketColors.current
    if (items.isEmpty()) {
        Surface(
            color = c.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                emptyMessage,
                style = MaterialTheme.typography.bodySmall,
                color = c.textMuted,
                modifier = Modifier.padding(12.dp)
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeightDp.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (allowNone) {
            item {
                WizardOptionRow(
                    title = "Skip / None",
                    subtitle = "Configure later in Settings",
                    selected = selectedId.isBlank(),
                    onClick = { onSelect("") }
                )
            }
        }
        items(items, key = { it.id }) { m ->
            WizardOptionRow(
                title = m.displayName.ifBlank { m.id },
                subtitle = m.id,
                selected = selectedId == m.id,
                onClick = { onSelect(m.id) }
            )
        }
    }
}

@Composable
private fun WizardOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = LocalPocketColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) c.accent.copy(alpha = 0.14f) else c.surfaceVariant)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) c.accent else c.border,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = c.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Icon(Icons.Outlined.Check, null, tint = c.accent, modifier = Modifier.size(18.dp))
        }
    }
}
