package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BackendType
import com.example.data.local.ConversationEntity
import com.example.data.local.LocalNodeDatabase
import com.example.data.local.MessageEntity
import com.example.data.local.ServerProfileEntity
import com.example.data.media.ImageAttachmentManager
import com.example.data.media.ImageImportResult
import com.example.data.media.PendingImageAttachment
import com.example.data.remote.LocalLlmApiClient
import com.example.data.remote.StreamEvent
import com.example.data.repository.LocalNodeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
    val streaming: StreamingMessageState = StreamingMessageState(),
    val testingProfileIds: Set<Long> = emptySet(),
    val draftInput: String = "",
    val pendingAttachments: List<PendingImageAttachment> = emptyList(),
    val isImportingImages: Boolean = false,
    val drawerSearchQuery: String = "",
    val showParametersSheet: Boolean = false,
    val showModelPicker: Boolean = false,
    val snackbarMessage: String? = null
) {
    val activeModelId: String
        get() = currentConversation?.modelId?.takeIf { it.isNotBlank() }
            ?: activeProfile?.defaultModel?.takeIf { it.isNotBlank() }
            ?: activeProfile?.cachedModels?.firstOrNull()
            ?: ""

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
    val snackbarMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class LocalNodeViewModel(application: Application) : AndroidViewModel(application) {

    private val database = LocalNodeDatabase.getInstance(application)
    private val apiClient = LocalLlmApiClient()
    private val repository = LocalNodeRepository(
        serverProfileDao = database.serverProfileDao(),
        conversationDao = database.conversationDao(),
        messageDao = database.messageDao(),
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

    val uiState: StateFlow<LocalNodeUiState> = combine(
        repository.allProfiles,
        repository.activeProfile,
        repository.allConversations,
        currentConversationFlow,
        messagesFlow,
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
        val streaming = values[5] as StreamingMessageState
        val ctrl = values[6] as SessionUiControls

        LocalNodeUiState(
            activeScreen = ctrl.activeScreen,
            isDarkTheme = ctrl.isDarkTheme,
            profiles = profiles,
            activeProfile = activeProfile ?: profiles.firstOrNull(),
            conversations = conversations,
            currentConversation = currentConversation,
            messages = messages,
            streaming = streaming,
            testingProfileIds = ctrl.testingProfileIds,
            draftInput = ctrl.draftInput,
            pendingAttachments = ctrl.pendingAttachments,
            isImportingImages = ctrl.isImportingImages,
            drawerSearchQuery = ctrl.drawerSearchQuery,
            showParametersSheet = ctrl.showParametersSheet,
            showModelPicker = ctrl.showModelPicker,
            snackbarMessage = ctrl.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LocalNodeUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultProfiles()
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

    fun attachImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val currentCount = controls.value.pendingAttachments.size
        val remainingSlots = (MAX_ATTACHMENTS - currentCount).coerceAtLeast(0)
        if (remainingSlots == 0) {
            showMessage("Maximum of $MAX_ATTACHMENTS images per message.")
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

    fun selectModel(modelId: String) {
        val trimmed = modelId.trim()
        viewModelScope.launch {
            val activeProfile = uiState.value.activeProfile
            if (activeProfile != null) {
                repository.saveProfile(activeProfile.copy(defaultModel = trimmed), activate = false)
            }
            val currentConv = uiState.value.currentConversation
            if (currentConv != null) {
                repository.updateConversation(currentConv.copy(modelId = trimmed))
            }
            controls.update { it.copy(showModelPicker = false) }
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
                    modelId = activeProfile.defaultModel
                )
                val created = ConversationEntity(
                    id = newId,
                    title = "New Session",
                    serverProfileId = activeProfile.id,
                    modelId = activeProfile.defaultModel,
                    systemPrompt = systemPrompt.trim(),
                    temperature = temperature,
                    topP = topP,
                    maxTokens = maxTokens
                )
                repository.updateConversation(created)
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
            val currentConv = uiState.value.currentConversation?.takeIf { it.id == conversationId }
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

    companion object {
        const val MAX_ATTACHMENTS = 4
    }
}
