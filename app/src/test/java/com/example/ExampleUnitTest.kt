package com.example

import com.example.data.remote.ChatCompletionRequest
import com.example.data.remote.ChatMessagePayload
import com.example.data.remote.LocalLlmApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun textOnlyMessage_serializesContentAsPlainString() {
        val client = LocalLlmApiClient()
        val request = ChatCompletionRequest(
            model = "qwen2.5",
            messages = listOf(ChatMessagePayload.text("user", "Hello local model")),
            stream = true
        )
        val json = client.serializeChatRequest(request)
        assertTrue(json.contains("\"content\":\"Hello local model\""))
    }

    @Test
    fun multimodalMessage_serializesOpenAiVisionImageParts() {
        val client = LocalLlmApiClient()
        val request = ChatCompletionRequest(
            model = "llava-v1.6",
            messages = listOf(
                ChatMessagePayload.multimodal(
                    role = "user",
                    text = "Describe this image",
                    imageDataUris = listOf("data:image/jpeg;base64,AAAA")
                )
            ),
            stream = true
        )
        val json = client.serializeChatRequest(request)
        assertTrue(json.contains("\"content\":["))
        assertTrue(json.contains("\"type\":\"text\",\"text\":\"Describe this image\""))
        assertTrue(
            json.contains(
                "\"type\":\"image_url\",\"image_url\":{\"url\":\"data:image/jpeg;base64,AAAA\",\"detail\":\"auto\"}"
            )
        )
    }
}
