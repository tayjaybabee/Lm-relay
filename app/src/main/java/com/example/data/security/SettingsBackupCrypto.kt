package com.example.data.security

import android.util.Base64
import android.util.Log
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.security.GeneralSecurityException
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@JsonClass(generateAdapter = true)
data class EncryptedBackupEnvelope(
    @Json(name = "format") val format: String = SettingsBackupCrypto.BACKUP_FORMAT,
    @Json(name = "version") val version: Int = SettingsBackupCrypto.BACKUP_VERSION,
    @Json(name = "kdf") val kdf: String,
    @Json(name = "iterations") val iterations: Int,
    @Json(name = "cipher") val cipher: String = SettingsBackupCrypto.CIPHER_LABEL,
    @Json(name = "salt") val saltB64: String,
    @Json(name = "iv") val ivB64: String,
    @Json(name = "ciphertext") val ciphertextB64: String
)

@JsonClass(generateAdapter = true)
data class SettingsBackupPayload(
    @Json(name = "exported_at_ms") val exportedAtEpochMs: Long,
    @Json(name = "app_version") val appVersionName: String,
    @Json(name = "servers") val servers: List<ServerBackupItem> = emptyList(),
    @Json(name = "system_prompts") val systemPrompts: List<SystemPromptBackupItem> = emptyList(),
    @Json(name = "model_profiles") val modelProfiles: List<ModelProfileBackupItem> = emptyList(),
    @Json(name = "conversations") val conversations: List<ConversationBackupItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ServerBackupItem(
    @Json(name = "export_id") val exportId: String,
    @Json(name = "name") val name: String,
    @Json(name = "backend_type") val backendType: String,
    @Json(name = "base_url") val baseUrl: String,
    @Json(name = "api_key") val apiKey: String = "",
    @Json(name = "default_model") val defaultModel: String = "",
    @Json(name = "is_streaming_enabled") val isStreamingEnabled: Boolean = true,
    @Json(name = "timeout_seconds") val timeoutSeconds: Int = 120,
    @Json(name = "is_active") val isActive: Boolean = false,
    @Json(name = "cached_models") val cachedModels: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class SystemPromptBackupItem(
    @Json(name = "export_id") val exportId: String,
    @Json(name = "name") val name: String,
    @Json(name = "content") val content: String,
    @Json(name = "is_global_default") val isGlobalDefault: Boolean = false
)

@JsonClass(generateAdapter = true)
data class ModelProfileBackupItem(
    @Json(name = "server_export_id") val serverExportId: String,
    @Json(name = "model_id") val modelId: String,
    @Json(name = "system_prompt_export_id") val systemPromptExportId: String? = null,
    @Json(name = "custom_system_prompt") val customSystemPrompt: String? = null,
    @Json(name = "temperature") val temperature: Float = 0.7f,
    @Json(name = "top_p") val topP: Float = 0.95f,
    @Json(name = "max_tokens") val maxTokens: Int = 2048
)

@JsonClass(generateAdapter = true)
data class ConversationBackupItem(
    @Json(name = "title") val title: String,
    @Json(name = "server_export_id") val serverExportId: String? = null,
    @Json(name = "model_id") val modelId: String = "",
    @Json(name = "system_prompt") val systemPrompt: String = "",
    @Json(name = "temperature") val temperature: Float = 0.7f,
    @Json(name = "top_p") val topP: Float = 0.95f,
    @Json(name = "max_tokens") val maxTokens: Int = 2048,
    @Json(name = "created_at_ms") val createdAt: Long = 0L,
    @Json(name = "updated_at_ms") val updatedAt: Long = 0L,
    @Json(name = "messages") val messages: List<MessageBackupItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MessageBackupItem(
    @Json(name = "role") val role: String,
    @Json(name = "content") val content: String,
    @Json(name = "reasoning_content") val reasoningContent: String = "",
    @Json(name = "model_id") val modelId: String = "",
    @Json(name = "latency_ms") val latencyMs: Long? = null,
    @Json(name = "tokens_per_second") val tokensPerSecond: Float? = null,
    @Json(name = "total_tokens") val totalTokens: Int? = null,
    @Json(name = "is_error") val isError: Boolean = false,
    @Json(name = "created_at_ms") val createdAt: Long = 0L
)

sealed class BackupDecryptResult {
    data class Success(val payload: SettingsBackupPayload) : BackupDecryptResult()
    data class Failure(val reason: String) : BackupDecryptResult()
}

/**
 * Encrypts and decrypts portable LocalNode settings backups using a user-chosen
 * or randomly generated encryption key derived with PBKDF2-HMAC-SHA256 and
 * authenticated AES-256-GCM (binding envelope metadata via AAD).
 */
object SettingsBackupCrypto {
    private const val TAG = "SettingsBackupCrypto"
    const val BACKUP_FORMAT = "localnode-encrypted-backup"
    const val BACKUP_VERSION = 1
    const val CIPHER_LABEL = "AES-256-GCM"
    const val MIN_KEY_LENGTH = 8
    const val MAX_BACKUP_BYTES = 5 * 1024 * 1024

    private const val KDF_SHA256 = "PBKDF2WithHmacSHA256"
    private const val KDF_SHA1_LEGACY = "PBKDF2WithHmacSHA1"
    private val ALLOWED_KDFS = setOf(KDF_SHA256, KDF_SHA1_LEGACY)

    const val DEFAULT_ITERATIONS = 210_000
    private const val MIN_ALLOWED_ITERATIONS = 100_000
    private const val MAX_ALLOWED_ITERATIONS = 600_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"

    private const val RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    private val secureRandom = SecureRandom()
    private val moshi: Moshi = Moshi.Builder().build()
    private val envelopeAdapter = moshi.adapter(EncryptedBackupEnvelope::class.java)
    private val payloadAdapter = moshi.adapter(SettingsBackupPayload::class.java)

    /**
     * Generates a high-entropy, human-readable 120-bit recovery key
     * (e.g. LN-K8F49P-2XM7Q3-V6T9BC-W4R8NY).
     */
    fun generateRecoveryKey(): String {
        val groups = List(4) {
            buildString(6) {
                repeat(6) {
                    append(RECOVERY_ALPHABET[secureRandom.nextInt(RECOVERY_ALPHABET.length)])
                }
            }
        }
        return "LN-" + groups.joinToString("-")
    }

    fun encryptPayload(
        payload: SettingsBackupPayload,
        passphrase: String,
        iterations: Int = DEFAULT_ITERATIONS
    ): String {
        val trimmedKey = passphrase.trim()
        require(trimmedKey.length >= MIN_KEY_LENGTH) {
            "Encryption key must be at least $MIN_KEY_LENGTH characters."
        }
        val safeIterations = iterations.coerceIn(MIN_ALLOWED_ITERATIONS, MAX_ALLOWED_ITERATIONS)

        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)

        val keyChars = trimmedKey.toCharArray()
        var derivedKeyBytes: ByteArray? = null
        try {
            val (kdfName, keyBytes) = deriveKeyBytes(keyChars, salt, safeIterations, preferredKdf = null)
            derivedKeyBytes = keyBytes
            val secretKey = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val aad = buildAad(BACKUP_FORMAT, BACKUP_VERSION, kdfName, safeIterations, saltB64)
            cipher.updateAAD(aad)

            val plainJson = payloadAdapter.toJson(payload)
            val cipherBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
            val envelope = EncryptedBackupEnvelope(
                format = BACKUP_FORMAT,
                version = BACKUP_VERSION,
                kdf = kdfName,
                iterations = safeIterations,
                cipher = CIPHER_LABEL,
                saltB64 = saltB64,
                ivB64 = ivB64,
                ciphertextB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            )
            return envelopeAdapter.toJson(envelope)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encrypt settings backup (${e.javaClass.simpleName})")
            throw IllegalStateException("Unable to encrypt backup file.", e)
        } finally {
            keyChars.fill('\u0000')
            derivedKeyBytes?.fill(0)
        }
    }

    fun decryptPayload(
        envelopeJson: String,
        passphrase: String
    ): BackupDecryptResult {
        val trimmedKey = passphrase.trim()
        if (trimmedKey.isEmpty()) {
            return BackupDecryptResult.Failure("Enter the encryption key used to protect this backup.")
        }

        val envelope = try {
            envelopeAdapter.fromJson(envelopeJson)
        } catch (_: Exception) {
            null
        } ?: return BackupDecryptResult.Failure("This file is not a valid LocalNode encrypted backup.")

        if (envelope.format != BACKUP_FORMAT || envelope.version != BACKUP_VERSION) {
            return BackupDecryptResult.Failure("Unsupported backup format or version.")
        }
        if (envelope.cipher != CIPHER_LABEL || !ALLOWED_KDFS.contains(envelope.kdf)) {
            return BackupDecryptResult.Failure("Unsupported encryption parameters in backup file.")
        }
        if (envelope.iterations !in MIN_ALLOWED_ITERATIONS..MAX_ALLOWED_ITERATIONS) {
            return BackupDecryptResult.Failure("Backup key derivation settings are out of safe bounds.")
        }

        val salt = try {
            Base64.decode(envelope.saltB64, Base64.NO_WRAP)
        } catch (_: Exception) {
            return BackupDecryptResult.Failure("Corrupted backup salt.")
        }
        val iv = try {
            Base64.decode(envelope.ivB64, Base64.NO_WRAP)
        } catch (_: Exception) {
            return BackupDecryptResult.Failure("Corrupted backup initialization vector.")
        }
        val cipherBytes = try {
            Base64.decode(envelope.ciphertextB64, Base64.NO_WRAP)
        } catch (_: Exception) {
            return BackupDecryptResult.Failure("Corrupted backup ciphertext.")
        }
        if (salt.size < SALT_BYTES || iv.size != IV_BYTES || cipherBytes.size < 16) {
            return BackupDecryptResult.Failure("Backup file is incomplete or corrupted.")
        }

        val keyChars = trimmedKey.toCharArray()
        var derivedKeyBytes: ByteArray? = null
        return try {
            val (_, keyBytes) = deriveKeyBytes(keyChars, salt, envelope.iterations, preferredKdf = envelope.kdf)
            derivedKeyBytes = keyBytes
            val secretKey = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val aad = buildAad(
                envelope.format,
                envelope.version,
                envelope.kdf,
                envelope.iterations,
                envelope.saltB64
            )
            cipher.updateAAD(aad)

            val plainBytes = cipher.doFinal(cipherBytes)
            val payload = payloadAdapter.fromJson(String(plainBytes, Charsets.UTF_8))
                ?: return BackupDecryptResult.Failure("Decrypted backup contents could not be read.")
            BackupDecryptResult.Success(payload)
        } catch (_: AEADBadTagException) {
            BackupDecryptResult.Failure("Incorrect encryption key or modified backup file.")
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "Backup decryption failed (${e.javaClass.simpleName})")
            BackupDecryptResult.Failure("Incorrect encryption key or modified backup file.")
        } catch (e: Exception) {
            Log.w(TAG, "Backup parsing failed (${e.javaClass.simpleName})")
            BackupDecryptResult.Failure("Could not read this backup file.")
        } finally {
            keyChars.fill('\u0000')
            derivedKeyBytes?.fill(0)
        }
    }

    private fun buildAad(
        format: String,
        version: Int,
        kdf: String,
        iterations: Int,
        saltB64: String
    ): ByteArray = "$format|$version|$kdf|$iterations|$saltB64".toByteArray(Charsets.UTF_8)

    private fun deriveKeyBytes(
        keyChars: CharArray,
        salt: ByteArray,
        iterations: Int,
        preferredKdf: String?
    ): Pair<String, ByteArray> {
        val kdfToUse = preferredKdf ?: KDF_SHA256
        val spec = PBEKeySpec(keyChars, salt, iterations, KEY_LENGTH_BITS)
        return try {
            val factory = try {
                SecretKeyFactory.getInstance(kdfToUse)
            } catch (e: NoSuchAlgorithmException) {
                if (preferredKdf == null) {
                    SecretKeyFactory.getInstance(KDF_SHA1_LEGACY)
                } else {
                    throw e
                }
            }
            val actualAlgorithm = factory.algorithm
            actualAlgorithm to factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
