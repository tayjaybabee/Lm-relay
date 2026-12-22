package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.app.AppVersionTracker
import com.example.data.app.ReleaseNotes
import com.example.data.export.ChatExportFormat
import com.example.data.export.ChatExporter
import com.example.data.local.ConversationEntity
import com.example.data.local.LocalNodeDatabase
import com.example.data.local.MessageEntity
import com.example.data.local.ModelProfileEntity
import com.example.data.local.ServerProfileEntity
import com.example.data.local.SystemPromptEntity
import com.example.data.media.ImageAttachmentManager
import com.example.data.media.ImageImportResult
import com.example.data.remote.LocalLlmApiClient
import com.example.data.repository.LocalNodeRepository
import com.example.data.security.BackupDecryptResult
import com.example.data.security.ConversationBackupItem
import com.example.data.security.LocalCryptoVault
import com.example.data.security.MessageBackupItem
import com.example.data.security.ModelProfileBackupItem
import com.example.data.security.ServerBackupItem
import com.example.data.security.SettingsBackupCrypto
import com.example.data.security.SettingsBackupPayload
import com.example.data.security.SystemPromptBackupItem
import com.example.data.security.VaultKeyProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.input.key.KeyEvent as ComposeKeyEvent
import com.example.ui.desktop.ChromeOsSupport
import com.example.ui.desktop.DesktopShortcutAction
import java.io.File
import java.io.FileOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private fun createTestVault(): LocalCryptoVault {
        val secretKey: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return LocalCryptoVault(object : VaultKeyProvider {
            override fun getOrCreateKey(): SecretKey = secretKey
        })
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `importImageFromUri converts valid PNG file to JPEG attachment`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceFile = File(context.cacheDir, "sample_upload.png")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.CYAN)
        FileOutputStream(sourceFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()

        try {
            val result = ImageAttachmentManager.importImageFromUri(context, Uri.fromFile(sourceFile))
            assertTrue("Expected Success but got $result", result is ImageImportResult.Success)
            val success = result as ImageImportResult.Success
            val savedFile = File(success.attachment.filePath)
            assertTrue("Expected saved attachment file to exist", savedFile.exists())
            assertTrue("Expected saved attachment file to be non-empty", savedFile.length() > 0L)
            assertEquals("sample_upload.png", success.attachment.displayName)
            ImageAttachmentManager.deleteAttachmentFile(context, success.attachment.filePath)
        } finally {
            sourceFile.delete()
        }
    }

    @Test
    fun `LocalCryptoVault encrypts round-trips with random IV and rejects tampering`() {
        val vault = createTestVault()
        val sample = "You are a private assistant.\nKeep answers concise. — résumé 🔐"

        val enc1 = vault.encrypt(sample)
        val enc2 = vault.encrypt(sample)
        assertTrue("Expected encrypted prefix", vault.isEncrypted(enc1))
        assertNotEquals("Expected unique IV per encryption", enc1, enc2)
        assertEquals("Expected exact round-trip", sample, vault.decrypt(enc1))
        assertEquals("Expected exact round-trip", sample, vault.decrypt(enc2))

        // Idempotent re-encryption
        assertEquals(enc1, vault.encrypt(enc1))

        // Empty and legacy plaintext passthrough
        assertEquals("", vault.encrypt(""))
        assertEquals("", vault.decrypt(""))
        assertEquals("legacy plaintext prompt", vault.decrypt("legacy plaintext prompt"))

        // Tampered or malformed ciphertext fails safely
        val tampered = enc1.dropLast(4) + if (enc1.endsWith("AAAA")) "BBBB" else "AAAA"
        assertEquals("", vault.decrypt(tampered))
        assertEquals("", vault.decrypt("enc:v1:malformed"))
        assertEquals("", vault.decrypt("enc:v1::onlyct"))
    }

    @Test
    fun `repository encrypts prompts and api keys at rest migrates plaintext and resolves defaults`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LocalNodeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vault = createTestVault()
        val repo = LocalNodeRepository(
            database = db,
            serverProfileDao = db.serverProfileDao(),
            conversationDao = db.conversationDao(),
            messageDao = db.messageDao(),
            systemPromptDao = db.systemPromptDao(),
            modelProfileDao = db.modelProfileDao(),
            apiClient = LocalLlmApiClient(),
            cryptoVault = vault
        )

        try {
            repo.ensureDefaultProfiles()
            val profile = repo.allProfiles.first().first()
            repo.saveProfile(profile.copy(apiKey = "sk-local-secret-123", defaultModel = "llama-3"))

            // Raw DB row must store encrypted apiKey
            val rawProfile = db.serverProfileDao().observeAllProfiles().first().first { it.id == profile.id }
            assertTrue("API key should be encrypted in DB", vault.isEncrypted(rawProfile.apiKey))
            assertNotEquals("sk-local-secret-123", rawProfile.apiKey)
            assertEquals("sk-local-secret-123", repo.allProfiles.first().first { it.id == profile.id }.apiKey)

            // Save named prompts and verify global default + encryption
            val globalId = repo.saveSystemPrompt(
                SystemPromptEntity(name = "Global Concise", content = "Be brief and accurate."),
                setAsGlobalDefault = true
            )
            val coderId = repo.saveSystemPrompt(
                SystemPromptEntity(name = "Kotlin Reviewer", content = "Review Kotlin strictly."),
                setAsGlobalDefault = false
            )
            val rawPrompt = db.systemPromptDao().getPromptById(globalId)!!
            assertTrue("System prompt content should be encrypted in DB", vault.isEncrypted(rawPrompt.content))

            // Editing existing global default without toggling flag keeps it global default
            repo.saveSystemPrompt(
                rawPrompt.copy(content = "Be super brief and accurate."),
                setAsGlobalDefault = false
            )
            assertTrue(db.systemPromptDao().getPromptById(globalId)!!.isGlobalDefault)

            // Model without profile inherits global default
            val fallbackDefaults = repo.resolveEffectiveDefaults(profile.id, "other-model")
            assertEquals("Be super brief and accurate.", fallbackDefaults.systemPrompt)
            assertEquals("Global default: Global Concise", fallbackDefaults.systemPromptSourceLabel)

            // Per-model profile with named prompt overrides global default
            repo.upsertModelProfile(
                serverProfileId = profile.id,
                modelId = "llama-3",
                systemPromptId = coderId,
                customSystemPrompt = null,
                temperature = 0.25f,
                topP = 0.8f,
                maxTokens = 1024
            )
            val namedDefaults = repo.resolveEffectiveDefaults(profile.id, "llama-3")
            assertEquals("Review Kotlin strictly.", namedDefaults.systemPrompt)
            assertEquals(0.25f, namedDefaults.temperature, 0.001f)
            assertEquals(0.8f, namedDefaults.topP, 0.001f)
            assertEquals(1024, namedDefaults.maxTokens)

            // Creating a conversation applies per-model defaults and encrypts prompt at rest
            val convId = repo.createConversation(profile = profile, modelId = "llama-3")
            val rawConv = db.conversationDao().getConversationById(convId)!!
            assertTrue("Conversation systemPrompt should be encrypted", vault.isEncrypted(rawConv.systemPrompt))
            assertEquals("Review Kotlin strictly.", repo.getConversationSnapshot(convId)!!.systemPrompt)

            // Deleting the referenced named prompt falls back cleanly to global default (SET NULL)
            repo.deleteSystemPrompt(SystemPromptEntity(id = coderId, name = "Kotlin Reviewer", content = ""))
            val afterDeleteModelProfile = repo.getModelProfile(profile.id, "llama-3")!!
            assertNull(afterDeleteModelProfile.systemPromptId)
            val afterDeleteDefaults = repo.resolveEffectiveDefaults(profile.id, "llama-3")
            assertEquals("Be super brief and accurate.", afterDeleteDefaults.systemPrompt)
            assertEquals(0.25f, afterDeleteDefaults.temperature, 0.001f)

            // Per-model custom blank prompt override is honored
            repo.upsertModelProfile(
                serverProfileId = profile.id,
                modelId = "raw-model",
                systemPromptId = null,
                customSystemPrompt = "",
                temperature = 0.9f,
                topP = 0.99f,
                maxTokens = 512
            )
            val rawDefaults = repo.resolveEffectiveDefaults(profile.id, "raw-model")
            assertEquals("", rawDefaults.systemPrompt)
            assertEquals("Model default: Custom", rawDefaults.systemPromptSourceLabel)

            // Migration encrypts pre-existing plaintext rows
            db.serverProfileDao().updateProfile(rawProfile.copy(apiKey = "legacy-api-key"))
            val legacyPromptId = db.systemPromptDao().insertPrompt(
                SystemPromptEntity(name = "Legacy", content = "Legacy plaintext prompt")
            )
            val legacyConvId = db.conversationDao().insertConversation(
                ConversationEntity(
                    title = "Legacy Chat",
                    serverProfileId = profile.id,
                    modelId = "llama-3",
                    systemPrompt = "Legacy chat prompt"
                )
            )
            repo.migratePlaintextSecretsToEncrypted()
            val migratedProfile = db.serverProfileDao().observeAllProfiles().first().first { it.id == profile.id }
            val migratedPrompt = db.systemPromptDao().getPromptById(legacyPromptId)!!
            val migratedConv = db.conversationDao().getConversationById(legacyConvId)!!
            assertTrue(vault.isEncrypted(migratedProfile.apiKey))
            assertTrue(vault.isEncrypted(migratedPrompt.content))
            assertTrue(vault.isEncrypted(migratedConv.systemPrompt))
            assertEquals("legacy-api-key", vault.decrypt(migratedProfile.apiKey))
            assertEquals("Legacy plaintext prompt", vault.decrypt(migratedPrompt.content))
            assertEquals("Legacy chat prompt", vault.decrypt(migratedConv.systemPrompt))
            assertFalse(migratedProfile.apiKey == "legacy-api-key")
        } finally {
            db.close()
        }
    }

    @Test
    fun `ChromeOsSupport handles Enter to send Shift Enter newline and desktop shortcuts`() {
        fun keyDown(keyCode: Int, metaState: Int = 0): ComposeKeyEvent =
            ComposeKeyEvent(AndroidKeyEvent(0L, 0L, AndroidKeyEvent.ACTION_DOWN, keyCode, 0, metaState))

        // Plain Enter sends on ChromeOS/desktop, but Shift+Enter inserts a newline
        assertTrue(
            ChromeOsSupport.shouldSendOnEnterKey(
                keyDown(AndroidKeyEvent.KEYCODE_ENTER),
                isDesktopEnvironment = true
            )
        )
        assertFalse(
            ChromeOsSupport.shouldSendOnEnterKey(
                keyDown(AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.META_SHIFT_ON),
                isDesktopEnvironment = true
            )
        )

        // Ctrl+Enter sends even on non-desktop environments
        assertTrue(
            ChromeOsSupport.shouldSendOnEnterKey(
                keyDown(AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.META_CTRL_ON),
                isDesktopEnvironment = false
            )
        )

        // Global Chromebook shortcuts
        assertEquals(
            DesktopShortcutAction.NEW_CHAT,
            ChromeOsSupport.resolveGlobalShortcut(
                keyDown(AndroidKeyEvent.KEYCODE_N, AndroidKeyEvent.META_CTRL_ON)
            )
        )
        assertEquals(
            DesktopShortcutAction.OPEN_MODEL_PICKER,
            ChromeOsSupport.resolveGlobalShortcut(
                keyDown(AndroidKeyEvent.KEYCODE_K, AndroidKeyEvent.META_CTRL_ON)
            )
        )
        assertEquals(
            DesktopShortcutAction.OPEN_PARAMETERS,
            ChromeOsSupport.resolveGlobalShortcut(
                keyDown(AndroidKeyEvent.KEYCODE_COMMA, AndroidKeyEvent.META_CTRL_ON)
            )
        )
        assertEquals(
            DesktopShortcutAction.OPEN_SERVERS,
            ChromeOsSupport.resolveGlobalShortcut(
                keyDown(
                    AndroidKeyEvent.KEYCODE_S,
                    AndroidKeyEvent.META_CTRL_ON or AndroidKeyEvent.META_SHIFT_ON
                )
            )
        )
        assertEquals(
            DesktopShortcutAction.OPEN_SYSTEM_PROMPTS,
            ChromeOsSupport.resolveGlobalShortcut(
                keyDown(
                    AndroidKeyEvent.KEYCODE_P,
                    AndroidKeyEvent.META_CTRL_ON or AndroidKeyEvent.META_SHIFT_ON
                )
            )
        )
        assertEquals(
            DesktopShortcutAction.ESCAPE,
            ChromeOsSupport.resolveGlobalShortcut(keyDown(AndroidKeyEvent.KEYCODE_ESCAPE))
        )
    }

    @Test
    fun `AppVersionTracker and ReleaseNotes show updates once per version bump`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences(AppVersionTracker.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()

        // First launch on v10 shows What's New for v10
        assertTrue(AppVersionTracker.shouldShowWhatsNew(context, currentVersionCode = 10))
        val initialReleases = ReleaseNotes.releasesForUpdate(
            lastSeenVersionCode = AppVersionTracker.getLastSeenVersionCode(context),
            currentVersionCode = 10
        )
        assertEquals(listOf(10), initialReleases.map { it.versionCode })

        // After dismissing, v10 does not pop up again
        AppVersionTracker.markVersionSeen(context, versionCode = 10)
        assertFalse(AppVersionTracker.shouldShowWhatsNew(context, currentVersionCode = 10))

        // Jumping from v7 -> v10 shows both v10 and v9
        val skippedReleases = ReleaseNotes.releasesForUpdate(
            lastSeenVersionCode = 7,
            currentVersionCode = 10
        )
        assertEquals(listOf(10, 9), skippedReleases.map { it.versionCode })

        // Bumping to v12 triggers What's New again
        assertTrue(AppVersionTracker.shouldShowWhatsNew(context, currentVersionCode = 12))
    }

    @Test
    fun `SettingsBackupCrypto encrypts with user key rejects wrong key and detects tampering`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceDb = Room.inMemoryDatabaseBuilder(context, LocalNodeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val destDb = Room.inMemoryDatabaseBuilder(context, LocalNodeDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val sourceVault = createTestVault()
        val destVault = createTestVault()
        val sourceRepo = LocalNodeRepository(
            database = sourceDb,
            serverProfileDao = sourceDb.serverProfileDao(),
            conversationDao = sourceDb.conversationDao(),
            messageDao = sourceDb.messageDao(),
            systemPromptDao = sourceDb.systemPromptDao(),
            modelProfileDao = sourceDb.modelProfileDao(),
            apiClient = LocalLlmApiClient(),
            cryptoVault = sourceVault
        )
        val destRepo = LocalNodeRepository(
            database = destDb,
            serverProfileDao = destDb.serverProfileDao(),
            conversationDao = destDb.conversationDao(),
            messageDao = destDb.messageDao(),
            systemPromptDao = destDb.systemPromptDao(),
            modelProfileDao = destDb.modelProfileDao(),
            apiClient = LocalLlmApiClient(),
            cryptoVault = destVault
        )

        try {
            // Recovery key generator produces distinct, formatted keys
            val key1 = SettingsBackupCrypto.generateRecoveryKey()
            val key2 = SettingsBackupCrypto.generateRecoveryKey()
            assertTrue(key1.startsWith("LN-"))
            assertTrue(key1.length >= 27)
            assertNotEquals(key1, key2)

            // Seed source device with encrypted API key, named prompts, and per-node model profile
            sourceRepo.ensureDefaultProfiles()
            val srv = sourceRepo.allProfiles.first().first()
            sourceRepo.saveProfile(
                srv.copy(
                    name = "Home Workstation",
                    baseUrl = "http://192.168.1.50:1234/v1",
                    apiKey = "sk-top-secret-workstation",
                    defaultModel = "qwen-2.5-coder"
                ),
                activate = true
            )
            val promptId = sourceRepo.saveSystemPrompt(
                SystemPromptEntity(name = "Strict Reviewer", content = "Find bugs first."),
                setAsGlobalDefault = true
            )
            sourceRepo.upsertModelProfile(
                serverProfileId = srv.id,
                modelId = "qwen-2.5-coder",
                systemPromptId = promptId,
                customSystemPrompt = null,
                temperature = 0.2f,
                topP = 0.85f,
                maxTokens = 4096
            )

            // Add a conversation with messages + reasoning trace to test optional encrypted chat backup
            val convId = sourceRepo.createConversation(
                profile = srv,
                title = "Kernel Audit Session",
                modelId = "qwen-2.5-coder",
                overrideSystemPrompt = "Top-secret audit instructions."
            )
            sourceRepo.insertMessage(
                MessageEntity(
                    conversationId = convId,
                    role = "user",
                    content = "Check this memory barrier."
                )
            )
            sourceRepo.insertMessage(
                MessageEntity(
                    conversationId = convId,
                    role = "assistant",
                    content = "Use acquire-release semantics here.",
                    reasoningContent = "Private reasoning trace about memory ordering.",
                    modelId = "qwen-2.5-coder",
                    totalTokens = 42
                )
            )

            // Export encrypted backup WITH chats (using 100k iterations for fast test execution)
            val payload = sourceRepo.buildSettingsBackupPayload("12.0", includeChats = true)
            val encryptedJson = SettingsBackupCrypto.encryptPayload(
                payload = payload,
                passphrase = key1,
                iterations = 100_000
            )

            // Sensitive strings must NOT appear in plaintext inside exported file
            assertFalse(encryptedJson.contains("sk-top-secret-workstation"))
            assertFalse(encryptedJson.contains("Find bugs first."))
            assertFalse(encryptedJson.contains("Top-secret audit instructions."))
            assertFalse(encryptedJson.contains("Private reasoning trace"))

            // Wrong key is rejected cleanly
            val wrongKey = SettingsBackupCrypto.decryptPayload(encryptedJson, "wrong-key-12345")
            assertTrue("Expected failure with wrong key", wrongKey is BackupDecryptResult.Failure)

            // Tampering with authenticated header (AAD) is rejected
            val tamperedHeader = encryptedJson.replace("100000", "100001")
            val tamperedResult = SettingsBackupCrypto.decryptPayload(tamperedHeader, key1)
            assertTrue("Expected failure on tampered AAD", tamperedResult is BackupDecryptResult.Failure)

            // Decrypt with correct key and import into a fresh device DB (with its own Keystore key)
            val decrypted = SettingsBackupCrypto.decryptPayload(encryptedJson, key1)
            assertTrue("Expected decrypt success but got $decrypted", decrypted is BackupDecryptResult.Success)
            val summary = destRepo.importSettingsBackup(
                payload = (decrypted as BackupDecryptResult.Success).payload,
                replaceExisting = true
            )
            assertEquals(2, summary.serversImported)
            assertEquals(1, summary.promptsImported)
            assertEquals(1, summary.modelProfilesImported)
            assertEquals(1, summary.conversationsImported)

            // Verify restored data decrypts properly AND is re-encrypted at rest in destination DB
            val restoredServer = destRepo.allProfiles.first().first { it.name == "Home Workstation" }
            assertEquals("sk-top-secret-workstation", restoredServer.apiKey)
            val rawDestServer = destDb.serverProfileDao().observeAllProfiles().first()
                .first { it.id == restoredServer.id }
            assertTrue("Imported API key must be re-encrypted at rest", destVault.isEncrypted(rawDestServer.apiKey))

            val restoredDefaults = destRepo.resolveEffectiveDefaults(restoredServer.id, "qwen-2.5-coder")
            assertEquals("Find bugs first.", restoredDefaults.systemPrompt)
            assertEquals(0.2f, restoredDefaults.temperature, 0.001f)
            assertEquals(0.85f, restoredDefaults.topP, 0.001f)
            assertEquals(4096, restoredDefaults.maxTokens)

            // Verify restored conversation + messages + re-encrypted system prompt at rest
            val restoredConv = destRepo.allConversations.first().first { it.title == "Kernel Audit Session" }
            assertEquals("Top-secret audit instructions.", restoredConv.systemPrompt)
            val rawDestConv = destDb.conversationDao().getConversationById(restoredConv.id)!!
            assertTrue(
                "Imported conversation system prompt must be re-encrypted at rest",
                destVault.isEncrypted(rawDestConv.systemPrompt)
            )
            val restoredMessages = destRepo.getMessagesSnapshot(restoredConv.id)
            assertEquals(2, restoredMessages.size)
            assertEquals("Check this memory barrier.", restoredMessages[0].content)
            assertEquals("Use acquire-release semantics here.", restoredMessages[1].content)
            assertEquals("Private reasoning trace about memory ordering.", restoredMessages[1].reasoningContent)

            // Merge import again should update without duplicating servers, prompts, or chats
            val mergeSummary = destRepo.importSettingsBackup(
                payload = decrypted.payload,
                replaceExisting = false
            )
            assertEquals(2, mergeSummary.serversImported)
            assertEquals(0, mergeSummary.conversationsImported)
            assertEquals(2, destRepo.allProfiles.first().size)
            assertEquals(1, destRepo.allSystemPrompts.first().size)
            assertEquals(1, destRepo.allConversations.first().size)
        } finally {
            sourceDb.close()
            destDb.close()
        }
    }

    @Test
    fun `replace clears empty and invalid backup categories including omitted chats`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LocalNodeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = LocalNodeRepository(
            database = db,
            serverProfileDao = db.serverProfileDao(),
            conversationDao = db.conversationDao(),
            messageDao = db.messageDao(),
            systemPromptDao = db.systemPromptDao(),
            modelProfileDao = db.modelProfileDao(),
            apiClient = LocalLlmApiClient(),
            cryptoVault = createTestVault()
        )
        try {
            val empty = SettingsBackupPayload(exportedAtEpochMs = 0, appVersionName = "test")
            val invalid = empty.copy(
                servers = listOf(ServerBackupItem(exportId = "bad", name = "", backendType = "", baseUrl = "")),
                systemPrompts = listOf(SystemPromptBackupItem(exportId = "bad", name = "", content = "")),
                modelProfiles = listOf(ModelProfileBackupItem(serverExportId = "", modelId = "")),
                conversations = listOf(ConversationBackupItem(title = ""))
            )
            val serverOnly = empty.copy(
                servers = listOf(ServerBackupItem(exportId = "new", name = "New", backendType = "CUSTOM", baseUrl = "http://localhost"))
            )
            for (payload in listOf(empty, invalid, serverOnly)) {
                val serverId = db.serverProfileDao().insertProfile(ServerProfileEntity(name = "Old", baseUrl = "http://localhost"))
                val promptId = db.systemPromptDao().insertPrompt(SystemPromptEntity(name = "Old", content = "Old"))
                db.modelProfileDao().upsertModelProfile(ModelProfileEntity(serverProfileId = serverId, modelId = "old", systemPromptId = promptId))
                val chatId = db.conversationDao().insertConversation(ConversationEntity(title = "Old", serverProfileId = serverId))
                db.messageDao().insertMessage(MessageEntity(conversationId = chatId, role = "user", content = "Old"))

                repo.importSettingsBackup(payload, replaceExisting = true)

                assertEquals(
                    if (payload == serverOnly) listOf("New") else emptyList(),
                    db.serverProfileDao().observeAllProfiles().first().map { it.name }
                )
                assertTrue(db.systemPromptDao().observeAllPrompts().first().isEmpty())
                assertTrue(db.modelProfileDao().observeAllModelProfiles().first().isEmpty())
                assertTrue(db.conversationDao().observeAllConversations().first().isEmpty())
                assertTrue(db.messageDao().getMessagesSnapshot(chatId).isEmpty())
                db.serverProfileDao().deleteAllProfiles()
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `failed imports roll back changes for merge and replace`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (replace in listOf(false, true)) {
            val db = Room.inMemoryDatabaseBuilder(context, LocalNodeDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val repo = LocalNodeRepository(
                database = db,
                serverProfileDao = db.serverProfileDao(),
                conversationDao = db.conversationDao(),
                messageDao = db.messageDao(),
                systemPromptDao = db.systemPromptDao(),
                modelProfileDao = db.modelProfileDao(),
                apiClient = LocalLlmApiClient(),
                cryptoVault = createTestVault()
            )
            try {
                val serverId = db.serverProfileDao().insertProfile(ServerProfileEntity(name = "Old", baseUrl = "http://localhost"))
                val promptId = db.systemPromptDao().insertPrompt(SystemPromptEntity(name = "Old", content = "Old"))
                db.modelProfileDao().upsertModelProfile(ModelProfileEntity(serverProfileId = serverId, modelId = "old", systemPromptId = promptId))
                val chatId = db.conversationDao().insertConversation(ConversationEntity(title = "Old", serverProfileId = serverId))
                db.messageDao().insertMessage(MessageEntity(conversationId = chatId, role = "user", content = "Old"))
                val servers = db.serverProfileDao().observeAllProfiles().first()
                val prompts = db.systemPromptDao().observeAllPrompts().first()
                val profiles = db.modelProfileDao().observeAllModelProfiles().first()
                val chats = db.conversationDao().observeAllConversations().first()
                val messages = db.messageDao().getMessagesSnapshot(chatId)
                db.openHelper.writableDatabase.execSQL(
                    "CREATE TRIGGER fail_message BEFORE INSERT ON messages BEGIN SELECT RAISE(ABORT, 'test failure'); END"
                )
                val payload = SettingsBackupPayload(
                    exportedAtEpochMs = 0,
                    appVersionName = "test",
                    servers = listOf(
                        ServerBackupItem(exportId = "server", name = "New", backendType = "CUSTOM", baseUrl = "http://localhost:1234", isActive = true)
                    ),
                    systemPrompts = listOf(SystemPromptBackupItem(exportId = "prompt", name = "New", content = "New")),
                    modelProfiles = listOf(
                        ModelProfileBackupItem(serverExportId = "server", modelId = "new", systemPromptExportId = "prompt")
                    ),
                    conversations = listOf(
                        ConversationBackupItem(
                            title = "New",
                            serverExportId = "server",
                            messages = listOf(MessageBackupItem(role = "user", content = "New"))
                        )
                    )
                )

                val result = runCatching { repo.importSettingsBackup(payload, replaceExisting = replace) }

                assertTrue(result.isFailure)
                assertEquals(servers, db.serverProfileDao().observeAllProfiles().first())
                assertEquals(prompts, db.systemPromptDao().observeAllPrompts().first())
                assertEquals(profiles, db.modelProfileDao().observeAllModelProfiles().first())
                assertEquals(chats, db.conversationDao().observeAllConversations().first())
                assertEquals(messages, db.messageDao().getMessagesSnapshot(chatId))
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `chat exporter generates safe filenames and valid markdown and json`() {
        val unsafeName = ChatExporter.suggestedFileName("../../etc/passwd? My Chat!", ChatExportFormat.MARKDOWN, 1700000000000L)
        assertFalse("Filename must not contain path traversal", unsafeName.contains(".."))
        assertFalse("Filename must not contain slashes", unsafeName.contains("/"))
        assertTrue(unsafeName.endsWith(".md"))

        val conversation = ConversationEntity(
            id = 7L,
            title = "RAG Tuning",
            serverProfileId = 1L,
            modelId = "llama-3.3-70b",
            systemPrompt = "Be concise and cite sources.",
            temperature = 0.4f,
            topP = 0.9f,
            maxTokens = 2048
        )
        val messages = listOf(
            MessageEntity(
                conversationId = 7L,
                role = "user",
                content = "How big should chunks be?",
                imagePathsCsv = "/data/user/0/app/files/img1.jpg"
            ),
            MessageEntity(
                conversationId = 7L,
                role = "assistant",
                content = "Start around 512 tokens with 10% overlap.",
                reasoningContent = "Consider embedding model context window.",
                modelId = "llama-3.3-70b",
                latencyMs = 450L,
                tokensPerSecond = 38.5f,
                totalTokens = 96
            )
        )

        val mdWithAll = ChatExporter.formatMarkdown(
            conversation = conversation,
            messages = messages,
            serverName = "Studio LAN",
            includeSystemPrompt = true,
            includeReasoning = true
        )
        assertTrue(mdWithAll.contains("# RAG Tuning"))
        assertTrue(mdWithAll.contains("Be concise and cite sources."))
        assertTrue(mdWithAll.contains("Consider embedding model context window."))
        assertTrue(mdWithAll.contains("[1 image attachment(s)]"))
        assertFalse("Local device image path must not leak in export", mdWithAll.contains("/data/user/0/"))

        val mdStripped = ChatExporter.formatMarkdown(
            conversation = conversation,
            messages = messages,
            serverName = "Studio LAN",
            includeSystemPrompt = false,
            includeReasoning = false
        )
        assertFalse(mdStripped.contains("Be concise and cite sources."))
        assertFalse(mdStripped.contains("Consider embedding model context window."))

        val json = ChatExporter.formatJson(
            conversation = conversation,
            messages = messages,
            serverName = "Studio LAN",
            includeSystemPrompt = false,
            includeReasoning = true
        )
        assertTrue(json.contains("\"format\": \"localnode-chat-export\""))
        assertTrue(json.contains("\"image_attachment_count\": 1"))
        assertTrue(json.contains("Consider embedding model context window."))
        assertFalse(json.contains("Be concise and cite sources."))
        assertFalse(json.contains("/data/user/0/"))
    }
}
