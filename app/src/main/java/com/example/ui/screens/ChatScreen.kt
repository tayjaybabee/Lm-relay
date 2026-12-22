package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.BackendType
import com.example.data.local.ConversationEntity
import com.example.data.local.ServerProfileEntity
import com.example.data.media.PendingImageAttachment
import com.example.ui.LocalNodeUiState
import com.example.ui.LocalNodeViewModel
import com.example.ui.components.ChatMessageItem
import com.example.ui.components.FullScreenImagePreviewDialog
import com.example.ui.components.LocalNetworkPermissionBanner
import com.example.ui.components.PendingImageAttachmentStrip
import com.example.ui.components.StreamingAssistantMessageCard
import com.example.ui.desktop.ChromeOsSupport
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.RoseOffline
import kotlinx.coroutines.launch

private data class QuickPromptItem(
    val title: String,
    val subtitle: String,
    val prompt: String
)

private val QUICK_PROMPTS = listOf(
    QuickPromptItem(
        title = "Verify Model & Latency",
        subtitle = "Quick local inference handshake",
        prompt = "Briefly identify your model capabilities and reply with a concise 3-point checklist for verifying local API throughput."
    ),
    QuickPromptItem(
        title = "Kotlin Coroutines Code",
        subtitle = "Test fenced markdown + code copy",
        prompt = "Write a concise Kotlin coroutine function using Flow with exponential backoff retry and explain how it handles cancellation."
    ),
    QuickPromptItem(
        title = "Bionic / RAG Prompting",
        subtitle = "Structured enterprise summary",
        prompt = "Outline a clean prompt template for grounding answers against private documents in a self-hosted BionicGPT RAG pipeline."
    ),
    QuickPromptItem(
        title = "Reasoning Trace Check",
        subtitle = "Step-by-step logic deduction",
        prompt = "A local server runs 4 quantized models sharing 24GB VRAM. Explain how to balance context length, KV-cache quantization, and batch size."
    )
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    uiState: LocalNodeUiState,
    snackbarHostState: SnackbarHostState,
    showLocalNetworkPermissionBanner: Boolean = false,
    onRequestLocalNetworkPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onOpenServers: () -> Unit,
    onOpenParameters: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onExportChat: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onToggleTheme: () -> Unit,
    onSelectConversation: (Long) -> Unit,
    onNewChat: () -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onDraftChange: (String) -> Unit,
    onAttachImages: (List<Uri>, (() -> Unit)?) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSendPrompt: (String?) -> Unit,
    onStopGeneration: () -> Unit,
    onRegenerate: () -> Unit,
    onPingActiveServer: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isDesktopInput = remember(context, configuration) {
        ChromeOsSupport.isChromeOsOrDesktop(context) ||
            ChromeOsSupport.hasPhysicalKeyboard(configuration)
    }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val currentOnAttachImages by rememberUpdatedState(onAttachImages)
    var isDraggingImageOver by remember { mutableStateOf(false) }

    val imageDropTarget = remember(context) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                isDraggingImageOver = true
            }

            override fun onExited(event: DragAndDropEvent) {
                isDraggingImageOver = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                isDraggingImageOver = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                isDraggingImageOver = false
                val androidEvent = event.toAndroidDragEvent()
                val clipData = androidEvent.clipData ?: return false
                val uris = (0 until clipData.itemCount).mapNotNull { index ->
                    clipData.getItemAt(index).uri
                }
                if (uris.isEmpty()) return false
                val permission = ChromeOsSupport.findActivity(context)
                    ?.requestDragAndDropPermissions(androidEvent)
                currentOnAttachImages(uris) {
                    permission?.release()
                }
                return true
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(
            maxItems = LocalNodeViewModel.MAX_ATTACHMENTS
        ),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                onAttachImages(uris, null)
            }
        }
    )

    val launchImagePicker: () -> Unit = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event ->
                    event.mimeTypes().any { it.startsWith("image/") }
                },
                target = imageDropTarget
            )
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpandedLayout = maxWidth >= 840.dp

            val drawerContent: @Composable () -> Unit = {
                ConversationDrawerContent(
                    conversations = uiState.filteredConversations,
                    activeConversationId = uiState.currentConversation?.id,
                    activeProfile = uiState.activeProfile,
                    searchQuery = uiState.drawerSearchQuery,
                    isDarkTheme = uiState.isDarkTheme,
                    onSearchQueryChange = onSearchQueryChange,
                    onNewChat = {
                        onNewChat()
                        if (!isExpandedLayout) scope.launch { drawerState.close() }
                    },
                    onSelectConversation = { id ->
                        onSelectConversation(id)
                        if (!isExpandedLayout) scope.launch { drawerState.close() }
                    },
                    onDeleteConversation = onDeleteConversation,
                    onOpenServers = {
                        if (!isExpandedLayout) scope.launch { drawerState.close() }
                        onOpenServers()
                    },
                    onOpenAbout = {
                        if (!isExpandedLayout) scope.launch { drawerState.close() }
                        onOpenAbout()
                    },
                    onToggleTheme = onToggleTheme
                )
            }

            if (isExpandedLayout) {
                PermanentNavigationDrawer(
                    drawerContent = {
                        PermanentDrawerSheet(
                            modifier = Modifier.width(304.dp),
                            drawerContainerColor = MaterialTheme.colorScheme.surface
                        ) {
                            drawerContent()
                        }
                    }
                ) {
                    ChatScaffoldBody(
                        uiState = uiState,
                        snackbarHostState = snackbarHostState,
                        isDesktopInput = isDesktopInput,
                        showLocalNetworkPermissionBanner = showLocalNetworkPermissionBanner,
                        onRequestLocalNetworkPermission = onRequestLocalNetworkPermission,
                        onOpenAppSettings = onOpenAppSettings,
                        showDrawerToggle = false,
                        onOpenDrawer = {},
                        onOpenServers = onOpenServers,
                        onOpenParameters = onOpenParameters,
                        onOpenModelPicker = onOpenModelPicker,
                        onExportChat = onExportChat,
                        onDraftChange = onDraftChange,
                        onPickImages = launchImagePicker,
                        onRemoveAttachment = onRemoveAttachment,
                        onSendPrompt = onSendPrompt,
                        onStopGeneration = onStopGeneration,
                        onRegenerate = onRegenerate,
                        onPingActiveServer = onPingActiveServer
                    )
                }
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            modifier = Modifier.widthIn(max = 316.dp),
                            drawerContainerColor = MaterialTheme.colorScheme.surface
                        ) {
                            drawerContent()
                        }
                    }
                ) {
                    ChatScaffoldBody(
                        uiState = uiState,
                        snackbarHostState = snackbarHostState,
                        isDesktopInput = isDesktopInput,
                        showLocalNetworkPermissionBanner = showLocalNetworkPermissionBanner,
                        onRequestLocalNetworkPermission = onRequestLocalNetworkPermission,
                        onOpenAppSettings = onOpenAppSettings,
                        showDrawerToggle = true,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenServers = onOpenServers,
                        onOpenParameters = onOpenParameters,
                        onOpenModelPicker = onOpenModelPicker,
                        onExportChat = onExportChat,
                        onDraftChange = onDraftChange,
                        onPickImages = launchImagePicker,
                        onRemoveAttachment = onRemoveAttachment,
                        onSendPrompt = onSendPrompt,
                        onStopGeneration = onStopGeneration,
                        onRegenerate = onRegenerate,
                        onPingActiveServer = onPingActiveServer
                    )
                }
            }
        }

        if (isDraggingImageOver) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 32.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = stringResource(R.string.drop_images_overlay_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.drop_images_overlay_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatScaffoldBody(
    uiState: LocalNodeUiState,
    snackbarHostState: SnackbarHostState,
    isDesktopInput: Boolean,
    showLocalNetworkPermissionBanner: Boolean,
    onRequestLocalNetworkPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    showDrawerToggle: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenParameters: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onExportChat: () -> Unit,
    onDraftChange: (String) -> Unit,
    onPickImages: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSendPrompt: (String?) -> Unit,
    onStopGeneration: () -> Unit,
    onRegenerate: () -> Unit,
    onPingActiveServer: () -> Unit
) {
    val activeProfile = uiState.activeProfile
    val backendType = activeProfile?.parsedBackendType ?: BackendType.LM_STUDIO
    val isTestingActive = activeProfile != null && uiState.testingProfileIds.contains(activeProfile.id)
    val listState = rememberLazyListState()
    var previewImagePath by remember { mutableStateOf<String?>(null) }

    val glowPrimary = MaterialTheme.colorScheme.primary.copy(alpha = if (uiState.isDarkTheme) 0.11f else 0.08f)
    val glowSecondary = MaterialTheme.colorScheme.secondary.copy(alpha = if (uiState.isDarkTheme) 0.08f else 0.06f)

    val showStreamingCard = uiState.streaming.isGenerating &&
        uiState.streaming.conversationId == uiState.currentConversation?.id

    LaunchedEffect(uiState.messages.size, uiState.streaming.content.length, showStreamingCard) {
        val totalItems = uiState.messages.size + if (showStreamingCard) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                ),
                navigationIcon = {
                    if (showDrawerToggle) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier.testTag("open_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Open conversations drawer"
                            )
                        }
                    }
                },
                title = {
                    ModelHeaderPill(
                        profile = activeProfile,
                        activeModelId = uiState.activeModelId,
                        isTesting = isTestingActive,
                        onClick = onOpenModelPicker
                    )
                },
                actions = {
                    if (uiState.currentConversation != null && uiState.messages.isNotEmpty()) {
                        IconButton(
                            onClick = onExportChat,
                            enabled = !uiState.streaming.isGenerating,
                            modifier = Modifier.testTag("export_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = stringResource(R.string.action_export_chat)
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenParameters,
                        modifier = Modifier.testTag("open_parameters_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Adjust session parameters"
                        )
                    }
                    IconButton(
                        onClick = onOpenServers,
                        modifier = Modifier.testTag("open_servers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsEthernet,
                            contentDescription = "Configure local servers",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glowPrimary, Color.Transparent),
                            center = Offset(size.width * 0.15f, size.height * 0.1f),
                            radius = size.width * 0.85f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glowSecondary, Color.Transparent),
                            center = Offset(size.width * 0.92f, size.height * 0.68f),
                            radius = size.width * 0.7f
                        )
                    )
                }
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
        ) {
            if (showLocalNetworkPermissionBanner) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LocalNetworkPermissionBanner(
                        onRequestPermission = onRequestLocalNetworkPermission,
                        onOpenSettings = onOpenAppSettings,
                        modifier = Modifier.widthIn(max = 780.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                if (uiState.messages.isEmpty() && !showStreamingCard) {
                    EmptyChatDashboard(
                        activeProfile = activeProfile,
                        activeModelId = uiState.activeModelId,
                        isTesting = isTestingActive,
                        onPingServer = onPingActiveServer,
                        onOpenServers = onOpenServers,
                        onOpenModelPicker = onOpenModelPicker,
                        onPromptSelected = { prompt -> onSendPrompt(prompt) },
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 780.dp)
                    )
                } else {
                    val lastAssistantIndex = uiState.messages.indexOfLast { it.role == "assistant" }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 820.dp),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp)
                    ) {
                        itemsIndexed(
                            items = uiState.messages,
                            key = { _, msg -> msg.id }
                        ) { index, msg ->
                            ChatMessageItem(
                                message = msg,
                                backendType = backendType,
                                isLastAssistantMessage = index == lastAssistantIndex,
                                isGenerating = uiState.streaming.isGenerating,
                                onRegenerate = onRegenerate,
                                onOpenServers = onOpenServers,
                                onPreviewImage = { path -> previewImagePath = path }
                            )
                        }

                        if (showStreamingCard) {
                            item(key = "streaming_live_message") {
                                StreamingAssistantMessageCard(
                                    content = uiState.streaming.content,
                                    reasoning = uiState.streaming.reasoning,
                                    modelId = uiState.streaming.resolvedModel,
                                    backendType = backendType
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Composer Dock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PromptComposerDock(
                    draft = uiState.draftInput,
                    pendingAttachments = uiState.pendingAttachments,
                    isImportingImages = uiState.isImportingImages,
                    isGenerating = uiState.streaming.isGenerating,
                    isDesktopInput = isDesktopInput,
                    backendName = backendType.displayName,
                    isStreamingEnabled = activeProfile?.isStreamingEnabled ?: true,
                    onDraftChange = onDraftChange,
                    onPickImages = onPickImages,
                    onRemoveAttachment = onRemoveAttachment,
                    onPreviewImage = { path -> previewImagePath = path },
                    onSend = { onSendPrompt(null) },
                    onStop = onStopGeneration,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 820.dp)
                        .padding(
                            start = 14.dp,
                            end = 14.dp,
                            top = 10.dp,
                            bottom = if (isDesktopInput) 4.dp else 10.dp
                        )
                )
                if (isDesktopInput) {
                    Text(
                        text = stringResource(R.string.desktop_composer_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 18.dp, vertical = 4.dp)
                            .testTag("desktop_keyboard_hint")
                    )
                }
            }
        }
    }

    previewImagePath?.let { path ->
        FullScreenImagePreviewDialog(
            imagePath = path,
            onDismiss = { previewImagePath = null }
        )
    }
}

@Composable
private fun ModelHeaderPill(
    profile: ServerProfileEntity?,
    activeModelId: String,
    isTesting: Boolean,
    onClick: () -> Unit
) {
    val statusColor = when {
        isTesting -> MaterialTheme.colorScheme.secondary
        profile?.lastStatusOk == true -> EmeraldOnline
        profile?.lastStatusOk == false -> RoseOffline
        else -> MaterialTheme.colorScheme.outline
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .pointerHoverIcon(PointerIcon.Hand)
            .testTag("model_picker_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isTesting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(10.dp),
                    strokeWidth = 1.5.dp
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
            }
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = profile?.name ?: "No Server",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = activeModelId.ifBlank { "Tap to select model" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Choose model",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun EmptyChatDashboard(
    activeProfile: ServerProfileEntity?,
    activeModelId: String,
    isTesting: Boolean,
    onPingServer: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onPromptSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            // Hero Workstation Card with generated illustration
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(168.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_local_server_hero_1797604818165),
                            contentDescription = "LocalNode private AI workstation illustration",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f)
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                            ) {
                                Text(
                                    text = activeProfile?.parsedBackendType?.displayName ?: "LOCAL API",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            if (activeProfile?.lastLatencyMs != null && activeProfile.lastStatusOk == true) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = EmeraldOnline.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "${activeProfile.lastLatencyMs}ms",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldOnline,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Private Local Inference",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Direct OpenAI-compatible bridge to your LM Studio or BionicGPT server with real-time SSE streaming and reasoning trace inspection.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Endpoint telemetry readout
                        if (activeProfile != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = activeProfile.baseUrl,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = when {
                                            isTesting -> "Pinging /models…"
                                            activeProfile.lastStatusMessage.isNotBlank() -> activeProfile.lastStatusMessage
                                            activeModelId.isNotBlank() -> "Model: $activeModelId"
                                            else -> "Tap Ping Server to verify connection and list loaded models."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (activeProfile.lastStatusOk == false) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onPingServer,
                                enabled = !isTesting && activeProfile != null,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hero_ping_server_button")
                            ) {
                                if (isTesting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.NetworkCheck,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ping Server")
                            }
                            OutlinedButton(
                                onClick = onOpenServers,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hero_configure_servers_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SettingsEthernet,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Endpoints")
                            }
                        }

                        if (activeProfile != null && activeProfile.cachedModels.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = onOpenModelPicker,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("hero_choose_model_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Memory,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Model: ${activeModelId.ifBlank { activeProfile.cachedModels.first() }}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Quick Prompts",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        itemsIndexed(QUICK_PROMPTS) { idx, item ->
            val promptHoverSource = remember { MutableInteractionSource() }
            val isPromptHovered by promptHoverSource.collectIsHoveredAsState()
            Surface(
                onClick = { onPromptSelected(item.prompt) },
                shape = RoundedCornerShape(16.dp),
                color = if (isPromptHovered) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                border = BorderStroke(
                    1.dp,
                    if (isPromptHovered) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .hoverable(promptHoverSource)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag("quick_prompt_$idx")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = if (idx % 2 == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PromptComposerDock(
    draft: String,
    pendingAttachments: List<PendingImageAttachment>,
    isImportingImages: Boolean,
    isGenerating: Boolean,
    isDesktopInput: Boolean,
    backendName: String,
    isStreamingEnabled: Boolean,
    onDraftChange: (String) -> Unit,
    onPickImages: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onPreviewImage: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasAttachments = pendingAttachments.isNotEmpty()
    val canAttachMore = !isGenerating &&
        !isImportingImages &&
        pendingAttachments.size < LocalNodeViewModel.MAX_ATTACHMENTS
    val canSendPrompt = !isGenerating && (draft.isNotBlank() || hasAttachments) && !isImportingImages

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isGenerating -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                hasAttachments -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        shadowElevation = 4.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PendingImageAttachmentStrip(
                attachments = pendingAttachments,
                isImporting = isImportingImages,
                onRemoveAttachment = onRemoveAttachment,
                onPreviewImage = onPreviewImage
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onPickImages,
                    enabled = canAttachMore,
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .testTag("upload_image_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasAttachments) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = if (hasAttachments) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isImportingImages) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = stringResource(R.string.action_upload_image),
                                tint = if (hasAttachments) {
                                    MaterialTheme.colorScheme.primary
                                } else if (canAttachMore) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = {
                        Text(
                            text = if (hasAttachments) {
                                stringResource(R.string.image_prompt_placeholder)
                            } else {
                                "Message $backendName (${if (isStreamingEnabled) "SSE" else "JSON"})…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 1,
                    maxLines = 5,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { keyEvent ->
                            if (ChromeOsSupport.shouldSendOnEnterKey(keyEvent, isDesktopInput)) {
                                if (canSendPrompt) {
                                    onSend()
                                }
                                true
                            } else {
                                false
                            }
                        }
                        .testTag("prompt_input")
                )

                if (isGenerating) {
                    IconButton(
                        onClick = onStop,
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                            .testTag("stop_generation_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.errorContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop generation",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                } else {
                    val canSend = (draft.isNotBlank() || hasAttachments) && !isImportingImages
                    IconButton(
                        onClick = onSend,
                        enabled = canSend,
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                            .testTag("send_prompt_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (canSend) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send message",
                                tint = if (canSend) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationDrawerContent(
    conversations: List<ConversationEntity>,
    activeConversationId: Long?,
    activeProfile: ServerProfileEntity?,
    searchQuery: String,
    isDarkTheme: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (Long) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onOpenServers: () -> Unit,
    onOpenAbout: () -> Unit,
    onToggleTheme: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Brand Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "LocalNode",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Local Server Console",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenAbout,
                    modifier = Modifier.testTag("drawer_about_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = stringResource(R.string.action_about),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("toggle_theme_button")
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = if (isDarkTheme) "Switch to light theme" else "Switch to dark theme",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // New Chat CTA
        Button(
            onClick = onNewChat,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("drawer_new_chat_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("New Session")
        }

        // Search input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Filter sessions…", style = MaterialTheme.typography.bodySmall) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("drawer_search_input")
        )

        // Sessions list
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (conversations.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "No saved sessions yet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                itemsIndexed(conversations, key = { _, item -> item.id }) { _, conv ->
                    val isSelected = conv.id == activeConversationId
                    val itemHoverSource = remember { MutableInteractionSource() }
                    val isItemHovered by itemHoverSource.collectIsHoveredAsState()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            isItemHovered -> MaterialTheme.colorScheme.surfaceContainerHigh
                            else -> Color.Transparent
                        },
                        border = if (isSelected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .hoverable(itemHoverSource)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSelectConversation(conv.id) }
                            .testTag("conversation_item_${conv.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = conv.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (conv.modelId.isNotBlank()) {
                                    Text(
                                        text = conv.modelId,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onDeleteConversation(conv.id) },
                                modifier = Modifier.testTag("delete_conversation_${conv.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete session ${conv.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Active server quick switcher footer
        Surface(
            onClick = onOpenServers,
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .pointerHoverIcon(PointerIcon.Hand)
                .testTag("drawer_servers_footer")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SettingsEthernet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeProfile?.name ?: "Configure Server",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeProfile?.baseUrl ?: "Tap to add LM Studio / Bionic",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
