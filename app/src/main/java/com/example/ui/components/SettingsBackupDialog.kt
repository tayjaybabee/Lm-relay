package com.example.ui.components

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.security.SettingsBackupCrypto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BackupDialogTab {
    EXPORT,
    IMPORT
}

@Composable
fun SettingsBackupDialog(
    initialTab: BackupDialogTab = BackupDialogTab.EXPORT,
    initialIncludeChats: Boolean = false,
    serverCount: Int,
    promptCount: Int,
    modelProfileCount: Int,
    chatCount: Int = 0,
    onExport: (uri: Uri, passphrase: String, includeChats: Boolean, onResult: (Boolean, String) -> Unit) -> Unit,
    onImport: (uri: Uri, passphrase: String, replaceExisting: Boolean, onResult: (Boolean, String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

    // Export state
    var exportKey by remember { mutableStateOf("") }
    var exportConfirmKey by remember { mutableStateOf("") }
    var exportKeyVisible by remember { mutableStateOf(false) }
    var includeChats by remember(initialIncludeChats) { mutableStateOf(initialIncludeChats) }
    var keyCopied by remember { mutableStateOf(false) }

    // Import state
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var importFileName by remember { mutableStateOf("") }
    var importKey by remember { mutableStateOf("") }
    var importKeyVisible by remember { mutableStateOf(false) }
    var replaceExisting by remember { mutableStateOf(false) }

    // Shared status state
    var isWorking by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isWorking = true
        errorMessage = null
        onExport(uri, exportKey, includeChats) { success, message ->
            isWorking = false
            if (success) {
                onDismiss()
            } else {
                errorMessage = message
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            importUri = uri
            importFileName = resolveDisplayName(context, uri)
            errorMessage = null
        }
    }

    val exportTrimmed = exportKey.trim()
    val exportKeyTooShort = exportTrimmed.isNotEmpty() && exportTrimmed.length < SettingsBackupCrypto.MIN_KEY_LENGTH
    val exportKeysMismatch = exportConfirmKey.isNotEmpty() && exportKey != exportConfirmKey
    val canStartExport = !isWorking &&
        exportTrimmed.length >= SettingsBackupCrypto.MIN_KEY_LENGTH &&
        exportKey == exportConfirmKey

    val canStartImport = !isWorking && importUri != null && importKey.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        modifier = Modifier.testTag("settings_backup_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.backup_dialog_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.backup_dialog_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Export / Import tab selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeTab == BackupDialogTab.EXPORT,
                        onClick = {
                            if (!isWorking) {
                                activeTab = BackupDialogTab.EXPORT
                                errorMessage = null
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Upload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.action_export)) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backup_tab_export")
                    )
                    FilterChip(
                        selected = activeTab == BackupDialogTab.IMPORT,
                        onClick = {
                            if (!isWorking) {
                                activeTab = BackupDialogTab.IMPORT
                                errorMessage = null
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.action_import)) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backup_tab_import")
                    )
                }

                if (activeTab == BackupDialogTab.EXPORT) {
                    // Included items summary
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = buildString {
                                        append("$serverCount servers · $promptCount prompts · $modelProfileCount profiles")
                                        if (includeChats) append(" · $chatCount chats")
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.backup_export_crypto_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.backup_include_chats_label, chatCount),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.backup_include_chats_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = includeChats,
                            onCheckedChange = { includeChats = it },
                            enabled = !isWorking && chatCount > 0,
                            modifier = Modifier.testTag("backup_include_chats_switch")
                        )
                    }

                    OutlinedTextField(
                        value = exportKey,
                        onValueChange = {
                            exportKey = it
                            keyCopied = false
                            errorMessage = null
                        },
                        enabled = !isWorking,
                        label = { Text(stringResource(R.string.backup_key_label)) },
                        placeholder = { Text(stringResource(R.string.backup_key_placeholder)) },
                        singleLine = true,
                        isError = exportKeyTooShort,
                        supportingText = if (exportKeyTooShort) {
                            { Text("Use at least ${SettingsBackupCrypto.MIN_KEY_LENGTH} characters.") }
                        } else null,
                        visualTransformation = if (exportKeyVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { exportKeyVisible = !exportKeyVisible },
                                modifier = Modifier.testTag("backup_export_toggle_key_visibility")
                            ) {
                                Icon(
                                    imageVector = if (exportKeyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (exportKeyVisible) "Hide encryption key" else "Show encryption key"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_export_key_input")
                    )

                    OutlinedTextField(
                        value = exportConfirmKey,
                        onValueChange = {
                            exportConfirmKey = it
                            errorMessage = null
                        },
                        enabled = !isWorking,
                        label = { Text(stringResource(R.string.backup_confirm_key_label)) },
                        singleLine = true,
                        isError = exportKeysMismatch,
                        supportingText = if (exportKeysMismatch) {
                            { Text("Encryption keys do not match.") }
                        } else null,
                        visualTransformation = if (exportKeyVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_export_confirm_key_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val generated = SettingsBackupCrypto.generateRecoveryKey()
                                exportKey = generated
                                exportConfirmKey = generated
                                exportKeyVisible = true
                                keyCopied = false
                                errorMessage = null
                            },
                            enabled = !isWorking,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("backup_generate_key_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_generate_key), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = {
                                if (exportKey.isNotBlank()) {
                                    copySensitiveKeyToClipboard(context, exportKey)
                                    keyCopied = true
                                }
                            },
                            enabled = !isWorking && exportKey.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("backup_copy_key_button")
                        ) {
                            Icon(
                                imageVector = if (keyCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(if (keyCopied) R.string.action_copied else R.string.action_copy_key),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.backup_key_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    // Import tab
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (importUri != null) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FileOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (importUri != null) {
                                        importFileName.ifBlank { "Backup file selected" }
                                    } else {
                                        stringResource(R.string.backup_no_file_selected)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.backup_import_file_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = { openDocumentLauncher.launch(arrayOf("*/*")) },
                                enabled = !isWorking,
                                modifier = Modifier.testTag("backup_choose_file_button")
                            ) {
                                Text(stringResource(R.string.action_choose_file))
                            }
                        }
                    }

                    OutlinedTextField(
                        value = importKey,
                        onValueChange = {
                            importKey = it
                            errorMessage = null
                        },
                        enabled = !isWorking,
                        label = { Text(stringResource(R.string.backup_key_label)) },
                        placeholder = { Text(stringResource(R.string.backup_import_key_placeholder)) },
                        singleLine = true,
                        visualTransformation = if (importKeyVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { importKeyVisible = !importKeyVisible },
                                modifier = Modifier.testTag("backup_import_toggle_key_visibility")
                            ) {
                                Icon(
                                    imageVector = if (importKeyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (importKeyVisible) "Hide encryption key" else "Show encryption key"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_import_key_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.backup_import_mode_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !replaceExisting,
                                onClick = { if (!isWorking) replaceExisting = false },
                                label = { Text(stringResource(R.string.backup_mode_merge)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("backup_mode_merge_chip")
                            )
                            FilterChip(
                                selected = replaceExisting,
                                onClick = { if (!isWorking) replaceExisting = true },
                                label = { Text(stringResource(R.string.backup_mode_replace)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("backup_mode_replace_chip")
                            )
                        }
                        Text(
                            text = stringResource(
                                if (replaceExisting) {
                                    R.string.backup_mode_replace_hint
                                } else {
                                    R.string.backup_mode_merge_hint
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                errorMessage?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isWorking,
                modifier = Modifier.testTag("backup_cancel_button")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        confirmButton = {
            if (activeTab == BackupDialogTab.EXPORT) {
                Button(
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        createDocumentLauncher.launch("localnode-backup-$stamp.localnode")
                    },
                    enabled = canStartExport,
                    modifier = Modifier.testTag("backup_confirm_export_button")
                ) {
                    if (isWorking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.action_export_file))
                }
            } else {
                Button(
                    onClick = {
                        val uri = importUri ?: return@Button
                        isWorking = true
                        errorMessage = null
                        onImport(uri, importKey, replaceExisting) { success, message ->
                            isWorking = false
                            if (success) {
                                onDismiss()
                            } else {
                                errorMessage = message
                            }
                        }
                    },
                    enabled = canStartImport,
                    modifier = Modifier.testTag("backup_confirm_import_button")
                ) {
                    if (isWorking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.action_decrypt_import))
                }
            }
        }
    )
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "backup.localnode"
}

private fun copySensitiveKeyToClipboard(context: Context, key: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText("LocalNode Backup Key", key)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
}
