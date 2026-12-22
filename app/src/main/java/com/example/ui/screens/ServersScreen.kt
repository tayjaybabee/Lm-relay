package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BackendType
import com.example.data.local.ModelProfileEntity
import com.example.data.local.ServerProfileEntity
import com.example.ui.components.LocalNetworkPermissionBanner
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.RoseOffline
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServersScreen(
    profiles: List<ServerProfileEntity>,
    modelProfiles: List<ModelProfileEntity> = emptyList(),
    testingProfileIds: Set<Long>,
    snackbarHostState: SnackbarHostState,
    showLocalNetworkPermissionBanner: Boolean = false,
    onRequestLocalNetworkPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onOpenSystemPrompts: () -> Unit = {},
    onOpenBackup: (com.example.ui.components.BackupDialogTab) -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onEditModelProfile: (serverProfileId: Long, modelId: String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onActivateProfile: (ServerProfileEntity) -> Unit,
    onTestConnection: (ServerProfileEntity) -> Unit,
    onSelectModelOnProfile: (ServerProfileEntity, String) -> Unit,
    onSaveProfile: (
        existingId: Long,
        name: String,
        backendType: BackendType,
        baseUrl: String,
        apiKey: String,
        defaultModel: String,
        isStreamingEnabled: Boolean,
        timeoutSeconds: Int,
        activateImmediately: Boolean
    ) -> Unit,
    onDeleteProfile: (ServerProfileEntity) -> Unit
) {
    BackHandler(onBack = onBack)

    var editingProfile by remember { mutableStateOf<ServerProfileEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Local Servers",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "LM Studio, BionicGPT & OpenAI-compatible nodes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("servers_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to chat"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenSystemPrompts,
                        modifier = Modifier.testTag("open_prompts_from_servers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = "Manage named system prompts",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { onOpenBackup(com.example.ui.components.BackupDialogTab.EXPORT) },
                        modifier = Modifier.testTag("open_backup_from_servers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = androidx.compose.ui.res.stringResource(com.example.R.string.action_backup_restore),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onOpenAbout,
                        modifier = Modifier.testTag("open_about_from_servers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = androidx.compose.ui.res.stringResource(com.example.R.string.action_about),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null
                    )
                },
                text = { Text("Add Server") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_server_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (showLocalNetworkPermissionBanner) {
                    item(key = "local_network_permission_banner") {
                        LocalNetworkPermissionBanner(
                            onRequestPermission = onRequestLocalNetworkPermission,
                            onOpenSettings = onOpenAppSettings
                        )
                    }
                }

                item {
                    NetworkTipsBanner()
                }

                item(key = "encrypted_backup_banner") {
                    EncryptedBackupBanner(
                        onExportClick = { onOpenBackup(com.example.ui.components.BackupDialogTab.EXPORT) },
                        onImportClick = { onOpenBackup(com.example.ui.components.BackupDialogTab.IMPORT) }
                    )
                }

                items(profiles, key = { it.id }) { profile ->
                    val nodeModelProfiles = modelProfiles.filter { it.serverProfileId == profile.id }
                    ServerProfileCard(
                        profile = profile,
                        savedModelProfiles = nodeModelProfiles,
                        isTesting = testingProfileIds.contains(profile.id),
                        canDelete = profiles.size > 1,
                        onActivate = { onActivateProfile(profile) },
                        onTest = { onTestConnection(profile) },
                        onEdit = { editingProfile = profile },
                        onDelete = { onDeleteProfile(profile) },
                        onSelectCachedModel = { model -> onSelectModelOnProfile(profile, model) },
                        onEditModelProfile = { model -> onEditModelProfile(profile.id, model) }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        ServerEditorDialog(
            initialProfile = null,
            onDismiss = { showAddDialog = false },
            onSave = { name, type, url, key, model, streaming, timeout, activate ->
                onSaveProfile(0L, name, type, url, key, model, streaming, timeout, activate)
                showAddDialog = false
            }
        )
    }

    editingProfile?.let { profile ->
        ServerEditorDialog(
            initialProfile = profile,
            onDismiss = { editingProfile = null },
            onSave = { name, type, url, key, model, streaming, timeout, activate ->
                onSaveProfile(profile.id, name, type, url, key, model, streaming, timeout, activate)
                editingProfile = null
            }
        )
    }
}

@Composable
private fun NetworkTipsBanner() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lan,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Local Network Addressing",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = androidx.compose.ui.res.stringResource(com.example.R.string.desktop_network_tip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EncryptedBackupBanner(
    onExportClick: () -> Unit,
    onImportClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("servers_backup_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = androidx.compose.ui.res.stringResource(com.example.R.string.backup_dialog_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = androidx.compose.ui.res.stringResource(com.example.R.string.backup_dialog_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onExportClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("servers_export_backup_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Upload,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(androidx.compose.ui.res.stringResource(com.example.R.string.action_export))
                }
                OutlinedButton(
                    onClick = onImportClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("servers_import_backup_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(androidx.compose.ui.res.stringResource(com.example.R.string.action_import))
                }
            }
        }
    }
}

@Composable
private fun ServerProfileCard(
    profile: ServerProfileEntity,
    savedModelProfiles: List<ModelProfileEntity>,
    isTesting: Boolean,
    canDelete: Boolean,
    onActivate: () -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSelectCachedModel: (String) -> Unit,
    onEditModelProfile: (String) -> Unit
) {
    val backendType = profile.parsedBackendType
    val accent = when (backendType) {
        BackendType.LM_STUDIO -> MaterialTheme.colorScheme.primary
        BackendType.BIONIC -> MaterialTheme.colorScheme.secondary
        BackendType.CUSTOM -> MaterialTheme.colorScheme.tertiary
    }

    val statusDotColor = when {
        isTesting -> MaterialTheme.colorScheme.secondary
        profile.lastStatusOk == true -> EmeraldOnline
        profile.lastStatusOk == false -> RoseOffline
        else -> MaterialTheme.colorScheme.outline
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (profile.isActive) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (profile.isActive) 1.5.dp else 1.dp,
            color = if (profile.isActive) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("server_card_${profile.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row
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
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (backendType) {
                                BackendType.BIONIC -> Icons.Rounded.Dns
                                BackendType.LM_STUDIO -> Icons.Rounded.Memory
                                BackendType.CUSTOM -> Icons.Rounded.Router
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (profile.isActive) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = accent.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${backendType.displayName} · ${if (profile.isStreamingEnabled) "SSE Stream" else "JSON"} · ${if (profile.apiKey.isNotBlank()) "Bearer Auth" else "No Key"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_server_${profile.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit ${profile.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_server_${profile.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete ${profile.name}",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Monospace Endpoint Pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = profile.baseUrl,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            // Live diagnostic status strip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = accent
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                }
                Text(
                    text = when {
                        isTesting -> "Pinging /models endpoint…"
                        profile.lastStatusMessage.isNotBlank() -> profile.lastStatusMessage
                        else -> "Untested · Tap Ping to verify reachability & load models"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (profile.lastStatusOk == false) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            // Discovered models chip strip + per-model profile badges
            val savedModelIds = savedModelProfiles.map { it.modelId }.toSet()
            val allKnownModels = (profile.cachedModels + savedModelProfiles.map { it.modelId } +
                listOfNotNull(profile.defaultModel.takeIf { it.isNotBlank() })).distinct()
            if (allKnownModels.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Models (tap to set default)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (savedModelProfiles.isNotEmpty()) {
                            Text(
                                text = "${savedModelProfiles.size} profile${if (savedModelProfiles.size == 1) "" else "s"} saved",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        allKnownModels.forEach { modelId ->
                            val selected = profile.defaultModel == modelId
                            val hasProfile = savedModelIds.contains(modelId)
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCachedModel(modelId) },
                                leadingIcon = if (hasProfile) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Tune,
                                            contentDescription = "Saved model profile",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null,
                                label = {
                                    Text(
                                        text = modelId,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                    val activeModelForNode = profile.defaultModel.ifBlank { allKnownModels.first() }
                    AssistChip(
                        onClick = { onEditModelProfile(activeModelForNode) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "Edit Profile: $activeModelForNode",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("edit_node_model_profile_${profile.id}")
                    )
                }
            }

            // Primary action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTest,
                    enabled = !isTesting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("test_server_${profile.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NetworkCheck,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ping & Fetch")
                }

                if (profile.isActive) {
                    FilledTonalButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Active Node")
                    }
                } else {
                    Button(
                        onClick = onActivate,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("activate_server_${profile.id}")
                    ) {
                        Text("Use Server")
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerEditorDialog(
    initialProfile: ServerProfileEntity?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        backendType: BackendType,
        baseUrl: String,
        apiKey: String,
        defaultModel: String,
        isStreamingEnabled: Boolean,
        timeoutSeconds: Int,
        activateImmediately: Boolean
    ) -> Unit
) {
    var backendType by remember {
        mutableStateOf(initialProfile?.parsedBackendType ?: BackendType.LM_STUDIO)
    }
    var name by remember {
        mutableStateOf(initialProfile?.name ?: "LM Studio Local")
    }
    var baseUrl by remember {
        mutableStateOf(initialProfile?.baseUrl ?: "http://192.168.1.25:1234/v1")
    }
    var apiKey by remember {
        mutableStateOf(initialProfile?.apiKey ?: "")
    }
    var showKey by remember { mutableStateOf(false) }
    var defaultModel by remember {
        mutableStateOf(initialProfile?.defaultModel ?: "")
    }
    var isStreaming by remember {
        mutableStateOf(initialProfile?.isStreamingEnabled ?: true)
    }
    var timeoutSeconds by remember {
        mutableIntStateOf(initialProfile?.timeoutSeconds ?: 120)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialProfile == null) "Add Local Server" else "Edit Server Profile",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Backend Preset",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BackendType.entries.forEach { type ->
                        FilterChip(
                            selected = backendType == type,
                            onClick = {
                                backendType = type
                                if (initialProfile == null) {
                                    name = when (type) {
                                        BackendType.LM_STUDIO -> "LM Studio Local"
                                        BackendType.BIONIC -> "BionicGPT Server"
                                        BackendType.CUSTOM -> "Local OpenAI Server"
                                    }
                                    baseUrl = "http://192.168.1.25:${type.defaultPort}${type.defaultPath}"
                                }
                            },
                            label = { Text(type.displayName) }
                        )
                    }
                }

                Text(
                    text = backendType.hintText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("server_name_input")
                )

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Server Base URL") },
                    placeholder = { Text("http://192.168.1.25:${backendType.defaultPort}/v1") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("server_url_input")
                )

                // Quick host templates
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = { baseUrl = "http://10.0.2.2:${backendType.defaultPort}/v1" },
                        label = { Text("Emulator 10.0.2.2") }
                    )
                    AssistChip(
                        onClick = { baseUrl = "http://192.168.1.10:${backendType.defaultPort}/v1" },
                        label = { Text("LAN 192.168.1.x") }
                    )
                    SuggestionChip(
                        onClick = { baseUrl = "http://127.0.0.1:${backendType.defaultPort}/v1" },
                        label = { Text("Localhost") }
                    )
                }

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Bearer API Key (optional)") },
                    placeholder = {
                        Text(
                            if (backendType == BackendType.BIONIC) "Required for BionicGPT API keys" else "Optional for LM Studio"
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showKey) "Hide API key" else "Show API key"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("server_apikey_input")
                )

                OutlinedTextField(
                    value = defaultModel,
                    onValueChange = { defaultModel = it },
                    label = { Text("Default Model ID (auto-detected on ping)") },
                    placeholder = { Text("Leave blank to auto-select from /models") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("server_model_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SSE Token Streaming",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Disable only if a proxy buffers SSE chunks",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isStreaming,
                        onCheckedChange = { isStreaming = it },
                        modifier = Modifier.testTag("server_streaming_switch")
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Read Timeout",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = "${timeoutSeconds}s",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = timeoutSeconds.toFloat(),
                        onValueChange = { timeoutSeconds = ((it / 15f).roundToInt() * 15).coerceIn(30, 300) },
                        valueRange = 30f..300f
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        name,
                        backendType,
                        baseUrl,
                        apiKey,
                        defaultModel,
                        isStreaming,
                        timeoutSeconds,
                        initialProfile?.isActive ?: true
                    )
                },
                enabled = baseUrl.isNotBlank(),
                modifier = Modifier.testTag("save_server_button")
            ) {
                Text("Save & Ping")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
