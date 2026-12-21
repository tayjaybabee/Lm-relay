package com.example.data.repository

import com.example.data.local.BackendType
import com.example.data.local.ConversationDao
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageDao
import com.example.data.local.MessageEntity
import com.example.data.local.ModelProfileDao
import com.example.data.local.ModelProfileEntity
import com.example.data.local.ServerProfileDao
import com.example.data.local.ServerProfileEntity
import com.example.data.local.SystemPromptDao
import com.example.data.local.SystemPromptEntity
import com.example.data.media.ImageAttachmentManager
import com.example.data.remote.ChatMessagePayload
import com.example.data.remote.ConnectionDiagnosticResult
import com.example.data.remote.LocalLlmApiClient
import com.example.data.remote.StreamEvent
import com.example.data.security.LocalCryptoVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

data class EffectiveModelDefaults(
    val systemPrompt: String,
    val systemPromptSourceLabel: String,
    val temperature: Float,
    val topP: Float,
    val maxTokens: Int,
    val modelProfile: ModelProfileEntity?
)

class LocalNodeRepository(
    private val serverProfileDao: ServerProfileDao,
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao,
    private val systemPromptDao: SystemPromptDao,
    private val modelProfileDao: ModelProfileDao,
    private val apiClient: LocalLlmApiClient,
    private val cryptoVault: LocalCryptoVault = LocalCryptoVault.getInstance()
) {
    val allProfiles: Flow<List<ServerProfileEntity>> =
        serverProfileDao.observeAllProfiles().map { list -> list.map(::decryptProfile) }
    val activeProfile: Flow<ServerProfileEntity?> =
        serverProfileDao.observeActiveProfile().map { it?.let(::decryptProfile) }
    val allConversations: Flow<List<ConversationEntity>> =
        conversationDao.observeAllConversations().map { list -> list.map(::decryptConversation) }
    val allSystemPrompts: Flow<List<SystemPromptEntity>> =
        systemPromptDao.observeAllPrompts().map { list -> list.map(::decryptSystemPrompt) }
    val allModelProfiles: Flow<List<ModelProfileEntity>> =
        modelProfileDao.observeAllModelProfiles().map { list -> list.map(::decryptModelProfile) }

    fun observeConversation(conversationId: Long): Flow<ConversationEntity?> =
        conversationDao.observeConversation(conversationId).map { it?.let(::decryptConversation) }

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        messageDao.observeMessages(conversationId)

    private fun encryptProfile(entity: ServerProfileEntity): ServerProfileEntity =
        entity.copy(apiKey = cryptoVault.encrypt(entity.apiKey))

    private fun decryptProfile(entity: ServerProfileEntity): ServerProfileEntity =
        entity.copy(apiKey = cryptoVault.decrypt(entity.apiKey))

    private fun encryptSystemPrompt(entity: SystemPromptEntity): SystemPromptEntity =
        entity.copy(content = cryptoVault.encrypt(entity.content))

    private fun decryptSystemPrompt(entity: SystemPromptEntity): SystemPromptEntity =
        entity.copy(content = cryptoVault.decrypt(entity.content))

    private fun encryptModelProfile(entity: ModelProfileEntity): ModelProfileEntity =
        entity.copy(customSystemPrompt = cryptoVault.encryptNullable(entity.customSystemPrompt))

    private fun decryptModelProfile(entity: ModelProfileEntity): ModelProfileEntity =
        entity.copy(customSystemPrompt = cryptoVault.decryptNullable(entity.customSystemPrompt))

    private fun encryptConversation(entity: ConversationEntity): ConversationEntity =
        entity.copy(systemPrompt = cryptoVault.encrypt(entity.systemPrompt))

    private fun decryptConversation(entity: ConversationEntity): ConversationEntity =
        entity.copy(systemPrompt = cryptoVault.decrypt(entity.systemPrompt))

    suspend fun migratePlaintextSecretsToEncrypted() {
        serverProfileDao.observeAllProfiles().first().forEach { row ->
            if (row.apiKey.isNotEmpty() && !cryptoVault.isEncrypted(row.apiKey)) {
                serverProfileDao.updateProfile(encryptProfile(row))
            }
        }
        systemPromptDao.observeAllPrompts().first().forEach { row ->
            if (row.content.isNotEmpty() && !cryptoVault.isEncrypted(row.content)) {
                systemPromptDao.updatePrompt(encryptSystemPrompt(row))
            }
        }
        modelProfileDao.observeAllModelProfiles().first().forEach { row ->
            val custom = row.customSystemPrompt
            if (!custom.isNullOrEmpty() && !cryptoVault.isEncrypted(custom)) {
                modelProfileDao.upsertModelProfile(encryptModelProfile(row))
            }
        }
        conversationDao.observeAllConversations().first().forEach { row ->
            if (row.systemPrompt.isNotEmpty() && !cryptoVault.isEncrypted(row.systemPrompt)) {
                conversationDao.updateConversation(encryptConversation(row))
            }
        }
    }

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
        val updated = encryptProfile(
            profile.copy(
                baseUrl = normalized,
                updatedAt = System.currentTimeMillis()
            )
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
                encryptProfile(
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
            )
        }
        return result
    }

    suspend fun ensureDefaultSystemPrompts() {
        if (systemPromptDao.countPrompts() == 0) {
            systemPromptDao.insertPrompt(
                encryptSystemPrompt(
                    SystemPromptEntity(
                        name = "Default Assistant",
                        content = ConversationEntity.DEFAULT_SYSTEM_PROMPT,
                        isGlobalDefault = true
                    )
                )
            )
            systemPromptDao.insertPrompt(
                encryptSystemPrompt(
                    SystemPromptEntity(
                        name = "Code Architect",
                        content = "You are a senior systems and software architect. Provide clean, idiomatic code with concise explanations and edge-case notes."
                    )
                )
            )
            systemPromptDao.insertPrompt(
                encryptSystemPrompt(
                    SystemPromptEntity(
                        name = "Bionic Analyst",
                        content = "You are a private enterprise analyst connected to a local BionicGPT instance. Synthesize technical answers clearly using structured headings and bullet points."
                    )
                )
            )
            systemPromptDao.insertPrompt(
                encryptSystemPrompt(
                    SystemPromptEntity(
                        name = "Raw / None",
                        content = ""
                    )
                )
            )
        }
    }

    suspend fun saveSystemPrompt(prompt: SystemPromptEntity, setAsGlobalDefault: Boolean): Long {
        val existingFlag = if (prompt.id != 0L) {
            systemPromptDao.getPromptById(prompt.id)?.isGlobalDefault ?: false
        } else false
        val cleaned = encryptSystemPrompt(
            prompt.copy(
                name = prompt.name.trim(),
                content = prompt.content.trim(),
                isGlobalDefault = if (setAsGlobalDefault) true else existingFlag,
                updatedAt = System.currentTimeMillis()
            )
        )
        val savedId = if (cleaned.id == 0L) {
            systemPromptDao.insertPrompt(cleaned.copy(isGlobalDefault = false))
        } else {
            systemPromptDao.updatePrompt(cleaned)
            cleaned.id
        }
        if (setAsGlobalDefault) {
            systemPromptDao.setGlobalDefault(savedId)
        }
        return savedId
    }

    suspend fun setGlobalDefaultSystemPrompt(promptId: Long) {
        systemPromptDao.setGlobalDefault(promptId)
    }

    suspend fun deleteSystemPrompt(prompt: SystemPromptEntity) {
        systemPromptDao.deletePrompt(prompt)
    }

    suspend fun getModelProfile(serverProfileId: Long, modelId: String): ModelProfileEntity? {
        val cleanModel = modelId.trim()
        if (cleanModel.isEmpty()) return null
        return modelProfileDao.getModelProfile(serverProfileId, cleanModel)?.let(::decryptModelProfile)
    }

    suspend fun upsertModelProfile(
        serverProfileId: Long,
        modelId: String,
        systemPromptId: Long?,
        customSystemPrompt: String?,
        temperature: Float,
        topP: Float,
        maxTokens: Int
    ): Long {
        val cleanModel = modelId.trim()
        val existing = modelProfileDao.getModelProfile(serverProfileId, cleanModel)
        val entity = encryptModelProfile(
            ModelProfileEntity(
                id = existing?.id ?: 0L,
                serverProfileId = serverProfileId,
                modelId = cleanModel,
                systemPromptId = systemPromptId,
                customSystemPrompt = customSystemPrompt?.trim(),
                temperature = temperature,
                topP = topP,
                maxTokens = maxTokens,
                updatedAt = System.currentTimeMillis()
            )
        )
        return modelProfileDao.upsertModelProfile(entity)
    }

    suspend fun deleteModelProfile(profileId: Long) {
        modelProfileDao.deleteModelProfileById(profileId)
    }

    suspend fun resolveEffectiveDefaults(
        serverProfileId: Long,
        modelId: String
    ): EffectiveModelDefaults {
        val modelProfile = if (modelId.isNotBlank()) {
            modelProfileDao.getModelProfile(serverProfileId, modelId.trim())?.let(::decryptModelProfile)
        } else null
        val modelNamedPrompt = modelProfile?.systemPromptId
            ?.let { systemPromptDao.getPromptById(it) }
            ?.let(::decryptSystemPrompt)
        val globalDefault = systemPromptDao.getGlobalDefaultPrompt()?.let(::decryptSystemPrompt)

        val (promptText, sourceLabel) = when {
            modelNamedPrompt != null ->
                modelNamedPrompt.content to "Model default: ${modelNamedPrompt.name}"
            modelProfile?.customSystemPrompt != null ->
                modelProfile.customSystemPrompt to "Model default: Custom"
            globalDefault != null ->
                globalDefault.content to "Global default: ${globalDefault.name}"
            else ->
                ConversationEntity.DEFAULT_SYSTEM_PROMPT to "Built-in default"
        }

        return EffectiveModelDefaults(
            systemPrompt = promptText,
            systemPromptSourceLabel = sourceLabel,
            temperature = modelProfile?.temperature ?: 0.7f,
            topP = modelProfile?.topP ?: 0.95f,
            maxTokens = modelProfile?.maxTokens ?: 2048,
            modelProfile = modelProfile
        )
    }

    suspend fun createConversation(
        profile: ServerProfileEntity,
        title: String = "New Session",
        modelId: String = profile.defaultModel,
        overrideSystemPrompt: String? = null,
        overrideTemperature: Float? = null,
        overrideTopP: Float? = null,
        overrideMaxTokens: Int? = null
    ): Long {
        val resolvedModel = modelId.ifBlank {
            profile.defaultModel.ifBlank { profile.cachedModels.firstOrNull().orEmpty() }
        }
        val defaults = resolveEffectiveDefaults(profile.id, resolvedModel)
        return conversationDao.insertConversation(
            encryptConversation(
                ConversationEntity(
                    title = title,
                    serverProfileId = profile.id,
                    modelId = resolvedModel,
                    systemPrompt = overrideSystemPrompt ?: defaults.systemPrompt,
                    temperature = overrideTemperature ?: defaults.temperature,
                    topP = overrideTopP ?: defaults.topP,
                    maxTokens = overrideMaxTokens ?: defaults.maxTokens
                )
            )
        )
    }

    suspend fun getConversationSnapshot(conversationId: Long): ConversationEntity? =
        conversationDao.getConversationById(conversationId)?.let(::decryptConversation)

    suspend fun updateConversation(conversation: ConversationEntity) {
        conversationDao.updateConversation(
            encryptConversation(conversation.copy(updatedAt = System.currentTimeMillis()))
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
