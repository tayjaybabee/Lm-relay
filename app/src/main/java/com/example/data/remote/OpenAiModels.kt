package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter

@JsonClass(generateAdapter = true)
data class ModelsListResponse(
    @Json(name = "data") val data: List<RemoteModelInfo> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RemoteModelInfo(
    @Json(name = "id") val id: String,
    @Json(name = "owned_by") val ownedBy: String? = null,
    @Json(name = "object") val objectType: String? = null
)

@JsonClass(generateAdapter = true)
data class ChatCompletionRequest(
    @Json(name = "model") val model: String,
    @Json(name = "messages") val messages: List<ChatMessagePayload>,
    @Json(name = "temperature") val temperature: Float? = null,
    @Json(name = "top_p") val topP: Float? = null,
    @Json(name = "max_tokens") val maxTokens: Int? = null,
    @Json(name = "stream") val stream: Boolean = true
)

sealed class MessageContentPayload {
    data class Text(val text: String) : MessageContentPayload()
    data class Parts(val parts: List<ContentPartPayload>) : MessageContentPayload()
}

data class ContentPartPayload(
    val type: String,
    val text: String? = null,
    val imageUrl: ImageUrlPayload? = null
)

data class ImageUrlPayload(
    val url: String,
    val detail: String = "auto"
)

class MessageContentPayloadAdapter : JsonAdapter<MessageContentPayload>() {
    override fun fromJson(reader: JsonReader): MessageContentPayload? {
        return when (reader.peek()) {
            JsonReader.Token.STRING -> MessageContentPayload.Text(reader.nextString())
            JsonReader.Token.NULL -> reader.nextNull()
            else -> {
                reader.skipValue()
                MessageContentPayload.Text("")
            }
        }
    }

    override fun toJson(writer: JsonWriter, value: MessageContentPayload?) {
        if (value == null) {
            writer.nullValue()
            return
        }
        when (value) {
            is MessageContentPayload.Text -> writer.value(value.text)
            is MessageContentPayload.Parts -> {
                writer.beginArray()
                for (part in value.parts) {
                    writer.beginObject()
                    writer.name("type").value(part.type)
                    if (part.text != null) {
                        writer.name("text").value(part.text)
                    }
                    if (part.imageUrl != null) {
                        writer.name("image_url")
                        writer.beginObject()
                        writer.name("url").value(part.imageUrl.url)
                        writer.name("detail").value(part.imageUrl.detail)
                        writer.endObject()
                    }
                    writer.endObject()
                }
                writer.endArray()
            }
        }
    }
}

@JsonClass(generateAdapter = true)
data class ChatMessagePayload(
    @Json(name = "role") val role: String,
    @Json(name = "content") val content: MessageContentPayload
) {
    companion object {
        fun text(role: String, text: String): ChatMessagePayload =
            ChatMessagePayload(role = role, content = MessageContentPayload.Text(text))

        fun multimodal(
            role: String,
            text: String,
            imageDataUris: List<String>
        ): ChatMessagePayload {
            val parts = buildList {
                if (text.isNotBlank()) {
                    add(ContentPartPayload(type = "text", text = text))
                }
                imageDataUris.forEach { dataUri ->
                    add(
                        ContentPartPayload(
                            type = "image_url",
                            imageUrl = ImageUrlPayload(url = dataUri)
                        )
                    )
                }
            }
            return ChatMessagePayload(
                role = role,
                content = MessageContentPayload.Parts(parts)
            )
        }
    }
}

@JsonClass(generateAdapter = true)
data class ChatCompletionChunk(
    @Json(name = "id") val id: String? = null,
    @Json(name = "model") val model: String? = null,
    @Json(name = "choices") val choices: List<StreamChoice> = emptyList(),
    @Json(name = "usage") val usage: TokenUsage? = null
)

@JsonClass(generateAdapter = true)
data class StreamChoice(
    @Json(name = "index") val index: Int = 0,
    @Json(name = "delta") val delta: StreamDelta? = null,
    @Json(name = "message") val message: AssistantMessageResponse? = null,
    @Json(name = "finish_reason") val finishReason: String? = null
)

@JsonClass(generateAdapter = true)
data class StreamDelta(
    @Json(name = "role") val role: String? = null,
    @Json(name = "content") val content: String? = null,
    @Json(name = "reasoning_content") val reasoningContent: String? = null,
    @Json(name = "reasoning") val reasoning: String? = null
)

@JsonClass(generateAdapter = true)
data class AssistantMessageResponse(
    @Json(name = "role") val role: String? = null,
    @Json(name = "content") val content: String? = null,
    @Json(name = "reasoning_content") val reasoningContent: String? = null,
    @Json(name = "reasoning") val reasoning: String? = null
)

@JsonClass(generateAdapter = true)
data class TokenUsage(
    @Json(name = "prompt_tokens") val promptTokens: Int? = null,
    @Json(name = "completion_tokens") val completionTokens: Int? = null,
    @Json(name = "total_tokens") val totalTokens: Int? = null
)

@JsonClass(generateAdapter = true)
data class ApiErrorEnvelope(
    @Json(name = "error") val error: ApiErrorDetail? = null,
    @Json(name = "message") val message: String? = null
)

@JsonClass(generateAdapter = true)
data class ApiErrorDetail(
    @Json(name = "message") val message: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "code") val code: String? = null
)
