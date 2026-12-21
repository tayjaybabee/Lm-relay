package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ModelProfileEntity
import com.example.data.local.SystemPromptEntity
import java.util.Locale
import kotlin.math.roundToInt

private enum class ModelPromptMode {
    USE_GLOBAL,
    NAMED_PROMPT,
    CUSTOM
}

@Composable
fun ModelProfileEditorDialog(
    serverName: String,
    modelId: String,
    existingProfile: ModelProfileEntity?,
    systemPrompts: List<SystemPromptEntity>,
    onSave: (
        systemPromptId: Long?,
        customSystemPrompt: String?,
        temperature: Float,
        topP: Float,
        maxTokens: Int
    ) -> Unit,
    onDelete: ((ModelProfileEntity) -> Unit)?,
    onManagePrompts: () -> Unit,
    onDismiss: () -> Unit
) {
    val globalDefault = systemPrompts.firstOrNull { it.isGlobalDefault }

    var promptMode by remember(existingProfile?.id, modelId) {
        mutableStateOf(
            when {
                existingProfile?.systemPromptId != null &&
                    systemPrompts.any { it.id == existingProfile.systemPromptId } ->
                    ModelPromptMode.NAMED_PROMPT
                existingProfile?.customSystemPrompt != null ->
                    ModelPromptMode.CUSTOM
                else ->
                    ModelPromptMode.USE_GLOBAL
            }
        )
    }
    var selectedPromptId by remember(existingProfile?.id, modelId) {
        mutableStateOf(
            existingProfile?.systemPromptId?.takeIf { id -> systemPrompts.any { it.id == id } }
                ?: globalDefault?.id
                ?: systemPrompts.firstOrNull()?.id
        )
    }
    var customPrompt by remember(existingProfile?.id, modelId) {
        mutableStateOf(existingProfile?.customSystemPrompt.orEmpty())
    }
    var temperature by remember(existingProfile?.id, modelId) {
        mutableFloatStateOf(existingProfile?.temperature ?: 0.7f)
    }
    var topP by remember(existingProfile?.id, modelId) {
        mutableFloatStateOf(existingProfile?.topP ?: 0.95f)
    }
    var maxTokens by remember(existingProfile?.id, modelId) {
        mutableIntStateOf(existingProfile?.maxTokens ?: 2048)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Model Profile",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "$modelId · $serverName",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "Saved securely on-device",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Default System Prompt",
                        style = MaterialTheme.typography.labelLarge
                    )
                    TextButton(
                        onClick = onManagePrompts,
                        modifier = Modifier.testTag("model_profile_manage_prompts")
                    ) {
                        Text("Manage")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = promptMode == ModelPromptMode.USE_GLOBAL,
                        onClick = { promptMode = ModelPromptMode.USE_GLOBAL },
                        label = { Text("Global Default") },
                        modifier = Modifier.testTag("model_prompt_mode_global")
                    )
                    FilterChip(
                        selected = promptMode == ModelPromptMode.NAMED_PROMPT,
                        onClick = { promptMode = ModelPromptMode.NAMED_PROMPT },
                        enabled = systemPrompts.isNotEmpty(),
                        label = { Text("Saved Prompt") },
                        modifier = Modifier.testTag("model_prompt_mode_named")
                    )
                    FilterChip(
                        selected = promptMode == ModelPromptMode.CUSTOM,
                        onClick = { promptMode = ModelPromptMode.CUSTOM },
                        label = { Text("Custom") },
                        modifier = Modifier.testTag("model_prompt_mode_custom")
                    )
                }

                when (promptMode) {
                    ModelPromptMode.USE_GLOBAL -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (globalDefault != null) {
                                    "Inherits global default \"${globalDefault.name}\"."
                                } else {
                                    "Inherits built-in default assistant prompt."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    ModelPromptMode.NAMED_PROMPT -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            systemPrompts.forEach { prompt ->
                                FilterChip(
                                    selected = selectedPromptId == prompt.id,
                                    onClick = { selectedPromptId = prompt.id },
                                    leadingIcon = if (prompt.isGlobalDefault) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Star,
                                                contentDescription = "Global default",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    } else null,
                                    label = { Text(prompt.name) },
                                    modifier = Modifier.testTag("model_profile_prompt_chip_${prompt.id}")
                                )
                            }
                        }
                        val chosen = systemPrompts.firstOrNull { it.id == selectedPromptId }
                        if (chosen != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = chosen.content.ifBlank { "(Empty / no system prompt)" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    ModelPromptMode.CUSTOM -> {
                        OutlinedTextField(
                            value = customPrompt,
                            onValueChange = { customPrompt = it },
                            label = { Text("Per-Model System Prompt") },
                            placeholder = { Text("Encrypted instruction for this model on this node") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("model_profile_custom_prompt_input")
                        )
                    }
                }

                // Temperature
                ModelProfileSliderRow(
                    title = "Temperature",
                    valueLabel = String.format(Locale.US, "%.2f", temperature),
                    value = temperature,
                    range = 0f..2f,
                    onValueChange = { temperature = (it * 20f).roundToInt() / 20f }
                )

                // Top P
                ModelProfileSliderRow(
                    title = "Top-P",
                    valueLabel = String.format(Locale.US, "%.2f", topP),
                    value = topP,
                    range = 0.05f..1f,
                    onValueChange = { topP = (it * 20f).roundToInt() / 20f }
                )

                // Max Tokens
                ModelProfileSliderRow(
                    title = "Max Output Tokens",
                    valueLabel = maxTokens.toString(),
                    value = maxTokens.toFloat(),
                    range = 256f..8192f,
                    onValueChange = { maxTokens = ((it / 256f).roundToInt() * 256).coerceIn(256, 8192) }
                )

                if (existingProfile != null && onDelete != null) {
                    TextButton(
                        onClick = { onDelete(existingProfile) },
                        modifier = Modifier.testTag("delete_model_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Reset / Delete Saved Profile",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val promptId = if (promptMode == ModelPromptMode.NAMED_PROMPT) selectedPromptId else null
                    val customText = if (promptMode == ModelPromptMode.CUSTOM) customPrompt else null
                    onSave(promptId, customText, temperature, topP, maxTokens)
                },
                modifier = Modifier.testTag("save_model_profile_button")
            ) {
                Text("Save Profile")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ModelProfileSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
