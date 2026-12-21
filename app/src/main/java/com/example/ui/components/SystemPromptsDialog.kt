package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SystemPromptEntity

@Composable
fun SystemPromptsManagerDialog(
    prompts: List<SystemPromptEntity>,
    onSavePrompt: (existingId: Long, name: String, content: String, setAsGlobalDefault: Boolean) -> Unit,
    onSetGlobalDefault: (SystemPromptEntity) -> Unit,
    onDeletePrompt: (SystemPromptEntity) -> Unit,
    onApplyToSession: ((SystemPromptEntity) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var editingPrompt by remember { mutableStateOf<SystemPromptEntity?>(null) }
    var showCreateEditor by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Named System Prompts",
                    style = MaterialTheme.typography.titleLarge
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Encrypted on-device with Android Keystore",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (prompts.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No saved system prompts yet. Create one to reuse across nodes and models.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(prompts, key = { it.id }) { prompt ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (prompt.isGlobalDefault) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (prompt.isGlobalDefault) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("saved_prompt_card_${prompt.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = prompt.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (prompt.isGlobalDefault) {
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                                ) {
                                                    Text(
                                                        text = "GLOBAL",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Text(
                                        text = prompt.content.ifBlank { "(Empty / no system instruction)" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        if (onApplyToSession != null) {
                                            TextButton(
                                                onClick = { onApplyToSession(prompt) },
                                                modifier = Modifier.testTag("apply_prompt_${prompt.id}")
                                            ) {
                                                Text("Use Now")
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onSetGlobalDefault(prompt) },
                                                modifier = Modifier.testTag("set_global_prompt_${prompt.id}")
                                            ) {
                                                Icon(
                                                    imageVector = if (prompt.isGlobalDefault) {
                                                        Icons.Rounded.Star
                                                    } else {
                                                        Icons.Rounded.StarOutline
                                                    },
                                                    contentDescription = if (prompt.isGlobalDefault) {
                                                        "${prompt.name} is the global default"
                                                    } else {
                                                        "Set ${prompt.name} as global default"
                                                    },
                                                    tint = if (prompt.isGlobalDefault) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { editingPrompt = prompt },
                                                modifier = Modifier.testTag("edit_prompt_${prompt.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Edit,
                                                    contentDescription = "Edit ${prompt.name}",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeletePrompt(prompt) },
                                                modifier = Modifier.testTag("delete_prompt_${prompt.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete ${prompt.name}",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { showCreateEditor = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_system_prompt_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Named Prompt")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_prompts_dialog_button")
            ) {
                Text("Done")
            }
        }
    )

    if (showCreateEditor) {
        SystemPromptEditorDialog(
            initialPrompt = null,
            onDismiss = { showCreateEditor = false },
            onSave = { name, content, isGlobal ->
                onSavePrompt(0L, name, content, isGlobal)
                showCreateEditor = false
            }
        )
    }

    editingPrompt?.let { prompt ->
        SystemPromptEditorDialog(
            initialPrompt = prompt,
            onDismiss = { editingPrompt = null },
            onSave = { name, content, isGlobal ->
                onSavePrompt(prompt.id, name, content, isGlobal)
                editingPrompt = null
            }
        )
    }
}

@Composable
fun SystemPromptEditorDialog(
    initialPrompt: SystemPromptEntity?,
    prefillContent: String = "",
    onDismiss: () -> Unit,
    onSave: (name: String, content: String, setAsGlobalDefault: Boolean) -> Unit
) {
    var name by remember(initialPrompt?.id) {
        mutableStateOf(initialPrompt?.name.orEmpty())
    }
    var content by remember(initialPrompt?.id, prefillContent) {
        mutableStateOf(initialPrompt?.content ?: prefillContent)
    }
    var setAsGlobal by remember(initialPrompt?.id) {
        mutableStateOf(initialPrompt?.isGlobalDefault ?: false)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialPrompt == null) "Save Named Prompt" else "Edit Named Prompt",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Prompt Name") },
                    placeholder = { Text("e.g. Rust Reviewer, Concise Tutor") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prompt_editor_name_input")
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("System Instruction") },
                    placeholder = { Text("Leave blank for no system prompt") },
                    minLines = 3,
                    maxLines = 7,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prompt_editor_content_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Set as Global Default",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Used when a model has no custom default",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = setAsGlobal,
                        onCheckedChange = { setAsGlobal = it },
                        modifier = Modifier.testTag("prompt_editor_global_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, content, setAsGlobal) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("prompt_editor_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
