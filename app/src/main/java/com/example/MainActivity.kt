package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.app.AppRelease
import com.example.data.app.AppVersionTracker
import com.example.data.app.ReleaseNotes
import com.example.ui.AppScreen
import com.example.ui.LocalNodeViewModel
import com.example.ui.components.AboutLocalNodeDialog
import com.example.ui.components.BackupDialogTab
import com.example.ui.components.ExportChatDialog
import com.example.ui.components.ModelPickerDialog
import com.example.ui.components.ModelProfileEditorDialog
import com.example.ui.components.SessionParametersBottomSheet
import com.example.ui.components.SettingsBackupDialog
import com.example.ui.components.SystemPromptsManagerDialog
import com.example.ui.components.WhatsNewDialog
import com.example.ui.desktop.ChromeOsSupport
import com.example.ui.desktop.DesktopShortcutAction
import com.example.ui.permissions.LocalNetworkPermissionHelper
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ServersScreen
import com.example.ui.theme.LocalNodeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            LocalNodeApp()
        }
    }
}

@Composable
private fun LocalNodeApp(
    viewModel: LocalNodeViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var hasLocalNetworkPermission by remember {
        mutableStateOf(LocalNetworkPermissionHelper.hasPermission(context))
    }
    var pendingLocalNetworkAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var backupDialogTab by remember { mutableStateOf<BackupDialogTab?>(null) }
    var backupInitialIncludeChats by remember { mutableStateOf(false) }
    var showExportChatDialog by remember { mutableStateOf(false) }
    var whatsNewReleases by remember { mutableStateOf<List<AppRelease>?>(null) }
    var isWhatsNewFromUpdate by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (AppVersionTracker.shouldShowWhatsNew(context)) {
            val lastSeen = AppVersionTracker.getLastSeenVersionCode(context)
            whatsNewReleases = ReleaseNotes.releasesForUpdate(lastSeen)
            isWhatsNewFromUpdate = true
        }
    }

    val dismissWhatsNew: () -> Unit = {
        if (isWhatsNewFromUpdate) {
            AppVersionTracker.markVersionSeen(context)
        }
        whatsNewReleases = null
        isWhatsNewFromUpdate = false
    }

    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val isGrantedNow = granted || LocalNetworkPermissionHelper.hasPermission(context)
        hasLocalNetworkPermission = isGrantedNow
        val queuedAction = pendingLocalNetworkAction
        pendingLocalNetworkAction = null
        if (isGrantedNow) {
            if (queuedAction != null) {
                queuedAction()
            } else {
                viewModel.showMessage(context.getString(R.string.local_network_permission_granted))
            }
        } else {
            viewModel.showMessage(context.getString(R.string.local_network_permission_denied))
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasLocalNetworkPermission = LocalNetworkPermissionHelper.hasPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        if (LocalNetworkPermissionHelper.isPermissionRequired() && !hasLocalNetworkPermission) {
            localNetworkPermissionLauncher.launch(LocalNetworkPermissionHelper.permissionName)
        }
    }

    val runWithLocalNetworkPermission: (() -> Unit) -> Unit = { action ->
        if (LocalNetworkPermissionHelper.hasPermission(context)) {
            hasLocalNetworkPermission = true
            action()
        } else {
            pendingLocalNetworkAction = action
            localNetworkPermissionLauncher.launch(LocalNetworkPermissionHelper.permissionName)
        }
    }

    val showLocalNetworkBanner =
        LocalNetworkPermissionHelper.isPermissionRequired() && !hasLocalNetworkPermission
    val requestLocalNetworkPermission: () -> Unit = {
        localNetworkPermissionLauncher.launch(LocalNetworkPermissionHelper.permissionName)
    }
    val openAppSettings: () -> Unit = {
        LocalNetworkPermissionHelper.openAppSettings(context)
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissSnackbar()
        }
    }

    LocalNodeTheme(darkTheme = uiState.isDarkTheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { keyEvent ->
                    val action = ChromeOsSupport.resolveGlobalShortcut(keyEvent)
                        ?: return@onPreviewKeyEvent false
                    when (action) {
                        DesktopShortcutAction.NEW_CHAT -> {
                            viewModel.startNewChat()
                            true
                        }
                        DesktopShortcutAction.OPEN_MODEL_PICKER -> {
                            viewModel.setModelPickerVisible(true)
                            true
                        }
                        DesktopShortcutAction.OPEN_PARAMETERS -> {
                            viewModel.setParametersSheetVisible(true)
                            true
                        }
                        DesktopShortcutAction.OPEN_SERVERS -> {
                            val next = if (uiState.activeScreen == AppScreen.SERVERS) {
                                AppScreen.CHAT
                            } else {
                                AppScreen.SERVERS
                            }
                            viewModel.navigateTo(next)
                            true
                        }
                        DesktopShortcutAction.OPEN_SYSTEM_PROMPTS -> {
                            viewModel.setSystemPromptsDialogVisible(true)
                            true
                        }
                        DesktopShortcutAction.ESCAPE -> {
                            when {
                                whatsNewReleases != null -> {
                                    dismissWhatsNew()
                                    true
                                }
                                backupDialogTab != null -> {
                                    backupDialogTab = null
                                    true
                                }
                                showExportChatDialog -> {
                                    showExportChatDialog = false
                                    true
                                }
                                showAboutDialog -> {
                                    showAboutDialog = false
                                    true
                                }
                                uiState.editingModelProfileTarget != null -> {
                                    viewModel.closeModelProfileEditor()
                                    true
                                }
                                uiState.showSystemPromptsDialog -> {
                                    viewModel.setSystemPromptsDialogVisible(false)
                                    true
                                }
                                uiState.showModelPicker -> {
                                    viewModel.setModelPickerVisible(false)
                                    true
                                }
                                uiState.showParametersSheet -> {
                                    viewModel.setParametersSheetVisible(false)
                                    true
                                }
                                uiState.streaming.isGenerating -> {
                                    viewModel.stopGeneration()
                                    true
                                }
                                uiState.activeScreen == AppScreen.SERVERS -> {
                                    viewModel.navigateTo(AppScreen.CHAT)
                                    true
                                }
                                else -> false
                            }
                        }
                    }
                }
        ) {
        Crossfade(
            targetState = uiState.activeScreen,
            label = "screen_crossfade"
        ) { screen ->
            when (screen) {
                AppScreen.CHAT -> {
                    ChatScreen(
                        uiState = uiState,
                        snackbarHostState = snackbarHostState,
                        showLocalNetworkPermissionBanner = showLocalNetworkBanner,
                        onRequestLocalNetworkPermission = requestLocalNetworkPermission,
                        onOpenAppSettings = openAppSettings,
                        onOpenServers = { viewModel.navigateTo(AppScreen.SERVERS) },
                        onOpenParameters = { viewModel.setParametersSheetVisible(true) },
                        onOpenModelPicker = { viewModel.setModelPickerVisible(true) },
                        onExportChat = { showExportChatDialog = true },
                        onOpenAbout = { showAboutDialog = true },
                        onToggleTheme = { viewModel.toggleTheme() },
                        onSelectConversation = { viewModel.selectConversation(it) },
                        onNewChat = { viewModel.startNewChat() },
                        onDeleteConversation = { viewModel.deleteConversation(it) },
                        onSearchQueryChange = { viewModel.updateDrawerSearchQuery(it) },
                        onDraftChange = { viewModel.updateDraftInput(it) },
                        onAttachImages = { uris, onComplete ->
                            viewModel.attachImages(uris, onComplete)
                        },
                        onRemoveAttachment = { viewModel.removePendingAttachment(it) },
                        onSendPrompt = { prompt ->
                            runWithLocalNetworkPermission { viewModel.sendPrompt(prompt) }
                        },
                        onStopGeneration = { viewModel.stopGeneration() },
                        onRegenerate = {
                            runWithLocalNetworkPermission { viewModel.regenerateLastResponse() }
                        },
                        onPingActiveServer = {
                            uiState.activeProfile?.let { profile ->
                                runWithLocalNetworkPermission { viewModel.testServerConnection(profile) }
                            }
                        }
                    )
                }

                AppScreen.SERVERS -> {
                    ServersScreen(
                        profiles = uiState.profiles,
                        modelProfiles = uiState.modelProfiles,
                        testingProfileIds = uiState.testingProfileIds,
                        snackbarHostState = snackbarHostState,
                        showLocalNetworkPermissionBanner = showLocalNetworkBanner,
                        onRequestLocalNetworkPermission = requestLocalNetworkPermission,
                        onOpenAppSettings = openAppSettings,
                        onOpenSystemPrompts = { viewModel.setSystemPromptsDialogVisible(true) },
                        onOpenBackup = { tab ->
                            backupInitialIncludeChats = false
                            backupDialogTab = tab
                        },
                        onOpenAbout = { showAboutDialog = true },
                        onEditModelProfile = { serverId, modelId ->
                            viewModel.openModelProfileEditor(serverId, modelId)
                        },
                        onBack = { viewModel.navigateTo(AppScreen.CHAT) },
                        onActivateProfile = { profile ->
                            runWithLocalNetworkPermission { viewModel.activateServerProfile(profile) }
                        },
                        onTestConnection = { profile ->
                            runWithLocalNetworkPermission { viewModel.testServerConnection(profile) }
                        },
                        onSelectModelOnProfile = { profile, model ->
                            viewModel.saveServerProfile(
                                existingId = profile.id,
                                name = profile.name,
                                backendType = profile.parsedBackendType,
                                baseUrl = profile.baseUrl,
                                apiKey = profile.apiKey,
                                defaultModel = model,
                                isStreamingEnabled = profile.isStreamingEnabled,
                                timeoutSeconds = profile.timeoutSeconds,
                                activateImmediately = profile.isActive
                            )
                        },
                        onSaveProfile = { id, name, type, url, key, model, streaming, timeout, activate ->
                            viewModel.saveServerProfile(
                                existingId = id,
                                name = name,
                                backendType = type,
                                baseUrl = url,
                                apiKey = key,
                                defaultModel = model,
                                isStreamingEnabled = streaming,
                                timeoutSeconds = timeout,
                                activateImmediately = activate
                            )
                        },
                        onDeleteProfile = { viewModel.deleteServerProfile(it) }
                    )
                }
            }
        }

        if (uiState.showParametersSheet) {
            val activeProfile = uiState.activeProfile
            val (effectivePrompt, effectiveLabel) = uiState.resolveEffectivePromptLabel(
                serverProfileId = activeProfile?.id,
                modelId = uiState.activeModelId
            )
            SessionParametersBottomSheet(
                conversation = uiState.currentConversation,
                activeNodeName = activeProfile?.name ?: "Local Node",
                activeModelId = uiState.activeModelId,
                activeModelProfile = uiState.activeModelProfile,
                effectiveDefaultPrompt = effectivePrompt,
                effectiveDefaultLabel = effectiveLabel,
                systemPrompts = uiState.systemPrompts,
                onManagePrompts = { viewModel.setSystemPromptsDialogVisible(true) },
                onSaveNamedPrompt = { name, content, isGlobal ->
                    viewModel.saveSystemPrompt(0L, name, content, isGlobal)
                },
                onSaveAsModelProfile = { prompt, promptId, temp, topP, maxTokens ->
                    viewModel.saveSessionAsModelProfile(prompt, promptId, temp, topP, maxTokens)
                },
                onDismiss = { viewModel.setParametersSheetVisible(false) },
                onSave = { systemPrompt, temperature, topP, maxTokens ->
                    viewModel.updateSessionParameters(systemPrompt, temperature, topP, maxTokens)
                }
            )
        }

        if (uiState.showModelPicker) {
            val activeProfile = uiState.activeProfile
            val savedModelIds = if (activeProfile != null) {
                uiState.modelProfiles
                    .filter { it.serverProfileId == activeProfile.id }
                    .map { it.modelId }
                    .toSet()
            } else emptySet()
            ModelPickerDialog(
                serverName = activeProfile?.name ?: "Local Server",
                currentModel = uiState.activeModelId,
                discoveredModels = activeProfile?.cachedModels.orEmpty(),
                savedModelIds = savedModelIds,
                isRefreshing = activeProfile != null && uiState.testingProfileIds.contains(activeProfile.id),
                onRefreshModels = {
                    activeProfile?.let { profile ->
                        runWithLocalNetworkPermission { viewModel.testServerConnection(profile) }
                    }
                },
                onConfigureModelProfile = { modelId ->
                    activeProfile?.let { profile ->
                        viewModel.openModelProfileEditor(profile.id, modelId)
                    }
                },
                onSelectModel = { viewModel.selectModel(it) },
                onDismiss = { viewModel.setModelPickerVisible(false) }
            )
        }

        if (uiState.showSystemPromptsDialog) {
            SystemPromptsManagerDialog(
                prompts = uiState.systemPrompts,
                onSavePrompt = { id, name, content, isGlobal ->
                    viewModel.saveSystemPrompt(id, name, content, isGlobal)
                },
                onSetGlobalDefault = { viewModel.setGlobalDefaultSystemPrompt(it) },
                onDeletePrompt = { viewModel.deleteSystemPrompt(it) },
                onApplyToSession = if (uiState.activeScreen == AppScreen.CHAT) {
                    { viewModel.applySystemPromptToSession(it) }
                } else null,
                onDismiss = { viewModel.setSystemPromptsDialogVisible(false) }
            )
        }

        uiState.editingModelProfileTarget?.let { (serverProfileId, modelId) ->
            val server = uiState.profiles.firstOrNull { it.id == serverProfileId }
            val existing = uiState.getModelProfile(serverProfileId, modelId)
            ModelProfileEditorDialog(
                serverName = server?.name ?: "Local Node",
                modelId = modelId,
                existingProfile = existing,
                systemPrompts = uiState.systemPrompts,
                onSave = { promptId, customPrompt, temp, topP, maxTokens ->
                    viewModel.saveModelProfile(
                        serverProfileId = serverProfileId,
                        modelId = modelId,
                        systemPromptId = promptId,
                        customSystemPrompt = customPrompt,
                        temperature = temp,
                        topP = topP,
                        maxTokens = maxTokens
                    )
                },
                onDelete = existing?.let { mp ->
                    { viewModel.deleteModelProfile(mp) }
                },
                onManagePrompts = { viewModel.setSystemPromptsDialogVisible(true) },
                onDismiss = { viewModel.closeModelProfileEditor() }
            )
        }

        if (showAboutDialog) {
            AboutLocalNodeDialog(
                onOpenBackup = {
                    showAboutDialog = false
                    backupInitialIncludeChats = false
                    backupDialogTab = BackupDialogTab.EXPORT
                },
                onOpenWhatsNew = {
                    showAboutDialog = false
                    isWhatsNewFromUpdate = false
                    whatsNewReleases = ReleaseNotes.allReleases
                },
                onDismiss = { showAboutDialog = false }
            )
        }

        if (showExportChatDialog) {
            ExportChatDialog(
                chatTitle = uiState.currentConversation?.title ?: "LocalNode Chat",
                messageCount = uiState.messages.size,
                onExportChat = { uri, format, includeSystemPrompt, includeReasoning, onResult ->
                    viewModel.exportCurrentChat(
                        targetUri = uri,
                        format = format,
                        includeSystemPrompt = includeSystemPrompt,
                        includeReasoning = includeReasoning,
                        onResult = onResult
                    )
                },
                onOpenEncryptedBackup = {
                    showExportChatDialog = false
                    backupInitialIncludeChats = true
                    backupDialogTab = BackupDialogTab.EXPORT
                },
                onDismiss = { showExportChatDialog = false }
            )
        }

        backupDialogTab?.let { initialTab ->
            SettingsBackupDialog(
                initialTab = initialTab,
                initialIncludeChats = backupInitialIncludeChats,
                serverCount = uiState.profiles.size,
                promptCount = uiState.systemPrompts.size,
                modelProfileCount = uiState.modelProfiles.size,
                chatCount = uiState.conversations.size,
                onExport = { uri, passphrase, includeChats, onResult ->
                    viewModel.exportEncryptedBackup(uri, passphrase, includeChats, onResult)
                },
                onImport = { uri, passphrase, replaceExisting, onResult ->
                    viewModel.importEncryptedBackup(uri, passphrase, replaceExisting, onResult)
                },
                onDismiss = { backupDialogTab = null }
            )
        }

        whatsNewReleases?.let { releases ->
            WhatsNewDialog(
                releases = releases,
                isFromUpdate = isWhatsNewFromUpdate,
                onOpenAbout = if (isWhatsNewFromUpdate) {
                    {
                        dismissWhatsNew()
                        showAboutDialog = true
                    }
                } else null,
                onDismiss = dismissWhatsNew
            )
        }
        }
    }
}
