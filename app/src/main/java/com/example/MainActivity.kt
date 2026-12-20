package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppScreen
import com.example.ui.LocalNodeViewModel
import com.example.ui.components.ModelPickerDialog
import com.example.ui.components.SessionParametersBottomSheet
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
                        onToggleTheme = { viewModel.toggleTheme() },
                        onSelectConversation = { viewModel.selectConversation(it) },
                        onNewChat = { viewModel.startNewChat() },
                        onDeleteConversation = { viewModel.deleteConversation(it) },
                        onSearchQueryChange = { viewModel.updateDrawerSearchQuery(it) },
                        onDraftChange = { viewModel.updateDraftInput(it) },
                        onAttachImages = { viewModel.attachImages(it) },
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
                        testingProfileIds = uiState.testingProfileIds,
                        snackbarHostState = snackbarHostState,
                        showLocalNetworkPermissionBanner = showLocalNetworkBanner,
                        onRequestLocalNetworkPermission = requestLocalNetworkPermission,
                        onOpenAppSettings = openAppSettings,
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
            SessionParametersBottomSheet(
                conversation = uiState.currentConversation,
                onDismiss = { viewModel.setParametersSheetVisible(false) },
                onSave = { systemPrompt, temperature, topP, maxTokens ->
                    viewModel.updateSessionParameters(systemPrompt, temperature, topP, maxTokens)
                }
            )
        }

        if (uiState.showModelPicker) {
            val activeProfile = uiState.activeProfile
            ModelPickerDialog(
                serverName = activeProfile?.name ?: "Local Server",
                currentModel = uiState.activeModelId,
                discoveredModels = activeProfile?.cachedModels.orEmpty(),
                isRefreshing = activeProfile != null && uiState.testingProfileIds.contains(activeProfile.id),
                onRefreshModels = {
                    activeProfile?.let { profile ->
                        runWithLocalNetworkPermission { viewModel.testServerConnection(profile) }
                    }
                },
                onSelectModel = { viewModel.selectModel(it) },
                onDismiss = { viewModel.setModelPickerVisible(false) }
            )
        }
    }
}
