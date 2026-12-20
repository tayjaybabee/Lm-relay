package com.example.data.remote

import com.example.data.local.BackendType
import com.example.data.local.ServerProfileEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.math.max

data class ConnectionDiagnosticResult(
    val isSuccess: Boolean,
    val latencyMs: Long,
    val models: List<String>,
    val statusMessage: String,
    val normalizedEndpoint: String
)

sealed interface StreamEvent {
    data class Delta(
        val contentDelta: String = "",
        val reasoningDelta: String = "",
        val resolvedModel: String? = null
    ) : StreamEvent

    data class Completed(
        val resolvedModel: String?,
        val ttftMs: Long?,
        val totalDurationMs: Long,
        val tokensPerSecond: Float?,
        val totalTokens: Int?
    ) : StreamEvent

    data class Failure(
        val message: String,
        val httpCode: Int? = null
    ) : StreamEvent
}

/**
 * Stateful parser for models (e.g., DeepSeek-R1, QwQ, Qwen3) that stream inline
 * `<think>...</think>` blocks inside standard `delta.content` chunks.
 */
class InlineThinkParser {
    private var inThinkBlock = false
    private val pending = StringBuilder()

    fun consume(text: String): Pair<String, String> {
        if (text.isEmpty()) return "" to ""
        pending.append(text)
        val visibleOut = StringBuilder()
        val thinkOut = StringBuilder()

        while (pending.isNotEmpty()) {
            if (!inThinkBlock) {
                val startIdx = pending.indexOf(OPEN_TAG)
                if (startIdx >= 0) {
                    if (startIdx > 0) {
                        visibleOut.append(pending.substring(0, startIdx))
                    }
                    pending.delete(0, startIdx + OPEN_TAG.length)
                    inThinkBlock = true
                } else {
                    val safeLen = safeFlushLength(pending, OPEN_TAG)
                    if (safeLen > 0) {
                        visibleOut.append(pending.substring(0, safeLen))
                        pending.delete(0, safeLen)
                    } else {
                        break
                    }
                }
            } else {
                val endIdx = pending.indexOf(CLOSE_TAG)
                if (endIdx >= 0) {
                    if (endIdx > 0) {
                        thinkOut.append(pending.substring(0, endIdx))
                    }
                    pending.delete(0, endIdx + CLOSE_TAG.length)
                    inThinkBlock = false
                } else {
                    val safeLen = safeFlushLength(pending, CLOSE_TAG)
                    if (safeLen > 0) {
                        thinkOut.append(pending.substring(0, safeLen))
                        pending.delete(0, safeLen)
                    } else {
                        break
                    }
                }
            }
        }
        return visibleOut.toString() to thinkOut.toString()
    }

    fun flushRemaining(): Pair<String, String> {
        if (pending.isEmpty()) return "" to ""
        val leftover = pending.toString()
        pending.clear()
        return if (inThinkBlock) "" to leftover else leftover to ""
    }

    private fun safeFlushLength(buffer: StringBuilder, tag: String): Int {
        val maxOverlap = minOf(buffer.length, tag.length - 1)
        for (overlap in maxOverlap downTo 1) {
            if (buffer.endsWith(tag.substring(0, overlap))) {
                return buffer.length - overlap
            }
        }
        return buffer.length
    }

    companion object {
        private const val OPEN_TAG = "<think>"
        private const val CLOSE_TAG = "</think>"
    }
}

class LocalLlmApiClient {
    private val moshi: Moshi = Moshi.Builder()
        .add(MessageContentPayload::class.java, MessageContentPayloadAdapter())
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val modelsAdapter = moshi.adapter(ModelsListResponse::class.java)
    private val requestAdapter = moshi.adapter(ChatCompletionRequest::class.java)
    private val chunkAdapter = moshi.adapter(ChatCompletionChunk::class.java)
    private val errorAdapter = moshi.adapter(ApiErrorEnvelope::class.java)

    internal fun serializeChatRequest(request: ChatCompletionRequest): String =
        requestAdapter.toJson(request)

    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun normalizeBaseUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
        val parsed = withScheme.toHttpUrlOrNull() ?: return null
        val cleaned = withScheme.trimEnd('/')
        val hasPath = parsed.encodedPath.isNotBlank() && parsed.encodedPath != "/"
        return if (hasPath) cleaned else "$cleaned/v1"
    }

    suspend fun testAndFetchModels(profile: ServerProfileEntity): ConnectionDiagnosticResult =
        withContext(Dispatchers.IO) {
            val baseUrl = normalizeBaseUrl(profile.baseUrl)
                ?: return@withContext ConnectionDiagnosticResult(
                    isSuccess = false,
                    latencyMs = 0L,
                    models = emptyList(),
                    statusMessage = "Invalid server URL. Example: http://192.168.1.25:1234/v1",
                    normalizedEndpoint = profile.baseUrl
                )

            val endpoint = "$baseUrl/models"
            val client = baseClient.newBuilder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .build()

            val requestBuilder = Request.Builder()
                .url(endpoint)
                .get()
                .header("Accept", "application/json")

            if (profile.apiKey.isNotBlank()) {
                requestBuilder.header("Authorization", "Bearer ${profile.apiKey.trim()}")
            }

            val startNanos = System.nanoTime()
            try {
                client.newCall(requestBuilder.build()).execute().use { response ->
                    val latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos)
                    val bodyString = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val parsedErr = extractErrorMessage(bodyString)
                        val hint = when (response.code) {
                            401, 403 -> "Authentication failed (${response.code}). Add your Bearer API key in server settings."
                            404 -> "Endpoint /models not found (404). Verify the base URL includes /v1 (or your Bionic API prefix)."
                            else -> "HTTP ${response.code}: ${parsedErr ?: response.message}"
                        }
                        return@withContext ConnectionDiagnosticResult(
                            isSuccess = false,
                            latencyMs = latencyMs,
                            models = emptyList(),
                            statusMessage = hint,
                            normalizedEndpoint = baseUrl
                        )
                    }

                    val parsed = runCatching { modelsAdapter.fromJson(bodyString) }.getOrNull()
                    val modelIds = parsed?.data
                        ?.map { it.id.trim() }
                        ?.filter { it.isNotEmpty() }
                        ?.distinct()
                        ?: emptyList()

                    val status = if (modelIds.isEmpty()) {
                        "Reachable (${latencyMs}ms), but no models are currently loaded."
                    } else {
                        "Online • ${modelIds.size} model${if (modelIds.size == 1) "" else "s"} ready (${latencyMs}ms)"
                    }

                    ConnectionDiagnosticResult(
                        isSuccess = true,
                        latencyMs = latencyMs,
                        models = modelIds,
                        statusMessage = status,
                        normalizedEndpoint = baseUrl
                    )
                }
            } catch (e: Exception) {
                val latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos)
                ConnectionDiagnosticResult(
                    isSuccess = false,
                    latencyMs = latencyMs,
                    models = emptyList(),
                    statusMessage = diagnoseNetworkException(e, profile.parsedBackendType, baseUrl),
                    normalizedEndpoint = baseUrl
                )
            }
        }

    fun streamChatCompletion(
        profile: ServerProfileEntity,
        modelId: String,
        messages: List<ChatMessagePayload>,
        temperature: Float,
        topP: Float,
        maxTokens: Int
    ): Flow<StreamEvent> = flow {
        val baseUrl = normalizeBaseUrl(profile.baseUrl)
        if (baseUrl == null) {
            emit(StreamEvent.Failure("Invalid server URL configured: ${profile.baseUrl}"))
            return@flow
        }

        val resolvedRequestModel = modelId.ifBlank { profile.defaultModel.ifBlank { "local-model" } }
        val payload = ChatCompletionRequest(
            model = resolvedRequestModel,
            messages = messages,
            temperature = temperature,
            topP = topP,
            maxTokens = maxTokens,
            stream = profile.isStreamingEnabled
        )

        val jsonBody = requestAdapter.toJson(payload)
        val endpoint = "$baseUrl/chat/completions"

        val requestBuilder = Request.Builder()
            .url(endpoint)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("Accept", if (profile.isStreamingEnabled) "text/event-stream" else "application/json")

        if (profile.apiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${profile.apiKey.trim()}")
        }

        val timeoutSec = profile.timeoutSeconds.coerceIn(15, 600).toLong()
        val client = baseClient.newBuilder()
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .build()

        val call = client.newCall(requestBuilder.build())
        val startNanos = System.nanoTime()
        var firstTokenNanos: Long? = null
        var emittedChunksCount = 0
        var lastResolvedModel: String? = resolvedRequestModel
        var reportedTotalTokens: Int? = null
        var reportedCompletionTokens: Int? = null
        val thinkParser = InlineThinkParser()

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty()
                    val detail = extractErrorMessage(errBody)
                    val message = buildString {
                        append("Server returned HTTP ${response.code}")
                        if (!detail.isNullOrBlank()) {
                            append(": $detail")
                        } else if (response.message.isNotBlank()) {
                            append(" (${response.message})")
                        }
                        if (response.code == 401 || response.code == 403) {
                            append("\nCheck your Bearer API Key in Server Settings.")
                        }
                    }
                    emit(StreamEvent.Failure(message = message, httpCode = response.code))
                    return@flow
                }

                val responseBody = response.body
                if (responseBody == null) {
                    emit(StreamEvent.Failure("Empty response body from local server."))
                    return@flow
                }

                val contentType = response.header("Content-Type").orEmpty()
                val treatAsSse = profile.isStreamingEnabled &&
                    !contentType.contains("application/json", ignoreCase = true)

                if (!treatAsSse) {
                    val rawJson = responseBody.string()
                    val parsed = runCatching { chunkAdapter.fromJson(rawJson) }.getOrNull()
                    if (parsed == null) {
                        emit(StreamEvent.Failure("Unexpected non-JSON response from server."))
                        return@flow
                    }
                    lastResolvedModel = parsed.model ?: lastResolvedModel
                    val choice = parsed.choices.firstOrNull()
                    val rawContent = choice?.message?.content ?: choice?.delta?.content.orEmpty()
                    val directReasoning = choice?.message?.reasoningContent
                        ?: choice?.message?.reasoning
                        ?: choice?.delta?.reasoningContent
                        ?: choice?.delta?.reasoning
                        ?: ""
                    val (visible, parsedThink) = thinkParser.consume(rawContent)
                    val (remVisible, remThink) = thinkParser.flushRemaining()
                    val totalDurationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos)
                    val completionTokens = parsed.usage?.completionTokens
                    val tps = if (completionTokens != null && totalDurationMs > 0) {
                        completionTokens / (totalDurationMs / 1000f)
                    } else null

                    emit(
                        StreamEvent.Delta(
                            contentDelta = visible + remVisible,
                            reasoningDelta = directReasoning + parsedThink + remThink,
                            resolvedModel = lastResolvedModel
                        )
                    )
                    emit(
                        StreamEvent.Completed(
                            resolvedModel = lastResolvedModel,
                            ttftMs = totalDurationMs,
                            totalDurationMs = totalDurationMs,
                            tokensPerSecond = tps,
                            totalTokens = parsed.usage?.totalTokens
                        )
                    )
                    return@flow
                }

                // True SSE streaming parser
                val reader = responseBody.charStream().buffered()
                reader.use { br ->
                    while (currentCoroutineContext().isActive) {
                        val line = br.readLine() ?: break
                        val trimmed = line.trim()
                        if (trimmed.isEmpty() || trimmed.startsWith(":")) continue

                        val dataPayload = when {
                            trimmed.startsWith("data:") -> trimmed.removePrefix("data:").trim()
                            trimmed.startsWith("{") -> trimmed // fallback for raw NDJSON streams
                            else -> continue
                        }

                        if (dataPayload == "[DONE]") break

                        val chunk = runCatching { chunkAdapter.fromJson(dataPayload) }.getOrNull()
                            ?: continue

                        if (!chunk.model.isNullOrBlank()) {
                            lastResolvedModel = chunk.model
                        }
                        if (chunk.usage != null) {
                            reportedTotalTokens = chunk.usage.totalTokens ?: reportedTotalTokens
                            reportedCompletionTokens = chunk.usage.completionTokens ?: reportedCompletionTokens
                        }

                        val choice = chunk.choices.firstOrNull()
                        val delta = choice?.delta
                        val directReasoning = delta?.reasoningContent ?: delta?.reasoning ?: ""
                        val rawContent = delta?.content ?: ""

                        val (visible, inlineThink) = thinkParser.consume(rawContent)
                        val combinedReasoning = directReasoning + inlineThink

                        if (visible.isNotEmpty() || combinedReasoning.isNotEmpty()) {
                            if (firstTokenNanos == null) {
                                firstTokenNanos = System.nanoTime()
                            }
                            emittedChunksCount++
                            emit(
                                StreamEvent.Delta(
                                    contentDelta = visible,
                                    reasoningDelta = combinedReasoning,
                                    resolvedModel = lastResolvedModel
                                )
                            )
                        }
                    }
                }

                val (remVisible, remThink) = thinkParser.flushRemaining()
                if (remVisible.isNotEmpty() || remThink.isNotEmpty()) {
                    emit(
                        StreamEvent.Delta(
                            contentDelta = remVisible,
                            reasoningDelta = remThink,
                            resolvedModel = lastResolvedModel
                        )
                    )
                }

                val endNanos = System.nanoTime()
                val totalDurationMs = max(1L, TimeUnit.NANOSECONDS.toMillis(endNanos - startNanos))
                val ttftMs = firstTokenNanos?.let { TimeUnit.NANOSECONDS.toMillis(it - startNanos) }
                val genNanos = firstTokenNanos?.let { endNanos - it } ?: (endNanos - startNanos)
                val genSeconds = max(0.05f, genNanos / 1_000_000_000f)
                val tokenEstimate = reportedCompletionTokens ?: emittedChunksCount
                val tps = if (tokenEstimate > 0) tokenEstimate / genSeconds else null

                emit(
                    StreamEvent.Completed(
                        resolvedModel = lastResolvedModel,
                        ttftMs = ttftMs,
                        totalDurationMs = totalDurationMs,
                        tokensPerSecond = tps,
                        totalTokens = reportedTotalTokens
                    )
                )
            }
        } catch (e: IOException) {
            if (!currentCoroutineContext().isActive) {
                call.cancel()
                throw e
            }
            emit(
                StreamEvent.Failure(
                    message = diagnoseNetworkException(e, profile.parsedBackendType, baseUrl)
                )
            )
        } catch (e: Exception) {
            if (!currentCoroutineContext().isActive) {
                call.cancel()
                throw e
            }
            emit(StreamEvent.Failure(message = e.localizedMessage ?: "Unexpected streaming error."))
        }
    }.flowOn(Dispatchers.IO)

    private fun extractErrorMessage(rawBody: String): String? {
        if (rawBody.isBlank()) return null
        val envelope = runCatching { errorAdapter.fromJson(rawBody) }.getOrNull()
        return envelope?.error?.message
            ?: envelope?.message
            ?: rawBody.take(180).trim().takeIf { it.isNotEmpty() }
    }

    private fun diagnoseNetworkException(
        error: Exception,
        backendType: BackendType,
        baseUrl: String
    ): String {
        return when (error) {
            is ConnectException -> buildString {
                append("Connection refused at $baseUrl. ")
                when (backendType) {
                    BackendType.LM_STUDIO ->
                        append("Start the Local Server in LM Studio and enable 'Serve on Local Network' (use your PC's LAN IP on physical devices, or 10.0.2.2 in an emulator).")
                    BackendType.BIONIC ->
                        append("Verify your BionicGPT backend is running and reachable on this Wi-Fi network or Tailscale/LAN address.")
                    BackendType.CUSTOM ->
                        append("Ensure your local server is listening on 0.0.0.0 and reachable from this device.")
                }
            }
            is SocketTimeoutException ->
                "Timed out connecting to $baseUrl. Check firewall rules, increase timeout, or confirm Local Network (Nearby devices) permission is granted on Android 17+."
            is UnknownHostException ->
                "Host not found for $baseUrl. Verify the IP address or local hostname."
            else -> error.localizedMessage ?: "Network error while contacting $baseUrl."
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
