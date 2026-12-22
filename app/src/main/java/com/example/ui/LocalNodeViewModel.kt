package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.export.ChatExportFormat
import com.example.data.export.ChatExporter
import com.example.data.local.BackendType
import com.example.data.local.ConversationEntity
import com.example.data.local.LocalNodeDatabase
import com.example.data.local.MessageEntity
import com.example.data.local.ModelProfileEntity
import com.example.data.local.ServerProfileEntity
import com.example.data.local.SystemPromptEntity
import com.example.data.media.ImageAttachmentManager
import com.example.data.media.ImageImportResult
import com.example.data.media.PendingImageAttachment
import com.example.data.remote.LocalLlmApiClient
import com.example.data.remote.StreamEvent
import com.example.data.repository.LocalNodeRepository
import com.example.data.security.BackupDecryptResult
import com.example.data.security.SettingsBackupCrypto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
    CHAT,
    SERVERS
}

data class StreamingMessageState(
    val isGenerating: Boolean = false,
    val conversationId: Long? = null,
    val content: String = "",
    val reasoning: String = "",
    val resolvedModel: String = ""
)

data class LocalNodeUiState(
    val activeScreen: AppScreen = AppScreen.CHAT,
    val isDarkTheme: Boolean = true,
    val profiles: List<ServerProfileEntity> = emptyList(),
    val activeProfile: ServerProfileEntity? = null,
    val conversations: List<ConversationEntity> = emptyList(),
    val currentConversation: ConversationEntity? = null,
    val messages: List<MessageEntity> = emptyList(),
    val systemPrompts: List<SystemPromptEntity> = emptyList(),
    val modelProfiles: List<ModelProfileEntity> = emptyList(),
    val streaming: StreamingMessageState = StreamingMessageState(),
    val testingProfileIds: Set<Long> = emptySet(),
    val draftInput: String = "",
    val pendingAttachments: List<PendingImageAttachment> = emptyList(),
    val isImportingImages: Boolean = false,
    val drawerSearchQuery: String = "",
    val showParametersSheet: Boolean = false,
    val showModelPicker: Boolean = false,
    val showSystemPromptsDialog: Boolean = false,
    val editingModelProfileTarget: Pair<Long, String>? = null,
    val snackbarMessage: String? = null
) {
    val activeModelId: String
        get() = currentConversation?.modelId?.takeIf { it.isNotBlank() }
            ?: activeProfile?.defaultModel?.takeIf { it.isNotBlank() }
            ?: activeProfile?.cachedModels?.firstOrNull()
            ?: ""

    val globalDefaultPrompt: SystemPromptEntity?
        get() = systemPrompts.firstOrNull { it.isGlobalDefault }

    val activeModelProfile: ModelProfileEntity?
        get() {
            val serverId = activeProfile?.id ?: return null
            val model = activeModelId
            if (model.isBlank()) return null
            return modelProfiles.firstOrNull { it.serverProfileId == serverId && it.modelId == model }
        }

    fun getModelProfile(serverProfileId: Long, modelId: String): ModelProfileEntity? =
        modelProfiles.firstOrNull { it.serverProfileId == serverProfileId && it.modelId == modelId }

    fun getSystemPromptById(id: Long?): SystemPromptEntity? =
        if (id == null) null else systemPrompts.firstOrNull { it.id == id }

    fun resolveEffectivePromptLabel(serverProfileId: Long?, modelId: String): Pair<String, String> {
        val modelProfile = if (serverProfileId != null && modelId.isNotBlank()) {
            getModelProfile(serverProfileId, modelId)
        } else null
        val named = getSystemPromptById(modelProfile?.systemPromptId)
        val global = globalDefaultPrompt
        return when {
            named != null -> named.content to "Model default: ${named.name}"
            modelProfile?.customSystemPrompt != null ->
                modelProfile.customSystemPrompt to "Model default: Custom"
            global != null -> global.content to "Global default: ${global.name}"
            else -> ConversationEntity.DEFAULT_SYSTEM_PROMPT to "Built-in default"
        }
    }

    val filteredConversations: List<ConversationEntity>
        get() = if (drawerSearchQuery.isBlank()) {
            conversations
        } else {
            val q = drawerSearchQuery.trim()
            conversations.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.modelId.contains(q, ignoreCase = true)
            }
        }
}

private data class SessionUiControls(
    val activeScreen: AppScreen = AppScreen.CHAT,
    val isDarkTheme: Boolean = true,
    val draftInput: String = "",
    val pendingAttachments: List<PendingImageAttachment> = emptyList(),
    val isImportingImages: Boolean = false,
    val drawerSearchQuery: String = "",
    val testingProfileIds: Set<Long> = emptySet(),
    val showParametersSheet: Boolean = false,
    val showModelPicker: Boolean = false,
    val showSystemPromptsDialog: Boolean = false,
    val editingModelProfileTarget: Pair<Long, String>? = null,
    val snackbarMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class LocalNodeViewModel(application: Application) : AndroidViewModel(application) {

    private val database = LocalNodeDatabase.getInstance(application)
    private val apiClient = LocalLlmApiClient()
    private val repository = LocalNodeRepository(
        database = database,
        serverProfileDao = database.serverProfileDao(),
        conversationDao = database.conversationDao(),
        messageDao = database.messageDao(),
        systemPromptDao = database.systemPromptDao(),
        modelProfileDao = database.modelProfileDao(),
        apiClient = apiClient
    )

    private val selectedConversationId = MutableStateFlow<Long?>(null)
    private val streamingState = MutableStateFlow(StreamingMessageState())
    private val controls = MutableStateFlow(SessionUiControls())

    private var generationJob: Job? = null

    private val currentConversationFlow = selectedConversationId.flatMapLatest { id ->
        if (id == null) flowOf(null) else repository.observeConversation(id)
    }

    private val messagesFlow = selectedConversationId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeMessages(id)
    }

    private val defaultsBundleFlow = combine(
        repository.allSystemPrompts,
        repository.allModelProfiles
    ) { prompts, modelProfiles ->
        prompts to modelProfiles
    }

    val uiState: StateFlow<LocalNodeUiState> = combine(
        repository.allProfiles,
        repository.activeProfile,
        repository.allConversations,
        currentConversationFlow,
        messagesFlow,
        defaultsBundleFlow,
        streamingState,
        controls
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profiles = values[0] as List<ServerProfileEntity>
        val activeProfile = values[1] as ServerProfileEntity?
        @Suppress("UNCHECKED_CAST")
        val conversations = values[2] as List<ConversationEntity>
        val currentConversation = values[3] as ConversationEntity?
        @Suppress("UNCHECKED_CAST")
        val messages = values[4] as List<MessageEntity>
        @Suppress("UNCHECKED_CAST")
        val (prompts, modelProfiles) = values[5] as Pair<List<SystemPromptEntity>, List<ModelProfileEntity>>
        val streaming = values[6] as StreamingMessageState
        val ctrl = values[7] as SessionUiControls

        LocalNodeUiState(
            activeScreen = ctrl.activeScreen,
            isDarkTheme = ctrl.isDarkTheme,
            profiles = profiles,
            activeProfile = activeProfile ?: profiles.firstOrNull(),
            conversations = conversations,
            currentConversation = currentConversation,
            messages = messages,
            systemPrompts = prompts,
            modelProfiles = modelProfiles,
            streaming = streaming,
            testingProfileIds = ctrl.testingProfileIds,
            draftInput = ctrl.draftInput,
            pendingAttachments = ctrl.pendingAttachments,
            isImportingImages = ctrl.isImportingImages,
            drawerSearchQuery = ctrl.drawerSearchQuery,
            showParametersSheet = ctrl.showParametersSheet,
            showModelPicker = ctrl.showModelPicker,
            showSystemPromptsDialog = ctrl.showSystemPromptsDialog,
            editingModelProfileTarget = ctrl.editingModelProfileTarget,
            snackbarMessage = ctrl.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LocalNodeUiState()
    )

    init {
        viewModelScope.launch {
            repository.migratePlaintextSecretsToEncrypted()
            repository.ensureDefaultProfiles()
            repository.ensureDefaultSystemPrompts()
        }
    }

    fun navigateTo(screen: AppScreen) {
        controls.update { it.copy(activeScreen = screen) }
    }

    fun toggleTheme() {
        controls.update { it.copy(isDarkTheme = !it.isDarkTheme) }
    }

    fun updateDraftInput(text: String) {
        controls.update { it.copy(draftInput = text) }
    }

    fun updateDrawerSearchQuery(query: String) {
        controls.update { it.copy(drawerSearchQuery = query) }
    }

    fun setParametersSheetVisible(visible: Boolean) {
        controls.update { it.copy(showParametersSheet = visible) }
    }

    fun setModelPickerVisible(visible: Boolean) {
        controls.update { it.copy(showModelPicker = visible) }
    }

    fun setSystemPromptsDialogVisible(visible: Boolean) {
        controls.update { it.copy(showSystemPromptsDialog = visible) }
    }

    fun openModelProfileEditor(serverProfileId: Long, modelId: String) {
        val cleanModel = modelId.trim()
        if (cleanModel.isEmpty()) return
        controls.update { it.copy(editingModelProfileTarget = serverProfileId to cleanModel) }
    }

    fun closeModelProfileEditor() {
        controls.update { it.copy(editingModelProfileTarget = null) }
    }

    fun dismissSnackbar() {
        controls.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(message: String) {
        controls.update { it.copy(snackbarMessage = message) }
    }

    fun selectConversation(conversationId: Long) {
        if (streamingState.value.isGenerating && streamingState.value.conversationId != conversationId) {
            stopGeneration()
        }
        selectedConversationId.value = conversationId
        controls.update { it.copy(activeScreen = AppScreen.CHAT) }
    }

    fun startNewChat() {
        if (streamingState.value.isGenerating) {
            stopGeneration()
        }
        selectedConversationId.value = null
        controls.update { it.copy(activeScreen = AppScreen.CHAT) }
    }

    fun attachImages(uris: List<Uri>, onComplete: (() -> Unit)? = null) {
        if (uris.isEmpty()) {
            onComplete?.invoke()
            return
        }
        val currentCount = controls.value.pendingAttachments.size
        val remainingSlots = (MAX_ATTACHMENTS - currentCount).coerceAtLeast(0)
        if (remainingSlots == 0) {
            showMessage("Maximum of $MAX_ATTACHMENTS images per message.")
            onComplete?.invoke()
            return
        }

        val toImport = uris.take(remainingSlots)
        val trimmedCount = uris.size - toImport.size

        viewModelScope.launch {
            controls.update { it.copy(isImportingImages = true) }
            try {
                val imported = mutableListOf<PendingImageAttachment>()
                var failedCount = 0
                var lastFailureReason: String? = null
                for (uri in toImport) {
                    when (val result = ImageAttachmentManager.importImageFromUri(getApplication(), uri)) {
                        is ImageImportResult.Success -> imported.add(result.attachment)
                        is ImageImportResult.Failure -> {
                            failedCount++
                            lastFailureReason = result.reason
                        }
                    }
                }
                if (imported.isNotEmpty()) {
                    controls.update {
                        it.copy(
                            pendingAttachments = (it.pendingAttachments + imported).take(MAX_ATTACHMENTS)
                        )
                    }
                }
                when {
                    failedCount > 0 && imported.isEmpty() ->
                        showMessage(lastFailureReason ?: "Could not read the selected image.")
                    failedCount > 0 ->
                        showMessage("Attached ${imported.size} image(s); $failedCount failed.")
                    trimmedCount > 0 ->
                        showMessage("Attached up to $MAX_ATTACHMENTS images per message.")
                }
            } finally {
                controls.update { it.copy(isImportingImages = false) }
                onComplete?.invoke()
            }
        }
    }

    fun removePendingAttachment(attachmentId: String) {
        val removed = controls.value.pendingAttachments.find { it.id == attachmentId }
        controls.update { ctrl ->
            ctrl.copy(pendingAttachments = ctrl.pendingAttachments.filterNot { it.id == attachmentId })
        }
        if (removed != null) {
            viewModelScope.launch(Dispatchers.IO) {
                ImageAttachmentManager.deleteAttachmentFile(getApplication(), removed.filePath)
            }
        }
    }

    fun deleteConversation(conversationId: Long) {
        viewModelScope.launch {
            if (selectedConversationId.value == conversationId) {
                if (streamingState.value.isGenerating) stopGeneration()
                selectedConversationId.value = null
            }
            val existingMessages = repository.getMessagesSnapshot(conversationId)
            val imagePaths = existingMessages.flatMap { it.imagePaths }
            repository.deleteConversation(conversationId)
            if (imagePaths.isNotEmpty()) {
                launch(Dispatchers.IO) {
                    imagePaths.forEach { path ->
                        ImageAttachmentManager.deleteAttachmentFile(getApplication(), path)
                    }
                }
            }
            showMessage("Session deleted")
        }
    }

    fun saveSystemPrompt(
        existingId: Long,
        name: String,
        content: String,
        setAsGlobalDefault: Boolean
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            showMessage("Enter a name for the system prompt.")
            return
        }
        viewModelScope.launch {
            val savedId = repository.saveSystemPrompt(
                prompt = SystemPromptEntity(
                    id = existingId,
                    name = cleanName,
                    content = content
                ),
                setAsGlobalDefault = setAsGlobalDefault
            )
            if (savedId > 0L) {
                showMessage(
                    if (setAsGlobalDefault) {
                        "Saved \"$cleanName\" as global default"
                    } else {
                        "Saved prompt \"$cleanName\""
                    }
                )
            }
        }
    }

    fun setGlobalDefaultSystemPrompt(prompt: SystemPromptEntity) {
        viewModelScope.launch {
            repository.setGlobalDefaultSystemPrompt(prompt.id)
            showMessage("\"${prompt.name}\" set as global default")
        }
    }

    fun deleteSystemPrompt(prompt: SystemPromptEntity) {
        viewModelScope.launch {
            repository.deleteSystemPrompt(prompt)
            showMessage("Deleted prompt \"${prompt.name}\"")
        }
    }

    fun applySystemPromptToSession(prompt: SystemPromptEntity) {
        viewModelScope.launch {
            val currentConv = uiState.value.currentConversation
            if (currentConv != null) {
                repository.updateConversation(currentConv.copy(systemPrompt = prompt.content))
            } else {
                val activeProfile = uiState.value.activeProfile ?: return@launch
                val newId = repository.createConversation(
                    profile = activeProfile,
                    title = "New Session",
                    modelId = uiState.value.activeModelId,
                    overrideSystemPrompt = prompt.content
                )
                selectedConversationId.value = newId
            }
            controls.update {
                it.copy(
                    showSystemPromptsDialog = false,
                    snackbarMessage = "Applied \"${prompt.name}\" to session"
                )
            }
        }
    }

    fun saveModelProfile(
        serverProfileId: Long,
        modelId: String,
        systemPromptId: Long?,
        customSystemPrompt: String?,
        temperature: Float,
        topP: Float,
        maxTokens: Int
    ) {
        val cleanModel = modelId.trim()
        if (cleanModel.isEmpty()) return
        viewModelScope.launch {
            repository.upsertModelProfile(
                serverProfileId = serverProfileId,
                modelId = cleanModel,
                systemPromptId = systemPromptId,
                customSystemPrompt = customSystemPrompt,
                temperature = temperature,
                topP = topP,
                maxTokens = maxTokens
            )
            // If editing the currently open session's model & node, also sync live session params.
            val currentConv = uiState.value.currentConversation
            if (currentConv != null &&
                currentConv.serverProfileId == serverProfileId &&
                currentConv.modelId == cleanModel
            ) {
                val defaults = repository.resolveEffectiveDefaults(serverProfileId, cleanModel)
                repository.updateConversation(
                    currentConv.copy(
                        systemPrompt = defaults.systemPrompt,
                        temperature = defaults.temperature,
                        topP = defaults.topP,
                        maxTokens = defaults.maxTokens
                    )
                )
            }
            controls.update {
                it.copy(
                    editingModelProfileTarget = null,
                    snackbarMessage = "Saved profile for $cleanModel"
                )
            }
        }
    }

    fun deleteModelProfile(profile: ModelProfileEntity) {
        viewModelScope.launch {
            repository.deleteModelProfile(profile.id)
            controls.update {
                it.copy(
                    editingModelProfileTarget = null,
                    snackbarMessage = "Removed profile for ${profile.modelId}"
                )
            }
        }
    }

    fun selectModel(modelId: String) {
        val trimmed = modelId.trim()
        viewModelScope.launch {
            val activeProfile = uiState.value.activeProfile
            if (activeProfile != null) {
                repository.saveProfile(activeProfile.copy(defaultModel = trimmed), activate = false)
            }
            val currentConv = uiState.value.currentConversation
            val defaults = activeProfile?.let { repository.resolveEffectiveDefaults(it.id, trimmed) }
            if (currentConv != null) {
                repository.updateConversation(
                    if (defaults != null && defaults.modelProfile != null) {
                        currentConv.copy(
                            modelId = trimmed,
                            systemPrompt = defaults.systemPrompt,
                            temperature = defaults.temperature,
                            topP = defaults.topP,
                            maxTokens = defaults.maxTokens
                        )
                    } else {
                        currentConv.copy(modelId = trimmed)
                    }
                )
            }
            val msg = if (defaults?.modelProfile != null) {
                "Loaded saved profile for $trimmed"
            } else null
            controls.update {
                it.copy(
                    showModelPicker = false,
                    snackbarMessage = msg ?: it.snackbarMessage
                )
            }
        }
    }

    fun updateSessionParameters(
        systemPrompt: String,
        temperature: Float,
        topP: Float,
        maxTokens: Int
    ) {
        viewModelScope.launch {
            val currentConv = uiState.value.currentConversation
            if (currentConv != null) {
                repository.updateConversation(
                    currentConv.copy(
                        systemPrompt = systemPrompt.trim(),
                        temperature = temperature,
                        topP = topP,
                        maxTokens = maxTokens
                    )
                )
            } else {
                val activeProfile = uiState.value.activeProfile ?: return@launch
                val newId = repository.createConversation(
                    profile = activeProfile,
                    title = "New Session",
                    modelId = uiState.value.activeModelId,
                    overrideSystemPrompt = systemPrompt.trim(),
                    overrideTemperature = temperature,
                    overrideTopP = topP,
                    overrideMaxTokens = maxTokens
                )
                selectedConversationId.value = newId
            }
            controls.update {
                it.copy(
                    showParametersSheet = false,
                    snackbarMessage = "Session parameters updated"
                )
            }
        }
    }

    fun saveSessionAsModelProfile(
        systemPrompt: String,
        selectedPromptId: Long?,
        temperature: Float,
        topP: Float,
        maxTokens: Int
    ) {
        val activeProfile = uiState.value.activeProfile ?: run {
            showMessage("Select a local server node first.")
            return
        }
        val modelId = uiState.value.activeModelId.trim()
        if (modelId.isEmpty()) {
            showMessage("Select a model first before saving a model profile.")
            return
        }
        viewModelScope.launch {
            repository.upsertModelProfile(
                serverProfileId = activeProfile.id,
                modelId = modelId,
                systemPromptId = selectedPromptId,
                customSystemPrompt = if (selectedPromptId == null) systemPrompt.trim() else null,
                temperature = temperature,
                topP = topP,
                maxTokens = maxTokens
            )
            // Keep current conversation synced too
            val currentConv = uiState.value.currentConversation
            if (currentConv != null) {
                repository.updateConversation(
                    currentConv.copy(
                        systemPrompt = systemPrompt.trim(),
                        temperature = temperature,
                        topP = topP,
                        maxTokens = maxTokens
                    )
                )
            }
            showMessage("Saved default profile for $modelId on ${activeProfile.name}")
        }
    }

    fun saveServerProfile(
        existingId: Long,
        name: String,
        backendType: BackendType,
        baseUrl: String,
        apiKey: String,
        defaultModel: String,
        isStreamingEnabled: Boolean,
        timeoutSeconds: Int,
        activateImmediately: Boolean
    ) {
        viewModelScope.launch {
            val existing = uiState.value.profiles.find { it.id == existingId }
            val entity = ServerProfileEntity(
                id = existingId,
                name = name.trim().ifBlank { backendType.displayName },
                backendType = backendType.name,
                baseUrl = baseUrl.trim(),
                apiKey = apiKey.trim(),
                defaultModel = defaultModel.trim(),
                isStreamingEnabled = isStreamingEnabled,
                timeoutSeconds = timeoutSeconds.coerceIn(15, 600),
                isActive = existing?.isActive ?: activateImmediately,
                lastLatencyMs = existing?.lastLatencyMs,
                lastStatusOk = existing?.lastStatusOk,
                lastStatusMessage = existing?.lastStatusMessage.orEmpty(),
                cachedModelsCsv = existing?.cachedModelsCsv.orEmpty()
            )
            val savedId = repository.saveProfile(entity, activate = activateImmediately || existing == null)
            showMessage("Saved ${entity.name}")
            // Trigger live diagnostic ping on the newly saved profile
            val refreshed = entity.copy(id = savedId)
            testServerConnection(refreshed)
        }
    }

    fun activateServerProfile(profile: ServerProfileEntity) {
        viewModelScope.launch {
            repository.activateProfile(profile.id)
            showMessage("Switched active server to ${profile.name}")
            testServerConnection(profile)
        }
    }

    fun deleteServerProfile(profile: ServerProfileEntity) {
        viewModelScope.launch {
            val all = uiState.value.profiles
            if (all.size <= 1) {
                showMessage("Keep at least one server profile configured.")
                return@launch
            }
            repository.deleteProfile(profile)
            if (profile.isActive) {
                val fallback = all.firstOrNull { it.id != profile.id }
                if (fallback != null) {
                    repository.activateProfile(fallback.id)
                }
            }
            showMessage("Removed ${profile.name}")
        }
    }

    fun testServerConnection(profile: ServerProfileEntity) {
        viewModelScope.launch {
            controls.update { it.copy(testingProfileIds = it.testingProfileIds + profile.id) }
            try {
                val result = repository.testConnection(profile)
                showMessage(result.statusMessage)
            } finally {
                controls.update { it.copy(testingProfileIds = it.testingProfileIds - profile.id) }
            }
        }
    }

    fun sendPrompt(overrideText: String? = null) {
        val text = (overrideText ?: uiState.value.draftInput).trim()
        val attachments = if (overrideText != null) emptyList() else uiState.value.pendingAttachments
        if ((text.isEmpty() && attachments.isEmpty()) || streamingState.value.isGenerating) return

        val profile = uiState.value.activeProfile
        if (profile == null) {
            showMessage("Add and activate a local server first.")
            navigateTo(AppScreen.SERVERS)
            return
        }

        if (overrideText == null) {
            controls.update {
                it.copy(
                    draftInput = "",
                    pendingAttachments = emptyList()
                )
            }
        } else {
            controls.update { it.copy(draftInput = "") }
        }

        val fallbackTitle = text.ifBlank {
            if (attachments.size == 1) "Image Upload" else "${attachments.size} Images"
        }.replace("\n", " ").take(48)

        viewModelScope.launch {
            val conversationId = selectedConversationId.value ?: run {
                val createdId = repository.createConversation(
                    profile = profile,
                    title = fallbackTitle,
                    modelId = profile.defaultModel.ifBlank {
                        profile.cachedModels.firstOrNull().orEmpty()
                    }
                )
                selectedConversationId.value = createdId
                createdId
            }

            val existingMessages = repository.getMessagesSnapshot(conversationId)
            val currentConv = repository.getConversationSnapshot(conversationId)
                ?: uiState.value.currentConversation?.takeIf { it.id == conversationId }
                ?: ConversationEntity(
                    id = conversationId,
                    title = fallbackTitle,
                    serverProfileId = profile.id,
                    modelId = profile.defaultModel
                )

            if (existingMessages.isEmpty() && currentConv.title == "New Session") {
                repository.updateConversation(
                    currentConv.copy(title = fallbackTitle)
                )
            }

            val userMsg = MessageEntity(
                conversationId = conversationId,
                role = "user",
                content = text,
                modelId = currentConv.modelId,
                imagePathsCsv = attachments.joinToString("\n") { it.filePath }
            )
            repository.insertMessage(userMsg)

            val fullHistory = existingMessages + userMsg
            startStreamingResponse(
                profile = profile,
                conversation = currentConv,
                history = fullHistory
            )
        }
    }

    fun regenerateLastResponse() {
        if (streamingState.value.isGenerating) return
        val profile = uiState.value.activeProfile ?: return
        val conversation = uiState.value.currentConversation ?: return

        viewModelScope.launch {
            val snapshot = repository.getMessagesSnapshot(conversation.id)
            if (snapshot.isEmpty()) return@launch
            val last = snapshot.last()
            val trimmedHistory = if (last.role == "assistant") {
                repository.deleteMessage(last.id)
                snapshot.dropLast(1)
            } else {
                snapshot
            }
            if (trimmedHistory.isEmpty()) return@launch

            startStreamingResponse(
                profile = profile,
                conversation = conversation,
                history = trimmedHistory
            )
        }
    }

    fun stopGeneration() {
        val current = streamingState.value
        if (!current.isGenerating) return
        generationJob?.cancel()
        generationJob = null

        val convId = current.conversationId
        val partialContent = current.content
        val partialReasoning = current.reasoning
        val model = current.resolvedModel

        streamingState.value = StreamingMessageState()

        if (convId != null && (partialContent.isNotBlank() || partialReasoning.isNotBlank())) {
            viewModelScope.launch {
                repository.insertMessage(
                    MessageEntity(
                        conversationId = convId,
                        role = "assistant",
                        content = partialContent.ifBlank { "(Generation stopped)" },
                        reasoningContent = partialReasoning,
                        modelId = model
                    )
                )
            }
        }
    }

    private fun startStreamingResponse(
        profile: ServerProfileEntity,
        conversation: ConversationEntity,
        history: List<MessageEntity>
    ) {
        generationJob?.cancel()
        val activeModel = conversation.modelId.ifBlank {
            profile.defaultModel.ifBlank { profile.cachedModels.firstOrNull().orEmpty() }
        }
        streamingState.value = StreamingMessageState(
            isGenerating = true,
            conversationId = conversation.id,
            content = "",
            reasoning = "",
            resolvedModel = activeModel
        )

        generationJob = viewModelScope.launch {
            val contentBuilder = StringBuilder()
            val reasoningBuilder = StringBuilder()
            var finalModel = activeModel

            try {
                repository.streamCompletion(profile, conversation, history).collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> {
                            if (event.contentDelta.isNotEmpty()) {
                                contentBuilder.append(event.contentDelta)
                            }
                            if (event.reasoningDelta.isNotEmpty()) {
                                reasoningBuilder.append(event.reasoningDelta)
                            }
                            if (!event.resolvedModel.isNullOrBlank()) {
                                finalModel = event.resolvedModel
                            }
                            streamingState.value = StreamingMessageState(
                                isGenerating = true,
                                conversationId = conversation.id,
                                content = contentBuilder.toString(),
                                reasoning = reasoningBuilder.toString(),
                                resolvedModel = finalModel
                            )
                        }
                        is StreamEvent.Completed -> {
                            val resolved = event.resolvedModel?.takeIf { it.isNotBlank() } ?: finalModel
                            val finalContent = contentBuilder.toString().trim()
                            val finalReasoning = reasoningBuilder.toString().trim()
                            streamingState.value = StreamingMessageState()

                            repository.insertMessage(
                                MessageEntity(
                                    conversationId = conversation.id,
                                    role = "assistant",
                                    content = finalContent.ifEmpty { "(Server returned an empty response)" },
                                    reasoningContent = finalReasoning,
                                    modelId = resolved,
                                    latencyMs = event.ttftMs ?: event.totalDurationMs,
                                    tokensPerSecond = event.tokensPerSecond,
                                    totalTokens = event.totalTokens
                                )
                            )
                            repository.updateConversation(
                                conversation.copy(
                                    modelId = resolved.ifBlank { conversation.modelId },
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                        is StreamEvent.Failure -> {
                            streamingState.value = StreamingMessageState()
                            val partial = contentBuilder.toString().trim()
                            val errorBody = buildString {
                                if (partial.isNotEmpty()) {
                                    append(partial)
                                    append("\n\n---\n")
                                }
                                append(event.message)
                            }
                            repository.insertMessage(
                                MessageEntity(
                                    conversationId = conversation.id,
                                    role = "assistant",
                                    content = errorBody,
                                    reasoningContent = reasoningBuilder.toString().trim(),
                                    modelId = finalModel,
                                    isError = true
                                )
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                // Handled gracefully by stopGeneration()
            } finally {
                if (streamingState.value.isGenerating) {
                    streamingState.value = StreamingMessageState()
                }
            }
        }
    }

    fun exportEncryptedBackup(
        targetUri: Uri,
        passphrase: String,
        includeChats: Boolean = false,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val payload = repository.buildSettingsBackupPayload(
                        appVersionName = BuildConfig.VERSION_NAME,
                        includeChats = includeChats
                    )
                    val encryptedJson = SettingsBackupCrypto.encryptPayload(payload, passphrase)
                    val outputStream = getApplication<Application>().contentResolver
                        .openOutputStream(targetUri, "wt")
                        ?: getApplication<Application>().contentResolver.openOutputStream(targetUri)
                        ?: return@withContext false to "Could not open destination file for writing."
                    outputStream.use { out ->
                        out.write(encryptedJson.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                    val parts = buildList {
                        add("${payload.servers.size} servers")
                        add("${payload.systemPrompts.size} prompts")
                        add("${payload.modelProfiles.size} model profiles")
                        if (includeChats) add("${payload.conversations.size} chats")
                    }
                    true to "Encrypted backup saved (${parts.joinToString(", ")})."
                } catch (e: IllegalArgumentException) {
                    false to (e.message ?: "Invalid encryption key.")
                } catch (_: Exception) {
                    false to "Failed to export encrypted backup."
                }
            }
            if (result.first) {
                showMessage(result.second)
            }
            onResult(result.first, result.second)
        }
    }

    fun importEncryptedBackup(
        sourceUri: Uri,
        passphrase: String,
        replaceExisting: Boolean,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val rawText = readBoundedUtf8FromUri(sourceUri)
                        ?: return@withContext false to "Could not read the selected backup file (or file exceeds 5 MB)."
                    when (val decrypted = SettingsBackupCrypto.decryptPayload(rawText, passphrase)) {
                        is BackupDecryptResult.Failure -> false to decrypted.reason
                        is BackupDecryptResult.Success -> {
                            val summary = repository.importSettingsBackup(
                                payload = decrypted.payload,
                                replaceExisting = replaceExisting
                            )
                            if (summary.serversImported == 0 &&
                                summary.promptsImported == 0 &&
                                summary.modelProfilesImported == 0 &&
                                summary.conversationsImported == 0
                            ) {
                                if (replaceExisting) {
                                    true to "Replaced settings and cleared all servers, prompts, profiles, and chats."
                                } else {
                                    false to "Backup decrypted, but contained no servers, prompts, profiles, or chats."
                                }
                            } else {
                                val parts = buildList {
                                    add("${summary.serversImported} server(s)")
                                    add("${summary.promptsImported} prompt(s)")
                                    add("${summary.modelProfilesImported} model profile(s)")
                                    if (summary.conversationsImported > 0) {
                                        add("${summary.conversationsImported} chat(s)")
                                    }
                                }
                                true to "Imported ${parts.joinToString(", ")}."
                            }
                        }
                    }
                } catch (_: Exception) {
                    false to "Failed to import backup file."
                }
            }
            if (result.first) {
                showMessage(result.second)
            }
            onResult(result.first, result.second)
        }
    }

    fun exportCurrentChat(
        targetUri: Uri,
        format: ChatExportFormat,
        includeSystemPrompt: Boolean,
        includeReasoning: Boolean,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val state = uiState.value
        val conversation = state.currentConversation
        if (conversation == null || state.messages.isEmpty()) {
            onResult(false, "There are no messages in this chat to export yet.")
            return
        }
        val serverName = state.profiles.firstOrNull { it.id == conversation.serverProfileId }?.name
            ?: state.activeProfile?.name
            ?: ""

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val freshConversation = repository.getConversationSnapshot(conversation.id) ?: conversation
                    val freshMessages = repository.getMessagesSnapshot(conversation.id)
                    if (freshMessages.isEmpty()) {
                        return@withContext false to "There are no messages in this chat to export yet."
                    }
                    val exportedContent = ChatExporter.exportChat(
                        conversation = freshConversation,
                        messages = freshMessages,
                        serverName = serverName,
                        format = format,
                        includeSystemPrompt = includeSystemPrompt,
                        includeReasoning = includeReasoning
                    )
                    val outputStream = getApplication<Application>().contentResolver
                        .openOutputStream(targetUri, "wt")
                        ?: getApplication<Application>().contentResolver.openOutputStream(targetUri)
                        ?: return@withContext false to "Could not open destination file for writing."
                    outputStream.use { out ->
                        out.write(exportedContent.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                    true to "Exported chat (${freshMessages.size} messages) as ${format.label}."
                } catch (_: Exception) {
                    false to "Failed to export chat."
                }
            }
            if (result.first) {
                showMessage(result.second)
            }
            onResult(result.first, result.second)
        }
    }

    private fun readBoundedUtf8FromUri(uri: Uri): String? {
        val resolver = getApplication<Application>().contentResolver
        val stream = resolver.openInputStream(uri) ?: return null
        stream.use { input ->
            val buffer = ByteArray(8192)
            val output = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > SettingsBackupCrypto.MAX_BACKUP_BYTES) {
                    return null
                }
                output.write(buffer, 0, read)
            }
            return output.toString(Charsets.UTF_8.name())
        }
    }

    companion object {
        const val MAX_ATTACHMENTS = 4
    }
}
