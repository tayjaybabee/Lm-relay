package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ConversationEntity
import com.example.data.local.LocalNodeDatabase
import com.example.data.local.SystemPromptEntity
import com.example.data.media.ImageAttachmentManager
import com.example.data.media.ImageImportResult
import com.example.data.remote.LocalLlmApiClient
import com.example.data.repository.LocalNodeRepository
import com.example.data.security.LocalCryptoVault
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
}
