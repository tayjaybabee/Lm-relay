package com.example.data.repository

import com.example.data.local.BackendType
import com.example.data.local.ConversationDao
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageDao
import com.example.data.local.MessageEntity
import com.example.data.local.ServerProfileDao
import com.example.data.local.ServerProfileEntity
import com.example.data.media.ImageAttachmentManager
import com.example.data.remote.ChatMessagePayload
import com.example.data.remote.ConnectionDiagnosticResult
import com.example.data.remote.LocalLlmApiClient
import com.example.data.remote.StreamEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

class LocalNodeRepository(
    private val serverProfileDao: ServerProfileDao,
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao,
    private val apiClient: LocalLlmApiClient
) {
    val allProfiles: Flow<List<ServerProfileEntity>> = serverProfileDao.observeAllProfiles()
    val activeProfile: Flow<ServerProfileEntity?> = serverProfileDao.observeActiveProfile()
    val allConversations: Flow<List<ConversationEntity>> = conversationDao.observeAllConversations()

    fun observeConversation(conversationId: Long): Flow<ConversationEntity?> =
        conversationDao.observeConversation(conversationId)

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        messageDao.observeMessages(conversationId)

    suspend fun ensureDefaultProfiles() {
        if (serverProfileDao.countProfiles() == 0) {
            serverProfileDao.insertProfile(
                ServerProfileEntity(
                    name = "LM Studio Local",
                    backendType = BackendType.LM_STUDIO.name,
                    baseUrl = "http://10.0.2.2:1234/v1",
                    apiKey = "",
                    defaultModel = "",
                    isStreamingEnabled = true,
                    timeoutSeconds = 120,
                    isActive = true
                )
            )
            serverProfileDao.insertProfile(
                ServerProfileEntity(
                    name = "BionicGPT Server",
                    backendType = BackendType.BIONIC.name,
                    baseUrl = "http://10.0.2.2:7903/v1",
                    apiKey = "",
                    defaultModel = "",
                    isStreamingEnabled = true,
                    timeoutSeconds = 120,
                    isActive = false
                )
            )
        }
    }

    suspend fun saveProfile(profile: ServerProfileEntity, activate: Boolean = false): Long {
        val normalized = apiClient.normalizeBaseUrl(profile.baseUrl) ?: profile.baseUrl.trim()
        val updated = profile.copy(
            baseUrl = normalized,
            updatedAt = System.currentTimeMillis()
        )
        val id = if (profile.id == 0L) {
            serverProfileDao.insertProfile(updated)
        } else {
            serverProfileDao.updateProfile(updated)
            profile.id
        }
        if (activate) {
            serverProfileDao.activateProfile(id)
        }
        return id
    }

    suspend fun activateProfile(profileId: Long) {
        serverProfileDao.activateProfile(profileId)
    }

    suspend fun deleteProfile(profile: ServerProfileEntity) {
        serverProfileDao.deleteProfile(profile)
    }

    suspend fun testConnection(profile: ServerProfileEntity): ConnectionDiagnosticResult {
        val result = apiClient.testAndFetchModels(profile)
        val chosenDefaultModel = when {
            profile.defaultModel.isNotBlank() && result.models.contains(profile.defaultModel) ->
                profile.defaultModel
            profile.defaultModel.isBlank() && result.models.isNotEmpty() ->
                result.models.first()
            else -> profile.defaultModel
        }
        if (profile.id != 0L) {
            serverProfileDao.updateProfile(
                profile.copy(
                    baseUrl = result.normalizedEndpoint,
                    defaultModel = chosenDefaultModel,
                    lastLatencyMs = result.latencyMs,
                    lastStatusOk = result.isSuccess,
                    lastStatusMessage = result.statusMessage,
                    cachedModelsCsv = if (result.models.isNotEmpty()) {
                        result.models.joinToString("\n")
                    } else {
                        profile.cachedModelsCsv
                    },
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        return result
    }

    suspend fun createConversation(
        profile: ServerProfileEntity,
        title: String = "New Session",
        modelId: String = profile.defaultModel
    ): Long {
        return conversationDao.insertConversation(
            ConversationEntity(
                title = title,
                serverProfileId = profile.id,
                modelId = modelId
            )
        )
    }

    suspend fun updateConversation(conversation: ConversationEntity) {
        conversationDao.updateConversation(
            conversation.copy(updatedAt = System.currentTimeMillis())
        )
    }

    suspend fun deleteConversation(conversationId: Long) {
        conversationDao.deleteConversationById(conversationId)
    }

    suspend fun getMessagesSnapshot(conversationId: Long): List<MessageEntity> =
        messageDao.getMessagesSnapshot(conversationId)

    suspend fun insertMessage(message: MessageEntity): Long =
        messageDao.insertMessage(message)

    suspend fun updateMessage(message: MessageEntity) =
        messageDao.updateMessage(message)

    suspend fun deleteMessage(messageId: Long) =
        messageDao.deleteMessageById(messageId)

    fun streamCompletion(
        profile: ServerProfileEntity,
        conversation: ConversationEntity,
        historyMessages: List<MessageEntity>
    ): Flow<StreamEvent> = flow {
        val payloadMessages = buildList {
            if (conversation.systemPrompt.isNotBlank()) {
                add(ChatMessagePayload.text(role = "system", text = conversation.systemPrompt.trim()))
            }
            historyMessages
                .filter { !it.isError && (it.content.isNotBlank() || it.imagePaths.isNotEmpty()) }
                .forEach { msg ->
                    val dataUris = msg.imagePaths.mapNotNull { path ->
                        ImageAttachmentManager.encodeFileToBase64DataUri(path)
                    }
                    if (dataUris.isNotEmpty()) {
                        add(
                            ChatMessagePayload.multimodal(
                                role = msg.role,
                                text = msg.content,
                                imageDataUris = dataUris
                            )
                        )
                    } else if (msg.content.isNotBlank()) {
                        add(ChatMessagePayload.text(role = msg.role, text = msg.content))
                    }
                }
        }

        val activeModel = conversation.modelId.ifBlank { profile.defaultModel }
        emitAll(
            apiClient.streamChatCompletion(
                profile = profile,
                modelId = activeModel,
                messages = payloadMessages,
                temperature = conversation.temperature,
                topP = conversation.topP,
                maxTokens = conversation.maxTokens
            )
        )
    }.flowOn(Dispatchers.IO)
}
