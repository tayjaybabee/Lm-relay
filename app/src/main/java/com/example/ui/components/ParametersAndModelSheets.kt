package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ConversationEntity
import com.example.data.local.ModelProfileEntity
import com.example.data.local.SystemPromptEntity
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionParametersBottomSheet(
    conversation: ConversationEntity?,
    activeNodeName: String,
    activeModelId: String,
    activeModelProfile: ModelProfileEntity?,
    effectiveDefaultPrompt: String,
    effectiveDefaultLabel: String,
    systemPrompts: List<SystemPromptEntity>,
    onManagePrompts: () -> Unit,
    onSaveNamedPrompt: (name: String, content: String, setAsGlobalDefault: Boolean) -> Unit,
    onSaveAsModelProfile: (
        systemPrompt: String,
        selectedPromptId: Long?,
        temperature: Float,
        topP: Float,
        maxTokens: Int
    ) -> Unit,
    onDismiss: () -> Unit,
    onSave: (systemPrompt: String, temperature: Float, topP: Float, maxTokens: Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var systemPrompt by remember(conversation?.id, activeModelId) {
        mutableStateOf(conversation?.systemPrompt ?: effectiveDefaultPrompt)
    }
    var selectedPromptId by remember(conversation?.id, activeModelId) {
        val matching = systemPrompts.firstOrNull {
            it.content.trim() == (conversation?.systemPrompt ?: effectiveDefaultPrompt).trim()
        }
        mutableStateOf(matching?.id ?: activeModelProfile?.systemPromptId)
    }
    var temperature by remember(conversation?.id, activeModelId) {
        mutableFloatStateOf(conversation?.temperature ?: activeModelProfile?.temperature ?: 0.7f)
    }
    var topP by remember(conversation?.id, activeModelId) {
        mutableFloatStateOf(conversation?.topP ?: activeModelProfile?.topP ?: 0.95f)
    }
    var maxTokens by remember(conversation?.id, activeModelId) {
        mutableIntStateOf(conversation?.maxTokens ?: activeModelProfile?.maxTokens ?: 2048)
    }
    var showSaveNamedDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Session Parameters",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (activeModelId.isNotBlank()) {
                            "$activeModelId · $activeNodeName"
                        } else {
                            "Sent directly in each /v1/chat/completions payload"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Active default hint badge
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Active default: $effectiveDefaultLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            // System prompt presets (backed by encrypted Room table)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Named System Prompts",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { showSaveNamedDialog = true },
                            modifier = Modifier.testTag("quick_save_prompt_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save")
                        }
                        TextButton(
                            onClick = onManagePrompts,
                            modifier = Modifier.testTag("manage_prompts_button")
                        ) {
                            Text("Manage")
                        }
                    }
                }
                if (systemPrompts.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        systemPrompts.forEach { prompt ->
                            val isSelected = selectedPromptId == prompt.id ||
                                (selectedPromptId == null && systemPrompt.trim() == prompt.content.trim())
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    systemPrompt = prompt.content
                                    selectedPromptId = prompt.id
                                },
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
                                modifier = Modifier.testTag("session_prompt_chip_${prompt.id}")
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = systemPrompt,
                    onValueChange = {
                        systemPrompt = it
                        selectedPromptId = systemPrompts.firstOrNull { p ->
                            p.content.trim() == it.trim()
                        }?.id
                    },
                    label = { Text("System Prompt") },
                    placeholder = { Text("Optional instruction sent as role=system") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("system_prompt_input")
                )
            }

            // Temperature
            ParameterSliderRow(
                title = "Temperature",
                valueLabel = String.format(Locale.US, "%.2f", temperature),
                value = temperature,
                range = 0f..2f,
                onValueChange = { temperature = (it * 20f).roundToInt() / 20f }
            )

            // Top P
            ParameterSliderRow(
                title = "Top-P",
                valueLabel = String.format(Locale.US, "%.2f", topP),
                value = topP,
                range = 0.05f..1f,
                onValueChange = { topP = (it * 20f).roundToInt() / 20f }
            )

            // Max Tokens
            ParameterSliderRow(
                title = "Max Output Tokens",
                valueLabel = maxTokens.toString(),
                value = maxTokens.toFloat(),
                range = 256f..8192f,
                onValueChange = { maxTokens = ((it / 256f).roundToInt() * 256).coerceIn(256, 8192) }
            )

            if (activeModelId.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        onSaveAsModelProfile(
                            systemPrompt,
                            selectedPromptId,
                            temperature,
                            topP,
                            maxTokens
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_as_model_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (activeModelProfile != null) {
                            "Update Profile for $activeModelId"
                        } else {
                            "Save as Default for $activeModelId"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onSave(systemPrompt, temperature, topP, maxTokens) },
                    modifier = Modifier.testTag("save_parameters_button")
                ) {
                    Text("Apply Parameters")
                }
            }
        }
    }

    if (showSaveNamedDialog) {
        SystemPromptEditorDialog(
            initialPrompt = null,
            prefillContent = systemPrompt,
            onDismiss = { showSaveNamedDialog = false },
            onSave = { name, content, isGlobal ->
                onSaveNamedPrompt(name, content, isGlobal)
                systemPrompt = content
                showSaveNamedDialog = false
            }
        )
    }
}

@Composable
private fun ParameterSliderRow(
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
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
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

@Composable
fun ModelPickerDialog(
    serverName: String,
    currentModel: String,
    discoveredModels: List<String>,
    savedModelIds: Set<String>,
    isRefreshing: Boolean,
    onRefreshModels: () -> Unit,
    onConfigureModelProfile: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var customModel by remember(currentModel) { mutableStateOf(currentModel) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Select Model",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = serverName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRefreshModels,
                    enabled = !isRefreshing,
                    modifier = Modifier.testTag("refresh_models_dialog_button")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh loaded models from server"
                        )
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (discoveredModels.isNotEmpty()) {
                    Text(
                        text = "Discovered via /models (${discoveredModels.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(discoveredModels) { model ->
                            val selected = model == currentModel
                            val hasProfile = savedModelIds.contains(model)
                            Surface(
                                onClick = { onSelectModel(model) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("model_option_$model")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Memory,
                                            contentDescription = null,
                                            tint = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = model,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (hasProfile) {
                                                Text(
                                                    text = "Saved profile",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Selected model",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onConfigureModelProfile(model) },
                                            modifier = Modifier.testTag("configure_model_profile_$model")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "Edit saved profile for $model",
                                                tint = if (hasProfile) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No models cached yet. Tap refresh to query /models from your server, or type a model identifier below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedTextField(
                        value = customModel,
                        onValueChange = { customModel = it },
                        label = { Text("Custom Model ID") },
                        placeholder = { Text("e.g. llama-3.2-3b-instruct or bionic-rag") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_model_input")
                    )
                    IconButton(
                        onClick = { onConfigureModelProfile(customModel) },
                        enabled = customModel.isNotBlank(),
                        modifier = Modifier.testTag("configure_custom_model_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Configure profile for custom model"
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelectModel(customModel) },
                modifier = Modifier.testTag("confirm_model_button")
            ) {
                Text("Use Model")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
