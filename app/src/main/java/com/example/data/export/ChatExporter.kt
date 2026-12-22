package com.example.data.export

import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ChatExportFormat(
    val extension: String,
    val mimeType: String,
    val label: String
) {
    MARKDOWN("md", "text/markdown", "Markdown (.md)"),
    JSON("json", "application/json", "JSON (.json)")
}

@JsonClass(generateAdapter = true)
data class ChatTranscriptJson(
    @Json(name = "format") val format: String = "localnode-chat-export",
    @Json(name = "version") val version: Int = 1,
    @Json(name = "exported_at") val exportedAtIso: String,
    @Json(name = "title") val title: String,
    @Json(name = "server_name") val serverName: String,
    @Json(name = "model_id") val modelId: String,
    @Json(name = "temperature") val temperature: Float,
    @Json(name = "top_p") val topP: Float,
    @Json(name = "max_tokens") val maxTokens: Int,
    @Json(name = "system_prompt") val systemPrompt: String?,
    @Json(name = "messages") val messages: List<ChatTranscriptMessageJson>
)

@JsonClass(generateAdapter = true)
data class ChatTranscriptMessageJson(
    @Json(name = "role") val role: String,
    @Json(name = "timestamp") val timestampIso: String,
    @Json(name = "model_id") val modelId: String?,
    @Json(name = "content") val content: String,
    @Json(name = "reasoning") val reasoning: String?,
    @Json(name = "image_attachment_count") val imageAttachmentCount: Int,
    @Json(name = "latency_ms") val latencyMs: Long?,
    @Json(name = "tokens_per_second") val tokensPerSecond: Float?,
    @Json(name = "total_tokens") val totalTokens: Int?,
    @Json(name = "is_error") val isError: Boolean
)

object ChatExporter {
    private val moshi: Moshi = Moshi.Builder().build()
    private val transcriptAdapter = moshi.adapter(ChatTranscriptJson::class.java).indent("  ")

    fun suggestedFileName(title: String, format: ChatExportFormat, nowMs: Long = System.currentTimeMillis()): String {
        val slug = title
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(36)
            .ifBlank { "session" }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(nowMs))
        return "localnode-chat-$slug-$stamp.${format.extension}"
    }

    fun exportChat(
        conversation: ConversationEntity,
        messages: List<MessageEntity>,
        serverName: String,
        format: ChatExportFormat,
        includeSystemPrompt: Boolean,
        includeReasoning: Boolean,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String = when (format) {
        ChatExportFormat.MARKDOWN -> formatMarkdown(
            conversation = conversation,
            messages = messages,
            serverName = serverName,
            includeSystemPrompt = includeSystemPrompt,
            includeReasoning = includeReasoning,
            exportedAtMs = exportedAtMs
        )
        ChatExportFormat.JSON -> formatJson(
            conversation = conversation,
            messages = messages,
            serverName = serverName,
            includeSystemPrompt = includeSystemPrompt,
            includeReasoning = includeReasoning,
            exportedAtMs = exportedAtMs
        )
    }

    fun formatMarkdown(
        conversation: ConversationEntity,
        messages: List<MessageEntity>,
        serverName: String,
        includeSystemPrompt: Boolean,
        includeReasoning: Boolean,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return buildString {
            appendLine("# ${conversation.title.ifBlank { "LocalNode Chat" }}")
            appendLine()
            appendLine("- **Exported:** ${dateFmt.format(Date(exportedAtMs))}")
            if (serverName.isNotBlank()) {
                appendLine("- **Server:** $serverName")
            }
            if (conversation.modelId.isNotBlank()) {
                appendLine("- **Model:** `${conversation.modelId}`")
            }
            appendLine(
                "- **Parameters:** temperature=${String.format(Locale.US, "%.2f", conversation.temperature)}, " +
                    "top_p=${String.format(Locale.US, "%.2f", conversation.topP)}, max_tokens=${conversation.maxTokens}"
            )

            if (includeSystemPrompt && conversation.systemPrompt.isNotBlank()) {
                appendLine()
                appendLine("## System Prompt")
                appendLine()
                appendLine(conversation.systemPrompt.trim())
            }

            appendLine()
            appendLine("---")
            appendLine()

            messages.forEach { msg ->
                val roleLabel = when (msg.role.lowercase(Locale.US)) {
                    "user" -> "User"
                    "assistant" -> if (msg.modelId.isNotBlank()) "Assistant (`${msg.modelId}`)" else "Assistant"
                    else -> msg.role.replaceFirstChar { it.uppercase(Locale.US) }
                }
                val timeLabel = dateFmt.format(Date(msg.createdAt))
                appendLine("### $roleLabel · $timeLabel")
                appendLine()

                if (msg.imagePaths.isNotEmpty()) {
                    appendLine("_[${msg.imagePaths.size} image attachment(s)]_")
                    appendLine()
                }

                if (includeReasoning && msg.reasoningContent.isNotBlank()) {
                    appendLine("<details>")
                    appendLine("<summary>Reasoning Trace</summary>")
                    appendLine()
                    appendLine(msg.reasoningContent.trim())
                    appendLine()
                    appendLine("</details>")
                    appendLine()
                }

                if (msg.content.isNotBlank()) {
                    appendLine(msg.content.trimEnd())
                    appendLine()
                }

                val metrics = buildList {
                    msg.latencyMs?.let { add("${it}ms") }
                    msg.tokensPerSecond?.let { add(String.format(Locale.US, "%.1f tok/s", it)) }
                    msg.totalTokens?.let { add("$it tokens") }
                    if (msg.isError) add("error")
                }
                if (metrics.isNotEmpty()) {
                    appendLine("_${metrics.joinToString(" · ")}_")
                    appendLine()
                }
            }
        }.trimEnd() + "\n"
    }

    fun formatJson(
        conversation: ConversationEntity,
        messages: List<MessageEntity>,
        serverName: String,
        includeSystemPrompt: Boolean,
        includeReasoning: Boolean,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val payload = ChatTranscriptJson(
            exportedAtIso = isoFmt.format(Date(exportedAtMs)),
            title = conversation.title,
            serverName = serverName,
            modelId = conversation.modelId,
            temperature = conversation.temperature,
            topP = conversation.topP,
            maxTokens = conversation.maxTokens,
            systemPrompt = if (includeSystemPrompt) conversation.systemPrompt else null,
            messages = messages.map { msg ->
                ChatTranscriptMessageJson(
                    role = msg.role,
                    timestampIso = isoFmt.format(Date(msg.createdAt)),
                    modelId = msg.modelId.ifBlank { null },
                    content = msg.content,
                    reasoning = if (includeReasoning && msg.reasoningContent.isNotBlank()) {
                        msg.reasoningContent
                    } else null,
                    imageAttachmentCount = msg.imagePaths.size,
                    latencyMs = msg.latencyMs,
                    tokensPerSecond = msg.tokensPerSecond,
                    totalTokens = msg.totalTokens,
                    isError = msg.isError
                )
            }
        )
        return transcriptAdapter.toJson(payload)
    }
}
