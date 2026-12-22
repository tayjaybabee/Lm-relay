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
import com.example.data.security.ConversationBackupItem
import com.example.data.security.LocalCryptoVault
import com.example.data.security.MessageBackupItem
import com.example.data.security.ModelProfileBackupItem
import com.example.data.security.ServerBackupItem
import com.example.data.security.SettingsBackupPayload
import com.example.data.security.SystemPromptBackupItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

data class SettingsImportSummary(
    val serversImported: Int,
    val promptsImported: Int,
    val modelProfilesImported: Int,
    val conversationsImported: Int = 0
)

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

    suspend fun buildSettingsBackupPayload(
        appVersionName: String,
        includeChats: Boolean = false
    ): SettingsBackupPayload {
        val servers = serverProfileDao.observeAllProfiles().first().map(::decryptProfile)
        val prompts = systemPromptDao.observeAllPrompts().first().map(::decryptSystemPrompt)
        val modelProfiles = modelProfileDao.observeAllModelProfiles().first().map(::decryptModelProfile)

        val serverExportIds = servers.associate { it.id to "srv_${it.id}" }
        val promptExportIds = prompts.associate { it.id to "prm_${it.id}" }

        val exportedConversations = if (includeChats) {
            val conversations = conversationDao.observeAllConversations().first().map(::decryptConversation)
            conversations.map { conv ->
                val messages = messageDao.getMessagesSnapshot(conv.id)
                ConversationBackupItem(
                    title = conv.title,
                    serverExportId = serverExportIds[conv.serverProfileId],
                    modelId = conv.modelId,
                    systemPrompt = conv.systemPrompt,
                    temperature = conv.temperature,
                    topP = conv.topP,
                    maxTokens = conv.maxTokens,
                    createdAt = conv.createdAt,
                    updatedAt = conv.updatedAt,
                    messages = messages.map { msg ->
                        MessageBackupItem(
                            role = msg.role,
                            content = msg.content,
                            reasoningContent = msg.reasoningContent,
                            modelId = msg.modelId,
                            latencyMs = msg.latencyMs,
                            tokensPerSecond = msg.tokensPerSecond,
                            totalTokens = msg.totalTokens,
                            isError = msg.isError,
                            createdAt = msg.createdAt
                        )
                    }
                )
            }
        } else {
            emptyList()
        }

        return SettingsBackupPayload(
            exportedAtEpochMs = System.currentTimeMillis(),
            appVersionName = appVersionName,
            servers = servers.map { server ->
                ServerBackupItem(
                    exportId = serverExportIds.getValue(server.id),
                    name = server.name,
                    backendType = server.backendType,
                    baseUrl = server.baseUrl,
                    apiKey = server.apiKey,
                    defaultModel = server.defaultModel,
                    isStreamingEnabled = server.isStreamingEnabled,
                    timeoutSeconds = server.timeoutSeconds,
                    isActive = server.isActive,
                    cachedModels = server.cachedModels
                )
            },
            systemPrompts = prompts.map { prompt ->
                SystemPromptBackupItem(
                    exportId = promptExportIds.getValue(prompt.id),
                    name = prompt.name,
                    content = prompt.content,
                    isGlobalDefault = prompt.isGlobalDefault
                )
            },
            modelProfiles = modelProfiles.mapNotNull { mp ->
                val srvKey = serverExportIds[mp.serverProfileId] ?: return@mapNotNull null
                ModelProfileBackupItem(
                    serverExportId = srvKey,
                    modelId = mp.modelId,
                    systemPromptExportId = mp.systemPromptId?.let { promptExportIds[it] },
                    customSystemPrompt = mp.customSystemPrompt,
                    temperature = mp.temperature,
                    topP = mp.topP,
                    maxTokens = mp.maxTokens
                )
            },
            conversations = exportedConversations
        )
    }

    suspend fun importSettingsBackup(
        payload: SettingsBackupPayload,
        replaceExisting: Boolean
    ): SettingsImportSummary {
        val validServers = payload.servers
            .take(MAX_IMPORT_SERVERS)
            .filter { it.name.isNotBlank() && it.baseUrl.isNotBlank() }
        val validPrompts = payload.systemPrompts
            .take(MAX_IMPORT_PROMPTS)
            .filter { it.name.isNotBlank() }
        val validModelProfiles = payload.modelProfiles
            .take(MAX_IMPORT_MODEL_PROFILES)
            .filter { it.serverExportId.isNotBlank() && it.modelId.isNotBlank() }
        val validConversations = payload.conversations
            .take(MAX_IMPORT_CONVERSATIONS)
            .filter { it.title.isNotBlank() || it.messages.isNotEmpty() }

        if (validServers.isEmpty() &&
            validPrompts.isEmpty() &&
            validModelProfiles.isEmpty() &&
            validConversations.isEmpty()
        ) {
            return SettingsImportSummary(0, 0, 0, 0)
        }

        if (replaceExisting) {
            modelProfileDao.deleteAllModelProfiles()
            if (validPrompts.isNotEmpty()) {
                systemPromptDao.deleteAllPrompts()
            }
            if (validServers.isNotEmpty()) {
                serverProfileDao.deleteAllProfiles()
            }
            if (validConversations.isNotEmpty()) {
                conversationDao.deleteAllConversations()
            }
        }

        val existingPromptsByName = systemPromptDao.observeAllPrompts().first()
            .associateBy { it.name.trim().lowercase() }
            .toMutableMap()
        val promptExportToDbId = mutableMapOf<String, Long>()
        var importedGlobalDefaultId: Long? = null
        var promptsImported = 0

        validPrompts.forEach { item ->
            val cleanName = item.name.trim()
            val cleanContent = item.content.trim()
            val match = if (!replaceExisting) existingPromptsByName[cleanName.lowercase()] else null
            val savedId = if (match != null) {
                systemPromptDao.updatePrompt(
                    encryptSystemPrompt(
                        match.copy(
                            name = cleanName,
                            content = cleanContent,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                )
                match.id
            } else {
                systemPromptDao.insertPrompt(
                    encryptSystemPrompt(
                        SystemPromptEntity(
                            name = cleanName,
                            content = cleanContent,
                            isGlobalDefault = false,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                )
            }
            promptExportToDbId[item.exportId] = savedId
            if (item.isGlobalDefault) {
                importedGlobalDefaultId = savedId
            }
            promptsImported++
        }
        importedGlobalDefaultId?.let { systemPromptDao.setGlobalDefault(it) }

        val existingServers = serverProfileDao.observeAllProfiles().first()
        val serverExportToDbId = mutableMapOf<String, Long>()
        var importedActiveServerId: Long? = null
        var firstImportedServerId: Long? = null
        var serversImported = 0

        validServers.forEach { item ->
            val cleanName = item.name.trim()
            val normalizedUrl = apiClient.normalizeBaseUrl(item.baseUrl) ?: item.baseUrl.trim()
            val safeBackend = runCatching { BackendType.valueOf(item.backendType).name }
                .getOrDefault(BackendType.CUSTOM.name)
            val safeTimeout = item.timeoutSeconds.coerceIn(10, 600)
            val cachedCsv = item.cachedModels
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString("\n")

            val match = if (!replaceExisting) {
                existingServers.firstOrNull {
                    it.baseUrl.equals(normalizedUrl, ignoreCase = true) &&
                        it.name.equals(cleanName, ignoreCase = true)
                } ?: existingServers.firstOrNull {
                    it.baseUrl.equals(normalizedUrl, ignoreCase = true)
                }
            } else null

            val savedId = if (match != null) {
                serverProfileDao.updateProfile(
                    encryptProfile(
                        match.copy(
                            name = cleanName,
                            backendType = safeBackend,
                            baseUrl = normalizedUrl,
                            apiKey = item.apiKey.trim(),
                            defaultModel = item.defaultModel.trim(),
                            isStreamingEnabled = item.isStreamingEnabled,
                            timeoutSeconds = safeTimeout,
                            cachedModelsCsv = cachedCsv.ifBlank { match.cachedModelsCsv },
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                )
                match.id
            } else {
                serverProfileDao.insertProfile(
                    encryptProfile(
                        ServerProfileEntity(
                            name = cleanName,
                            backendType = safeBackend,
                            baseUrl = normalizedUrl,
                            apiKey = item.apiKey.trim(),
                            defaultModel = item.defaultModel.trim(),
                            isStreamingEnabled = item.isStreamingEnabled,
                            timeoutSeconds = safeTimeout,
                            isActive = false,
                            cachedModelsCsv = cachedCsv,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                )
            }
            serverExportToDbId[item.exportId] = savedId
            if (firstImportedServerId == null) firstImportedServerId = savedId
            if (item.isActive) importedActiveServerId = savedId
            serversImported++
        }

        val activeTarget = importedActiveServerId ?: if (replaceExisting) firstImportedServerId else null
        if (activeTarget != null) {
            serverProfileDao.activateProfile(activeTarget)
        } else if (serverProfileDao.observeActiveProfile().first() == null) {
            firstImportedServerId?.let { serverProfileDao.activateProfile(it) }
        }

        var modelProfilesImported = 0
        validModelProfiles.forEach { item ->
            val mappedServerId = serverExportToDbId[item.serverExportId] ?: return@forEach
            val mappedPromptId = item.systemPromptExportId?.let { promptExportToDbId[it] }
            val cleanModelId = item.modelId.trim()
            if (cleanModelId.isEmpty()) return@forEach

            upsertModelProfile(
                serverProfileId = mappedServerId,
                modelId = cleanModelId,
                systemPromptId = mappedPromptId,
                customSystemPrompt = if (mappedPromptId != null) null else item.customSystemPrompt,
                temperature = item.temperature.coerceIn(0f, 2f),
                topP = item.topP.coerceIn(0.05f, 1f),
                maxTokens = item.maxTokens.coerceIn(128, 32768)
            )
            modelProfilesImported++
        }

        var conversationsImported = 0
        if (validConversations.isNotEmpty()) {
            val fallbackServerId = serverProfileDao.observeActiveProfile().first()?.id
                ?: firstImportedServerId
                ?: serverProfileDao.observeAllProfiles().first().firstOrNull()?.id
                ?: 0L
            val existingConvKeys = if (!replaceExisting) {
                conversationDao.observeAllConversations().first()
                    .map { it.title.trim() to it.createdAt }
                    .toMutableSet()
            } else {
                mutableSetOf()
            }

            validConversations.forEach { convItem ->
                val cleanTitle = convItem.title.trim().ifBlank { "Imported Session" }
                val createdAt = if (convItem.createdAt > 0L) convItem.createdAt else System.currentTimeMillis()
                val updatedAt = if (convItem.updatedAt > 0L) convItem.updatedAt else createdAt
                val dedupeKey = cleanTitle to createdAt
                if (!replaceExisting && existingConvKeys.contains(dedupeKey)) {
                    return@forEach
                }

                val mappedServerId = convItem.serverExportId?.let { serverExportToDbId[it] } ?: fallbackServerId
                val newConvId = conversationDao.insertConversation(
                    encryptConversation(
                        ConversationEntity(
                            title = cleanTitle,
                            serverProfileId = mappedServerId,
                            modelId = convItem.modelId.trim(),
                            systemPrompt = convItem.systemPrompt.trim(),
                            temperature = convItem.temperature.coerceIn(0f, 2f),
                            topP = convItem.topP.coerceIn(0.05f, 1f),
                            maxTokens = convItem.maxTokens.coerceIn(128, 32768),
                            createdAt = createdAt,
                            updatedAt = updatedAt
                        )
                    )
                )
                convItem.messages.take(MAX_IMPORT_MESSAGES_PER_CHAT).forEach { msgItem ->
                    val safeRole = when (msgItem.role.trim().lowercase()) {
                        "user", "assistant", "system" -> msgItem.role.trim().lowercase()
                        else -> "assistant"
                    }
                    messageDao.insertMessage(
                        MessageEntity(
                            conversationId = newConvId,
                            role = safeRole,
                            content = msgItem.content,
                            reasoningContent = msgItem.reasoningContent,
                            modelId = msgItem.modelId.trim(),
                            latencyMs = msgItem.latencyMs,
                            tokensPerSecond = msgItem.tokensPerSecond,
                            totalTokens = msgItem.totalTokens,
                            isError = msgItem.isError,
                            createdAt = if (msgItem.createdAt > 0L) msgItem.createdAt else createdAt
                        )
                    )
                }
                existingConvKeys.add(dedupeKey)
                conversationsImported++
            }
        }

        return SettingsImportSummary(
            serversImported = serversImported,
            promptsImported = promptsImported,
            modelProfilesImported = modelProfilesImported,
            conversationsImported = conversationsImported
        )
    }

    companion object {
        private const val MAX_IMPORT_SERVERS = 200
        private const val MAX_IMPORT_PROMPTS = 500
        private const val MAX_IMPORT_MODEL_PROFILES = 1000
        private const val MAX_IMPORT_CONVERSATIONS = 500
        private const val MAX_IMPORT_MESSAGES_PER_CHAT = 2000
    }
}
