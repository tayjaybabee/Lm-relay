package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BackendType
import com.example.data.local.MessageEntity
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun ChatMessageItem(
    message: MessageEntity,
    backendType: BackendType,
    isLastAssistantMessage: Boolean,
    isGenerating: Boolean,
    onRegenerate: () -> Unit,
    onOpenServers: () -> Unit,
    onPreviewImage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (message.role == "user") {
        UserMessageBubble(
            content = message.content,
            imagePaths = message.imagePaths,
            onPreviewImage = onPreviewImage,
            modifier = modifier
        )
    } else {
        AssistantMessageCard(
            content = message.content,
            reasoning = message.reasoningContent,
            modelId = message.modelId,
            backendType = backendType,
            latencyMs = message.latencyMs,
            tokensPerSecond = message.tokensPerSecond,
            totalTokens = message.totalTokens,
            isError = message.isError,
            isStreaming = false,
            showRegenerate = isLastAssistantMessage && !isGenerating,
            onRegenerate = onRegenerate,
            onOpenServers = onOpenServers,
            modifier = modifier
        )
    }
}

@Composable
fun StreamingAssistantMessageCard(
    content: String,
    reasoning: String,
    modelId: String,
    backendType: BackendType,
    modifier: Modifier = Modifier
) {
    AssistantMessageCard(
        content = content,
        reasoning = reasoning,
        modelId = modelId,
        backendType = backendType,
        latencyMs = null,
        tokensPerSecond = null,
        totalTokens = null,
        isError = false,
        isStreaming = true,
        showRegenerate = false,
        onRegenerate = {},
        onOpenServers = {},
        modifier = modifier
    )
}

@Composable
private fun UserMessageBubble(
    content: String,
    imagePaths: List<String>,
    onPreviewImage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 6.dp,
                bottomStart = 20.dp,
                bottomEnd = 20.dp
            ),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            ),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = if (imagePaths.isNotEmpty()) 12.dp else 16.dp,
                    vertical = 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (imagePaths.isNotEmpty()) {
                    MessageImageGallery(
                        imagePaths = imagePaths,
                        onImageClick = onPreviewImage
                    )
                }
                if (content.isNotBlank()) {
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = if (imagePaths.isNotEmpty()) {
                            Modifier.padding(horizontal = 4.dp)
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantMessageCard(
    content: String,
    reasoning: String,
    modelId: String,
    backendType: BackendType,
    latencyMs: Long?,
    tokensPerSecond: Float?,
    totalTokens: Int?,
    isError: Boolean,
    isStreaming: Boolean,
    showRegenerate: Boolean,
    onRegenerate: () -> Unit,
    onOpenServers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    val accentColor = when {
        isError -> MaterialTheme.colorScheme.error
        backendType == BackendType.BIONIC -> MaterialTheme.colorScheme.secondary
        backendType == BackendType.LM_STUDIO -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.tertiary
    }

    val containerColor = if (isError) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
    }

    val borderColor = if (isError) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header: Backend badge + model slug + live indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isError -> Icons.Rounded.ErrorOutline
                                backendType == BackendType.BIONIC -> Icons.Rounded.Dns
                                else -> Icons.Rounded.Memory
                            },
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isError) "Local Server Error" else backendType.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                        if (modelId.isNotBlank()) {
                            Text(
                                text = modelId,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (isStreaming) {
                    LiveStreamBadge(accentColor = accentColor)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (reasoning.isNotBlank()) {
                ReasoningTraceCard(
                    reasoning = reasoning,
                    isStreaming = isStreaming && content.isBlank()
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (content.isNotBlank()) {
                MarkdownMessageContent(
                    text = content,
                    textColor = if (isError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            } else if (isStreaming && reasoning.isBlank()) {
                Text(
                    text = "Awaiting first token from local server…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isError) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onOpenServers,
                        modifier = Modifier.testTag("error_open_servers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsEthernet,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Server Settings")
                    }
                    if (showRegenerate) {
                        OutlinedButton(
                            onClick = onRegenerate,
                            modifier = Modifier.testTag("error_retry_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }
            } else if (!isStreaming) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val telemetry = buildList {
                        if (latencyMs != null && latencyMs > 0) add("${latencyMs}ms")
                        if (tokensPerSecond != null && tokensPerSecond > 0.1f) {
                            add(String.format(Locale.US, "%.1f tok/s", tokensPerSecond))
                        }
                        if (totalTokens != null && totalTokens > 0) add("$totalTokens tok")
                    }.joinToString(" · ")

                    Text(
                        text = telemetry,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(content))
                                copied = true
                            },
                            modifier = Modifier.testTag("copy_message_button")
                        ) {
                            Icon(
                                imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = if (copied) "Message copied" else "Copy assistant message",
                                tint = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (showRegenerate) {
                            IconButton(
                                onClick = onRegenerate,
                                modifier = Modifier.testTag("regenerate_message_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Regenerate response",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStreamBadge(accentColor: androidx.compose.ui.graphics.Color) {
    val transition = rememberInfiniteTransition(label = "stream_pulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(accentColor.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .alpha(pulseAlpha)
                .clip(CircleShape)
                .background(accentColor)
        )
        Text(
            text = "SSE LIVE",
            style = MaterialTheme.typography.labelSmall,
            color = accentColor
        )
    }
}
