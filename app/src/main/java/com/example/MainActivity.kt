package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppScreen
import com.example.ui.LocalNodeViewModel
import com.example.ui.components.ModelPickerDialog
import com.example.ui.components.SessionParametersBottomSheet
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
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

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
                        onSendPrompt = { viewModel.sendPrompt(it) },
                        onStopGeneration = { viewModel.stopGeneration() },
                        onRegenerate = { viewModel.regenerateLastResponse() },
                        onPingActiveServer = {
                            uiState.activeProfile?.let { viewModel.testServerConnection(it) }
                        }
                    )
                }

                AppScreen.SERVERS -> {
                    ServersScreen(
                        profiles = uiState.profiles,
                        testingProfileIds = uiState.testingProfileIds,
                        snackbarHostState = snackbarHostState,
                        onBack = { viewModel.navigateTo(AppScreen.CHAT) },
                        onActivateProfile = { viewModel.activateServerProfile(it) },
                        onTestConnection = { viewModel.testServerConnection(it) },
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
                    activeProfile?.let { viewModel.testServerConnection(it) }
                },
                onSelectModel = { viewModel.selectModel(it) },
                onDismiss = { viewModel.setModelPickerVisible(false) }
            )
        }
    }
}
